# 05 · Hardware validation and release documentation

**Objective** — Establish whether the complete bridge meets the original success criteria and prepare it for open-source use. **Dependencies** — [04](04-app-and-background.md).

| Task and objective | Components and deliverable | Depends on | Done when |
| --- | --- | --- | --- |
| Run automated verification | Gradle build, lint and JUnit report | Complete app | `./gradlew assembleDebug lintDebug testDebugUnitTest` passes. Coverage includes codecs, stale speed, session isolation and reconnect cancellation |
| Validate workout behavior | Manual report from Gara T50, Edge 50 Neo and Forerunner 970 | Installable build and paired watch | Treadmill pace changes are reflected on Garmin and a structured Garmin Coach workout evaluates the externally supplied pace |
| Validate endurance and recovery | 90-minute screen-locked run, plus interruption tests | Working workout bridge | Record uptime, sample gaps, disconnects, recovery, phone battery use and stale-data behavior |
| Document setup and prepare release | README, compatibility notes and MIT license review | Hardware results | A new user can build or install, grant permissions, select the treadmill, pair the sensor, verify pace and stop the bridge. Document limitations and keep local settings and secrets out of release artifacts |

When another FTMS treadmill or Android phone is available, repeat discovery, subscription, and simultaneous-role checks. Record results by model and OS or firmware version. The first hardware set remains the initial release gate.

## Hardware checklist

- Record firmware, Android version, app revision, sensor source and calibration settings. Compare stable treadmill speeds of 6, 8, 10, 12 and 14 km/h with Garmin paces near 10:00, 7:30, 6:00, 5:00 and 4:17 min/km respectively. Record measured lag and display rounding.
- Run a structured Coach workout with deliberate changes across the target band. Capture the on-watch response and compare recorded pace, cadence and distance with the treadmill and the cadence findings from milestone 03. Record any prior Coach workout setup separately from operation of the offline bridge.
- Measure treadmill and Garmin distance over the same start/stop interval before using Calibrate & Save. Suggested initial tolerance is the greater of 100 m or 3% of treadmill-reported distance, subject to agreement before the run. Record actual error, resets, gaps and source settings.
- Run at least 90 minutes continuously with the phone screen locked. Separately test treadmill and Garmin disconnects, a normal belt stop and each Stop path. Verify the bridge does not continue reporting stale speed.
- Review the treadmill client write paths. Verify that subscription configuration is the only treadmill write required and there are no commands for speed, incline or motor operation.

Use pass, fail or pending for each criterion in the initial brief and attach evidence to the result. Keep release readiness pending while any required hardware criterion lacks evidence.
