# Milestone 2 — Home Grid, Pages, Dock & Drag-and-Drop Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Turn the empty home screen into a real one: swipeable pages with a grid of app icons, a dock, and drag-and-drop for moving, adding and removing apps. Apps can be put on the home screen by dragging them out of the drawer (long-press, then move), or with "Add to home screen" in the long-press menu. The layout survives restarts and updates, and uninstalled apps disappear from it.

**Architecture:**
- **Pure-Kotlin grid logic** (`GridLogic`): occupancy, first free cell, nearest free cell, and the drop plan (place / place-and-displace / reject).
- **Room database** (`LauncherDatabase`) holds the layout. `LayoutRepository` exposes it as a `Flow` and applies every change in a single transaction.
- **Drag state lives at activity level** (`DragController`). It holds the item being dragged, a pointer position, and registered drop zones (page grid, dock, remove zone). Drop resolution is plain geometry and can be tested on the JVM.
- **UI:** `HorizontalPager` of `HomeGrid` pages, a `Dock` row, and a drag overlay that draws the dragged icon under the finger.

**Tech Stack:**
- Everything from milestone 1.
- Room 2.8.5 with KSP 2.3.15 (`room-runtime`, `room-ktx`, `room-compiler` via KSP).
- Robolectric 4.18.1 and androidx.test core 1.7.0 / ext-junit 1.3.0, for DAO and repository tests on the JVM.
- If a pinned pair is incompatible, use the newest stable combination that builds, and record it.

**Spec:** `docs/superpowers/specs/2026-12-05-simple-launcher-design.md`. This plan covers goals 1 and 2 (no folders yet: those are milestone 3), the long-press behaviour in goal 5, and the constraints about transactional writes and removing uninstalled apps.

## Global Constraints

- Everything in the milestone 1 Global Constraints still applies:
  - `io.github.simplelauncher`.
  - minSdk 28, targetSdk 36, compileSdk 37.1.
  - No INTERNET permission. CI script.
  - Strings in `strings.xml`.
  - Manual DI through `AppContainer`.
- Grid defaults: **5 columns × 6 rows**, **5 dock slots**, **1 initial page**. They live in `LayoutConfig` and are not user-configurable until milestone 6.
- Every layout write is **one Room transaction**. A drop that displaces another item updates both rows atomically.
- An app is removed from the layout **only** when its package is uninstalled (`onPackageRemoved`). An app that is temporarily unavailable (work profile paused, SD card ejected, mid-update) stays in the database. It is not drawn while unresolvable.
- The same app may appear more than once on the home screen and dock, as in Nova.
- Room schemas are exported to `app/schemas/` and committed.
- Every task ends with `./gradlew assembleDebug testDebugUnitTest lintDebug` passing, plus `scripts/check-no-internet.sh`.
- **Do not run `connectedAndroidTest` on the owner's phone.** It uninstalls the launcher and wipes its data. Database tests run under Robolectric.

## Review Focus

1. **App update or work profile pause:** neither must delete home icons; only a real uninstall does. Pinned by Task 3 tests.
2. **Dropping onto a full page or a full dock:** the drop is rejected, the dragged home item stays where it was, and a drawer drag adds nothing. Nothing is lost or overlapped. Pinned by Task 1 and Task 2 tests.
3. **A drop that displaces another icon:** both moves land in one transaction, so a crash can never leave two icons in one cell. Pinned by a Task 2 test.
4. **Duplicates:** the same app added twice gets two rows, and removing one leaves the other. Pinned by a Task 2 test.
5. **The drawer closes while the finger is still dragging an app out of it:** the gesture must not be cancelled. Rotation mid-drag cancels cleanly. This is device-only and covered by the Task 6 checklist.

---

### Task 1: Grid logic

**Files:**
- Create:
  - `app/src/main/java/io/github/simplelauncher/layout/HomeItem.kt`
  - `app/src/main/java/io/github/simplelauncher/layout/LayoutConfig.kt`
  - `app/src/main/java/io/github/simplelauncher/layout/GridLogic.kt`
- Test: `app/src/test/java/io/github/simplelauncher/layout/GridLogicTest.kt`

**Interfaces:**
- Consumes: `AppKey` (M1).
- Produces:
  - `enum class Container { DESKTOP, DOCK }`
  - `data class HomeItem(val id: Long, val container: Container, val page: Int, val x: Int, val y: Int, val app: AppKey, val spanX: Int = 1, val spanY: Int = 1)`
    - Dock items always have `page = 0, y = 0`, with `x` = slot.
  - `data class LayoutConfig(val columns: Int = 5, val rows: Int = 6, val dockSlots: Int = 5)`
  - `data class Cell(val x: Int, val y: Int)`
  - `data class DropTarget(val container: Container, val page: Int, val cell: Cell)`
  - `sealed interface DropPlan`, with three variants:
    - `data class Place(val target: DropTarget) : DropPlan`
    - `data class PlaceAndDisplace(val target: DropTarget, val displacedId: Long, val displacedTo: Cell) : DropPlan`
    - `data object Reject : DropPlan`
  - `object GridLogic` with these functions:
    - `fun isFree(items: List<HomeItem>, container: Container, page: Int, cell: Cell, config: LayoutConfig, ignoreId: Long? = null): Boolean`
    - `fun firstFree(items: List<HomeItem>, container: Container, page: Int, config: LayoutConfig): Cell?`. Scans row-major.
    - `fun nearestFree(items: List<HomeItem>, container: Container, page: Int, from: Cell, config: LayoutConfig, ignoreId: Long? = null): Cell?`. Uses the smallest squared Euclidean distance between cell coordinates; ties go to the lower `y`, then the lower `x`.
    - `fun planDrop(items: List<HomeItem>, draggedId: Long?, target: DropTarget, config: LayoutConfig): DropPlan`. `draggedId` is null for a new app coming from the drawer.

- [ ] **Step 1: Write the failing tests.** Use a helper `item(id, x, y, container = DESKTOP, page = 0)`.
  ```kotlin
  @Test fun firstFree_scansRowMajor()             // items at (0,0),(1,0) -> Cell(2,0)
  @Test fun firstFree_nullWhenPageFull()          // 30 items on 5x6 -> null
  @Test fun firstFree_dockUsesSlots()             // dock slots 0,1 used -> Cell(2,0); 5 used -> null
  @Test fun isFree_ignoresDraggedItemItself()     // item 7 at (1,1): isFree(..., Cell(1,1), ignoreId = 7) == true
  @Test fun isFree_outOfBoundsIsFalse()           // Cell(5,0) and Cell(0,6) on 5x6 -> false
  @Test fun nearestFree_prefersClosestThenTopLeft() // occupied (2,2),(2,1),(1,2),(3,2),(2,3): from (2,2) -> Cell(1,1)
  @Test fun planDrop_emptyCellPlaces()            // -> Place(target)
  @Test fun planDrop_ontoOwnCellPlaces()          // dragging id 1 onto its own cell -> Place
  @Test fun planDrop_occupiedDisplacesToNearest() // id 2 at (0,0), drop new app at (0,0) -> PlaceAndDisplace(target, 2, Cell(1,0))
  @Test fun planDrop_movingItemFreesItsOldCell()  // full page except: dragged id 1 from (4,5) onto (0,0) occupied by id 2 -> PlaceAndDisplace(..., 2, Cell(4,5))
  @Test fun planDrop_fullPageRejects()            // 30 items, new app dropped -> Reject
  @Test fun planDrop_fullDockRejects()            // 5 dock items, new app dropped on dock -> Reject
  @Test fun planDrop_otherPageIsIndependent()     // page 0 full, drop on page 1 empty cell -> Place
  ```
- [ ] **Step 2: Confirm they fail.** Run `./gradlew testDebugUnitTest --tests '*GridLogicTest*'`.
  - Expected: compilation failure.
- [ ] **Step 3: Implement the types and `GridLogic`.**
  - For dock targets, treat the dock as `dockSlots × 1` on page 0.
  - `planDrop` works as follows:
    - If the target is free (ignoring the dragged item), return `Place`.
    - Otherwise, take the occupant and find `nearestFree` from the target cell. That search ignores the dragged item, so its old cell counts as free, and treats the target cell as taken.
    - If a free cell is found, return `PlaceAndDisplace`; if not, return `Reject`.
- [ ] **Step 4: Confirm the tests pass.**
  - Expected: PASS, 13 tests.
- [ ] **Step 5: Commit.** Use the message `feat: home grid placement logic`.

---

### Task 2: Room persistence and LayoutRepository

**Files:**
- Modify:
  - `gradle/libs.versions.toml`: add room, ksp, robolectric, androidx-test-core and androidx-test-ext-junit.
  - `build.gradle.kts`: add the ksp plugin with `apply false`.
  - `app/build.gradle.kts`: add the ksp plugin, `ksp { arg("room.schemaLocation", "$projectDir/schemas") }`, the Room deps, and these test deps: robolectric, test core, ext-junit. Also set `testOptions.unitTests.isIncludeAndroidResources = true`.
  - `AppContainer.kt`: add `database` and `layoutRepository`.
- Create:
  - `app/src/main/java/io/github/simplelauncher/layout/db/HomeItemEntity.kt`
  - `app/src/main/java/io/github/simplelauncher/layout/db/LayoutMetaEntity.kt`
  - `app/src/main/java/io/github/simplelauncher/layout/db/LayoutDao.kt`
  - `app/src/main/java/io/github/simplelauncher/layout/db/LauncherDatabase.kt`
  - `app/src/main/java/io/github/simplelauncher/layout/LayoutRepository.kt`
  - `app/schemas/…` (generated)
- Test: `app/src/test/java/io/github/simplelauncher/layout/LayoutRepositoryTest.kt` (Robolectric, `@Config(sdk = [35])`)

**Interfaces:**
- Consumes: Task 1 types.
- Produces:
  - Table `home_items` (`HomeItemEntity`):
    - `id INTEGER PK autoGenerate`
    - `container TEXT` (the enum name)
    - `page INT`, `x INT`, `y INT`, `spanX INT`, `spanY INT`
    - `appKey TEXT` (`AppKey.flatten()`)
    - `packageName TEXT`, `userSerial INTEGER`. These two are denormalized for the removal query and indexed together.
    - Index: `(container, page, x, y)`.
  - Table `layout_meta` (`LayoutMetaEntity`): a single row with `id = 0` and a `pageCount` column (default 1).
  - `LauncherDatabase`: version 1, `exportSchema = true`.
  - `class LayoutRepository(db: LauncherDatabase, config: LayoutConfig = LayoutConfig())` with these members:
    - `val items: Flow<List<HomeItem>>`. Rows whose `appKey` fails to unflatten are skipped.
    - `val pageCount: Flow<Int>`
    - `suspend fun addApp(app: AppKey, preferredPage: Int): Boolean`. It uses the first free cell on `preferredPage`, then on later pages, then on earlier ones. If every page is full, it appends a page and places the app at (0,0) there. It returns true when the app was placed, which with the append fallback is always the case.
    - `suspend fun drop(draggedId: Long?, app: AppKey, target: DropTarget): Boolean`. It reads the current items inside the transaction and calls `GridLogic.planDrop`. It returns false on `Reject` and true otherwise, after inserting or updating the dragged item and moving any displaced one. If the target page equals `pageCount`, which means "a new page to the right", it increments `pageCount` first.
    - `suspend fun remove(id: Long)`
    - `suspend fun removePackage(packageName: String, userSerial: Long)`
    - `suspend fun trimEmptyTrailingPages()`. It never goes below 1 page and never removes a page that has items.
  - Every mutating method runs in `db.withTransaction { … }`. `drop` and `remove` call `trimEmptyTrailingPages` inside the same transaction.

- [ ] **Step 1: Write the failing Robolectric tests.**
  - Build an in-memory Room DB with `allowMainThreadQueries()`, and use `runTest`.
  - The tests:
  ```kotlin
  @Test fun addApp_placesInFirstFreeCellOfPreferredPage()
  @Test fun addApp_fallsBackToNextPageWithRoom()          // page 0 full (30 apps), pageCount 2 -> lands page 1 (0,0)
  @Test fun addApp_appendsPageWhenAllFull()               // page 0 full, pageCount 1 -> pageCount 2, item on page 1
  @Test fun drop_newAppOnFreeCellInserts()
  @Test fun drop_displacementMovesBothAtomically()        // after drop, no two items share (container,page,x,y)
  @Test fun drop_rejectLeavesLayoutUnchanged()            // full page: drop returns false, items identical before/after
  @Test fun drop_existingItemMovesToDock()                // container switches to DOCK, y = 0, page = 0
  @Test fun drop_ontoNewPageAppendsPage()                 // target page == pageCount -> pageCount+1
  @Test fun remove_trimsEmptyTrailingPage()               // only item on page 1 removed -> pageCount 1
  @Test fun duplicates_areIndependentRows()               // add same AppKey twice -> 2 items; remove one -> 1 left
  @Test fun removePackage_onlyMatchingUser()              // same pkg serial 0 and 10; removePackage(pkg, 10) leaves serial 0
  ```
- [ ] **Step 2: Confirm they fail.** Run `./gradlew testDebugUnitTest --tests '*LayoutRepositoryTest*'`.
  - Expected: compilation failure.
- [ ] **Step 3: Implement the entities, DAO, database and repository.**
  - Use `Room.databaseBuilder(context, LauncherDatabase::class.java, "launcher.db")` in `AppContainer`.
  - No `fallbackToDestructiveMigration`, ever. Destroying the user's layout is an anti-goal.
- [ ] **Step 4: Confirm the tests pass.**
  - Expected: PASS, 11 tests.
  - Also check that `app/schemas/io.github.simplelauncher.layout.db.LauncherDatabase/1.json` exists.
- [ ] **Step 5: Commit.** Include `app/schemas`. Use the message `feat: Room layout storage with transactional drops`.

---

### Task 3: Remove uninstalled apps from the layout

**Files:**
- Modify:
  - `apps/AppSource.kt`
  - `apps/LauncherAppsSource.kt`
  - `AppContainer.kt`
  - `app/src/test/java/io/github/simplelauncher/apps/FakeAppSource.kt`
- Create: `app/src/main/java/io/github/simplelauncher/layout/LayoutCleaner.kt`
- Test: `app/src/test/java/io/github/simplelauncher/layout/LayoutCleanerTest.kt` (Robolectric, reusing the Task 2 DB setup)

**Interfaces:**
- Consumes: `LayoutRepository.removePackage` (Task 2).
- Produces:
  - `data class PackageRemoval(val packageName: String, val userSerial: Long)`
  - A new member on `AppSource`: `fun removals(): Flow<PackageRemoval>`
    - `LauncherAppsSource` emits it **only** from `LauncherApps.Callback.onPackageRemoved`.
    - Unavailable, suspended and changed events do not emit it.
  - `class LayoutCleaner(source: AppSource, repository: LayoutRepository, scope: CoroutineScope)`, with `fun start()`. It collects `removals()` and calls `removePackage`. It is started from `AppContainer.init`.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  @Test fun uninstallRemovesItems()                 // fake emits PackageRemoval("com.x", 0) -> items of com.x/0 gone
  @Test fun changeEventDoesNotRemoveItems()         // fake emitChange("com.x") -> items still there
  @Test fun otherProfileUnaffected()                // removal for serial 10 leaves serial 0 item
  ```
  The fake gets a `MutableSharedFlow<PackageRemoval>` and `suspend fun emitRemoval(...)`.
- [ ] **Step 2: Confirm they fail.**
  - Expected: compilation failure.
- [ ] **Step 3: Implement it.** In `LauncherAppsSource`, `removals()` is its own `callbackFlow`, registering a second `LauncherApps.Callback` that only overrides `onPackageRemoved`. The serial comes from `userManager.getSerialNumberForUser(user)`.
- [ ] **Step 4: Confirm the tests pass.**
  - Expected: PASS, 3 tests. The full suite stays green.
- [ ] **Step 5: Commit.** Use the message `feat: drop uninstalled apps from the home layout`.

---

### Task 4: Drag controller and drop-zone geometry

**Files:**
- Create:
  - `app/src/main/java/io/github/simplelauncher/drag/DragController.kt`
  - `app/src/main/java/io/github/simplelauncher/drag/DropZone.kt`
- Test: `app/src/test/java/io/github/simplelauncher/drag/DragControllerTest.kt` (plain JVM; `androidx.compose.ui.geometry` types are pure Kotlin)

**Interfaces:**
- Consumes: `AppKey`, `Container`, `Cell`, `DropTarget` (Task 1).
- Produces:
  - `enum class DragSource { HOME, DOCK, DRAWER }`
  - `data class DragSubject(val app: AppKey, val itemId: Long?, val source: DragSource)`. `itemId` is null for drawer drags.
  - `sealed interface DropZone { val bounds: Rect }`, with three implementations:
    - `data class GridZone(override val bounds: Rect, val page: Int, val columns: Int, val rows: Int) : DropZone`
    - `data class DockZone(override val bounds: Rect, val slots: Int) : DropZone`
    - `data class RemoveZone(override val bounds: Rect) : DropZone`
  - `sealed interface DropResult`, with three variants:
    - `data class OnCell(val target: DropTarget) : DropResult`
    - `data object Remove : DropResult`
    - `data object Nothing : DropResult`
  - `class DragController(private val now: () -> Long = System::currentTimeMillis)`, with these members:
    - `var subject: DragSubject?` and `var pointer: Offset`. Both are Compose `mutableStateOf`.
    - `val isDragging: Boolean`
    - `fun register(key: String, zone: DropZone)` and `fun unregister(key: String)`
    - `fun start(subject: DragSubject, at: Offset)`
    - `fun move(to: Offset)`
    - `fun resolve(): DropResult`. The `RemoveZone` wins first, and only for HOME and DOCK sources. Then a `GridZone` whose page equals `currentPage`, then the `DockZone`. The cell is `floor((p - bounds.topLeft) / cellSize)`, clamped to the grid.
    - `fun end(): Pair<DragSubject, DropResult>?`. It clears the state.
    - `fun cancel()`
    - `var currentPage: Int`, which the pager keeps in sync.
    - `fun edgeHover(screenWidth: Float, edgePx: Float): Int`. It returns -1 or +1 when the pointer has stayed within `edgePx` of the left or right edge for **600 ms** (measured with `now()`), then resets the timer; otherwise it returns 0.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  @Test fun resolve_gridCellFromPointer()          // GridZone(Rect(0,0,500,600), page 0, 5, 6); pointer (250,350) -> OnCell(DESKTOP, 0, Cell(2,3))
  @Test fun resolve_clampsToGrid()                 // pointer at exact right/bottom edge -> Cell(4,5)
  @Test fun resolve_ignoresOtherPagesGrid()        // zones for page 0 and 1 overlapping; currentPage 1 -> page 1
  @Test fun resolve_dockSlot()                     // DockZone(Rect(0,700,500,800), 5); pointer (420,750) -> OnCell(DOCK, 0, Cell(4,0))
  @Test fun resolve_removeZoneForHomeItem()        // HOME source over RemoveZone -> Remove
  @Test fun resolve_removeZoneIgnoredForDrawer()   // DRAWER source over RemoveZone (also over grid) -> OnCell
  @Test fun resolve_outsideEverythingIsNothing()
  @Test fun edgeHover_firesAfter600ms()            // fake clock: 0ms at x=5 -> 0; 599ms -> 0; 600ms -> -1; next call -> 0 (timer reset)
  @Test fun edgeHover_resetsWhenLeavingEdge()
  @Test fun end_returnsSubjectAndClears()
  ```
- [ ] **Step 2: Confirm they fail.**
  - Expected: compilation failure.
- [ ] **Step 3: Implement it.**
- [ ] **Step 4: Confirm the tests pass.**
  - Expected: PASS, 10 tests.
- [ ] **Step 5: Commit.** Use the message `feat: drag controller and drop-zone geometry`.

---

### Task 5: Home pages, grid, dock and home drag-and-drop UI

**Files:**
- Create:
  - `app/src/main/java/io/github/simplelauncher/home/HomeViewModel.kt`
  - `app/src/main/java/io/github/simplelauncher/home/HomeGrid.kt`
  - `app/src/main/java/io/github/simplelauncher/home/Dock.kt`
  - `app/src/main/java/io/github/simplelauncher/home/PageIndicator.kt`
  - `app/src/main/java/io/github/simplelauncher/home/HomeIcon.kt`
  - `app/src/main/java/io/github/simplelauncher/drag/DragOverlay.kt`
  - `app/src/main/java/io/github/simplelauncher/drag/RemoveTarget.kt`
  - `app/src/main/java/io/github/simplelauncher/ui/AppMenu.kt`, a generalization of the M1 `AppContextMenu`
  - `app/src/main/java/io/github/simplelauncher/ui/longPressDrag.kt`
- Modify:
  - `home/HomeScreen.kt`
  - `home/HomeActivity.kt`
  - `drawer/AppContextMenu.kt`, which becomes a thin wrapper over `AppMenu` or is deleted, with its callers moved to `AppMenu`
  - `strings.xml`
- Test: `app/src/test/java/io/github/simplelauncher/home/HomeViewModelTest.kt`

**Interfaces:**
- Consumes:
  - `LayoutRepository` (Task 2)
  - `DragController` (Task 4)
  - `AppRepository.apps` (M1), to know which keys are resolvable
  - `IconCache` and `AppActions` (M1)
- Produces:
  - `class HomeViewModel(layout: LayoutRepository, apps: StateFlow<List<AppInfo>>, scope: CoroutineScope? = null) : ViewModel`, with these members:
    - `val items: StateFlow<List<HomeItem>>`. These are the layout items whose `app` is in the current app list, so unresolvable apps are hidden but kept.
    - `val pageCount: StateFlow<Int>`
    - `fun onDrop(subject: DragSubject, result: DropResult, onRejected: () -> Unit)`. It calls `layout.drop` or `layout.remove`, and calls `onRejected` when `drop` returns false.
    - `fun addToHome(app: AppKey, page: Int)`
    - `fun remove(id: Long)`
  - `@Composable fun AppMenu(app: AppKey, actions: AppActions, expanded: Boolean, onDismiss: () -> Unit, extraItems: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit)`. The order is: shortcuts, then `extraItems`, then App info and Uninstall. Data is loaded off the main thread, as in M1.
  - `fun Modifier.longPressDrag(onTap: () -> Unit, onLongPress: () -> Unit, onDragStart: (Offset) -> Unit, onDrag: (Offset) -> Unit, onDragEnd: () -> Unit, onDragCancel: () -> Unit): Modifier`
    - It uses `detectTapGestures(onTap)` together with `detectDragGesturesAfterLongPress`. `onLongPress` fires when the long press is detected, which opens the menu.
    - `onDragStart` fires only once the pointer has moved more than `viewConfiguration.touchSlop` from the long-press point. That closes the menu and starts the drag.
    - Positions are reported in **window coordinates**, via `LayoutCoordinates.localToWindow`.
- UI behaviour:
  - **HomeScreen:**
    - A `HorizontalPager(pageCount + (1 if dragging else 0))`. While dragging, an extra empty page appears on the right so items can be dropped onto a new page.
    - Each page is a `HomeGrid`.
    - Below the pager: the `PageIndicator` (dots, hidden when there is 1 page) and the `Dock`.
    - Swipe up anywhere on home, outside the pager's horizontal drags, still opens the drawer, as in M1.
    - The M1 hint shows only when the layout has no items.
  - **HomeGrid:**
    - Splits the available size into `columns × rows` equal cells.
    - Registers a `GridZone` with `DragController` under the key `"page-$page"`, in window coordinates.
    - Draws each item as a `HomeIcon`: the icon at 52dp, a 1-line white label with a shadow, centered in its cell.
    - While dragging, the dragged item's own icon is drawn at 30% alpha.
  - **Dock:** a `dockSlots`-wide row at the bottom, above the nav-bar inset, with no labels. It registers a `DockZone`.
  - **HomeIcon** behaviour:
    - Tap launches the app.
    - A long press opens `AppMenu`, whose `extraItems` contains a single "Remove" entry.
    - A long press followed by a move starts a drag with source HOME or DOCK.
  - **During any drag:**
    - The `RemoveTarget` bar appears at the top for HOME and DOCK sources, labelled `R.string.drag_remove`, and registers a `RemoveZone`.
    - The `DragOverlay` draws the icon at 1.1× under the pointer.
    - `edgeHover` is polled every 100 ms, and flips the pager page by -1 or +1, within bounds.
  - **On drag end:** call `viewModel.onDrop`. On rejection, show the toast `R.string.drop_no_room` ("No room here").
  - **Home on home:** when the drawer is closed, animate the pager to page 0. This replaces the M1 behaviour of only closing the drawer, which still happens when the drawer is open.
  - **Configuration change during a drag:** `DragController` lives in the activity, so it is recreated and the drag is dropped. That is acceptable, but nothing may be written.
- Strings: `drag_remove` "Remove", `drop_no_room` "No room here", `menu_remove` "Remove".

- [ ] **Step 1: Write the failing `HomeViewModelTest`** (Robolectric, in-memory DB).
  ```kotlin
  @Test fun itemsHideUnresolvableAppsButKeepThem()   // layout has com.x and com.gone; apps list lacks com.gone -> items shows only com.x; DB still has 2 rows
  @Test fun onDrop_removeResultDeletesItem()
  @Test fun onDrop_rejectCallsOnRejected()           // full page, drawer drop -> onRejected invoked once, layout unchanged
  @Test fun addToHome_usesGivenPage()
  ```
- [ ] **Step 2: Confirm it fails.**
  - Expected: compilation failure.
- [ ] **Step 3: Implement `HomeViewModel`, with a `Factory` like `DrawerViewModel`'s.**
- [ ] **Step 4: Confirm the tests pass.**
  - Expected: PASS, 4 tests.
- [ ] **Step 5: Implement the UI pieces listed above, and wire them into `HomeActivity` and `HomeScreen`.**
  - `DragController` is created with `remember` in `HomeActivity`'s content and provided through a `CompositionLocal` named `LocalDragController`.
- [ ] **Step 6: Run the build check.** Run `./gradlew assembleDebug testDebugUnitTest lintDebug && scripts/check-no-internet.sh`.
  - Expected: success.
- [ ] **Step 7: Commit.** Use the message `feat: home pages, grid, dock and drag-and-drop`.

---

### Task 6: Drag from drawer, "Add to home screen", device verification

**Files:**
- Modify:
  - `drawer/AppGridItem.kt`
  - `drawer/DrawerScreen.kt`
  - `home/HomeActivity.kt`
  - `strings.xml`, which gains `menu_add_to_home` "Add to home screen"

**Interfaces:**
- Consumes:
  - `Modifier.longPressDrag`, `AppMenu` and `HomeViewModel.addToHome` (Task 5)
  - `DragController` (Task 4)
- Produces:
  - The drawer state in `HomeActivity` changes from a `Boolean` to `enum class DrawerState { CLOSED, OPEN, DRAGGING_OUT }`, kept with `rememberSaveable`. `DRAGGING_OUT` is restored as `CLOSED`.
  - In `DRAGGING_OUT` the drawer **stays composed**, at alpha 0 and with no background, so the item's pointer-input coroutine survives and keeps delivering drag events. Do not wrap it in a branch of `AnimatedVisibility` that removes it.
  - Animate the drawer out with `graphicsLayer` alpha/translation instead.
  - When the drag ends or is cancelled, the state becomes `CLOSED`, and the query is cleared.
- Behaviour:
  - A drawer `AppGridItem` uses `longPressDrag`:
    - Tap launches the app (as in M1).
    - A long press opens `AppMenu`, whose `extraItems` is "Add to home screen".
    - Moving after a long press closes the menu, hides the keyboard, sets `DRAGGING_OUT`, and starts the drag with source DRAWER.
  - "Add to home screen" calls `addToHome(app, dragController.currentPage)`, closes the drawer, and shows the toast `R.string.added_to_home`, which reads "Added to home screen".

- [ ] **Step 1: Implement the `DrawerState` change, `longPressDrag` in `AppGridItem`, and the menu item.**
- [ ] **Step 2: Run the build check** (same command as Task 5).
  - Expected: success.
- [ ] **Step 3: Install on the Pixel.** Run `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
  - **The upgrade from M1 must keep the launcher as the default home app.** Check that `adb shell cmd role get-role-holders android.app.role.HOME` still prints `io.github.simplelauncher`.
  - If the phone is locked, ask the owner to unlock it.
- [ ] **Step 4: Run the device checklist.** Use `adb input` and screenshots where possible, and leave the rest to the owner.
  1. Long-pressing an app in the drawer without moving shows the menu, including "Add to home screen", which places the app and shows the toast.
  2. Long-pressing an app in the drawer and then moving closes the drawer. The icon follows the finger, and dropping it on a free cell places it there. **The drag is not cancelled when the drawer disappears.**
  3. Dropping onto an occupied cell moves the occupant to the nearest free cell.
  4. Dragging a home icon into the dock, and a dock icon back onto the grid, both work.
  5. Holding an icon at the right edge for about 0.6 s flips to the next page; dropping there creates page 2, and the indicator dots appear.
  6. Dragging an icon onto "Remove" deletes it. When page 2 becomes empty, it disappears.
  7. Filling the dock (5 apps) and dropping a 6th shows "No room here", and nothing is lost.
  8. Force-stopping and reopening the launcher (`adb shell am force-stop io.github.simplelauncher` then pressing Home) keeps the layout.
  9. Uninstalling an app that sits on home removes its icon. Updating an app (`adb install -r` of any test APK, or a Play update) keeps its icon.
  10. Home on page 2 goes to page 1. Home with the drawer open closes the drawer.
  11. Swiping up on home still opens the drawer, and horizontal swipes change the page.
- [ ] **Step 5: Commit.** Use the message `feat: drag apps from drawer to home and add-to-home menu`.
