# chalk.

A simple workout timer for Android. For Time, AMRAP, EMOM (standard, alternating, Death by), Tabata (classic or your own intervals), Mix (chain timers together), Stopwatch and Countdown.

The timer keeps running and beeping with the screen locked, and shows a notification while it runs. You can add a round or a lap from the notification.

- No ads, no analytics, no trackers, no accounts.
- Your workout log is stored on the phone only.
- The app only goes online when you tap **Check for updates** in Settings. It then asks GitHub for the latest release. Nothing else is ever sent.

## Install

Download the latest `chalk-x.y.z.apk` from [Releases](../../releases) and install it.

If your phone blocks installing apps from outside the Play Store (for example with Advanced Protection on), install from a computer with USB debugging:

```
adb install -r chalk-x.y.z.apk
```

Each release has a `.sha256` file so you can check the download.

## Build it yourself

Needs JDK 17 and the Android SDK (platform 35).

```
./gradlew assembleDebug
```

## Release

Push a tag like `v1.0.1`. GitHub Actions runs the tests, builds a signed APK and attaches it to a release.

The Poppins font is © The Poppins Project Authors, under the SIL Open Font License (see `FONT-LICENSE-OFL.txt`).
