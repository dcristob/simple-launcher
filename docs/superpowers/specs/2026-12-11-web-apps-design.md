# Web apps (pinned shortcuts)

## Why
Installing a site as an app from Vivaldi (and from Chrome when it can't build a WebAPK) does nothing
today: the browser asks the default launcher to pin a shortcut, and Simple Launcher has no screen for
that request. The owner wants installed web apps to behave like apps: listed and searchable in the
drawer, and placeable on home, in folders and the dock.

Chrome WebAPKs are real packages and already work as apps; nothing changes for them.

## Goals
- Accept pin requests (`LauncherApps.ACTION_CONFIRM_PIN_SHORTCUT`) with a small confirmation screen.
- Pins requested by a **browser** are web apps: listed in the drawer, found by search, and usable
  anywhere an app is (home, dock, folders, folder swipe target, gesture "launch app", recents row).
- Pins requested by **any other app** (a Maps route, a contact) go on home only, as Nova did, and are
  never listed in the drawer.
- Web apps get the app long-press menu: rename, custom icon, hide, remove, and "Uninstall" meaning
  unpin.
- When the browser changes or removes a web app, the launcher follows (label, icon, disappearance).
- Backup/restore keeps them, on the same device.

## Non-goals
- The legacy `com.android.launcher.action.INSTALL_SHORTCUT` broadcast (pre-Android 8; modern Chrome
  and Vivaldi don't use it).
- Pin requests for widgets (`PinItemRequest.REQUEST_TYPE_APPWIDGET`).
- Importing Nova's pinned/deep shortcuts (Nova import keeps counting them as skipped).
- Recreating pins on a different phone after restore: a launcher can't create another app's pin, so
  web apps that don't exist there are skipped like uninstalled apps.
- Listing apps' dynamic/manifest shortcuts in the drawer (they stay in the long-press menu).

## Anti-goals
- Pins from non-browser apps cluttering the drawer.
- Removing a web app from home silently unpinning it (it would vanish from the drawer too).
- Pins left over with no visible trace (a non-browser pin removed from home must be unpinned).

## Approaches
- **A. Android keeps the list** (chosen). Accepting a pin records it in the system as pinned by this
  launcher. The drawer asks `LauncherApps.getShortcuts(FLAG_MATCH_PINNED)` across packages and
  profiles, and `LauncherApps.Callback.onShortcutsChanged` reports changes. There is one source of
  truth, and browser-side removal or changes propagate on their own. Works only while we are the
  default launcher, as the long-press shortcuts already do.
- B. Our own table of accepted pins. Full control, but it drifts from the system and needs
  reconciliation that ends up rebuilding A, plus more backup work. Rejected.

## Design (as decided)

### Identity
A pinned shortcut is an `AppKey` with `packageName` = the publishing app (the browser),
`userSerial` = its profile, and a `className` that marks it as a shortcut and carries its id, e.g.
`"shortcut:" + encode(id)`. The encoding must survive `AppKey.flatten()`/`unflatten()` (ids may hold
`/`, `#` or anything else) and can never collide with a real activity class name. This follows the
existing precedent of folder icon keys in `IconCache.folderKey`. (My call: it keeps the database
schema, customizations, folders, launch history, gesture bindings and the backup `AppRef` unchanged,
so they all work for web apps as they do for apps.) Every place that treats `className` as an
activity must branch on it: `AppKey.component`, launch, app info, uninstall, icon loading and the
icon-pack lookup, the long-press shortcut list, and presence.

### Browser or not
"Browser" means the publishing package resolves an `ACTION_VIEW` `http(s)://` intent with
`CATEGORY_BROWSABLE` as a browser (`MATCH_ALL`-style query; the default browser or any installed one,
not only the default). The manifest needs the matching `<queries>` entry. Decided per package, cached,
and re-checked when packages change.

### Confirmation screen
A new exported activity with an `ACTION_CONFIRM_PIN_SHORTCUT` intent filter, shown as a small card
over the app that asked: the shortcut's icon and label, **Cancel** and **Add**. (My call: it is like
Pixel's and Nova's prompt, with no "place manually" drag.)
- **Add** calls `request.accept()`, then places the shortcut on home through the same path as "Add to
  home screen" from the drawer (`LayoutRepository.addApp`: first free cell, current page first, new
  page if full). For a browser pin it also shows up in the drawer through the listing below.
- A repeat request for a shortcut that already has an entry anywhere in the layout (home, dock or a
  folder) accepts it again but places no second copy. (My call.)
- **Cancel**, Back or tapping outside closes it without accepting.
- If the request isn't valid any more, or isn't a shortcut request, close it right away.

### Drawer and search
The app list gains a second source: pinned shortcuts from browser packages, across all profiles
(skip profiles that are locked or paused, as for apps), labelled with `shortLabel` (fallback
`longLabel`). They are sorted, searched, renamed and hidden exactly like apps. Shortcuts the system
reports as disabled are left out of the drawer. Changes come from `onShortcutsChanged` merged into
the existing change flow.

### Launch and icons
- Launch: `LauncherApps.startShortcut(package, id, sourceBounds, null, user)`. If it fails (disabled
  or gone), show the shortcut's `disabledMessage` when there is one, else the existing "can't open"
  toast.
- Icon: `getShortcutIconDrawable` (badged for work profile as app icons are), rendered through the
  same shape/size pipeline. Icon packs can't match a shortcut, so the pack lookup skips them; a
  custom icon (pack drawable or image) still works.

### Long-press menu
Browser pins (web apps): same menu as an app, minus things that don't apply: no app-shortcut list, no "App info"
(my call: an "App info" entry pointing at the browser would confuse). "Uninstall" becomes
**Remove app** (unpins: `pinShortcuts(package, currentPinnedIdsMinusThis, user)`), shown for browser
pins only.

Non-browser pins: **Edit** (rename, custom icon) and **Remove** only; no Hide (they aren't in the
drawer), no Remove app. Otherwise they behave like an app on the layout: they can go in the dock and
in folders. (My call.)

### Removing from home
- Browser pin: removing its home/dock/folder entry only removes that entry; it stays pinned and in
  the drawer.
- Non-browser pin: when the **user** removes its last layout entry, it is also unpinned. User
  removals are dragging it to Remove, choosing Remove in its menu, and deleting the folder holding it.
  Automatic paths never unpin: restore, Nova import, `reconcile`/cleaners and layout fitting. A
  restore must not destroy a pin that can't be recreated. (My call.)

### Presence and cleanup
`presence(key)` for a shortcut key: profile locked or paused → Unknown; the shortcut is pinned →
Present; the package is installed but the id isn't pinned → Missing; the package is gone → Missing.
Disabled → treated as gone (owner's decision): the launcher unpins it itself and reports Missing, so
it leaves home, folders, the dock and the drawer, and its customizations are dropped, like an
uninstalled app. Browsers can't unpin; uninstalling a web app in the browser only disables it. The
accepted risk: a browser that disables a web app only temporarily would lose it, and the owner
would reinstall it. `LayoutCleaner` and
`CustomizationCleaner` then drop entries and customizations of unpinned shortcuts as they already do
for uninstalled apps. Uninstalling the browser drops its shortcuts through the existing
`removePackage(packageName, userSerial)` path.

### Backup
No format change: shortcut keys travel as `AppRef(package, className, profile)`. On restore they
resolve through `presence` like apps, so they come back on the same device and are skipped (counted
as skipped apps) where the pin doesn't exist.

## Left to the builder
- The exact id encoding.
- How the second source is wired (`AppSource` returning both, or a separate source merged in
  `AppRepository`), and the browser-package cache.
- The confirmation card's look (Material colours, light and dark, like the home menu card).
- Tests: key encoding round-trip and collision safety; browser classification; repository merging
  apps and web apps (hidden, renamed, sorted, searched); presence rules; removing a non-browser pin's
  last entry unpins it while a browser pin's doesn't; restore skipping a missing shortcut. Device
  check with Vivaldi "Install app" and a Maps or Contacts pin.
