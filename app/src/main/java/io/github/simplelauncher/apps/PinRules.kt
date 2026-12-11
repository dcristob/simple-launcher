package io.github.simplelauncher.apps

import io.github.simplelauncher.layout.AppPresence

/** A shortcut pinned to the launcher, as reported by the system. */
data class PinnedShortcut(val key: AppKey, val label: String, val enabled: Boolean)

/** Result of asking the system whether one pinned shortcut still exists. */
sealed interface PinLookup {
    data object ProfileUnavailable : PinLookup
    data object Failed : PinLookup
    data object NotPinned : PinLookup
    data class Found(val shortcut: PinnedShortcut) : PinLookup
}

/** Enabled pins that belong to a browser, shown as web apps. */
fun webApps(pinned: List<PinnedShortcut>, isBrowser: (String) -> Boolean): List<AppInfo> =
    pinned.filter { it.enabled && isBrowser(it.key.packageName) }.map { AppInfo(it.key, it.label) }

/** A disabled pin counts as gone; an unanswerable lookup keeps the entry. */
fun shortcutPresence(lookup: PinLookup): AppPresence = when (lookup) {
    PinLookup.ProfileUnavailable, PinLookup.Failed -> AppPresence.Unknown
    PinLookup.NotPinned -> AppPresence.Missing
    is PinLookup.Found -> if (lookup.shortcut.enabled) AppPresence.Present else AppPresence.Missing
}

/** Non-browser shortcut pins among [removed] that are no longer placed anywhere (to be unpinned). */
fun orphanedPins(
    removed: List<AppKey>,
    stillPlaced: (AppKey) -> Boolean,
    isBrowser: (String) -> Boolean,
): List<AppKey> =
    removed.filter { it.isShortcut && !isBrowser(it.packageName) && !stillPlaced(it) }.distinct()
