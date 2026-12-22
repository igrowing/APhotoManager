# AGENTS.md - Project Context & Operational Rules for AI Agents

This file gives autonomous agents the architectural context, coding standards and
verification workflow for **SimplyPhotos**, a Java Android gallery app (a fork of
k3b's APhotoManager, modernized for Android 10–15). Read all of it before you start
any task. For diagrams of how the app fits together, read
[architecture.md](architecture.md).

---

## 1. Project Overview & Architecture Blueprint

### Module and Layer Convention

The project is split by Gradle module. Respect the module boundaries, and do not mix
business logic with UI code:

* `:fotolib2` (`fotolib2/src/main/java`): **domain and core logic. Pure Java 17, no
  Android dependencies.** This holds the photo metadata model (`IPhotoProperties`), the
  EXIF/XMP readers and writers, file operations (`FileCommands`), query and filter
  objects (`QueryParameter`, `GalleryFilterParameter`), tags, the transaction log and
  the zip backup config. Logic that can be written without `android.*` belongs here,
  where plain JUnit can test it.
* `:app`, data layer (`…/queries`, `…/media`, `…/transactionlog`, `…/tagDB/TagSql`):
  repository implementations and data sources (MediaStore `ContentResolver`, the local
  SQLite media copy), `ContentValues`/`Cursor` mapping.
* `:app`, Android bindings (`…/util`): adapters from the core library to the platform:
  `AndroidFileCommands`, the media scanner, `StorageAccess`, `IntentUtil`,
  `DatabaseContext`.
* `:app`, presentation (activities, fragments, adapters, `…/widget`): screens, views,
  dialogs and their background loaders.
* `:showexif`: a desktop CLI on top of `fotolib2`. Keep it compiling.

### Core Design Patterns

* **Single data-access entry point:** all photo reads and writes go through the
  `FotoSql` static facade and the `IMediaRepositoryApi` it holds. Never query
  `MediaStore` or the local SQLite database directly from UI code. On API 29+,
  `MergedMediaRepository` reads from the local copy and writes to both stores, and
  code that bypasses it puts the two out of sync.
* **Service wiring:** there is no DI framework. Long-lived services (media repository,
  `MediaContent2DBUpdateService`, image loader, map support, crash logger) are created
  and registered once in `AndroFotoFinderApp.onCreate()`, or by
  `SettingsActivity.prefs2Global()`, and are obtained through their existing static
  accessors (`FotoSql.getMediaDBApi()`, `…getInstance()`). Never instantiate a
  long-lived service inline in an activity or adapter. Register it in the same central
  place.
* **Platform-version abstraction:** keep API-level branching in one helper per concern
  (`StorageAccess` for storage and permissions, `IntentUtil` for URIs, `OsUtils`), not in
  scattered `Build.VERSION.SDK_INT` checks inside activities. When a new
  version-dependent behaviour is needed, add it to the helper, with its decision logic as
  a pure static method that a plain JUnit test can cover (see
  `StorageAccess.isGranted(int, boolean, …)`).
* **Serializable queries:** filters travel as `QueryParameter.toReParseableString()` in
  intents, instance state, preferences and `.album` files. Extend `QueryParameter` and
  `FotoSql` helpers instead of building raw SQL strings in the UI.

---

## 2. Non-Negotiable Coding Standards & Modern Syntax

### Anti-Hallucination & Modern API Rules

Use APIs that exist in this project's real toolchain: AGP 8.7, `compileSdk 35`,
`targetSdk 34`, `minSdk 21`, Java 17 source level, AndroidX. Do not copy legacy
examples from before Android 10 that you may know from training data:

* **Java language vs. Java library:** Java 17 *syntax* (`var`, switch expressions, text
  blocks, records) compiles to `minSdk 21`, but Java *library* APIs are limited to what
  Android 21 ships, because core-library desugaring is not enabled. For example,
  `java.time`, `Stream`, `Optional` and `List.of()` need a higher API level or
  desugaring. Check before you use them.
* **AndroidX only:** never add `android.support.*` imports or `com.android.support`
  dependencies.
* **Files that leave the app:** never pass `Uri.fromFile()` to another app (it crashes
  with `FileUriExposedException`). Use `IntentUtil.getSharableUri()` (FileProvider).
* **Storage:** do not add new uses of `Environment.getExternalStorageDirectory()`. Go
  through `StorageAccess`, `DatabaseContext` or the configured `Global.*Dir` values,
  which fall back to app-private storage when shared storage is not writable.
* **No hidden-API reflection:** reflection on private framework fields
  (`mCursorDrawableRes` and similar) is blocked on modern Android. Do not add more.
* **Background work:** never do disk, database or bitmap-decode work on the UI thread.
  `AsyncTask` and `android.app.Loader` are deprecated: new code uses an `Executor` plus
  posting back to the main thread (as `GalleryCursorAdapter` does). Do not rewrite
  existing `AsyncTask`s unless the task asks for it.
* **Responsive layouts:** never branch on "phone" vs "tablet" or raw display metrics.
  Use resource qualifiers (`layout-w600dp`, `values-sw600dp`) and measured view sizes
  (`onMeasure`/`onSizeChanged`, as `SquareFrameLayout` does).
* **Immutability:** make value objects' fields `final` where possible, and give DTOs
  that are compared by value an `equals`/`hashCode` (or make them `record`s in
  `fotolib2`).

### Code Style & Formatting Constraints

* **Style:** match the surrounding code: 4-space indentation, braces on the same line,
  `m`-prefixed member fields in `:app` Android classes. Keep lines within
  **120 characters**.
* **Generated code:** never edit generated files (`R`, `BuildConfig`, anything under
  `build/`).
* **Translations:** add or change user-facing text only in `res/values/strings.xml`.
  The `values-xx/` folders are maintained through Crowdin. Do not edit or machine-
  translate them unless asked.
* **Versions:** on every commit, increase the **third** number of `versionName` in
  `app/build.gradle` (`0.8.4.261218` → `0.8.5.261218`). Change the first or second
  number only when the developer explicitly asks. Do not change the date suffix after
  the third number, and do not change `versionCode`. The release pipeline handles
  those.

### Warning Hygiene Rules (no-new-warnings policy)

The legacy code base compiles with deprecation and unchecked warnings, and lint runs
with `abortOnError false`, so a zero-warning build is not yet possible. The rule is:
**code you add or touch must not add new javac or lint warnings.** Check with
`./gradlew :app:lintDebug` and `-Xlint:deprecation,unchecked` when in doubt.

**Imports**
* No wildcard imports. Remove unused imports. Order them as the IDE does: `android.*`,
  `androidx.*`, other third-party packages, project packages, then `java.*`/`javax.*`,
  each group alphabetical.

**Exceptions**
* No empty `catch` blocks and no bare `e.printStackTrace()`. Log through the class's
  `LOG_TAG` (`android.util.Log`) in `:app` or the `slf4j` logger in `fotolib2`, then
  rethrow, return an explicit failure, or show the reason to the user.

**Boolean parameters**
* Java has no named parameters, so do not add new methods with positional `boolean`
  flags whose meaning is invisible at the call site. Use an `enum`, two well-named
  methods, or a small parameter object. Existing signatures can stay.

**Asserts**
* Java `assert` is disabled on Android at runtime. Validate inputs with explicit checks
  that throw an exception with a message, for example
  `throw new IllegalArgumentException("path must not be null")`.

**Warning suppressions**
* Every `@SuppressWarnings(...)` or `//noinspection` must have a comment on the line
  above explaining why the suppression is intentional, and must be scoped as narrowly
  as possible (one statement or method, not the class).

**Javadoc**
* Wrap generic types and code in `{@code List<String>}`, since bare angle brackets are
  read as HTML. Use `{@link Type#method}` only for symbols that are in scope.

**Adjacent strings**
* When splitting a string over several concatenated literals, make sure a space falls
  at the boundary. Do not split at a hyphen.

**Deprecated APIs**
* Do not introduce new calls to APIs deprecated at `compileSdk 35` when the
  dependencies already in the project offer a replacement.

**Unused code**
* Remove fields, locals, parameters and imports that are no longer used. Do not leave
  commented-out code behind.

**Dependencies**
* Keep `dependencies { }` in each `build.gradle` grouped (test, project, AndroidX,
  third-party), alphabetical within a group, with versions pinned (no `+`).

---

## 3. Strict Error Handling & Failure Protocols

* **No silent swallowing:** never write an empty `catch (…) {}`. Errors must be logged
  with context, turned into an explicit failure result, and shown to the user where the
  user triggered the action (toast or dialog, as `CursorLoaderWithException` does for
  failed queries). A `null` cursor or `0` result must not hide the original exception.
* **Explicit failure over default data:** when parsing EXIF/XMP, CSV, `.album`, `.apm`
  or `.zip.apm.config` files, intent extras or preferences, **never fall back to
  implicit placeholder values** (an empty string, `new Date()`, `0` coordinates) when
  validation fails. Return an explicit `null` or throw. Writing a made-up date or GPS
  position into a user's photo is data corruption. Fail loudly and traceably instead.
* **Unit test per bug:** for every reported bug, first write at least one unit test
  that reproduces it and fails. Put it in `fotolib2/src/test` with plain JUnit when
  the logic is Android-free, otherwise in `app/src/test` with Robolectric. After the
  fix, confirm with that test that the bug is gone.

---

## 4. Operational Steps & Verification Loop

For every development ticket or bug fix, work through this checklist in order. Do not
skip steps.

**Toolchain:** build with JDK 17 or 21 (Android Studio's bundled `jbr` works). Newer
JDKs are not supported by this Gradle/AGP version. Set `JAVA_HOME` accordingly, and make
sure `local.properties` has `sdk.dir` pointing at an Android SDK with platform 35
installed. `local.properties` is git-ignored: never commit it.

### Step 1: Establish Environment Baseline

Before changing a single line of production code:

A. Pull the latest changes of the current branch from the remote. In team work, peer
   changes must be taken into account.

B. Verify the code base is in a working state, so that later failures can be traced to
   your changes:
  1. `./gradlew :app:assembleDebug` to resolve dependencies and confirm it compiles.
  2. `./gradlew :fotolib2:test :app:testDebugUnitTest` to confirm the existing tests
     pass.
  3. Write down any failure that already exists, so you don't mistake it for your own.

### Step 2: Implement Changes

1. Make your changes in the correct module and layer (section 1). Prefer putting new
   logic in `fotolib2`, where it is easy to test.
2. When you change the local database schema (`MediaDBRepository.Impl.DDL`,
   `TransactionLogSql`), bump `DatabaseHelper.DATABASE_VERSION` and add an upgrade path
   in `onUpgrade`. Never change a released schema in place.
3. When you change production code:
   * Add unit tests for new methods and classes.
   * When you remove obsolete, unused or merged methods, remove their tests too.
   * When you change a method's behaviour, update the related tests.
4. **Don't repeat yourself:** before implementing anything, look for existing code that
   already does it. Likely places are `FotoSql`/`TagSql`, `FileCommands`/`FileUtils`,
   `StringUtils`, `DateUtil`, `IntentUtil`, `AndroidAlbumUtils` and the `lib.io`
   helpers in `fotolib2`. When something similar exists, call it. When it needs a small
   change and has only one or two callers, extend it and update those callers. When
   the change is significant or there are many callers, add a broader method and
   reimplement the narrower one on top of it. Add a new method only when nothing
   similar exists.

### Step 3: Self-Correction & Automated Cleaning

Before you present changes for human review, clean out temporary debugging code:

* Check your diff: no `System.out.println`, `System.err`, `printStackTrace()` or ad-hoc
  `Log.d` lines may remain. Keep only logging that goes through the class's `LOG_TAG`,
  guarded by the matching `Global.debugEnabled*` / `LibGlobal.debugEnabled*` flag.
* Remove unused imports, temporary comments and commented-out code.

### Step 4: Verification Testing Pipeline

Make sure your changes didn't break anything elsewhere:

1. Run the tests of the module you changed, narrowed down to the relevant class:

   `./gradlew :fotolib2:test --tests "com.simplytools.simplyphotos.lib.io.FileUtilsTest"`
   `./gradlew :app:testDebugUnitTest --tests "*StorageAccess*"`

2. Then run the full suite as CI does: `./gradlew :app:testDebugUnitTest :fotolib2:test`.
3. Build the APK: `./gradlew :app:assembleDebug`. For changes to the manifest,
   ProGuard rules or dependencies, also run `./gradlew :app:assembleRelease`
   (R8 + resource shrinking).
4. For changes to the UI, permissions or storage, install the debug APK on a device or
   emulator (API 29 and API 34+) and exercise the changed screen.
   `.github/workflows/emulator.yml` runs this on demand.

When something fails, read the compiler or test output, fix the cause and run the
verification again, until it finishes cleanly.
