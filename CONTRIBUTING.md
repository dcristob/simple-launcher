# Contributing to Simple Launcher

Thanks for helping! A few ground rules keep this launcher simple, private and dependable.

## Principles

- **Nova-like by default.** When it's unclear how something should behave, do what Nova Launcher does. Diverge only with a clear reason, stated in the PR.
- **Never lose the user's layout.** Layout changes must be transactional and survive crashes and updates.
- **Fast home screen.** Swiping, opening the drawer and opening folders must feel instant on a mid-range phone.
- **Options, but organized.** New settings go in the matching section (Home, Dock, Drawer, Folders, Icons, Labels, Gestures, General, Backup).

## Hard rules (PRs breaking these won't be merged)

- No `INTERNET` permission. No ads, analytics, crash reporting or tracking of any kind.
- No proprietary dependencies (Google Play Services, Firebase, …) — the app must stay F-Droid compatible.
- No hard-coded user-visible strings: put them in `res/values/strings.xml`.

## Building and testing

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
scripts/check-no-internet.sh
```

Write a failing test before the code that fixes it, where the logic can run on the JVM. Keep Android-specific code thin, behind small interfaces, so the logic stays testable.

## Style

- [Official Kotlin coding conventions](https://kotlinlang.org/docs/coding-conventions.html).
- Small, focused files, grouped by feature (`drawer/`, `apps/`, `search/`, …) rather than by layer.
- Manual dependency injection via `AppContainer` — no DI framework.

## Pull requests

- One topic per PR, with a short description of what and why.
- Include screenshots or a short recording for UI changes.
- Make sure CI is green.

## License

By contributing, you agree that your contributions are licensed under the GPLv3 (or later), like the rest of the project.
