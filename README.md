# Voice Changer

A small Android app that changes your voice live, in games, app calls and voice recorders. 23 voices, from Deep and Robot to Cave, Radio and a formant-kept Female and Male.

Made for a Samsung Galaxy S26 Ultra. Other phones on Android 12 or later may work.

## How it works

Android lets only apps with debugging access feed sound into another app's microphone. Voice Changer pairs once with the phone's own Wireless debugging, over 127.0.0.1, and uses it to start a small voice engine as the shell user. The engine then runs by itself until the phone restarts.

The engine does not keep the mic open. It checks every 200 ms whether another app is recording. Only then does it open the mic, change the voice and hand the result to that app. When the app stops recording, the mic closes again.

- Works in: games (Free Fire, PUBG Mobile and others), WhatsApp, Messenger, imo, Discord and Telegram calls, voice recorders
- Does not work in: normal SIM phone calls. Their audio goes through the modem, which no app can change without root
- Nothing leaves the phone. The only network use is 127.0.0.1 and finding the debugging port on the local network

## Setup

1. Turn on Developer options (Settings › About phone › Software information, tap Build number 7 times)
2. Open the app, tap Open Wireless debugging, then Pair device with pairing code, and type the 6 digits into the notification
3. The engine starts. Turn the voice on and pick one

After a restart the app turns Wireless debugging back on and starts the engine once you are on Wi-Fi.

## Build

The release workflow builds the APK on every push to `main` and attaches it to the release for the version in `gradle.properties`. It needs two repository secrets, `KEYSTORE_B64` and `KEYSTORE_PASSWORD`.

The engine in `engine/` is plain Java compiled by `engine/build.sh` with javac and d8, and shipped inside the APK as an asset.

## Credits

By sbjbiz, with Claude.

Built on code from:

- [JemRec](https://github.com/jemcik/JemRec) by Yevhen Yemchynskyi, Apache License 2.0: the self-pairing approach
- [scrcpy](https://github.com/Genymobile/scrcpy) by Genymobile, Apache License 2.0: `FakeContext`, `Workarounds` and wrappers in `engine/`
- [libadb-android](https://github.com/MuntashirAkon/libadb-android) by Muntashir Al-Islam, GPL-3.0-or-later or Apache-2.0: in `libadb/`
- [Inter](https://github.com/rsms/inter), SIL Open Font License 1.1

Licensed under the Apache License 2.0. See `LICENSE` and `NOTICE.md`.
