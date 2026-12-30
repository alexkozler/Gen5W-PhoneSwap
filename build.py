#!/usr/bin/env python3
"""Build Phone Swap: the signed app, its NEMESIS package and the package for an install USB drive."""
import argparse
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import zipfile

ROOT = Path(__file__).resolve().parent
# Not in git. NEMESIS updates an installed app only with one signed by the same key.
KEYSTORE = ROOT / "keys/phone-swap.keystore"
KEY = ["phone-swap-dev", "phoneswap"]
# NEMESIS refuses a package with a longer text.
LIMITS = {"short-desc": 64, "changelog": 64, "detailed-desc": 256}


def run(*args, **options):
    return subprocess.run([str(arg) for arg in args], check=True, **options)


def package_version():
    """The one place for the version is package/NEMESIS.data; Android's version code follows from it."""
    data = (ROOT / "package/NEMESIS.data").read_text(encoding="utf-8")
    for key, limit in LIMITS.items():
        length = len(re.search(rf'^{key}="(.*)"$', data, re.MULTILINE).group(1))
        if length > limit:
            sys.exit(f"{key} in package/NEMESIS.data has {length} characters, NEMESIS takes {limit}.")
    version = re.search(r"^package-version=(\d+)\.(\d+)\.(\d+)$", data, re.MULTILINE)
    major, minor, patch = map(int, version.groups())
    return f"{major}.{minor}.{patch}", major * 10000 + minor * 100 + patch


def fresh(directory):
    shutil.rmtree(directory, ignore_errors=True)
    directory.mkdir(parents=True)
    return directory


def java_files(*folders):
    return [path for folder in folders for path in sorted(folder.rglob("*.java"))]


def pack(target, files):
    with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as archive:
        for name, source in files.items():
            if isinstance(source, Path):
                archive.write(source, name)
            else:
                archive.writestr(name, source)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--sdk", type=Path, default=os.environ.get(
        "ANDROID_HOME", r"C:\Program Files (x86)\Android\android-sdk"))
    parser.add_argument("--jdk", type=Path, default=os.environ.get(
        "JAVA_HOME", r"C:\Program Files\Android\openjdk\jdk-21.0.13.1"))
    parser.add_argument("--platform", default="android-36")
    parser.add_argument("--build-tools", default="36.1.0")
    parser.add_argument("--new-key", action="store_true", help="make a signing key of your own, if there is none")
    parser.add_argument("--preview", action="store_true",
                        help="only build the app with a simulated car, for an emulator (build/preview)")
    args = parser.parse_args()

    version, code = package_version()
    build = ROOT / "build" / ("preview" if args.preview else "release")
    exe = ".exe" if os.name == "nt" else ""
    java, javac, keytool = [args.jdk / "bin" / (name + exe) for name in ("java", "javac", "keytool")]
    tools = args.sdk / "build-tools" / args.build_tools
    aapt, zipalign = [tools / (name + exe) for name in ("aapt", "zipalign")]
    android = args.sdk / "platforms" / args.platform / "android.jar"

    if not KEYSTORE.is_file():
        if not args.new_key:
            sys.exit(f"{KEYSTORE} is missing. Put the key of the earlier releases there, or pass --new-key.")
        KEYSTORE.parent.mkdir(exist_ok=True)
        run(keytool, "-genkeypair", "-keystore", KEYSTORE, "-storepass", KEY[0], "-keypass", KEY[0], "-alias", KEY[1],
            "-keyalg", "RSA", "-keysize", "2048", "-validity", "10000", "-dname", "CN=Phone Swap Development")

    run(sys.executable, ROOT / "tools/generate_icon.py")
    fresh(build)
    manifest = ROOT / "app/AndroidManifest.xml"
    if args.preview:
        text = manifest.read_text(encoding="utf-8")
        manifest = build / "AndroidManifest.xml"
        manifest.write_text(text.replace("<application ", '<application android:name=".FakeCar" '), encoding="utf-8")
    unsigned = build / "unsigned.apk"
    run(aapt, "package", "-f", "-M", manifest, "-S", ROOT / "app/res", "-I", android, "-F", unsigned,
        "--version-code", code, "--version-name", version)

    # The car's classes: only their signatures, left out of the app. The simulated car has them in full, and in it.
    car = fresh(build / "car")
    classes = fresh(build / "classes")
    compiler = [javac, "-encoding", "UTF-8", "-source", "8", "-target", "8", "-Xlint:-options", "-bootclasspath",
                f"{android}{os.pathsep}{tools / 'core-lambda-stubs.jar'}"]
    if args.preview:
        run(*compiler, "-d", classes, *java_files(ROOT / "app/src", ROOT / "tests/car"))
    else:
        run(*compiler, "-d", car, *java_files(ROOT / "app/car"))
        run(*compiler, "-classpath", car, "-d", classes, *java_files(ROOT / "app/src"))
    compiled = build / "classes.jar"
    pack(compiled, {path.relative_to(classes).as_posix(): path for path in sorted(classes.rglob("*.class"))})
    run(java, "-cp", tools / "lib/d8.jar", "com.android.tools.r8.D8", "--release", "--min-api", "19", "--lib", android,
        "--classpath", car, "--output", build, compiled)
    with zipfile.ZipFile(unsigned, "a", zipfile.ZIP_DEFLATED) as archive:
        archive.write(build / "classes.dex", "classes.dex")

    dist = ROOT / "dist"
    dist.mkdir(exist_ok=True)
    apk = build / "PhoneSwap.apk" if args.preview else dist / f"Phone-Swap-{version}.apk"
    aligned = build / "aligned.apk"
    run(zipalign, "-f", "4", unsigned, aligned)
    signer = [java, "-jar", tools / "lib/apksigner.jar"]
    run(*signer, "sign", "--ks", KEYSTORE, "--ks-pass", f"pass:{KEY[0]}", "--ks-key-alias", KEY[1],
        "--min-sdk-version", "19", "--v4-signing-enabled", "false", "--out", apk, aligned)
    certificate = run(*signer, "verify", "--print-certs", "--min-sdk-version", "19", apk, capture_output=True, text=True)
    print("Signed with", re.search(r"SHA-256 digest: (\w+)", certificate.stdout).group(1))
    if args.preview:
        print(f"Built {apk}, for an emulator only")
        return

    package = dist / f"gen5w.phone.swap-{version}.zip"
    pack(package, {"NEMESIS.data": ROOT / "package/NEMESIS.data", "app/PhoneSwap.apk": apk,
                   "icon.png": ROOT / "package/icon.png"})
    inside = "packages/" + package.name
    pack(dist / f"Phone-Swap-{version}-USB.zip",
         {"NEMESIS.data": f"[nemesis]\nversion=1.0\ntype=install\npath={inside}\n", inside: package})
    print(f"Built Phone Swap {version} in {dist}")


if __name__ == "__main__":
    main()
