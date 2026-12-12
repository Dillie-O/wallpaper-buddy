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

## Download

Grab the newest APK from the
[Releases page](https://github.com/Dillie-O/wallpaper-buddy/releases/latest),
open it on your Android device, and allow installs from that source when
Android asks. It's free, with no ads or tracking.

- **`vX.Y.Z`** — stable releases. Each one installs in place over the last,
  and its notes list the signing certificate's SHA-256 fingerprint so you can
  check the download came from this repo.
- **`latest-debug`** — a rolling prerelease with the newest development
  build, refreshed on every push to `main` or a `feature/` branch. Signed
  with the same key, so it installs over a stable build and back again.

Builds from a fork, or from your own machine, are signed with a different
key, so Android won't install one over the other. Uninstall first to switch.

## Building your own copy

Fork or clone the repo, then:

```
./gradlew assembleDebug
```

No keys or setup are needed: without a release key, every build is signed
with the standard Android debug key on your machine. The APK lands in
`app/build/outputs/apk/debug/`. Every push also builds it on GitHub Actions
in your fork; grab the `wallpaper-buddy-debug-apk` artifact from the run.

Unit tests (crop math, rotation shuffle, editor transforms):

```
./gradlew testDebugUnitTest
```

### Signing with your own key (optional)

To get builds that update in place over each other, make your own release
key. Keep it, and its passwords, out of the repo; `*.keystore`, `*.jks` and
`key.properties` are already ignored by git.

```
keytool -genkeypair -v -keystore wallpaper-buddy-release.keystore \
  -alias wallpaperbuddy -keyalg RSA -keysize 4096 -validity 10000
```

Back the keystore and its passwords up somewhere safe. If you lose the key,
installed copies can't be updated; you'd have to uninstall and start over.

**Local builds:** create `key.properties` in the repo root:

```
storeFile=/full/path/to/wallpaper-buddy-release.keystore
storePassword=…
keyAlias=wallpaperbuddy
keyPassword=…
```

**GitHub Actions:** add four repository secrets (Settings → Secrets and
variables → Actions):

| Secret | Value |
| --- | --- |
| `RELEASE_KEYSTORE_BASE64` | output of `base64 -w0 wallpaper-buddy-release.keystore` (macOS: `base64 -i wallpaper-buddy-release.keystore`) |
| `RELEASE_STORE_PASSWORD` | the keystore password |
| `RELEASE_KEY_ALIAS` | `wallpaperbuddy` (or the alias you chose) |
| `RELEASE_KEY_PASSWORD` | the key password |

With those set, CI signs both debug and release builds with your key and
publishes releases. Without them, CI still builds and tests with the debug
key and publishes nothing.

### Cutting a release

Bump `versionCode`/`versionName` in `app/build.gradle.kts` and merge to
`main`. CI tags it `vX.Y.Z` and attaches the signed APK. A merge that doesn't
change the version re-runs cleanly without a duplicate release. In the
upstream repo, a missing signing secret fails the release instead of
publishing a debug-signed build. In a fork, change the repository name in
the "Require release signing" step if you want the same safeguard.

## Tech

Kotlin · Jetpack Compose (Material 3) · Room · DataStore · WorkManager ·
Coil · Storage Access Framework. See [PLAN.md](PLAN.md) for the design.
