# Milestone 6a — Icons, Labels and Per-App Customization Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Nova-style icon and label personalization. Pick an installed icon pack (ADW/Nova standard) and apply it globally; apps the pack doesn't theme fall back to the system icon, wrapped in the pack's back/mask when it defines them. Override any app's icon (from any pack or from an image) and rename it. Set icon size and the shape of adaptive icons. Style labels separately for home, dock, drawer and folders. Hide apps from the drawer and manage them in settings.

**Architecture:**
- **Pure logic decides, thin glue applies** (as in M2–M5):
  - `IconPackParser` turns `appfilter.xml` / `drawable.xml` into plain data. `chooseIcon` decides where an app's icon comes from (custom image, pack drawable, global pack, system). Both are JVM-tested.
  - `IconRenderer` (Android graphics) draws the chosen drawable: shape mask for adaptive icons, the pack's back/mask/upon/scale for unthemed apps, then the work-profile badge.
  - `AppearanceCodec` maps DataStore preferences to `Appearance` (icon settings + one `LabelStyle` per area), with defaults equal to today's look.
- **Storage:**
  - **Room v4** gets one new table, `app_customizations`, keyed by `AppKey.flatten()`: custom label, icon override, hidden. Everything per app lives here, next to the layout, so the M7 backup reads one database. The migration only creates the table.
  - **DataStore** (the existing `settings` file) holds the scalar settings: icon pack, shape, size, and the label styles.
  - **Custom icon images** live in `filesDir/icons/` (app-private), so M7 can zip that folder. Rows store only the file name.
- **Icon cache:** `IconCache` keeps one rendered bitmap per `AppKey` (LRU, as now). It is cleared when the icon settings or the selected pack's package change, and one key is invalidated when that app's override changes. Nothing re-resolves per frame: composables read the cache through `rememberAppIcon`, keyed on the cache `version`.
- **Labels and hidden apps** are applied once, in `AppRepository`: `apps` carries display labels (custom name, or the system one) and `drawerApps` drops hidden apps. Every screen that shows a name already reads `AppRepository.apps`, so renames appear everywhere without per-screen code.
- **Editing an app** happens in a new `AppEditActivity` (full-screen, like Nova's Edit screen): icon preview, name field, and an icon source chooser (icon pack → pick a drawable; image → system photo picker; reset). Every app long-press menu gets "Edit".

**Tech Stack:** Everything from milestone 5. No new dependencies: `XmlPullParser`, `PackageManager.getResourcesForApplication`, `AdaptiveIconDrawable` and the Activity Result API's `PickVisualMedia` are all framework/AndroidX already on the classpath. Robolectric `@GraphicsMode(NATIVE)` for pixel tests.

**Spec:** `docs/superpowers/specs/2026-12-05-simple-launcher-design.md`. This plan covers goal 9's **Icon packs** and **Labels** bullets, goal 5's hidden apps ("users can hide apps from the drawer, and the hidden apps can be managed in settings"), and §8 "icon caching must not re-resolve icon-pack icons on every frame" and "unit tests for icon-pack `appfilter.xml` parsing". Grid, dock, drawer style, folders and general settings are milestone 6b.

## Global Constraints

- Everything in the milestone 1–5 Global Constraints still applies:
  - `io.github.simplelauncher`, minSdk 28, targetSdk 36, compileSdk 37.1.
  - No INTERNET permission, and CI checks it. No ads, analytics or proprietary dependencies.
  - Strings go in `strings.xml`. Manual DI goes through `AppContainer`. Every layout write is one Room transaction.
- **Room v3 → v4** uses an explicit `MIGRATION_3_4` (only `CREATE TABLE` + `CREATE INDEX`) and commits `app/schemas/…/4.json`. It is tested with `MigrationTestHelper`. **Never a destructive fallback.**
- **Stored values** (never rename them):
  - Table `app_customizations`: `appKey TEXT PRIMARY KEY` (`AppKey.flatten()`), `packageName TEXT NOT NULL`, `userSerial INTEGER NOT NULL`, `label TEXT` (null = system label), `iconPack TEXT` + `iconDrawable TEXT` (both set = pack override), `iconFile TEXT` (a bare file name in `filesDir/icons/`), `hidden INTEGER NOT NULL`. Index on (`packageName`, `userSerial`). A row whose label, icon and hidden are all unset is deleted, never kept empty.
  - DataStore keys: `icons.pack` (package name; absent = system icons), `icons.shape` (`IconShape` name), `icons.size` (percent), and per area `labels.<AREA>.show|size|color|shadow|lines` with `AREA` in `HOME`, `DOCK`, `DRAWER`, `FOLDER`. `color` is an ARGB `Long`; absent = the area's default colour. Unknown or out-of-range values read as the default (sizes are clamped).
- **Icon pack standard:**
  - Discovery: activities matching `org.adw.launcher.THEMES` or `com.novalauncher.THEME` (as `Intent` actions, `queryIntentActivities`), de-duplicated by package. The manifest `<queries>` gains both actions.
  - `appfilter.xml` from the pack's `res/xml/appfilter` (`getIdentifier("appfilter", "xml", pkg)`), else `assets/appfilter.xml`.
  - `<item component="ComponentInfo{pkg/cls}" drawable="name"/>`. A class starting with `.` is relative to the package. The first mapping of a component wins. Malformed items are skipped.
  - `<iconback img1="…" img2="…"/>` (any `imgN`), `<iconmask img1="…"/>`, `<iconupon img1="…"/>`, `<scale factor="0.8"/>` (default 1.0, clamped to 0.1–2.0).
  - The drawable list for the picker: `res/xml/drawable` (`<item drawable="…"/>`, `<category>` ignored), else the distinct `drawable` values of `appfilter.xml`, sorted.
- **Icon choice order** for an app: its image override → its pack override → the global pack's mapping for its component → the system icon (wrapped with the global pack's back/mask/upon/scale if the pack defines an `iconback`). A step whose file, pack or drawable can't be loaded falls through to the next; the system icon is always the last resort.
- **Rendering:**
  - Size: `ICON_SIZE_DP = 64` × `max(100, sizePercent) / 100`, times density.
  - `IconShape`: `SYSTEM` (the device mask; default), `CIRCLE`, `SQUIRCLE`, `ROUNDED_SQUARE` (corner 25%), `SQUARE`, `TEARDROP` (circle with a 25% bottom-right corner, as Nova). A shape applies only to `AdaptiveIconDrawable`s (system icons and adaptive pack icons); bitmap icons are drawn as they are.
  - Work-profile icons are badged after rendering (`PackageManager.getUserBadgedIcon`), whatever the icon's source.
- **Icon size** is one global setting, 50–150% in steps of 5 (default 100), scaling every displayed icon: home and dock 52 dp, drawer 48 dp, folder panel 52 dp, folder preview, drag image 57 dp.
- **Label defaults** reproduce today's look exactly: home shown, 12 sp, white, shadow, 1 line; dock hidden (shadow on, white when shown); drawer shown, 12 sp, `onSurface`, no shadow, 1 line; folder panel shown, 12 sp, `onSurface`, no shadow, 1 line. Size range 8–18 sp; lines 1 or 2. A folder icon's own title on home/dock follows the home/dock style.
- **Custom images:** picked with `ActivityResultContracts.PickVisualMedia(ImageOnly)` (no storage permission), decoded with a bound of 192 × 192 px, saved as PNG `filesDir/icons/<uuid>.png`. A stored name that isn't a plain `[A-Za-z0-9-]+\.png` is ignored (no path traversal).
- **Do not run `connectedAndroidTest` on the owner's phone.** Before the first install of this branch, back up `launcher.db`, `-wal`, `-shm` **and** `files/datastore/settings.preferences_pb` into the session scratchpad (never the repo).
- Every task ends with `./gradlew assembleDebug testDebugUnitTest lintDebug && scripts/check-no-internet.sh` passing, run in the background. Today there are 342 tests.
- Work on the branch `m6a-icons-labels`.
- Deferred minors in code this plan touches: the M4 "settings IOException ends the gesture flow / `setGesture` can crash" (Task 2 reworks `SettingsRepository`). The M5 widget minors stay deferred (no widget code is touched).

### Decisions for the owner to confirm in review

1. **Room for per-app data, DataStore for settings.** Renames, icon overrides and hidden flags are per `AppKey` rows in Room v4; pack, shape, size and label styles are DataStore keys.
2. **Unthemed apps under a pack** get the pack's `iconback`/`iconmask`/`iconupon`/`scale` treatment when the pack defines them (Nova's default, and what most packs expect). Packs without an `iconback` leave unthemed apps as system icons.
3. **Icon shape only reshapes adaptive icons.** Legacy (non-adaptive) icons and bitmap pack icons keep their own shape. Nova's "reshape legacy icons" option is not in v1.
4. **One icon size for all areas** (spec: "icon size (%)"). Labels are styled per area. Say if you want per-area icon sizes (Nova has them); it would be added in 6b.
5. **A per-app icon override beats the global pack** and survives changing packs. "Reset" in the Edit screen returns the app to the global pack/system icon.
6. **Hidden apps** disappear from the drawer and its search. Icons already on home, dock and in folders stay and still launch (Nova). The gesture and folder "launch app" pickers still list them. You hide an app with "Hide from drawer" in its drawer long-press menu, or in Settings → Drawer → Hidden apps (a checklist with search), which is also where you un-hide it.
7. **Renames:** an empty name means "use the app's own name". Search matches both the custom and the original name.
8. **Uninstalling an app** deletes its customizations and its custom image. A paused work profile, an update or a disabled app keeps them.
9. **"Edit" in every app long-press menu** (drawer, home, dock, folder panel) opens the full-screen Edit screen: tap the icon to choose "Icon pack…", "Image…" or "Reset"; edit the name; Save. Folders' own Edit dialog is unchanged.

## Review Focus

1. **Defaults change the look.** With an empty settings file and no customizations, every icon, label, colour, shadow and size must be pixel-for-pixel what M5 showed (dock without labels, white shadowed home labels, drawer labels in `onSurface`). Pinned by Task 2 (`defaultsMatchM5`) and Task 7 (`defaultLabelsAsBefore`).
2. **A broken or vanishing icon pack.** Malformed `appfilter.xml`, a mapping to a drawable that doesn't exist, a huge pack, or the selected pack uninstalled or updated while in use. Icons must fall back to system icons, never crash, never render blank; the cache is cleared when the pack's package changes. Pinned by Task 3 (parser robustness), Task 5 (`chooseIcon` fall-through) and Task 6 (`packRemovedClearsCache`).
3. **Work profile twins.** The same app in the personal and work profile has two `AppKey`s: renaming, hiding or re-iconing one must not touch the other, and the work one keeps its badge with a pack or custom icon. Pinned by Task 1 (`perUserRows`), Task 4 (`renameIsPerProfile`) and device check 6.
4. **Cache churn.** DataStore re-emitting the same `Appearance`, a label-only change, or scrolling the drawer must not clear or reload icons; a change in shape, size or pack must reload every icon once. Pinned by Task 6 (`sameSettingsDoNotClear`, `labelChangeKeepsIcons`, `loadsOncePerKey`).
5. **Custom image lifecycle.** Replacing, resetting or uninstalling deletes the old file; a missing or tampered file name falls back to the next icon source; files never land outside `filesDir/icons/`. Pinned by Task 1 (`CustomIconFilesTest`, `removePackageReturnsFiles`).

---

### Task 1: Per-app customizations in Room (v4)

**Files:** (paths under `app/src/main/java/io/github/simplelauncher/` unless they start with `app/`)
- Create: `apps/AppCustomization.kt`, `apps/CustomizationRepository.kt`, `apps/CustomIconFiles.kt`, `layout/db/AppCustomizationEntity.kt`, `layout/db/CustomizationDao.kt`, `app/schemas/io.github.simplelauncher.layout.db.LauncherDatabase/4.json` (generated)
- Modify: `layout/db/LauncherDatabase.kt` (version 4, new entity and DAO), `layout/db/Migrations.kt`, `AppContainer.kt`
- Test: `app/src/test/java/io/github/simplelauncher/layout/db/MigrationTest.kt`, `.../apps/CustomizationRepositoryTest.kt` (Robolectric + `inMemoryDb()`), `.../apps/CustomIconFilesTest.kt` (Robolectric, `@GraphicsMode(NATIVE)`)

**Interfaces:**
- Produces:
  - `sealed interface IconOverride { data class Pack(val packageName: String, val drawable: String) : IconOverride; data class Image(val file: String) : IconOverride }`
  - `data class AppCustomization(val key: AppKey, val label: String? = null, val icon: IconOverride? = null, val hidden: Boolean = false)`
  - `AppCustomizationEntity` with the columns in Global Constraints; `MIGRATION_3_4`; `ALL_MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)`.
  - `class CustomizationRepository(db: LauncherDatabase)`:
    - `val all: Flow<Map<AppKey, AppCustomization>>` (rows whose key doesn't unflatten are skipped).
    - `suspend fun setLabel(key: AppKey, label: String?)`: trimmed; blank = null.
    - `suspend fun setIcon(key: AppKey, icon: IconOverride?): String?`: returns the image file name that was replaced (the caller deletes it), or null.
    - `suspend fun setHidden(key: AppKey, hidden: Boolean)`
    - `suspend fun removePackage(packageName: String, userSerial: Long): List<String>`: deletes the rows, returns their image file names.
    - `suspend fun imageFiles(): Set<String>`: every stored `iconFile` (for the orphan sweep).
    - Each write is one transaction, and deletes the row when nothing is left set.
  - `class CustomIconFiles(private val dir: File)` (`dir = filesDir/icons`):
    - `fun import(input: InputStream): String?`: decodes with bounds to ≤ 192 px, writes `<uuid>.png`, returns the name; null if it isn't an image.
    - `fun file(name: String): File?`: null unless the name matches `[A-Za-z0-9-]+\.png` and the file exists.
    - `fun delete(name: String)`, `fun sweep(keep: Set<String>)`: deletes every file not in `keep`.
  - `AppContainer.customizations: CustomizationRepository` and `AppContainer.iconFiles: CustomIconFiles`. At start, on IO: `iconFiles.sweep(customizations.imageFiles())`. A `removals()` collector calls `removePackage` and deletes the returned files.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  // MigrationTest (reuse createV2/v3 helpers: apps 5, 9, folder 20, widget row 30 with appWidgetId 7)
  @Test fun migrate3To4_keepsEverything()          // runMigrationsAndValidate(name, 4, true, *ALL_MIGRATIONS): all home_items/folders/layout_meta rows as before; app_customizations exists and is empty
  @Test fun migrate1To4_productionMigrationsOpenWithRoom() // createV1() -> Room opens, items 5, 9, 12 present
  // CustomizationRepositoryTest
  @Test fun renameStoresTrimmed()                  // setLabel(k, "  Mail ") -> all[k].label == "Mail"
  @Test fun blankRenameClearsRow()                 // setLabel(k, "Mail"), setLabel(k, " ") -> k not in all (row deleted)
  @Test fun iconOverrideReplacesAndReturnsOldFile() // setIcon(k, Image("a.png")) == null; setIcon(k, Pack("p", "d")) == "a.png"; all[k].icon == Pack("p","d")
  @Test fun hiddenKeepsLabel()                     // setLabel + setHidden(true) -> both set; setHidden(false) -> label stays
  @Test fun perUserRows()                          // same pkg/cls, users 0 and 10: rename user 0 only -> user 10 absent from all
  @Test fun removePackageReturnsFiles()            // two keys of pkg "x" user 0 (one with Image("b.png")), one of "x" user 10 -> returns ["b.png"], user 10 row stays
  @Test fun imageFilesListsStoredNames()           // -> setOf("b.png")
  // CustomIconFilesTest (tmp dir)
  @Test fun importDownscalesToPng()                // a 1000×500 PNG -> file exists, decodes to width 192, height 96
  @Test fun importRejectsNonImage()                // "hello".byteInputStream() -> null, no file written
  @Test fun fileRejectsTraversal()                 // file("../settings.preferences_pb") == null; file("a/b.png") == null
  @Test fun sweepKeepsReferenced()                 // files a.png, b.png; sweep(setOf("a.png")) -> only a.png left
  ```
- [ ] **Step 2: Confirm they fail** (`--tests '*MigrationTest*' --tests '*CustomizationRepositoryTest*'`).
- [ ] **Step 3: Implement.** Bump to version 4, build once so KSP writes `4.json`, and copy its `CREATE TABLE`/`CREATE INDEX` SQL into `MIGRATION_3_4` and its doc comment.
- [ ] **Step 4: Confirm the tests pass** (342 + 13), then the build check.
- [ ] **Step 5: Commit** `4.json` with the code. `feat: Room v4 with per-app customizations and v3→v4 migration`

---

### Task 2: Appearance settings in DataStore

**Files:**
- Create: `settings/Appearance.kt` (`IconShape`, `IconSettings`, `LabelArea`, `LabelStyle`, `Appearance`, `AppearanceCodec`)
- Modify: `settings/SettingsRepository.kt`, `AppContainer.kt` (`appearance: StateFlow<Appearance>`)
- Test: `app/src/test/java/io/github/simplelauncher/settings/AppearanceCodecTest.kt`, `.../settings/SettingsRepositoryTest.kt`

**Interfaces:**
- Produces:
  - `enum class IconShape { SYSTEM, CIRCLE, SQUIRCLE, ROUNDED_SQUARE, SQUARE, TEARDROP }`
  - `data class IconSettings(val pack: String? = null, val shape: IconShape = IconShape.SYSTEM, val sizePercent: Int = 100)`
  - `enum class LabelArea { HOME, DOCK, DRAWER, FOLDER }`
  - `data class LabelStyle(val show: Boolean, val sizeSp: Int = 12, val color: Long? = null, val shadow: Boolean, val maxLines: Int = 1) { companion object { fun defaultFor(area: LabelArea): LabelStyle } }` (defaults in Global Constraints; `color == null` means the area's default colour, resolved in the UI).
  - `data class Appearance(val icons: IconSettings = IconSettings(), val labels: Map<LabelArea, LabelStyle> = LabelArea.entries.associateWith(LabelStyle::defaultFor)) { fun label(area: LabelArea): LabelStyle }`
  - `object AppearanceCodec { fun read(prefs: Preferences): Appearance; fun writeIcons(prefs: MutablePreferences, icons: IconSettings); fun writeLabel(prefs: MutablePreferences, area: LabelArea, style: LabelStyle) }`. Writing a default value removes the key.
  - `SettingsRepository`:
    - `val appearance: Flow<Appearance>` (`distinctUntilChanged`).
    - `suspend fun setIcons(icons: IconSettings)`, `suspend fun setLabelStyle(area: LabelArea, style: LabelStyle)`.
    - All flows read one private `prefs` flow that recovers from an `IOException` by emitting empty preferences and **retrying** (`retryWhen { e, _ -> e is IOException }` after the emit), so a read error no longer ends the flow (M4 minor). Setters catch `IOException` and return `false` instead of throwing (M4 minor); `setGesture` too.
  - `AppContainer.appearance = settings.appearance.stateIn(appScope, Eagerly, Appearance())`.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  // AppearanceCodecTest (mutablePreferencesOf())
  @Test fun defaultsMatchM5()            // read(empty) == Appearance(); label(DOCK).show == false; label(HOME) == LabelStyle(true, 12, null, true, 1); label(DRAWER).shadow == false
  @Test fun roundTrip()                  // writeIcons(IconSettings("com.pack", CIRCLE, 120)) + writeLabel(DRAWER, LabelStyle(false, 14, 0xFF112233, true, 2)) -> read equals
  @Test fun unknownShapeIsDefault()      // icons.shape = "BLOB" -> SYSTEM
  @Test fun outOfRangeClamped()          // icons.size = 400 -> 150; 10 -> 50; labels.HOME.size = 99 -> 18; labels.HOME.lines = 5 -> 2
  @Test fun defaultValueRemovesKey()     // writeIcons(IconSettings()) -> prefs.asMap().isEmpty()
  // SettingsRepositoryTest
  @Test fun appearancePersists()         // setIcons/setLabelStyle, reopen -> same Appearance
  @Test fun gesturesSurviveAppearanceWrites() // setLabelStyle doesn't change gestures
  @Test fun readErrorDoesNotEndFlow()    // a DataStore whose data throws IOException once then emits -> appearance emits Appearance() then the stored value (fake DataStore in the test)
  @Test fun writeErrorReturnsFalse()     // a DataStore whose updateData throws IOException -> setGesture(...) == false, no throw
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Confirm the tests pass**, then the build check.
- [ ] **Step 5: Commit.** `feat: icon and label settings in DataStore`

---

### Task 3: Icon pack parsing (pure)

**Files:**
- Create: `icons/IconPackParser.kt`
- Test: `app/src/test/java/io/github/simplelauncher/icons/IconPackParserTest.kt` (Robolectric for `Xml.newPullParser()`, `@Config(sdk = [35])`)

**Interfaces:**
- Produces:
  - `data class AppFilter(val icons: Map<String, String>, val backs: List<String>, val mask: String?, val upon: String?, val scale: Float) { fun drawableFor(packageName: String, className: String): String?; companion object { val EMPTY: AppFilter } }`. Map keys are `"pkg/cls"`.
  - `object IconPackParser { fun parseAppFilter(parser: XmlPullParser): AppFilter; fun parseDrawableList(parser: XmlPullParser): List<String> }`. A parse error returns what was read up to that point (never throws).

- [ ] **Step 1: Write the failing tests.** Parse XML strings with `Xml.newPullParser().apply { setInput(StringReader(xml)) }`.
  ```kotlin
  @Test fun mapsComponents()            // <item component="ComponentInfo{com.a/com.a.Main}" drawable="a"/> -> drawableFor("com.a","com.a.Main") == "a"
  @Test fun relativeClassExpanded()     // ComponentInfo{com.b/.Main} -> drawableFor("com.b","com.b.Main") == "b"
  @Test fun firstMappingWins()          // two items for the same component -> the first drawable
  @Test fun malformedItemsSkipped()     // component="garbage", missing drawable, empty drawable -> ignored; a later valid item still read
  @Test fun backMaskUponScale()         // <iconback img1="b1" img2="b2"/><iconmask img1="m"/><iconupon img1="u"/><scale factor="0.75"/> -> backs [b1,b2], mask m, upon u, scale 0.75
  @Test fun scaleDefaultsAndClamps()    // none -> 1.0; factor="abc" -> 1.0; factor="9" -> 2.0
  @Test fun truncatedXmlKeepsWhatWasRead() // valid item then "<item component=" EOF -> one mapping, no throw
  @Test fun drawableListSkipsCategories() // <category title="A"/><item drawable="x"/><item drawable="y"/> -> [x, y]
  @Test fun thousandsOfItemsFast()      // 5 000 generated items parse in < 1 s and all map
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Confirm the tests pass**, then the build check.
- [ ] **Step 5: Commit.** `feat: parse icon pack appfilter and drawable lists`

---

### Task 4: Display labels and hidden apps in the app list

**Files:**
- Modify: `apps/AppInfo.kt`, `apps/AppRepository.kt`, `search/AppSearch.kt`, `drawer/DrawerViewModel.kt`, `AppContainer.kt` (passes `customizations.all`)
- Test: `app/src/test/java/io/github/simplelauncher/apps/AppRepositoryTest.kt`, `.../search/AppSearchTest.kt`, `.../drawer/DrawerViewModelTest.kt`

**Interfaces:**
- Consumes: `AppCustomization` (Task 1).
- Produces:
  - `data class AppInfo(val key: AppKey, val label: String, val systemLabel: String = label, val hidden: Boolean = false)`
  - `AppRepository(source, scope, ioDispatcher, customizations: Flow<Map<AppKey, AppCustomization>> = flowOf(emptyMap()))`:
    - `val apps: StateFlow<List<AppInfo>>`: every app, `label` = custom label or system label, `hidden` from the row, sorted by the display label. A customization change re-applies to the last loaded list without reloading from `LauncherApps`.
    - `val drawerApps: StateFlow<List<AppInfo>>`: `apps` without hidden ones.
  - `AppSearch.search` ranks each app by the better tier of `label` and `systemLabel`.
  - `DrawerViewModel(apps = drawerApps)`; `topResult()` therefore never returns a hidden app.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  // AppRepositoryTest (FakeAppSource; customizations from a MutableStateFlow)
  @Test fun renameAppliesAndResorts()   // apps "Alpha","Beta"; rename Beta -> "Aardvark" -> order [Aardvark, Alpha]; systemLabel == "Beta"
  @Test fun renameIsPerProfile()        // same app users 0 and 10; rename user 0 -> user 10 keeps system label
  @Test fun hiddenOnlyLeavesDrawer()    // hide Beta -> apps contains Beta (hidden = true); drawerApps doesn't
  @Test fun customizationChangeDoesNotReload() // source.loadCount stays 1 after three customization emissions
  @Test fun customizationForUnknownAppIgnored() // a row for an app not installed -> no extra entries
  // AppSearchTest
  @Test fun matchesCustomOrSystemName() // label "Mail", systemLabel "Gmail": "gm" and "mai" both find it; "mail" ranks it as prefix (tier 0)
  // DrawerViewModelTest
  @Test fun hiddenAppNotSearchable()    // hidden "Camera"; query "cam" -> results empty, topResult() == null
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.** `HomeActivity`'s `DrawerViewModel.Factory` passes `drawerApps`.
- [ ] **Step 4: Confirm the tests pass**, then the build check.
- [ ] **Step 5: Commit.** `feat: custom app names and hidden apps in the app list`

---

### Task 5: Icon packs on the device and the icon choice (glue + pure rule)

**Files:**
- Create: `icons/IconPacks.kt` (discovery and loading), `icons/IconChoice.kt` (pure)
- Modify: `AndroidManifest.xml` (`<queries>` for both pack actions)
- Test: `app/src/test/java/io/github/simplelauncher/icons/IconChoiceTest.kt`, `.../icons/IconPacksTest.kt` (Robolectric), `.../ManifestTest.kt`

**Interfaces:**
- Consumes: `AppFilter`, `IconPackParser` (Task 3), `IconOverride` (Task 1).
- Produces:
  - `data class IconPackInfo(val packageName: String, val label: String)`
  - `sealed interface IconSource { data class File(val name: String) : IconSource; data class PackDrawable(val packageName: String, val drawable: String) : IconSource; data class System(val wrapWith: String?) : IconSource }`. `wrapWith` is the global pack whose back/mask applies, or null.
  - `fun iconSources(key: AppKey, override: IconOverride?, globalPack: String?, globalFilter: AppFilter?): List<IconSource>`: the fall-through list in the Global Constraints order, always ending with `System`. `System.wrapWith = globalPack` only when `globalFilter?.backs` is not empty.
  - `class IconPacks(context: Context)`:
    - `fun installed(): List<IconPackInfo>`: both intents, de-duplicated, sorted by label.
    - `fun filter(packageName: String): AppFilter?`: parsed once and memoized per package; `invalidate(packageName)` drops it. Null when the package isn't installed.
    - `fun drawable(packageName: String, name: String): Drawable?`: `getIdentifier(name, "drawable", pkg)`, loaded at the display's density, `null` on any exception.
    - `fun drawableNames(packageName: String): List<String>`: `res/xml/drawable` else the filter's values.
    - `fun matchFor(packageName: String, key: AppKey): String?`: that pack's drawable for the app (the Edit screen suggests it first).

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  // IconChoiceTest (k = AppKey("com.a","com.a.Main",0); filter maps com.a/com.a.Main -> "a")
  @Test fun imageOverrideFirst()       // Image("x.png") + global pack -> [File(x.png), PackDrawable(global,"a"), System(null or global)]
  @Test fun packOverrideThenGlobal()   // Pack("p2","d") -> [PackDrawable(p2,d), PackDrawable(global,a), System(...)]
  @Test fun globalPackMapping()        // no override -> [PackDrawable(global,"a"), System(...)]
  @Test fun unthemedAppWrapped()       // filter without mapping, backs = [b1] -> [System(wrapWith = global)]
  @Test fun unthemedNoBackIsPlain()    // backs empty -> [System(null)]
  @Test fun noPack()                   // globalPack null -> [System(null)]
  @Test fun filterMissingFallsBack()   // globalPack set, globalFilter null (pack uninstalled) -> [System(null)]
  // IconPacksTest (ShadowPackageManager.addResolveInfoForIntent)
  @Test fun discoversBothStandards()   // pack A on ADW, pack B on Nova, pack C on both -> [A, B, C] once each, sorted by label
  @Test fun missingPackHasNoFilter()   // filter("not.installed") == null; drawable(...) == null; no throw
  // ManifestTest
  @Test fun iconPacksAreVisible()      // <queries> has actions org.adw.launcher.THEMES and com.novalauncher.THEME
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Confirm the tests pass**, then the build check.
- [ ] **Step 5: Commit.** `feat: discover icon packs and choose each app's icon source`

---

### Task 6: Rendering and the icon cache

**Files:**
- Create: `icons/IconRenderer.kt`, `icons/IconShapes.kt`
- Modify: `icons/IconCache.kt`, `icons/IconStore.kt` (`invalidate(key: AppKey)`), `AppContainer.kt`
- Test: `app/src/test/java/io/github/simplelauncher/icons/IconRendererTest.kt` (Robolectric, `@GraphicsMode(NATIVE)`), `.../icons/IconStoreTest.kt`, `.../icons/IconCacheTest.kt` (Robolectric)

**Interfaces:**
- Consumes: Tasks 1, 2, 5. `overrides` is `customizations.all.stateIn(appScope, Eagerly, emptyMap())`.
- Produces:
  - `fun shapePath(shape: IconShape, sizePx: Int): Path?` (null for `SYSTEM`: use the drawable's own mask).
  - `object IconRenderer`:
    - `fun render(drawable: Drawable, sizePx: Int, shape: IconShape): Bitmap`: an `AdaptiveIconDrawable` is drawn as background + foreground clipped to the shape's path; anything else is drawn as it is.
    - `fun wrap(icon: Drawable, back: Drawable?, mask: Drawable?, upon: Drawable?, scale: Float, sizePx: Int): Bitmap`: the icon scaled by `scale` and centred; `mask` removes pixels (`DST_OUT`); drawn over `back`; `upon` drawn on top. The back is picked by `abs(component.hashCode()) % backs.size` (stable per app).
  - `class IconCache(context, launcherApps, packs: IconPackSource, files: CustomIconFiles, settings: StateFlow<IconSettings>, overrides: StateFlow<Map<AppKey, AppCustomization>>, scope: CoroutineScope)`:
    - Same public API as now (`version`, `peek`, `get`, `invalidate(packageName)`, `clear`).
    - `load` walks `iconSources(...)` and renders the first source that loads, then badges for the user.
    - Clears when `settings` changes (`distinctUntilChanged`, first value skipped).
    - Invalidates one key when that key's `icon` override changes (diff of consecutive maps); label/hidden changes don't touch icons.
    - `onPackageChanged(packageName)`: if it is the selected pack or any pack used by an override → `packs.invalidate` + `clear()`; else `invalidate(packageName)` as now. `AppContainer`'s change collector calls it.
  - `IconStore.invalidate(key: AppKey)` (generation per key as well as per package).

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  // IconRendererTest (NATIVE graphics; adaptive drawable with opaque red background, size 100)
  @Test fun circleClipsCorners()        // CIRCLE -> pixel (2,2) transparent, (50,50) opaque
  @Test fun squareKeepsCorners()        // SQUARE -> (2,2) opaque
  @Test fun teardropOnlyBottomRightSquare() // TEARDROP -> (97,97) opaque, (2,2) transparent
  @Test fun bitmapIconNotReshaped()     // BitmapDrawable fully opaque, CIRCLE -> (2,2) opaque
  @Test fun wrapUsesBackMaskUpon()      // back blue, mask covering left half, icon green, scale 0.5 -> (10,50) blue (masked), (50,50) green, (90,10) blue
  // IconStoreTest
  @Test fun invalidateKeyOnlyThatKey()  // two keys of the same package -> invalidate(key1) reloads key1 only
  @Test fun loadsOncePerKey()           // get(k) ×3 -> load called once
  // IconCacheTest (Robolectric; fake IconPacks via a small interface or open class)
  @Test fun sameSettingsDoNotClear()    // settings.value = same IconSettings -> version unchanged
  @Test fun shapeChangeClears()         // -> version +1, next get reloads
  @Test fun labelChangeKeepsIcons()     // overrides map changes only a label -> version unchanged
  @Test fun overrideChangeInvalidatesOneKey() // icon override for k1 -> k1 reloads, k2 doesn't
  @Test fun packRemovedClearsCache()    // onPackageChanged(selectedPack) -> packs.invalidate called, version +1
  @Test fun missingDrawableFallsThrough() // global pack maps k to a drawable that loads null -> system icon returned (non-null)
  ```
  `interface IconPackSource { fun filter(pkg): AppFilter?; fun drawable(pkg, name): Drawable?; fun invalidate(pkg) }` is the seam: `IconPacks` implements it, the test uses a fake.
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.** Render size per Global Constraints (`ICON_SIZE_DP = 64` × `max(100, size)/100`).
- [ ] **Step 4: Confirm the tests pass**, then the build check. Back up the DB and DataStore (Global Constraints), install, and check icons still look as before with default settings.
- [ ] **Step 5: Commit.** `feat: render icons from packs, overrides and shapes, with a settings-aware cache`

---

### Task 7: Icon size and label styles on screen

**Files:**
- Create: `ui/AppLabel.kt` (`LocalAppearance`, `AppLabel`, `iconSize`)
- Modify: `home/HomeIcon.kt` (drops `IconLabel` for `AppLabel`), `home/HomeGrid.kt`, `home/Dock.kt`, `drawer/AppGridItem.kt`, `folder/FolderIcon.kt`, `folder/FolderPanel.kt`, `drag/DragOverlay.kt`, `home/HomeActivity.kt` (provides `LocalAppearance` from `container.appearance`)
- Test: `app/src/test/java/io/github/simplelauncher/ui/AppLabelTest.kt` (Robolectric Compose)

**Interfaces:**
- Consumes: `Appearance`, `LabelArea`, `LabelStyle` (Task 2).
- Produces:
  - `val LocalAppearance = staticCompositionLocalOf { Appearance() }`
  - `@Composable fun AppLabel(text: String, area: LabelArea, modifier: Modifier = Modifier)`: nothing when `!show`; otherwise `sizeSp`, `maxLines`, ellipsis, centred; colour `color ?: areaDefault(area)` (HOME/DOCK white, DRAWER/FOLDER `onSurface`); shadow `Shadow(Black 70%, blurRadius 6)` when `shadow`.
  - `@Composable fun iconSize(base: Dp): Dp` = `base * sizePercent / 100`.
  - `HomeIcon`/`FolderIcon` take `labelArea: LabelArea` instead of `showLabel: Boolean` (home → HOME, dock → DOCK). The dock's height grows by the label's line height when dock labels are shown.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  @Test fun defaultLabelsAsBefore()     // Appearance(): HOME label shown (text node exists), DOCK label absent
  @Test fun hiddenLabelNotComposed()    // HOME.show = false -> no node with the text
  @Test fun twoLinesAllowed()           // maxLines 2, long text in a 60 dp box -> layout lineCount == 2
  @Test fun sizeApplied()               // sizeSp 16 -> TextLayoutResult font size 16.sp
  @Test fun iconSizeScales()            // sizePercent 120 -> iconSize(50.dp) == 60.dp
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Confirm the tests pass**, along with `WidgetTouchTest`, `HomeGesturesTest` and `WidgetPickerTest`, then the build check. Install; smoke-test that icon drags still work (`adb shell input draganddrop`).
- [ ] **Step 5: Commit.** `feat: icon size and per-area label styles`

---

### Task 8: The Edit screen, custom images and "Hide from drawer"

**Files:**
- Create: `edit/AppEditActivity.kt`, `edit/AppEditScreen.kt`, `edit/IconPackPickerScreen.kt`
- Modify: `AndroidManifest.xml` (`AppEditActivity`: not exported, `excludeFromRecents`, `taskAffinity` = the settings task), `ui/AppMenu.kt` (an "Edit" item before App info), `drawer/AppGridItem.kt` ("Hide from drawer"), `home/HomeIcon.kt`, `folder/FolderPanel.kt`, `strings.xml`
- Test: `app/src/test/java/io/github/simplelauncher/edit/AppEditScreenTest.kt` (Robolectric Compose)

**Interfaces:**
- Consumes: Tasks 1 (`CustomIconFiles`, `CustomizationRepository`), 4, 5, 6.
- Produces:
  - `AppEditActivity.intent(context: Context, key: AppKey): Intent` (extra `"app"` = `key.flatten()`); an unreadable key or an app that no longer exists finishes at once.
  - `@Composable fun AppEditScreen(app: AppInfo, icon: ImageBitmap?, onPickPack: () -> Unit, onPickImage: () -> Unit, onResetIcon: () -> Unit, onSave: (label: String) -> Unit, onBack: () -> Unit)`: icon preview (tap → a menu "Icon pack…", "Image…", "Reset"), a name field prefilled with the custom name, placeholder = system name, Save.
  - `@Composable fun IconPackPickerScreen(packs: List<IconPackInfo>, suggested: (pkg: String) -> String?, names: suspend (pkg: String) -> List<String>, loadIcon: suspend (pkg: String, name: String) -> ImageBitmap?, onPick: (IconOverride.Pack) -> Unit, onBack: () -> Unit)`: packs list → that pack's drawables in a `LazyVerticalGrid` with a search field, the suggested one first. Icons load lazily per cell (`produceState`), never all at once.
  - Saving writes through `CustomizationRepository` on `appScope`, deletes a replaced image file, and calls nothing on the cache directly (Task 6 reacts to the overrides flow).
  - Strings: `menu_edit` "Edit", `menu_hide_from_drawer` "Hide from drawer", `edit_title` "Edit", `edit_name` "Name", `edit_icon_pack` "Icon pack…", `edit_icon_image` "Image…", `edit_icon_reset` "Reset", `edit_save` "Save", `edit_pick_pack` "Choose an icon pack", `edit_no_packs` "No icon packs installed", `edit_search_icons` "Search icons", `edit_image_failed` "Couldn't use that image", `app_hidden` "Hidden from the drawer".

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  // AppEditScreenTest
  @Test fun saveSendsName()              // type "Mail", Save -> onSave("Mail") once (the repository trims)
  @Test fun placeholderIsSystemName()    // app systemLabel "Gmail", no custom -> field empty, placeholder "Gmail"
  @Test fun iconMenuOffersThreeSources() // tap icon -> "Icon pack…", "Image…", "Reset" shown
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.** Importing an image uses `iconFiles.import(contentResolver.openInputStream(uri))` on IO; null → toast `edit_image_failed`. The drawer's "Hide from drawer" calls `setHidden(key, true)` and toasts `app_hidden`.
- [ ] **Step 4: Confirm the tests pass**, then the build check. Install; rename an app and set an icon from a pack and from an image.
- [ ] **Step 5: Commit.** `feat: edit an app's name and icon; hide apps from the drawer`

---

### Task 9: Icons, Labels and Drawer settings screens

**Files:**
- Create: `settings/SettingControls.kt` (`SwitchRow`, `SliderRow`, `ChoiceDialog`, `ColorDialog`), `settings/IconSettingsScreen.kt`, `settings/LabelSettingsScreen.kt`, `settings/DrawerSettingsScreen.kt`, `settings/HiddenAppsScreen.kt`
- Modify: `settings/SettingsScreen.kt`, `settings/SettingsActivity.kt`, `strings.xml`
- Test: `app/src/test/java/io/github/simplelauncher/settings/SettingsScreensTest.kt` (Robolectric Compose)

**Interfaces:**
- Consumes: Tasks 2, 4, 5.
- Produces:
  - `SettingsScreen(onOpen: (SettingsSection) -> Unit, onBack: () -> Unit)` with `enum class SettingsSection { DRAWER, ICONS, LABELS, GESTURES }`, listed in the spec's order (Home, Dock, Drawer, Folders, Icons, Labels, Gestures, General, Backup; 6b and M7 add the missing ones). Each row has a one-line summary.
  - `SwitchRow(title, summary?, checked, onChange)`, `SliderRow(title, value: Int, range: IntRange, step: Int, format: (Int) -> String, onChange)` (commits on release), `ChoiceDialog<T>(title, options: List<Pair<T, String>>, selected: T, onPick, onDismiss)`, `ColorDialog(title, color: Long?, defaultLabel: String, onPick: (Long?) -> Unit, onDismiss)`: 12 swatches + "Default" + a hex field (`#RRGGBB` or `#AARRGGBB`); invalid hex disables OK. 6b reuses these.
  - `IconSettingsScreen(icons: IconSettings, packs: List<IconPackInfo>, onChange: (IconSettings) -> Unit, onBack)`: Icon pack (choice: "System icons" + packs), Shape (choice, with a small preview of each), Size (slider 50–150 %, step 5).
  - `LabelSettingsScreen(appearance: Appearance, onChange: (LabelArea, LabelStyle) -> Unit, onBack)`: one row per area opening that area's page (Show, Size slider 8–18 sp, Colour, Shadow, Lines 1/2). Controls other than Show are disabled while Show is off.
  - `DrawerSettingsScreen(hiddenCount: Int, onHiddenApps: () -> Unit, onBack)`: one row "Hidden apps" with "%d hidden" (6b adds the rest).
  - `HiddenAppsScreen(apps: List<AppInfo>, onSetHidden: (AppKey, Boolean) -> Unit, onBack)`: search field + every app (system and work, with the badge from `IconCache`) with a checkbox; hidden apps first, then alphabetical.
  - Strings for every title/summary above (`settings_icons`, `settings_icons_summary`, `settings_icon_pack`, `settings_icon_pack_system`, `settings_icon_shape`, shape names, `settings_icon_size`, `settings_labels`, area names, `settings_label_show`/`size`/`color`/`shadow`/`lines`, `settings_color_default`, `settings_drawer`, `settings_hidden_apps`, `settings_hidden_count`, …).

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  @Test fun mainListsSectionsInOrder()   // Drawer, Icons, Labels, Gestures appear top to bottom
  @Test fun pickPackSetsSettings()       // IconSettingsScreen: tap "Icon pack", pick "Pack B" -> onChange(icons.copy(pack = "b.pkg"))
  @Test fun sizeSliderSteps()            // SliderRow: set to 122 -> committed value 120
  @Test fun labelControlsDisabledWhenHidden() // DOCK page with show=false -> Size row not enabled
  @Test fun colorDialogValidatesHex()    // "#12" -> OK disabled; "#336699" -> onPick(0xFF336699)
  @Test fun hiddenAppsToggle()           // tap "Camera" checkbox -> onSetHidden(camKey, true); search "cam" shows only Camera
  ```
- [ ] **Step 2: Confirm they fail.**
- [ ] **Step 3: Implement.** `SettingsActivity` keeps its `rememberSaveable` screen enum, with Back going to the parent screen; writes go through `container.appScope` as the Gestures screen does.
- [ ] **Step 4: Confirm the tests pass**, then the build check.
- [ ] **Step 5: Commit.** `feat: Icons, Labels and Drawer settings`

---

### Task 10: Device check, docs and the branch review

**Files:**
- Modify: `README.md` (feature table: icon packs, labels, renames, hidden apps ✅ 6a; dock/drawer/folder styling 🚧 6b), `CONTRIBUTING.md` only if a convention changed.

- [ ] **Step 1: Back up** `launcher.db`, `-wal`, `-shm` and `files/datastore/settings.preferences_pb` (reuse the Task 6 backup if nothing was installed since). Screenshot every home page, the dock and the drawer.
- [ ] **Step 2: Build and install.** Run the build check, install, check `cmd role get-role-holders android.app.role.HOME` is still us, and that home, dock and drawer match the screenshots (the v3 → v4 migration on real data; defaults unchanged).
- [ ] **Step 3: Device checklist.** Check `isKeyguardShowing` first and ask the owner to unlock when needed. Use `adb shell input` / `uiautomator dump` where possible. **The owner does** the photo picker and anything needing judgement of how icons look.
  1. Settings → Icons lists the installed packs (the owner's packs, if any; otherwise the owner installs one free ADW/Nova pack from F-Droid, e.g. one of the "Arcticons" family). Applying one themes mapped apps; unthemed apps get the pack's back/mask or stay system icons. "System icons" restores everything.
  2. Shape: Circle/Square/Teardrop reshape adaptive system icons; legacy icons are unchanged. Size 50% and 150% scale home, dock, drawer, folder panel, folder previews and the drag image.
  3. *(Owner)* Edit an app from the drawer, home, dock and a folder: rename it (the new name shows everywhere, including search and the gesture app picker); set its icon from a pack drawable (suggested one first) and from an image; Reset returns to the pack/system icon.
  4. Labels: change home/drawer/folder/dock styles (show, size, colour, shadow, 2 lines); each area changes alone. Dock labels on: the dock grows and nothing overlaps the page dots.
  5. Hide an app from the drawer menu: it disappears from the drawer and search, its home icon still launches; Settings → Drawer → Hidden apps shows it and un-hides it.
  6. *(Owner)* Work profile: rename or hide the work copy of an app that is in both profiles; the personal one is unaffected and the work icon keeps its badge with a pack icon.
  7. Uninstall the selected icon pack (`adb uninstall`): icons fall back to system icons without a crash; reinstall it and pick it again. Uninstall a renamed test app: its row and image file are gone (`run-as … ls files/icons`).
  8. Icon drags still work everywhere (home, dock, drawer → home, folder → home); folder swipe-up and widget touch still work.
  9. Scroll the drawer quickly with a pack applied: no visible icon pop-in after the first pass; `adb shell am force-stop` and reopen: settings, names, icons and hidden apps persist.
- [ ] **Step 4: Commit.** `docs: milestone 6a status`, with any fixes committed separately as `fix:`.
- [ ] **Step 5: Whole-branch review** by one fresh reviewer, then fix the findings in one `fix: review findings — …` commit, and report. Save the new deferred minors to memory.
