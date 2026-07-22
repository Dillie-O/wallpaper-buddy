# Wallpaper Buddy — Project Plan

An Android app for turning wide/desktop-resolution wallpapers (e.g. anime art) into
well-framed tablet wallpapers, with manual crop/shift/scale tools, a one-tap
auto-fit "happy path," and scheduled random wallpaper rotation.

Primary device: Lenovo Tab M9 (1340×800 display, Android 12/13), but the app reads
the device's real screen metrics at runtime so it works on any Android tablet or phone.

## Assumptions (flagging for review)

These were chosen as sensible defaults — easy to change before/while we build:

1. **Stack**: Kotlin + Jetpack Compose, single-module app. Best gesture support for
   the crop editor and first-class `WallpaperManager`/`WorkManager` integration.
2. **Targets**: When applying a wallpaper you choose **home, lock, or both**.
   The rotation schedule also has its own target setting.
3. **Rotation pool**: An **in-app library** — you import images (via the system
   Photo Picker, no storage permissions) and they're copied into app-private
   storage. Rotation shuffles the library (or just favorites). Additionally,
   **folder sync**: you can pick a device folder via the Storage Access Framework
   (persisted URI grant, no broad storage permission); new images found there are
   imported into the library on demand and before each rotation run.
4. **Rotation framing**: If you saved a custom crop for an image, rotation uses it;
   otherwise it **auto-fits** (scale + center-crop to fill the screen).
5. **Min interval**: Android's `WorkManager` enforces a 15-minute minimum for
   periodic background work, so interval presets start at 15 min.

## Core concepts

### Screen frame
On startup (and on demand) the app reads the device's native display resolution via
`WindowManager`. The **portrait resolution** (e.g. 800×1340 on the M9) defines the
crop frame aspect ratio, since Android wallpapers are stored portrait-oriented and
the launcher handles rotation. No resolutions are ever hard-coded.

### Auto-fit (happy path)
Center-crop math: scale the image uniformly until it covers the frame, center it.
For a wide landscape image on a portrait tablet this shows the middle slice —
one tap and it's applied. Available as "Quick apply" straight from the library grid.

### Custom crop
A full-screen editor showing the image with a fixed frame overlay at the screen's
aspect ratio. Pinch to scale, drag to shift; the crop is stored as a normalized
rectangle (fractions of image dimensions) so it's resolution-independent. Buttons:
Reset to auto-fit, Save crop, Apply (home / lock / both).

### Rotation
A `WorkManager` periodic job. Settings: on/off, interval (15 min, 30 min, 1 h, 3 h,
6 h, 12 h, daily), target (home / lock / both), pool (all images / favorites only).
Shuffle avoids repeats until the pool is exhausted, then reshuffles. Also a
"Next wallpaper now" button for instant manual advance.

## Architecture

```
app/
 └── src/main/java/dev/dillieo/wallpaperbuddy/
     ├── data/
     │   ├── db/            Room: WallpaperEntity (id, fileName, favorite,
     │   │                  cropRect?, addedAt, lastAppliedAt), DAO, Database
     │   ├── ImageRepository.kt      import/copy/delete images, thumbnails
     │   ├── FolderSyncRepository.kt SAF folder grant, scan + import new images
     │   └── SettingsRepository.kt   DataStore: rotation config, sync folder,
     │                               last-shuffle state
     ├── domain/
     │   ├── CropCalculator.kt       pure math: auto-fit + normalized-rect → pixel rect
     │   └── WallpaperApplier.kt     decode region, scale, WallpaperManager.setBitmap
     ├── work/
     │   └── RotationWorker.kt       pick next image, apply, reschedule bookkeeping
     ├── ui/
     │   ├── library/       grid, import FAB, favorite toggle, quick-apply
     │   ├── editor/        gesture crop editor + frame overlay + apply sheet
     │   └── settings/      rotation schedule config
     └── MainActivity.kt    Compose navigation host
```

- **UI**: Jetpack Compose + Material 3, Navigation Compose.
- **Images**: Coil for grid thumbnails; `BitmapRegionDecoder` for memory-safe
  cropping of large source images when applying.
- **Persistence**: Room (image metadata + crops), DataStore (settings).
- **Background**: WorkManager `PeriodicWorkRequest`.
- **DI**: keep it simple — manual constructor injection via an app-level container
  (no Hilt unless the app grows).
- **minSdk 26, targetSdk 35.** Permissions: `SET_WALLPAPER` only.

## Milestones

1. **Scaffold** — Gradle (Kotlin DSL, version catalog), Compose app shell, theme,
   navigation skeleton, CI-friendly build.
2. **Library** — Photo Picker import → copy to app storage, Room metadata,
   thumbnail grid, favorite + delete.
3. **Apply / happy path** — `CropCalculator` auto-fit + `WallpaperApplier`;
   quick-apply from the grid with home/lock/both chooser. Unit tests for crop math.
4. **Crop editor** — pinch/drag transform gestures, frame overlay, live preview,
   save normalized crop, reset-to-auto-fit.
5. **Rotation** — settings screen, `RotationWorker`, shuffle-without-repeat logic,
   "Next wallpaper now."
6. **Folder sync** — SAF folder picker with persisted grant, dedup by name+size,
   manual "Sync now" plus automatic sync at the start of each rotation run.
7. **Polish** — wallpaper preview before applying, empty states, error toasts,
   handling of odd aspect ratios (very tall/wide images), app icon.

## Testing & verification

- JVM unit tests for `CropCalculator` (auto-fit at various aspect ratios,
  normalized-rect round-trips) and shuffle logic — these are the bug-prone parts.
- The build is verified with Gradle in CI/this environment; on-device behavior
  (actual wallpaper setting, gestures) is verified by installing the debug APK
  on the Tab M9.
