# Simple Launcher

A simple Android home-screen launcher with a lot of personalization — and no ads, no tracking, ever.

Simple Launcher exists because a long-time favourite launcher was sold and started showing ads even to people who had paid for it, and none of the alternatives had everything we relied on: double-tap to lock, folder gestures, folders in the dock, and deep customization. This is a launcher you can keep: it's open source under the GPLv3, so it can never be taken closed and filled with ads.

## Features

| Feature | Status |
|---|---|
| App drawer with instant, accent-insensitive search | ✅ Milestone 1 |
| Long-press menu: app shortcuts, app info, uninstall | ✅ Milestone 1 |
| Home screen pages with a configurable grid, drag & drop | ✅ Milestone 2 |
| Dock with folders | ✅ Milestones 2–3 |
| Folders with swipe gestures (swipe up to launch, cover mode) | ✅ Milestone 3 |
| Global gestures (double-tap to lock, swipe up/down, two-finger swipes, pinch, Home) | ✅ Milestone 4 |
| Widgets: picker with previews, drag, resize, "tap to set up" placeholders | ✅ Milestone 5 |
| Icon packs (ADW/Nova), icon shape and size, per-app icons and names | ✅ Milestone 6a |
| Label styles for home, dock, drawer and folders; hidden apps | ✅ Milestone 6a |
| Grid size (items that no longer fit move, never vanish), default page | ✅ Milestone 6b |
| Dock slots and background; drawer list or grid, colours, search position, recent/frequent row | ✅ Milestone 6b |
| Folder icon styles and custom folder icons; theme, Material You, status bar, layout lock | ✅ Milestone 6b |
| Backup & restore: export and import your layout and settings as a `.zip`, with undo | ✅ Milestone 7 |
| Import a Nova Launcher backup: pages, dock, folders and their swipe actions, widgets, grid and gestures | ✅ Milestone 8 |

## Privacy

**No internet permission, no ads, no analytics, no tracking — ever.** The app cannot talk to the network: it does not request the `INTERNET` permission, and CI fails any change that adds it. Everything stays on your device.

### Permissions

- **Accessibility service (optional).** Turn it on to lock the screen, open quick settings or show recent apps from a gesture. It only performs those system actions: it receives no accessibility events and can't read the screen or what you type. Locking this way is a normal lock, so fingerprint and face unlock keep working. No Device Admin is used.
- **Expand status bar.** Lets swipe down open notifications (and quick settings) even when the accessibility service is off.
- **Widgets.** The first time you add a widget, Android asks whether Simple Launcher may create widgets and show their content. What a widget shows comes from its own app; the launcher only displays it.

## Install

1. On your phone, open the [latest release](https://github.com/dcristob/simple-launcher/releases/latest) and download the `simple-launcher-….apk` file.
2. Open it. Android asks you to allow installing apps from your browser (or file manager) the first time; allow it, then tap **Install**.
3. Press **Home** and pick **Simple Launcher**, choosing **Always**. If Android doesn't ask, go to *Settings → Apps → Default apps → Home app*.

Requires Android 9 or newer. Every change merged into `main` is built and published as a new release automatically, so to update, install the newer APK over the old one: your layout and settings are kept. To go back to your previous launcher, choose it in *Settings → Apps → Default apps → Home app*.

### Updates with Obtainium

[<img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="54">](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/dcristob/simple-launcher)

[Obtainium](https://github.com/ImranR98/Obtainium) installs Simple Launcher from these releases and tells you when a new one is out. With Obtainium installed, tap the badge above on your phone, or in Obtainium tap **Add app** and paste `https://github.com/dcristob/simple-launcher`. If you already installed the APK by hand, Obtainium picks it up and updates it in place, since both come from the same signed releases.

Coming from Nova Launcher? Make a backup in Nova (*Nova Settings → Backup & restore → Backup*), then in Simple Launcher choose **Launcher settings → Backup → Import Nova backup** (see below).

## Using it

- **Settings** are in the app drawer as **Launcher settings**, or long-press an empty spot on the home screen (which also has **Widgets**). They are grouped by area: Home, Dock, Drawer, Folders, Icons, Labels, Gestures, General and Backup.
- **App drawer:** swipe up on the home screen. Start typing to search; accents and case don't matter.
- **Move things:** long-press an app, folder or widget and drag it. Drop an app onto another to make a folder. Hold it at the screen edge to change pages.
- **Edit an app:** long-press it and choose **Edit** to rename it or change its icon. The same menu has app shortcuts, **App info** and **Uninstall**.
- **Folders:** long-press a folder and choose **Edit folder** to rename it, change its icon (**Icon…**) or set a swipe-up action, such as opening the first app in it.
- **Gestures:** *Gestures* settings assign double-tap, swipes up and down, two-finger swipes, pinch and the Home button. Double-tap to lock needs the optional accessibility service (see [Permissions](#permissions)).
- **Lock home layout:** *General → Lock home layout* stops accidental moves and removals.

### Backup and restore

**Backup → Export backup** saves your home screen, dock, folders, per-app names and icons, and every setting to a `.zip` wherever you choose (the system file picker, so no storage permission). **Import backup** shows what a backup contains, then replaces your setup with it; your current setup is saved first, and **Restore setup from before the last import** brings it back. Widgets come back as "Tap to set up", and apps that aren't installed are skipped. Work-profile apps go back to your work profile. The backup never leaves your device unless you put it somewhere that syncs.

**Backup → Import Nova backup** takes a `.novabackup` from Nova Launcher and replaces your home screen and dock with its layout: pages, folders (name, apps, swipe action), widgets (as "Tap to set up"), the grid, dock and drawer size, and the gestures Simple Launcher has. It shows what it will bring and what it skips (shortcuts, Nova-only actions, drawer folders) before changing anything. Your app names, icons, hidden apps, icon pack and other settings stay as they are, and the same undo works.

## Building from source

Requirements: JDK 17 and the Android SDK (set `sdk.dir` in `local.properties` or `ANDROID_HOME`).

```sh
./gradlew assembleDebug                 # build
./gradlew testDebugUnitTest lintDebug   # unit tests and lint
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell cmd role add-role-holder android.app.role.HOME io.github.simplelauncher   # make it the Home app
```

A debug build is signed with your own debug key, so it can't be installed over a release APK (or the other way round) without uninstalling first, which loses the layout. Export a backup before switching.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). Please follow the [Code of Conduct](CODE_OF_CONDUCT.md).

## License

Copyright © 2026 the Simple Launcher contributors.

Licensed under the [GNU General Public License v3.0](LICENSE) or (at your option) any later version.
