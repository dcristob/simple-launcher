# Milestone 8 — Nova Launcher Backup Import Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Goal 11 of the spec.
- Settings → Backup → "Import Nova backup" reads a `.novabackup` and shows what it will bring and what it skips.
- After the user confirms, it replaces the home screen and dock with Nova's: pages, cells, folders (name, apps, swipe action) and widgets as "Tap to set up". It also adopts Nova's grid, dock and drawer size and its gestures.
- Everything else is skipped and counted.
- **Polish:** seven minors from the M7 review (Tasks 6 and 7), plus a time-boxed look at the flaky `HomeViewModelTest`.

**Architecture:**
- **A `.novabackup` becomes the existing `Backup` model; everything after that is M7.**
  - `NovaBackupReader` = `NovaZip` (archive and limits) + `NovaDb` (a private read-only SQLite copy) + `NovaPrefs` (`nova.xml`) + `NovaMapper` (pure: rows and prefs → `Backup` + `NovaSummary`).
  - `BackupManager.readNova` merges that `Backup` with the current customizations and settings (decision 1). It runs the merged result through `BackupJson.encode` → `decode`, so every M7 limit and check applies unchanged. Then it continues like `read`: `BackupRestore.plan`, `ImportPreview`, `ReadyImport`.
  - `apply` and undo are untouched: the pre-import save, the journal, one Room transaction, one DataStore edit, the sweep.
- **Pure logic decides, thin glue applies**, as in M2–M7.
  - `NovaIntent` and `NovaMapper` are plain Kotlin, tested on the JVM.
  - `NovaDb` and `NovaPrefs` need Android's SQLite and `XmlPullParser`, so their tests run on Robolectric.
- **Synthetic fixtures only.** Tests build `.novabackup` files in code: `SQLiteDatabase` on Robolectric, then `ZipOutputStream`. No real backup, package name, folder name or layout from the owner's file goes into the repo.

**Tech Stack:** Everything from M7. No new dependencies:
- `android.database.sqlite` to read `nova.db`.
- `android.util.Xml` (`XmlPullParser`) to read `nova.xml`.
- `java.util.zip`.

**Spec:** `docs/superpowers/specs/2026-12-05-simple-launcher-design.md`. This plan covers goal 11 in full. Its format assumptions come from the investigation below, not from Launcher3.

## The Nova format, as found

Investigated on 2026-12-06 on real backups from Nova 8 (DB `user_version` 37) and Nova 9 (`user_version` 38). The schemas match, except for a new unused column `drawer_groups.category_id` in v38. (The backups themselves, and anything about their content, stay out of the repo.)

- **Archive:** a zip.
  - `nova.db` (SQLite) and `nova.xml` (Nova's SharedPreferences).
  - `supportDetails.txt` (diagnostics).
  - Nova 9 adds `cards.datastore` (search cards, protobuf) and `com.teslacoilsw.launcher_preferences.xml` (ad-consent strings only).
  - Only `nova.db` and `nova.xml` are used.
- **`favorites`** (the only table with layout data). The columns used:
  - `_id`, `container`, `screen`, `cellX`, `cellY`, `spanX`, `spanY` (all four are **REAL**: the "5x5 subgrid" allows half cells, e.g. spans of 4.5).
  - `itemType`, `intent`, `appWidgetProvider`, `profileId`, `rank`, `title`, `flingUpIntent`.
  - `container`:
    - `-100` is the desktop, `-101` the dock.
    - A positive value is the `_id` of a folder row.
    - `≤ -200` are Nova 9's automatic drawer category folders.
    - One sentinel row has `_id -1`, a null container and `itemType -1`.
  - `itemType`: `0` app, `2` folder, `4` widget, `6` deep shortcut (category `com.android.launcher3.DEEP_SHORTCUT`).
  - Desktop: `screen` is the page index (0…n−1; `nova.xml` `workspace_screen_count` = n), and `cellX`/`cellY` is the cell. Dock: `screen` 0, with `cellX` as the slot.
  - Folder contents are ordered by `rank`. Their `cellX`/`cellY` are meaningless (some are −0.5).
  - A folder's `title` is its name, possibly empty.
  - `flingUpIntent` holds `label$<intent>`, or null. It can be:
    - a Nova action, `#Intent;action=com.teslacoilsw.launcher.ACTION;…;component=com.teslacoilsw.launcher/.NovaShortcutHandler;S.LAUNCHER_ACTION=FIRST_ITEM_IN_FOLDER;end`;
    - an app intent.

    `flingDownIntent` is never set.
  - `intent` uses Android's `#Intent;action=…;category=…;launchFlags=…;package=P;component=P/.C;end` form. A widget's `appWidgetProvider` is `P/C`.
  - `profileId` was −1 on every row; none of the backups had work-profile apps.
  - `novaFlags` is 0 or 2 on folders. Its meaning is unknown, so it is not read (see decision 7).
- **`nova.xml`:**
  - `int desktop_grid_cols`, `desktop_grid_rows`, `dock_grid_cols`, `drawer_app_grid_cols`, `workspace_screen_count`.
  - `string desktop_grid` (`"5x5 subgrid"`).
  - Gestures as `string label$<intent>`, under the keys `gesture_double_tap`, `gesture_swipe_up`, `gesture_swipe_down`, `gesture_pinch`, `gesture_pinch_out`, `gesture_two_finger_scroll_up`, `gesture_two_finger_scroll_down` and `home_button_intent`.
  - Nova actions found: `SCREEN_OFF`, `APP_DRAWER`, `EXPAND_STATUS_BAR`, `SHOW_RECENT_APPS`, `SHOW_PREVIEWS`, `APP_SEARCH`, `TEXT_SEARCH`, `FIRST_ITEM_IN_FOLDER`.
  - An activity intent, here `com.teslacoilsw.launcher/.preferences.SettingsActivity`, Nova's own settings.
- **Not found in any of the backups:** an icon pack key, hidden apps (`allapps`, `appgroups` and `customIcons` hold none), work-profile rows, a cover-mode key.

## Global Constraints

- **Still applies from milestones 1–7:**
  - Package `io.github.simplelauncher`, minSdk 28, targetSdk 36, compileSdk 37.1.
  - No INTERNET permission, and CI checks it. No ads, analytics or proprietary dependencies.
  - Strings go in `strings.xml`, with `<plurals>` for counts. Manual DI goes through `AppContainer`. Every layout write is one Room transaction.
  - `allowBackup="false"` and `data_extraction_rules.xml` stay as they are.
- **No Room schema change** (it stays at v5). If a task finds it needs one, it stops and asks. A schema change would need an explicit migration and a `MigrationTestHelper` test; never a destructive fallback.
- **The owner's `.novabackup` never enters the repo**, a test fixture or a doc. Tests build synthetic backups in code, with made-up packages (`com.example.*`).
- **The Nova DB is untrusted:**
  - It is copied to a private temp file, `cacheDir/nova-import/<random>.db`, and opened with `OPEN_READONLY or NO_LOCALIZED_COLLATORS`.
  - Only `SELECT` and `PRAGMA table_info` run on it.
  - The copy and any `-journal`/`-wal`/`-shm` are deleted in a `finally`. Leftovers in `nova-import/` are deleted before each read.
- **Nova archive rules** (`NovaZip`). Every failure is a `BackupException`:
  - Every entry name must be "plain": 1–255 chars, no `/`, `\`, NUL, and not `.` or `..`. Anything else is `DAMAGED`.
  - `nova.db`: exactly once (missing gives `NOT_A_BACKUP`; twice gives `DAMAGED`). At most **64 MiB** inflated, streamed straight to the temp file.
  - `nova.xml`: at most once (twice gives `DAMAGED`). At most **1 MiB**. It is optional: without it, no setting is imported.
  - Any other plain name is read and discarded, at most **16 MiB** across all of them.
  - At most **64 entries**. Going over any limit gives `TOO_LARGE`.
  - The limits count inflated bytes, never header sizes.
- **Nova DB checks** (`NovaDb`):
  - The first 16 bytes must be `SQLite format 3\0`, else `NOT_A_BACKUP`.
  - A WAL-mode header (bytes 18–19 = 2) is set to 1 on the private copy before opening, so a read-only open needs no `-shm`.
  - `sqlite_master` must have a `favorites` of type `table`, with the columns `_id, container, screen, cellX, cellY, spanX, spanY, itemType, intent, appWidgetProvider, profileId, rank, title` (`flingUpIntent` is optional). Otherwise it's `DAMAGED`.
  - At most `BackupJson.MAX_ITEMS` + 1 rows are read; more is `TOO_LARGE`.
  - Any `SQLiteException` is `DAMAGED`.
- **`nova.xml`:** a `DOCDECL` (DOCTYPE) is `DAMAGED`: entities are never expanded. So is malformed XML. Only `<string>`, `<int>` and `<boolean>` children of `<map>` are kept.
- Today there are 589 tests. Every task ends with `./gradlew assembleDebug testDebugUnitTest lintDebug && scripts/check-no-internet.sh` passing, run in the background. Never commit after a red run; rerun first.
- Work on the branch `m8-nova-import`.
- **Device rules from M7:**
  - Never run `connectedAndroidTest` on the owner's phone.
  - Back up the DB (+`-wal`/`-shm`), both DataStore files and `files/icons/` before installing, and restore them afterwards.
  - Ask before any device import.

### Decisions for the owner to confirm in review

1. **A Nova import replaces the home screen and dock, and keeps everything Nova doesn't provide.**
   - Kept: your per-app names, icons and hidden apps, and every setting Nova has no value for (icons, labels, dock and drawer style, theme…).
   - Nova's values replace only grid, dock and drawer size, plus the gestures it maps.
   - (This differs from a Simple Launcher backup, which replaces all settings.) Undo works as in M7.
2. **The grid:**
   - Nova's `desktop_grid_cols × desktop_grid_rows` is adopted. If those keys are missing, `desktop_grid` is parsed as `"CxR…"`.
   - `dock_grid_cols` becomes the dock slots and `drawer_app_grid_cols` the drawer columns.
   - Values outside our ranges are clamped by the existing settings codec: columns 3–8, rows 3–10, dock 3–7, drawer 3–8.
   - Half cells: a position is floored and a span is ceiled (a 4.5 × 5 widget becomes 5 × 5). `LayoutFit` then moves anything overlapping or off-grid, and loses nothing.
3. **The dock:**
   - Nova dock page 0 becomes our dock. Items on later Nova dock pages go into `LayoutFit`'s overflow: free dock slots first, then the default home page (Task 6 fixes overflow going to page 0).
   - (None of the backups had a second dock page; Nova stores its page in `screen`.)
4. **Profiles:** `profileId` −1, null or 0 is PERSONAL; anything else is WORK. This is **unverified**: no backup had a work profile. A work app with no work profile here is skipped and counted, as in M7.
5. **Gestures:**

   | Nova key | Ours |
   |---|---|
   | `gesture_double_tap` | DOUBLE_TAP |
   | `gesture_swipe_up` | SWIPE_UP |
   | `gesture_swipe_down` | SWIPE_DOWN |
   | `gesture_two_finger_scroll_up` | TWO_FINGER_SWIPE_UP |
   | `gesture_two_finger_scroll_down` | TWO_FINGER_SWIPE_DOWN |
   | `gesture_pinch` | PINCH_IN |
   | `home_button_intent` | HOME_PRESSED |

   | Nova action | Ours |
   |---|---|
   | `SCREEN_OFF` | Lock screen |
   | `APP_DRAWER` | Open drawer |
   | `EXPAND_STATUS_BAR` | Expand notifications |
   | `SHOW_RECENT_APPS` | Recent apps |
   | `APP_SEARCH` | Focus drawer search (closest to Nova's search) |
   | Nova's own `.preferences.SettingsActivity` | Open launcher settings |
   | an app intent | Launch that app |

   - Skipped and counted: `gesture_pinch_out` (we have no pinch out), any other Nova action (`SHOW_PREVIEWS`, `TEXT_SEARCH`, …), other Nova activities, and any value that doesn't parse.
   - A skipped gesture keeps its current binding.
6. **Folder swipe up:**
   - `FIRST_ITEM_IN_FOLDER` → first app.
   - An app inside the folder → that app (by position). Any other app → launch that app.
   - A mapped Nova action → that action.
   - No `flingUpIntent` → **none**, so the folder behaves as it did in Nova. (Our own new folders default to "first app".)
   - Anything unmapped → none, counted as a skipped gesture.
7. **Not imported, because the backups don't hold them in a form we could find:** cover mode, icon pack and hidden apps. The preview says so in one line. When a backup that has them turns up, mapping them is a small follow-up.
8. **Also skipped and counted:**
   - deep shortcuts (`itemType 6`) and legacy shortcuts (`itemType 1`);
   - other item types, items in unknown containers, and folders left with no apps;
   - Nova 9's drawer category folders (`drawer_groups` of type `FOLDER_APP_GROUP`, counted). They are never read as hidden apps: that would hide about 100 apps.
9. **Our own intent parser, not `Intent.parseUri`.** Only `action`, `category`, `package`, `component` and `S.` extras are read, with `%xx` decoding. No regex (ICU, per the M6a note), and no `Intent` objects built from untrusted data.
10. **Other Nova settings are not mapped**, though some exist here too: icon shape, drawer search position, night mode, status bar icons, label styles. The spec lists only grid, icon pack, hidden apps and gestures. Each would be a few lines later.
11. **The picker** accepts any type (`*/*`): `.novabackup` has no MIME type.
12. **Polish:**
    - Task 6, the backup pipeline:
      - a failed import keeps the old undo copy;
      - restored dock overflow goes to the default page;
      - folder apps count toward `MAX_ITEMS`;
      - `openOutputStream("wt")` falls back to `"w"`;
      - a hostile tall PNG can't OOM `CustomIconFiles.import`.
    - Task 7:
      - the Edit screen's "Name" heading aligned with its field;
      - a time-boxed (1 h) look at the flaky `UncaughtExceptionsBeforeTest` in `HomeViewModelTest`.
    - **Deferred again:**
      - the paused work-profile widget (a new widget state; it can't be checked on the owner's phone);
      - the Android 14+ zip-slip first entry reading "not a backup". It still fails cleanly. Telling the two cases apart would mean parsing the platform's exception message.

## Review Focus

1. **A hostile or broken `.novabackup` fails cleanly, changes nothing and leaves no temp file.**
   - Pinned by `NovaZipTest`:
     - zip-slip names (`../nova.db`, `a/nova.db`, `/nova.db`);
     - a duplicate `nova.db`, a missing `nova.db`, a truncated zip, a non-zip;
     - a small file inflating past the DB limit;
     - 65 entries.
   - Pinned by `NovaDbTest`: a DB that isn't SQLite, no `favorites`, a `favorites` view, missing columns, a corrupt page.
   - Pinned by `NovaPrefsTest`: a DOCTYPE entity bomb.
   - Pinned by `NovaImportTest.badNovaChangesNothing`, which checks the database, the settings, the icons and that `nova-import/` is empty.
2. **The layout lands where Nova had it.** Pages, cells, dock slots, folder order by `rank` (not by cell), half-cell spans, overlaps after rounding, and a second dock page. Pinned in `NovaMapperTest` and end to end by `NovaImportTest.novaBackupEndToEnd`.
3. **Nothing the user set up in Simple Launcher is lost by a Nova import** except the layout, grid and mapped gestures. Renames, icon images (same pixels), hidden apps and other settings survive. Pinned by `NovaImportTest.keepsCustomizationsAndOtherSettings`.
4. **Skips are reported, never silent.** Every row and gesture lands either in the backup or in a `NovaSummary` count. Pinned by `NovaMapperTest.everyRowAccountedFor`.
5. **A Nova value outside our ranges or limits** (grid 12 × 14, dock 9, a 2,000-char title, 150 screens) is clamped or truncated, or the import fails as `TOO_LARGE`; it never crashes. Pinned by `NovaMapperTest.outOfRangeValues` and `NovaImportTest.oversizedNovaFailsCleanly`.

---

### Task 1: Nova intents and preferences

**Files:** (paths under `app/src/main/java/io/github/simplelauncher/` unless they start with `app/`)
- Create:
  - `nova/NovaIntent.kt`
  - `nova/NovaPrefs.kt`
- Test:
  - `app/src/test/java/io/github/simplelauncher/nova/NovaIntentTest.kt` (JVM)
  - `.../nova/NovaPrefsTest.kt` (Robolectric, for `android.util.Xml`)

**Interfaces:**
- Produces:
  - `data class NovaIntent(val action: String?, val categories: List<String>, val packageName: String?, val component: Pair<String, String>?, val extras: Map<String, String>)`. A `component` of `"p/.C"` expands to `p` to `p.C`.
  - `object NovaIntents`:
    - `fun parse(uri: String): NovaIntent?`: null unless it starts with `#Intent;` and has `;end`.
    - `fun parseAction(value: String): NovaIntent?`: the `label$#Intent;…` form. Everything up to the first `#Intent;` is the label and is dropped.
    - `fun component(flat: String): Pair<String, String>?`: `P/C` and `P/.C`. Null if either part is empty or the string has no `/`.
  - `sealed interface NovaTarget`:
    - `data class Action(val action: LauncherAction)`
    - `data object FirstItemInFolder`
    - `data class App(val packageName: String, val className: String)`
    - `data object Unsupported`
  - `fun NovaIntent.target(): NovaTarget` implements decision 5's action table:
    - Nova's package is `com.teslacoilsw.launcher`, its action extra is `S.LAUNCHER_ACTION`, and its settings class is `com.teslacoilsw.launcher.preferences.SettingsActivity`.
    - A component outside Nova's package, without the `DEEP_SHORTCUT` category, is an `App`.
  - `object NovaPrefs { fun read(xml: InputStream): Map<String, Any> }`: `String`, `Int` and `Boolean` values by name. Throws `BackupException(DAMAGED)`.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  // NovaIntentTest
  @Test fun parsesAppIntent()            // "#Intent;action=android.intent.action.MAIN;category=android.intent.category.LAUNCHER;launchFlags=0x10200000;package=com.example.mail;component=com.example.mail/.Main;end" -> component com.example.mail to com.example.mail.Main
  @Test fun parsesLabelledNovaAction()   // "Lock screen$#Intent;action=com.teslacoilsw.launcher.ACTION;launchFlags=0x10000000;component=com.teslacoilsw.launcher/.NovaShortcutHandler;S.LAUNCHER_ACTION=SCREEN_OFF;end" -> target Action(LockScreen)
  @Test fun labelWithDollarSign()        // "A$B$#Intent;…;end" -> parsed
  @Test fun percentDecoding()            // "S.LAUNCHER_ACTION=APP%5FDRAWER" -> APP_DRAWER
  @Test fun actionTable()                // each of SCREEN_OFF, APP_DRAWER, EXPAND_STATUS_BAR, SHOW_RECENT_APPS, APP_SEARCH -> decision 5; FIRST_ITEM_IN_FOLDER -> FirstItemInFolder; SHOW_PREVIEWS, TEXT_SEARCH -> Unsupported
  @Test fun novaSettingsIsOpenSettings() // component com.teslacoilsw.launcher/.preferences.SettingsActivity -> Action(OpenSettings)
  @Test fun deepShortcutUnsupported()    // category com.android.launcher3.DEEP_SHORTCUT -> Unsupported
  @Test fun garbageIsNull()              // "", "nope", "#Intent;action=x" (no end), "#Intent;component=/;end".target() == Unsupported, 100k chars of ";" -> no crash
  // NovaPrefsTest
  @Test fun readsTypedValues()           // <map><int name="desktop_grid_cols" value="6"/><boolean name="b" value="true"/><string name="s">x$#Intent;end</string><long name="l" value="1"/><set name="z"><string>a</string></set></map> -> {cols=6, b=true, s="x$#Intent;end"}
  @Test fun entityExpansionRefused()     // <!DOCTYPE map [<!ENTITY a "aaaa…">…]> -> DAMAGED
  @Test fun malformedIsDamaged()         // "<map><int name=" -> DAMAGED
  ```
- [ ] **Step 2: Confirm they fail** (`--tests '*nova.NovaIntentTest*' --tests '*nova.NovaPrefsTest*'`).
- [ ] **Step 3: Implement.** Split on `;` and `=` with `indexOf`/`substring` (no regex). Percent-decode by hand: an invalid `%` sequence is kept as-is. In `NovaPrefs`, `next()` returning `DOCDECL` via `nextToken()` throws `DAMAGED`. A bad `value` number skips that key.
- [ ] **Step 4: Confirm they pass** (589 + 11), then the build check.
- [ ] **Step 5: Commit.** `feat: parse Nova intents, actions and preferences`

---

### Task 2: The Nova archive and database, read safely

**Files:**
- Create:
  - `nova/NovaZip.kt`
  - `nova/NovaDb.kt`
- Test:
  - `app/src/test/java/io/github/simplelauncher/nova/NovaZipTest.kt` (JVM)
  - `.../nova/NovaDbTest.kt` (Robolectric)
  - `.../nova/NovaFixture.kt`: builds synthetic `.novabackup` bytes.

**Interfaces:**
- Consumes: `BackupException`, `BackupError`.
- Produces:
  - `data class NovaLimits(val dbBytes: Long = 64L shl 20, val prefsBytes: Int = 1 shl 20, val otherBytes: Long = 16L shl 20, val entries: Int = 64)`
  - `class NovaArchive(val db: File, val prefsXml: ByteArray?, val createdAt: Long)`. `createdAt` is `nova.db`'s entry time, or 0.
  - `object NovaZip { fun read(input: InputStream, tempDir: File, limits: NovaLimits = NovaLimits()): NovaArchive }`:
    - It writes `nova.db` to `File.createTempFile("nova", ".db", tempDir)` and deletes that file if it throws.
    - Exceptions map as in `BackupZip`: a `ZipException`/`EOFException` with no entry yet is `NOT_A_BACKUP`, later it's `DAMAGED`; other `IOException`s are `READ_FAILED`.
  - `data class NovaRow(val id: Long, val container: Long?, val screen: Int, val cellX: Double, val cellY: Double, val spanX: Double, val spanY: Double, val itemType: Int, val intent: String?, val provider: String?, val profileId: Long?, val rank: Int, val title: String?, val flingUp: String?)`
  - `data class NovaTables(val rows: List<NovaRow>, val drawerFolders: Int)`
  - `object NovaDb { fun read(file: File, maxRows: Int = BackupJson.MAX_ITEMS): NovaTables }`:
    - It does the header check and the WAL patch, then opens read-only (Global Constraints).
    - `drawerFolders` counts `drawer_groups WHERE groupType = 'FOLDER_APP_GROUP'`, or 0 if that table or column is missing.
    - It closes the DB before returning. Deleting the file is the caller's job.
  - Test helper: `NovaFixture.backup(rows: List<NovaRow>, prefs: String?, extraEntries: Map<String, ByteArray> = emptyMap()): ByteArray`, with a `favorites` schema copied from the real one (the 27 columns listed in "The Nova format").

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  // NovaZipTest
  @Test fun readsDbAndPrefs()              // nova.db + nova.xml + supportDetails.txt + cards.datastore -> db file has the bytes, prefsXml set, extras ignored
  @Test fun prefsOptional()                // only nova.db -> prefsXml null
  @Test fun zipSlipNamesDamaged()          // "../nova.db", "a/nova.db", "/nova.db", "x\\y", "..", "" -> each DAMAGED; tempDir empty afterwards
  @Test fun duplicateDbDamaged()           // nova.db twice -> DAMAGED; nova.xml twice -> DAMAGED
  @Test fun missingDbNotABackup()          // only nova.xml -> NOT_A_BACKUP
  @Test fun notAZipNotABackup()            // random bytes -> NOT_A_BACKUP
  @Test fun truncatedDamaged()             // a valid file cut in half after the first entry -> DAMAGED; tempDir empty
  @Test fun dbInflationLimited()           // limits.dbBytes = 1 MiB, nova.db = 8 MiB of zeros -> TOO_LARGE, stops early, tempDir empty
  @Test fun otherEntriesLimited()          // limits.otherBytes = 1 MiB, a 2 MiB "junk.bin" -> TOO_LARGE
  @Test fun tooManyEntries()               // 65 tiny entries -> TOO_LARGE
  // NovaDbTest
  @Test fun readsFavoritesRows()           // fixture rows incl. REAL 4.5 span, null container, profileId -1 -> same NovaRows
  @Test fun countsDrawerCategoryFolders()  // drawer_groups with 2 FOLDER_APP_GROUP + 1 TAB_APPS -> 2; no drawer_groups table -> 0
  @Test fun notSqliteNotABackup()          // a text file -> NOT_A_BACKUP
  @Test fun noFavoritesDamaged()           // empty SQLite DB -> DAMAGED
  @Test fun favoritesViewDamaged()         // CREATE VIEW favorites AS SELECT 1 -> DAMAGED
  @Test fun missingColumnDamaged()         // favorites without cellX -> DAMAGED
  @Test fun corruptPageDamaged()           // valid header, page 2 overwritten with 0xFF -> DAMAGED (SQLiteException), no crash
  @Test fun walHeaderOpens()               // DB written in WAL mode then checkpointed, -wal/-shm deleted -> reads fine
  @Test fun rowLimit()                     // maxRows = 10, 11 rows -> TOO_LARGE
  @Test fun neverWrites()                  // file bytes and mtime unchanged after read (apart from the WAL patch case)
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.**
  - Name check first, before any read.
  - Data is streamed through a counting copy loop (as `BackupZip.readLimited`).
  - `NovaDb` queries `SELECT type FROM sqlite_master WHERE name = 'favorites'` and `PRAGMA table_info(favorites)`, then reads by column name with `LIMIT maxRows + 1`.
- [ ] **Step 4: Confirm they pass**, then the build check.
- [ ] **Step 5: Commit.** `feat: read a Nova backup's archive and database with limits, read-only`

---

### Task 3: Nova rows and preferences to a `Backup`

**Files:**
- Create: `nova/NovaMapper.kt`
- Test: `app/src/test/java/io/github/simplelauncher/nova/NovaMapperTest.kt` (JVM)

**Interfaces:**
- Consumes: Tasks 1–2; `Backup`, `BackupItem`, `BackupSwipe`, `AppRef`, `ProfileKind`, `SettingValue`, `SettingsCodec.gestureKey`, `ActionCodec`.
- Produces:
  - `data class NovaSummary(val gestures: Int, val shortcuts: Int, val skippedGestures: Int, val otherItems: Int, val drawerFolders: Int)`. `gestures` counts the gestures imported; the others count what was skipped.
  - `data class NovaImport(val backup: Backup, val summary: NovaSummary)`. `backup.customizations` is empty, and `backup.settings` holds only the keys Nova provides (decision 1).
  - `object NovaMapper { fun toBackup(tables: NovaTables, prefs: Map<String, Any>, createdAt: Long): NovaImport }`:
    - Decisions 2–8.
    - `appVersion` is `"nova"`.
    - `pageCount` = `max(workspace_screen_count, maxDesktopScreen + 1)` coerced to 1…`BackupJson.MAX_PAGES`. A desktop row with `screen` beyond that, or negative, counts as `otherItems`.
    - A title is cut to `BackupJson.MAX_STRING` chars.
    - The settings it emits:
      - `grid.columns`, `grid.rows`, `dock.slots`, `drawer.columns` as `SettingValue.Int` (raw Nova numbers; clamping is the codec's job);
      - one `gesture.<NAME>` per mapped gesture, as `Str` (an `ActionCodec` token) or `App`.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  @Test fun desktopAndDockPlaced()          // apps at (screen 1, 2.0, 3.0) and dock cellX 4.0 -> App(DESKTOP, 1, 2, 3), App(DOCK, 0, 4, 0)
  @Test fun foldersOrderedByRank()          // folder 10 with children rank 2,0,1 at cells -0.5/3.0 -> apps in rank order; name from title; "" kept
  @Test fun folderSwipeMapping()            // flingUp FIRST_ITEM -> FirstApp; app inside (2nd by rank) -> App(1); app outside -> LaunchApp; APP_DRAWER -> Action("OPEN_DRAWER"); SHOW_PREVIEWS -> None + skippedGestures 1; null -> None
  @Test fun widgetsWithHalfSpans()          // widget 4.5×5 at (0.5, 0) provider "com.example.w/.Big" -> Widget(x 0, y 0, spanX 5, spanY 5, AppRef(com.example.w, com.example.w.Big, PERSONAL))
  @Test fun secondDockPageOverflows()       // dock rows screen 1 cellX 0, dock_grid_cols 5 -> App(DOCK, x = 5)
  @Test fun profiles()                      // profileId -1, null, 0 -> PERSONAL; 10 -> WORK
  @Test fun skipsAndCounts()                // itemType 6 on desktop and in a folder -> shortcuts 2; itemType 1 -> shortcuts; itemType 9, container -205, container 999 (no such folder), folder inside folder -> otherItems; sentinel row (_id -1, null container) -> not counted; folder of only shortcuts -> dropped, otherItems +1
  @Test fun everyRowAccountedFor()          // random mix of 200 rows -> items (+ folder apps) + shortcuts + otherItems == rows - sentinel
  @Test fun gridFromPrefs()                 // cols 6 rows 7 dock 4 drawer 5 -> settings ints; no int keys but desktop_grid "6x7 subgrid" -> 6, 7; neither -> no grid keys
  @Test fun gesturesMapped()                // decision-5 table: each Nova key -> gesture.<NAME> token; app intent -> SettingValue.App; Nova settings -> "SETTINGS"; gesture_pinch_out + SHOW_PREVIEWS + unparsable -> skippedGestures 3, keys absent; gestures == mapped count
  @Test fun outOfRangeValues()              // cols 12, rows 14, dock 9, title of 2_000 chars, workspace_screen_count 150 -> settings keep raw ints (codec clamps), title cut to 1_024, pageCount 100, rows on screen 120 -> otherItems
  @Test fun drawerFoldersPassedThrough()    // tables.drawerFolders 7 -> summary 7
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.**
  - Positions use `floor`, spans `ceil` (at least 1).
  - A widget's `provider` goes through `NovaIntents.component`; a missing or invalid one counts as `otherItems`.
  - The gesture key map is decision 5's table, held as one `Map<String, Gesture>`.
- [ ] **Step 4: Confirm they pass**, then the build check.
- [ ] **Step 5: Commit.** `feat: map Nova's layout, grid and gestures to a backup, counting what's skipped`

---

### Task 4: `readNova`: merge, validate, preview

**Files:**
- Create: `nova/NovaBackupReader.kt`
- Modify:
  - `backup/BackupManager.kt`: `readNova`; `ImportPreview.nova`; `read` and `readNova` share one private `prepare(backup, images, nova)`.
  - `AppContainer.kt`: passes `File(context.cacheDir, "nova-import")`.
- Test:
  - `app/src/test/java/io/github/simplelauncher/nova/NovaImportTest.kt` (Robolectric, `@GraphicsMode(NATIVE)`, using `BackupFixture` and `NovaFixture`)
  - `.../nova/NovaBackupReaderTest.kt`

**Interfaces:**
- Consumes: Tasks 1–3; `BackupExport.toBackup`, `BackupJson`, `BackupRestore`.
- Produces:
  - `class NovaBackupReader(private val tempDir: File) { fun read(input: InputStream): NovaImport }`. It clears `tempDir` first, then runs Zip → Db → Prefs → Mapper, deleting the DB copy (and its `-journal`/`-wal`/`-shm`) in a `finally`.
  - `ImportPreview` gains `val nova: NovaSummary? = null`.
  - `BackupManager` gains:
    - a constructor parameter `novaReader: NovaBackupReader`;
    - `suspend fun readNova(input: InputStream): ReadyImport`, on `io`:
      1. `NovaBackupReader.read`.
      2. The current setup, via `store.read()` and `settings.storedValues()` (either failing gives `READ_FAILED`) and `BackupExport.toBackup`.
      3. Merge: `nova.backup.copy(customizations = current.customizations, settings = current.settings + nova.backup.settings)`.
      4. `BackupJson.decode(BackupJson.encode(merged))`.
      5. The images are the bytes of `current`'s image files.
      6. `prepare(…, nova = summary)`.
  - `ImportPreview.createdAt` is the Nova archive's time.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  // NovaBackupReaderTest
  @Test fun tempFilesAlwaysDeleted()            // success, DAMAGED db, TOO_LARGE zip -> tempDir empty each time; a stale file there before -> gone
  // NovaImportTest
  @Test fun novaBackupEndToEnd()                // synthetic backup: 2 pages, dock of 5 with 2 folders (FIRST_ITEM swipe; app swipe), a 4.5×5 widget, a deep shortcut, grid 6×6, dock 5, double-tap SCREEN_OFF, pinch SHOW_PREVIEWS
                                                // readNova -> preview pages 2, folders 2, widgets 1, columns 6, rows 6, nova.shortcuts 1, nova.skippedGestures 1
                                                // apply -> items at Nova's cells, folder order by rank, swipe rows (SWIPE_FIRST_APP / SWIPE_APP with the right entry), widget 5×5 appWidgetId null,
                                                //          stored grid 6×6, dock.slots 5, gesture.DOUBLE_TAP default (LOCK_SCREEN), PINCH_IN unchanged
  @Test fun keepsCustomizationsAndOtherSettings() // before: a rename, a custom image icon, a hidden app, labels.HOME.size 14, icons.pack "com.example.pack", gesture.PINCH_IN = RECENTS
                                                // -> after apply: same customizations (image pixels equal), same label size and pack, PINCH_IN still RECENTS
  @Test fun missingAppsSkippedAndCounted()      // two Nova apps not installed -> report.skippedApps 2, cells empty
  @Test fun gridClamped()                       // Nova 12×14, dock 9 -> stored 8×10, dock 7; every item in bounds; nothing lost
  @Test fun undoRestoresPreNovaSetup()          // apply Nova, then readBeforeImport + apply -> the original layout
  @Test fun badNovaChangesNothing()             // zip-slip / not SQLite / DOCTYPE prefs -> exception; DB rows, storedValues, icons dir and before-import.zip unchanged; tempDir empty
  @Test fun oversizedNovaFailsCleanly()         // 10_001 favorites rows -> TOO_LARGE, nothing changed
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.** `prepare` is the body of today's `read` after `decode`, with the images check and the preview, plus `nova`.
- [ ] **Step 4: Confirm they pass**, plus `BackupManagerTest` and `RoundTripTest`, then the build check.
- [ ] **Step 5: Commit.** `feat: import a Nova backup through the backup pipeline, keeping customizations`

---

### Task 5: "Import Nova backup" in Settings → Backup

**Files:**
- Modify:
  - `settings/BackupSettingsScreen.kt`: the new row, the Nova preview lines and the Nova result lines.
  - `settings/BackupViewModel.kt`:
    - `pickNova(uri)`, with `readNova: suspend (Uri) -> ReadyImport`;
    - `Imported` gains `preview: ImportPreview`;
    - `Failed` gains `nova: Boolean`.
  - `settings/SettingsActivity.kt`: a second `OpenDocument` launcher, given `arrayOf("*/*")`.
  - `res/values/strings.xml`.
  - `README.md`: the M8 row ✅, and a sentence in the Backup paragraph.
- Test: `app/src/test/java/io/github/simplelauncher/settings/BackupSettingsTest.kt` (Compose)

**Interfaces:**
- Consumes: `BackupManager.readNova` and `ImportPreview.nova` (Task 4).
- Produces:
  - `BackupSettingsScreen(…, onImportNova: () -> Unit, …)`.
  - Row: "Import Nova backup" ("Replace your home screen with a Nova Launcher layout").
  - When `preview.nova != null`, the Confirm dialog:
    - Body: "Nova backup from %1$s: %2$d pages, %3$d apps, %4$d folders, %5$d widgets. Grid %6$d × %7$d." `createdAt == 0` uses "an unknown date".
    - "%1$d gestures will be imported." (plural)
    - Then, when non-zero:
      - "%1$d shortcuts aren't supported and will be skipped."
      - "%1$d gestures use Nova actions Simple Launcher doesn't have; they stay as they are."
      - "%1$d other Nova items will be skipped."
      - "Nova's drawer folders aren't imported."
    - Always: "Not in Nova backups: icon pack, hidden apps and folder cover mode. Yours stay as they are, as do your app names, icons and other settings."
    - Then the existing M7 lines: not installed, widgets set up again, saved first.
  - The `Imported` dialog, for Nova: "Nova layout imported", then the imported line ("%1$d pages, %2$d apps, %3$d folders, %4$d widgets, %5$d gestures"), the skipped lines that apply, and the M7 widget line.
  - `Failed(NOT_A_BACKUP, nova = true)`: "This file isn't a Nova Launcher backup." The other errors reuse M7's messages.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  @Test fun novaRowCallsPicker()            // click "Import Nova backup" -> onImportNova once; Working -> not clickable
  @Test fun novaConfirmShowsSummary()       // preview.nova(gestures 5, shortcuts 2, skippedGestures 1, otherItems 0, drawerFolders 7) -> "5 gestures", "2 shortcuts", "1 gesture uses", "drawer folders", "Not in Nova backups"; no "other Nova items"
  @Test fun ownBackupConfirmUnchanged()     // nova null -> no Nova lines
  @Test fun novaImportedShowsCounts()       // Imported(report, preview with nova) -> "Nova layout imported", counts line
  @Test fun novaNotABackupMessage()         // Failed(NOT_A_BACKUP, nova = true) -> "isn't a Nova Launcher backup"
  @Test fun viewModelNovaFlow()             // fake readNova: pickNova -> Working -> Confirm(preview.nova != null); confirm -> Imported(report, preview); readNova throws NOT_A_BACKUP -> Failed(NOT_A_BACKUP, true)
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.** The existing `confirm`/`cancel`/`undo` paths serve both kinds.
- [ ] **Step 4: Confirm they pass**, then the build check.
- [ ] **Step 5: Commit.** `feat: Import Nova backup in Backup settings, with what's imported and skipped`

---

### Task 6: Polish — the backup pipeline

**Files:**
- Modify:
  - `backup/BackupManager.kt`: `saveBeforeImport` writes `before-import.zip.tmp` and returns it. The rename to `before-import.zip` happens only after `store.replace` succeeds. On failure the tmp is deleted and the old copy stays.
  - `backup/BackupRestore.kt`: `toRows(…, homePage: Int)` passes it to `LayoutFit.plan`. Callers use the plan's `home.defaultPage` (via `AppearanceCodec.read`).
  - `backup/BackupJson.kt`: `MAX_ITEMS` counts folder apps too.
  - `settings/SettingsActivity.kt`: export opens `"wt"` and falls back to `"w"` on `IllegalArgumentException`/`FileNotFoundException`/`UnsupportedOperationException`.
  - `apps/CustomIconFiles.kt`: `inSampleSize` grows until **both** sides are under `MAX_DECODE_PX = 4096`. An image above 64 M pixels after sampling is refused (null).
- Test: `BackupManagerTest`, `BackupRestoreTest`, `BackupJsonTest`, `CustomIconFilesTest`, and `.../settings/ExportStreamTest.kt` (JVM: the fallback as a small function `openForExport(open: (String) -> OutputStream?): OutputStream`).

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  @Test fun failedImportKeepsUndoCopy()        // apply A ok; apply B with SnapshotStore throwing -> WRITE_FAILED; readBeforeImport() still the setup before A
  @Test fun dockOverflowGoesToDefaultPage()    // home.defaultPage 1, 3 pages, dock slots 3, backup dock x=3..4 -> both on page 1
  @Test fun folderAppsCountTowardMaxItems()    // 1 folder holding 10_000 apps -> TOO_LARGE
  @Test fun exportFallsBackToW()               // open("wt") throws IllegalArgumentException -> open("w") used
  @Test fun tallImageDoesNotOom()              // 1×300_000 PNG -> import returns non-null (or null) without OutOfMemoryError; decoded bitmap ≤ 4096 per side
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Confirm they pass**, then the build check.
- [ ] **Step 5: Commit.** `fix: a failed import keeps the undo copy, dock overflow to the default page, folder apps counted, export stream fallback, tall images sampled`

---

### Task 7: Polish — the Edit heading and the flaky test

**Files:**
- Modify: `edit/AppEditScreen.kt`: the "Name" heading is start-aligned with its field (`fillMaxWidth`, `TextAlign.Start`, or `Modifier.align(Alignment.Start)`).
- Investigate: `app/src/test/java/io/github/simplelauncher/home/HomeViewModelTest.kt`. **1 hour at most**, using superpowers:systematic-debugging.
  - The suspect is a Robolectric test leaking an `AppContainer` `appScope` coroutine that throws after its test ends.
  - If found: fix the leak (cancel the scope in `@After`, or inject a test scope). If not: record what was ruled out in the final report and leave it.
- Test: `AppEditScreenTest.nameHeadingStartAligned` (the heading's left bound equals the field's left bound, ±1 dp).

- [ ] **Step 1: Write the failing test.**
- [ ] **Step 2: Confirm it fails.**
- [ ] **Step 3: Implement**, then the time-boxed investigation. To reproduce, run `testDebugUnitTest` three times and note any `UncaughtExceptionsBeforeTest`.
- [ ] **Step 4: Confirm the tests pass**, then the build check.
- [ ] **Step 5: Commit.** `fix: Edit name heading aligned with its field` (plus the test fix, if any, in its own commit).

---

### Task 8: Whole-branch review, device checks, status

- [ ] **Step 1: One fresh review of the whole branch** against this plan and the spec. Fix the findings that matter, each with a test, and rerun the build check.
- [ ] **Step 2: Back up the phone** (Global Constraints): `launcher.db` + `-wal`/`-shm`, `settings.preferences_pb`, `usage.preferences_pb` and `files/icons/`, into the scratchpad. Then install.
- [ ] **Step 3: Device checks driven over adb.** Check the keyguard and what's on top first. **Ask the owner before the import**, because it frees the current widget IDs.
  1. Push the owner's newest `.novabackup` to `/sdcard/Download` and run the media-scanner broadcast. Settings → Backup → Import Nova backup, then pick it in list view.
  2. Check the preview counts (pages, folders, widgets, grid, shortcuts, gestures) against the counts the investigation noted in the session scratchpad.
  3. Replace. Screenshot each page and the dock, and compare with the owner's Nova layout (the owner confirms). Check:
     - the folders' names and order;
     - a folder whose swipe is "first item" opens that app on swipe up;
     - the dock folder with an app swipe;
     - widgets show "Tap to set up";
     - double-tap locks.
  4. Customizations and other settings are unchanged.
  5. Undo brings back the setup from before.
  6. A renamed text file and a zip-slip `.novabackup` each show the error and change nothing (compare DB dumps).
  7. Polish: the Edit "Name" heading is aligned.
- [ ] **Step 4: Restore** the owner's DB, settings, usage and icons (`am force-stop`, `exec-in`, delete `-wal`/`-shm`). Delete the pushed `.novabackup` from `/sdcard/Download`. Check home is the owner's layout. Widgets will need setting up again (M7 note).
- [ ] **Step 5: Owner checks**, listed in the final report:
  - Import your real Nova backup for daily use. Re-check every folder's swipe action and set cover mode where you used it.
  - Set your icon pack and hidden apps, if they aren't already.
  - Set up your widgets again.
  - If you ever get a work profile: check that a Nova backup with work apps puts them in it (decision 4 is unverified).
- [ ] **Step 6: Docs.** Update `README.md` if Task 5 missed anything. Update the memory notes: M8 done; deferred minors.
- [ ] **Step 7: Commit.** `docs: milestone 8 status`
