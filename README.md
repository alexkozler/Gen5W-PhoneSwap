# Phone Swap

<img src="package/icon.png" width="96" align="right" alt="">

Switch the phone that runs Android Auto or Apple CarPlay with two taps, without going through the settings. Phone Swap is a [NEMESIS](https://github.com/xwtk/hmg_nemesis) package for Hyundai, Kia and Genesis cars with a Gen5W head unit and wireless Android Auto or CarPlay.

It opens a small popup in the car's own style over whatever is on the screen, with the phones from Device Connections in the same order. The one in use is marked **✓ Current**, those that cannot be reached are grey. Tap another one and the car switches to it, just as if you had tapped its projection icon in Device Connections.

## Install

1. Download the [latest release](https://github.com/alexkozler/Gen5W-PhoneSwap/releases/latest): `gen5w.phone.swap-….zip` to install with NEMESIS, or `Phone-Swap-…-USB.zip` to unpack onto an empty USB drive for NEMESIS Manager.
2. Add **Phone Swap** to the shortcut drawer in NEMESIS Manager (NEMESIS 1.17.3 or newer), or open it there with Launch.

Wireless projection has to be turned on in the car, and the phones paired and set up for it. No Gen5W software checked [below](#where-it-works) has it on from the factory: a package such as [YAWL Wireless](https://github.com/alexkozler/Gen5W-YAWL) turns it on. Without it, Phone Swap only says that phone projection is unavailable. Try it parked the first time.

## Good to know

- It does not depend on YAWL: it uses the car's own projection service, whichever package turned wireless projection on.
- It only works while its popup is open, and changes none of the car's files.
- The popup closes once the car has the request. The car then makes the connection, which takes as long as it does from Device Connections.
- If something goes wrong, `logcat -d -s PhoneSwap` on the head unit shows what it did.

## Where it works

| | Software Phone Swap was checked against |
| --- | --- |
| Hyundai | North America 260206, 260507, 260903 · Korea 260902, 261103 · Middle East 251202 · India 260430 · Brazil 260415 |
| Ioniq | North America 250818, 260507, 260903 · Korea 260902, 261103 |
| Kia | North America 260206, 260507, 260903 · Korea 260902 · Middle East 251202 |
| Genesis | North America 260206, 260507, 260903 · Korea 260902 · Middle East 260326 |

Checked means that everything Phone Swap calls is in that software and works the same way, compared on a PC. It is used in a 2022 Hyundai Ioniq 5 with software 260903.

It does not work with Ioniq, North America 230616 and 231215: that software has no call to switch the phone.

## How it works

Phone Swap calls the same classes of the car's framework as the Device Connections screen: the Bluetooth connection manager for the phones and their order, the projection service for what each one can do, and the Android Auto and CarPlay managers for the one that runs. It listens to their events and reads the list again when one arrives, so there is no timer. A tap checks the phone once more and then makes the two calls the projection icon makes, `sendLastConnectionType` and `sendConnectPPFromBT`.

| Folder | |
| --- | --- |
| `app/src` | the app; `CarProjection` is everything that touches the car |
| `app/car` | signatures of the car's classes, to compile against; not in the app |
| `tests/car` | a simulated car, for trying the app on an emulator |
| `package` | the NEMESIS package, and the one place for the version |

## Build

With Python 3, JDK 21 and the Android SDK (platform 36, build tools 36.1.0):

```
python build.py --new-key
```

The packages land in `dist`. `ANDROID_HOME` and `JAVA_HOME`, or `--sdk` and `--jdk`, say where the tools are. `--new-key` makes a signing key of your own in `keys` the first time. The car only updates an app signed with the same key, so uninstall the released one before you install your own.

`python build.py --preview` builds the app with the simulated car into `build/preview`, for an Android 4.4 emulator. Never install that one in a car.

## License

[GPL-3.0](LICENSE)
