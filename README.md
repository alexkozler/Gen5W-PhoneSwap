# Phone Swap 0.1.4

Standalone NEMESIS application for quickly changing the phone running Android Auto or Apple CarPlay on an Android-based Gen5W head unit. The shortcut opens a factory-styled dialog over the current screen.

![Phone Swap icon](package/icon.png)

## Install and use

1. Download `gen5w.phone.swap-0.1.4.zip` from the [latest release](https://github.com/alexkozler/Gen5W-PhoneSwap/releases/latest) and install it with NEMESIS. For a dedicated install USB, extract `Phone-Swap-0.1.4-USB.zip` from the same release to the root of the drive and install it in NEMESIS Manager.
2. Open **Phone Swap** via its NEMESIS package's Launch action. With NEMESIS 1.17.3+, add **Phone Swap** (the entry with the package description) to the shortcut drawer through the Manager's existing shortcut settings.
3. Open the shortcut and tap the other available phone. The active phone is marked **✓ Current** and cannot be selected. Phones without an available projection connection are greyed out. Cancel or Back closes the dialog.

The head unit must already support wireless Android Auto or Apple CarPlay. Initial testing should be done on a parked vehicle. The APK uses a single activity and the head unit's existing shared libraries. Install and launch it through NEMESIS Manager.

## Integration

The selector uses the factory `com.hkmc.app.PopupDialog.Builder` class in the automotive framework, with the system `hkmc_select_dialog_item` text style, popup width and divider resources. The two-column phone rows have larger touch targets, names on the left and the projection type/status on the right. The active phone uses the factory Bluetooth settings' connected-device color. The list scrolls within the popup when needed. If the dedicated popup class is unavailable or incompatible, the app uses the installed `android.app.AlertDialog`. On Gen5W firmware this class itself has a modified popup controller, and Phone Swap selects its larger native dialog type when the extension is present.

The app uses a transparent activity as the host and the actual factory dialog for its title, background and buttons. It reloads the native dialog on configuration changes. The NEMESIS package declares the activity's explicit component, so the APK does not register a generic Android launcher entry. This removes the duplicate listing in the NEMESIS 1.17.4 Shortcut Drawer. If a previous version's Android-app shortcut was already pinned, unpin that entry and choose the one with the package description.

Version 0.1.3 begins the asynchronous Bluetooth service binding as soon as the activity opens, checks readiness at 80 ms intervals during the first second, and backs off if Bluetooth is still unavailable. When the first read is quick, the popup opens directly on the phone list. A slower first read shows a loading row and expands the same popup when live data arrives. The regular refresh interval stays at 1.5 seconds, and available phones are revalidated on selection. Phone Swap logs first-list timing under the `PhoneSwap` logcat tag.

On Gen5W S5W_M firmware `260903`, `HKMC_BtSettings` constructs the Device Connections list from the Broadcom Bluetooth connection manager's `IbtcmGetAutoConnectionPriorityOrder()` or `IbtcmGetPairedDeviceList()`. Phone Swap reads that same order and uses the factory projection manager to query each phone's record for the current driver profile.

The projection record (`WLDeviceInfo`) supplies its AA/CarPlay type and whether projection is enabled. Live state comes from the factory AA and CarPlay managers and the Bluetooth manager, including `isWLDeviceReadyState()`, connected Bluetooth devices and the SPP connection. A paired phone that is absent, has disabled projection, or lacks a projection record is unavailable in the shortcut. An active session with an unidentified phone is treated as busy until the identity becomes available.

On tap the application rechecks the target, profile and live state, then calls `PPManager.sendLastConnectionType(address, null, true)` followed by `PPManager.sendConnectPPFromBT(address, null)`. This is the request sequence used by the factory Device Connections projection icon. The firmware's PhoneProjection service selects its own connect or connect-another-device operation. Closing the dialog means the request was submitted. Session establishment and any subsequent factory prompts are handled by the vehicle software.

The Gen5W KitKat framework queries running tasks during `Activity.finish()` as it returns to the previous screen. Version 0.1.4 declares `android.permission.GET_TASKS` on API 19 so that the framework can complete this call. Phone Swap itself makes no running-task queries.

These calls are made by reflection against the head unit's installed framework. The app includes no copied factory APKs, JARs, proprietary resources or mock device data in its release build. If the required interfaces cannot be loaded, it displays an unavailable message. Compatibility with other firmware and wireless-projection packages depends on their stock Device Connections implementation.

## Verification

Car testing confirmed that Phone Swap could open over Android Auto, show the devices and projection availability from Device Connections, and submit working switch requests. Later car logs showed the Gen5W framework throwing a `GET_TASKS` permission error as the activity closed after submitting a switch. An Android 4.4.2 emulator upgrade from 0.1.3 to 0.1.4 granted the permission, and the dialog closed after simulated swaps. The 0.1.4 close fix still needs a head-unit test.

Version 0.1.2 was tested on an Android 4.4.2 emulator at 1280x480. Disabled rows resist taps, selectable rows close the dialog, and a six-phone list scrolls while keeping Cancel visible. The OEM API shim exercised the factory-builder path. Upgrading from 0.1.1 removes the generic Android launcher activity registration while the explicit component launch still works. The release displays the unavailable message when the factory projection framework is absent. The 0.1.3 startup test simulated a 350 ms factory manager delay and verified that the phone list arrived in about half a second with only one popup creation. Actual car startup timing still requires measurement on the head unit.

Hardware access is required to verify the factory popup appearance, Bluetooth manager binding, stock projection record access, and the actual AA/CarPlay handover for each projection implementation. On the first car test, compare the names, order, and available/current states against the native Device Connections list, then try a swap with both phones present. `logcat -d -s PhoneSwap` on the head unit records which popup implementation loaded, along with service-loading or request exceptions.

For UI testing, `python build.py --preview` builds a separate local-only test APK with three sample devices under `build/preview/`. `python build.py --preview-oem` additionally supplies a test-only shim for the factory popup builder, so its reflective integration can be exercised on the emulator. Both previews use Android's own dialog rendering on the emulator. The factory dialog's visual appearance and actual projection handover require a head unit. Never install either preview in the vehicle.

## Build from source

Run `python build.py` with JDK 21, Android SDK platform 36 and build-tools 36.1.0. Set `ANDROID_HOME` and `JAVA_HOME` to your local installs, or pass `--sdk` and `--jdk`. Use `--platform` and `--build-tools` to select installed toolchain versions. The script builds the NEMESIS archives directly. You can also pass `--packager` with the path to NEMESIS's package builder.

The APK targets KitKat API 19. A local development signing key is created in `build/` and reused on subsequent builds. `dist/` contains the signed app and both NEMESIS installation archives. The GitHub release builds use the project's signing key, so a locally signed APK can only update a build signed with the same local key.
