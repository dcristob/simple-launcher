# Milestone 6b — Grid, Dock, Drawer, Folders and General Settings Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The rest of goal 9's personalization, Nova-style:
- **Home grid:** columns × rows. Changing it never loses an item, multi-cell widgets included.
- **Dock:** slot count and background (shape, colour, opacity), plus padding. Fewer slots never lose an item.
- **Drawer:** grid or list, column count, background, search box at the top or bottom, an optional recent or frequent apps row.
- **Folders:** icon preview style, a custom icon per folder, panel background.
- **General:** theme and Material You, status bar, locking the home layout, the default page.
- **Settings home:** grouped by the spec's areas.

**Architecture:**
- **Pure logic decides, thin glue applies** (as in M2–M6a).
  - `LayoutFit.plan(items, pageCount, to)` is pure and JVM-tested. It turns a stored layout and a new `LayoutConfig` into moves, resizes and new pages.
  - `LaunchHistory` ranking, `ThemeChoice` and `statusBarIcons` are pure functions.
- **One live `LayoutConfig`.** Today the grid is the hard-coded `LayoutConfig()` in four places: `LayoutRepository`'s constructor, `HomeActivity.LAYOUT`, `HomeScreen`'s default and the widget picker. They all read the same `StateFlow<LayoutConfig?>`, derived from DataStore (`null` until it is read).
  - `LayoutRepository` operations wait for a non-null config, as `IconCache` does.
  - Home isn't composed until settings are read, so the first frame never shows the default grid.
- **Grid and dock changes go through one serialized path.** `LayoutSettingsWriter.setGrid(config)`:
  1. Fits the stored layout to the new config in one Room transaction.
  2. Then writes DataStore.
  - A crash between the two leaves a layout that fits both grids. At every start, `LayoutRepository.fitTo(config)` runs once, which repairs any state, including a layout restored or imported later.
- **Storage:**
  - **DataStore** (the existing `settings` file) holds every new scalar setting.
  - **Room v5** adds three nullable columns to `folders` (`iconPack`, `iconDrawable`, `iconFile`) for the per-folder custom icon. It is a column add, with an explicit migration.
  - **Launch history** for the recent/frequent row lives in its own small DataStore file (`usage`). It is local data, not a setting.
- **Locking the layout** is enforced in two places:
  - `DragController.locked` refuses every drag start: home, dock, folder, drawer and widget picker.
  - The UI hides every editing entry: Remove, the resize frame, Widgets, Add to home screen, folder reorder.
  - A toast explains the lock when a refused drag is attempted.

**Tech Stack:** Everything from milestone 6a. No new dependencies: `WindowInsetsControllerCompat` (status bar) and `dynamic*ColorScheme` are already on the classpath.

**Spec:** `docs/superpowers/specs/2026-12-05-simple-launcher-design.md`. This plan covers these bullets of goal 9:
- **Grid size**, **Dock style**, **Drawer style**, **Folders** and **General**.
- Goal 6's "Home on home = go to the default page" (the default page becomes configurable).
- Anti-goal "settings sprawl" (the settings home groups by area).

Backup (goal 10) is M7. It will export the DataStore file, the Room database and `filesDir/icons/`.

## Global Constraints

- **Still applies from milestones 1–6a:**
  - Package `io.github.simplelauncher`, minSdk 28, targetSdk 36, compileSdk 37.1.
  - No INTERNET permission, and CI checks it. No ads, analytics or proprietary dependencies.
  - Strings go in `strings.xml`.
  - Manual DI goes through `AppContainer`.
  - Every layout write is one Room transaction.
- **Room v4 → v5:**
  - Uses an explicit `MIGRATION_4_5` (three `ALTER TABLE folders ADD COLUMN … TEXT` statements, all nullable) and commits `5.json`.
  - Tested with `MigrationTestHelper`. **Never a destructive fallback.**
- **DataStore keys** (never rename them). A default value is stored as no key. Unknown values read as the default, and numbers are clamped to their range:
  - `grid.columns` 3–8 (default 5), `grid.rows` 3–10 (default 6), `home.defaultPage` ≥ 0 (default 0).
  - `dock.slots` 3–7 (default 5).
  - `dock.background` `NONE|RECTANGLE|ROUNDED|PILL` (default `NONE`).
  - `dock.color`: ARGB `Long`, alpha ignored. Absent means black.
  - `dock.opacity` 0–100 (default 30). `dock.padding` dp 0–32 (default 8, today's horizontal padding).
  - `drawer.layout` `GRID|LIST` (default `GRID`), `drawer.columns` 3–8 (default 5).
  - `drawer.color`: ARGB `Long`, absent = the theme's `surface`. `drawer.opacity` 0–100 (default 95, today's value).
  - `drawer.search` `TOP|BOTTOM` (default `TOP`), `drawer.row` `OFF|RECENT|FREQUENT` (default `OFF`).
  - `folders.preview` `GRID|STACKED` (default `GRID`).
  - `folders.color`: ARGB `Long`, absent = the theme's `surfaceContainerHigh`. `folders.opacity` 0–100 (default 100).
  - `general.theme` `SYSTEM|LIGHT|DARK` (default `SYSTEM`), `general.dynamicColor` (default true).
  - `general.statusBar` (show, default true), `general.statusIcons` `AUTO|LIGHT|DARK` (default `AUTO`).
  - `general.lockLayout` (default false).
- **Usage DataStore** (`files/datastore/usage.preferences_pb`):
  - One string key `launches`: up to 50 entries `flatKey\tcount\tlastMillis`, separated by newlines.
  - Entries are recorded only while `drawer.row != OFF`.
- **Defaults reproduce 6a exactly:**
  - 5×6 grid, 5 dock slots, no dock background, 8 dp side padding.
  - Drawer: 5-column grid, `surface` at 95 %, search on top, no row.
  - Folders: grid preview, panel `surfaceContainerHigh`.
  - Theme follows the system, with dynamic colour on Android 12+.
  - Status bar shown, its icons following today's rule: light over the wallpaper, theme-dependent over the drawer.
  - Layout unlocked, default page 0.
- **Grid change rule (`LayoutFit`)**, applied to home pages:
  - **Growing** a dimension changes nothing.
  - **Shrinking**, page by page, items are taken in (y, x, id) order:
    1. A widget wider or taller than the new grid is first clamped to it (`spanX ≤ columns`, `spanY ≤ rows`).
    2. An item whose area still fits and overlaps no kept item **keeps its cell**.
    3. Otherwise it goes to the free area of its size nearest its old top-left (clamped into the grid) on the **same page**, ties broken by (y, x).
    4. Otherwise it goes on **new pages appended after the last page**, filled in reading order: the first free area of its size, else the next new page.
  - Nothing is ever deleted.
- **Dock change rule:** items with `x ≥ slots` move into the free slots below `slots`, left to right, in their old order. What still doesn't fit goes to home like "Add to home screen": the first free cell of the default page, then later pages, then earlier ones, then a new page. Folders go too.
- **Do not run `connectedAndroidTest` on the owner's phone.** Before the first install of this branch, back up `launcher.db` with `-wal` and `-shm`, plus `files/datastore/settings.preferences_pb`, into the session scratchpad (never the repo).
- Every task ends with `./gradlew assembleDebug testDebugUnitTest lintDebug && scripts/check-no-internet.sh` passing, run in the background. Today there are 435 tests.
- Work on the branch `m6b-layout-style`.
- **Deferred minors in code this plan touches** (fix them):
  - M6a "settings writes copy a UI snapshot": Task 1 adds `SettingsRepository.update { … }`, which reads and writes inside one `store.edit`.
  - M6a "`parseHexColor` accepts a sign": Task 9 reuses `ColorDialog`.
  - M6a "HiddenAppsScreen order fixed on the first frame": Task 9 touches the Drawer screens.
  - The M5 widget minors stay deferred: widget code only swaps its config source.

### Decisions for the owner to confirm in review

1. **Shrinking the grid rewrites positions** (Nova and Launcher3 do too). Growing it again doesn't move items back. Items that don't fit move to the nearest free spot on their page, else to new pages at the end, and nothing is deleted. A widget bigger than the new grid is shrunk to the grid's size, even below its minimum (Nova does the same). You can resize it again.
2. **Fewer dock slots:** the dock compacts left first. What still doesn't fit goes to the default page's first free cell, like "Add to home screen".
3. **A custom folder icon is per folder** and needs Room v5 (three nullable columns on `folders`, no data change). It is set in the folder's Edit dialog: "Icon…" offers an icon pack drawable, an image, or reset. The global "folder icon style" is the preview drawn when a folder has no custom icon: a 2×2 grid (today) or stacked (the first 3 icons offset diagonally, as Nova's "Stack"). Cover mode still shows its cover app.
4. **The folder background** colours the open folder panel only. The preview's circle stays as it is today.
5. **The recent/frequent row** sits above the drawer's apps. It holds one row of up to `columns` apps, hidden while searching and hidden when empty. Launches are recorded (from home, dock, folders and drawer) **only while the row is on**, so turning it on starts empty. They are stored locally and never leave the phone. Frequent orders by launch count, ties by most recent.
6. **"Lock home layout"** stops every layout change: dragging from anywhere, Remove, widget resizing and adding, and "Add to home screen". A toast says "Home layout is locked" when you try to drag. Renaming apps and folders, folder gestures and Edit still work (they aren't layout).
7. **Default page** is chosen in Settings → Home from the existing pages. The launcher also opens on it at a cold start, as Nova does. If pages are removed and it no longer exists, the last page is used.
8. **Hiding the status bar** hides it on home and in the drawer only. Settings and Edit screens keep it. A swipe down from the top edge shows it briefly, as Android does.
9. **Settings home:** Home, Dock, Drawer, Folders, Icons, Labels, Gestures, General (Backup arrives in M7). The Dock screen's "Show labels" switch writes the same setting as Labels → Dock.

## Review Focus

1. **A grid or dock change, a crash, or a late settings read must never lose or hide an item.** Covered by:
   - `LayoutFit`'s no-loss property test over random layouts.
   - `fitAtStartRepairsOutOfBounds`.
   - `homeWaitsForSettings`.
   - `writerFitsBeforeSaving`: the setting is written only after the layout fits.
2. **Defaults change the look.** With no new keys, home, dock, drawer, folders and theme must look as in 6a. Pinned by `defaultsMatch6a` (codec) and the Task 10 device screenshot comparison.
3. **Lock leaks.** Any path that still edits the layout while locked: drag from drawer, folder panel or widget picker; Remove; resize; Add to home screen; Widgets in the empty-space menu. Pinned by `lockedRefusesEveryDragSource` and `lockedMenusHaveNoEditing`.
4. **The default page doesn't exist** (pages trimmed, or a restored value). It must clamp to the last page, never crash or scroll out of range. Pinned by `defaultPageClampsToPages`.
5. **Custom folder icon files.** Reset, folder deletion (its last app removed or uninstalled) and the startup sweep must delete exactly the folder's old file, and the sweep must keep folder files. Pinned by `folderIconReplacedReturnsOldFile`, `emptyFolderDeletionReturnsFile` and `sweepKeepsFolderFiles`.

---

### Task 1: Layout and style settings in DataStore

**Files:** (paths under `app/src/main/java/io/github/simplelauncher/` unless they start with `app/`)
- Create: `settings/LayoutStyle.kt`
- Modify:
  - `settings/Appearance.kt`: `Appearance` gains `layout`, `dock`, `drawer`, `folders`, `general`; the codec reads and writes them.
  - `settings/SettingsRepository.kt`.
  - `settings/IconSettingsScreen.kt` and `settings/LabelSettingsScreen.kt`, plus their callers in `SettingsActivity`: they write through `update`.
- Test: `app/src/test/java/io/github/simplelauncher/settings/AppearanceCodecTest.kt`, `.../settings/SettingsRepositoryTest.kt`

**Interfaces:**
- Produces:
  - `enum class DockBackground { NONE, RECTANGLE, ROUNDED, PILL }`
  - `data class DockStyle(val slots: Int = 5, val background: DockBackground = NONE, val color: Long? = null, val opacity: Int = 30, val paddingDp: Int = 8)`
  - `enum class DrawerLayout { GRID, LIST }`, `enum class SearchPosition { TOP, BOTTOM }`, `enum class DrawerRow { OFF, RECENT, FREQUENT }`
  - `data class DrawerStyle(val layout: DrawerLayout = GRID, val columns: Int = 5, val color: Long? = null, val opacity: Int = 95, val search: SearchPosition = TOP, val row: DrawerRow = OFF)`
  - `enum class FolderPreview { GRID, STACKED }`, `data class FolderStyle(val preview: FolderPreview = GRID, val color: Long? = null, val opacity: Int = 100)`
  - `enum class ThemeMode { SYSTEM, LIGHT, DARK }`, `enum class StatusIcons { AUTO, LIGHT, DARK }`
  - `data class GeneralSettings(val theme: ThemeMode = SYSTEM, val dynamicColor: Boolean = true, val statusBar: Boolean = true, val statusIcons: StatusIcons = AUTO, val lockLayout: Boolean = false, val defaultPage: Int = 0)`
  - `Appearance(…, val layout: LayoutConfig = LayoutConfig(), val dock: DockStyle = DockStyle(), val drawer: DrawerStyle = DrawerStyle(), val folders: FolderStyle = FolderStyle(), val general: GeneralSettings = GeneralSettings())`
    - `layout.dockSlots` mirrors `dock.slots`, so there is one source.
    - Ranges and keys are in Global Constraints.
  - `AppearanceCodec.write(prefs, appearance)` writes every field; a default removes its key. `writeIcons` and `writeLabel` are kept as thin calls to it.
  - `SettingsRepository.update(change: (Appearance) -> Appearance): Boolean`:
    - Reads the current `Appearance` from the prefs inside `store.edit`, applies `change`, writes. Returns false on `IOException`.
    - `setIcons` and `setLabelStyle` become one-liners over `update`.
    - Grid and dock slot changes don't go through `update` directly; see Task 3.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  // AppearanceCodecTest
  @Test fun defaultsMatch6a()          // read(emptyPreferences()) == Appearance(); layout == LayoutConfig(5, 6, 5); drawer.opacity == 95; general.dynamicColor
  @Test fun layoutRoundTrip()          // write(layout = LayoutConfig(4, 5, 4), dock.slots = 4) -> read == same; keys grid.columns=4, grid.rows=5, dock.slots=4
  @Test fun outOfRangeClamped()        // grid.columns=20 -> 8; grid.rows=1 -> 3; dock.slots=9 -> 7; drawer.opacity=-5 -> 0; dock.padding=99 -> 32
  @Test fun unknownEnumReadsDefault()  // dock.background="HEXAGON" -> NONE; drawer.row="X" -> OFF
  @Test fun defaultRemovesKey()        // write a non-default drawer, then Appearance() -> prefs has no "drawer." keys
  // SettingsRepositoryTest
  @Test fun updateReadsInsideEdit()    // two concurrent update{ it.copy(drawer = it.drawer.copy(columns = 4)) } and update{ it.copy(icons = it.icons.copy(sizePercent = 120)) } -> both survive
  ```
- [ ] **Step 2: Confirm they fail** (`--tests '*AppearanceCodecTest*' --tests '*SettingsRepositoryTest*'`).
- [ ] **Step 3: Implement.** `LayoutConfig` stays in `layout/`. `Appearance.layout` is built from `grid.*` and `dock.slots`.
- [ ] **Step 4: Confirm they pass** (435 + 6), then run the build check.
- [ ] **Step 5: Commit.** `feat: grid, dock, drawer, folder and general settings in DataStore`

---

### Task 2: `LayoutFit`, the grid and dock relocation rule

**Files:**
- Create: `layout/LayoutFit.kt`
- Test: `app/src/test/java/io/github/simplelauncher/layout/LayoutFitTest.kt` (plain JVM)

**Interfaces:**
- Consumes: `HomeItem`, `Area`, `Cell`, `Span`, `LayoutConfig`, `GridLogic` (reuse `fits`/`firstFreeArea` where they fit).
- Produces:
  - `data class FitChange(val id: Long, val container: Container, val page: Int, val x: Int, val y: Int, val spanX: Int, val spanY: Int)`
  - `data class FitPlan(val changes: List<FitChange>, val pageCount: Int)`: only the items that change; `pageCount` grows when items spill.
  - `object LayoutFit { fun plan(items: List<HomeItem>, pageCount: Int, to: LayoutConfig, homePage: Int = 0): FitPlan }`: top-level items only (folder entries never appear in `items`); the rules are in Global Constraints; `homePage` is where dock overflow starts.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  @Test fun growingChangesNothing()            // 5×6 layout, to 6×7 -> changes empty, pageCount same
  @Test fun fittingItemsKeepTheirCell()        // app at (1,1) when shrinking to 4×5 -> not in changes
  @Test fun overflowMovesToNearestFreeOnPage() // 5×6, app at (4,0), (3,0) taken; to 4×6 -> (2,0) if free (nearest to clamped (3,0)), page unchanged
  @Test fun fullPageSpillsToNewPage()          // page 0 full at 4×4 plus app at (4,4) of 5×5; to 4×4 -> that app on page pageCount, cell (0,0); pageCount + 1
  @Test fun spillsFillNewPageBeforeNext()      // 17 spilled apps to 4×4 -> first 16 on new page 1 in reading order, the 17th on page 2
  @Test fun wideWidgetClampedToGrid()          // 5×2 widget at (0,0); to 4×6 -> spanX 4, x 0, never deleted
  @Test fun widgetKeepsSpanWhenItFits()        // 2×2 at (3,3) in 5×6; to 4×5 -> moved to nearest free 2×2, span 2×2
  @Test fun readingOrderDecidesWhoStays()      // two items both landing on (3,0) after clamping -> the (y,x,id)-first keeps it
  @Test fun dockCompactsLeft()                 // dock apps at 0, 3, 4; to 3 slots -> x 0, 1, 2 in old order
  @Test fun dockOverflowGoesHome()             // dock full 5, to 3 -> two items DESKTOP on homePage's first free cells, page/x/y set
  @Test fun dockOverflowToNewPageWhenFull()    // every page full -> new page
  @Test fun neverLosesAnItem()                 // 200 seeded random layouts (apps, folders, widgets up to 4×3) and random smaller configs: every id ends in bounds, no two overlap, no id missing
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement** `plan` as specified: a working `taken` list per page, reading order, and `distance2` from the clamped old top-left.
- [ ] **Step 4: Confirm they pass**, then the build check.
- [ ] **Step 5: Commit.** `feat: relocate home and dock items when the grid shrinks`

---

### Task 3: A live grid in `LayoutRepository`; serialized grid changes

**Files:**
- Create: `layout/LayoutSettingsWriter.kt`
- Modify:
  - `layout/LayoutRepository.kt`: the constructor takes `config: Flow<LayoutConfig?>`; adds `fitTo`.
  - `AppContainer.kt`: `layoutConfig: StateFlow<LayoutConfig?>`, `layoutSettings: LayoutSettingsWriter`, and the start-up fit.
  - Every test that builds `LayoutRepository(db)`: an overload `LayoutRepository(db, LayoutConfig())` keeps them compiling.
- Test: `app/src/test/java/io/github/simplelauncher/layout/LayoutRepositoryFitTest.kt`, `.../layout/LayoutSettingsWriterTest.kt`

**Interfaces:**
- Consumes: `LayoutFit.plan`, `SettingsRepository.update`.
- Produces:
  - `LayoutRepository(db: LauncherDatabase, config: Flow<LayoutConfig?>)` plus `constructor(db, config: LayoutConfig)`:
    - Every operation reads `config.filterNotNull().first()` before its transaction.
  - `suspend fun LayoutRepository.fitTo(config: LayoutConfig, homePage: Int = 0)`:
    - One transaction: `LayoutFit.plan` over the current items, applied with `dao.move` and `dao.setArea`, then `pageCount` is updated.
    - Folder entries are untouched.
  - `class LayoutSettingsWriter(layout: LayoutRepository, settings: SettingsRepository, homePage: () -> Int)`:
    - `suspend fun setGrid(columns: Int, rows: Int): Boolean` and `suspend fun setDockSlots(slots: Int): Boolean`.
    - Both hold one `Mutex`, call `fitTo(new config)` first, then `settings.update`.
  - `AppContainer`:
    - `layoutConfig = appearance-derived StateFlow<LayoutConfig?>` (null until the first DataStore read).
    - At start: `fitTo(first non-null config)` once, on `appScope`, guarded.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  // LayoutRepositoryFitTest (Robolectric, inMemoryDb)
  @Test fun fitToMovesAndAddsPages()           // 5×6 page 0 full + widget 5×1; fitTo(4×4) -> every item in bounds, pageCount grew, widget spanX 4
  @Test fun fitAtStartRepairsOutOfBounds()     // rows at x=5 stored (as after a crash), repository with config 5×6 -> fitTo -> in bounds, nothing deleted
  @Test fun operationsWaitForConfig()          // config = MutableStateFlow(null); launch addApp; runCurrent -> no row; set 4×4 -> row at first free of 4×4
  @Test fun dropUsesLiveConfig()               // config 4×4: drop at (4,0) -> rejected
  // LayoutSettingsWriterTest
  @Test fun writerFitsBeforeSaving()           // settings write fails (fake store throws IOException) -> layout already fits the smaller grid; returns false
  @Test fun writerSerializesChanges()          // setGrid(4,4) and setGrid(3,3) launched together -> final layout fits 3×3, stored grid 3×3
  @Test fun dockSlotsFitThenSave()             // 5 dock items, setDockSlots(3) -> 3 in dock, 2 on home, dock.slots == 3
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.** The `AppContainer` start-up fit runs after `layoutConfig` emits non-null, using `general.defaultPage`.
- [ ] **Step 4: Confirm they pass**, plus every existing `LayoutRepository*` and `LayoutCleaner*` test, then the build check.
- [ ] **Step 5: Commit.** `feat: live grid size for the layout, relocating items before a smaller grid is saved`

---

### Task 4: Room v5, custom folder icons

**Files:**
- Modify:
  - `layout/db/FolderEntity.kt`: three nullable columns.
  - `layout/db/LauncherDatabase.kt`: version 5.
  - `layout/db/Migrations.kt`.
  - `layout/LayoutRepository.kt`: `ItemContent.Folder.icon: IconOverride?`, `setFolderIcon`, and file names returned when folders are deleted.
  - `layout/HomeItem.kt`.
  - `layout/LayoutCleaner.kt` and `AppContainer.kt`: delete returned files; the sweep keeps folder files.
- Create: `app/schemas/io.github.simplelauncher.layout.db.LauncherDatabase/5.json` (generated).
- Test: `app/src/test/java/io/github/simplelauncher/layout/db/MigrationTest.kt`, `.../layout/FolderRepositoryTest.kt`

**Interfaces:**
- Consumes: `IconOverride` and `CustomIconFiles` (M6a).
- Produces:
  - `ItemContent.Folder(…, val icon: IconOverride? = null)`
  - `suspend fun LayoutRepository.setFolderIcon(folderId: Long, icon: IconOverride?): String?`: returns the replaced image file.
  - Removal-type operations return the image files of the folders they delete: `remove(id)`, `removePackage`, `reconcile`, and any operation whose tidy deletes an empty folder.
    - Through a repository-level `deletedFolderFiles: Flow<String>` (a `MutableSharedFlow` with extra buffer capacity), emitted after commit, so no signature changes ripple.
    - `AppContainer` collects it and deletes each file.
  - `suspend fun LayoutRepository.folderIconFiles(): Set<String>`. The startup sweep keeps `customizations.imageFiles() + layout.folderIconFiles()`.
  - `MIGRATION_4_5`, `ALL_MIGRATIONS` with four entries.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  // MigrationTest
  @Test fun migrate4To5_keepsEverything()          // createV4 (folder 20 "Tools", customization row) -> runMigrationsAndValidate(5) -> folder name/swipe intact, iconPack/iconDrawable/iconFile null
  @Test fun migrate1To5_productionMigrationsOpenWithRoom()
  // FolderRepositoryTest
  @Test fun folderIconReplacedReturnsOldFile()     // setFolderIcon(f, Image("a.png")) == null; setFolderIcon(f, Pack("p","d")) == "a.png"; items folder.icon == Pack
  @Test fun emptyFolderDeletionReturnsFile()       // folder with Image("f.png"), remove both apps -> deletedFolderFiles emits "f.png"
  @Test fun sweepKeepsFolderFiles()                // folderIconFiles() == setOf("f.png")
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.** Bump to version 5, build once so KSP writes `5.json`, copy its column SQL into `MIGRATION_4_5`.
- [ ] **Step 4: Confirm they pass**, then the build check.
- [ ] **Step 5: Commit** with `5.json`. `feat: Room v5 with custom folder icons`

---

### Task 5: Home and dock use the live settings

**Files:**
- Modify:
  - `home/HomeActivity.kt`: drop `LAYOUT` and `DEFAULT_PAGE`; read `appearance.layout` and `appearance.general.defaultPage`; gate composition on settings being read.
  - `home/HomeScreen.kt`, `home/HomeGrid.kt`.
  - `home/Dock.kt`: background, padding, slots.
  - `widget/WidgetResizeFrame.kt`, plus the picker catalog call in `HomeActivity`: config from the live value.
  - `AppContainer.kt`: `settingsLoaded: StateFlow<Boolean>`.
- Create: `home/DefaultPage.kt` (`fun defaultPage(stored: Int, pageCount: Int): Int`).
- Test: `app/src/test/java/io/github/simplelauncher/home/DockStyleTest.kt` (Compose, `@GraphicsMode(NATIVE)`), `.../home/DefaultPageTest.kt`, `.../home/HomeGridConfigTest.kt`

**Interfaces:**
- Consumes: `Appearance.layout`, `.dock`, `.general` (Task 1).
- Produces:
  - `Dock(…, style: DockStyle)`. The background is drawn behind the slots, inset by `paddingDp`:
    - `RECTANGLE`: square corners.
    - `ROUNDED`: 16 dp corners.
    - `PILL`: half the height.
    - Colour `(color ?: black)` with alpha `opacity / 100`.
  - `fun defaultPage(stored: Int, pageCount: Int): Int = stored.coerceIn(0, pageCount - 1)`. Used by "Go to default page" and by the pager's initial page.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  @Test fun defaultPageClampsToPages()          // (3, 2) -> 1; (0, 1) -> 0; (-1, 3) -> 0
  @Test fun noBackgroundByDefault()             // Dock with DockStyle() -> pixel between slots == transparent
  @Test fun pillBackgroundDrawn()               // PILL, color 0xFF0000FF, opacity 100 -> centre pixel blue, corner pixel transparent
  @Test fun dockHasConfiguredSlots()            // slots 4 -> DockZone registered with 4 slots; item at x 3 laid out in the last quarter
  @Test fun gridUsesConfiguredColumns()         // HomeGrid config 4×4 -> GridZone columns 4, rows 4
  @Test fun homeWaitsForSettings()              // HomeActivity-level helper: content not composed while settingsLoaded == false (test the gate composable)
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.** `HomeScreen`'s `config` parameter loses its default, so every caller passes the live config.
- [ ] **Step 4: Confirm they pass**, plus `WidgetTouchTest`, `HomeGesturesTest`, `WidgetPickerTest`, then the build check.
- [ ] **Step 5: Commit.** `feat: home grid, dock style and default page from settings`

---

### Task 6: Drawer style and the recent/frequent row

**Files:**
- Create:
  - `drawer/LaunchHistory.kt`: pure ranking, codec and a small repository over the `usage` DataStore.
  - `drawer/AppListItem.kt`: the list layout row.
- Modify:
  - `drawer/DrawerScreen.kt`: layout, columns, background, search position, row.
  - `drawer/DrawerViewModel.kt`: exposes the row's apps.
  - `launch/AppActions.kt`: records launches through a callback.
  - `AppContainer.kt`.
- Test: `app/src/test/java/io/github/simplelauncher/drawer/LaunchHistoryTest.kt`, `.../drawer/DrawerStyleTest.kt` (Compose)

**Interfaces:**
- Produces:
  - `data class Launch(val key: AppKey, val count: Int, val last: Long)`
  - `object LaunchHistory`:
    - `fun record(list: List<Launch>, key: AppKey, now: Long): List<Launch>`: count + 1, last = now; keeps the 50 most recent.
    - `fun ranked(list: List<Launch>, row: DrawerRow): List<AppKey>`: `RECENT` by last desc; `FREQUENT` by count desc then last desc; `OFF` empty.
    - `encode` and `decode`; malformed lines are skipped.
  - `class LaunchHistoryRepository(store: DataStore<Preferences>)`: `val launches: Flow<List<Launch>>`, `suspend fun record(key: AppKey)`, `suspend fun clear()`.
  - `AppActions.onLaunched: (AppKey) -> Unit`. `AppContainer` records the launch only when `appearance.drawer.row != OFF`.
  - `DrawerScreen` reads `LocalAppearance.current.drawer`:
    - `LIST` uses `AppListItem`: a 40 dp icon scaled by the icon size, then the DRAWER-style label, single line.
    - The row shows `ranked(...)` filtered to visible (not hidden, still installed) apps, at most `columns`, hidden while the query is non-empty.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  // LaunchHistoryTest (JVM)
  @Test fun recordCountsAndStamps()
  @Test fun keepsFiftyMostRecent()
  @Test fun frequentOrdersByCountThenRecency()
  @Test fun decodeSkipsMalformed()               // "bad\nx/y#0\t3\t5" -> one entry
  // DrawerStyleTest (Compose)
  @Test fun listLayoutShowsOnePerRow()           // LIST -> nodes with labels stacked vertically (same left)
  @Test fun searchAtBottom()                     // BOTTOM -> search field's top > last visible app's top
  @Test fun rowHiddenWhileSearching()            // RECENT with history -> row shown; type "a" -> row gone
  @Test fun rowOffByDefault()                    // DrawerStyle() -> no row node even with history
  @Test fun hiddenAppsNotInRow()                 // a hidden app with launches -> not in the row
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.** The usage DataStore uses `settingsDataStore(scope) { File(filesDir, "datastore/usage.preferences_pb") }`.
- [ ] **Step 4: Confirm they pass**, plus `DrawerViewModelTest` and `AppSearchTest`, then the build check.
- [ ] **Step 5: Commit.** `feat: drawer list or grid, colours, search position and a recent/frequent row`

---

### Task 7: Folder preview style, panel background, custom folder icons

**Files:**
- Create:
  - `edit/FolderIconActivity.kt`: pack picker plus photo picker for one folder; reuses `IconPackPickerScreen` and `CustomIconFiles`.
- Modify:
  - `folder/FolderIcon.kt` (`FolderPicture`): custom icon, then cover app, then preview style.
  - `folder/FolderPanel.kt`: background.
  - `folder/FolderEditDialog.kt`: an "Icon…" row with a menu (Icon pack…, Image…, Reset).
  - `icons/IconCache.kt`: renders folder icons keyed by folder id.
  - `AndroidManifest.xml`: the activity, not exported.
- Test: `app/src/test/java/io/github/simplelauncher/folder/FolderStyleTest.kt` (Compose, NATIVE), `.../icons/IconCacheTest.kt`

**Interfaces:**
- Consumes: `ItemContent.Folder.icon` and `setFolderIcon` (Task 4), `FolderStyle` (Task 1).
- Produces:
  - `IconCache.folderIcon(folderId: Long, icon: IconOverride): Bitmap?`:
    - Cached under a synthetic key `AppKey("folder", folderId.toString(), -1)`.
    - Invalidated when that folder's icon changes or the icon settings change.
    - A failed load returns null, and the preview is drawn instead.
  - `FolderIconActivity.intent(context, folderId)`.
  - `FolderPicture` picks:
    - `icon != null`: the custom bitmap, shape-masked like app icons.
    - Cover mode: today's cover app.
    - `GRID`: today's 2×2.
    - `STACKED`: the first 3 icons, each 70 % size, offset diagonally.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  @Test fun stackedPreviewDrawsThree()          // STACKED, 5 apps -> three AppIconImage nodes, offsets increasing
  @Test fun customIconBeatsPreview()            // icon = Pack("p","d") with fake cache bitmap -> no preview nodes, image node shown
  @Test fun panelUsesFolderColour()             // FolderStyle(color = 0xFF00FF00, opacity = 100) -> panel pixel green
  @Test fun folderIconCachedOnce()              // IconCacheTest: folderIcon twice -> packs.drawable called once; icon change -> reload
  @Test fun editDialogOffersIcon()              // FolderEditDialog shows "Icon…"; clicking shows "Icon pack…", "Image…", "Reset"
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.** `FolderIconActivity` writes through `layoutRepository.setFolderIcon` and deletes the returned file on IO.
- [ ] **Step 4: Confirm they pass**, plus the folder gesture tests, then the build check.
- [ ] **Step 5: Commit.** `feat: folder preview styles, panel colour and custom folder icons`

---

### Task 8: Theme, status bar and layout lock

**Files:**
- Modify:
  - `ui/LauncherTheme.kt`: `LauncherTheme(general: GeneralSettings, content)`.
  - `home/HomeActivity.kt`, `settings/SettingsActivity.kt`, `edit/AppEditActivity.kt`, `edit/FolderIconActivity.kt`: pass `general`.
  - `drag/DragController.kt`: `locked`, `onLocked`.
  - `ui/AppMenu.kt`, `home/HomeMenu.kt`, `drawer/AppGridItem.kt`, `folder/FolderPanel.kt`: hide editing entries when locked.
- Create: `ui/SystemBars.kt` (`statusBarIcons`, `applyStatusBar`).
- Test: `app/src/test/java/io/github/simplelauncher/ui/ThemeChoiceTest.kt`, `.../drag/DragLockTest.kt`, `.../ui/LockedMenusTest.kt` (Compose)

**Interfaces:**
- Produces:
  - `fun darkTheme(mode: ThemeMode, systemDark: Boolean): Boolean`
  - `fun statusBarIcons(mode: StatusIcons, drawerOpen: Boolean, dark: Boolean): Boolean`: true means light-appearance (dark) icons. `AUTO` is today's `drawerOpen && !dark`; `LIGHT` means light icons (false); `DARK` means dark icons (true).
  - `DragController.locked: Boolean` (set from `appearance.general.lockLayout`) and `onLocked: () -> Unit`. When `locked`, `start(…)` does nothing and calls `onLocked` (the toast "Home layout is locked").
  - When locked:
    - `AppMenu` hides Remove and "Add to home screen".
    - `HomeMenu` hides Widgets.
    - Widget long-press doesn't open the resize frame.
    - `FolderPanel` hides Remove and doesn't start reorder drags.
  - Status bar: `applyStatusBar(window, show)` hides `statusBars()` with `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`. It runs in `HomeActivity` only.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  @Test fun themeFollowsChoice()                // SYSTEM+dark -> true; LIGHT+dark -> false; DARK+light -> true
  @Test fun statusIconsAutoMatches6a()          // AUTO: (drawerOpen, dark) table equals 6a's rule
  @Test fun lockedRefusesEveryDragSource()      // locked: start(subject with each DragSource) -> isDragging false, onLocked called once per attempt
  @Test fun lockedMenusHaveNoEditing()          // AppMenu locked -> no "Remove", no "Add to home screen"; "Edit" and "App info" present; HomeMenu locked -> no "Widgets"
  @Test fun unlockedMenusUnchanged()            // unlocked -> as in 6a
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.** Dynamic colour applies only on API 31+ when `dynamicColor` is on; otherwise the static Material schemes.
- [ ] **Step 4: Confirm they pass**, plus `WidgetTouchTest`, `HomeGesturesTest`, `DragControllerTest` and the folder tests, then the build check.
- [ ] **Step 5: Commit.** `feat: theme, status bar and home layout lock`

---

### Task 9: Settings screens

**Files:**
- Modify:
  - `settings/SettingsScreen.kt`: `SettingsSection { HOME, DOCK, DRAWER, FOLDERS, ICONS, LABELS, GESTURES, GENERAL }` with summaries.
  - `settings/SettingsActivity.kt`: new screens; grid and dock slots go through `container.layoutSettings`, everything else through `settings.update`.
  - `settings/DrawerSettingsScreen.kt`: style rows above "Hidden apps"; the M6a order minor.
  - `settings/SettingControls.kt`: `parseHexColor` hex-only; `ColorDialog` unchanged otherwise.
  - `res/values/strings.xml`.
- Create: `settings/HomeSettingsScreen.kt`, `settings/DockSettingsScreen.kt`, `settings/FolderSettingsScreen.kt`, `settings/GeneralSettingsScreen.kt`
- Test: `app/src/test/java/io/github/simplelauncher/settings/SettingsScreensTest.kt`

**Interfaces:**
- Consumes: Tasks 1, 3 and 8.
- Produces, one screen per area. Each row is a `SettingRow` / `SwitchRow` / `SliderRow` / `ChoiceDialog` / `ColorDialog` from M6a:
  - **Home:**
    - Columns (3–8) and Rows (3–10) sliders. They commit on release through `layoutSettings.setGrid`.
    - Default page: a choice of "Page 1…N".
  - **Dock:** Slots (3–7), Show labels, Background (choice), Colour, Opacity (%), Padding (dp). Colour and Opacity are disabled when the background is `NONE`.
  - **Drawer:** Layout (Grid/List), Columns (3–8, disabled for List), Background colour, Opacity, Search box (Top/Bottom), "Recent/frequent row" (Off/Recent/Frequent), then Hidden apps.
  - **Folders:** Icon style (Grid/Stacked), Background colour, Opacity.
  - **General:** Theme (System/Light/Dark), Material You (switch; hidden below API 31), Status bar (switch), Status bar icons (Auto/Light/Dark, disabled when hidden), Lock home layout (switch).
  - `fun SettingsSection.summaryRes()`.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  @Test fun mainListsEightAreasInOrder()        // Home, Dock, Drawer, Folders, Icons, Labels, Gestures, General
  @Test fun gridSliderCallsWriter()             // Home screen: SetProgress on Columns to 4 -> onGrid(4, 6) once (on release)
  @Test fun defaultPageChoices()                // pageCount 3 -> "Page 1", "Page 2", "Page 3"; pick 2 -> onChange(defaultPage = 1)
  @Test fun dockColourDisabledWithoutBackground()
  @Test fun drawerColumnsDisabledForList()
  @Test fun statusIconsDisabledWhenBarHidden()
  @Test fun hexRejectsSign()                    // parseHexColor("+12345") == null; parseHexColor("-1") == null
  @Test fun hiddenAppsOrderedOnceLoaded()       // apps empty on first frame then loaded -> hidden app first
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.** All copy goes in `strings.xml`, and formats use `%1$d`-style resources.
- [ ] **Step 4: Confirm they pass**, then the build check.
- [ ] **Step 5: Commit.** `feat: Home, Dock, Drawer, Folders and General settings`

---

### Task 10: README, device checks

**Files:**
- Modify: `README.md` (feature table: 6b rows ✅; settings overview).

- [ ] **Step 1: Back up** the DB with `-wal`/`-shm` and `settings.preferences_pb` (Global Constraints), then install. Take before/after screenshots of home, drawer and an open folder with default settings; they must match 6a apart from the clock.
- [ ] **Step 2: Device checks driven over adb**, restoring defaults afterwards:
  1. Grid to 4×5 with a full page and a 4×2 widget: nothing lost, extras on a new page, widget ≤ 4 wide. Back to 5×6: positions stay.
  2. Dock to 3 slots with 5 items: 3 stay, 2 appear on home.
  3. Drawer list, search at bottom, Recent row after launching two apps.
  4. Folder stacked preview, and a custom folder icon from Arcticons.
  5. Theme dark/light, status bar hidden.
  6. Lock: drag from home, drawer and folder each show the toast; menus have no Remove.
  7. Default page 2: Home on home goes there.
  8. Icon drags and widget touch still work; folder swipe-up still works.
- [ ] **Step 3: Owner checks**, listed in the final report:
  - Material You off/on with a wallpaper change.
  - Status bar icon colours over a light wallpaper.
  - Force-stop persistence of every setting.
  - A cold start lands on the default page.
  - The work-profile twin in the recent row.
  - Rotation in Settings.
- [ ] **Step 4: Commit.** `docs: milestone 6b status`
