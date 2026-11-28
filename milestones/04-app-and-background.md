# 04 · App controls and background operation

**Objective** — Deliver a one-screen Android app that can run a user-started bridge with the screen locked. **Dependencies** — [03](03-live-bridge.md).

| Task and objective | Components and deliverable | Depends on | Done when |
| --- | --- | --- | --- |
| Build the main screen | Compose MainScreen and MainViewModel | BridgeState and discovery | Screen shows device selection, both connection states, speed, pace, optional distance/incline, errors and Start/Stop. Zero speed displays no finite pace |
| Own the session beyond the UI | BridgeService and notification channel with Stop action | Controller and explicit start from visible activity | Locking the phone or recreating the activity leaves a single session. Both Stop paths close both links and remove the notification |
| Recover from interruption | Reconnect policy, persisted device selection and specific error states | Service ownership and scan results | Selected device survives restart, reconnect retries are bounded in frequency, stop cancels retries, and permission and adapter changes are surfaced |
| Integrate diagnostics | Explicit diagnostic controls and mode indicator | Virtual sensor from milestone 01 | A user can test with no treadmill and can distinguish diagnostics from live bridging. Restart and recovery cannot enter diagnostics automatically |

Start the foreground service from the visible activity after BLE permission checks. Declare service type `connectedDevice` and permissions `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_CONNECTED_DEVICE`. Promote promptly and post a notification with a Stop action. Request `POST_NOTIFICATIONS` on API 33+ so the notification is visible in the drawer. Handle denial and keep the in-app Stop path usable. Use `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT` and `BLUETOOTH_ADVERTISE` as appropriate to each mode. If using `neverForLocation`, verify that scan filtering still lets the Motorola find the treadmill. Keep BLE ownership within the service and expose session state to the ViewModel.

Persist selection locally with a simple preferences store. If a saved address no longer resolves, rescan and ask for selection if the match is ambiguous. Reconnect only during an active live session, using one cancellable capped backoff loop for the selected treadmill. Pause retries when Bluetooth or required permissions are unavailable. Keep the Garmin server available while the treadmill link recovers, subject to the stale-data policy. On process termination, require a user start for a new bridge session. Evaluate Motorola battery settings only if screen-locked testing shows interruptions.

**Manual acceptance.** Lock and unlock the Motorola, toggle Bluetooth, deny notification permission, exercise Nearby devices denial/revocation, leave and reopen the UI, and stop from the notification. Confirm that errors are actionable and restarting starts exactly one session.

[Android foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types) · [Android Bluetooth permissions](https://developer.android.com/develop/connectivity/bluetooth/bt-permissions)
