package io.github.simplelauncher.search

import io.github.simplelauncher.apps.AppInfo

/** What Enter does in the drawer search. */
sealed interface EnterAction {
    data class Launch(val app: AppInfo) : EnterAction
    data class Search(val engine: SearchEngine) : EnterAction
}

/** The first matched app, else the first engine ([engines] already openable); null for a blank query or nothing. */
fun enterAction(query: String, apps: List<AppInfo>, engines: List<SearchEngine>): EnterAction? {
    if (query.isBlank()) return null
    apps.firstOrNull()?.let { return EnterAction.Launch(it) }
    return engines.firstOrNull()?.let { EnterAction.Search(it) }
}

/** How many app results to show: all, unless contacts or engines follow and the list is not expanded. */
fun shownAppCount(total: Int, cap: Int, expanded: Boolean, followers: Boolean): Int =
    if (!followers || expanded) total else minOf(total, cap)
