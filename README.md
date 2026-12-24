# SimplyPhoto

**Your photos. Your phone. Nobody else.**

SimplyPhoto brings back the joy of your photo collection. Find any moment in seconds, relive
your trips on a map and keep tens of thousands of photos in order. It runs entirely on your
Android phone: no account, no ads, no tracking, no cloud.

| | |
| --- | --- |
| Android | 5 to 15 (min API 21, target API 34); auto-tagging needs Android 7 or newer |
| Application id | `com.simplytools.simplyphotos` (debug builds: `.debug` suffix) |
| License | [GPL v3 or later](LICENSE) |

## What you can do

### Find it in a word

* **Search** for "dog beach italy" and see the photos that match all words: your tags, things
  in the picture, places, folder and file names. The search screen lists the words your
  photos have, so you can simply tap them, and shows the found photos while you type.
* **Auto-tagging** recognizes what is in your photos and names the place where they were
  taken. It works offline, right on the phone, and carries on in the background.
* **Favorites**: tap the star on a photo. Hold it to give the photo your own tags. One button
  in the gallery shows only your favorites.
* **Filter** by folder, date, tag, rating, text or an area on the map. Save the result as a
  **virtual album** that is independent of your folders.

### See it your way

* **Gallery**: pinch to go from one big photo to ten in a row, and fly through the years with
  a scroll bar that shows the date, folder or name you are passing.
* **Map**: see where your photos were taken. Pins show how many photos they hold; tap one to
  open them. Jump to a town, region or country by name, even offline. Labels show which
  filters are active and take them off with a tap.
* **Full screen**: swipe, zoom, start a slideshow, play videos or check the histogram.
* **Light, dark or like the system**: the theme is your choice.

### Keep it in order

* **Organize**: copy, move, rename, delete and share, one photo or hundreds at once. Hold a
  second photo to select everything in between.
* **Edit the details**: date, title, description, tags, rating and GPS position. They are
  saved in the photo (EXIF) and its `.xmp` sidecar file, so other apps can read them, too.
* **Folder rules** (`.apm`) name and tag photos for you when you copy or move them into a
  folder.
* **Backup to zip** saves your photos with all their details, and next time only what is new.

### Private by design

* Your photos, and everything the app learns about them, stay on your phone. The app goes
  online only to load map images from OpenStreetMap.
* Mark photos as private to hide them from other gallery apps.
* Handing over your phone? Pin the app in Android, and editing, deleting and settings are out
  of reach.

The whole app is available in 17 other languages, thanks to the translators of the original
project. Newer texts are machine translated, so corrections by native speakers are welcome.

## Usage

Most things work with a plain tap. These are the gestures and shortcuts that are easy to miss.

### Gallery

| Do this | To get this |
| --- | --- |
| Tap a photo | Open it full screen |
| Pinch | Bigger or smaller photos, from one to ten in a row |
| Drag the handle at the right edge (it appears while you scroll) | Jump through the collection; a label shows the date, name, place or size, depending on the sort order |
| Tap the title, such as **(1234)Photos** | Choose a folder |
| Hold a folder in the folder list | Commands for that folder |
| Tap the sort button (it names the current order, such as **Date**) | Choose the sort order. Choose the same one again to reverse it |
| Tap **Favorites** | Show only the favorites of what you see; tap again to show all |
| Press Back | Leave the search result first, then the favorites filter |

### The star

| Do this | To get this |
| --- | --- |
| Tap the star on a photo | Add it to the favorites, or remove it |
| Hold the star | Give the photo your own tags |

The **Fav./Tag** button of the full screen view works the same way.

### Selecting several photos

1. Hold a photo to start selecting.
2. Tap other photos to add or remove them.
3. Hold a photo farther away to select everything in between.
4. Hold an already selected photo to look at it full screen without losing the selection.

The top bar and its menu then act on all selected photos: share, copy, move, delete, tags,
show on map and backup to zip.

### Full screen

* Swipe to the next photo. Pinch or double tap to zoom.
* Tap to show or hide the bars. They also hide by themselves; Settings sets how fast.
* **Slideshow** runs until you touch the screen.
* **Videos:** tap the play button. Tap again to pause and get the controls: seek, 10 seconds
  back or forward, and close.
* **Histogram:** switch it on in the menu. The R, G, B and Y boxes show or hide each line.
* The menu also has copy, move, rename, **Show in map**, tags and the photo properties
  (date, title, description, rating, GPS).

### Search

* Type one or several words. Only photos that match all of them are shown.
* Tap a word of the list to add it, so you do not have to type it. Your own tags carry a ★.
* The photos that are found appear while you type, below the words, or beside them in
  landscape. Tap one to open it.
* **Search all words** searches all your photos, whatever folder or filter the gallery shows.
* The clock button brings back earlier searches.
* The words that name things in a picture are in English.

### Map

* A pin shows how many photos it stands for. Tap it to open them; zoom in to split it up.
* Hold a pin for more choices, such as zooming to its photos or opening the place in another
  map app.
* Type a town, region or country in the box at the top to jump there.
* Labels on the map name the active filters. Tap one to take it off.

### Filters and virtual albums

**Filter** in the gallery menu narrows the photos by folder, date, tag, rating, text or an
area on the map. You can save a filter as a virtual album and open it like a folder.

### Good to know

* The first auto-tagging of a large collection takes a while. **Settings > Auto-tagging >
  Progress** shows how far it is. With **Auto-tag only when charging** it waits for the charger.
* To lend your phone safely, pin the app with Android's app pinning. Editing, deleting,
  search, map and settings are then out of reach.
* Something missing or wrong in the gallery? Settings can rebuild the media database. It is
  rarely needed.

## Permissions

| Permission | Why |
| --- | --- |
| All files access (Android 11+), storage (up to Android 10) | Show your photos, organize them and save their details |
| Photos and videos (Android 13+) | Show your collection |
| Location | Only for the "My location" button on the map. The app works without it |
| Notifications, foreground service, wake lock, start after reboot | Finish the auto-tagging in the background and show its progress |
| Internet, network and Wi-Fi state | Load map images from OpenStreetMap, nothing else |
| `READ_LOGS` | Save a report on your phone if the app crashes |

On first start, Android 11+ shows an explanation and opens the system "All files access"
screen. Switch it on for SimplyPhoto and return to the app.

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

SimplyPhoto grew out of
[A Photo Manager (APhotoManager)](https://github.com/k3b/APhotoManager) by k3b, its
contributors and translators. Thank you! That project stopped at Android 9; this one brings
it to today's Android and keeps developing it. See
[ANDROID-10-MIGRATION.md](ANDROID-10-MIGRATION.md) for what had to change. The original
[wiki](https://github.com/k3b/APhotoManager/wiki) still explains folder rules, virtual albums
and backup.

* Map data © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors. The
  original author asks for [donations to OpenStreetMap](https://wiki.openstreetmap.org/wiki/Donations).
* Place names: [GeoNames](https://www.geonames.org), CC BY 4.0.
* Image recognition: [TinyCLIP](https://github.com/microsoft/Cream/tree/main/TinyCLIP) and
  [ONNX Runtime](https://onnxruntime.ai), MIT license, © Microsoft Corporation.
