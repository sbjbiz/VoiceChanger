<p align="center">
  <img src="docs/icon.svg" width="96" height="96" alt="Voice Changer icon: five black voice bars on a light tile">
</p>

<h1 align="center">Voice Changer</h1>

<p align="center">Change your voice live in games, app calls and voice recorders.<br>23 voices. No root. The mic opens only while another app is listening.</p>

<p align="center"><a href="https://github.com/sbjbiz/VoiceChanger/releases/latest">Download the latest APK</a></p>

## Voices

| Group | Voices |
| --- | --- |
| Pitch | Deep, High, Chipmunk, Giant, Kid |
| Characters | Monster, Robot, Alien, Ghost, Demon |
| Places | Echo, Cave, Hall, Underwater |
| Devices | Radio, Telephone, Megaphone, 8-bit |
| Fun | Wobble, Choir, Autotune |
| Natural | Female, Male |

Female and Male move the pitch but keep the shape of your voice, so they sound like another person instead of a cartoon. Autotune snaps your pitch to the nearest note.

## How it works

Android lets an app feed sound into another app's microphone only if it has debugging access. Voice Changer gets that once, by pairing with the phone's own Wireless debugging over 127.0.0.1. It then starts a small voice engine that keeps running by itself until the phone restarts.

The engine checks five times a second whether another app is recording. When one starts, it opens the mic, changes your voice and hands the result to that app. About half a second after the app stops, the mic closes again. The app itself has no microphone permission.

Your voice stays on the phone. The only network traffic is to 127.0.0.1, plus a local lookup to find the debugging port.

## Setup

1. Turn on Developer options: Settings › About phone › Software information, then tap Build number 7 times.
2. In Voice Changer, tap Open Wireless debugging, then Pair device with pairing code. Type the 6 digits into the notification that appears, so the pairing dialog stays open.
3. The engine starts on its own. Turn the voice on and pick one.

You can also switch voices from the notification or the Quick Settings tile without leaving the game.

After a restart, the app turns Wireless debugging back on and starts the engine once you're on Wi-Fi. You can turn that off in Settings.

## What it can't do

Normal phone calls over the SIM can't be changed. Their audio goes through the modem, which no app can reach without root.

In calls, wear headphones. Otherwise the other person's voice comes out of the speaker, goes back into the mic, and they hear an echo.

## Build

Every push to `main` builds the APK on GitHub and attaches it to the release for the version in `gradle.properties`. Signing needs two repository secrets, `KEYSTORE_B64` and `KEYSTORE_PASSWORD`. Without them the build still runs, but nothing is published.

The engine in `engine/` is plain Java. `engine/build.sh` compiles it with javac and d8, runs every voice on a test tone (`engine/check/FxCheck.java`), and the app ships the result as an asset.

## Credits

Made by sbjbiz, with Claude.

## License

Apache License 2.0, see `LICENSE`. Some files come from other open-source projects, listed in `NOTICE.md` as their licenses require.
