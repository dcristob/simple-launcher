package io.github.simplelauncher.gestures

import io.github.simplelauncher.apps.AppKey

/** Something a gesture (or a folder's swipe up) can do. */
sealed interface LauncherAction {
    data object None : LauncherAction
    data object OpenDrawer : LauncherAction
    data object FocusDrawerSearch : LauncherAction
    data object LockScreen : LauncherAction
    data object ExpandNotifications : LauncherAction
    data object ExpandQuickSettings : LauncherAction
    data object OpenRecents : LauncherAction
    data object DefaultPage : LauncherAction
    data object OpenSettings : LauncherAction
    data class LaunchApp(val app: AppKey) : LauncherAction
}

/** The actions offered in pickers, in display order. "Open an app…" is offered separately. */
val PICKABLE_ACTIONS: List<LauncherAction> = listOf(
    LauncherAction.None,
    LauncherAction.OpenDrawer,
    LauncherAction.FocusDrawerSearch,
    LauncherAction.LockScreen,
    LauncherAction.ExpandNotifications,
    LauncherAction.ExpandQuickSettings,
    LauncherAction.OpenRecents,
    LauncherAction.DefaultPage,
    LauncherAction.OpenSettings,
)

/**
 * The stored text form of an action, used by the settings and by folder swipe actions.
 * Tokens are persisted: never rename one. Unknown tokens decode to null.
 */
object ActionCodec {
    private const val APP_PREFIX = "APP:"

    private val TOKENS: Map<LauncherAction, String> = mapOf(
        LauncherAction.None to "NONE",
        LauncherAction.OpenDrawer to "OPEN_DRAWER",
        LauncherAction.FocusDrawerSearch to "DRAWER_SEARCH",
        LauncherAction.LockScreen to "LOCK_SCREEN",
        LauncherAction.ExpandNotifications to "NOTIFICATIONS",
        LauncherAction.ExpandQuickSettings to "QUICK_SETTINGS",
        LauncherAction.OpenRecents to "RECENTS",
        LauncherAction.DefaultPage to "DEFAULT_PAGE",
        LauncherAction.OpenSettings to "SETTINGS",
    )
    private val BY_TOKEN = TOKENS.entries.associate { (action, token) -> token to action }

    fun encode(action: LauncherAction): String = when (action) {
        is LauncherAction.LaunchApp -> APP_PREFIX + action.app.flatten()
        else -> TOKENS.getValue(action)
    }

    fun decode(token: String?): LauncherAction? = when {
        token == null -> null
        token.startsWith(APP_PREFIX) -> AppKey.unflatten(token.removePrefix(APP_PREFIX))?.let { LauncherAction.LaunchApp(it) }
        else -> BY_TOKEN[token]
    }
}
