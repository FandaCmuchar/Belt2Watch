# Feasibility results

- The Linux BLE adapter discovered and connected to the Gara T50 (advertised name pattern `FS-XXXXXX`) and resolved Fitness Machine Service `0x1826`, Feature `0x2ACC` and Treadmill Data `0x2ACD` with a CCCD. A later connection attempt returned `le-connection-abort-by-local`. A subsequent scan reported RSSI of −100 dBm and a short-lived connection. Live packet capture remains pending. Discovery used the observed name and address only for the bench test.
- The Bluetooth SIG RSC Service 1.0.1 conformance statement lists speed and cadence as mandatory. Sensor Location is optional for a single fixed location. SC Control Point is excluded when cumulative distance, calibration, and multiple locations are all unsupported. The prototype uses fixed features, no optional distance or stride length, and an explicit diagnostic zero cadence. [RSC Service conformance statement](https://files.bluetooth.com/wp-content/uploads/dlm_uploads/2025/08/RSCS.ICS.p4ed2.pdf)
- Treadmill Data can span notifications. Instantaneous speed is carried when More Data is clear. Use the GATT Supplement field table and the FTMS data-record rules for the eventual decoder. [FTMS test suite](https://files.bluetooth.com/wp-content/uploads/dlm_uploads/2024/10/FTMS.TS_.p6.pdf) · [GATT Supplement](https://btprodspecificationrefs.blob.core.windows.net/gatt-specification-supplement/GATT_Specification_Supplement.pdf)
- The prototype uses Android API 33 minimum, SDK 35, Gradle 8.13, AGP 8.13.2, Kotlin 2.2.21 and JDK 17. Open the repo in Android Studio or use the Gradle wrapper with an SDK and JDK 17 configured. Build with `./gradlew assembleDebug testDebugUnitTest lintDebug`.

Debug build, encoder unit test, and Android lint passed on Linux. The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. Installed and launched over USB ADB on the Motorola Edge 50 Neo running Android 16 (API 36). The prototype reported successful RSC advertising at the 10 km/h preset.

## Hardware procedure

1. Connect the Motorola over USB with debugging enabled and authorize the computer. Record installed Android and Garmin firmware versions. Install the debug APK, open TreadmillBridge and tap **Start sensor**. Grant Nearby devices permissions and confirm **Advertising RSC**. Keep the app active for this foreground-only test.
2. Look for the phone’s Bluetooth name when adding a sensor on the Garmin. If it is absent, use a BLE scanner to confirm that `0x1814` is advertised and a BLE client can subscribe to `0x2A53`. Disconnect the scanner before trying Garmin again.
3. Confirm the watch subscribes. Open a treadmill activity and, with the watch still, apply 6, 10, and 12 km/h. Record whether live pace settles near 10:00, 6:00, and 5:00 min/km. Check what changes when the diagnostic sensor stops.
4. In a treadmill Garmin Coach workout, choose speeds on either side of the target band. Record the displayed pace and whether Coach prompts follow it. Also compare live and recorded cadence while moving with the sensor connected.
5. While Garmin is subscribed, tap **Scan for treadmill** and select the detected treadmill. Leave other treadmill clients disconnected. Verify that the app counts FTMS packets while Garmin continues following changes in the simulated speed. The two links are independent in this test.
6. Record each result as pass, fail, or pending. Milestone 01 passes once pace, Coach behavior and concurrent connections are demonstrated. See [the proof-of-concept milestone](01-garmin-proof.md) for failure isolation.

Garmin discovery, connection and live pace in a standard treadmill activity passed in the owner’s hardware test. The owner changed the simulated speed and observed corresponding changes on the Forerunner 970. Android also logged a successful BLE connection. The exact pace readings and Garmin firmware version were not recorded.

The owner confirmed that Garmin Coach followed manually selected diagnostic speeds.

Android Logcat independently showed live treadmill notifications arriving about once per second, including a captured 10.50 km/h sample used in the decoder test. The live prototype adds explicit input selection. Its 3.5-second freshness limit is provisional and based on this capture. The owner confirmed that the updated prototype forwarded live treadmill speed through the Motorola to the Garmin. This passes the simultaneous BLE link check and completes the core feasibility gate.

Remaining hardware validation includes live treadmill pace during a Garmin Coach workout, cadence behavior, distance accuracy, stale-data and reconnect behavior, and a 90-minute screen-locked run.

The owner also reported connecting to a second treadmill using the app. Its model and whether live pace reached Garmin were not recorded.
