# Milestone 7 — Backup, Restore and Polish Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Goal 10 of the spec, Nova-style:
- **Export:** the whole layout plus settings, saved through the system file picker to a `.zip` holding a versioned `backup.json` and the custom icon images.
- **Import:** pick a `.zip`, validate it, show what it holds, then replace the current layout and settings in one go. The current setup is saved first and can be restored.
- Widgets come back as "Tap to set up" placeholders. Apps that aren't installed are skipped and counted.
- **Polish:** nine cheap minors left over from earlier reviews (Tasks 4, 6 and 7).

**Architecture:**
- **Pure logic decides, thin glue applies** (as in M2–M6b).
  - `BackupJson` (encode, decode, migrate, validate), `BackupExport.toBackup` and `BackupRestore.plan` / `toRows` are pure. They are tested on Robolectric only because `org.json` and `BitmapFactory` need it.
  - `BackupZip` reads and writes the archive with hard limits. It is plain `java.util.zip`.
  - `BackupManager` is the only class that touches files, Room, DataStore and the system together.
- **The backup is a portable tree, not a copy of the rows.**
  - Row ids, widget host IDs and user serials mean nothing on another install, so none of them is stored.
  - Folders nest their apps. A folder's swipe target is an index into its apps.
  - Every app reference carries a profile kind (`PERSONAL`, `WORK`, `PRIVATE`), never a serial.
- **Settings are exported as the stored DataStore keys, with typed values** (`{"int": 4}`, …), so a setting added later is backed up without new code.
  - On import, they are canonicalized: read with the codecs, then written back onto empty preferences. Unknown keys disappear and values are clamped. A value of the wrong type makes the backup "damaged" instead of crashing the launcher on its next read.
  - A gesture bound to an app is exported as `{"app": {…}}`, so its profile can be mapped back like any other app reference.
- **Applying an import** (all inside `LayoutSettingsWriter`'s mutex, so no grid change can interleave):
  1. Export the current setup to `filesDir/backups/before-import.zip`. If that fails, stop: nothing has changed.
  2. Take the icon-files mutex, which the start-up sweep also takes. Write the backup's images into `filesDir/icons/` under new names, through `CustomIconFiles.import`, which re-encodes them.
  3. Write the resolved settings to a journal, `filesDir/backups/pending-settings.json`, atomically (a temp file, then rename).
  4. Run **one Room transaction**. It deletes `home_items`, `folders`, `layout_meta` and `app_customizations`, then inserts the new rows.
     - New ids start above the old maximum id. A reconcile computed before the import can then never delete a new row by a reused id.
     - The rows are already fitted to the backup's grid by `LayoutFit`.
  5. Do **one DataStore write**: `clear()` plus the canonical settings, in one `edit`.
  6. Delete the journal. Sweep `filesDir/icons/`, keeping only the files the new rows use. Release both mutexes.
  - A failure in steps 2–4 deletes the new images and the journal. Nothing has changed.
  - A crash between steps 4 and 5 leaves the journal. At the next start, `AppContainer` finishes the settings write before `layoutConfig` emits. Every layout operation waits for `layoutConfig`, so no layout code ever sees the new layout with the old grid.
- **Undo:** Settings → Backup → "Restore setup from before the last import" imports `before-import.zip` through the same path. That saves the current setup in its place, so undoing twice swaps back.

**Tech Stack:** Everything from milestone 6b. No new dependencies:
- `org.json` is part of Android, and Robolectric ships a real implementation of it.
- `java.util.zip` for the archive.
- `ActivityResultContracts.CreateDocument` / `OpenDocument` from activity-compose for the file picker.

**Spec:** `docs/superpowers/specs/2026-12-05-simple-launcher-design.md`. This plan covers:
- Goal 10 in full.
- §4 "Settings are grouped by area (… Backup)": the ninth area.
- §8 "Unit tests for … backup round-trip".

## Global Constraints

- **Still applies from milestones 1–6b:**
  - Package `io.github.simplelauncher`, minSdk 28, targetSdk 36, compileSdk 37.1.
  - No INTERNET permission, and CI checks it. No ads, analytics or proprietary dependencies.
  - Strings go in `strings.xml`. Manual DI goes through `AppContainer`. Every layout write is one Room transaction.
- **No Room schema change.** It stays at v5. Two DAOs gain queries only: `LayoutDao` gets `clearItems`, `clearFolders`, `clearMeta`, `insertAll`, `insertFolders` and `maxItemId`; `CustomizationDao` gets `clear` and `putAll`. If a task finds it needs a schema change, it stops and asks. A schema change would need an explicit migration and a `MigrationTestHelper` test; never a destructive fallback.
- **`allowBackup="false"` and `data_extraction_rules.xml` stay as they are.** The pre-import copy lives in `filesDir/backups/`, which they already exclude.
- **No storage permission.** The file picker is the only route to the user's files: `CreateDocument("application/zip")` and `OpenDocument(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))`.
- **Archive layout.** These are the only allowed entries; anything else makes the backup "damaged":
  - `backup.json`, exactly once.
  - `icons/<name>`, where `<name>` passes `CustomIconFiles`' name check (`[A-Za-z0-9-]+\.png`), each at most once.
- **Limits.** They count the bytes actually inflated, never the sizes the zip headers claim. Going over any limit gives `BackupError.TOO_LARGE`:
  - `backup.json` at most 4 MiB.
  - Each image at most 1 MiB, and all images together at most 32 MiB.
  - At most 2,000 entries.
  - At most 10,000 layout items, 100 pages and 10,000 customizations.
  - Every string at most 1,024 chars.
- **`backup.json`, schema 1** (field names are persisted; never rename one):
  ```json
  { "format": "io.github.simplelauncher.backup", "schemaVersion": 1,
    "createdAt": 1765000000000, "appVersion": "0.1.0",
    "layout": { "pageCount": 3, "items": [
      { "type": "app", "container": "DESKTOP", "page": 0, "x": 1, "y": 2,
        "app": { "package": "p", "class": "p.Main", "profile": "PERSONAL" } },
      { "type": "folder", "container": "DOCK", "page": 0, "x": 2, "y": 0, "name": "Tools", "coverMode": false,
        "swipe": { "type": "APP", "index": 1 },
        "icon": { "image": "3f2a….png" },
        "apps": [ { "package": "…", "class": "…", "profile": "WORK" } ] },
      { "type": "widget", "container": "DESKTOP", "page": 1, "x": 0, "y": 0, "spanX": 4, "spanY": 2,
        "provider": { "package": "…", "class": "…", "profile": "PERSONAL" } } ] },
    "customizations": [ { "app": { … }, "label": "Mail", "icon": { "pack": "p", "drawable": "d" }, "hidden": false } ],
    "settings": { "grid.columns": { "int": 4 }, "dock.color": { "long": 4278190335 },
                  "icons.pack": { "string": "com.pack" }, "general.lockLayout": { "bool": true },
                  "gesture.DOUBLE_TAP": { "string": "LOCK_SCREEN" },
                  "gesture.SWIPE_UP": { "app": { "package": "…", "class": "…", "profile": "PERSONAL" } } } }
  ```
  - `swipe.type` is one of `NONE`, `FIRST_APP`, `APP` (with `index`) or `ACTION`. An `ACTION` holds either `action` (an `ActionCodec` token) or `app` (an app reference).
  - `icon` is either `{pack, drawable}` or `{image}`. `label`, `icon` and `swipe` may be absent.
- **Versions.**
  - `schemaVersion` greater than 1 gives `BackupError.TOO_NEW`.
  - Below 1, missing, or a version with no migration step gives `DAMAGED`.
  - A wrong or missing `format` gives `NOT_A_BACKUP`.
  - Older versions go through `BackupMigrations.ALL`, a chain of `JsonMigration(from: Int, migrate: (JSONObject) -> JSONObject)` steps. It is empty today: schema 1 is the first version.
- **Profiles.**
  - `PERSONAL` is the launcher's own user.
  - On API 35+, `LauncherApps.getLauncherUserInfo(user).userType` tells a private space (`PRIVATE`) from a managed profile (`WORK`). Any other non-personal profile, and every non-personal profile below API 35, is `WORK`.
  - On import, each kind maps to the current profile of that kind (the lowest serial, if there are several). A kind with no profile here skips its apps.
- **Not exported:**
  - The `usage` launch history (local usage data).
  - Widget host IDs (they can't move between installs).
  - The accessibility service state (a system setting).
  - The `usage` file is not touched by an import.
- Today there are 517 tests. Every task ends with `./gradlew assembleDebug testDebugUnitTest lintDebug && scripts/check-no-internet.sh` passing, run in the background.
- Work on the branch `m7-backup`.
- **Do not run `connectedAndroidTest` on the owner's phone.** Before any device check that installs a build or imports a backup, back up `launcher.db` with `-wal` and `-shm`, plus `files/datastore/settings.preferences_pb`, into the session scratchpad (never the repo). Restore them afterwards.

### Decisions for the owner to confirm in review

1. **Import replaces; no merge** (as Nova). Merging two layouts raises questions with no good answer: whose page 1, whose dock, whose grid. A merge isn't offered.
2. **Undo:** before every import, the current setup is saved to an app-private `before-import.zip`. There is one, overwritten by each import. Settings → Backup shows "Restore setup from before the last import" with its date. Restoring goes through the same import, so **widgets come back as "Tap to set up"**: the old widget IDs are freed once the import replaces them. Keeping them alive for an undo would need the janitor to know about the backup file, which is more machinery than it's worth.
3. **What's in a backup:**
   - **Included:**
     - All four Room tables: pages, cells, spans, dock, folders with their name, swipe action, cover mode and custom icon, widget positions and providers, renames, icon overrides and hidden apps.
     - Every key of the `settings` DataStore: gestures, icons, labels, grid, dock, drawer, folders, general and the default page.
     - The images in `filesDir/icons/` that those rows use.
   - **Excluded:** launch history, widget IDs, the accessibility service state.
4. **Missing apps:**
   - A home cell or dock slot whose app isn't installed stays empty. Nothing else moves.
   - A folder entry is dropped and the others keep their order.
   - A folder whose apps are all missing is dropped, as the layout already deletes empty folders. A folder left with one app stays a folder, as Nova does.
   - A swipe target or gesture app that is missing falls back: the folder's swipe becomes "first app", and the gesture its default.
   - A widget whose provider isn't installed is dropped.
   - Customizations of missing apps are dropped.
   - The report counts distinct apps skipped, widgets skipped and folders dropped.
   - An app that is installed under another launcher activity follows it (`AppPresence.Moved`).
   - An app in a paused work profile is kept (`Unknown`), as the cleaner does.
5. **Icon pack:** the setting is restored even if the pack isn't installed. Icons fall back to the system icons until it is installed, and the summary says "Icon pack *x* isn't installed".
6. **Grid:** the backup's grid, dock slots and every other setting are restored. The layout is fitted to that grid while it is built (`LayoutFit`), so a damaged backup with overlapping or out-of-range items still restores without losing anything. Trailing empty pages are trimmed, as after any layout change.
7. **Layout lock** doesn't block an import: import is an explicit action in Settings. If the backup had the lock on, the restored layout is locked.
8. **JSON with `org.json`, not kotlinx.serialization:** no new dependency or compiler plugin. The format is small and hand-written codecs are what M4–M6 already use.
9. **The schema migration mechanism exists but has no steps yet**, because schema 1 is the first. Its test injects a fake 0→1 step, so the path is proven before it is needed.
10. **The work-profile kinds** are `PERSONAL`, `WORK` and `PRIVATE` (Android 15's private space). Clone profiles and other types are treated as `WORK`.
11. **Polish:** nine items.
    - Task 6: a failed grid or dock save is reported; Columns then Rows no longer reverts one; settings and Edit writes on `appScope` can't crash the launcher.
    - Task 7: no preview flash before a custom folder icon; launch history survives a read error; no blank cells in the icon picker; the Edit name hint shows unfocused; a configure result is matched to its widget.
    - Task 4: the start-up icon sweep can't race an image import.

    Deferred again:
    - the work-profile widget that shows "Tap to set up" while its profile is paused;
    - the home gate's frame of default grid;
    - the cold-start default-page scroll;
    - `WidgetViewCache.clear()`;
    - the icon LRU budget;
    - the SYSTEM shape preview;
    - the `IconPackParser` catch-all;
    - the shared `pendingFiles`.

    Of these, the paused work-profile widget is the one I'd take next. Tapping it today rebinds the widget and loses its configuration. It is a little more than a minor fix (a new widget state), so it's left out of this milestone.

## Review Focus

1. **A failed or interrupted import leaves the old setup, or the whole new one, never a mix.** Covered by:
   - `applyFailureInRoomChangesNothing`: the transaction throws, so rows, settings and icon files are unchanged, and the new images and the journal are gone.
   - `beforeImportSaveFailureAborts`.
   - `pendingSettingsFinishedAtStart`: the journal is present, and `layoutConfig` emits only after the settings are written.
   - `staleReconcileCantDeleteNewRows`: a reconcile verdict for an old id after the import deletes nothing.
2. **Hostile or broken archives must fail cleanly and change nothing.** Covered by:
   - Zip-slip names (`icons/../x.png`, `/backup.json`, `icons/a/b.png`).
   - Duplicate entries, a truncated zip, a non-zip, a zip bomb (a small file inflating past the limit).
   - Deeply nested JSON (a `StackOverflowError` caught as `DAMAGED`).
   - Wrong value types in `settings` (`DAMAGED`, not a later `ClassCastException`).
   - Pinned in `BackupZipTest` and `BackupJsonTest`. `BackupManagerTest.badArchiveChangesNothing` checks that the database, settings and icons are untouched.
3. **Profiles map back correctly.** A work app exported from serial 10 imports to this install's work serial, and its icon override and gesture binding follow it. With no work profile, the work apps are skipped and counted. Pinned by `workAppsMapToCurrentWorkSerial` and `noWorkProfileSkipsWorkApps`.
4. **The round trip loses nothing.** Export, then import into a clean database, gives the same pages, cells, spans, dock, folders (name, order, swipe, cover, icon), widgets (as placeholders), customizations, images (same pixels, new names) and settings. Pinned by `roundTripIsLossless`.
5. **The icon-file sweep races an import.** The sweep at start-up must never delete an image staged for an import, or picked in the Edit screen, before its row is committed. Pinned by `sweepWaitsForImport` (the M6a minor).

---

### Task 1: The backup model and `backup.json` codec

**Files:** (paths under `app/src/main/java/io/github/simplelauncher/` unless they start with `app/`)
- Create:
  - `backup/BackupModel.kt`
  - `backup/BackupJson.kt`
  - `backup/BackupMigrations.kt`
- Test: `app/src/test/java/io/github/simplelauncher/backup/BackupJsonTest.kt` (Robolectric, for `org.json`)

**Interfaces:**
- Produces:
  - `enum class ProfileKind { PERSONAL, WORK, PRIVATE }`
  - `data class AppRef(val packageName: String, val className: String, val profile: ProfileKind)`
  - `sealed interface BackupIcon { data class Pack(val packageName: String, val drawable: String); data class Image(val file: String) }`
  - `sealed interface BackupSwipe { None; FirstApp; data class App(val index: Int); data class Action(val token: String); data class LaunchApp(val app: AppRef) }`
  - `sealed interface BackupItem { val container: Container; val page: Int; val x: Int; val y: Int }`, with:
    - `App(…, app: AppRef)`
    - `Folder(…, name: String, coverMode: Boolean, swipe: BackupSwipe, icon: BackupIcon?, apps: List<AppRef>)`
    - `Widget(…, spanX: Int, spanY: Int, provider: AppRef)`
    - `container` is `DESKTOP` or `DOCK`, never `FOLDER`.
  - `data class BackupCustomization(val app: AppRef, val label: String?, val icon: BackupIcon?, val hidden: Boolean)`
  - `sealed interface SettingValue { Int, Long, Bool, Str, App(AppRef) }`. Each one wraps `value`.
  - `data class Backup(val createdAt: Long, val appVersion: String, val pageCount: Int, val items: List<BackupItem>, val customizations: List<BackupCustomization>, val settings: Map<String, SettingValue>)`
  - `enum class BackupError { NOT_A_BACKUP, DAMAGED, TOO_NEW, TOO_LARGE, READ_FAILED, SAVE_CURRENT_FAILED, WRITE_FAILED }`
  - `class BackupException(val error: BackupError) : Exception()`
  - `object BackupJson`:
    - `FORMAT` and `SCHEMA_VERSION = 1`.
    - `fun encode(b: Backup): String`
    - `fun decode(text: String, migrations: List<JsonMigration> = BackupMigrations.ALL): Backup` throws `BackupException`.
    - It validates every limit and enum in Global Constraints. Every `icon.image` must pass the name check, else `DAMAGED`.
  - `data class JsonMigration(val from: Int, val migrate: (JSONObject) -> JSONObject)`; `object BackupMigrations { val ALL: List<JsonMigration> = emptyList() }`.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  @Test fun encodeDecodeRoundTrip()        // a Backup with each item kind, every swipe kind, both icon kinds, every SettingValue -> decode(encode(b)) == b
  @Test fun schemaFieldsAsDocumented()     // encode -> JSONObject has format, schemaVersion 1, layout.items[0].app.profile == "PERSONAL", settings["grid.columns"].int == 4
  @Test fun newerVersionRefused()          // schemaVersion 2 -> BackupException(TOO_NEW)
  @Test fun olderVersionMigrated()         // schemaVersion 0 JSON with "pages" instead of "pageCount"; migrations = listOf(JsonMigration(0) { rename }) -> pageCount read
  @Test fun missingStepIsDamaged()         // schemaVersion 0, migrations empty -> DAMAGED
  @Test fun wrongFormatRefused()           // {"format":"nova"} -> NOT_A_BACKUP; "[]" -> NOT_A_BACKUP; "{" -> DAMAGED
  @Test fun badValuesAreDamaged()          // container "FOLDER"; page -1; spanX 0; profile "GUEST"; image "../x.png"; swipe index -1 -> each DAMAGED
  @Test fun limitsEnforced()               // 10_001 items -> TOO_LARGE; pageCount 101 -> TOO_LARGE; 1_025-char name -> TOO_LARGE
  @Test fun deepNestingIsDamaged()         // "{\"a\":" * 100_000 -> DAMAGED (StackOverflowError caught), no crash
  ```
- [ ] **Step 2: Confirm they fail** (`--tests '*BackupJsonTest*'`).
- [ ] **Step 3: Implement.** `decode` catches `JSONException`, `ClassCastException`, `IllegalArgumentException` and `StackOverflowError`, and turns each into `DAMAGED`. A swipe `index` past the folder's apps is `DAMAGED`. Out-of-grid coordinates are not: `LayoutFit` repairs them in Task 3.
- [ ] **Step 4: Confirm they pass** (517 + 9), then the build check.
- [ ] **Step 5: Commit.** `feat: versioned backup.json model and codec`

---

### Task 2: The archive, with limits and safe names

**Files:**
- Create: `backup/BackupZip.kt`
- Modify: `apps/CustomIconFiles.kt`: `companion fun isValidName(name: String): Boolean` (the existing `NAME` check, now public).
- Test: `app/src/test/java/io/github/simplelauncher/backup/BackupZipTest.kt` (plain JVM)

**Interfaces:**
- Consumes: `BackupException`, `BackupError` (Task 1).
- Produces:
  - `data class ZipLimits(val jsonBytes: Int = 4 shl 20, val imageBytes: Int = 1 shl 20, val totalImageBytes: Int = 32 shl 20, val entries: Int = 2_000)`
  - `class BackupArchive(val json: String, val images: Map<String, ByteArray>)`
  - `object BackupZip`:
    - `fun write(out: OutputStream, json: String, images: Map<String, File>)`: `backup.json` first, then `icons/<name>`.
    - `fun read(input: InputStream, limits: ZipLimits = ZipLimits()): BackupArchive`. It throws `BackupException`: `TOO_LARGE`, `DAMAGED`, or `READ_FAILED` for an `IOException` that isn't a zip format error.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  @Test fun writeReadRoundTrip()           // json + two images -> read gives the same json and bytes
  @Test fun zipSlipNamesRejected()         // entries "icons/../evil.png", "/backup.json", "icons/a/b.png", "icons/x.jpg", "other.txt" -> each DAMAGED
  @Test fun duplicateEntryRejected()       // backup.json twice -> DAMAGED
  @Test fun missingJsonRejected()          // only icons -> NOT_A_BACKUP
  @Test fun truncatedZipIsDamaged()        // a valid zip cut at half its bytes -> DAMAGED
  @Test fun notAZipIsNotABackup()          // random bytes / a PNG -> NOT_A_BACKUP
  @Test fun inflatedSizeLimited()          // 10 MiB of zeros deflated as backup.json (tiny on disk) -> TOO_LARGE, and read stops early (count bytes read)
  @Test fun tooManyEntries()               // 2_001 empty valid image entries -> TOO_LARGE
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement** with `ZipInputStream`, counting the bytes inflated per entry and in total, and checking names before reading any data.
  - A stream with no entries is `NOT_A_BACKUP`.
  - `ZipException` and `EOFException` are `DAMAGED`.
- [ ] **Step 4: Confirm they pass**, then the build check.
- [ ] **Step 5: Commit.** `feat: backup archive with size limits and safe entry names`

---

### Task 3: From the stored state to a backup, and back

**Files:**
- Create:
  - `backup/ProfileMap.kt`: `ProfileMap` plus `androidProfileMap(context)`.
  - `backup/BackupExport.kt`
  - `backup/BackupRestore.kt`
  - `settings/SettingsCodec.kt`
- Modify:
  - `settings/SettingsRepository.kt`: uses `SettingsCodec.gestureKey`; adds `storedValues()` and `replaceAll(…)`.
  - `layout/db/LayoutDao.kt` and `layout/db/CustomizationDao.kt`: the queries listed in Global Constraints.
- Test:
  - `app/src/test/java/io/github/simplelauncher/backup/BackupExportTest.kt`
  - `.../backup/BackupRestoreTest.kt`
  - `.../settings/SettingsCodecTest.kt`

**Interfaces:**
- Consumes: Task 1's model; `LayoutFit.plan`, `AppPresence`, `ActionCodec`, `AppearanceCodec`, `GestureBindings`.
- Produces:
  - `class ProfileMap(private val kinds: Map<Long, ProfileKind>)`:
    - `fun kindOf(serial: Long): ProfileKind?`
    - `fun serialFor(kind: ProfileKind): Long?`: the lowest serial of that kind.
  - `data class DbSnapshot(val items: List<HomeItemEntity>, val folders: List<FolderEntity>, val pageCount: Int, val customizations: List<AppCustomizationEntity>)`
  - `object BackupExport { fun toBackup(db: DbSnapshot, settings: Map<String, Any>, profiles: ProfileMap, imageExists: (String) -> Boolean, now: Long, appVersion: String): Backup }`:
    - Rows whose serial has no kind (a profile removed) are left out.
    - Images that don't exist on disk lose their reference.
    - `gesture.*` values that are `APP:` tokens become `SettingValue.App`.
  - `data class ImportReport(val skippedApps: Int, val skippedWidgets: Int, val droppedFolders: Int, val widgetsToSetUp: Int, val missingIconPack: String?)`
  - `data class RestorePlan(val items: List<BackupItem>, val pageCount: Int, val customizations: List<Pair<AppKey, BackupCustomization>>, val settings: Map<String, Any>, val report: ImportReport)`: the items are already resolved to live keys; see `toRows`.
  - `object BackupRestore`:
    - `suspend fun plan(b: Backup, profiles: ProfileMap, presence: suspend (AppKey) -> AppPresence, widgetPresence: suspend (WidgetProvider) -> AppPresence, packInstalled: (String) -> Boolean): RestorePlan`. It applies decision 4. `settings` is `SettingsCodec.canonical(...)` of the mapped values.
    - `fun toRows(plan: RestorePlan, config: LayoutConfig, firstId: Long, images: Map<String, String>): DbSnapshot`:
      - Ids are `firstId, firstId + 1, …`. The folder row's id is the `FolderEntity` id, and `swipeEntryId` is its entry's new id.
      - Top-level items are passed through `LayoutFit.plan(…, to = config)`, then trailing empty pages are trimmed.
      - `images` maps backup image names to the new file names. A name missing from it drops that icon.
    - `config` comes from the plan's settings (`AppearanceCodec.read`).
  - `object SettingsCodec`:
    - `fun gestureKey(g: Gesture): Preferences.Key<String>`
    - `fun canonical(values: Map<String, Any>): Map<String, Any>`: typed values into `mutablePreferencesOf`, read through `AppearanceCodec` and `GestureBindings.fromTokens`, then written onto empty preferences. It throws `BackupException(DAMAGED)` on a `ClassCastException`.
  - `SettingsRepository`:
    - `suspend fun storedValues(): Map<String, Any>` (key name to value). It throws `IOException`.
    - `suspend fun replaceAll(values: Map<String, Any>): Boolean`: `clear()` plus every value, in one `edit`.
  - DAO additions:
    - `LayoutDao`: `clearItems()`, `clearFolders()`, `clearMeta()`, `@Insert insertAll(List<HomeItemEntity>)`, `@Insert insertFolders(List<FolderEntity>)`, `@Query("SELECT MAX(id) FROM home_items") maxItemId(): Long?`.
    - `CustomizationDao`: `clear()`, `@Insert(REPLACE) putAll(List<…>)`.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  // BackupExportTest (Robolectric)
  @Test fun foldersNestTheirAppsInOrder()        // folder with entries x=1,0 -> apps in x order; swipe APP(entry at x=1) -> App(index 1)
  @Test fun serialsBecomeKinds()                 // serial 0 PERSONAL, 10 WORK -> AppRef.profile WORK; a serial with no kind -> row left out
  @Test fun gestureAppTokenBecomesAppRef()       // "gesture.SWIPE_UP" = "APP:p/p.Main#10" -> SettingValue.App(AppRef(p, p.Main, WORK))
  @Test fun widgetIdsNotExported()               // widget row with appWidgetId 42 -> encoded JSON has no "42"
  @Test fun missingImageDropsReference()         // iconFile "a.png", imageExists false -> icon null
  // BackupRestoreTest (Robolectric)
  @Test fun workAppsMapToCurrentWorkSerial()     // backup WORK app + WORK customization + WORK gesture app; profiles {0 PERSONAL, 13 WORK} -> keys #13 everywhere
  @Test fun noWorkProfileSkipsWorkApps()         // profiles {0 PERSONAL} -> work apps skipped, skippedApps == distinct work apps
  @Test fun missingAppLeavesCellEmpty()          // desktop app at (2,1) missing -> no row there; other items keep their cells
  @Test fun folderAllMissingDropped()            // folder of two missing apps -> no folder row, droppedFolders 1
  @Test fun folderSwipeTargetMissingFallsBack()  // swipe App(1), app 1 missing -> FolderEntity.swipeAction FIRST_APP
  @Test fun movedAppFollowsActivity()            // presence Moved(p/p.New) -> row appKey p/p.New
  @Test fun unknownPresenceKept()                // paused profile -> kept
  @Test fun widgetsBecomePlaceholders()          // widget provider present -> row appWidgetId null, widgetsToSetUp 1; provider Missing -> skippedWidgets 1
  @Test fun idsStartAboveFirstId()               // firstId 500 -> every id >= 500; folder entry folderId == folder row id
  @Test fun layoutFittedToBackupGrid()           // settings grid 4×4, an app at x=6 and two items on one cell -> all in bounds, no overlap, nothing lost
  @Test fun missingIconPackReported()            // icons.pack "com.gone", packInstalled false -> report.missingIconPack "com.gone", setting kept
  // SettingsCodecTest
  @Test fun canonicalDropsUnknownAndClamps()     // {"foo": 1, "grid.columns": 20} -> no "foo", grid.columns 8
  @Test fun canonicalWrongTypeIsDamaged()        // "grid.columns" = "four" -> BackupException(DAMAGED)
  @Test fun replaceAllIsOneEdit()                // replaceAll(map) then storedValues() == map; old keys gone
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.**
  - `androidProfileMap` reads `UserManager.userProfiles`. The own user is `PERSONAL`. On API 35+, `getLauncherUserInfo(user)?.userType == USER_TYPE_PROFILE_PRIVATE` is `PRIVATE`. Everything else is `WORK`.
  - `plan` checks each distinct `AppKey` once.
- [ ] **Step 4: Confirm they pass**, plus `SettingsRepositoryTest` and `AppearanceCodecTest`, then the build check.
- [ ] **Step 5: Commit.** `feat: map the layout and settings to a portable backup and back, by profile kind`

---

### Task 4: `BackupManager`: export, read, apply, undo

**Files:**
- Create:
  - `backup/BackupManager.kt`
  - `backup/PendingSettings.kt`: the journal.
  - `backup/SnapshotStore.kt`: `read()` and `replace(...)`, each one Room transaction.
- Modify:
  - `AppContainer.kt`: `iconFilesLock: Mutex`, `backup: BackupManager`, the start-up sweep under the lock, and `layoutConfig` gated on the journal.
  - `layout/LayoutSettingsWriter.kt`: `suspend fun <T> exclusive(block: suspend () -> T): T` on the existing mutex.
  - `edit/AppEditActivity.kt` and `edit/FolderIconActivity.kt`: photo-picker imports hold `iconFilesLock` until their row is stored (the M6a sweep race).
- Test: `app/src/test/java/io/github/simplelauncher/backup/BackupManagerTest.kt` (Robolectric, `@GraphicsMode(NATIVE)`, in-memory DB, temp dirs), `.../backup/RoundTripTest.kt`

**Interfaces:**
- Consumes: Tasks 1–3; `CustomIconFiles`, `LayoutSettingsWriter`, `SettingsRepository`.
- Produces:
  - `class SnapshotStore(db: LauncherDatabase)`:
    - `suspend fun read(): DbSnapshot`
    - `suspend fun replace(build: (firstId: Long) -> DbSnapshot)`: one transaction. `firstId = (maxItemId() ?: 0) + 1`, then clear all four tables, then insert.
  - `class PendingSettings(file: File)`:
    - `fun write(values: Map<String, Any>)`: temp file, then rename.
    - `fun read(): Map<String, Any>?`
    - `fun delete()`
    - `suspend fun finish(settings: SettingsRepository)`: `replaceAll`, then `delete` on success.
  - `data class ImportPreview(val createdAt: Long, val pages: Int, val apps: Int, val folders: Int, val widgets: Int, val columns: Int, val rows: Int, val report: ImportReport)`. It is built from the plan, before anything is written.
  - `class BackupManager(…)`:
    - `suspend fun export(out: OutputStream)`: throws `BackupException(READ_FAILED / WRITE_FAILED)`.
    - `suspend fun read(input: InputStream): ReadyImport`, where `ReadyImport` holds `preview` plus the plan and image bytes (internal).
    - `suspend fun apply(ready: ReadyImport): ImportReport`: the six steps of the Architecture section. Throws `SAVE_CURRENT_FAILED` or `WRITE_FAILED`.
    - `fun lastBeforeImport(): Long?`: the file's mtime, or null.
    - `suspend fun readBeforeImport(): ReadyImport`.
    - Everything runs on `Dispatchers.IO`.
  - The `AppContainer` start-up: `layoutConfig = flow { pendingSettings.finish(settings); emitAll(settings.storedAppearance.map { it.layout }) }.stateIn(…, null)`.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  // RoundTripTest
  @Test fun roundTripIsLossless()                 // seed: 3 pages, dock with a folder (custom image, cover mode, swipe App), a 4×2 widget, renames/overrides/hidden, non-default settings + gesture app
                                                  // export -> fresh DB + fresh settings + empty icons dir -> read + apply
                                                  // -> same items modulo ids (positions, spans, folder order, swipe, cover), widget appWidgetId null,
                                                  //    same customizations, image pixels equal (new names), storedValues() equal
  // BackupManagerTest
  @Test fun applyReplacesEverything()             // old layout + customizations gone; layout_meta pageCount from backup
  @Test fun beforeImportSaved()                   // after apply, lastBeforeImport() != null; readBeforeImport().preview matches the old layout's counts
  @Test fun beforeImportSaveFailureAborts()       // backups dir not writable -> SAVE_CURRENT_FAILED; DB, settings, icons unchanged
  @Test fun applyFailureInRoomChangesNothing()    // SnapshotStore fake throws in replace -> WRITE_FAILED; DB, settings unchanged; no new icon files; no journal
  @Test fun badArchiveChangesNothing()            // read(zip-slip archive) throws DAMAGED; nothing written anywhere
  @Test fun pendingSettingsFinishedAtStart()      // journal present -> container-level helper: layoutConfig null until replaceAll done, then the journal's grid
  @Test fun staleReconcileCantDeleteNewRows()     // verdicts for old ids computed, apply, then reconcile's transaction -> new rows intact
  @Test fun sweepWaitsForImport()                 // hold iconFilesLock mid-apply; launch the sweep -> staged images survive; after release the old unused files are gone
  @Test fun oldImagesDeletedAfterImport()         // an old override image not in the backup -> deleted after apply
  @Test fun exportFailsCleanly()                  // settings read throws IOException -> READ_FAILED, nothing written to out
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.**
  - `apply` takes `layoutSettings.exclusive { iconFilesLock.withLock { … } }` in that order. The sweep takes only `iconFilesLock`, so the order can't deadlock.
  - `staleReconcileCantDeleteNewRows` relies on the id offset; no change to `reconcile`.
- [ ] **Step 4: Confirm they pass**, plus `LayoutRepository*`, `LayoutCleanerTest`, `CustomIconFilesTest`, then the build check.
- [ ] **Step 5: Commit.** `feat: export and import the whole setup, saving the current one first`

---

### Task 5: The Backup settings area

**Files:**
- Create:
  - `settings/BackupSettingsScreen.kt`
  - `settings/BackupViewModel.kt`
- Modify:
  - `settings/SettingsScreen.kt`: `SettingsSection.BACKUP`, last.
  - `settings/SettingsActivity.kt`: `Screen.BACKUP` and the two file-picker launchers.
  - `res/values/strings.xml`.
  - `README.md`: Backup in the settings overview; the 7 row ✅.
- Test: `app/src/test/java/io/github/simplelauncher/settings/BackupSettingsTest.kt` (Compose), plus `SettingsScreensTest.mainListsEightAreasInOrder`, renamed `mainListsNineAreasInOrder`.

**Interfaces:**
- Consumes: `BackupManager` (Task 4).
- Produces:
  - `sealed interface BackupUiState`:
    - `Idle`
    - `Working`
    - `Confirm(preview: ImportPreview, undo: Boolean)`
    - `Imported(report: ImportReport)`
    - `Exported`, `ExportFailed`
    - `Failed(error: BackupError)`
  - `class BackupViewModel(manager: BackupManager, scope: CoroutineScope)`:
    - `export(uri)`, `pick(uri)`, `confirm()`, `cancel()`, `undo()`, `dismiss()`.
    - `apply` runs on `scope` (the app scope), so leaving Settings doesn't cancel it.
    - The `ReadyImport` waiting for confirmation is held in the ViewModel. After a process death the user picks the file again.
  - `BackupSettingsScreen(state, lastBeforeImport: Long?, onExport, onImport, onUndo, onConfirm, onCancel, onDismiss, onBack)`:
    - Rows: "Export backup" ("Save your home screen and settings to a file"), "Import backup" ("Replace your home screen and settings with a backup").
    - "Restore setup from before the last import" ("Saved %1$s"), shown only when `lastBeforeImport != null`.
    - `Working`: an indeterminate progress row; the other rows are disabled.
    - `Confirm` dialog:
      - Title "Replace your setup?".
      - Body: "Backup from %1$s: %2$d pages, %3$d apps, %4$d folders, %5$d widgets. Grid %6$d × %7$d."
      - When non-zero: "%1$d apps aren't installed and will be skipped." and "Widgets will need to be set up again."
      - When set: "Icon pack %1$s isn't installed."
      - Last: "Your current setup is saved first, so you can undo this."
      - Buttons Replace and Cancel.
    - `Imported` dialog: "Backup restored", then the skipped, dropped-folder and widget lines that apply. "Tap each widget on the home screen to set it up."
    - `Failed` messages, one per `BackupError`:
      - `NOT_A_BACKUP`: "This file isn't a Simple Launcher backup."
      - `DAMAGED`: "This backup is damaged and can't be imported."
      - `TOO_NEW`: "This backup was made by a newer version of Simple Launcher. Update the app to import it."
      - `TOO_LARGE`: "This backup is too large to import."
      - `READ_FAILED`: "Couldn't read the file."
      - `SAVE_CURRENT_FAILED`: "Couldn't save your current setup first, so nothing was changed."
      - `WRITE_FAILED`: "Couldn't import the backup. Nothing was changed."
      - `ExportFailed`: "Couldn't save the backup."
    - The file picker's suggested name is `simple-launcher-YYYY-MM-DD.zip`. A failed export deletes the half-written document (`DocumentsContract.deleteDocument`, guarded).
    - Dates use `DateFormat.getDateTimeInstance(MEDIUM, SHORT)`.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  @Test fun mainListsNineAreasInOrder()          // … General, Backup
  @Test fun confirmShowsSummary()                // Confirm(preview 3 pages, 40 apps, skippedApps 2, widgets 1) -> texts "3 pages", "2 apps aren't installed", "set up again", "saved first"
  @Test fun replaceCallsConfirm()                // click Replace -> onConfirm once; Cancel -> onCancel
  @Test fun undoRowOnlyWithFile()                // lastBeforeImport null -> no undo row; set -> row with "Saved"
  @Test fun failedShowsTooNewMessage()           // Failed(TOO_NEW) -> "newer version" text
  @Test fun workingDisablesRows()                // Working -> Export row not clickable
  @Test fun viewModelFlow()                      // fake manager: pick -> Working -> Confirm; confirm -> Imported(report); read throws DAMAGED -> Failed(DAMAGED)
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.** Every string goes in `strings.xml`, using `<plurals>` for the counts.
- [ ] **Step 4: Confirm they pass**, then the build check.
- [ ] **Step 5: Commit.** `feat: Backup settings with export, import and undo`

---

### Task 6: Polish — settings writes that fail are reported, never crash

Covers the M6b minors "a failed grid save isn't reported" and "quick Columns-then-Rows changes can revert one", and the M6a minor "`appScope` writes are unguarded".

**Files:**
- Modify:
  - `settings/SettingsActivity.kt`: `save { }` becomes `save { ok }`. It catches `Exception` (rethrowing `CancellationException`), and a false result or an exception shows the toast "Couldn't save the setting".
  - `edit/AppEditActivity.kt` and `edit/FolderIconActivity.kt`: the same guard around their `appScope` writes.
  - `layout/LayoutSettingsWriter.kt`: `setColumns(n)` and `setRows(n)`, each reading the other dimension from the stored settings inside the mutex; `setGrid` is kept for tests and import.
  - `settings/HomeSettingsScreen.kt`: `onColumns` and `onRows` replace `onGrid`.
  - `res/values/strings.xml`.
- Test: `.../layout/LayoutSettingsWriterTest.kt`, `.../settings/SettingsScreensTest.kt`, `.../settings/SaveGuardTest.kt` (JVM)

**Interfaces:**
- Produces:
  - `suspend fun guardedSave(block: suspend () -> Boolean, onFailure: () -> Unit)`, a top-level function in `settings/SaveGuard.kt`. It is the testable core of `save`.
  - `LayoutSettingsWriter.setColumns(columns: Int): Boolean`, `setRows(rows: Int): Boolean`.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  @Test fun columnsThenRowsBothKept()            // setColumns(4) and setRows(4) launched together -> stored 4×4
  @Test fun guardReportsFalse()                  // block returns false -> onFailure once
  @Test fun guardReportsException()              // block throws SQLiteException -> onFailure once, no crash
  @Test fun guardRethrowsCancellation()
  @Test fun homeSlidersCallSeparately()          // Columns slider to 4 -> onColumns(4), onRows not called
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Confirm they pass**, then the build check.
- [ ] **Step 5: Commit.** `fix: report settings that couldn't be saved; columns and rows no longer overwrite each other`

---

### Task 7: Polish — icons and widgets

Covers:
- M6b: "a custom folder icon flashes the preview before loading" and "launch history stops updating after a read error".
- M6a: "the icon picker shows blank cells" and "the Edit name hint shows only when focused".
- M5: "the configure result isn't checked against the pending ID".

**Files:**
- Modify:
  - `folder/FolderIcon.kt`: while a custom icon is loading, draw an empty box of the icon's size. Draw the preview only once the load has failed.
  - `drawer/LaunchHistory.kt`: `launches` retries read errors like `SettingsRepository.prefs`: defaults once, then a retry after 1 s. The flow never ends.
  - `edit/IconPackPickerScreen.kt`: a cell whose drawable fails to load is removed from the grid, not left blank.
  - `edit/AppEditScreen.kt`: no floating label. The heading "Name" sits above the field, and the placeholder (the app's own name) shows whenever the field is empty.
  - `widget/WidgetAddFlow.kt`: `onConfigureResult(ok: Boolean, appWidgetId: Int?)`. A result whose `EXTRA_APPWIDGET_ID` is present and differs from the pending ID is ignored (`AddStep.Done`, pending kept). Its caller in `HomeActivity` passes the extra.
- Test: `FolderStyleTest`, `LaunchHistoryRepositoryTest`, `WidgetAddFlowTest`, `AppEditScreenTest`, plus `.../edit/IconPackPickerTest.kt` (new, Compose)

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  @Test fun customIconLoadingShowsNoPreview()    // FolderStyleTest: cache returns after a delay -> no PREVIEW_ICON_TAG node before; CUSTOM_ICON_TAG after
  @Test fun customIconFailureShowsPreview()      // cache returns null -> preview nodes
  @Test fun historyKeepsFlowingAfterReadError()  // store throws IOException once, then data -> emits empty, then the entries
  @Test fun failedDrawablesNotShown()            // loadIcon null for "b" -> no node "b"; "a" shown
  @Test fun nameHintShownUnfocused()             // AppEditScreen, empty name, not focused -> placeholder text (system label) displayed
  @Test fun configureResultForOtherIdIgnored()   // pending 7; onConfigureResult(true, 9) -> Done, pending still 7, nothing placed
  @Test fun configureResultWithoutIdAccepted()   // onConfigureResult(true, null) -> Place (some configure activities omit the extra)
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Confirm they pass**, plus `FolderGesturesTest`, `WidgetPickerTest` and `DrawerStyleTest`, then the build check.
- [ ] **Step 5: Commit.** `fix: no preview flash before a folder icon, picker without blank cells, Edit name hint, launch history survives read errors, configure result matched to its widget`

---

### Task 8: Device checks and status

Task 4 already fixes the ninth polish item, the M6a sweep race.

**Files:**
- Modify: `README.md` (if Task 5 missed anything) and the memory notes (milestone status, the minors deferred again).

- [ ] **Step 1: Back up** `launcher.db` with `-wal`/`-shm`, plus `settings.preferences_pb`, to the scratchpad (Global Constraints). Then install.
- [ ] **Step 2: Device checks driven over adb.** Check that the phone is unlocked and nothing else is on top first.
  1. **Export** to Downloads through the file picker. `adb pull` the zip, unzip it in a scratch dir, and check that `backup.json` matches the format and the `icons/` entries are present.
  2. **Import the same file:** the summary counts match the home screen. After Replace, home looks the same, widgets show "Tap to set up", and tapping one sets it up again.
  3. **Undo** restores the setup from before the import (its widgets are placeholders too, decision 2).
  4. **A backup with a missing app:** edit the pulled `backup.json` to add a non-installed package, rezip and push it. The summary says "1 app isn't installed".
  5. **A tampered zip** (a zip-slip entry) and a **renamed PNG**: each shows the error and changes nothing. Compare a DB dump before and after.
  6. **A backup taken at 4×5**, imported while the grid is 5×6: the grid becomes 4×5 and nothing is lost.
  7. **Polish:** the toast for a refused save can't be forced on device, so it is covered by tests. Check the folder icon shows no preview flash, the Edit name hint, and that the icon picker has no blank cells.
- [ ] **Step 3: Restore** the owner's DB and settings from Step 1 (`am force-stop`, then `exec-in`, then delete `-wal`/`-shm`). Check that home is the owner's layout again.
- [ ] **Step 4: Owner checks**, listed in the final report:
  - Export to a cloud folder (Drive) through the file picker, then import from it.
  - The work-profile apps (and a work-app gesture) come back in the work profile.
  - Import while the work profile is paused: the work apps are kept, and appear once it is resumed.
  - A real "export, clear data (or a second phone), import" round trip.
  - Force-stop during an import, if you can catch it: home must be either the old setup or the new one, never a mix.
- [ ] **Step 5: Commit.** `docs: milestone 7 status`
