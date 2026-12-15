# Home search bar, search engines and contacts

## Why
Today the owner searches two ways, both with a detour: apps through the drawer (open it first, then
type), and the web through Vivaldi's address bar (open Vivaldi first). They want one search bar right
on the home screen that finds apps and hands the query to the web, the Play Store or anything else on
the phone that can be searched, with engines they can add themselves.

Nova had this: the owner's Nova backup shows a search bar in the dock below the icons
(`searchbar_placement = DOCK_BELOW_ICONS`), drawer search providers Google, DuckDuckGo and Play
(`drawer_search_providers`), and contacts search on (`branch_search_contacts`). Rule of the project:
when unsure, behave like Nova.

This reverses one v1 non-goal of `2026-12-05-simple-launcher-design.md` ("Search beyond apps (web,
contacts…)"), on purpose. Settings search and the calculator stay non-goals.

## Goals
- An optional **search bar** shown on every home page, **below or above the dock** (a setting: Off,
  Below dock, Above dock).
- Tapping the bar opens the **drawer's search** with the keyboard up (what the existing
  `FocusDrawerSearch` action does).
- A **mic button** on the bar for voice typing: Android's speech input (`RecognizerIntent`), whose text
  becomes the query in the drawer's search.
- While the query is not blank, the drawer shows, in this order: **matching apps** (unchanged
  `AppSearch`), **matching contacts** (opt-in), then **one row per search engine** ("DuckDuckGo
  · ‹query›").
- **Enter** opens the top app when one matches (as today); when no app matches, it searches with the
  **first engine**.
- **Search engines the owner manages** in settings: add, edit, reorder, remove. Two kinds:
  1. **Link**: a template with `%s` (e.g. `https://duckduckgo.com/?q=%s`, `market://search?q=%s`),
     opened by a chosen app or by the system default.
  2. **Search in app**: hands the query to an app's search (`Intent.ACTION_SEARCH` with
     `SearchManager.QUERY`, targeted at the package). The app is picked from those that accept it.
- **Built-in engines** to start from: Google, DuckDuckGo, Play Store, F-Droid.
- **Contacts in results**, off by default. Turning it on in settings asks for `READ_CONTACTS`.
- Backup/restore and the **Nova import** carry the bar placement and the engine list.

## Non-goals
- Live web suggestions while typing: they need internet.
- Lens, Assistant or weather buttons on the bar (the owner chose voice typing only).
- A bar at the top of the page, or a bar as an item you place, drag and resize on the grid.
- A real Android AppWidget.
- Work-profile contacts.
- Settings search, calculator, unit conversion, file search, searching apps' shortcuts.
- Search history or recent queries.

## Anti-goals
- **Any network access by the launcher.** The manifest never gains `INTERNET`; engines only open
  other apps.
- Asking for the contacts permission before the owner turns contacts on, or nagging after a denial.
- Drawer search getting worse for apps: app results stay as fast, ranked and complete as today.
- Engines that silently do nothing: a row is only shown when its target can open it.
- A bar that shifts or crops the owner's existing layout when it is Off. Off must look exactly like
  today.

## Approaches
- **A. The bar opens the drawer's search; the drawer search gains contacts and engines** (chosen).
  It reuses the existing search screen, tests and `FocusDrawerSearch` path. One search everywhere:
  the drawer's own search box and the "Search apps" gesture get engines and contacts too. Cost: the
  drawer slides in and shows the full grid until you type.
- **B. A separate search screen over home.** It shows only the box and results. Cleaner, but about
  twice the work, with two search boxes whose behaviour can drift apart. It can be added on top of A
  later.
- **C. A real AppWidget.** Dropped: widgets can't take typed text, so it would still open A or B,
  with more plumbing.

Placement: the owner agreed to a **setting** (Off / Below dock / Above dock), as Nova's dock search
bar was, and not a grid item. So there's no Room migration, nothing to drag or resize, and it is on
every page.

## Design

### The bar
- A pill-shaped box spanning the dock's width, with the dock's side padding. It has a search icon, a
  "Search" hint, and a mic button at the end. The mic is hidden when no app handles
  `RecognizerIntent.ACTION_RECOGNIZE_SPEECH`.
- *(My call)* The background is the theme's surface colour, slightly translucent, and follows
  light/dark theme and dynamic colour. No separate colour setting in this version.
- Below dock: the bar sits between the dock and the navigation bar inset. Above dock: it sits between
  the page indicator and the dock. The home grid gets the remaining height, so cells shrink a little.
  Items never move cells.
- Tap: `openDrawer(focusSearch = true)`.
- Mic: starts speech input. On a result, the drawer opens with that text as the query and the keyboard
  up. It does not auto-launch. On cancel or no result, nothing happens.
- *(My call)* A long-press on the bar opens the home menu, like a long-press on empty home space.
- The bar takes no part in drag and drop and is not a drop target. While dragging, it stays where it is.
- Default for installs and upgrades: **Off**, so updating changes nothing until the owner turns it on.

### Search results in the drawer
- Blank query: the drawer as today (row of recents, full grid or list).
- Non-blank query, top to bottom:
  1. **Apps**: `AppSearch.search` as today, in the drawer's grid or list style.
  2. **Contacts** (when enabled and permitted): up to **5** matches. Each shows photo or initial,
     and name. Tapping opens the contact card (`ACTION_VIEW` on the lookup URI). A phone button
     dials the primary number with `ACTION_DIAL`, which needs no call permission. The button is
     hidden when the contact has no number.
  3. **Engines**: one row each, with the engine's icon (its target app's icon, or a generic globe)
     and "‹name› · ‹query›". Tapping opens it and closes the drawer, as launching an app does.
- So the engines can be reached without scrolling past a long app list, **app results are capped
  while engines or contacts follow**. In the grid, 2 rows; in the list, 6 items. A "Show all N apps"
  row expands them for the current query. *(My call: subsequence matching makes short queries match
  many apps.)*
- With the search box at the bottom, the order is the same, top to bottom.
- Enter: top app if any app matches. Otherwise the first engine that can open. Otherwise nothing.

### Engines
- Model: `name`, `kind` (LINK or APP_SEARCH), `template` (LINK only, must contain `%s`) and
  `packageName` (APP_SEARCH: required; LINK: optional, null = system default).
- LINK opening: `ACTION_VIEW` on the template with `%s` replaced by the URL-encoded query
  (`Uri.encode`), with `setPackage` when a package is chosen. The schemes allowed are http, https,
  market and geo. `intent:`, `javascript:`, `file:` and `content:` are refused, and editing doesn't
  save an engine that uses them.
- APP_SEARCH opening: `ACTION_SEARCH` with `SearchManager.QUERY`, `setPackage(packageName)`.
- An engine whose intent resolves to nothing, because the app is uninstalled or nothing handles the
  link, is **hidden from results**. In settings it's shown as unavailable. It's never deleted
  automatically.
- A failed start is caught and shows a short toast, as `AppActions` does for apps.
- Built-ins (also offered as quick picks in "Add engine"):
  - Google: `https://www.google.com/search?q=%s`
  - DuckDuckGo: `https://duckduckgo.com/?q=%s`
  - Play Store: `market://search?q=%s&c=apps`, package `com.android.vending`
  - F-Droid: `https://search.f-droid.org/?q=%s` *(my call: the web search always works, whichever
    F-Droid client is installed; the owner can switch it to an app)*
- Default list on a fresh install: Google, DuckDuckGo, Play Store, F-Droid. Settings has "Reset to
  defaults".
- Picker for "opened by": the installed apps that resolve the engine's link, plus "System default".
  The picker for "Search in app" lists apps with an activity for `ACTION_SEARCH`. That needs
  `<queries>` entries for `android.intent.action.SEARCH` and `RECOGNIZE_SPEECH`. The existing
  BROWSABLE http query covers browsers. `market` and `geo` need entries of their own.
- Limits: at most 20 engines, names up to 40 characters, templates up to 1 000 characters (under
  backup's `MAX_STRING` of 1 024).

### Contacts
- Setting "Show contacts in search", off by default. Turning it on requests `READ_CONTACTS` from
  settings. If denied, the toggle stays off and a line explains why. After two denials, Android stops
  asking, so the line links to the app's info page.
- Results are shown only when the setting is on **and** the permission is granted. If the
  permission is revoked later, results simply disappear, and settings shows the toggle as needing
  permission.
- Query: `ContactsContract.Contacts.CONTENT_FILTER_URI` with the query, off the main thread, and
  newer queries cancel older ones. It matches what the Contacts app matches (names, and with some
  providers also numbers or emails). That's fine.
- Contact results are never cached or written to disk.

### Settings
A new **Search** screen in settings:
- Search bar: Off / Below dock / Above dock.
- Show contacts in search (with the permission flow above).
- Engines: an ordered list with drag handles to reorder, tap to edit, swipe or menu to delete,
  "Add engine" (built-ins first, then "Custom link…" and "Search in app…"), and "Reset to defaults".
- Editor: name, kind, template (LINK) and app. Saving is refused when the template lacks `%s`, uses
  a refused scheme, or the app doesn't resolve.

### Storage, backup, Nova import
- Everything lives in the settings DataStore, not Room.
  - `search.bar` (enum)
  - `search.contacts` (bool)
  - engines as indexed keys: `search.engines.count`, and for each `i`: `search.engine.i.name`,
    `.kind`, `.template`, `.package`
- Each string stays under backup's 1 024-character limit. With no stored engine keys, the built-in
  default list applies. An empty list is stored as count 0.
- The new keys must go through `SettingsCodec.canonical`, either by extending `AppearanceCodec` or by
  adding a codec of their own. Otherwise backup restore drops them as unknown. Invalid stored engines
  (bad scheme, missing `%s`, over the limits) are dropped on read.
- Restoring a backup with `search.contacts = true` restores the flag. Results still wait for the
  permission, and settings shows it as needing one.
- Nova import:
  - `searchbar_placement`: `DOCK_BELOW_ICONS` → Below dock, `DOCK_ABOVE_ICONS` → Above dock,
    anything else → Off. The builder confirms the "above" value's exact spelling if possible. If it
    can't be confirmed, only `DOCK_BELOW_ICONS` is mapped.
  - `drawer_search_providers`: a JSON array of arrays. `GOOGLE` → Google, `DDG` → DuckDuckGo,
    `PLAY` → Play Store, in Nova's order. Unknown providers are skipped and counted in the import
    summary. The imported list replaces the engine list. The owner can re-add F-Droid from the
    built-ins.
  - `branch_search_contacts` is **not** imported, because the permission must be granted on the
    device. The summary notes it.

### Manifest
- Add `READ_CONTACTS`, requested only from the Search settings screen.
- Add `<queries>` for `RECOGNIZE_SPEECH`, `android.intent.action.SEARCH`, and VIEW with schemes
  `market` and `geo`.
- No `INTERNET`, as always.

## Testing
- Unit:
  - engine template expansion and encoding (spaces, `&`, `#`, unicode, `%s` twice)
  - scheme refusal
  - codec round-trip for the bar, contacts and engines (including bad stored values and the limits)
  - backup canonical keeps the new keys
  - Nova mapping for placement and providers (known, unknown, malformed JSON)
  - the Enter rule (top app, else first openable engine, else nothing)
  - the app cap and "Show all" in the drawer view model
  - contacts results only when enabled and permitted (with a fake contacts source)
- Device (Pixel 9 Pro):
  - bar below and above the dock, including that Off leaves the layout unchanged
  - tap opens the drawer focused, and the mic fills the query
  - each built-in engine opens (Vivaldi chosen, system default, Play, F-Droid web)
  - a "Search in app" engine (e.g. YouTube)
  - contacts: enable, deny, and grant, plus dialling from a result
  - backup round-trip, and Nova import from the owner's backup. Warn before running import checks
    on the phone, because they free widget IDs.

## Left to the builder
- Exact sizes, padding and icons of the bar and result rows, within the dock's look.
- How engine icons are drawn (target app icon, favicon-free).
- Whether the new settings extend `AppearanceCodec` or get a sibling codec, as long as `canonical`
  covers them.
- How the drawer screen is split to fit the new sections (it is 221 lines today).
- Debounce timing for contacts queries.
