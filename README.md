<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="120" alt="Reel app icon">
</p>

<h1 align="center">Reel</h1>

<p align="center">A local video player for Android, built around the movies and series already on your phone.</p>

![Build APK](https://github.com/MohamedAtef5/video-player-/actions/workflows/build-apk.yml/badge.svg)

## What it is

Reel turns the videos sitting on your phone into a browsable library. It scans the device with MediaStore, treats each folder as a series with its episodes inside, and plays everything in a YouTube-style interface: dark theme, 16:9 cards with progress bars, a player that picks up where you stopped.

It is offline by design. No accounts, no ads, no analytics, and no internet permission at all.

## Features

**Library**
- Finds videos by itself through MediaStore, across storage volumes, with no file picker.
- Handles the Android 13+ media permissions and Android 14+ partial access, with a calm first-run permission screen.
- A Diagnostics screen showing the permission state and how many videos were found per volume.

**Series and movies**
- One card per folder: a folder of episodes becomes a series, a lone video becomes a movie.
- Episodes keep their folder order and are labelled with their own filenames, with no invented episode numbers.
- A Grouping screen to see how videos were grouped and fix it by hand.

**Player**
- Media3 / ExoPlayer. Portrait shows the player on top with Up next below it; landscape is full screen with no list.
- Resume from where you stopped, a watched marker at 90 percent, and a progress bar with the percentage on every card.
- Playback speed from 0.5x to 2x, subtitles (embedded and .srt), audio track selection, fit and zoom.
- Gestures: double-tap to seek 10 seconds, vertical drag for brightness and volume, horizontal drag to seek, pinch to zoom.

**Browsing**
- A mini player that keeps playing while you browse the library.
- Picture-in-picture when you leave the app.
- A Favorites tab: heart a video from its card, the long-press menu or the player, then find it in one place.
- Continue watching row, search and sorting.

| Settings | Series | Player | Favorites |
| --- | --- | --- | --- |
| <img src="docs/screenshots/home.png" width="200" alt="Library"> | <img src="docs/screenshots/series.png" width="200" alt="Series"> | <img src="docs/screenshots/player.png" width="200" alt="Player"> | <img src="docs/screenshots/favorites.png" width="200" alt="Favorites"> |

Portrait screens look best at 1080x2400; the full-screen player at 2400x1080.

## Requirements

- Android 8.0 (API 26) or newer on the phone.
- JDK 17 or newer to build; the GitHub workflow uses JDK 21.
- Android Studio for local development.

## Build

### With GitHub Actions

`.github/workflows/build-apk.yml` builds a debug APK on every push to `main`, and can also be started by hand from the Actions tab (`workflow_dispatch`). When it succeeds it publishes the APK as a Release.

### With Android Studio

```bash
git clone https://github.com/MohamedAtef5/video-player-.git
cd video-player-
```

Open the folder in Android Studio, let Gradle sync, then run the `app` configuration on a device or an emulator. From the command line:

```bash
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`.

## Install the APK

1. Open the [latest release](https://github.com/MohamedAtef5/video-player-/releases/latest).
2. Download `app-debug.apk`.
3. Open it on the phone and allow installing from this source if Android asks.
4. If an older build signed with a different debug key is installed, uninstall it first.

## Tech stack

- Kotlin and Jetpack Compose, Material 3
- Media3 / ExoPlayer for playback
- Room for the library, series and favorites
- DataStore for settings
- Gradle with the Kotlin DSL

## Permissions and privacy

- `READ_MEDIA_VIDEO` on Android 13 and newer, `READ_EXTERNAL_STORAGE` capped at SDK 32 below that, and `READ_MEDIA_VISUAL_USER_SELECTED` for partial access on Android 14+.
- The internet permission is explicitly removed in the manifest. Videos, watch history and favorites stay on the device.

## Known limitations

- The APK is signed with Gradle's default debug key so it can be installed from Releases without a keystore in the repository. That is fine for personal use and not suitable for the Play Store.
- The application id is still `com.aistudio.cinevault.kmpzxr` from the AI Studio project. Changing it would make the app install as a separate app instead of an update.
- The project is single-activity and single-module, which is what the AI Studio builder produces.
- There is no Play Store listing; Releases are the install path.

## Roadmap

- Confirm that no episode numbers appear anywhere, including Up next.
- Stop playback when the phone is locked, without resuming on its own.
- Picture-in-picture: stop audio completely when the window is closed.
- Swipe up from the bottom, above the home gesture bar, for a strip of the next videos.
- Verify Favorites on a real device.
- Add a release keystore and a signed release build.

## License

No license yet. Pick one before sharing or reusing the code; that choice is the author's.
