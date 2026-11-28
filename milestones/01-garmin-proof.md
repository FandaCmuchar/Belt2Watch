# 01 · Virtual sensor and Garmin proof

**Objective** — Demonstrate that the Motorola can supply pace to the Forerunner 970 during a treadmill Garmin Coach workout. **Dependencies** — [00](00-feasibility.md).

| Task and objective | Components and deliverable | Depends on | Done when |
| --- | --- | --- | --- |
| Encode test measurements | Plain Kotlin RscEncoder and JUnit fixtures for 0, 6, 10 and 12 km/h, flags, cadence byte and optional fields | SIG RSC Service and Profile | Fixtures assert flags and exact bytes independently of the encoder |
| Expose a minimal sensor | RscServer, RscAdvertiser and a diagnostic screen with explicit start, stop and speed selection | Encoder and permissions | A second BLE client discovers the service, reads its features, subscribes, receives valid measurement bytes, and can unsubscribe and reconnect |
| Prove external pace and Coach use | Manual hardware record for pairing, pace, Coach prompts and watch settings | Working diagnostic sensor and a prepared Coach workout | Watch subscribes, displayed pace follows deliberate speed changes while the watch is still, and Coach responds to changes that cross its target range |
| Probe simultaneous BLE roles | Minimal treadmill client probe alongside the diagnostic peripheral | Working watch link and treadmill in range | Motorola receives actual treadmill FTMS notifications while Garmin stays subscribed and continues to receive diagnostic RSC notifications |

Start with the Nearby devices runtime permissions `BLUETOOTH_ADVERTISE` and `BLUETOOTH_CONNECT`, plus `BLUETOOTH_SCAN` for the central probe. Open the server with `BluetoothManager.openGattServer`. Register RSC service `0x1814`, Measurement `0x2A53` with Notify and CCCD `0x2902`, and readable Feature `0x2A54`. Apply Sensor Location `0x2A5D` and any conditional Control Point requirements according to the selected SIG features and profile. Start connectable legacy advertising with the service UUID after `onServiceAdded` succeeds. Fit a recognizable name in the advertising data or scan response using supported Android fields. Avoid changing the phone-wide Bluetooth name just for the experiment.

Track subscriptions per connected client. Validate supported reads, offsets and CCCD writes, send responses when requested, and clear state on disconnect. Use the byte-array notification API and serialize sends using `onNotificationSent`, retaining only the latest pending measurement. Log synchronous errors and callbacks. Stop advertising, cancel connections and close the GATT server on stop.

Encode speed as little-endian unsigned 16-bit `round(kmPerHour / 3.6 * 256)`. Validate range and retain the mandatory unsigned cadence byte. Keep stride length and total distance off initially. Zero cadence is an explicit test input. The bridge has no cadence measurement in this mode. Observe whether Garmin accepts speed with zero cadence and what it displays and records when the user is moving. Keep diagnostic mode visibly labeled and require explicit activation.

**Manual gate.** Record phone Android and watch firmware, sensor settings and calibration, GATT callbacks, entered speeds, watch pace and Coach target response. Apply 6, 10 and 12 km/h for long enough to observe Garmin’s display settling near 10:00, 6:00 and 5:00 min/km. Disconnect the diagnostic sensor as a control. Use the simultaneous-role test to check whether either link drops when the other starts. Mark the gate passed only when pace, Coach response and concurrent operation are demonstrated. Record unresolved cadence effects and hold subsequent implementation if the gate fails. Use milestone 00 fallbacks to isolate the failure.

[Android GATT server](https://developer.android.com/reference/android/bluetooth/BluetoothGattServer.html) · [RSC Service](https://www.bluetooth.com/specifications/specs/running-speed-and-cadence-service/) · [RSC Profile](https://www.bluetooth.com/specifications/specs/running-speed-and-cadence-profile-1-0-1/)
