# Android 10+ modernization

This fork of APhotoManager was brought back to a buildable, runnable state for
**Android 10 (API 29) through Android 15 (API 35)**. The upstream project was last
released for `compileSdk 23` / `targetSdk 21` and could not even be installed on
Android 10 or newer.

## Why it did not work on Android 10+

| Problem | Effect |
| --- | --- |
| `defaultConfig { maxSdkVersion 28 }` | The APK declared `maxSdkVersion=28`, so Android 10+ **refused to install it**. |
| `targetSdkVersion 21` | No runtime permissions, no scoped storage rules, no modern behaviour at all. |
| No runtime permission handling anywhere in the code | On Android 6+ the app never obtained `READ_EXTERNAL_STORAGE`, so the gallery was empty. |
| `Environment.getExternalStorageDirectory()` used for the photo root, the SQLite database, the thumbnail cache and the crash log | On Android 11+ these paths are not writable without *All files access*. The database open failed at startup, before the UI appeared. |
| `Uri.fromFile()` passed to other apps for share/edit/open-in-filemanager | `FileUriExposedException` crash on Android 7+. |
| `com.android.support:*` dependencies | Not compatible with a modern Android Gradle Plugin. |
| Dead build tooling (`pegdown-doclet`, `pitest 1.4.0`, Gradle 7.4.2, AGP 7.0.3) | Build broke with any current toolchain. |

## What changed

### Build

* Gradle wrapper `7.4.2` → **`8.11.1`**, AGP `7.0.3` → **`8.7.3`**, JDK 17.
* `compileSdk 23` → **35**, `targetSdk 21` → **34**, `minSdk 14` → **21**.
* Removed `maxSdkVersion 28` (the install blocker).
* Removed the `ch.raffael.pegdown-doclet` javadoc doclet and the `pitest` plugin
  (both are unmaintained and break on Gradle 8). `jacoco` is kept.
* Java source/target `1.7` → **17**.
* `namespace` moved from the manifest `package` attribute into `app/build.gradle`
  (required by AGP 8).
* `showexif` module fixed for Gradle 8 (`configurations.compile` and the removed
  `archives` configuration).
* Version bumped to `0.8.4.261218` (`versionCode 48`).

### AndroidX

* `com.android.support:support-v4:21.0.2` replaced by
  `androidx.annotation`, `androidx.core`, `androidx.viewpager`, `androidx.documentfile`.
* All `android.support.*` imports migrated to their `androidx.*` equivalents.
* `android.enableJetifier=true` is still required because the third-party
  `com.github.k3b:PhotoView` AAR (jitpack) was compiled against the old support library.

### Runtime behaviour for Android 10-15

* **New `de.k3b.android.util.StorageAccess`** — one place that knows what "can we see
  the user's photos" means per API level:
  * API 21-22: permissions are granted at install time.
  * API 23-28: `READ/WRITE_EXTERNAL_STORAGE` runtime permissions.
  * API 29: the same runtime permissions plus `requestLegacyExternalStorage`.
  * API 30+: **`MANAGE_EXTERNAL_STORAGE`** ("All files access"), requested through the
    system settings screen with an explanatory dialog.
* `FotoGalleryActivity` asks for storage access on start and reloads the gallery when
  the user comes back from the settings screen.
* Manifest permissions are now API-aware: `WRITE_EXTERNAL_STORAGE` limited to `maxSdk 29`,
  `READ_EXTERNAL_STORAGE` to `maxSdk 32`, plus `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`,
  `READ_MEDIA_VISUAL_USER_SELECTED` and `MANAGE_EXTERNAL_STORAGE`.
* `android:requestLegacyExternalStorage` and `android:preserveLegacyExternalStorage`
  added to `<application>`.
* `android:exported` added to all 11 activities (hard requirement from API 31).
* `<queries>` added so "open in file manager" / share / edit app lookups still resolve
  on Android 11+ package visibility.
* `DatabaseContext` falls back to the app-private database directory when shared storage
  is not writable yet, so the app starts and can show the permission dialog instead of
  crashing.
* `ThumbNailUtils` falls back to the app-private cache directory for the same reason.
* **FileProvider** (`${applicationId}.fileprovider`) added, with
  `IntentUtil.getSharableUri()` replacing every `Uri.fromFile()` that left the app
  (share, edit-with, open-in-file-manager). `res/xml/file_paths.xml` exposes shared
  storage and the filesystem root read-only-per-uri.
* Reflective access to `TextView.mCursorDrawableRes` is skipped on API 34+ where the
  platform blocks it.

### Dependencies

| Old | New |
| --- | --- |
| `com.android.support:support-v4:21.0.2` | AndroidX (see above) |
| `com.drewnoakes:metadata-extractor:2.10.1` | `2.18.0` (adds HEIC/AVIF metadata, matters for modern phone photos) |
| `com.adobe.xmp:xmpcore:5.1.2` | `6.1.11` (package renamed to `com.adobe.internal.xmp.*`, imports updated) |
| `org.osmdroid:*:6.1.0` | `6.1.18` |
| `org.mapsforge:*:0.11.0` | `0.20.0` (`AssetsRenderTheme` now takes an `AssetManager`) |
| `eu.lp0.slf4j:slf4j-android:1.7.7-1` | `org.slf4j:slf4j-android:1.7.36` |
| `junit 4.11`, `mockito 1.9.5` | `junit 4.13.2`, `mockito 4.11.0` |
| `com.github.k3b:PhotoView:v1.2.6.k3b-7-SNAPSHOT` | unchanged (still resolves on jitpack) |
| `com.nostra13.universalimageloader:1.9.5` | unchanged (works, but abandoned) |

## How to build

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk   # needs platform 35 + build-tools 35.0.0
./gradlew :app:assembleDebug               # installable debug apk
./gradlew :app:assembleRelease             # unsigned release apk (R8 + resource shrinking)
./gradlew :fotolib2:test                   # unit tests
```

The debug APK is signed with the standard debug key and can be installed directly
(`adb install app/build/outputs/apk/debug/app-debug.apk`).

For a release APK, add a `signingConfigs.release` block to `app/build.gradle` (or use
`apksigner` on the unsigned output) with your own keystore.

## First run on a device

1. Start the app. On Android 11+ it explains why it needs *All files access* and opens
   the system screen; enable **"Allow management of all files"** for the app.
2. On Android 10 the ordinary storage permission dialog appears instead.
3. The gallery then scans `MediaStore` and the filesystem as before.

Without *All files access* the app can only read what the MediaStore shows and cannot
rename, move, copy, delete or write EXIF/XMP — that is an Android platform restriction,
not an app bug.

## Debugging "the gallery is empty" on a real phone

`MediaStoreQuerySimulationTest` runs the app's real query stack (gallery, folder picker,
map markers) against a fake MediaStore backed by real SQLite, with the photos registered
the way the media scanner would register them. A green run means the queries and the
GROUP BY hack still work, so an empty gallery on a device is an *access* problem, not a
query problem.

When a query is rejected the app used to fail silently: `createCursorForQuery` dereferenced
the null cursor in its own `finally` block, so the original exception was replaced by a
`NullPointerException` and "Loading folder ... failed" came with no reason at all. Now the
reason is logged as a warning and shown in the toast.

## Bugs found by the new tests

* `IntentUtil.getUri(null)` threw a `NullPointerException` (it dereferenced the intent
  after the null check had already been skipped). Fixed.

## Tests

The app module had two unit-test classes that never ran (one of them still used the
Mockito 1.x `org.mockito.Matchers` package). Both run now, and a test suite was added
for the modernization code:

| Test class | What it pins down |
| --- | --- |
| `StorageAccessLogicTest` | The whole permission matrix (API 23/29/30/33/34/35 x runtime permission x all-files access) as pure JUnit, no emulator needed. |
| `StorageAccessTest` | Robolectric, per API level: which permissions are requested on 21/23/28/29/30/32/33/34/35, and that `isGranted` is false until they are actually granted. |
| `DatabaseContextTest` | Robolectric: shared storage on API 29, shared storage with all-files access on 30/34, private fallback without it, and the `.db` suffix handling. |
| `IntentUtilTest` | Robolectric: file vs content uri detection for incoming intents, `ACTION_SEND` EXTRA_STREAM handling, and that outgoing share uris become `content://` through the FileProvider. |
| `ManifestTest` | Robolectric: the merged manifest really declares MANAGE_EXTERNAL_STORAGE and the granular media permissions, that READ/WRITE_EXTERNAL_STORAGE are capped at api 32/29, targetSdk 34 / minSdk 21, and that the FileProvider is registered. |
| `TagSqlQueryParserTests` | pre-existing: query string parsing (15 tests, now actually executed). |
| `AndroidLabelGeneratorTest` | pre-existing: every `FieldID` has a label (fixed for Mockito 4). |

```bash
./gradlew :app:testDebugUnitTest     # 75 tests
./gradlew :fotolib2:test             # fotolib2 test suite
```

`android.os.Environment.isExternalStorageManager()` cannot be emulated on a plain JVM
(Robolectric throws from it), so the platform call is isolated behind
`StorageAccess.isAllFilesAccessGranted()` and `DatabaseContext` accepts an override in a
package-private constructor. That keeps the decision logic testable without a device.

## Continuous integration

`.github/workflows/android.yml` runs on every push (all branches), on pull requests and
manually:

1. **`unit-tests`** - JDK 17, Android SDK 35, `./gradlew :app:testDebugUnitTest :fotolib2:test`.
   Test reports are uploaded as an artifact even when the job fails.
2. **`build-apk`** - `needs: unit-tests`, so it only runs when the tests are green.
   Builds `:app:assembleDebug` and uploads every per-ABI APK as the
   `APhotoManager-debug-apk` artifact (30 day retention).

The debug APKs are signed with the standard debug key, so they can be installed directly
from the workflow run page.

## Release builds and publishing

`app/build.gradle` signs the release variant from environment variables, and only when
they are set (otherwise the release APK is simply unsigned):

| variable | meaning |
|---|---|
| `KEYSTORE_FILE` | path to the keystore |
| `KEYSTORE_PASSWORD` | keystore password |
| `KEY_ALIAS` | key alias (`aphotomanager`) |
| `KEY_PASSWORD` | key password |

The keystore is **not** in the repository. In CI the four values come from repository
secrets `RELEASE_KEYSTORE_BASE64` (base64 of the keystore), `RELEASE_KEYSTORE_PASSWORD`,
`RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD`. To build a signed release locally:

```bash
KEYSTORE_FILE=/path/to/release.keystore \
KEYSTORE_PASSWORD=... KEY_ALIAS=aphotomanager KEY_PASSWORD=... \
./gradlew :app:assembleRelease
```

The `build-release` job runs when a pull request is **merged** (and on a manual run with
the `release` input). It needs the unit tests to pass first, builds the signed per-ABI
release APKs, verifies the signature with `apksigner`, and publishes them as a GitHub
**Release** tagged `v<versionName>-build<run number>`. Releases are what the repository
page shows on the right hand side; the "Packages" tab only accepts npm, Maven/Gradle,
NuGet, RubyGems and container images, so an APK cannot be published there.

## Packaging: one APK per ABI

`app/build.gradle` has

```groovy
splits {
    abi {
        enable true
        reset()
        include 'armeabi-v7a', 'arm64-v8a'   // the only ABIs phones actually use
        universalApk false
    }
}
```

so a build produces `app-armeabi-v7a-debug.apk` and `app-arm64-v8a-debug.apk`
(x86/x86_64, which only matter for emulators, are not built).

Note: the app is currently **pure Java and ships no native libraries**, so those two APKs
are byte-identical (same md5). The split is still correct and future-proof - it starts
paying off the moment a native dependency is added - but it does not make the download
smaller today.

## Known limitations / not done

* **No on-device runtime testing.** The APKs build, the 75 app unit tests and the
  fotolib2 tests pass, and lint is clean, but the sandbox has no emulator, so the app
  was never executed on a real device. First launch on a phone is the real smoke test.
* `AsyncTask` (116 uses), `android.preference` (21), `ClipboardManager` (5) and
  `WebView` (6) are deprecated but still functional on API 34/35. They were left alone
  to keep this change reviewable; migrating them is a separate refactor.
* `READ_LOGS` is still declared (used only for the crash log export). It is a protected
  permission: it never gets granted to a normal app, so the feature silently degrades.
* `MANAGE_EXTERNAL_STORAGE` is fine for private/sideloaded use. It would only be a
  problem if this fork were ever published on Google Play, which it is not.
* Two pre-existing lint errors remain: browsable intent filters with a `geo:` scheme but
  no host (`AppLinkUrlError`), and two cosmetic `SuspiciousIndentation` findings.
* The `FDroid` build flavour assumptions (magic version numbers, `README`, fastlane
  metadata) were kept as they are.
