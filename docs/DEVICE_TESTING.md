# Device testing procedure — debug builds over ADB

## Purpose and scope

Run a functional regression suite on the connected Android phone using the installed debug builds. The suite covers the functional requirements FR-001 through FR-010 and the recent library, CSV, BPM, speed-correction, permission, and UI fixes.

Do not claim coverage for requirements that are unsupported or pending:

- FR-011 streaming is not feasible for legal reasons.
- FR-012 export of modified music files is not done.
- Playlist repeat modes are pending.
- Pitch preservation, audio quality, and the <100 ms tempo-change latency requirement need an audio/instrumentation or manual listening test; UI automation alone cannot prove them.

## Environment and context

- Repository: `C:\Users\guill\dev\runBeat`
- Git Bash repository path: `/c/Users/guill/dev/runBeat`
- Device serial: `ae6e36e1`
- Device: Fairphone 4, product `FP4eea`, screen `1080x2340`
- ADB: `C:\Users\guill\dev\tools\android-sdk\platform-tools\adb.exe`
- In Git Bash, use `/c/Users/guill/dev/tools/android-sdk/platform-tools/adb.exe`.
- The phone is the development device. Both debug packages were installed previously; do not uninstall or reinstall either package during this suite.

| Flavour | Application ID | Debug APK |
|---|---|---|
| fdroid | `com.runBeat.run.audio.fdroid` | `app/build/outputs/apk/fdroid/debug/app-fdroid-debug.apk` |
| garmin | `com.RunBeat.run.audio` | `app/build/outputs/apk/garmin/debug/app-garmin-debug.apk` |

Record the actual installed version and compare it with `app/build.gradle` and `build-counter.txt`. Report a mismatch rather than updating the package silently.

Keep generated test reports, logs, and local screenshots out of source control. Do not include untracked screenshots or other local artifacts in test commits; screenshots are not required for functional testing.

Reference documents:

- `docs/REQUIREMENTS.md`
- `docs/UI_ARCHITECTURE.md`
- `docs/ID3_TAG_INTEGRATION.md`

## Safety and authorization

Clearing the library deletes Room database rows for the selected application ID; it does not delete the audio files. The fdroid and garmin packages have separate application data.

The user authorized library purging as part of this test suite. Before the first purge for each flavour:

1. Stop playback.
2. Export the current library through **Settings → Advanced → Export CSV**, or make a verified copy of the app database and preferences if the export UI cannot be automated.
3. Save the backup to a known location and verify that it exists and is non-empty. Record its path.
4. If a verified backup cannot be made, stop that flavour's destructive tests and report the blocker. Do not purge without a backup.

Record and restore the original settings for auto-scan, excluded not-for-running tracks, selected rhythm patterns, target cadence, and audio permission. Restore the original library after testing when possible. If restoration is not possible, report the backup path and the final device state explicitly.

Do not commit, push, create a release, cancel GitHub runs, install additional APKs, or modify application source code during the test run.

## Automation approach

Use ADB for device control and UI Automator for semantic UI inspection. Screenshots are optional visual evidence only; do not use image recognition as the test oracle.

Useful commands:

```bash
ADB=/c/Users/guill/dev/tools/android-sdk/platform-tools/adb.exe
$ADB -s ae6e36e1 devices -l
$ADB -s ae6e36e1 shell pm list packages | grep -i runbeat
$ADB -s ae6e36e1 shell uiautomator dump /sdcard/window.xml
$ADB -s ae6e36e1 exec-out cat /sdcard/window.xml
$ADB -s ae6e36e1 shell input tap X Y
$ADB -s ae6e36e1 shell input swipe X1 Y1 X2 Y2
$ADB -s ae6e36e1 shell input text TEXT
$ADB -s ae6e36e1 shell input keyevent KEYCODE_BACK
```

Parse the UI Automator XML for text, content descriptions, and bounds. Use those bounds for taps and swipes. If a Compose control is not exposed semantically, use a recorded coordinate or mark the step manual; do not infer success from a screenshot.

Clear logcat before each test group and use filtered output:

```bash
$ADB -s ae6e36e1 logcat -c
$ADB -s ae6e36e1 logcat -d -v brief | grep -E 'TrackRepository|LibraryViewModel|PlayerRepository|AndroidRuntime|FATAL EXCEPTION'
```

Do not capture unfiltered logcat; it can be very large. Use the player UI, media-session dumps where available, and `PlayerRepository` logs for playback state and speed. Use repository/view-model logs for scan and CSV behavior.

## Test data

Use known local audio files already accessible on the phone. Record their filenames, durations, metadata, and expected BPM. If format-specific fixtures are unavailable, mark the corresponding format test `SKIP` with the reason.

For CSV tests, create a small test CSV using the exported format:

```text
relativePath,fileName,title,artist,album,genre,bpm,notForRunning,isFavorite,filePath,durationMs
```

Include:

- One existing track with changed CSV metadata and a known BPM.
- One new track whose file is accessible.
- One new track whose file is inaccessible; it must be skipped.
- A quoted metadata value containing a comma.
- A duplicate/re-import case.

Use actual playable `content://` or `file://` URIs for accessible rows. Do not reuse stale URIs from another device without checking accessibility. Do not modify the original audio files or their ID3 tags; use a test copy if a write test is required.

## Test cases

Run the cases in the listed order for each flavour. Record `PASS`, `FAIL`, `SKIP`, or `MANUAL` with evidence and notes.

### Preflight and permissions

1. **PRE-01 — package and version:** Confirm the expected application ID is installed and record version name/code.
2. **PRE-02 — audio permission:** Record whether the required audio permission is granted. Restore its original state after permission tests.
3. **PRE-03 — backup:** Complete the backup requirement above before any clear operation.

### Library clearing and scanning

4. **LIB-01 — clear idle library:** Open Library → overflow → Clear Library and confirm. Verify that the library becomes empty, no audio files are deleted, and no automatic scan immediately repopulates it. Restart the app and verify that the empty state remains.
5. **LIB-02 — clear during active scan:** Start a manual scan and clear the library while it is running. Verify that the active scan is cancelled, no late rows appear, and the empty state remains. If the timing cannot be reproduced reliably, mark `MANUAL` and describe the attempt.
6. **LIB-03 — manual scan with permission:** With audio permission granted, use Library → overflow → Scan. Verify that accessible system tracks appear, metadata is merged correctly, and a second scan does not create duplicates. System scanning is allowed to read ID3 tags.
7. **LIB-04 — scan permission denied:** Revoke or deny audio permission through the app flow, then request a scan. Verify a friendly permission error, no scan, and no crash. Restore permission afterward.
8. **LIB-05 — manual scan remains available after CSV:** After a CSV import, verify that a manual system scan can still be started and merges tracks without duplicates.

### CSV import

9. **CSV-01 — import without permission:** Open **Settings → Advanced → Import CSV** without audio permission. Verify that permission is requested before the file picker and that denial prevents import with a clear error. Restore permission.
10. **CSV-02 — valid import without scanning:** Import the test CSV with permission granted. Verify that accessible rows are imported or updated, the inaccessible new row is skipped, and no system-library scan starts. Check logs for CSV import activity and absence of `Scanned system track` entries attributable to the import.
11. **CSV-03 — no ID3 reads during CSV import:** Verify from logs/instrumentation that CSV import does not open audio files for ID3 metadata. CSV title, artist, album, genre, and BPM must come from the CSV.
12. **CSV-04 — existing-track merge:** Verify that an existing track is matched by ID or filename, CSV metadata is updated, BPM is normalized to the valid stored range, and existing favorite/not-for-running values are preserved. The CSV `notForRunning` and `isFavorite` fields are exported but are not restored on import.
13. **CSV-05 — parsing and idempotence:** Verify quoted commas, malformed/empty rows, missing rows, and duplicate/re-import behavior. Re-importing must not create duplicate tracks or crash.
14. **CSV-06 — empty or inaccessible import:** Verify a clear error/no-tracks result and no automatic system scan.

### Playback and library features

15. **PLAY-01 — basic controls:** Play a track from the library. Verify that position advances, then test pause, resume, stop, next, previous, seek forward/backward, and slider seeking. Verify that there is no source-error card or crash.
16. **PLAY-02 — audio formats:** Test MP3, WAV, FLAC, AAC, and OGG when fixtures are available. For each available format, verify playback starts and position advances. Mark unavailable formats `SKIP`.
17. **PLAY-03 — playback errors:** Test a missing file, inaccessible URI, and permission loss. Verify a friendly error and no crash.
18. **PLAY-04 — queue and playlist behavior:** Test Play All, queue behavior, shuffle on/off, and automatic advance. Create, rename, and delete a playlist; add/remove tracks and export M3U where supported. Mark repeat-mode tests pending rather than passed.
19. **PLAY-05 — favorites and not-for-running:** Toggle favorite and not-for-running states. Verify favorites filtering and the setting that excludes not-for-running tracks from playback, in both setting states.
20. **PLAY-06 — search and filters:** Search for a track and verify that results and corresponding Artist/Genre filter options update. Test BPM-known, speed-factor, favorites, and not-for-running filters.
21. **PLAY-07 — background and OS integration:** Verify background playback and media-session play/pause/next/previous controls where available. Bluetooth controls require hardware and may be `SKIP` or `MANUAL`.

### BPM and speed correction

22. **BPM-01 — automatic detection:** Run automatic BPM detection on a known track. Verify that a plausible BPM is stored and displayed. Use a known-BPM fixture when available.
23. **BPM-02 — forced detection:** With an existing stored BPM, click Detect BPM and verify that detection is executed again and the displayed value can change. A failed detection must not silently return the old value.
24. **BPM-03 — manual BPM:** Test valid manual values at 60 and 190, invalid values outside that range, and tap-to-beat where available. Verify the error message and persistence behavior.
25. **BPM-04 — normalization:** Verify that stored values remain in the 60–190 range. Values above the range must be divided by an allowed integer factor rather than clipped to 200; invalid zero, negative, NaN, and infinite values must be rejected. Use unit/instrumentation evidence where device fixtures cannot produce these values.
26. **BPM-05 — ID3 write flow:** On a test copy only, verify the write-permission flow and TBPM write/read behavior. Do not write to the user's original tracks.
27. **SPEED-01 — correction off:** With speed correction off, verify playback speed is `1.0` and the track plays at normal speed.
28. **SPEED-02 — correction on:** With a known BPM and target cadence, verify the expected cadence ratio and playback speed for rhythm factors `1.0`, `1.5`, `2.0`, and `3.0`. Toggle correction off and verify that speed returns to `1.0`; toggle it on and verify reapplication.
29. **SPEED-03 — cadence boundaries:** Verify target cadence adjustment at 150 and 195 and ±1 behavior. The requirement is 150–195 with default 172.
30. **SPEED-04 — actual playback speed:** Where logs/media-session data expose it, verify that the actual ExoPlayer speed matches the selected speed factor, not only the UI label.
31. **SPEED-05 — audio quality and latency:** Mark `MANUAL` unless an audio capture or instrumentation test is available. Listen for pitch/tempo behavior and measure tempo-change latency if required; do not infer these from UI state.

### UI and localization

32. **UI-01 — navigation layout:** In the current device locale, verify that bottom-navigation labels and BPM Tools tabs do not overlap icons or clip. Check the German labels if the device is set to German. Use UI bounds for the automated check; a screenshot is optional visual evidence.
33. **UI-02 — touch targets and errors:** Spot-check interactive targets for at least 48 dp and verify that errors have a readable recovery action.

## Execution order and reporting

Run **fdroid first, then garmin**, sequentially on `ae6e36e1`. Do not run both flavours concurrently on the same phone because they share the display and audio focus.

For each flavour, save a result table with columns:

```text
Test ID | Requirement | Result | Evidence | Notes
```

Include filtered logcat excerpts for failures and the backup path. Save generated logs/screenshots under `app/build/device-tests/<flavour>/` or the agent scratchpad; do not add them to source control.

At the end of each flavour:

- Stop playback.
- Restore the original settings and audio permission.
- Restore the original library where possible.
- Report any tests that could not be automated and any remaining failures.

Return a concise summary for both flavours: passed, failed, skipped, and manual test counts, plus the report location and any device-state restoration issues.
