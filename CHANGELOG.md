# Changelog

All notable changes to RunBeat are documented in this file. Format based on
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project
adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [2.1.1] - 2026-12-25

### Added

- **Testing**: Document the ADB device regression procedure for both debug flavours, including library, CSV, playback, BPM, speed-correction, permission, and UI checks.

### Fixed

- **UI**: Prevent bottom-navigation and BPM Tools tab labels from overlapping icons, especially in German; improve player header and queue layout.

### Changed

- **Requirements**: Align the documented target cadence range with the implemented 150–195 range.

## [2.0.1] - 2026-11-18

### Added

- **Player**: "not for running" toggle on the player screen marks the currently
  playing track directly from the phone UI (run icon next to the speed toggle,
  red when marked). Marking skips to the next track immediately, matching the
  watch's `mark_not_for_running` command; unmarking keeps playback.

### Fixed

- **Companion**: the Connect IQ simulator-over-ADB debug mode can no longer be
  activated in release builds — the setting is evaluated only when
  `BuildConfig.DEBUG` is true, so a stale `ciq_simulator_adb_mode` preference
  can never put a release build into tethered simulator mode.

## [2.0] - 2026-11-13

### Added

- **Library**: tracks can be marked "Not for running" — a marker meaning the
  track does not feel right to run on (not a quality rating). Flagged tracks
  show a "Not for running" badge in the library and can be unmarked at any
  time; they are never deleted.
- **Playback**: tracks marked "Not for running" are excluded from the play
  queue (Play All, playlist play, batch add-to-upcoming) behind a new Settings
  toggle "Exclude tracks marked 'not for running' from playback", on by default.
- **Library**: database version 7 adds the `notForRunning` column to the tracks
  table (migration from version 6).
- **Garmin watch companion (groundwork)**: new Gradle product flavors `fdroid`
  (default; no proprietary dependencies — the F-Droid build) and `garmin`
  (adds Garmin's Connect IQ Mobile SDK for the future watch companion app).
  The SDK-free companion core — the watch/phone message codec matching the
  watch app's wire protocol, a 60-second cadence averager, a media-key
  dispatcher for controlling other music apps, and a no-op companion
  initializer — lives in the main source set and is unit-tested in every
  flavor.
- **Garmin watch companion (manager)**: the `garmin` flavor now links the watch
  to the player through Garmin Connect Mobile. Watch commands (transport,
  cadence target, speed correction, volume, mark "not for running") are routed
  by the new SDK-free `GarminCommandRouter` (main source set, unit-tested in
  every flavor): to RunBeat while it is playing or buffering, to the phone's
  current music app via media key events otherwise; volume always adjusts the
  global media stream. Only the thin Connect IQ SDK shell
  (`GarminCompanionManager`, garmin source set) imports `com.garmin.*`; it
  pushes playback state and acks back to the watch and reports the watch
  connection state, shown in Settings (garmin flavor only). The fdroid flavor
  is unchanged and stays free of Garmin SDK references.
- **Garmin watch companion (robustness)**: the companion is now process-scoped
  (started from the Application and the audio service, no longer tied to the
  activity lifecycle, with no explicit shutdown); transient device-registration
  failures retry with backoff; single-track "Add to Upcoming" honors the
  "not for running" filter like the batch path; the watch only receives acks
  for state-changing commands (cadence, speed correction, mark).

### Changed

- **Build flavors**: the `fdroid` flavor now uses applicationId
  `com.runBeat.run.audio.fdroid` (was `com.RunBeat.run.audio`, shared with the
  `garmin` flavor), so the F-Droid and Play Store builds are co-installable.
  versionName is 2.0; versionCode comes from `build-counter.txt` (48).

## [1.8] - 2026-10-17

### Added

- **Sound quality**: playback tempo correction now uses SoundTouch (WSOLA)
  instead of Sonic, giving noticeably better audio quality for running-cadence
  speed matching (typically 0.82x - 1.16x).
- **Library**: a second speed-factor filter window (0.85 - 1.15) complements the
  existing 0.9 - 1.1 filter; both can be combined.

### Changed

- **Permissions**: READ_MEDIA_AUDIO is now requested and verified on install
  and on app resume, so playback never starts without a granted permission.
- **Position accuracy**: player position and remaining time no longer drift when
  tempo correction is active.

### Fixed

- **Playback**: certain MP3 tracks went silent after the mode beeps when tempo
  correction was active; end-of-stream handling no longer generates trailing
  silence.
- **Playback**: mode beeps no longer permanently lower the playback volume.
- **Library**: the filter chip row no longer breaks the layout when a filter is
  active (the row is now horizontally scrollable).

## [1.7] - 2026-10-16

### Added

- **BPM analysis**: when the BPM of the currently playing track is resolved by
  background analysis, the rhythm-mode beep signal now plays (if the option is
  enabled) just before the cadence-matched speed is applied, matching the
  behaviour of tracks that start with a known BPM.
- **BPM analysis**: with the library "speed factor" filter active, tracks whose
  resolved BPM yields a speed factor outside the [0.9, 1.1] window are removed
  from the upcoming playlist.

### Changed

- **Library**: the browse-by filters now follow the order Genre, Artist, Album
  (Path last), with Genre selected by default.
- **Library**: tracks are now ordered by Genre, Artist and Album; within one
  album by the ID3 track number, falling back to alphabetical file name only
  when the track number is unavailable. This order also applies when tracks
  are selected for playback or added to the upcoming list.

### Fixed

- **Background playback**: the media notification no longer appears when the
  app is opened without playing. The playback service starts lazily when
  playback actually begins, no longer restarts after a system kill
  (`START_NOT_STICKY`), and stops itself after an idle grace period (5 minutes
  without playback or interaction).

## [1.6.3] - 2026-10-16

### Changed

- **Google Play compliance**: resolved all five pre-launch warnings reported by
  Google Play Console.
  - Release builds now run R8 obfuscation and resource shrinking, keeping only
    JNI-bound classes (aubio, SoundTouch), JAudiotagger and the persisted
    `TrackSource` enum unobfuscated; stack traces keep file/line information.
  - Adopted edge-to-edge display (`enableEdgeToEdge()`), removed the
    deprecated `statusBarColor`/`navigationBarColor` theme attributes, set an
    explicit `adjustResize` IME mode, and fixed status-bar inset
    double-padding on the Settings and Library screens.
  - Removed the portrait `screenOrientation` restriction and declared
    `resizeableActivity`; the Player and BPM Tools screens now adapt to
    landscape and large screens.
  - Native libraries (aubio, SoundTouch) are now linked with 16 KB page-size
    alignment, as required by Google Play for apps targeting SDK 35+.

### Fixed

- **Settings**: language selector buttons now wrap below their label instead
  of overflowing.

## [1.6] - 2026-10-06

### Changed

- **Storage permissions**: removed `MANAGE_EXTERNAL_STORAGE`. Google Play
  requires a sensitive-permission declaration for it that this app does not
  qualify for. Writing BPM tags to audio files now uses per-file write grants
  (`MediaStore.createWriteRequest`) on Android 11+ and the legacy
  `WRITE_EXTERNAL_STORAGE` permission on Android 10 and below.

### Fixed

- **Save BPM to file**: the previous implementation targeted a
  `MediaMetadataEditor` class that does not exist in media3 1.2.1, so saving
  BPM to file metadata silently failed on every device. Tag writing now uses
  JAudiotagger (MP3/FLAC/OGG/WAV/M4A/AAC), copying through the
  ContentResolver. Note: on Android 10 the platform may still deny writes to
  files owned by other apps; in that case the BPM is saved to the library
  only.

## [1.5.4] - 2026-09-24

### Added

- **Reproducible builds**: native libraries (aubio, soundtouch) now build
  deterministically across environments by stripping embedded build paths
  (`-ffile-prefix-map`) and disabling NDK build-id (`--build-id=none`).
  NDK version pinned to 26.1.10909125 and build-tools pinned to 34.0.0
  (apksigner from build-tools 34 is required for `apksigcopier` verification).
  AGP dependency metadata signing block disabled for F-Droid compatibility.
  F-Droid can now verify and publish upstream-signed APKs.

## [1.5.2] - 2026-09-16

### Fixed

- **CI workflow**: replaced `android-actions/setup-android@v3` (broken —
  installs deprecated `tools` package removed from SDK) with direct
  `sdkmanager` calls using the runner's pre-installed SDK.
- **F-Droid metadata**: added `AutoName: RunBeat` (required by
  `fdroid checkupdates`).

## [1.5.1] - 2026-09-16

### Fixed

- **ModeBeepPlayer test fix**: `Handler` is now lazily initialized to avoid
  `RuntimeException` in JVM unit tests where Android's `Looper` is unavailable.
- **F-Droid auto-update support**: `build-counter.txt` now contains the
  versionCode at release time, enabling `fdroid checkupdates` to statically
  extract the version code (the app derives it from `git rev-list --count`
  at build time, which is not statically parseable).

## [1.5] - 2026-09-14

### Added

- **Drag-and-drop playlist reordering**: reorder upcoming tracks in the
  player queue via drag handles. Toggle reorder mode to drag items without
  triggering playback. Shuffle order is rebuilt automatically after
  reordering.
- **Individual track selection from filtered library**: long-press a track
  to enter multi-select mode, then individually choose which filtered
  tracks to add to the upcoming queue or a playlist. "Select All" is
  available as a convenience.
- **Compound library ordering**: when sorting by artist, tracks are now
  ordered by artist, then album, then track number, with alphabetic
  fallback when metadata is missing. Track number is now read from
  MediaStore and ID3 tags.
- **Multilingual support**: all user-facing strings extracted to Android
  string resources. French, German, and Spanish translations added.
  Per-app language switching via Android 13+ locale configuration.

### Changed

- `Track` entity gains `metadataTrackNumber` field (database version
  bumped to 6 with non-destructive migration).
- `BottomNav` labels migrated from hardcoded strings to string resources.
- ViewModel error messages migrated to resource IDs resolved in the UI
  layer.
- `CadenceMatcher` rhythm pattern names and match messages migrated to
  string resources with format arguments.

## [1.2] - 2026-09-07

### Added

- **Browse-by dimension selector** on the Library tab: choose one of
  Artist / Album / Genre / Path at a time, with one active chip row shown
  instead of three stacked rows. Switching dimension does not clear
  selections made in other dimensions.
- **Path drill-down browsing**: when browsing by Path, drill from a base
  folder into sub-folders (and deeper levels), with a breadcrumb overview
  of the current selection.

### Changed

- Library search and the BPM-known / speed-factor filters now live in the
  ViewModel (`baseFilteredTrackFlow`), so the dimension chip options reflect
  those filters. The screen only applies sorting.
- Per-dimension chip option flows no longer prune their own selection
  (non-self-pruning), keeping chips visible for multi-select; other
  dimensions and BPM/speed filters still prune options.
- `filteredTracks` is now unsorted from the ViewModel; sorting is a
  display concern handled in `LibraryScreen`.

### Fixed

- UI architecture documentation synced with the current library browsing
  UI and previously-unsynced sections (intro overlay, watermark, portrait
  lock, tap-detect speed warning).

## [1.1] - 2026-08-17

### Added

- Rhythm-mode beep signal at track start: two short beeps announce **Binary**
  mode (1.0x / 2.0x), three beeps announce **Ternary** mode (1.5x / 3.0x).
  The music is briefly ducked while the beeps play, then restored. Can be
  disabled under **Settings → Playback → Rhythm mode beep**.

### Changed

- Beep tones spaced out for a clearer double/triple distinction.

## [1.0b] - 2026-08-12

First public beta release of RunBeat.

### Added

- Pitch-preserving tempo adjustment via SoundTouch (`soundtouch-android`).
- Automatic BPM detection via aubio (native CMake module) with MediaCodec /
  MediaMetadataRetriever PCM extraction for `content://` URIs.
- Manual tap-to-beat BPM detection.
- Cadence matching: playback speed follows a target cadence (default 172 BPM,
  range 160-195 BPM) with user-adjustable BPM/factor inputs.
- Library, playlist, and CSV-based BPM metadata handling.
- Offline-first data layer using Room.
- Foreground playback service with MediaSession, notifications (artist/song),
  and Bluetooth controls.
- Splash intro, adaptive launcher icon (SVG vector), watermark logo, locked
  portrait orientation.
- Local BPM and cadence-matching unit tests.

### Changed

- Unified BPM detection flows and synced playlist tiles.
- Standardized notification icons to 48dp to match UI touch targets.
- Reset-selection button next to "Play All" in the library screen.
- Consolidated aubio and soundtouch-android as vendored directories (fork
  documentation in each module).

### Fixed

- Library screen crash and playlist selection issues.
- BPM detection for MP3 files (PCM segment extraction) and `content://` URIs.
- BPM detection crash caused by a missing JNI wrapper for aubio.
- Lint errors (MissingSuperCall, NewApi, UnsafeOptInUsageError).

### Security

- Removed sensitive configuration from the repository in preparation for
  public release; release signing moved to environment variables.

## [1.0.1] - 2026-08-16

### Added

- Cadence-matching rhythm groups: **Binary** (1.0x / 2.0x) and **Ternary**
  (1.5x / 3.0x), replacing the four individual rhythm-factor chips.
- CSV import under **Settings → Advanced**, with an inline description of the
  expected CSV format.
- Warning banner and confirmation dialog when using tap-to-beat while playback
  speed is adjusted, so the tapped BPM reflects the actual tempo.
- "About" section in Settings with a link to the project repository.

### Changed

- Manual tap BPM is now written back to the track library and, where possible,
  to the file's ID3 tag.
- Manual BPM entry now uses a dedicated numeric input field.
- CSV import removed from the library overflow menu (moved to Settings →
  Advanced).

### Fixed

- Manual tap detection (tapped BPM now reflects the current playback tempo).
- Excessive memory usage when analyzing long tracks (decoding stops once the
  analysis window is covered).

### Planned

- Import existing playlists (M3U, PLS).
- Drag-and-drop playlist reordering.
- Convert git history to a clean public history (see `docs/HISTORY_CLEANUP.md`).

## [Unreleased]