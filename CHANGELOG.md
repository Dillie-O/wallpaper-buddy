# Changelog

All notable changes to Wallpaper Buddy are documented here. The format is
based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and
versions follow semantic-versioning spirit (minor = features, patch = fixes
and small additions). The same history is shown in-app on the About screen
(`ui/about/Changelog.kt` — update both when releasing).

## [Unreleased]

## [1.5.0] - 2026-12-14

### Added
- **"A note from Sean" on the About screen**, with a "Support my work" button
  that opens ko-fi.com/dillieo (one-time or monthly). Optional; nothing in the
  app is gated by it.
- **Sample wallpapers.** An empty library offers "Try the sample wallpapers",
  which imports four photos from Unsplash (Mount Rainier, a waterfall, the
  Andromeda galaxy and a nebula) so a new install can try auto-fit and the
  smart crop right away. Credits are on the About screen and in `SAMPLES.md`.

### Changed
- **Friendlier README** for the public repo: why the app exists, what it
  does, how to install it from GitHub Releases, and an invitation to fork it.
- **Release signing moved out of the repo.** The committed shared keystore is
  gone. Release builds now sign with a key from GitHub Actions secrets or an
  untracked `key.properties`, and fall back to the debug key when neither is
  set, so forks build with no setup. Builds signed with the new key can't
  install over ones signed with the old shared key: uninstall once to switch.

## [1.4.0] - 2026-09-14

### Added
- **Rotation catch-up.** Opening the app, or restarting the device, now checks
  whether a rotation is overdue and runs one immediately if it is.

  Twelve days of device logs against a configured 1-hour interval produced 50
  rotations where about 294 were due — a median gap of 1.9 hours, with two
  stalls of 4.7 and 2.4 days. Throughout those stalls the job sat `ENQUEUED`
  with its next-run time frozen in the past: Android was deferring it, not
  dropping it, and a battery-optimization exemption (active the whole time) made
  no difference. Every stall ended within two seconds of the app process
  starting, because launching the app is what makes the system willing to run
  deferred work again. That recovery was accidental; it is now deliberate.

  This bounds how long a stall can go unnoticed. It does **not** change the
  cadence between launches — that is still whatever App Standby allows, and
  holding a true interval needs an exact alarm.
- A rotation that came due while the device was switched off now runs at boot,
  instead of waiting out a fresh full interval.
- Rotation that is switched on but has no schedule registered at all — what an
  OEM force-stop leaves behind — is detected and re-registered on app open or
  boot. Nothing recovered from that state on its own before.

### Changed
- The activity log records every catch-up check: whether rotation was on track,
  and by how much it was overdue when it wasn't. The gap between the configured
  interval and the real one is now visible in the log itself, rather than having
  to be worked out from the spacing between entries.

## [1.3.1] - 2026-08-13

### Fixed
- The startup diagnostics coroutine had no exception handler, so an unreadable
  preferences file would have crashed the app on every process start — including
  the ones WorkManager spawns to rotate. Diagnostics can no longer take the app
  down; the same guard now covers the rotation worker's copy of that read.
- The rotation-schedule diagnostic could report a retained finished work spec and
  claim rotation was cancelled while it was actually scheduled — the exact wrong
  conclusion the diagnostic exists to rule out. It now prefers a live spec.

### Changed
- The logging level applies to logcat as well as the in-app log, so the two never
  disagree. Documentation corrected to match.
- Settings no longer claims folder sync runs *before* each rotation; since 1.1.1
  it runs after, and newly found images join the pool from the next rotation on.

## [1.3.0] - 2026-08-03

### Added
- **Logging level** on the Diagnostics screen — Errors, Warnings, or Everything —
  so the log can stay quiet day to day and be turned up when something needs
  investigating. Changes take effect immediately, without restarting the app.

  The default is **Warnings**, not Errors. Nothing here logs at ERROR during
  normal operation — a week of real device logs contained none at all — so
  errors-only would produce an empty file. Warnings is the quietest setting that
  still records the drift warnings and failed applies that flagged the
  interrupted-wallpaper bug. **Everything** is what captures the full rotation
  timeline, and it's the only level that can reveal a tick which started and
  never finished, since that failure shows up as a *missing* entry rather than
  an error. Worth switching to Everything before chasing anything intermittent.

## [1.2.0] - 2026-08-03

### Added
- **"Background reliability" in Settings**: a button that asks Android to exempt
  the app from battery optimization, with the current state shown so it's clear
  whether the exemption is active. The exemption is only ever *requested* — the
  system prompts and you decide; nothing is granted automatically.

  A week of on-device diagnostics motivated this. The rotation work was found to
  be correctly scheduled every single time (never dropped, so not a force-stop)
  but frequently run late — commonly 1–3 hours, occasionally 5–10, once by more
  than a day. Worse, the app process was killed *during* five wallpaper changes;
  each left the system's wallpaper ID advanced by one with no completed apply,
  which is a half-written wallpaper and is what puts the system default back on
  screen. The exemption addresses both: it stops the deferral, and an exempt app
  is less aggressively reclaimed mid-work. It holds no wakelock and adds no work
  — the rotation is the same brief job either way.
- App starts record whether the exemption is in effect, so its impact on
  rotation timing is measurable from the log rather than assumed.

### Removed
- The wallpaper image-data probe from 1.1.1. It returned `SecurityException` on
  every read across a week — the platform withholds wallpaper read access, which
  would need a storage permission not worth adding for a diagnostic. The
  wallpaper ID remains the usable signal, and it was the ID that identified the
  interrupted-apply failure above.

## [1.1.2] - 2026-07-27

### Added (internal)
- App starts now record WorkManager's own view of the rotation schedule: its
  state, attempts so far, and when the system next intends to run it (including
  how overdue that target already is). This is the only window into the failure
  mode observed on-device where a rotation never runs at all — no app process,
  no worker, yet the attempt count advances — and it separates work the system
  is merely deferring (still enqueued, next-run time sliding) from work dropped
  outright, which is what an OEM force-stop does until the app is next launched.
- The wallpaper image-data probe added in 1.1.1 reports its exception type
  instead of a bare "unknown". It returned "unknown" on every read, which meant
  only that the call threw; naming the exception confirms whether the platform
  is withholding read access before the probe is dropped.

### Notes
- Boot-time logging from 1.1.1 did its job: three readings across the
  investigation window showed a single continuous uptime session, ruling out a
  reboot as the cause of wallpapers reverting to the system default.
- Rotation does not accumulate missed runs. A deferred tick happens once, late —
  waking the device after a long idle applies one wallpaper, not a backlog.

## [1.1.1] - 2026-07-27

### Fixed
- Rotation ticks could be killed part-way through, leaving the wallpaper
  unchanged. Diagnostics from a real overnight run showed two ticks starting and
  producing no outcome at all — the process died mid-run, confirmed by
  WorkManager retrying both as "attempt 2". Folder sync and the crop-suggestion
  backfill (which decodes bitmaps) ran *before* the wallpaper was applied, and
  one observed tick spent 10 seconds there; a kill anywhere in that window lost
  the rotation. The wallpaper is now applied first and that housekeeping runs
  afterwards, shrinking the vulnerable window to a second or two. Images newly
  found by folder sync now join the pool on the next tick rather than the
  current one.

### Added (internal)
- Each rotation tick records the system's wallpaper state up front — its ID
  *and* whether image data actually exists. Those can disagree: a wallpaper that
  reverts to the system default while its ID stays unchanged is exactly the case
  being chased, and the ID alone can't see it.
- App process starts now record time since boot, distinguishing a device reboot
  from the system merely killing and restarting the app — which separates
  "a reboot dropped the wallpaper" from "something dropped it while running".

## [1.1.0] - 2026-07-27

### Added
- **Diagnostics screen** (Settings → "View activity log"): the app now keeps a
  durable record of what it does when applying, rotating, and importing
  wallpapers, readable in-app and shareable as a text file (Drive, email, …) via
  the system share sheet. Rotation runs in the background while the app is
  closed and the screen is off, so a failure there previously left nothing to
  inspect unless `adb logcat` happened to be attached at that moment.
- Every rotation tick is logged whether or not it succeeds, so the gap between
  consecutive "Rotation tick started" entries shows the real-world rotation
  interval — which is how background deferral (Doze, App Standby) becomes
  visible. App process starts are recorded too, so a reboot or a system-killed
  process that lines up with an unexplained wallpaper change is easy to spot.

The log is capped and self-trimming (oldest entries drop first), and can be
cleared from the same screen.

## [1.0.1] - 2026-07-26

### Fixed
- A failed wallpaper apply could be recorded as a success. `WallpaperManager`
  signals some failures by *returning 0* rather than throwing, and that return
  value was ignored — so a rotation tick that never actually changed the
  wallpaper would still advance the shuffle queue and mark the image as shown,
  with no retry. Failures are now detected, the tick retries, and the queue only
  advances on a genuine success.

### Added (internal)
- Logging on the wallpaper-apply and import failure paths, which previously
  swallowed exceptions silently, and a check that reports when the wallpaper
  changed outside the app (an interrupted system write, another app, or a manual
  change). Groundwork for diagnosing the wallpaper occasionally reverting to the
  system default — the app can now leave evidence instead of failing quietly.

## [1.0.0] - 2026-07-24

### Added
- Real app branding: launcher icon, splash screen, and an in-app credit on the
  About screen ("Made with ❤️ by Dillie-O Digital", linking to dillieo.me).

This is the first 1.0 release — the app has covered its original goal (crop,
apply, and rotate wallpapers sized for a tablet screen) since 0.3.x; this
version just replaces the placeholder icon with real branding.

## [0.3.3] - 2026-07-23

### Fixed
- Crop suggestions were computed once and cached forever, so a wallpaper
  analyzed by an older version kept its old framing even after the algorithm
  improved (e.g. one stuck framing the wrong side of the image). Suggestions now
  carry an algorithm version and are automatically recomputed when it changes.

### Added (internal)
- Real-image regression tests that assert framing on actual wallpaper fixtures
  (`src/test/resources/wallpapers/`); `EnergyAnalyzer` refactored to a pure,
  JVM-testable energy function. A round of color-contrast (Achanta) saliency was
  prototyped against these fixtures and dropped — it regressed the cases that
  already worked, and the real issue was the stale cache above.

## [0.3.2] - 2026-07-22

### Changed
- Crop suggestions now apply a mild center bias so the framing favors the main
  subject and isn't dragged toward a large band of busy background texture at an
  edge (e.g. dense foliage). A subject that genuinely sits at the edge still
  gets framed there — the bias is a tie-breaker, not a hard margin.

## [0.3.1] - 2026-07-22

### Fixed
- "Suggest" in the crop editor no longer snaps to dead center for images
  imported before v0.3.0. Their suggestions were never computed (backfill only
  ran during rotation), so the button fell back to centering. Suggestions are
  now computed on demand when you open the editor or tap Suggest, and the
  library backfills existing images on open so rotation benefits too.

### Changed
- Crop-suggestion energy metric now squares the edge gradient, so a small,
  high-contrast subject (a character, sharp linework) outweighs large smooth
  areas (sky, gradients) — the suggestion tracks the subject more reliably.

## [0.3.0] - 2026-07-22

### Added
- Content-aware crop suggestion: when a wallpaper has no manual crop, rotation
  and quick-apply now bias the auto-fit window toward the most visually
  detailed region (edge-density heuristic) instead of always centering. The
  crop size is unchanged — only its position shifts.
- "Suggest" button in the crop editor to preview the suggested framing and
  fine-tune or save it.
- Suggestions are computed once and cached (Room v3), backfilled a few images
  at a time so a large library never stalls a rotation tick. A flat or
  featureless image falls back to the exact centered crop as before.

### Changed
- Room database migrated to v3 (cached suggested-crop columns); existing
  libraries and manual crops are preserved and untouched.

## [0.2.3] - 2026-07-22

### Fixed
- "App not installed as package conflicts with an existing package" when
  updating a sideloaded build: CI previously signed each build with a fresh
  ephemeral debug key. All builds now sign with a fixed shared keystore, so
  updates install cleanly. One-time uninstall/reinstall required to move onto
  the new key.

## [0.2.2] - 2026-07-22

### Added
- "Watch a folder" button on the first-run empty screen, next to import — for
  people who already keep a wallpaper folder. Picking a folder starts watching
  it and imports its images immediately.

## [0.2.1] - 2026-07-22

### Added
- About screen (ℹ️ in the library top bar) with app version and release history.
- This changelog file.

## [0.2.0] - 2026-07-22

### Added
- Rotation **Order** setting: shuffle (no repeats until the pool is exhausted)
  or sequential in-order cycling by import date.
- Crop editor can zoom **out** past screen-fill, down to the whole image, with
  black letterbox bars rendered in the applied wallpaper.
- **Preview** button in the crop editor: full-screen render of the exact
  wallpaper result before applying.
- **Bulk select/delete** in the library: long-press to select, tap to extend,
  trash icon to delete with confirmation.
- Import snackbar reports skipped duplicates and failures.

### Fixed
- Duplicate images can no longer enter the library: all imports are
  deduplicated by SHA-256 content hash regardless of source (photo picker or
  folder sync).
- Folder sync no longer re-imports images you deleted (deletion tombstones);
  manually re-importing via the picker overrides and clears the tombstone.

### Changed
- Room database migrated to v2 (content hashes + tombstones); existing
  libraries are preserved.

## [0.1.0] - 2026-07-22

### Added
- Initial release: wallpaper library with photo-picker import (images copied
  to app-private storage), favorites, and thumbnail grid.
- One-tap auto-fit apply (scale + center-crop) targeting home screen, lock
  screen, or both.
- Pinch/drag crop editor with a frame matching the device's real screen
  resolution; crops stored as resolution-independent normalized rects.
- Scheduled wallpaper rotation via WorkManager (15 min – 24 h) with
  shuffle-without-repeat, pool selection (all/favorites), and
  "Next wallpaper now".
- Folder sync via Storage Access Framework: watched folder is imported on
  demand and before each rotation.
- GitHub Actions CI: unit tests, debug APK artifact, and a rolling
  `latest-debug` release for direct sideloading.
