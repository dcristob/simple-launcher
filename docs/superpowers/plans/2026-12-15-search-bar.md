# Home Search Bar, Engines and Contacts Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** An optional search bar below or above the dock that opens the drawer's search. The drawer
search gains contact results (opt-in) and one row per user-managed search engine. A mic button
fills the query by voice.

**Architecture:**
- Pure engine model and settings codec, kept in DataStore next to `AppearanceCodec` and covered by
  `SettingsCodec.canonical`, so backup carries them.
- Android-facing pieces sit behind small interfaces, so `DrawerViewModel` stays JVM-testable:
  - `EngineLauncher` resolves and opens engines.
  - `ContactsSource` queries contacts.
- The bar is a plain composable in `HomeScreen`'s column, with no Room change. It calls the existing
  `openDrawer(focusSearch = true)` path.

**Tech Stack:** Kotlin, Jetpack Compose, DataStore Preferences, `RecognizerIntent`,
`ContactsContract`, JUnit/Robolectric (`./gradlew :app:testDebugUnitTest`).

**Spec:** `docs/superpowers/specs/2026-12-15-search-bar-design.md`

## Global Constraints

- No `INTERNET` permission, ever. Only `READ_CONTACTS` and `<queries>` entries are added to the manifest.
- No Room migration. Everything new is in the settings DataStore.
- Stored keys, never renamed:
  - `search.bar` (String: `OFF` | `BELOW_DOCK` | `ABOVE_DOCK`)
  - `search.contacts` (Boolean)
  - `search.engines.count` (Int)
  - `search.engine.<i>.name`, `search.engine.<i>.kind` (`LINK` | `APP_SEARCH`),
    `search.engine.<i>.template`, `search.engine.<i>.package`
- A default value is stored as no key: bar `OFF`, contacts `false`, engines = `SearchEngines.DEFAULTS`
  means no `search.engine*` keys. An empty list is stored as count `0`.
- Limits:
  - at most 20 engines
  - name 1–40 characters after trimming
  - template ≤ 1 000 characters and containing `%s`
  - every stored string ≤ 1 024 (`BackupJson.MAX_STRING`)
- LINK schemes allowed: `http`, `https`, `market`, `geo`, case-insensitive. Anything else is refused.
- Contacts in results: up to 5, only when `search.contacts` is on and `READ_CONTACTS` is granted.
- App cap while contacts or engines follow: `2 × drawer columns` in grid layout, `6` in list layout.
- New user-visible strings go in `res/values/strings.xml` only.
- Every task ends with `./gradlew :app:testDebugUnitTest` green. The last task also runs
  `./gradlew assembleDebug testDebugUnitTest lintDebug` and `scripts/check-no-internet.sh`.

## Review Focus

1. **Queries with URL-hostile text** (`&`, `#`, `%`, `+`, spaces, `ñ`, or a literal `%s`) must reach
   the engine as typed, encoded once, with every `%s` in the template filled. Tests in Task 1.
2. **An engine whose app was uninstalled while the drawer is open** must drop out of the rows.
   Enter must fall through to the next openable engine, and opening must never crash. Tests in Task 5
   and Task 3.
3. **Contacts permission revoked after enabling**: no results, no crash (`SecurityException`
   caught). Test in Task 4.
4. **Restored or hand-edited settings with bad engine data** (count 50, a missing index, a
   `javascript:` template, a wrong key type) must give a usable list, or DAMAGED only for wrong
   types, as other settings do. Never a launcher crash at start. Tests in Task 2.
5. **Typing fast with slow contact lookups**: results for an older query must never replace newer
   ones. Test in Task 5.

---

### Task 1: Engine model, validation and query expansion

**Files:**
- Create: `app/src/main/java/io/github/simplelauncher/search/SearchEngine.kt`
- Test: `app/src/test/java/io/github/simplelauncher/search/SearchEngineTest.kt`

**Interfaces:**
- Produces:
  - `enum class EngineKind { LINK, APP_SEARCH }`
  - `data class SearchEngine(val name: String, val kind: EngineKind, val template: String? = null, val packageName: String? = null)`
  - `enum class EngineProblem { NAME, TEMPLATE_MISSING_QUERY, TEMPLATE_TOO_LONG, SCHEME, PACKAGE }`
  - `fun SearchEngine.problem(): EngineProblem?`: null when valid. LINK needs a template, and
    `packageName` is optional. APP_SEARCH needs `packageName` non-blank and ignores `template`.
  - `object SearchEngines`:
    - `const val MAX_ENGINES = 20`, `MAX_NAME = 40`, `MAX_TEMPLATE = 1000`
    - `val ALLOWED_SCHEMES = setOf("http", "https", "market", "geo")`
    - `val GOOGLE`, `DUCKDUCKGO`, `PLAY_STORE`, `F_DROID: SearchEngine`
    - `val DEFAULTS: List<SearchEngine>` (those four, in that order)
    - `fun expand(template: String, query: String): String`
    - `fun encode(query: String): String`
- Built-in values, verbatim:
  - Google `https://www.google.com/search?q=%s`
  - DuckDuckGo `https://duckduckgo.com/?q=%s`
  - Play Store `market://search?q=%s&c=apps`, package `com.android.vending`
  - F-Droid `https://search.f-droid.org/?q=%s`

- [ ] **Step 1: Write the failing tests** (plain JUnit, no Robolectric)

```kotlin
@Test fun encodesOnceAsPercentTwenty() {
    assertEquals("a%20b%26c%23d%25e%2Bf", SearchEngines.encode("a b&c#d%e+f"))
    assertEquals("%C3%B1and%C3%BA", SearchEngines.encode("ñandú"))
}
@Test fun expandFillsEveryPlaceholder() {
    assertEquals("https://x/?q=a%20b&r=a%20b", SearchEngines.expand("https://x/?q=%s&r=%s", "a b"))
}
@Test fun literalPercentSInQueryIsNotReexpanded() {
    assertEquals("https://x/?q=%25s", SearchEngines.expand("https://x/?q=%s", "%s"))
}
@Test fun builtInsAreValid() = SearchEngines.DEFAULTS.forEach { assertNull(it.name, it.problem()) }
@Test fun refusedSchemes() {
    for (t in listOf("javascript:%s", "intent://%s#Intent;end", "file:///%s", "content://x/%s", "%s"))
        assertEquals(t, EngineProblem.SCHEME, SearchEngine("x", EngineKind.LINK, t).problem())
    assertNull(SearchEngine("x", EngineKind.LINK, "HTTPS://x/?q=%s").problem())
    assertNull(SearchEngine("x", EngineKind.LINK, "geo:0,0?q=%s").problem())
}
@Test fun otherProblems() {
    assertEquals(EngineProblem.NAME, SearchEngine("  ", EngineKind.LINK, "https://x/%s").problem())
    assertEquals(EngineProblem.NAME, SearchEngine("n".repeat(41), EngineKind.LINK, "https://x/%s").problem())
    assertEquals(EngineProblem.TEMPLATE_MISSING_QUERY, SearchEngine("x", EngineKind.LINK, "https://x/").problem())
    assertEquals(EngineProblem.TEMPLATE_TOO_LONG, SearchEngine("x", EngineKind.LINK, "https://x/%s" + "a".repeat(1000)).problem())
    assertEquals(EngineProblem.PACKAGE, SearchEngine("x", EngineKind.APP_SEARCH).problem())
    assertNull(SearchEngine("YouTube", EngineKind.APP_SEARCH, packageName = "com.google.android.youtube").problem())
}
```

- [ ] **Step 2: Run them to verify they fail**

  Run: `./gradlew :app:testDebugUnitTest --tests '*.search.SearchEngineTest'`

  Expected: compilation failure, because `SearchEngine` is not defined.
- [ ] **Step 3: Implement `SearchEngine.kt`**
  - `encode`: `URLEncoder.encode(q, UTF_8).replace("+", "%20")`. That keeps it JVM-only, with no
    `android.net.Uri`.
  - `expand` splits the template on `%s` and joins the parts with the encoded query, so a `%s`
    inside the query is never re-expanded.
  - The scheme is the text before the first `:`, lowercased. A template with no `:` before its
    first `%s` is a SCHEME problem.
  - Check order: NAME, then PACKAGE (APP_SEARCH) or SCHEME → TEMPLATE_MISSING_QUERY →
    TEMPLATE_TOO_LONG (LINK).
- [ ] **Step 4: Run the tests to verify they pass** (same command; expected: PASS)
- [ ] **Step 5: Commit** with message `feat: search engine model and query expansion`

### Task 2: Search settings codec, repository and backup canonical form

**Files:**
- Create: `app/src/main/java/io/github/simplelauncher/settings/SearchSettings.kt`
- Modify: `app/src/main/java/io/github/simplelauncher/settings/SettingsRepository.kt` (new flow and update function)
- Modify: `app/src/main/java/io/github/simplelauncher/settings/SettingsCodec.kt` (`canonical` also runs `SearchCodec`)
- Modify: `app/src/main/java/io/github/simplelauncher/AppContainer.kt` (expose the state flow)
- Test: `app/src/test/java/io/github/simplelauncher/settings/SearchCodecTest.kt`
- Test: add cases to `app/src/test/java/io/github/simplelauncher/settings/SettingsCodecTest.kt`

**Interfaces:**
- Consumes: Task 1's `SearchEngine`, `SearchEngines.DEFAULTS`, `problem()`
- Produces:
  - `enum class SearchBarPosition { OFF, BELOW_DOCK, ABOVE_DOCK }`
  - `data class SearchSettings(val bar: SearchBarPosition = SearchBarPosition.OFF, val contacts: Boolean = false, val engines: List<SearchEngine> = SearchEngines.DEFAULTS)`
  - `object SearchCodec`:
    - `fun read(prefs: Preferences): SearchSettings`
    - `fun write(prefs: MutablePreferences, s: SearchSettings)`
  - `SettingsRepository.search: Flow<SearchSettings>`, distinct until changed
  - `suspend fun SettingsRepository.updateSearch(change: (SearchSettings) -> SearchSettings): Boolean`
  - `AppContainer.search: StateFlow<SearchSettings>`, initial value `SearchSettings()`

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun defaultsStoreNothing() {
    val p = mutablePreferencesOf()
    SearchCodec.write(p, SearchSettings())
    assertTrue(p.asMap().isEmpty())
    assertEquals(SearchSettings(), SearchCodec.read(p))
}
@Test fun roundTrip() {
    val s = SearchSettings(SearchBarPosition.BELOW_DOCK, true, listOf(SearchEngines.DUCKDUCKGO, SearchEngine("YT", EngineKind.APP_SEARCH, packageName = "com.google.android.youtube")))
    val p = mutablePreferencesOf(); SearchCodec.write(p, s)
    assertEquals(s, SearchCodec.read(p))
}
@Test fun emptyListIsCountZero() {
    val p = mutablePreferencesOf(); SearchCodec.write(p, SearchSettings(engines = emptyList()))
    assertEquals(0, p[intPreferencesKey("search.engines.count")])
    assertEquals(emptyList<SearchEngine>(), SearchCodec.read(p).engines)
}
@Test fun shrinkingRemovesStaleIndexedKeys() {
    val p = mutablePreferencesOf()
    SearchCodec.write(p, SearchSettings(engines = List(5) { SearchEngines.GOOGLE.copy(name = "G$it") }))
    SearchCodec.write(p, SearchSettings(engines = listOf(SearchEngines.GOOGLE.copy(name = "only"))))
    assertTrue(p.asMap().keys.none { it.name.startsWith("search.engine.1.") })
}
@Test fun badStoredEnginesDropped() {
    val p = mutablePreferencesOf(
        intPreferencesKey("search.engines.count") to 50,
        stringPreferencesKey("search.engine.0.name") to "Bad", stringPreferencesKey("search.engine.0.kind") to "LINK",
        stringPreferencesKey("search.engine.0.template") to "javascript:%s",
        // index 1 missing entirely
        stringPreferencesKey("search.engine.2.name") to "Ok", stringPreferencesKey("search.engine.2.kind") to "LINK",
        stringPreferencesKey("search.engine.2.template") to "https://x/?q=%s",
        stringPreferencesKey("search.engine.3.name") to "K", stringPreferencesKey("search.engine.3.kind") to "NOPE",
    )
    assertEquals(listOf(SearchEngine("Ok", EngineKind.LINK, "https://x/?q=%s")), SearchCodec.read(p).engines)
}
@Test fun unknownBarIsOff() =
    assertEquals(SearchBarPosition.OFF, SearchCodec.read(mutablePreferencesOf(stringPreferencesKey("search.bar") to "TOP")).bar)
```

  Rules for reading engines:
  - The count is clamped to `0..20`, and only indices `0 until count` are read.
  - An index with a missing name or kind, an unknown kind, or `problem() != null` is skipped.
  - The list is truncated to 20.

  Add to `SettingsCodecTest`:

```kotlin
@Test fun canonicalKeepsSearchKeys() {
    val out = SettingsCodec.canonical(mapOf("search.bar" to "BELOW_DOCK", "search.contacts" to true, "search.engines.count" to 1,
        "search.engine.0.name" to "DDG", "search.engine.0.kind" to "LINK", "search.engine.0.template" to "https://duckduckgo.com/?q=%s"))
    assertEquals("BELOW_DOCK", out["search.bar"]); assertEquals(true, out["search.contacts"]); assertEquals(1, out["search.engines.count"])
}
@Test fun canonicalSearchWrongTypeIsDamaged() = damaged(mapOf("search.engines.count" to "three"))
```

- [ ] **Step 2: Run them to verify they fail**

  Run: `./gradlew :app:testDebugUnitTest --tests '*.settings.SearchCodecTest' --tests '*.settings.SettingsCodecTest'`

  Expected: compilation failure.
- [ ] **Step 3: Implement**
  - `SearchCodec`, mirroring `AppearanceCodec`'s style (`put` with default removal).
  - Before writing engines, it removes every key whose name starts with `search.engine`. If
    `engines == DEFAULTS`, it writes none.
  - `canonical` adds `SearchCodec.write(out, SearchCodec.read(input))` inside the existing
    `ClassCastException` guard.
  - `SettingsRepository.search` uses `prefs.map(SearchCodec::read)`.
  - `updateSearch` uses `write { SearchCodec.write(it, change(SearchCodec.read(it))) }`.
- [ ] **Step 4: Run the tests to verify they pass** (same command, then the full `:app:testDebugUnitTest`)
- [ ] **Step 5: Commit** with message `feat: search settings stored and kept by backups`

### Task 3: Opening engines

**Files:**
- Create: `app/src/main/java/io/github/simplelauncher/search/EngineLauncher.kt`
- Modify: `app/src/main/AndroidManifest.xml`. Add `<queries>` entries:
  - `<intent><action android:name="android.speech.action.RECOGNIZE_SPEECH"/></intent>`
  - `<intent><action android:name="android.intent.action.SEARCH"/></intent>`
  - VIEW with `<data android:scheme="market"/>`
  - VIEW with `<data android:scheme="geo"/>`
- Modify: `app/src/main/java/io/github/simplelauncher/AppContainer.kt` (`val engineLauncher = AndroidEngineLauncher(context)`)
- Test: `app/src/test/java/io/github/simplelauncher/search/EngineLauncherTest.kt` (Robolectric, `@RunWith(AndroidJUnit4::class)`)

**Interfaces:**
- Consumes: Task 1
- Produces:
  - `interface EngineLauncher { fun canOpen(e: SearchEngine): Boolean; fun open(e: SearchEngine, query: String): Boolean }`
    - `open` returns false after showing the toast `R.string.search_engine_failed` when the start
      throws `ActivityNotFoundException` or `SecurityException`.
  - `class AndroidEngineLauncher(context: Context) : EngineLauncher`
  - `fun AndroidEngineLauncher.intentFor(e: SearchEngine, query: String): Intent`
    - LINK: `ACTION_VIEW`, data = `expand(template, query)`, `setPackage(packageName)` when non-null.
    - APP_SEARCH: `ACTION_SEARCH`, `putExtra(SearchManager.QUERY, query)`, `setPackage(packageName)`.
    - Both add `FLAG_ACTIVITY_NEW_TASK`.
  - `canOpen`: `problem() == null` and `packageManager.resolveActivity(intentFor(e, "q"), 0) != null`.
  - `fun linkHandlers(template: String): List<String>`, the packages that resolve
    `intentFor(LINK, "q")` with `MATCH_ALL`. Used by Task 8's picker.
  - `fun searchApps(): List<String>`, the packages with an activity for `ACTION_SEARCH`.
    Used by Task 8.

- [ ] **Step 1: Write the failing tests**
  - `linkIntentHasExpandedDataAndPackage`: the DDG engine with package `com.vivaldi.browser` and
    query `"a b"` gives action VIEW, data `https://duckduckgo.com/?q=a%20b`, package
    `com.vivaldi.browser`.
  - `appSearchIntentCarriesQuery`: action `ACTION_SEARCH`, extra `SearchManager.QUERY == "ñ & x"`,
    package set.
  - `canOpenFollowsResolution`: false before, and true after, registering a matching activity
    through `shadowOf(packageManager).addActivityIfNotPresent` plus `addIntentFilterForActivity`.
    False for an invalid engine even when something resolves.
  - `openFailureReturnsFalse`: with nothing registered, `open` returns false and does not throw.
    `ShadowToast.getTextOfLatestToast()` equals the failure string.
- [ ] **Step 2: Run them to verify they fail** (`--tests '*.search.EngineLauncherTest'`)
- [ ] **Step 3: Implement** the code, the manifest entries and the string
  `search_engine_failed` = "Couldn't open %1$s".
- [ ] **Step 4: Run the tests to verify they pass**
- [ ] **Step 5: Commit** with message `feat: open search engines by link or in-app search`

### Task 4: Contacts source

**Files:**
- Create: `app/src/main/java/io/github/simplelauncher/search/Contacts.kt`
- Modify: `app/src/main/AndroidManifest.xml` (`<uses-permission android:name="android.permission.READ_CONTACTS" />`)
- Modify: `AppContainer.kt` (`val contacts: ContactsSource = AndroidContacts(context)`)
- Test: `app/src/test/java/io/github/simplelauncher/search/ContactsTest.kt` (Robolectric)

**Interfaces:**
- Produces:
  - `data class ContactHit(val lookupUri: String, val name: String, val photoUri: String?, val number: String?)`
  - `interface ContactsSource`, with:
    - `fun permitted(): Boolean`
    - `suspend fun search(query: String, limit: Int = 5): List<ContactHit>`
  - `class AndroidContacts(context: Context) : ContactsSource`. `search`:
    - returns `emptyList()` without querying when it isn't `permitted()` or the query is blank
    - runs on `Dispatchers.IO`, with `Contacts.CONTENT_FILTER_URI` + `Uri.encode(query)`
    - projection: `LOOKUP_KEY`, `_ID`, `DISPLAY_NAME_PRIMARY`, `PHOTO_THUMBNAIL_URI`,
      `HAS_PHONE_NUMBER`
    - sorted by `DISPLAY_NAME_PRIMARY`, limited to `limit`
    - fetches the primary number (`Phone.IS_SUPER_PRIMARY` first, else the first) only for rows
      with `HAS_PHONE_NUMBER = 1`
    - catches `SecurityException` and returns empty
  - `fun contactViewIntent(hit: ContactHit): Intent`: `ACTION_VIEW` on `lookupUri`, new task.
  - `fun dialIntent(number: String): Intent`: `ACTION_DIAL` `tel:` + number, new task.
- [ ] **Step 1: Write the failing tests**
  - `noPermissionNoQuery`: the permission is not granted. Register a `ContentProvider` for
    authority `com.android.contacts` (Robolectric `buildContentProvider`) that counts `query`
    calls. `search("an")` returns empty and makes 0 calls.
  - `securityExceptionGivesEmpty`: the permission is granted (`shadowOf(application).grantPermissions`)
    and the provider throws `SecurityException`. Expect an empty result.
  - `blankQueryEmpty`: `search("  ")` returns empty with 0 calls.
  - `dialIntentHasTelUri`: `dialIntent("+34 600")` has action `ACTION_DIAL`, data scheme `tel`
    and `schemeSpecificPart == "+34 600"`, built with `Uri.fromParts("tel", n, null)`.
- [ ] **Step 2: Run them to verify they fail**
- [ ] **Step 3: Implement**
- [ ] **Step 4: Run the tests to verify they pass**
- [ ] **Step 5: Commit** with message `feat: contacts lookup for search, gated on permission`

### Task 5: Drawer view model: engines, contacts, Enter rule, app cap

**Files:**
- Modify: `app/src/main/java/io/github/simplelauncher/drawer/DrawerViewModel.kt`
- Create: `app/src/main/java/io/github/simplelauncher/search/SearchRules.kt` (pure helpers)
- Test: `app/src/test/java/io/github/simplelauncher/drawer/DrawerViewModelTest.kt` (new cases)
- Test: `app/src/test/java/io/github/simplelauncher/search/SearchRulesTest.kt`

**Interfaces:**
- Consumes: Task 2's `SearchSettings`, Task 3's `EngineLauncher.canOpen`, and Task 4's
  `ContactsSource`, `ContactHit`.
- Produces:
  - `sealed interface EnterAction { data class Launch(val app: AppInfo) : EnterAction; data class Search(val engine: SearchEngine) : EnterAction }`
  - `fun enterAction(query: String, apps: List<AppInfo>, engines: List<SearchEngine>): EnterAction?`
    - a blank query gives null
    - otherwise the first app, then the first engine (`engines` are already filtered to openable)
  - `fun shownAppCount(total: Int, cap: Int, expanded: Boolean, followers: Boolean): Int`
    - when `!followers || expanded` it is `total`, otherwise `min(total, cap)`
  - New `DrawerViewModel` constructor parameters, all with defaults so existing tests compile:
    - `search: Flow<SearchSettings> = flowOf(SearchSettings())`
    - `canOpen: (SearchEngine) -> Boolean = { true }`
    - `contacts: ContactsSource? = null`
  - New members:
    - `val engineRows: StateFlow<List<SearchEngine>>`: empty for a blank query, otherwise the openable
      engines in order. Recomputed when `source` (apps) changes too, so an uninstall drops a row.
    - `val contactHits: StateFlow<List<ContactHit>>`: empty unless `settings.contacts`,
      `contacts?.permitted()` and a non-blank query. Built with `mapLatest` (newer queries cancel older
      ones) and a 150 ms debounce.
    - `val appsExpanded: StateFlow<Boolean>`: reset to false on every query change.
      `fun expandApps()` sets it.
    - `fun enter(): EnterAction?`, which replaces `topResult()`. Remove `topResult()` and update its
      tests to `enter()`.
  - `Factory` passes `app.container.settings.search`, `app.container.engineLauncher::canOpen`
    and `app.container.contacts`.

- [ ] **Step 1: Write the failing tests**
  - In `SearchRulesTest`:
    - `enterPrefersApp`
    - `enterFallsToFirstEngine` (no app matched)
    - `enterNullWhenNothing`
    - `enterNullForBlank`
    - `shownAppCount`: `(10, 6, false, true) == 6`, `(10, 6, true, true) == 10`,
      `(10, 6, false, false) == 10`, `(3, 6, false, true) == 3`
  - In `DrawerViewModelTest`, using a `FakeContacts(delayMs, results)` and a mutable
    `openable: MutableSet<String>` of engine names:
    - `engineRowsEmptyForBlankQuery`
    - `engineRowsSkipUnopenable`: only engines whose names are in `openable` appear.
    - `uninstalledEngineDropsAfterAppsChange`: remove a name from `openable`, emit a new apps list,
      and the row goes. `enter()` for a no-app query then gives the next engine.
    - `contactsOnlyWhenEnabledAndPermitted`: off gives empty; on without permission gives empty; on
      with permission gives the hits.
    - `staleContactsNeverWin`: query "a" (slow, 500 ms), then "an" (fast). After `advanceUntilIdle`
      the hits are those of "an".
    - `expandResetsOnQueryChange`
- [ ] **Step 2: Run them to verify they fail** (`--tests '*.drawer.DrawerViewModelTest' --tests '*.search.SearchRulesTest'`)
- [ ] **Step 3: Implement**
- [ ] **Step 4: Run the tests to verify they pass** (and the full suite)
- [ ] **Step 5: Commit** with message `feat: drawer search offers contacts and engines`

### Task 6: Drawer search results UI

**Files:**
- Create: `app/src/main/java/io/github/simplelauncher/drawer/SearchResultRows.kt` (`ContactRow`, `EngineRow`, `ShowAllAppsRow`)
- Modify: `app/src/main/java/io/github/simplelauncher/drawer/DrawerScreen.kt`
- Test: `app/src/test/java/io/github/simplelauncher/drawer/DrawerSearchUiTest.kt` (Robolectric Compose)

**Interfaces:**
- Consumes: Task 5's `engineRows`, `contactHits`, `appsExpanded`, `expandApps()`, `enter()`,
  `shownAppCount`. Task 3's `engineLauncher.open`. Task 4's `contactViewIntent` and `dialIntent`.
- Produces: test tags `ENGINE_ROW_TAG = "engine_row"`, `CONTACT_ROW_TAG = "contact_row"` and
  `SHOW_ALL_APPS_TAG = "show_all_apps"`.

What changes:
- With a non-blank query, the grid shows the first `shownAppCount(results.size, cap, expanded,
  followers = engineRows or contactHits non-empty)` apps.
  - `cap` is `2 × style.columns` in grid layout and `6` in list layout.
  - Then comes `ShowAllAppsRow` ("Show all %1$d apps"), only when apps were cut.
  - Then the contact rows and the engine rows, each spanning the full line (`GridItemSpan(maxLineSpan)`).
- Engine row: the icon of the target package via `packageManager.getApplicationIcon`, else
  `Icons.Outlined.Public`; the text is "‹name› · ‹query›". Tapping calls `engineLauncher.open`
  and then `closeOnLaunch()` only if it returned true.
- Contact row: the photo when there is one, else the initial in a circle, plus the name. Tapping
  starts `contactViewIntent`. A trailing `Icons.Outlined.Call` button, only when `number != null`,
  starts `dialIntent`. Both close like a launch.
- `onSearch` uses `viewModel.enter()`. `Launch` does what it does today. `Search` opens the engine
  and closes on success.

- [ ] **Step 1: Write the failing tests**
  - Compose tests with a `DrawerViewModel` built from fakes:
    - `blankQueryHasNoEngineRows`
    - `queryShowsOneRowPerEngine` (2 engines → 2 nodes tagged `engine_row`)
    - `appsCappedWithShowAll`: 12 matching apps, 5 columns and engines present → 10 app nodes, plus
      `show_all_apps`. Clicking it shows 12.
    - `noCapWithoutFollowers`: engines empty, contacts off → 12 apps and no `show_all_apps`.
- [ ] **Step 2: Run them to verify they fail**
- [ ] **Step 3: Implement**, with the strings `search_show_all_apps`, `search_engine_row`
  ("%1$s · %2$s") and `search_call_contact` ("Call %1$s").
- [ ] **Step 4: Run the tests to verify they pass**
- [ ] **Step 5: Commit** with message `feat: contact and engine rows in drawer search`

### Task 7: The search bar on home, with voice

**Files:**
- Create: `app/src/main/java/io/github/simplelauncher/home/SearchBar.kt`
- Modify: `app/src/main/java/io/github/simplelauncher/home/HomeScreen.kt` (placement)
- Modify: `app/src/main/java/io/github/simplelauncher/home/HomeActivity.kt` (tap, mic, long press)
- Test: `app/src/test/java/io/github/simplelauncher/home/SearchBarTest.kt` (Robolectric Compose)

**Interfaces:**
- Consumes: Task 2's `AppContainer.search` and `SearchBarPosition`.
- Produces:
  - `@Composable fun SearchBar(micAvailable: Boolean, onTap: () -> Unit, onMic: () -> Unit, onLongPress: (Offset) -> Unit, modifier: Modifier = Modifier)`.
    The `Offset` is in window coordinates, as `HomeTouch.LongPress.at` is.
  - `SEARCH_BAR_TAG = "search_bar"` and `SEARCH_MIC_TAG = "search_mic"`
  - New `HomeScreen` parameters:
    - `searchBar: SearchBarPosition = SearchBarPosition.OFF`
    - `micAvailable: Boolean = false`
    - `onSearchTap: () -> Unit = {}`
    - `onSearchMic: () -> Unit = {}`
    - `onSearchLongPress: (Offset) -> Unit = {}`

What changes:
- In `HomeScreen`'s column, `ABOVE_DOCK` puts the bar between `PageIndicator` and `Dock`, and
  `BELOW_DOCK` puts it after `Dock`. `OFF` composes nothing, not even a spacer.
- The bar:
  - a pill (`RoundedCornerShape(50)`), 48 dp high, with horizontal padding equal to
    `dock.paddingDp` and 4 dp vertical padding
  - background `MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)`
  - a leading search icon, the hint `search_bar_hint` ("Search"), and a trailing mic `IconButton`
    when `micAvailable`
  - `combinedClickable(onClick = onTap, onLongClick = …)`, so the home gesture detector never sees
    its taps
- `HomeActivity`:
  - `micAvailable = packageManager.resolveActivity(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH), 0) != null`,
    computed once per `onResume`.
  - Tap calls `openDrawer(true)`. Long press does the haptic and sets `homeMenu = offset`, as an
    empty-space long press does.
  - Mic: a `rememberLauncherForActivityResult(StartActivityForResult)` with `ACTION_RECOGNIZE_SPEECH`
    and `EXTRA_LANGUAGE_MODEL_FREE_FORM`. On `RESULT_OK` with a non-blank first
    `EXTRA_RESULTS`, it calls `drawerViewModel.onQueryChange(text)` and then `openDrawer(true)`.
    Otherwise nothing happens. `ActivityNotFoundException` is caught with a toast.
- The bar is not passed into drag-and-drop zones. While `drag.isDragging` it stays drawn and
  ignores touches (`enabled = !drag.isDragging`).

- [ ] **Step 1: Write the failing tests**
  - `offComposesNoBar`: no node tagged `search_bar`.
  - `belowDockIsUnderDock`: the bar's top ≥ the dock's bottom. Give the dock row a test tag
    `DOCK_TAG` if it has none.
  - `aboveDockIsOverDock`
  - `micHiddenWhenUnavailable`
  - `tapCallsOnTap`
- [ ] **Step 2: Run them to verify they fail**
- [ ] **Step 3: Implement**
- [ ] **Step 4: Run the tests to verify they pass**
- [ ] **Step 5: Commit** with message `feat: home search bar with voice typing`

### Task 8: Search settings screen

**Files:**
- Create: `app/src/main/java/io/github/simplelauncher/settings/SearchSettingsScreen.kt`
- Create: `app/src/main/java/io/github/simplelauncher/settings/EngineEditDialog.kt`
- Create: `app/src/main/java/io/github/simplelauncher/search/EngineListOps.kt`
- Modify: `SettingsScreen.kt` (`SettingsSection.SEARCH`, placed after `DRAWER`, with title and summary strings)
- Modify: `SettingsActivity.kt` (`Screen.SEARCH`, wiring and the permission launcher)
- Test: `app/src/test/java/io/github/simplelauncher/search/EngineListOpsTest.kt`

**Interfaces:**
- Consumes:
  - Task 1's `problem()`, `DEFAULTS` and the built-ins
  - Task 2's `updateSearch`
  - Task 3's `linkHandlers`, `searchApps` and `canOpen`
  - Task 4's `permitted()`
- Produces, in `object EngineListOps`:
  - `fun moveUp(list: List<SearchEngine>, index: Int): List<SearchEngine>`
  - `fun moveDown(list: List<SearchEngine>, index: Int): List<SearchEngine>`
  - `fun remove(list: List<SearchEngine>, index: Int): List<SearchEngine>`
  - `fun upsert(list: List<SearchEngine>, index: Int?, e: SearchEngine): List<SearchEngine>?`
    - null when `index == null` and the list already has 20 engines
    - null when `e.problem() != null`
  - Out-of-range indices return the list unchanged.

Screen content, top to bottom:
1. `ChoiceRow` "Search bar": Off / Below dock / Above dock.
2. "Show contacts in search", a switch.
   - Turning it on: if `permitted()`, it saves `contacts = true`. Otherwise it launches
     `RequestPermission(READ_CONTACTS)`, and on grant it saves true.
   - On denial it stays false and shows the line `search_contacts_denied`, with an "App info" button
     (`ACTION_APPLICATION_DETAILS_SETTINGS`).
   - When it is stored true but `!permitted()`, the switch shows off with the summary
     `search_contacts_needs_permission`. Tapping it asks again.
   - `permitted()` is re-read on resume.
3. The engine list:
   - Each row shows the name, plus "Unavailable" when `!canOpen(e)`. Tapping a row opens the editor.
   - A trailing menu offers Move up, Move down and Delete.
   - "Add engine" opens a menu with the four built-ins (those already in the list are disabled),
     "Custom link…" and "Search in app…". It is disabled at 20 engines.
   - "Reset to defaults" sets `engines = DEFAULTS`.
4. `EngineEditDialog`:
   - fields: name, plus either template + "Opened by" (System default or one of
     `linkHandlers(template)`, refreshed when the template changes) or "App"
     (one of `searchApps()`)
   - The app choices show app labels from `AppRepository`, falling back to the package name.
   - Save is disabled while `problem() != null` or `!canOpen(e)`, and an error line names the
     problem (one string per `EngineProblem`, plus `search_engine_cannot_open`).

- [ ] **Step 1: Write the failing tests**
  - moveUp/moveDown at the ends are no-ops
  - remove drops the right item
  - upsert:
    - appends when there is room, and returns null at 20
    - replaces in place with an index
    - returns null for an invalid engine
- [ ] **Step 2: Run them to verify they fail**
- [ ] **Step 3: Implement** the ops, the screen, the dialog, the navigation and the strings
- [ ] **Step 4: Run the tests to verify they pass**, then `./gradlew assembleDebug`
- [ ] **Step 5: Commit** with message `feat: search settings: bar, contacts and engines`

### Task 9: Nova import of search bar and providers

**Files:**
- Create: `app/src/main/java/io/github/simplelauncher/nova/NovaSearch.kt`
- Modify: `app/src/main/java/io/github/simplelauncher/nova/NovaMapper.kt` (merge settings and summary)
- Modify: `app/src/main/java/io/github/simplelauncher/settings/BackupSettingsScreen.kt` (`novaSkips` lines)
- Test: `app/src/test/java/io/github/simplelauncher/nova/NovaSearchTest.kt` (Robolectric, for `org.json`)

**Interfaces:**
- Consumes: Task 1's built-ins and Task 2's key names. Use `SearchCodec.write` into a
  `mutablePreferencesOf()` and convert to `SettingValue`s, so the key layout is never duplicated.
- Produces:
  - `data class NovaSearchImport(val settings: Map<String, SettingValue>, val skippedProviders: Int, val contactsWasOn: Boolean)`
  - `object NovaSearch { fun map(prefs: Map<String, Any>): NovaSearchImport }`
  - `NovaSummary` gains `val skippedSearchProviders: Int = 0` and `val searchContactsNotImported: Boolean = false`

Mapping:
- `searchbar_placement` == `DOCK_BELOW_ICONS` gives `search.bar = BELOW_DOCK`. Any other value, or
  none, writes no bar key. "Above" isn't mapped, because no backup confirms its spelling.
- `drawer_search_providers`: a JSON array of arrays, whose first element of each is the name.
  - `GOOGLE`, `DDG` and `PLAY` map to the built-ins, in order and without duplicates. Every other
    name counts as skipped.
  - Malformed JSON gives no engine keys and 0 skipped.
  - When the pref is present and parses, the engines are written even if the result is empty
    (count 0).
- `branch_search_contacts == true` gives `contactsWasOn = true`, and no setting is written.

- [ ] **Step 1: Write the failing tests**
  - `ownersSetup`: `searchbar_placement = "DOCK_BELOW_ICONS"` and
    `drawer_search_providers = """[["GOOGLE"],["DDG"],["PLAY"]]"""`. After going through
    `SearchCodec.read`, the bar is `BELOW_DOCK` and the engines are
    `[GOOGLE, DUCKDUCKGO, PLAY_STORE]`.
  - `unknownProvidersCounted`: `[["GOOGLE"],["BING"],["AMAZON"]]` gives engines `[GOOGLE]` and
    skipped 2.
  - `malformedProvidersIgnored`: `"[[GOOGLE"` gives no engine keys and skipped 0.
  - `otherPlacementIsOff`: `"DOCK_ABOVE_ICONS"` gives no `search.bar` key.
  - `contactsFlagReportedNotSet`
  - In `NovaMapperTest`: `toBackup` includes the search keys and the summary fields.
- [ ] **Step 2: Run them to verify they fail**
- [ ] **Step 3: Implement**, with the plural `backup_nova_search_providers` ("%d search engine
  not imported" / "%d search engines not imported") and the string `backup_nova_search_contacts`
  ("Contacts in search: turn on in Settings › Search")
- [ ] **Step 4: Run the tests to verify they pass**
- [ ] **Step 5: Commit** with message `feat: Nova import brings search bar and engines`

### Task 10: Backup round trip, full checks and device check

**Files:**
- Test: `app/src/test/java/io/github/simplelauncher/backup/RoundTripTest.kt` (new case)

- [ ] **Step 1: Write the test** `searchSettingsSurviveExportImport`.
  - Settings with bar `ABOVE_DOCK`, contacts on, and engines `[DDG, an APP_SEARCH engine]` go
    through export, zip, import and restore, using the existing helpers in this file.
  - Afterwards the same `SearchSettings` read back.
- [ ] **Step 2: Run it.** Expected: PASS, since Tasks 1–2 did the work. If it fails, fix the cause
  in the codec, not the test.
- [ ] **Step 3: Run the full checks**
  - Run: `./gradlew assembleDebug testDebugUnitTest lintDebug`, then
    `scripts/check-no-internet.sh app/build/intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml`.
    Use the path the script's usage line gives, if it differs.
  - Expected: BUILD SUCCESSFUL, and the script reports no INTERNET.
- [ ] **Step 4: Device check on the Pixel 9 Pro** (`adb install -r app/build/outputs/apk/debug/app-debug.apk`)
  - Bar Off: home looks as before.
  - Bar Below dock, then Above dock: the bar shows, and the grid items keep their cells.
  - Tap: the drawer opens with the keyboard up.
  - Mic: say "weather". The drawer opens with "weather" and doesn't launch anything.
  - Each built-in engine opens: DDG with "Opened by" Vivaldi; Google with the system default;
    Play; F-Droid on the web.
  - Add a "Search in app" engine for YouTube and search with it.
  - Enter on a query matching no app searches with the first engine.
  - Contacts:
    - enable, then deny: the line explains
    - enable again, then grant: up to 5 results; the dial button opens the dialler
    - revoke the permission in system settings: results disappear and nothing crashes
  - Backup round trip on the device.
  - **Before the Nova import check, ask the owner and back up the layout DB**, because import
    frees widget IDs. Then import `~/Drive/backup/2026-12-06_13-07.novabackup`: the bar is below
    the dock and the engines are Google, DuckDuckGo and Play.
- [ ] **Step 5: Commit** with message `test: search settings survive a backup round trip`
