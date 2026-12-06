# Contributing to Simple Launcher

Thanks for helping! A few ground rules keep this launcher simple, private and dependable.

## Ways to help

- **Report a bug** with the [bug report template](https://github.com/dcristob/simple-launcher/issues/new?template=bug_report.md): your phone, Android version, the release you have (*Settings → Apps → Simple Launcher*, under *Version*) and the steps to reproduce it. A Nova import that comes out wrong is a bug too; describe what you expected, but never attach your `.novabackup` or a Simple Launcher backup publicly, because both contain your app list and layout.
- **Suggest a feature** with the [feature request template](https://github.com/dcristob/simple-launcher/issues/new?template=feature_request.md). Say what you do today (in Nova or another launcher) and why it matters to you.
- **Send code.** For anything bigger than a small fix, open an issue first so we can agree on the approach before you spend time on it.

## Principles

- **Nova-like by default.** When it's unclear how something should behave, do what Nova Launcher does. Diverge only with a clear reason, stated in the PR.
- **Never lose the user's layout.** Layout changes must be transactional and survive crashes and updates.
- **Fast home screen.** Swiping, opening the drawer and opening folders must feel instant on a mid-range phone.
- **Options, but organized.** New settings go in the matching section (Home, Dock, Drawer, Folders, Icons, Labels, Gestures, General, Backup).

## Hard rules (PRs breaking these won't be merged)

- No `INTERNET` permission. No ads, analytics, crash reporting or tracking of any kind.
- No proprietary dependencies (Google Play Services, Firebase, …) — the app must stay F-Droid compatible.
- No hard-coded user-visible strings: put them in `res/values/strings.xml`.

## Getting started

You need JDK 17 and the Android SDK (Android Studio brings both). Fork the repository, clone your fork and open it in Android Studio, or use the command line:

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug   # what CI runs
scripts/check-no-internet.sh                         # fails if INTERNET sneaks in
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

A debug build can't be installed over a release APK from GitHub (they're signed with different keys), so use a spare phone or an emulator, or export a backup first: uninstalling loses the layout.

Where things live, under `app/src/main/java/io/github/simplelauncher/`:

| Folder | What's in it |
|---|---|
| `home/` | Home screen, pages, dock and the activity |
| `drawer/`, `search/`, `apps/` | App drawer, search and the list of installed apps |
| `layout/` | The layout database (Room), grid logic and the repository that changes it |
| `drag/` | Drag and drop |
| `folder/` | Folders, their panel and swipe actions |
| `gestures/` | Gestures and the actions they run |
| `widget/` | Widget picker, hosting and resizing |
| `icons/`, `edit/` | Icon packs and shapes; the Edit dialog for names and icons |
| `launch/`, `system/` | Starting apps and shortcuts; the accessibility service and other system hooks |
| `settings/` | Settings screens and stored preferences |
| `ui/` | Theme and shared UI pieces |
| `backup/`, `nova/` | Backup export/import and the Nova Launcher importer |

Design notes and the plan for each milestone are in [`docs/superpowers/`](docs/superpowers/).

## Building and testing

Write a failing test before the code that fixes it, where the logic can run on the JVM. Keep Android-specific code thin, behind small interfaces, so the logic stays testable.

## Style

- [Official Kotlin coding conventions](https://kotlinlang.org/docs/coding-conventions.html).
- Small, focused files, grouped by feature (`drawer/`, `apps/`, `search/`, …) rather than by layer.
- Manual dependency injection via `AppContainer` — no DI framework.

## Pull requests

- One topic per PR, with a short description of what and why.
- Include screenshots or a short recording for UI changes.
- Make sure CI is green.
- If the Room schema changes, bump the database version, add a migration with a test, and commit the new file under `app/schemas/`.

## Releases

There is nothing to do by hand: every push to `main` that passes CI is built, signed and published as a [GitHub release](https://github.com/dcristob/simple-launcher/releases). The version code is the number of commits on `main`, and the version name is `0.1.<that number>`, so each release installs as an update over the previous one.

The signing key lives only in the repository's Actions secrets (`SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`). Forks don't have them, so the release job only runs in this repository. `./gradlew assembleRelease` without them builds an unsigned APK.

## License

By contributing, you agree that your contributions are licensed under the GPLv3 (or later), like the rest of the project.
