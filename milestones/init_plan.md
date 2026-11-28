# TreadmillBridge – Android BLE Treadmill to Garmin Bridge

## 1. Project overview

The goal is to develop a lightweight native Android application that acts as a Bluetooth Low Energy (BLE) bridge between a treadmill and a Garmin smartwatch.

Garmin watches typically estimate indoor running speed and distance using their internal accelerometer and wrist movement. This can result in significant inaccuracies, especially during structured workouts and interval training.

The application should receive real-time speed and other available metrics directly from the treadmill and expose them to the Garmin watch by emulating a compatible external running sensor (Foot Pod).

The primary motivation is to improve pace accuracy during Garmin Coach workouts and eliminate incorrect pace warnings caused by wrist-based speed estimation.

## 2. Target hardware

### Treadmill

- Model: TRINFIT Gara T50
- Bluetooth device name pattern observed on the test unit: `FS-XXXXXX`
- Bluetooth LE connectivity
- Supports the standard Fitness Machine Service (FTMS)
- Also exposes a proprietary service, presumably related to FitShow

### Smartphone

- Model: Motorola Edge 50 Neo
- Operating system: Android
- Bluetooth 5.3
- Native ANT+ support is not confirmed and is likely unavailable.

### Smartwatch

- Model: Garmin Forerunner 970
- Supports external running sensors
- Must receive real-time speed data during treadmill activities, including structured Garmin Coach workouts.

The application should ideally support other FTMS-compatible treadmills and compatible Garmin watches in the future.

## 3. Verified findings

The treadmill has already been manually inspected using nRF Connect for Android.

The following GATT services were discovered:

| Service | UUID |
|---|---|
| Generic Access | `0x1800` |
| Device Information | `0x180A` |
| Unknown Service | `0xFFF0` |
| Fitness Machine Service | `0x1826` |

The following has been experimentally confirmed:

- The treadmill can be discovered using BLE scanning.
- The smartphone can establish a BLE connection.
- The treadmill exposes the standard FTMS service.
- Live treadmill data can be received through notifications.
- Received data changes when the treadmill speed changes.

The treadmill does not expose the Running Speed and Cadence Service (`0x1814`) in its discovered GATT services.

Therefore, a protocol conversion layer is required unless another compatible direct connection method is discovered.

## 4. Proposed architecture

The Android application should simultaneously operate as:

1. A BLE Central and GATT Client connected to the treadmill.
2. A BLE Peripheral and GATT Server exposing a virtual running sensor to the Garmin watch.

Data flow:

```text
TRINFIT Gara T50
        |
        | BLE FTMS
        v
Android FTMS Client
        |
        v
FTMS Packet Decoder
        |
        v
Normalized Treadmill Data
        |
        +------> User Interface
        |
        v
RSC Packet Encoder
        |
        v
Android BLE GATT Server
        |
        | BLE RSC
        v
Garmin Forerunner 970
```

The application should act as a passive data bridge. It should not control treadmill speed, incline, or motor operation.

## 5. Bluetooth protocols

### Input: Fitness Machine Service (FTMS)

Relevant UUIDs:

| Service or characteristic | UUID |
|---|---|
| Fitness Machine Service | `0x1826` |
| Fitness Machine Feature | `0x2ACC` |
| Treadmill Data | `0x2ACD` |

The application should subscribe to Treadmill Data notifications and decode incoming packets according to the official Bluetooth SIG specification.

Potentially available metrics include:

- Instantaneous speed
- Average speed
- Total distance
- Inclination
- Elapsed time
- Energy expenditure
- Heart rate

Not all fields are necessarily supported by the target treadmill.

The decoder must correctly handle flags, optional fields, little-endian encoding, signed values, truncated packets, and unit conversions.

### Output: Running Speed and Cadence (RSC)

Relevant UUIDs:

| Service or characteristic | UUID |
|---|---|
| Running Speed and Cadence Service | `0x1814` |
| RSC Measurement | `0x2A53` |
| RSC Feature | `0x2A54` |
| Sensor Location | `0x2A5D` |
| Client Characteristic Configuration Descriptor | `0x2902` |

The application should emulate a standards-compliant BLE running sensor.

The exact required characteristics, descriptors, advertising parameters, and feature flags must be determined from the official Bluetooth specifications and Garmin compatibility requirements.

### Speed conversion

FTMS instantaneous speed uses a resolution of 0.01 km/h.

RSC instantaneous speed uses a resolution of 1/256 m/s.

The conversion can be expressed as:

```text
speed_mps = speed_kmh / 3.6
rsc_speed_raw = round(speed_mps * 256)
```

The application must preserve the treadmill-reported speed without introducing unnecessary smoothing or artificial adjustments.

### Cadence handling

RSC Measurement contains a mandatory instantaneous cadence field, while the treadmill may not provide cadence data.

This is an unresolved technical issue.

Investigate how Garmin handles unavailable or zero cadence from an external sensor and whether wrist-based cadence can remain active independently of external speed measurements.

Do not silently fabricate cadence values.

### Distance handling

Investigate whether Garmin calculates distance by integrating speed or uses the optional RSC total distance field.

Prefer treadmill-reported distance when supported and compatible, while correctly handling session resets, reconnects, and cumulative distance semantics.

## 6. Functional requirements

### FR-01: Device discovery

- Scan for nearby BLE devices.
- Identify FTMS-compatible treadmills.
- Allow manual device selection.
- Remember the previously selected treadmill.
- Do not hardcode the target treadmill's Bluetooth address.

### FR-02: Treadmill connection

- Establish and maintain a BLE GATT connection.
- Discover available services and characteristics.
- Subscribe to FTMS notifications.
- Decode incoming data in real time.
- Handle connection failures gracefully.

### FR-03: Virtual running sensor

- Advertise a connectable BLE peripheral.
- Use a recognizable device name, such as `TreadmillBridge`.
- Expose the required RSC GATT services and characteristics.
- Allow Garmin to discover and connect to the virtual sensor.
- Support notification subscriptions.
- Transmit valid RSC measurements.

### FR-04: Real-time data bridging

- Convert incoming FTMS measurements into RSC measurements.
- Forward speed updates with minimal latency.
- Handle zero speed and treadmill stops correctly.
- Prevent stale speed values from being transmitted indefinitely.
- Handle treadmill and Garmin connections independently.

### FR-05: Connection management

- Automatically reconnect to the selected treadmill when appropriate.
- Allow Garmin to reconnect to the virtual sensor.
- Recover from temporary connection losses.
- Display connection states and meaningful error messages.
- Define safe behavior when treadmill data becomes unavailable.

### FR-06: Background operation

- Continue operating when the smartphone screen is locked.
- Use an Android foreground service when required.
- Provide a persistent notification while the bridge is active.
- Allow the user to stop the bridge from the notification.
- Handle Android battery optimization and Bluetooth permissions appropriately.

### FR-07: User interface

Create a simple, functional, single-screen interface containing:

- Treadmill selection
- Treadmill connection status
- Garmin connection or sensor subscription status
- Current speed in km/h
- Current pace in min/km
- Distance, if available
- Inclination, if available
- Start/Stop Bridge button
- Error messages and basic diagnostic information

The interface should remain minimal. Visual complexity is not a priority.

### FR-08: Diagnostic mode

Provide a diagnostic mode that allows the virtual running sensor to transmit manually selected or simulated speed values without a connected treadmill.

This mode is essential for testing Garmin compatibility independently of the FTMS implementation.

Diagnostic mode must be clearly indicated and must never activate automatically during a real workout.

## 7. Non-functional requirements

- Fully offline operation
- No backend
- No cloud services
- No user accounts
- No subscription requirements
- Minimal battery consumption
- Low communication latency
- Reliable operation during long running sessions
- Clean, modular, maintainable architecture
- Strong typing
- Unit-testable protocol encoding and decoding
- Minimal external dependencies
- No unnecessary architectural complexity
- No treadmill control commands
- MIT license

## 8. Suggested technology stack

| Technology | Purpose |
|---|---|
| Kotlin | Primary programming language |
| Jetpack Compose | User interface |
| Android Bluetooth LE API | BLE communication |
| Kotlin Coroutines | Asynchronous operations |
| StateFlow | Reactive application state |
| Android Foreground Service | Background operation |
| JUnit | Unit testing |
| Gradle Kotlin DSL | Build configuration |

Prefer native Android APIs over external Bluetooth frameworks unless there is a clear technical advantage.

Python is not required because native Android APIs provide better access to BLE peripheral functionality and Android lifecycle management.

## 9. Suggested project structure

```text
app/
  src/
    main/
      java/.../treadmillbridge/
        ble/
          ftms/
            FtmsClient.kt
            FtmsDecoder.kt
          rsc/
            RscServer.kt
            RscEncoder.kt
            RscAdvertiser.kt
        bridge/
          BridgeController.kt
          BridgeState.kt
        model/
          TreadmillData.kt
          ConnectionState.kt
        service/
          BridgeService.kt
        ui/
          MainScreen.kt
          MainViewModel.kt
        MainActivity.kt
    test/
      ...
```

This structure is illustrative. Adjust it where appropriate, but keep protocol logic independent from Android-specific communication and UI components.

Avoid introducing unnecessary abstraction layers or a multi-module architecture unless justified.

## 10. Recommended implementation phases

### Phase 0 – Feasibility and compatibility research

Before implementing the complete application, investigate:

- Whether Garmin Forerunner 970 supports standard BLE RSC sensors as external pace sources.
- Required GATT characteristics and advertising parameters.
- Whether Motorola Edge 50 Neo supports BLE peripheral advertising and simultaneous central/peripheral operation.
- Garmin sensor calibration and speed source settings.
- Cadence and distance handling.
- Relevant Android permissions and foreground service restrictions.

Distinguish verified facts from assumptions.

### Phase 1 – Virtual running sensor proof of concept

Implement a minimal BLE RSC peripheral that transmits a constant or manually configurable speed.

For example:

- 6 km/h
- 10 km/h
- 12 km/h

Verify on physical hardware that:

- Garmin discovers the virtual sensor.
- Garmin can connect to it.
- Garmin receives speed measurements.
- Garmin uses those measurements during a treadmill activity.
- Garmin Coach responds to the externally supplied pace.

This phase is the most important feasibility milestone.

Do not proceed with substantial application development until this compatibility has been demonstrated.

### Phase 2 – FTMS client

- Implement treadmill discovery.
- Establish a BLE connection.
- Subscribe to Treadmill Data notifications.
- Implement and unit-test the FTMS decoder.
- Display received speed and other supported metrics.
- Compare decoded values with the treadmill display.

### Phase 3 – Protocol bridge

- Connect the FTMS client to the RSC server.
- Implement unit conversions.
- Forward real-time speed updates.
- Verify simultaneous BLE connections.
- Handle stale data and treadmill stops.
- Investigate cadence and distance behavior.

### Phase 4 – User interface

- Implement the main application screen.
- Add connection status indicators.
- Display live metrics.
- Add device selection.
- Add bridge controls and diagnostic mode.

### Phase 5 – Reliability and background operation

- Implement foreground service support.
- Add reconnection logic.
- Persist treadmill selection.
- Handle Bluetooth being disabled.
- Handle permission changes.
- Test operation with the screen locked.
- Improve logging and error handling.

### Phase 6 – Testing and documentation

- Complete unit tests.
- Perform hardware integration tests.
- Validate structured Garmin Coach workouts.
- Document setup and pairing instructions.
- Document known compatibility limitations.
- Prepare the project for an open-source release.

## 11. Acceptance criteria

The project is considered successful when:

1. The Android application connects to the TRINFIT Gara T50.
2. It receives and correctly decodes real-time treadmill speed.
3. Garmin Forerunner 970 recognizes the application as a compatible external running sensor.
4. Garmin displays pace based on treadmill data rather than wrist movement.
5. Changes in treadmill speed are reflected on Garmin with minimal delay.
6. Garmin Coach evaluates workout pace using the external speed measurements.
7. Recorded distance is consistent with treadmill-reported distance within a reasonable tolerance.
8. The application operates reliably during a continuous running session of at least 90 minutes.
9. The bridge continues operating when the smartphone screen is locked.
10. Connection losses do not result in indefinitely transmitted stale speed values.
11. The application does not send commands that control the treadmill.

Suggested initial speed validation:

| Treadmill speed | Expected Garmin pace |
|---|---|
| 6 km/h | 10:00 min/km |
| 8 km/h | 7:30 min/km |
| 10 km/h | 6:00 min/km |
| 12 km/h | 5:00 min/km |
| 14 km/h | 4:17 min/km |

Allow for Garmin's internal pace smoothing and display rounding.

Accuracy refers to consistency with treadmill-reported speed, not independently measured physical belt speed.

## 12. Future extensions

These features are outside the initial MVP:

- Support for additional treadmill models.
- Multiple saved treadmill profiles.
- Configurable speed calibration.
- Advanced diagnostic logging.
- Raw BLE packet inspection and export.
- Connection statistics.
- Support for additional smartwatch manufacturers.
- Automatic bridge activation.
- Additional fitness protocol conversions.

The initial implementation should remain simple while allowing reasonable future extensions.

## 13. Instructions for the planning agent

Act as a senior Android software engineer with expertise in Bluetooth Low Energy and fitness communication protocols.

Based on this project brief, prepare a detailed, actionable implementation plan that another coding agent can follow.

Do not implement the application yet.

The plan should include:

- Technical feasibility analysis.
- Verification of relevant Bluetooth specifications.
- Investigation of Garmin compatibility.
- Recommended architecture and design decisions.
- Required Android APIs and permissions.
- Detailed component responsibilities.
- Data models and interfaces.
- BLE connection and notification lifecycle.
- Packet decoding and encoding requirements.
- Error handling and reconnection strategies.
- Foreground service implementation.
- Testing strategy.
- Hardware validation procedures.
- Ordered implementation tasks with dependencies.
- Acceptance criteria for each implementation phase.
- Technical risks and potential fallback solutions.

For each implementation task, specify its objective, expected deliverables, affected components, dependencies, and completion criteria.

Prioritize early validation of Garmin compatibility over building a polished application.

Do not assume that Garmin supports the proposed virtual sensor simply because it follows the Bluetooth RSC specification. Treat physical hardware validation as a mandatory feasibility gate.

Prefer the simplest reliable implementation. Avoid overengineering.

The final plan should be sufficiently detailed to allow an autonomous coding agent to implement the application incrementally, while clearly identifying milestones that require manual testing on the physical treadmill, smartphone, or smartwatch.
