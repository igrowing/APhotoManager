# SimplyPhoto — Architecture

SimplyPhoto is a fork of k3b's **APhotoManager / AndroFotoFinder**: an offline,
privacy-focused Android gallery that browses, filters, geotags, tags and
reorganises local photos. This fork (branch `modernization`) brings the app to
Android 10–15 (see [ANDROID-10-MIGRATION.md](ANDROID-10-MIGRATION.md)).

* Language: Java 17, plain Android framework (`Activity` / `android.app.Fragment`,
  `AsyncTask`, `Loader`), no DI framework, no Jetpack architecture components.
* Package / applicationId: `com.simplytools.simplyphotos` (debug: `com.simplytools.simplyphotos.debug`)
* `minSdk 21`, `targetSdk 34`, `compileSdk 35`

---

## 1. Gradle modules and external libraries

The code is split into an Android-free core library (`fotolib2`) and the Android
app that adds UI, MediaStore access and SQLite on top of it.

```mermaid
flowchart LR
    subgraph repo["SimplyPhotos repository"]
        app[":app<br/>Android application<br/>UI, MediaStore, SQLite, maps"]
        lib[":fotolib2<br/>pure Java library<br/>metadata, file ops, queries, tags, zip"]
        show[":showexif<br/>desktop CLI<br/>dumps EXIF/XMP of a file"]
    end

    app --> lib
    show --> lib

    subgraph ext["Third-party libraries"]
        md["metadata-extractor 2.18<br/>(EXIF/IPTC/XMP read)"]
        xmp["Adobe xmpcore 6.1<br/>(XMP read/write)"]
        geo["k3b-geoHelper<br/>(geo: URIs, GPX)"]
        zip["k3b ToGoZip<br/>(incremental zip backup)"]
        uil["Universal Image Loader<br/>(thumbnail cache)"]
        pv["k3b PhotoView<br/>(pinch-zoom view)"]
        osm["osmdroid 6.1 + mapsforge 0.20<br/>(offline/online maps)"]
        ort["ONNX Runtime 1.22<br/>(image recognition, model TinyCLIP)"]
        ax["AndroidX core / viewpager /<br/>documentfile / annotation"]
        slf["slf4j"]
    end

    lib --> md & xmp & geo & zip & slf
    app --> uil & pv & osm & ort & ax & geo & zip & md & xmp & slf
```

| Module | Main packages | Responsibility |
| --- | --- | --- |
| `fotolib2` | `de.k3b.media` | `IPhotoProperties` model; EXIF (`ExifInterfaceEx`) + XMP sidecar (`PhotoPropertiesXmpSegment`) read/write; bulk metadata updates; CSV import/export |
| | `de.k3b.io` | `FileCommands` (copy/move/delete/rename), filters (`GalleryFilterParameter`), directory trees (`IDirectory`), auto-rename rules |
| | `de.k3b.database` | `QueryParameter` — a serialisable SQL query builder (select/from/where/group/order) |
| | `de.k3b.tagDB` | Tag hierarchy, tag repository file, tag expressions |
| | `de.k3b.transactionlog` | Log of every media change, replayable as `apm*.cmd` scripts |
| | `de.k3b.zip` | Backup configuration (`ZipConfigDto`, `ZipConfigRepository`) |
| `app` | `androFotoFinder.*` | Activities, fragments, adapters |
| | `androFotoFinder.queries` | Media repositories, `FotoSql` query catalogue, local DB |
| | `android.util` | Android bindings: `AndroidFileCommands`, media scanner, `StorageAccess`, `IntentUtil` |
| | `android.widget` | Activity base classes, custom views (`FastScrollOverlay`, `SquareFrameLayout`) |
| | `android.osmdroid` | Map overlays, markers, mapsforge support |

---

## 2. Layered view

```mermaid
flowchart TB
    subgraph UI["Presentation (app)"]
        direction LR
        act["Activities<br/>FotoGalleryActivity, ImageDetailActivityViewPager,<br/>GalleryFilterActivity, PhotoPropertiesEditActivity,<br/>MapGeoPickerActivity, GeoEditActivity, BackupActivity,<br/>PhotoAutoprocessingEditActivity, SettingsActivity, AboutActivity"]
        frag["Fragments / dialogs<br/>GalleryCursorFragment, DirectoryPickerFragment,<br/>TagsPickerFragment, LocationMapFragment"]
        adp["Adapters / views<br/>GalleryCursorAdapter, ImagePagerAdapterFromCursor,<br/>DirectoryListAdapter, FastScrollOverlay, PhotoViewEx"]
    end

    subgraph CTRL["Application logic"]
        direction LR
        bqa["BaseQueryActivity.GalleryQueryParameter<br/>(current filter + sub-filter + sort)"]
        afc["AndroidFileCommands<br/>(file + metadata operations)"]
        tasks["Background work<br/>CursorLoaderWithException, DirectoryLoaderTask,<br/>MarkerLoaderTask, TagTask, UpdateTask, BackupAsyncTask"]
        scan["PhotoPropertiesMediaFilesScanner<br/>(file → DB row)"]
    end

    subgraph CORE["Domain library (fotolib2)"]
        direction LR
        tl["TransactionLoggerBase"]
        qp["QueryParameter /<br/>GalleryFilterParameter"]
        fc["FileCommands<br/>PhotoPropertiesBulkUpdateService<br/>PhotoPropertiesUpdateHandler"]
        meta["ExifInterfaceEx<br/>PhotoPropertiesXmpSegment<br/>PhotoPropertiesImageReader"]
    end

    subgraph DATA["Data access (app.queries)"]
        direction LR
        fs["FotoSql (static facade)"]
        repo["IMediaRepositoryApi<br/>implementations"]
    end

    subgraph STORE["Storage"]
        direction LR
        ms[("Android MediaStore<br/>content://media/external/file")]
        db[("Local SQLite<br/>APhotoManager.db<br/>files + TransactionLog")]
        files[("Shared storage<br/>JPG, .xmp sidecars,<br/>.album, .apm, .nomedia")]
        prefs[("SharedPreferences")]
    end

    UI --> CTRL
    UI --> DATA
    CTRL --> CORE
    CTRL --> DATA
    fs --> repo
    repo --> ms
    repo --> db
    meta --> files
    fc --> files
    tl --> db
    tl --> files
    bqa --> prefs
```

---

## 3. Screens and navigation

`FotoGalleryActivity` is the launcher. Most screens can also be reached from
other apps through intents (`VIEW`, `PICK`, `GET_CONTENT`, `SEND`, `EDIT`,
`geo:` URIs and the app's own file types `.album`, `.apm`, `.zip.apm.config`).

```mermaid
flowchart LR
    launcher(("Launcher")) --> gallery
    ext(("Other apps<br/>intents")) -.-> gallery & detail & filter & edit & map & backup & autoproc

    gallery["FotoGalleryActivity<br/>photo grid"]
    detail["ImageDetailActivityViewPager<br/>full-screen swipe + slideshow"]
    filter["GalleryFilterActivity<br/>filter / virtual album editor"]
    edit["PhotoPropertiesEditActivity<br/>EXIF/XMP: title, tags, rating, date"]
    geoedit["GeoEditActivity<br/>set GPS position"]
    map["MapGeoPickerActivity<br/>photos on a map"]
    backup["BackupActivity → BackupProgressActivity<br/>incremental zip backup"]
    autoproc["PhotoAutoprocessingEditActivity<br/>rename / auto-exif rules per folder"]
    settings["SettingsActivity"]
    about["AboutActivity"]

    gallery -->|tap photo| detail
    gallery -->|menu| filter & map & settings & about & backup
    gallery -->|selection| edit & geoedit
    gallery -.->|dialog| dirpick["DirectoryPickerFragment<br/>folder / date / album tree"]
    gallery -.->|dialog| tagpick["TagsPickerFragment"]
    gallery -.->|dialog| locmap["LocationMapFragment"]
    detail --> edit & geoedit & map
    filter --> map
    dirpick --> autoproc
    geoedit --> map
```

---

## 4. Activity and fragment class hierarchy

```mermaid
classDiagram
    direction TB
    class Activity
    class ActivityWithCallContext {
        +lastKnownCallContext
    }
    class LocalizedActivity {
        language + theme handling
        +setMustRecreate()
    }
    class ActivityWithAutoCloseDialogs
    class BaseQueryActivity {
        <<abstract>>
        #GalleryQueryParameter mGalleryQueryParameter
        #FolderApi
        #reloadGui(why)*
        #defineDirectoryNavigation(root)*
        +onDirectoryPick(path, queryType)
    }
    class FotoGalleryActivity
    class MapGeoPickerActivity
    class ImageDetailActivityViewPager
    class GalleryFilterActivity
    class PhotoPropertiesEditActivity
    class PhotoAutoprocessingEditActivity
    class BackupActivity
    class GeoEditActivity
    class ProgressActivity~RESULT~
    class BackupProgressActivity

    Activity <|-- ActivityWithCallContext
    ActivityWithCallContext <|-- LocalizedActivity
    LocalizedActivity <|-- ActivityWithAutoCloseDialogs
    LocalizedActivity <|-- GeoEditActivity
    LocalizedActivity <|-- ProgressActivity
    ProgressActivity <|-- BackupProgressActivity
    ActivityWithAutoCloseDialogs <|-- BaseQueryActivity
    BaseQueryActivity <|-- FotoGalleryActivity
    BaseQueryActivity <|-- MapGeoPickerActivity
    ActivityWithAutoCloseDialogs <|-- ImageDetailActivityViewPager
    ActivityWithAutoCloseDialogs <|-- GalleryFilterActivity
    ActivityWithAutoCloseDialogs <|-- PhotoPropertiesEditActivity
    ActivityWithAutoCloseDialogs <|-- PhotoAutoprocessingEditActivity
    ActivityWithAutoCloseDialogs <|-- BackupActivity

    class Queryable {
        <<interface>>
        +requery(ctx, QueryParameter, why)
    }
    class DirectoryGui {
        <<interface>>
        +defineDirectoryNavigation(root, type, path)
        +navigateTo(path)
    }
    class OnGalleryInteractionListener {
        <<interface>>
        +onGalleryImageClick(id, uri, pos)
        +setResultCount(n)
    }
    class GalleryCursorFragment {
        LocalCursorLoader
        FastScrollOverlay
        SelectedItems
    }
    Queryable <|.. GalleryCursorFragment
    DirectoryGui <|.. GalleryCursorFragment
    OnGalleryInteractionListener <|.. FotoGalleryActivity
    FotoGalleryActivity o-- GalleryCursorFragment : mGalleryGui / mDirGui
```

The gallery activity talks to its fragment only through `Queryable` and
`DirectoryGui`; the fragment calls back through `OnGalleryInteractionListener`.

---

## 5. Data access: the media repository

All reads and writes of photo metadata go through the static facade
`FotoSql`, which delegates to whichever `IMediaRepositoryApi` was installed at
startup.

On Android 10+ the platform MediaStore no longer exposes the columns the app
relies on (notably latitude/longitude), so by default
(`Global.useAo10MediaImageDbReplacement = true` on API 29+) the app keeps its
**own copy** of the MediaStore `files` table in a local SQLite database and
reads from that copy. Writes go to both.

```mermaid
classDiagram
    direction LR
    class IMediaRepositoryApi {
        <<interface>>
        +createCursorForQuery(QueryParameter, VISIBILITY, CancellationSignal) Cursor
        +execUpdate(...) int
        +insertOrUpdateMediaDatabase(...) Long
        +execInsert(values) Uri
        +deleteMedia(...) int
        +beginTransaction() / endTransaction()
    }
    class MediaRepositoryApiWrapper {
        #readChild
        #writeChild
        #transactionChild
    }
    class MergedMediaRepository {
        reads: local DB
        writes: MediaStore AND local DB
    }
    class MediaDBRepository {
        SQLiteDatabase "files" table
        Impl.DDL / Impl.updateMedaiCopy()
    }
    class MediaContentproviderRepository {
        ContentResolver
        MediaStore.Files "external"
    }
    class FotoSql {
        <<static facade>>
        +setMediaDBApi(api)
        +getQuery(queryType) QueryParameter
        +createCursorLoader(ctx, query)
        +setSort / addWhere* / execGet*
    }
    class TagSql
    class DatabaseHelper {
        SQLiteOpenHelper "APhotoManager"
        v1 TransactionLog, v2 media copy
    }
    class DatabaseContext {
        db on shared storage if writable,
        else app-private fallback
    }
    class MediaContent2DBUpdateService {
        +rebuild(ctx, progress)
        +clearMediaCopy()
    }

    IMediaRepositoryApi <|.. MediaRepositoryApiWrapper
    IMediaRepositoryApi <|.. MediaDBRepository
    IMediaRepositoryApi <|.. MediaContentproviderRepository
    MediaRepositoryApiWrapper <|-- MergedMediaRepository
    MergedMediaRepository --> MediaDBRepository : database
    MergedMediaRepository --> MediaContentproviderRepository : contentProvider
    FotoSql <|-- TagSql
    FotoSql --> IMediaRepositoryApi : sMediaDBApi
    MediaDBRepository --> DatabaseHelper
    DatabaseHelper --> DatabaseContext
    MediaContent2DBUpdateService --> MediaDBRepository : copies MediaStore into
```

```mermaid
flowchart LR
    q["FotoSql.*"] --> api{{"FotoSql.getMediaDBApi()"}}
    api -->|"API 29+ (default)<br/>useAo10MediaImageDbReplacement"| merged["MergedMediaRepository"]
    api -->|"API ≤ 28 or setting off"| cp["MediaContentproviderRepository"]
    merged -->|read + transactions| local["MediaDBRepository"]
    merged -->|write| cp2["MediaContentproviderRepository"]
    merged -->|write| local
    local --> sqlite[("APhotoManager.db<br/>table files")]
    cp --> mstore[("MediaStore")]
    cp2 --> mstore
```

Queries are expressed as `QueryParameter` objects (from `fotolib2`), not raw
SQL strings. `FotoSql` holds a catalogue of predefined query types
(`QUERY_TYPE_GALLERY`, `QUERY_TYPE_GROUP_DATE`, `QUERY_TYPE_GROUP_ALBUM`,
group-by-place for the map, …) and helpers that add `WHERE` clauses for path,
date range, geo rectangle, tags and visibility. A `QueryParameter` can be
serialised with `toReParseableString()`, which is how filters are saved in
instance state, preferences, intents and `.album` (virtual album) files.

---

## 6. Startup sequence

```mermaid
sequenceDiagram
    autonumber
    participant OS as Android
    participant App as AndroFotoFinderApp
    participant Set as SettingsActivity.prefs2Global
    participant Sql as FotoSql
    participant Svc as MediaContent2DBUpdateService
    participant Gal as FotoGalleryActivity
    participant SA as StorageAccess
    participant Frag as GalleryCursorFragment

    OS->>App: onCreate()
    App->>Sql: FotoSqlBase.init() (MediaStore URIs)
    App->>Set: load SharedPreferences into Global / LibGlobal
    Set->>App: setMediaImageDbReplacement(ctx, flag)
    alt API 29+ replacement DB
        App->>Sql: setMediaDBApi(MergedMediaRepository)
        App->>Svc: new MediaContent2DBUpdateService
        opt local DB empty AND storage access granted
            Svc->>Svc: rebuild() — copy MediaStore → local DB
        end
        App->>OS: register GlobalMediaContentObserver
    else legacy
        App->>Sql: setMediaDBApi(MediaContentproviderRepository)
    end
    App->>App: LogCat crash handler, ThumbNailUtils.init (UIL),<br/>osmdroid user agent, MapsForgeSupport

    OS->>Gal: onCreate()
    Gal->>SA: requestIfNeeded()
    alt access missing
        SA-->>OS: runtime permission dialog (API 23–29)<br/>or "All files access" settings (API 30+)
    else granted
        Gal->>App: ensureMediaDbRebuilt() (first launch)
    end
    Gal->>Gal: BaseQueryActivity.onCreateData()<br/>restore filter from intent / state / prefs
    Gal->>Frag: requery(effective query)

    OS->>Gal: onResume() (back from permission screen)
    opt access granted now
        Gal->>App: ensureMediaDbRebuilt()
        Gal->>Frag: reloadGui()
    end
```

Storage access is decided per API level in
[StorageAccess](app/src/main/java/de/k3b/android/util/StorageAccess.java):

```mermaid
stateDiagram-v2
    [*] --> CheckApi
    CheckApi --> Granted: API 21–22 (install-time)
    CheckApi --> RuntimePerm: API 23–29
    CheckApi --> AllFiles: API 30+
    RuntimePerm --> Granted: READ/WRITE_EXTERNAL_STORAGE granted
    RuntimePerm --> Denied: refused
    AllFiles --> Explain: explanatory dialog
    Explain --> SystemSettings: MANAGE_APP_ALL_FILES_ACCESS
    SystemSettings --> Granted: user enables, onResume reloads
    SystemSettings --> Denied: user backs out
    Denied --> ReadOnlyMediaStore: limited, no file operations
    Granted --> [*]
```

---

## 7. Browsing: from filter to pixels

The gallery state lives in `BaseQueryActivity.GalleryQueryParameter`:

* a **base query** (`mGalleryContentBaseQuery`) — from the filter screen, a
  virtual album, or an incoming intent,
* a **sub-filter mode** (path, date, date-modified, geo, tag, album) chosen in
  the folder / date / tag / map pickers,
* a **sort** (`mCurrentSortID`, ascending/descending).

`calculateEffectiveGalleryContentQuery()` merges them into one
`QueryParameter`.

```mermaid
sequenceDiagram
    autonumber
    participant U as User
    participant Gal as FotoGalleryActivity / BaseQueryActivity
    participant GQP as GalleryQueryParameter
    participant Frag as GalleryCursorFragment
    participant L as CursorLoaderWithException
    participant Sql as FotoSql → IMediaRepositoryApi
    participant Ad as GalleryCursorAdapter
    participant Pool as decode pool (2 threads) + UIL

    U->>Gal: pick folder / date / tag / filter / sort
    Gal->>GQP: update sub-filter / base query / sort
    Gal->>Gal: reloadGui(why)
    Gal->>GQP: calculateEffectiveGalleryContentQuery()
    GQP-->>Gal: QueryParameter
    Gal->>Frag: requery(ctx, query, why)
    Frag->>L: LoaderManager.init/restartLoader
    L->>Sql: createCursorForQuery(query, VISIBILITY) [background]
    Sql-->>L: Cursor (or exception, shown as toast)
    L-->>Frag: onLoadFinished(cursor)
    Frag->>Ad: swapCursor(); rebuild fast-scroll labels
    loop each visible cell
        Ad->>Pool: ThumbNailUtils.getThumb() placeholder,<br/>then HugeImageLoader.loadImage() off UI thread<br/>(skipped while flinging; LRU cell cache)
        Pool-->>Ad: Bitmap → ImageView
    end
    U->>Frag: tap photo
    Frag->>Gal: onGalleryImageClick(id, uri, pos)
    Gal->>Gal: ImageDetailActivityViewPager.showActivity(uri, pos, same query)
```

The folder / date tree is built separately by `DirectoryLoaderTask`
(an `AsyncTask` that runs a group-by query and turns it into an `IDirectory`
tree), and map markers by `MarkerLoaderTask` using `FotoSql.getQueryGroupByPlace`
with a zoom-dependent grouping factor.

---

## 8. Changing photos: file and metadata write path

Every mutation — edit EXIF/XMP, set GPS, add/remove tags, copy, move, rename,
delete, hide — goes through `AndroidFileCommands` (subclass of the library's
`FileCommands`). Metadata is written to the JPG's EXIF **and** to an `.xmp`
sidecar, the media database is updated, and the change is appended to the
transaction log.

```mermaid
sequenceDiagram
    autonumber
    participant UI as Edit activity / gallery menu
    participant T as UpdateTask / TagTask (AsyncTask)
    participant FC as AndroidFileCommands (FileCommands)
    participant BU as AndroidPhotoPropertiesBulkUpdateService
    participant UH as PhotoPropertiesUpdateHandler
    participant FS as JPG + .xmp on storage
    participant Sc as PhotoPropertiesMediaFilesScanner
    participant Repo as FotoSql → IMediaRepositoryApi
    participant TL as AndroidTransactionLogger
    participant N as PhotoChangeNotifyer

    UI->>T: SelectedFiles + PhotoPropertiesDiffCopy
    T->>FC: applyExifChanges() / moveOrCopyFilesTo() / deleteFiles() / setGeo()
    FC->>BU: createWorkflow(logger)
    loop each selected file
        BU->>UH: load EXIF + XMP, apply diff, optional rename (RuleFileNameProcessor)
        UH->>FS: transferExif() — save JPG (in place or to new path)
        UH->>FS: transferXmp() — save/copy/move sidecar(s)
        BU->>Sc: updateMediaDB(id, oldPath, newFile)
        Sc->>FS: re-read metadata from file
        Sc->>Repo: insertOrUpdateMediaDatabase(ContentValues)
        BU->>TL: addChanges(...) / addChangesCopyMove(...)
        TL->>Repo: TransactionLog table (SQLite)
        TL->>FS: apm*.cmd script line in log file
    end
    T-->>UI: progress + result message
    UI->>N: notifyPhotoChanged()
    N-->>UI: adapters requery
```

The transaction log records operations as `MediaTransactionLogEntryType`
(`F-` delete, `Fm` move, `F+` copy, `g` GPS, `T+`/`T-` tags, `d` description,
`h` title, `r` rating, …) so changes can be audited or replayed with the
`exiftool`-based scripts in
[fotolib2/src/test/resources/de/k3b/media/](fotolib2/src/test/resources/de/k3b/media/).

---

## 9. Keeping the views in sync

```mermaid
flowchart LR
    subgraph external["Changes made outside the app"]
        cam["Camera / other apps"] --> ms[("MediaStore")]
    end
    ms -- "ContentObserver.onChange" --> gmco["GlobalMediaContentObserver<br/>(500 ms debounce)"]
    gmco --> pcl["PhotoChangedListener<br/>(set via PhotoChangeNotifyer)"]

    subgraph internal["Changes made by the app"]
        fc["AndroidFileCommands"] --> pcn["PhotoChangeNotifyer.notifyPhotoChanged()"]
    end
    pcn --> pcl
    pcl --> gca["GalleryCursorFragment / GalleryCursorAdapter"]
    pcl --> ipa["ImagePagerAdapterFromCursor"]
    gca --> rq["requery()"]
    ipa --> rq

    menu["Menu: Reload media DB"] --> rebuild["MediaContent2DBUpdateService.rebuild()<br/>drop + recopy MediaStore → local DB"]
    scanner["Menu: Media scanner (folder)"] --> rscan["RecursivePhotoPropertiesMediaFilesScannerAsyncTask"] --> repo["IMediaRepositoryApi"]
```

`ImageDetailActivityViewPager` and `GeoEditActivity` also return
`RESULT_CHANGE`, which makes `FotoGalleryActivity` invalidate its directory
trees.

---

## 10. Other features

```mermaid
flowchart TB
    subgraph va["Virtual albums"]
        f1["GalleryFilterActivity / VirtualAlbumController"] -->|"QueryParameter.toReParseableString()"| alb[".album file<br/>(saved query)"]
        alb -->|"AndroidAlbumUtils.getQueryFromUri()"| bq["BaseQueryActivity base query"]
    end

    subgraph tags["Tags"]
        tp["TagsPickerFragment"] --> tr["TagRepository<br/>(tag tree file in reportDir)"]
        tp --> tw["TagWorflow / TagTask"] --> fc1["AndroidFileCommands<br/>(write tags to EXIF/XMP)"]
        tsql["TagSql"] --> fs1["FotoSql query: tag filter"]
    end

    subgraph maps["Maps"]
        mgp["MapGeoPickerActivity / LocationMapFragment"] --> mlt["MarkerLoaderTask<br/>group-by-place query"]
        mgp --> osm["osmdroid MapView<br/>online tiles or mapsforge offline map"]
        ge["GeoEditActivity"] --> hist["GeoPickHistory<br/>(pickHistory.geouri.txt)"]
    end

    subgraph bk["Backup"]
        ba["BackupActivity<br/>ZipConfigDto (.zip.apm.config)"] --> bat["BackupAsyncTask"] --> bzs["Backup2ZipService"]
        bzs --> q["FotoSql query<br/>(photos changed since last backup)"]
        bzs --> zip["ApmZipCompressJob (ToGoZip)<br/>photos + .xmp + CSV of properties"]
    end

    subgraph ap["Auto-processing"]
        pae["PhotoAutoprocessingEditActivity"] --> apm[".apm file per folder<br/>PhotoAutoprocessingDto"]
        apm --> rfp["RuleFileNameProcessor<br/>rename + default EXIF on copy/move"]
    end

    subgraph priv["Privacy"]
        vis["VISIBILITY (public / private)"] --> fsv["FotoSql.setWhereVisibility()"]
        lock["LockScreen<br/>(app pinning / vault mode)"]
        nomedia[".nomedia folders<br/>hideFolderMedia()"]
    end
```

---

## 11. Where data lives

```mermaid
flowchart LR
    subgraph shared["Shared storage (needs All files access on API 30+)"]
        photos["Photos *.jpg …"]
        xmp["Sidecars *.xmp / *.jpg.xmp"]
        album["Virtual albums *.album"]
        apmf["Auto-processing *.apm"]
        cfg["Backup configs *.zip.apm.config"]
        logf["Transaction log file (apm*.cmd syntax)"]
        rep["Global.reportDir: tag repository, zip output"]
        lc["Global.logCatDir: crash logs"]
        mf["Global.mapsForgeDir: offline maps (osmdroid/)"]
    end
    subgraph private["App-private storage"]
        dbp[("APhotoManager.db<br/>fallback location")]
        thumb["UIL thumbnail disk cache<br/>(fallback)"]
        ph["pickHistory.geouri.txt"]
        sp[("SharedPreferences<br/>settings, last filter, sort")]
    end
    subgraph system["System"]
        mstore[("MediaStore")]
    end

    dbs[("APhotoManager.db<br/>preferred on shared storage")]
    dc["DatabaseContext"] -->|writable| dbs
    dc -->|not writable yet| dbp
```

---

## 12. Tests and CI

| Location | Kind | Covers |
| --- | --- | --- |
| `fotolib2/src/test` | JUnit | Query builder, filters, file commands, EXIF/XMP read/write, CSV, tags, transaction log, zip config |
| `app/src/test` | JUnit + Robolectric + Mockito | `StorageAccess` permission matrix, `DatabaseContext` paths, `IntentUtil` URIs and FileProvider, merged manifest, startup, first-launch empty gallery, `MediaStoreQuerySimulationTest` (real query stack against a fake MediaStore) |
| `.github/workflows/android.yml` | CI | On push / pull request: unit tests and debug build; on merge (or manual release): signed per-ABI release APKs |
| `.github/workflows/emulator.yml` | CI, manual only | Runs the app on API 29 and API 34 emulators, uploads screen recording, screenshots, logcat (`.github/scripts/emulator-proof.sh`) |

```mermaid
flowchart LR
    pr["Push / pull request"] --> ut["unit tests"]
    pr --> dbg["./gradlew :app:assembleDebug"]
    merged["PR merged<br/>or manual release"] --> rel["./gradlew :app:assembleRelease<br/>signed APKs: armeabi-v7a, arm64-v8a"]
    manual["workflow_dispatch"] --> emu["Emulator proof<br/>API 29 + API 34"]
```
