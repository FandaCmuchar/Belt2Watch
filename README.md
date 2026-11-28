# Belt2Watch

Belt2Watch sends live treadmill pace to a compatible running watch through your Android phone. The phone reads the treadmill’s Bluetooth data and presents itself to the watch as a running sensor. You can also send a simulated pace when a treadmill connection is unavailable.

## Screenshots

<img src="docs/screenshots/treadmill.png" alt="Treadmill screen showing speed, distance, incline, and device selection" width="280"> <img src="docs/screenshots/simulation.png" alt="Simulation screen showing the pace dial and start button" width="280">

## Getting started

1. Open Belt2Watch and tap the **Treadmill** card to find and select your treadmill.
2. Tap **Running watch**, then use the watch’s sensor menu to add the bridge. Look for your phone’s Bluetooth name.
3. Tap **Start bridge** on the phone and start a treadmill activity on the watch. The watch should follow changes in treadmill speed.

To check a watch without a treadmill, open **Simulation**, set a speed or pace, and tap **Start simulation**. During an activity, change the value and tap **Apply speed**. For instance, going from 6 to 10 km/h should move the watch’s pace from about 10:00 to 6:00 min/km.

## Compatibility

- **Android phone** with Android 8.0 or newer and Bluetooth LE support for connecting to the treadmill and advertising as a sensor at the same time. The Motorola Edge 50 Neo running Android 16 is the tested phone.
- **Treadmill** that provides live speed via the Bluetooth Fitness Machine Service (FTMS). Live speed was verified on a TRINFIT Gara T50.
- **Watch** that accepts Bluetooth Running Speed and Cadence (RSC) as an indoor pace source. The Garmin Forerunner 970 was verified with live treadmill pace and with simulated pace in Garmin Coach. Other models need their own compatibility checks.

Belt2Watch runs offline. It reads treadmill data and sends pace to the watch. Speed and incline controls remain on the treadmill.

## Build from source

Open the project in Android Studio with Android SDK 36 and a JDK 17 Gradle runtime, or run the Gradle wrapper with those tools configured.

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

See the [feasibility results](milestones/feasibility-results.md) for hardware checks and known validation gaps. The project is available under the [MIT License](LICENSE).
