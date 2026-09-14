# Wallpaper Buddy

Turn wide desktop-resolution wallpapers into perfectly framed Android tablet
wallpapers — with a one-tap auto-fit, a pinch/drag crop editor, scheduled
random rotation, and optional folder sync.

Built for the Lenovo Tab M9 but resolution-agnostic: the app reads your
device's real screen size at runtime, so it works on any Android tablet or
phone (Android 8.0+).

## Features

- **Library** — import wallpapers with the system photo picker (no storage
  permission needed); images are copied into app storage so background
  rotation always works. Mark favorites, quick-apply, and long-press to
  bulk-select and delete. Duplicate images (by content hash) are never
  imported twice, no matter the source.
- **Auto-fit happy path** — one tap scales and centers any image to fill your
  screen, then asks: home screen, lock screen, or both.
- **Crop editor** — a frame overlay matching your screen's aspect ratio; pinch
  to zoom, drag to position, or zoom out past the image edge for letterboxed
  framing. A full-screen Preview shows exactly what you'll get before
  applying. Saved crops are remembered and used by rotation.
- **Rotation** — shuffle (no repeats until the whole pool has been shown) or
  cycle in order through your library (or favorites only), every 15 minutes
  to 24 hours, applied to home/lock/both. "Next wallpaper now" button
  included. Android can postpone a background schedule for hours or days, so
  opening the app or rebooting also runs any rotation that came due while it
  was deferred.
- **Folder sync** — optionally watch a folder (e.g. `Download/wallpapers`);
  new images are imported automatically before each rotation or on demand.
  Images you deleted from the library stay deleted — sync won't re-add them.

## Building

```
./gradlew assembleDebug
```

The debug APK lands in `app/build/outputs/apk/debug/`. Every push also builds
it on GitHub Actions — grab the `wallpaper-buddy-debug-apk` artifact from the
workflow run and sideload it.

Unit tests (crop math, rotation shuffle, editor transforms):

```
./gradlew testDebugUnitTest
```

## Releases

Two download channels, both signed with the shared keystore so any build
installs in place over any other:

- **`latest-debug`** — a rolling prerelease refreshed on every branch push;
  the newest development build, always at the same URL. Good for trying
  in-progress work.
- **`vX.Y.Z`** — immutable stable releases, cut automatically when a change
  merges to `main`, tagged with the app's `versionName`. To cut a new stable
  build, bump `versionCode`/`versionName` in `app/build.gradle.kts` and merge;
  a merge that doesn't change the version re-runs cleanly without creating a
  duplicate release.

## Tech

Kotlin · Jetpack Compose (Material 3) · Room · DataStore · WorkManager ·
Coil · Storage Access Framework. See [PLAN.md](PLAN.md) for the design.
