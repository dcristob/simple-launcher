# Simple Launcher — Design

Date: 2026-12-05
Status: Approved by owner 2026-12-05

## 1. Intent and why

The owner used Nova Launcher (Pro, paid) for years. After Nova was sold, it started showing ads even to Pro users. Every alternative tried (Niagara, Kvaesitso, Lawnchair, etc.) lacked at least one thing the owner depends on: double-tap to lock, deep personalization, or folder gestures.

So this is a **Nova Pro replacement the owner controls**: a simple Android home-screen launcher with the specific features below and many personalization options. It must never show ads or be sold out from under its users. It will likely be open-sourced.

**Guiding rule:** when unsure how something should behave, do what Nova does. Diverge only with a clear reason.

**Success:** the owner uninstalls Nova and uses this as their daily launcher without missing anything from the v1 list.

## 2. Goals (v1)

1. **Home screen**
   - Multiple horizontally swiped pages.
   - Configurable grid (columns × rows).
   - Apps, folders and widgets can be placed anywhere on the grid.
   - Long-press to drag, rearrange, remove, or move items between pages and the dock.
2. **Dock (quick-launch bar)**
   - Configurable number of slots.
   - Each slot can hold an app **or a folder**.
3. **Folders**
   - Create one by dropping an app onto another app (as in Nova).
   - Rename it, reorder its apps, add and remove apps.
   - Folders work on both the home screen and the dock.
4. **Folder gestures** (per folder, Nova-style)
   - Tap opens the folder.
   - Swipe up on the folder icon runs a configurable action. The default is "launch the first app in the folder"; the user can pick any app inside it, or another action.
   - The tap and swipe actions can be swapped ("cover mode": tap launches the app, swipe opens the folder).
5. **App drawer**
   - Lists all launchable apps.
   - Search box with instant filtering (fuzzy/substring, case- and accent-insensitive). Pressing Enter launches the top result.
   - Users can hide apps from the drawer, and the hidden apps can be managed in settings.
   - Long-pressing an app works as in Nova (decided by the owner on 2026-12-05):
     - **Long-press and release:** a menu with the app's own shortcuts (`LauncherApps` shortcuts), "Add to home screen", App info and Uninstall.
     - **Long-press and move:** the menu disappears, the drawer closes, and the app is being dragged over the home screen. Drop it on any free cell or dock slot.
     - "Add to home screen" puts the app in the first free cell, starting at the current page. If every page is full, it adds a new page.
6. **Global gestures**, each configurable to an action:
   - Gestures: double-tap, swipe up, swipe down, two-finger swipe up, two-finger swipe down, pinch in, and pressing Home while already on home.
   - Actions: none, open drawer, lock screen, expand notifications, expand quick settings, open recent apps, launch app X, open launcher settings, focus drawer search.
   - Defaults: double-tap = lock, swipe up = drawer, swipe down = notifications, Home on home = go to the default page.
7. **Lock screen via an Accessibility Service** (`GLOBAL_ACTION_LOCK_SCREEN`, API 28+).
   - Biometric unlock keeps working.
   - The launcher explains why the permission is needed and links to the system setting.
   - If the service isn't enabled, a lock gesture shows that explanation instead of failing silently.
   - The same service provides the notifications, quick settings and recents actions.
8. **Widgets**
   - Add one from a widget picker: our own screen, grouped by app, with previews.
   - Handle the bind-permission flow and the widget's own configuration screen.
   - Place it on the grid and resize it with handles, honouring the provider's min/max/resize constraints. Remove it.
9. **Personalization** (the owner's explicit list):
   - **Grid size:** columns and rows for the home screen; column count for the drawer.
   - **Icon packs:**
     - Discover installed icon packs (ADW / Nova standard: `org.adw.launcher.THEMES`, `com.novalauncher.THEME` intents, `appfilter.xml`).
     - Apply one globally, with a fallback to the system icon.
     - Override the icon per app, from any pack or from an image.
     - Icon size (%) and icon shape (for adaptive icons).
   - **Labels:**
     - Show/hide, text size, colour, shadow on/off, and max lines (1 or 2).
     - Set separately for home, dock, drawer and folders.
     - Rename individual apps.
   - **Dock style:**
     - Number of slots, labels on/off, and background (none / rectangle / rounded / pill) with colour and opacity.
     - Padding.
   - **Drawer style:**
     - Vertical scrolling grid or list layout, and column count.
     - Background colour and opacity.
     - Search box at top or bottom.
     - Whether to show a "recent/frequent apps" row (default off).
   - **Gestures:** as in goals 4 and 6.
   - **Folders:**
     - Folder icon style: grid preview of the first 4 apps, stacked, or a custom icon.
     - Folder background colour and opacity.
   - **General:**
     - Theme: light, dark or follow the system, plus optional Material You dynamic colour.
     - Status bar: show/hide and dark/light icons.
     - Lock the home layout to prevent accidental edits.
10. **Backup and restore**
    - Export and import the whole layout plus settings, through the system file picker.
    - The backup is a `.zip` file containing `backup.json` (versioned) and any custom icon images.
    - Widgets restore as "tap to set up" placeholders, because the system issues new widget IDs and requires the bind and configure steps again. This is Nova's behaviour.
    - Apps that aren't installed are skipped, and the import reports how many were skipped.
    - *(Calls made while writing this doc; the owner can override them.)*
    - The layout must survive app updates, and a crash must not lose it (see Constraints).

11. **Import a Nova Launcher backup** (`.novabackup`), taking whatever pieces v1 supports.
    - Nova's backup format is undocumented. As far as is known, it is a zip containing a Launcher3-style SQLite `launcher.db` (the `favorites` table: screen, cellX/cellY, spans, container, intent, appWidgetProvider) plus shared-preferences XML.
    - Import the following where they map cleanly:
      - Home pages and grid positions.
      - Dock contents.
      - Folders: name, contents, and swipe action / cover mode if present.
      - Widgets, as "tap to set up" placeholders.
      - Grid size.
      - Icon pack.
      - Hidden apps.
      - Gesture settings.
    - Skip everything else and show a summary of what was imported and what was skipped.
    - When Nova's grid is larger than ours, either adopt Nova's grid size or clamp the positions (builder's call; adopting it is preferred).
    - **Needs a real backup from the owner** to confirm the format. It will be tested against that file, which stays out of the repo because it contains personal data.
    - Built after native backup/restore, as the last milestone.

## 3. Non-goals (v1, possibly later)

- Notification dots and unread badges (they need a Notification Listener).
- Drawer tabs or drawer folders, as in Nova's drawer groups.
- Search beyond apps (web, contacts, settings, calculator).
- A "-1" feed page, weather, or at-a-glance widgets.
- Cloud sync.
- Tablet-specific or landscape-optimized layouts. Rotation must not lose or corrupt the layout, but the home screen may simply stay in portrait.
- Pinning app shortcuts to the home screen as standalone icons. The long-press shortcut menu is in scope.
- Work-profile tabs. Work apps appear in the drawer with the system badge, through `LauncherApps`, and that is all.
- Hidden apps behind a password.
- Translations beyond English. The code must be ready for them (no hard-coded UI strings).

## 4. Anti-goals (failure even if it "works")

- **Ads, analytics, tracking, crash-reporting SDKs, or the INTERNET permission.** None of them, ever.
- **Losing or corrupting the user's home layout.**
- **A janky home screen.** Swiping pages, opening the drawer and opening folders must feel instant on a mid-range phone.
- **Proprietary dependencies** (Google Play Services, Firebase), because they would block F-Droid.
- **Settings sprawl that buries the basics.** Settings are grouped by area (Home, Dock, Drawer, Folders, Icons, Labels, Gestures, General, Backup), and each screen stays scannable.

## 5. Constraints

- Platform: Android, `minSdk 28` (Android 9) and `targetSdk 36`. Build tools 35/36 and platform 36 are installed locally; JDK 17.
- Target device: the owner's **Pixel 9 Pro on the latest Android**, which is near-stock, so no manufacturer workarounds are needed for v1. Pixel gesture navigation fully supports third-party launchers, including the recents animation.
- License: **GPLv3**, chosen so no one can take it closed-source with ads.
- Distribution: GitHub releases, F-Droid friendly. Play Store is possible later; the Accessibility usage will need a clear store declaration.
- Storage is local only.
- Layout writes must be transactional, so a half-finished drag never leaves an inconsistent DB.
- Apps that get uninstalled are removed from the layout. Folders left with a single app keep existing (as in Nova).
- The launcher must handle these events: package added, removed, updated or disabled; and a widget provider being uninstalled.

## 6. Approaches considered

| Approach | Trade-off | Decision |
|---|---|---|
| **A. From scratch, Kotlin + Jetpack Compose** | Small, modern, readable codebase; settings screens are cheap to build; contributors are familiar with it. Drag-and-drop and widget resizing must be written by hand. | **Chosen** by the owner. |
| B. From scratch, Kotlin + classic Views (Launcher3 style) | More prior art for drag-and-drop, but much more boilerplate per screen; contributors are moving away from Views. | Rejected |
| C. Fork Lawnchair / Launcher3 | Widgets, drag-and-drop and icon packs come for free, but it is a huge codebase, inherits what the owner disliked, and dock folders and folder gestures would fight the existing architecture. | Rejected: contradicts "really simple" |

## 7. Decided how

- Kotlin and Jetpack Compose (Material 3).
- A single `HomeActivity`:
  - Declares the `HOME` + `DEFAULT` intent filter and `launchMode="singleTask"`.
  - Handles `onNewIntent` to detect the "Home pressed on home" gesture.
  - Settings is a separate activity, or a separate navigation graph.
- Widgets are hosted with an `AppWidgetHost` inside an `AndroidView`.
- The app list and app shortcuts come from `LauncherApps`, which covers multi-user and work profiles.
- Accessibility Service for lock, notifications, quick settings and recents. No Device Admin.
- Persistence:
  - **Room** for the layout: pages, items, folders, folder contents, dock, widgets.
  - **DataStore** for settings.
  - Backup JSON is versioned (`schemaVersion`).
- Proposed applicationId: `io.github.simplelauncher` (working name "Simple Launcher"). The name and ID are placeholders, which must be confirmed before the first public release.

## 8. Left to the builder

- Internal architecture: packages and modules, DI (plain manual DI is preferred over Hilt for simplicity unless it becomes painful), and ViewModel/state shape.
- The drag-and-drop implementation and the grid collision/reflow strategy. Nova-like behaviour is the target: items move out of the way when possible, and the drop is rejected when there is no room.
- The exact Room schema and migration strategy. Exported schemas must be committed so migrations can be tested.
- Icon caching strategy. It must not re-resolve icon-pack icons on every frame.
- Gesture detection thresholds. Gestures must not conflict with widget scrolling or page swipes: a gesture starting on a widget goes to the widget.
- The Gradle setup: Gradle wrapper, version catalog, a single `:app` module unless there is a good reason to split.
- Test strategy:
  - Unit tests for grid placement, icon-pack `appfilter.xml` parsing, search ranking, backup round-trip and gesture→action mapping.
  - Room migration tests.
  - A few Compose UI tests for critical flows.
- Open-source scaffolding:
  - `LICENSE` (GPLv3), `README.md` (features, screenshots placeholder, build instructions, privacy statement: "no internet permission"), `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`.
  - Issue and PR templates.
  - GitHub Actions CI (build, unit tests, lint).
  - `fastlane/metadata/android/en-US` for F-Droid.
  - `.gitignore`.
- Build order. Suggested milestones:
  1. A bare home screen that launches apps, plus the drawer with search.
  2. Grid and pages, drag-and-drop, the dock.
  3. Folders and folder gestures.
  4. Global gestures and the accessibility lock.
  5. Widgets.
  6. Icon packs and the personalization settings.
  7. Backup/restore and polish.
  8. Nova backup import.

  Each milestone should be installable and usable on a real phone.
