package io.github.simplelauncher.widget

import io.github.simplelauncher.layout.AppPresence

enum class PackageState { MISSING, DISABLED, INSTALLED }

/**
 * Whether [provider] still exists, from what the system says. Anything not certain is
 * [AppPresence.Unknown], which keeps the widget: the user is unavailable (gone, locked, a paused
 * work profile), the provider list is empty, or the app is disabled. [providers] are the user's
 * providers in "pkg/cls" form; [packageState] is asked only when the provider isn't listed.
 */
fun decideWidgetPresence(
    provider: WidgetProvider,
    userAvailable: Boolean,
    providers: List<String>,
    packageState: () -> PackageState,
): AppPresence = when {
    !userAvailable || providers.isEmpty() -> AppPresence.Unknown
    provider.component() in providers -> AppPresence.Present
    else -> when (packageState()) {
        PackageState.MISSING, PackageState.INSTALLED -> AppPresence.Missing
        PackageState.DISABLED -> AppPresence.Unknown
    }
}
