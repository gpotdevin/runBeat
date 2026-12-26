# Garmin watch test plan

For direct runtime inspection of watch state and cadence, see [debugging.md](debugging.md).

## Scope

Test the Connect IQ data field in `garmin-watch/` and, when a phone is available,
its Garmin Android companion. The watch is a data field shown during an activity;
it controls the phone, not the watch's own audio player.

The authoritative watch target list is `garmin-watch/manifest-controls.xml`.
It contains 24 product IDs. `garmin-watch/monkey.jungle` is stale: it refers to
`manifest.xml` and includes products excluded by the controls manifest. Do not
use that file to decide test coverage or to rebuild the target matrix.

A product ID in the manifest is a build target, not evidence that a physical
watch is available. Every target must have an explicit build and test result;
missing hardware or simulator support must be reported as `BLOCKED` or `SKIP`,
never as a pass.

## Environment

- Repository: `C:\Users\guill\dev\runBeat-garmin-cadence-20s`
- Connect IQ SDK: `C:\Users\guill\dev\tools\Garmin\ConnectIQ\Sdks\connectiq-sdk-win-9.3.0-2026-10-20-95888f262`
- Developer key: `C:\Users\guill\dev\tools\garmin-build\developer_key.der`
- Existing helper scripts and device metadata: `C:\Users\guill\dev\tools\garmin-build`
- Android ADB: `C:\Users\guill\dev\tools\android-sdk\platform-tools\adb.exe`
- Phone `ae6e36e1` (Fairphone FP4, Android 15/API 35) is connected through
  ADB. It has owner user 0 and work profile user 10. Plain package/user
  commands can hit a user-10 `SecurityException`; use
  `adb -s ae6e36e1 shell pm list packages --user 0` or
  `adb -s ae6e36e1 shell cmd package list packages --user 0` instead.
  End-to-end watch tests still require a watch or Connect IQ simulator tether.
- Existing `.prg` files under `garmin-watch/build/` are generated artifacts,
  not evidence that the current source was tested. Rebuild them during the run.

## Supported product matrix

Run the build and simulator smoke tests for every row. Record the actual SDK
product support, CIQ version, display shape, touch capability, and input method;
do not infer them from the product name.

| Family | Product IDs |
|---|---|
| Forerunner 165 | `fr165`, `fr165m` |
| Forerunner 255 | `fr255`, `fr255m`, `fr255s`, `fr255sm` |
| Forerunner 265 | `fr265`, `fr265s` |
| Forerunner 955/965/970 | `fr955`, `fr965`, `fr970` |
| vivoactive | `vivoactive5`, `vivoactive6` |
| fēnix 7 | `fenix7`, `fenix7s`, `fenix7x` |
| fēnix 8 | `fenix8solar47mm`, `fenix8solar51mm`, `fenix843mm`, `fenix847mm` |
| epix | `epix2` |
| Venu | `venu2`, `venu3`, `venu3s` |

## Safety and authorization

- Do not edit watch or Android source code, change the manifest, commit, push,
  or create a release as part of testing.
- Do not print developer keys, signing credentials, or tokens.
- Do not purge the phone library or change user settings without a verified
  backup and explicit authorization. The watch tests should use a test track
  and restore any changed favorite, not-for-running, cadence, speed-correction,
  and playback state afterward.
- Stop playback and restore the original phone state at the end of each run.

## Test stages

### PRE — preflight

1. **PRE-01 Manifest and SDK:** Parse `manifest-controls.xml`; confirm exactly
   the 24 IDs above. Verify the SDK compiler, simulator, device metadata, and
   developer key are usable. Record versions and paths.
2. **PRE-02 Phone side:** Record the installed Garmin application ID and
   version for `garminDebug` and `garminRelease` when a phone is connected.
   Use the `--user 0` package-command form above on multi-user devices.
   Confirm simulator ADB mode is enabled only on the debug build.
3. **PRE-03 Safety:** Record the phone/watch state and complete a verified
   backup before any destructive phone test. If no backup is possible, omit
   destructive tests and report the blocker.

### BUILD — one row per product

For each product ID in the matrix:

1. Compile and package the current `manifest-controls.xml` source with the
   installed Connect IQ SDK. Use the SDK's documented `monkeybrains`/`monkeyc`
   invocation and the existing device-metadata override where required.
2. Require a successful exit code and a non-empty `<product>-controls.prg`.
   Save the compiler log and record warnings separately from errors.
3. If the SDK does not support a product, record `BLOCKED` with the compiler
   error. Do not silently substitute another product or use the stale jungle
   product list.

### SIM — simulator smoke and functional tests

Run these cases for every product supported by the simulator. If the simulator
cannot run a product, record `BLOCKED` for that product and continue with the
others. If a case requires manual GUI interaction, mark it `MANUAL`; do not
record it as `SKIP` or claim an automated pass.

1. **SIM-01 Launch and lifecycle:** Add the field to an activity data screen.
   Verify launch, show/hide, activity start, pause/resume, lap, stop, and
   restart. Check for crashes and for phone messages being sent after the field
   is closed.
2. **SIM-02 Layout and input:** Verify the field is readable on the actual
   square/round display. Check long title/artist/album text and marquee
   behavior. Exercise touch zones where supported; otherwise exercise the
   UP/DOWN/ENTER focus path and record the actual capability.
3. **SIM-03 State display:** With no RunBeat session, verify the no-playback or
   connection state. With a RunBeat session, verify title, artist/album,
   playing/paused state, position updates, and favorite color.
4. **SIM-04 Controls:** On a test track, exercise favorite toggle, cadence
   minus/plus, speed-correction toggle, 20-second average/set-target, FIX BPM,
   and mark-not-for-running. Verify the corresponding phone state and ack/error
   display. FIX BPM must send `cadence_avg`, update the track BPM, and reapply
   speed correction. Confirm cadence remains within 150–195 and restore test data.
5. **SIM-05 Cadence buffer:** Verify that zero/not-running samples are ignored,
   the average uses only the rolling 20-second window, and the average is
   plausible. If the simulator cannot inject activity cadence, mark this
   `MANUAL` or cover it with the existing unit tests; do not claim a device
   pass without evidence.
6. **SIM-06 Connection handling:** Disconnect or stop the phone/simulator
   endpoint where possible. Verify connecting, stale, and phone-not-connected
   states, recovery after reconnect, and no unintended playback commands while
   the phone source is `none`.
7. **SIM-07 Protocol robustness:** Where a message-injection harness is
   available, verify unknown commands/fields are ignored and malformed input
   does not crash the field. Otherwise mark this `SKIP` with the reason.

### E2E — phone and real hardware

Run only when the required endpoints are available:

1. Build and install the Garmin debug and release phone variants as authorized;
   record application ID, version name/code, and APK path.
2. For debug simulator mode, configure the Connect IQ simulator tether and
   ADB forwarding as described in `GarminCompanionManager`; verify the phone
   and watch discover one another.
3. Repeat the state, control, lifecycle, and connection cases above through the
   real phone companion. Include play/pause and source-`none` gating where the
   current watch UI exposes them; do not claim unexposed UI controls were
   tested.
4. On available physical watches, repeat launch, layout, touch/button input,
   cadence, and connection tests. Record the physical product and firmware.
   Products without hardware remain `BLOCKED` or `SKIP` in the hardware column.

## Reporting and acceptance

Save generated reports and logs under `garmin-watch/build/test-results/` (or
the assigned agent's scratchpad), not in source control. Use a result table
with at least:

```text
Product | Build | Simulator | Hardware | Test ID | Result | Evidence | Notes
```

Use `PASS`, `FAIL`, `SKIP`, `MANUAL`, or `BLOCKED` with a reason. Return:

- one row for every one of the 24 product IDs;
- build, simulator, and hardware coverage kept separate;
- counts by result and all failure/blocker details;
- report path and final phone/watch state restoration status.

The run is complete only when every product has an explicit build result and
an explicit simulator or hardware result/blocker. A green build alone is not
a functional test pass.
