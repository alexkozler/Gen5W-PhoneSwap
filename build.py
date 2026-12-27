#!/usr/bin/env python3
"""Build the signed KitKat APK and standalone NEMESIS installation zips."""
import argparse
import os
from pathlib import Path
import shutil
import subprocess
import sys
import zipfile

ROOT = Path(__file__).resolve().parent
VERSION = "0.1.4"


def run(*args):
    subprocess.run([str(arg) for arg in args], check=True)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--sdk", type=Path, default=Path(os.environ.get(
        "ANDROID_HOME", r"C:\Program Files (x86)\Android\android-sdk")))
    parser.add_argument("--jdk", type=Path, default=Path(os.environ.get(
        "JAVA_HOME", r"C:\Program Files\Android\openjdk\jdk-21.0.13.1")))
    parser.add_argument("--platform", default="android-36")
    parser.add_argument("--build-tools", default="36.1.0")
    parser.add_argument("--packager", type=Path, help="Use an external NEMESIS package builder")
    previews = parser.add_mutually_exclusive_group()
    previews.add_argument("--preview", action="store_true", help="Build a local-only mock data APK into build/preview")
    previews.add_argument("--preview-oem", action="store_true",
                          help="Also simulate the factory PopupDialog API in build/preview-oem")
    args = parser.parse_args()

    preview = args.preview or args.preview_oem
    build = ROOT / "build" / ("preview-oem" if args.preview_oem else "preview" if preview else "release")
    dist = ROOT / "dist"
    build.mkdir(parents=True, exist_ok=True)
    dist.mkdir(exist_ok=True)
    suffix = ".exe" if os.name == "nt" else ""
    sdk_jar = args.sdk / "platforms" / args.platform / "android.jar"
    tools = args.sdk / "build-tools" / args.build_tools
    java, javac, keytool = [args.jdk / "bin" / (name + suffix) for name in ("java", "javac", "keytool")]
    aapt, zipalign = [tools / (name + suffix) for name in ("aapt", "zipalign")]

    run(sys.executable, ROOT / "tools/generate_icon.py")
    generated = build / "generated"
    classes = build / "classes"
    dex = build / "dex"
    for directory in (generated, classes, dex):
        if directory.exists():
            shutil.rmtree(directory)
        directory.mkdir()
    resources = build / "resources.apk"
    run(aapt, "package", "-f", "-m", "-J", generated, "-M", ROOT / "app/AndroidManifest.xml",
        "-S", ROOT / "app/res", "-I", sdk_jar, "-F", resources)

    sources = sorted((ROOT / "app/src").rglob("*.java")) + sorted(generated.rglob("*.java"))
    if preview:
        sources = [path for path in sources if path.name != "StockProjection.java"]
        sources.append(ROOT / "tests/StockProjection.java")
    if args.preview_oem:
        sources.append(ROOT / "tests/oem/PopupDialog.java")
    argfile = build / "sources.txt"
    argfile.write_text("\n".join('"' + path.as_posix() + '"' for path in sources), encoding="utf-8")
    boot = str(sdk_jar) + os.pathsep + str(tools / "core-lambda-stubs.jar")
    run(javac, "-encoding", "UTF-8", "-source", "8", "-target", "8", "-bootclasspath", boot,
        "-classpath", sdk_jar, "-d", classes, "@" + str(argfile))
    class_jar = build / "classes.jar"
    with zipfile.ZipFile(class_jar, "w", zipfile.ZIP_DEFLATED) as archive:
        for path in sorted(classes.rglob("*.class")):
            archive.write(path, path.relative_to(classes).as_posix())
    run(java, "-cp", tools / "lib/d8.jar", "com.android.tools.r8.D8", "--min-api", "19",
        "--lib", sdk_jar, "--release", "--output", dex, class_jar)
    unsigned = build / "unsigned.apk"
    shutil.copyfile(resources, unsigned)
    with zipfile.ZipFile(unsigned, "a", zipfile.ZIP_DEFLATED) as archive:
        for path in sorted(dex.glob("*.dex")):
            archive.write(path, path.name)
    aligned = build / "aligned.apk"
    run(zipalign, "-f", "4", unsigned, aligned)

    keystore = ROOT / "build/phone-swap.keystore"
    if not keystore.is_file():
        run(keytool, "-genkeypair", "-keystore", keystore, "-storepass", "phone-swap-dev", "-keypass",
            "phone-swap-dev", "-alias", "phoneswap", "-keyalg", "RSA", "-keysize", "2048",
            "-validity", "10000", "-dname", "CN=Phone Swap Development")
    apk = build / "PhoneSwap.apk" if preview else dist / f"Phone-Swap-{VERSION}.apk"
    run(java, "-jar", tools / "lib/apksigner.jar", "sign", "--ks", keystore, "--ks-pass", "pass:phone-swap-dev",
        "--key-pass", "pass:phone-swap-dev", "--ks-key-alias", "phoneswap", "--min-sdk-version", "19",
        "--v1-signing-enabled", "true", "--v2-signing-enabled", "true", "--v4-signing-enabled", "false",
        "--out", apk, aligned)
    run(java, "-jar", tools / "lib/apksigner.jar", "verify", "--verbose", "--min-sdk-version", "19", apk)
    if preview:
        print(f"Preview APK with sample devices: {apk}")
        return

    package_dir = ROOT / "package"
    package = dist / f"gen5w.phone.swap-{VERSION}.zip"
    if args.packager:
        app = package_dir / "app"
        app.mkdir(exist_ok=True)
        shutil.copyfile(apk, app / "PhoneSwap.apk")
        run(sys.executable, args.packager, package_dir, "-o", package)
    else:
        with zipfile.ZipFile(package, "w", zipfile.ZIP_DEFLATED) as archive:
            archive.write(package_dir / "NEMESIS.data", "NEMESIS.data")
            archive.write(apk, "app/PhoneSwap.apk")
            archive.write(package_dir / "icon.png", "icon.png")
    with zipfile.ZipFile(dist / f"Phone-Swap-{VERSION}-USB.zip", "w", zipfile.ZIP_DEFLATED) as archive:
        path = "packages/" + package.name
        archive.writestr("NEMESIS.data", f"[nemesis]\nversion=1.0\ntype=install\npath={path}\n")
        archive.write(package, path)
    print(f"Built Phone Swap {VERSION} in {dist}")


if __name__ == "__main__":
    main()
