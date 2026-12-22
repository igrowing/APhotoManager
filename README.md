# SimplyPhoto

A privacy-aware, offline photo gallery for Android 5–15. Browse, filter, tag,
geotag, reorganise and back up the photos on your device: no account, no ads,
no tracking, and nothing ever leaves the phone except map tiles.

SimplyPhoto is a fork of **[A Photo Manager (APhotoManager / AndroFotoFinder)](https://github.com/k3b/APhotoManager)**
by k3b, which stopped at Android 9. This fork modernizes it for Android 10–15
(scoped storage, runtime permissions, AndroidX, current toolchain) and keeps
developing the UI. See [ANDROID-10-MIGRATION.md](ANDROID-10-MIGRATION.md) for
what had to change.

| | |
| --- | --- |
| Application id | `com.simplytools.simplyphotos` (debug builds: `.debug` suffix) |
| Android | min API 21 (5.0), target API 34, compile API 35 |
| License | [GPL v3 or later](LICENSE), same as upstream |

## Features

* **Gallery**: square thumbnail grid with adjustable spacing, fast-scroll bar that shows
  the date, folder or name you are scrolling through (depending on the sort order),
  full-screen swipe view with pinch-zoom and slideshow.
* **Find photos** by folder, date taken, date modified, tags, rating, text, or a
  geographic area on the map. Save any filter as a **virtual album** (`.album`
  file), independent of the folder structure.
* **Edit metadata**: date, title, description, tags (keywords), rating and GPS position,
  written to EXIF and to `.xmp` sidecar files.
* **File management**: copy, move, rename, delete and share photos, with optional
  automatic renaming and default metadata per folder (`.apm` rules).
* **Incremental backup** of photos and their metadata to zip files.
* **Map**: OpenStreetMap online tiles or offline mapsforge maps.
* **Privacy**: hide photos from other gallery apps, a lock mode that keeps hidden
  photos out of view, and no network access except map tiles.
* Themes: light, dark, follow system, force dark.
* Inherited translations into many languages (from upstream's Crowdin project).

User documentation for these features is in the upstream
[wiki](https://github.com/k3b/APhotoManager/wiki). Most of it still applies.

## Permissions

| Permission | Why |
| --- | --- |
| `MANAGE_EXTERNAL_STORAGE` (Android 11+), `READ/WRITE_EXTERNAL_STORAGE` (≤ 10) | Read photos and rename, move, copy, delete them and write EXIF/XMP. Without "All files access" the app can only show what MediaStore exposes. |
| `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `READ_MEDIA_VISUAL_USER_SELECTED` (Android 13+) | Media access through MediaStore |
| `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE` | Download OpenStreetMap tiles only |
| `READ_LOGS` | Save the app's own crash log to a file, if enabled in settings |

On first start, Android 11+ shows an explanation and opens the system
"All files access" screen. Enable it for SimplyPhoto, then return to the app.

## Build

Requirements: **JDK 17 or 21** (Android Studio's bundled `jbr` works; newer JDKs are
not supported by this Gradle/AGP version) and an Android SDK with platform 35.
Put `sdk.dir=...` in `local.properties` (git-ignored) or set `ANDROID_HOME`.

```bash
./gradlew :app:assembleDebug                    # app/build/outputs/apk/debug/app-<abi>-debug.apk
./gradlew :app:assembleRelease                  # app/build/outputs/apk/release/ (R8 + resource shrinking)
./gradlew :fotolib2:test :app:testDebugUnitTest # unit tests
```

One APK is produced per ABI (`arm64-v8a`, `armeabi-v7a`); almost every current
phone wants `arm64-v8a`. Debug builds install next to release builds.

Release signing comes from the environment: set `KEYSTORE_FILE`,
`KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. Without them the release
APK is unsigned.

On Windows, **`ship_apk.bat [destination]`** runs the tests, builds the
release, signs the arm64 APK (with your keystore, or the local debug key if
none is set) and copies it as `simplyphotos<versionName>.apk` to the
destination (default `p:\_dev`).

CI ([.github/workflows](.github/workflows)) runs the tests and a debug build on every
push and pull request, and publishes signed release APKs when a pull request
is merged. An emulator smoke test (API 29 and 34) can be started manually.

## Project layout

| Module | Package | What it is |
| --- | --- | --- |
| `app` | `com.simplytools.simplyphotos` | The Android app: activities, media repositories, local SQLite media copy, maps |
| `fotolib2` | `com.simplytools.simplyphotos.lib` | Pure-Java core: EXIF/XMP, file operations, query/filter model, tags, transaction log, backup config |
| `showexif` | `com.simplytools.simplyphotos.showexif` | Desktop CLI that prints a photo's metadata |

* [architecture.md](architecture.md): architecture with diagrams (modules, layers,
  data flow, startup, write path).
* [agents.md](agents.md): coding standards and the verification workflow, for both
  people and AI agents.

### Compatibility notes

* `fotolib2/src/main/java/de/k3b/io/` keeps two small shims (`FileUtils`,
  `StringUtils`) at their pre-fork names, because the prebuilt k3b ToGoZip library
  used by the backup still calls them. Don't remove them.
* The intent extras (`de.k3b.extra.FILTER`, `de.k3b.extra.SQL`, …) keep their upstream
  names, so apps and scripts written for APhotoManager's
  [Intent API](https://github.com/k3b/APhotoManager/wiki/intentapi) keep working.
* Because the application id changed, SimplyPhoto installs as a separate app from
  APhotoManager and does not take over its settings. Photos, `.xmp` sidecars,
  `.album` and `.apm` files on storage are shared as before.

## Credits

Based on [APhotoManager](https://github.com/k3b/APhotoManager) by k3b and its
contributors and translators. Map data © [OpenStreetMap](https://www.openstreetmap.org/copyright)
contributors. If you want to support the work this app builds on, the original author
asks for donations to [OpenStreetMap](https://wiki.openstreetmap.org/wiki/Donations).
