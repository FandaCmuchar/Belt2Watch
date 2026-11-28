# 02 · Read and decode treadmill data

**Objective** — Discover the TRINFIT treadmill and receive verified read-only FTMS measurements. **Dependencies** — [01](01-garmin-proof.md) hardware gate passed.

| Task and objective | Components and deliverable | Depends on | Done when |
| --- | --- | --- | --- |
| Discover selectable treadmills | FtmsClient scan results and manual selection | Scan permission and enabled adapter | Motorola finds the target with no hardcoded address. Scan deduplicates results and stops on selection, timeout or cancellation |
| Subscribe to treadmill data | Callback-driven GATT connection and status | Selected device | Discover FTMS `0x1826`, optionally read Feature `0x2ACC`, and receive `0x2ACD` after successful local notification setup and CCCD write |
| Decode and validate payloads | FtmsDecoder, TreadmillData and JUnit fixtures | SIG FTMS Treadmill Data definition | Tests cover baseline and optional fields, More Data, signed values, little endian, truncation and valid zero speed |
| Compare against hardware | Diagnostic readout and representative packet fixtures | Client and decoder | User matches stable-speed readings against the treadmill console and records which optional metrics are available |

Use advertised FTMS UUIDs as hints. Offer a bounded scan without the UUID filter for devices that omit it from advertisements, then confirm FTMS via GATT discovery. Serialize client operations, check initiation results and callback status, and apply timeouts to connection, discovery and descriptor operations. Keep each connection's callbacks tied to that connection. Close GATT on failure or cancellation. Allow the CCCD write used for subscription. Keep the FTMS Control Point and proprietary FitShow service outside the write path.

Suggested codec boundary is `decode(payload: ByteArray): DecodeResult` with decoded fields or a structured error. Model optional values as nullable, with explicit units in names such as `speedKmh`, `distanceMeters`, `inclinePercent` and `elapsedSeconds`. Parse the 16-bit flags and all indicated fields in the spec order, including the full size of fields the app skips. More Data set means instantaneous speed is absent in that packet. Handle split notifications according to the spec and observed device behavior. A packet with no speed cannot refresh speed freshness. Decode speed at 0.01 km/h, distance as unsigned 24-bit meters, and inclination as signed tenths of a percent. Preserve the distinction between absent speed and true zero. Bounds-check each read and keep malformed packets out of bridge state.

Use Linux BlueZ to capture FTMS notifications as decoder fixtures when a treadmill is within PC range. Treat device names as display labels, discover by service and characteristic, and handle missing optional data per device. Repeat integration validation on Android.

**Manual acceptance.** Capture packets at stop and several steady speeds, preferably 6, 8, 10, 12 and 14 km/h where feasible. Compare reported distance and incline if present. Record actual notification intervals, including at a normal treadmill stop, and capture reconnect or reset behavior for milestone 03.

[FTMS 1.0.1](https://www.bluetooth.com/specifications/specs/fitness-machine-service-1-0-1/) · [Android BluetoothGatt](https://developer.android.com/reference/android/bluetooth/BluetoothGatt)
