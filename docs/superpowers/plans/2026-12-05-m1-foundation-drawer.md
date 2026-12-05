# Milestone 1 — Foundation, Home & App Drawer Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Produce an installable, open-source-ready launcher. It sets itself as the Android home app, shows an empty home screen over the wallpaper, and opens an app drawer on swipe up. The drawer lists every launchable app, filters it with instant search, launches apps, and offers a long-press menu (app info, uninstall, app shortcuts).

**Architecture:**
- Single `:app` module and a single `HomeActivity` (the HOME intent filter) hosting Compose.
- App data comes from `LauncherApps`, wrapped in a small `AppSource` interface so the logic is JVM-testable.
- A `AppRepository` exposes a `StateFlow<List<AppInfo>>`, refreshed by `LauncherApps.Callback`.
- Pure-Kotlin search ranking (`AppSearch`).
- A `DrawerViewModel` combines the app list and the query.
- Manual DI through a tiny `AppContainer` held by the `Application`.

**Tech Stack:**
- Kotlin 2.5.0, Android Gradle Plugin 9.5.3 (built-in Kotlin support), Gradle 9.9.3 wrapper.
- Jetpack Compose (BOM 2026.12.00, Material 3), lifecycle-viewmodel-compose, kotlinx-coroutines.
- JUnit 4 + kotlinx-coroutines-test + Turbine for JVM tests.
- If any pinned version pair is incompatible, use the newest stable combination that builds, and record it in `gradle/libs.versions.toml`.

**Spec:** `docs/superpowers/specs/2026-12-05-simple-launcher-design.md` (this plan covers the spec's milestone 1 and goal 5; later milestones get their own plans).

## Global Constraints

- applicationId and base package: `io.github.simplelauncher`. App name: "Simple Launcher".
- `minSdk 28`, `targetSdk 36`, `compileSdk 36`, JDK 17.
- License GPLv3.
- **No `INTERNET` permission. No analytics, crash-reporting, Google Play Services or Firebase dependencies.** CI must fail if `INTERNET` appears in the merged manifest.
- All user-visible strings go in `res/values/strings.xml` (none hard-coded in Kotlin).
- Single `:app` module and manual DI (no Hilt).
- Every task ends with `./gradlew assembleDebug testDebugUnitTest lintDebug` passing.

## Review Focus

1. **Accented or mixed-case queries:** "cafe" must find "Café", and "MAPS" must find "Maps". Pinned by tests in Task 2.
2. **One package with several launcher activities, or the same app in the personal and work profiles:** each must appear as a separate entry with a distinct key, never deduplicated by package name. Pinned by tests in Task 3.
3. **An app installed, uninstalled or updated while the drawer is open:** the list must update without reopening the drawer. Pinned by a Task 3 test using a fake source that emits a change.
4. **Pressing Enter in search with no results, or with an empty query:** nothing happens and there is no crash. Pinned by a Task 4 test.
5. **Pressing Home while the drawer is open, or rotating the device:** Home closes the drawer and clears the query; rotation keeps the drawer state; neither crashes. This is device-only, so it is verified in the Task 5 device checklist.

---

### Task 1: Project scaffold, open-source files, CI

**Files:**
- Create:
  - `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`.
  - Gradle wrapper: `gradlew`, `gradlew.bat`, `gradle/wrapper/*`.
  - `app/build.gradle.kts`, `app/proguard-rules.pro`.
  - `app/src/main/AndroidManifest.xml`.
  - `app/src/main/java/io/github/simplelauncher/LauncherApplication.kt`, `app/src/main/java/io/github/simplelauncher/home/HomeActivity.kt`.
  - `app/src/main/res/values/strings.xml`, `app/src/main/res/values/themes.xml`.
  - Adaptive launcher icon resources: a simple placeholder vector.
  - `LICENSE` (full GPLv3 text), `README.md`, `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md` (Contributor Covenant 2.1), `.gitignore` (Android standard plus `*.novabackup`, `local.properties`, `.idea/`, `.kotlin/`).
  - `.github/workflows/ci.yml`, `.github/ISSUE_TEMPLATE/bug_report.md`, `.github/ISSUE_TEMPLATE/feature_request.md`, `.github/PULL_REQUEST_TEMPLATE.md`.
  - `fastlane/metadata/android/en-US/title.txt`, `fastlane/metadata/android/en-US/short_description.txt`, `fastlane/metadata/android/en-US/full_description.txt`.
  - `scripts/check-no-internet.sh`.

**Interfaces:**
- Produces:
  - `HomeActivity`: a `ComponentActivity`. Declared with `launchMode="singleTask"`, `android:stateNotNeeded="true"`, `android:excludeFromRecents="true"`, `android:clearTaskOnLaunch="true"`, and an intent filter of `MAIN` + `HOME` + `DEFAULT` + `LAUNCHER`.
  - Theme `Theme.SimpleLauncher`: Material3 DayNight NoActionBar, `android:windowShowWallpaper=true`, transparent window background, edge-to-edge.
  - `LauncherApplication`: the `Application` subclass, registered in the manifest.

- [ ] **Step 1: Bootstrap the Gradle wrapper.** Gradle is not installed system-wide. Download the `gradle-9.9.3-bin.zip` distribution into the scratchpad, unzip it, and run `<scratch>/gradle-9.9.3/bin/gradle wrapper --gradle-version 9.9.3 --distribution-type bin` in the repo root. Commit only the wrapper files.
- [ ] **Step 2: Write the build files.**
  - Write the version catalog and the build files with the versions above.
  - Plugins: `com.android.application` and `org.jetbrains.kotlin.plugin.compose`. Do not add `kotlin-android`, because AGP 9 has built-in Kotlin.
  - Enable `buildFeatures { compose = true }` and `lint { warningsAsErrors = false; abortOnError = true }`.
  - Release builds use `isMinifyEnabled = true`.
  - Set `local.properties` `sdk.dir=/home/dcristob/Android/Sdk`, which is gitignored.
- [ ] **Step 3: Write the manifest.**
  - It declares `HomeActivity` as above and `LauncherApplication`.
  - The `<queries>` element contains an intent with action `MAIN` and category `LAUNCHER`, for package visibility. Do **not** use `QUERY_ALL_PACKAGES`.
  - Permission: `REQUEST_DELETE_PACKAGES`, which is needed by Task 5's uninstall action.
  - `HomeActivity` sets an empty Compose content for now.
- [ ] **Step 4: Write `scripts/check-no-internet.sh <merged-manifest-path>`.** It exits 1 if the file contains `android.permission.INTERNET`. Run it against `app/build/intermediates/merged_manifest/debug/*/AndroidManifest.xml`, adjusting the path to what AGP 9 produces.
  - Expected: exit 0.
- [ ] **Step 5: Write the open-source documents.**
  - `README.md`:
    - The one-paragraph "why", taken from spec §1 without naming the owner.
    - A feature list marked with milestone status.
    - A privacy section: "No internet permission, no ads, no tracking — ever."
    - Build instructions: `./gradlew assembleDebug`, and `adb install`.
    - The license.
  - `CONTRIBUTING.md`: how to build and test, the coding style (official Kotlin style), the "Nova-like behaviour is the default" principle, and the rule that no INTERNET permission or proprietary dependencies are accepted.
  - The fastlane texts: a title of "Simple Launcher", and a short description of 80 characters or fewer.
- [ ] **Step 6: Write the CI workflow.**
  - `ci.yml` runs on push and pull request, on ubuntu-latest with JDK 17 (temurin) and the Gradle setup action.
  - It runs `./gradlew assembleDebug testDebugUnitTest lintDebug` and then `scripts/check-no-internet.sh` against the merged manifest.
- [ ] **Step 7: Verify locally.** Run `./gradlew assembleDebug testDebugUnitTest lintDebug && scripts/check-no-internet.sh <merged manifest>`.
  - Expected: `BUILD SUCCESSFUL`, then exit 0.
- [ ] **Step 8: Commit.** Run `git add -A && git commit -m "chore: project scaffold, GPLv3, CI, open-source docs"`.

---

### Task 2: App search ranking

**Files:**
- Create: `app/src/main/java/io/github/simplelauncher/search/AppSearch.kt`
- Test: `app/src/test/java/io/github/simplelauncher/search/AppSearchTest.kt`

**Interfaces:**
- Consumes: `AppInfo`, defined in this task in `apps/AppInfo.kt` because search needs it. Task 3 adds the repository around it.
- Produces:
  - `data class AppKey(val packageName: String, val className: String, val userSerial: Long)`, with `fun flatten(): String = "$packageName/$className#$userSerial"` and `companion fun unflatten(s: String): AppKey?`.
  - `data class AppInfo(val key: AppKey, val label: String)`.
  - `object AppSearch { fun normalize(text: String): String; fun search(apps: List<AppInfo>, query: String): List<AppInfo>; fun sortAlphabetically(apps: List<AppInfo>): List<AppInfo> }`.

- [ ] **Step 1: Write the failing tests.**
  ```kotlin
  private fun app(label: String, pkg: String = label.lowercase(), user: Long = 0) =
      AppInfo(AppKey(pkg, "$pkg.Main", user), label)

  @Test fun normalize_stripsAccentsAndCase() { assertEquals("cafe", AppSearch.normalize("Café")) }
  @Test fun search_isAccentInsensitive() { assertEquals(listOf("Café"), AppSearch.search(listOf(app("Café"), app("Maps")), "cafe").map { it.label }) }
  @Test fun search_isCaseInsensitive() { assertEquals(listOf("Maps"), AppSearch.search(listOf(app("Maps"), app("Phone")), "MAPS").map { it.label }) }
  @Test fun search_rankOrder() {
      // label-prefix > word-prefix > substring > subsequence; ties alphabetical
      val apps = listOf(app("Google Maps"), app("Maps"), app("Amazon"), app("Mail Assistant"), app("Contacts"))
      assertEquals(listOf("Mail Assistant", "Maps", "Google Maps", "Amazon"), AppSearch.search(apps, "ma").map { it.label })
  }
  @Test fun search_subsequenceMatches() { assertEquals(listOf("WhatsApp"), AppSearch.search(listOf(app("WhatsApp"), app("Phone")), "wap").map { it.label }) }
  @Test fun search_blankQueryReturnsAllAlphabetical() { assertEquals(listOf("alpha", "Beta", "Zed"), AppSearch.search(listOf(app("Zed"), app("Beta"), app("alpha")), "  ").map { it.label }) }
  @Test fun search_noMatchReturnsEmpty() { assertTrue(AppSearch.search(listOf(app("Maps")), "xyz").isEmpty()) }
  @Test fun search_keepsSameLabelDifferentUsers() { assertEquals(2, AppSearch.search(listOf(app("Gmail", user = 0), app("Gmail", user = 10)), "gm").size) }
  @Test fun appKey_roundTrips() { val k = AppKey("a.b", "a.b.C", 10); assertEquals(k, AppKey.unflatten(k.flatten())) }
  @Test fun appKey_unflattenGarbageIsNull() { assertNull(AppKey.unflatten("nonsense")) }
  ```
- [ ] **Step 2: Run the tests to confirm they fail.** Run `./gradlew testDebugUnitTest --tests '*AppSearchTest*'`.
  - Expected: compilation failure (unresolved `AppSearch`).
- [ ] **Step 3: Implement `AppKey`, `AppInfo` and `AppSearch`.**
  - `normalize`: `java.text.Normalizer` NFD, then remove `\p{Mn}+`, then `lowercase(Locale.ROOT)` and trim.
  - Rank tiers:
    - 0: the normalized label starts with the query.
    - 1: any word, split on whitespace/punctuation, starts with the query.
    - 2: the label contains the query.
    - 3: the query characters appear in order (subsequence).
  - Within a tier, sort by `java.text.Collator.getInstance()` on the label, and then by `key.flatten()` so the order is stable.
- [ ] **Step 4: Run the tests to confirm they pass.** Same command.
  - Expected: PASS, 10 tests.
- [ ] **Step 5: Commit.** Run `git commit -am "feat: app search ranking"`, after `git add` of the new files.

---

### Task 3: App repository backed by LauncherApps

**Files:**
- Create:
  - `app/src/main/java/io/github/simplelauncher/apps/AppSource.kt`
  - `app/src/main/java/io/github/simplelauncher/apps/LauncherAppsSource.kt`
  - `app/src/main/java/io/github/simplelauncher/apps/AppRepository.kt`
  - `app/src/main/java/io/github/simplelauncher/AppContainer.kt`
- Modify: `LauncherApplication.kt`, which creates `AppContainer`.
- Test: `app/src/test/java/io/github/simplelauncher/apps/AppRepositoryTest.kt`

**Interfaces:**
- Consumes: `AppInfo` and `AppKey` (Task 2).
- Produces:
  - `interface AppSource { fun loadApps(): List<AppInfo>; fun changes(): Flow<String?> }`. `changes()` emits the changed package name (or null for a bulk change, such as a work profile becoming available) whenever a package is added, removed, changed, made available or made unavailable.
  - `class LauncherAppsSource(context: Context) : AppSource`. It uses `LauncherApps.getActivityList(null, user)` for every `UserManager.userProfiles`. `userSerial` comes from `UserManager.getSerialNumberForUser`. `changes()` is a `callbackFlow` registering a `LauncherApps.Callback`.
  - `class AppRepository(source: AppSource, scope: CoroutineScope, ioDispatcher: CoroutineDispatcher) { val apps: StateFlow<List<AppInfo>> }`. It loads on start and reloads on every `changes()` emission. The list is sorted with `AppSearch.sortAlphabetically`.
  - `class AppContainer(context: Context) { val appRepository: AppRepository; val launcherApps: LauncherApps }`, reachable as `(application as LauncherApplication).container`.

- [ ] **Step 1: Write the failing tests** with a `FakeAppSource` that has a `MutableSharedFlow<String?>` and a mutable list.
  ```kotlin
  @Test fun loadsInitialAppsSorted() = runTest {
      val src = FakeAppSource(mutableListOf(app("Zed"), app("Alpha")))
      val repo = AppRepository(src, backgroundScope, StandardTestDispatcher(testScheduler))
      repo.apps.test { skipEmpty(); assertEquals(listOf("Alpha", "Zed"), awaitItem().map { it.label }) }
  }
  @Test fun reloadsWhenSourceSignalsChange() = runTest { /* add "Maps" to src.list, src.emitChange(); next item contains "Maps" */ }
  @Test fun removedAppDisappears() = runTest { /* remove from list, emitChange; next item lacks it */ }
  @Test fun multipleActivitiesSamePackageAreDistinct() = runTest {
      // AppInfo(AppKey("com.x","com.x.A",0),"X Camera") and AppInfo(AppKey("com.x","com.x.B",0),"X Gallery") -> size 2
  }
  @Test fun sameAppInTwoProfilesIsDistinct() = runTest { /* same pkg/class, userSerial 0 and 10 -> size 2 */ }
  ```
  `skipEmpty()` is a helper that skips the initial `emptyList()` StateFlow value.
- [ ] **Step 2: Run the tests to confirm they fail.** Run `./gradlew testDebugUnitTest --tests '*AppRepositoryTest*'`.
  - Expected: compilation failure.
- [ ] **Step 3: Implement `AppSource`, `AppRepository`, `LauncherAppsSource`, `AppContainer`, and wire up `LauncherApplication`.**
  - The repository uses `merge(flowOf(null), source.changes()).map { withContext(io) { source.loadApps() } }.stateIn(scope, SharingStarted.Eagerly, emptyList())`, plus sorting.
- [ ] **Step 4: Run the tests to confirm they pass.**
  - Expected: PASS, 5 tests.
- [ ] **Step 5: Run the full check.** Run `./gradlew assembleDebug testDebugUnitTest lintDebug`.
  - Expected: `BUILD SUCCESSFUL`.
- [ ] **Step 6: Commit.** Use the message `feat: LauncherApps-backed app repository`.

---

### Task 4: Drawer state (ViewModel)

**Files:**
- Create: `app/src/main/java/io/github/simplelauncher/drawer/DrawerViewModel.kt`
- Test: `app/src/test/java/io/github/simplelauncher/drawer/DrawerViewModelTest.kt`

**Interfaces:**
- Consumes: `AppRepository.apps` (Task 3) and `AppSearch.search` (Task 2).
- Produces:
  - `class DrawerViewModel(apps: StateFlow<List<AppInfo>>) : ViewModel`, with these members:
    - `val query: StateFlow<String>`
    - `val results: StateFlow<List<AppInfo>>`
    - `fun onQueryChange(q: String)`
    - `fun clearQuery()`
    - `fun topResult(): AppInfo?`, which returns null when the query is blank or there are no results.
  - A `companion val Factory: ViewModelProvider.Factory` that reads from `AppContainer`.

- [ ] **Step 1: Write the failing tests.** Use `Dispatchers.setMain(StandardTestDispatcher())`.
  ```kotlin
  @Test fun emptyQueryShowsAllApps()          // results == all apps alphabetical
  @Test fun queryFiltersResults()             // onQueryChange("ma") -> only matching, ranked
  @Test fun resultsUpdateWhenAppsChange()     // apps MutableStateFlow gains "Maps" while query "ma" -> appears
  @Test fun topResultNullForBlankQuery()      // onQueryChange("  ") -> topResult() == null
  @Test fun topResultNullWhenNoMatches()      // onQueryChange("zzz") -> topResult() == null
  @Test fun topResultIsFirstRanked()          // onQueryChange("map") with Maps, Google Maps -> Maps
  @Test fun clearQueryRestoresAll()
  ```
- [ ] **Step 2: Run the tests to confirm they fail.** Run `./gradlew testDebugUnitTest --tests '*DrawerViewModelTest*'`.
  - Expected: compilation failure.
- [ ] **Step 3: Implement it.** `results = combine(apps, query) { a, q -> AppSearch.search(a, q) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())`.
- [ ] **Step 4: Run the tests to confirm they pass.**
  - Expected: PASS, 7 tests.
- [ ] **Step 5: Commit.** Use the message `feat: drawer view model with search`.

---

### Task 5: Home + drawer UI, icons, launching, long-press menu

**Files:**
- Create:
  - `app/src/main/java/io/github/simplelauncher/icons/IconCache.kt`
  - `app/src/main/java/io/github/simplelauncher/launch/AppActions.kt`
  - `app/src/main/java/io/github/simplelauncher/home/HomeScreen.kt`
  - `app/src/main/java/io/github/simplelauncher/drawer/DrawerScreen.kt`
  - `app/src/main/java/io/github/simplelauncher/drawer/AppGridItem.kt`
  - `app/src/main/java/io/github/simplelauncher/drawer/AppContextMenu.kt`
- Modify:
  - `HomeActivity.kt`
  - `AppContainer.kt`, which adds `iconCache` and `appActions`.
  - `strings.xml`

**Interfaces:**
- Consumes: `AppContainer`, `DrawerViewModel` (Task 4), `AppInfo` and `AppKey` (Task 2).
- Produces. Later milestones reuse these for home-grid icons and the long-press menu:
  - `class IconCache(context: Context, launcherApps: LauncherApps) { suspend fun get(key: AppKey): ImageBitmap }`
    - Backed by an `androidx.collection.LruCache` sized to 1/8 of the heap.
    - Resolves the icon with `LauncherActivityInfo.getBadgedIcon(0)`, rendered to a bitmap on `Dispatchers.Default`.
    - Exposes `fun invalidate(packageName: String)`.
  - `class AppActions(context: Context, launcherApps: LauncherApps)`, with these methods:
    - `fun launch(key: AppKey, sourceBounds: Rect?)`, via `LauncherApps.startMainActivity`.
    - `fun openAppInfo(key: AppKey)`, via `LauncherApps.startAppDetailsActivity`.
    - `fun uninstall(key: AppKey)`, via `Intent.ACTION_DELETE` with `package:` URI and `EXTRA_USER`.
    - `fun shortcuts(key: AppKey): List<ShortcutInfo>`. It returns an empty list when `!launcherApps.hasShortcutHostPermission()`, and queries `FLAG_MATCH_DYNAMIC | FLAG_MATCH_MANIFEST | FLAG_MATCH_PINNED`, capped to 5.
    - `fun startShortcut(s: ShortcutInfo)`.
    - Launch failures (`ActivityNotFoundException`, `SecurityException`) show a Toast `R.string.error_app_not_available`, and the action does not crash.
  - `@Composable fun HomeScreen(onOpenDrawer: () -> Unit)`
    - A full-screen transparent box over the wallpaper.
    - A vertical swipe-up past 1/6 of the screen height, or a fling up, calls `onOpenDrawer`.
    - A subtle hint label `R.string.home_swipe_hint` ("Swipe up for apps") is shown near the bottom, because the home grid arrives in milestone 2.
  - `@Composable fun DrawerScreen(viewModel: DrawerViewModel, onClose: () -> Unit)`
    - Uses an `AnimatedVisibility` slide-up.
    - Background: `MaterialTheme.colorScheme.surface` at 0.95 alpha.
    - A search `TextField` at the top, auto-focused with the keyboard shown when the drawer opens. The IME action is `Search`, and pressing it launches `topResult()` if non-null.
    - A `LazyVerticalGrid(GridCells.Fixed(5))` of `AppGridItem`: a 48dp icon plus a 1-line label, ellipsized.
    - Tapping an item launches it, then closes the drawer and clears the query.
    - Long-pressing an item shows `AppContextMenu`, a `DropdownMenu` with the app's shortcuts (icon + short label), then "App info" and "Uninstall".
    - Back press or a swipe down at the top of the list calls `onClose`.

- [ ] **Step 1: Implement `IconCache` and `AppActions`, and add them to `AppContainer`.** Collect `AppSource.changes()` in `AppContainer`'s scope: call `iconCache.invalidate(pkg)` for a non-null package name, and clear the whole cache on null.
- [ ] **Step 2: Implement `HomeScreen`, `DrawerScreen`, `AppGridItem` and `AppContextMenu` with the behaviour above.** All strings go in `strings.xml`.
- [ ] **Step 3: Wire up `HomeActivity`.**
  - `var drawerOpen by rememberSaveable { mutableStateOf(false) }`. Using `rememberSaveable` keeps the drawer state across rotation.
  - `onNewIntent` with the `HOME` category closes the drawer and calls `viewModel.clearQuery()`.
  - `BackHandler(enabled = drawerOpen)` closes the drawer.
  - Edge-to-edge layout with transparent system bars.
- [ ] **Step 4: Run the build check.** Run `./gradlew assembleDebug testDebugUnitTest lintDebug && scripts/check-no-internet.sh <merged manifest>`.
  - Expected: `BUILD SUCCESSFUL` and exit 0.
- [ ] **Step 5: Install on the Pixel.**
  - Run `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
  - Then run `adb shell cmd package set-home-activity io.github.simplelauncher/.home.HomeActivity`.
  - Expected: `Success` for both.
  - If no device is connected, stop and ask the owner to connect the Pixel with USB debugging enabled.
- [ ] **Step 6: Run the device checklist.** The owner or the executor runs it on the Pixel, and every item must hold.
  - Pressing Home shows the wallpaper and the hint.
  - Swiping up opens the drawer, with the keyboard up and every app listed, including work-profile apps (badged) if a work profile exists.
  - Typing "cafe" or "MAPS" behaves as in the Review Focus.
  - Enter launches the top result, and Enter with no results does nothing.
  - Long-pressing an app (for example Chrome) shows its shortcuts, App info and Uninstall, and each of them works.
  - Installing or uninstalling an app with `adb` while the drawer is open updates the list.
  - Pressing Home while the drawer is open closes it, and reopening shows an empty query.
  - Rotating the device with the drawer open keeps it open, with no crash.
  - Back closes the drawer.
  - Scrolling about 150 apps has no visible jank.
- [ ] **Step 7: Commit.** Use the message `feat: home screen and app drawer UI with launch and long-press menu`.
