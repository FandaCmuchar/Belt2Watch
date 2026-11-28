# 00 · Feasibility and development setup

**Objective** — Prepare a reproducible Android setup and define the experiments that decide whether this bridge is viable. **Dependencies** — [Initial brief](init_plan.md). Follow with [01](01-garmin-proof.md) → [02](02-ftms-client.md) → [03](03-live-bridge.md) → [04](04-app-and-background.md) → [05](05-validation.md).

| Task and objective | Components and deliverable | Depends on | Done when |
| --- | --- | --- | --- |
| Establish the toolchain | Android Studio stable, Empty Activity with Kotlin and Compose, one Android app module, Gradle Kotlin DSL and wrapper, Android SDK and Studio-managed compatible JDK | Check the Motorola's installed Android version | Build with `./gradlew assembleDebug`, run the app on the Motorola using USB debugging, and capture Logcat. Record SDK and toolchain versions |
| Confirm the wire contracts | Implementation notes for FTMS Treadmill Data and RSC Service/Profile | Bluetooth SIG sources below | Record section references, field order and units, conditional characteristics, advertising and security requirements, and independent test vectors |
| Check peripheral capability | Phone capability probe and test log | Debug app and Nearby devices approval | Record Android build, BLE advertiser availability, advertising callback result and GATT server availability |
| Prepare Garmin checks | Hardware test matrix with watch firmware, pairing menus, pace/distance settings and calibration options as actually observed | Forerunner 970 owner’s manual and physical watch | Tests distinguish discovery, connection, notification subscription, live pace and Garmin Coach pace evaluation |

## Stack and scope

Use Kotlin with native Android BLE. The phone needs both GATT roles, connectable advertising, and a foreground service. Native APIs give direct access to the callbacks and status codes that will matter during debugging. Java can use the same APIs. Kotlin gives concise data models, coroutines, and straightforward Compose integration. Flutter or React Native could provide the screen, but would add a plugin or native Android module for the BLE behavior that determines feasibility. Python is useful for offline fixture analysis if needed.

Android Studio is the IDE. Gradle builds and runs tests, including from the terminal. Use JUnit for protocol tests on the development computer and the physical phone for radio behavior. Set an initial minimum SDK of 33 if the target phone meets it, so the app can use the byte-array GATT APIs directly. Choose and pin compatible compile and target SDK versions during setup. Confirm support before committing to a broader device range.

Keep `ble/ftms`, `ble/rsc`, `bridge`, `model`, `service`, and `ui` in one module. Protocol codecs use plain Kotlin. The session controller owns the bridge policy and publishes immutable state with StateFlow. The MVP is offline, read-only toward the treadmill, and needs no backend, app accounts or Garmin SDK. Treat Garmin Coach as a watch-side workflow with its usual setup.

The Gara T50, Edge 50 Neo and Forerunner 970 are the first validation setup. Use standard FTMS and RSC discovery, Android runtime capability checks, and observed device features so other compatible treadmills, Android phones and watches can be used without code changes. Report missing capabilities explicitly and document tested combinations.

## Evidence and go/no-go

The brief reports that nRF Connect received FTMS notifications from the TRINFIT Gara T50. Garmin documents indoor foot-pod pace and distance and lists Bluetooth and ANT+ sensor connectivity generally. Generic RSC support, use during Coach, unavailable cadence behavior and Motorola dual-role operation remain hardware questions. BLE version alone gives insufficient evidence of simultaneous roles. Verify simultaneous operation in milestone 01 before proceeding beyond the proof of concept.

If the Motorola cannot sustain both roles, repeat the same proof on another Android phone with verified peripheral support to isolate the phone. If the Forerunner rejects a SIG-verified RSC peripheral, use a known compatible sensor if available to isolate watch settings. Consider a documented alternative sensor protocol or an external ANT+ bridge only as a separate feasibility decision after the RSC results are recorded.

Sources

- [Android Studio](https://developer.android.com/studio)
- [Android Bluetooth permissions](https://developer.android.com/develop/connectivity/bluetooth/bt-permissions)
- [FTMS 1.0.1](https://www.bluetooth.com/specifications/specs/fitness-machine-service-1-0-1/)
- [RSC Service 1.0.1](https://www.bluetooth.com/specifications/specs/running-speed-and-cadence-service/)
- [RSC Profile 1.0.1](https://www.bluetooth.com/specifications/specs/running-speed-and-cadence-profile-1-0-1/)
- [Garmin Forerunner 970 wireless sensors](https://www8.garmin.com/manuals/webhelp/GUID-025D75CF-3445-49E1-8D81-1AA74AB4E00F/EN-US/GUID-1E3CECCF-0343-431C-95F0-5716E0341C75.html)
