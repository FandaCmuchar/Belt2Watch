# 03 · Live protocol bridge

**Objective** — Send real treadmill speed to Garmin and handle missing data and reconnects predictably. **Dependencies** — [01](01-garmin-proof.md) and [02](02-ftms-client.md).

| Task and objective | Components and deliverable | Depends on | Done when |
| --- | --- | --- | --- |
| Route measurements | BridgeController, BridgeState and timestamped samples | Both BLE endpoints | Fresh speed reaches subscribed clients with no added smoothing. Diagnostic values remain isolated from live sessions |
| Define stale behavior | Freshness timeout, disconnect transition and fake-clock tests | Measured treadmill notification intervals | True zero reaches Garmin. On missing data, the bridge clears pending speed and suppresses further measurements until fresh input arrives |
| Resolve cadence and distance | Recorded watch comparison and policy for each field | Garmin proof and real FTMS data | Tests show the chosen behavior for cadence, session resets and reconnects, or the remaining limitation is documented |
| Validate end-to-end timing | On-device timestamp log and watch observations | Live bridge | Watch pace tracks the treadmill across the brief’s speed steps and both BLE links stay active |

Use a coroutine scope owned by the active session. Serialize session commands and BLE events. Expose `StateFlow<BridgeState>` with session mode, separate treadmill and Garmin connection states, an optional fresh measurement, and a user-readable fault. Keep elapsed-realtime timestamps for speed freshness. Carry fresh speed and optional metric updates through the controller to the encoder. On treadmill disconnect, expire the last sample immediately. On silence, expire it after an interval based on measured cadence of notifications, including gaps at normal stops. Prevent stale events from a closed session from populating a new session. A Garmin disconnect leaves treadmill reception active. Clear that client's pending output and resume with fresh data only after it subscribes again.

Test whether Garmin resumes wrist pace or retains its last display when notifications stop. Treat that as observed watch behavior and document it. Test zero cadence while moving and inspect both live and recorded cadence. Use measured cadence only if a valid source exists. If the watch accepts the mandatory zero byte and the tradeoff is acceptable, document the value and its effect. If zero cadence blocks the core use case, revisit the feasibility decision. Evaluate speed-only distance first. Compare it with a separate trial using RSC total distance if the treadmill supplies it and the watch can use it. If enabled, implement the SIG units, feature flags and any required Control Point behavior. Define a monotonic cumulative policy for source resets and reconnects, with test cases for session boundaries. Record which distance policy ships and why.

**Manual acceptance.** Record time from FTMS callback to notification enqueue/completion separately from watch display settling time. Use the expected pace table in the brief. Test belt stop, treadmill loss and Garmin reconnect, and verify the scheduled stale-data cutoff with timestamps.
