# Wallpaper Buddy

Wide wallpapers, framed for your tablet. Wallpaper Buddy takes desktop-size
images and finds the best slice of each one for your Android screen, then
rotates through your collection on a schedule. It's free, with no ads and no
tracking.

## Why it exists

I collect wide desktop wallpapers, lots of anime art, and wanted them on my
Lenovo Tab M9. I wanted two things: to crop each one so the best part
actually lands on screen, and to have them rotate randomly so the tablet
shows something different through the day.

What I found were "free" wallpaper apps: ads at every turn, the good stuff
behind a paywall, often no way to crop, and generally more hassle than the
wallpapers were worth. None of them gave me both cropping and random
rotation. So I built the one I wanted instead. Wallpaper Buddy is free, with no
ads, no paywall and no tracking, and it does both.

It was also just fun: another train hacking project, built on my commute a
few stops at a time. It started as a tool for one tablet and grew into
something I think other people can use too.

## What it does

- **Smart crop.** One tap fits any image to your screen, and instead of
  taking the dead center it slides the frame toward the busiest, most
  detailed part of the picture: the waterfall, not the empty sky beside it.
  Try it on the four sample wallpapers the app offers on first run.
- **Crop editor.** When you want it just so, pinch and drag inside a frame
  shaped like your screen, then preview it full screen before applying. Your
  crops are saved and reused.
- **Rotation.** Shuffle or cycle through your library, or just your
  favorites, every 15 minutes to once a day, on the home screen, the lock
  screen or both.
- **Folder sync.** Point it at a folder, like `Download/wallpapers`, and new
  images are picked up automatically.
- **Your screen, whatever it is.** It reads your device's real screen size, so
  it works on any Android 8.0+ tablet or phone.

<details>
<summary>All the details</summary>

- **Library**: import with the system photo picker (no storage permission
  needed). Images are copied into the app so background rotation always
  works. Mark favorites, quick-apply, and long-press to bulk-select and
  delete. The same image is never imported twice.
- **Crop editor**: zoom out past the image edge for letterboxed framing.
- **Rotation**: shuffle never repeats until the whole pool has been shown.
  Android can postpone background work for hours, so opening the app or
  rebooting also catches up on a rotation that came due meanwhile.
- **Folder sync**: images you deleted from the library stay deleted; sync
  won't add them back.

</details>

## Install

Wallpaper Buddy isn't in the Play Store, so you install it straight from
this repo. It takes about a minute.

1. On your Android device, open the
   [latest release](https://github.com/Dillie-O/wallpaper-buddy/releases/latest)
   and download the `wallpaper-buddy-vX.Y.Z.apk` file.
2. Open the downloaded file. Android will ask whether your browser (or Files
   app) may install apps; tap **Settings**, turn on **Allow from this
   source**, and go back.
3. Tap **Install**. If Play Protect says it doesn't recognize the developer,
   tap **More details**, then **Install anyway**.

New stable versions install right over the old one, and your library stays.
Each release lists its signing certificate's SHA-256 fingerprint if you want
to check the file came from here.

Want the newest work in progress? The
[`latest-debug`](https://github.com/Dillie-O/wallpaper-buddy/releases/tag/latest-debug)
prerelease is rebuilt on every change. It's signed with the same key, so you
can move between it and the stable builds.

**Installed it before mid-December 2026?** Those builds were signed with an
older key, so Android won't update them in place. Uninstall the old app first, then install
the new one. Uninstalling clears the app's library, crops and favorites, so
keep your original images somewhere you can import them from again.

## Make it your own

This is a hobby project, and I'd love to see where other people take it. Fork
it, change it, make it fit your device or your taste. Builds need no keys or
setup; see [Building your own copy](#building-your-own-copy) below. Bug
reports, ideas and pull requests are all welcome in
[Issues](https://github.com/Dillie-O/wallpaper-buddy/issues).

## Support

Wallpaper Buddy is free, with no ads. If it brightens your screen and
you'd like to say thanks, you can
[buy me a coffee on Ko-fi](https://ko-fi.com/dillieo), once or monthly.
Nothing in the app is locked behind it.

## Credits

The sample wallpapers are photos by Brianna Parks, Robert Lukeman, Guillermo
Ferla and Aldebaran on [Unsplash](https://unsplash.com). See
[SAMPLES.md](SAMPLES.md) for details.

---

# For developers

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
