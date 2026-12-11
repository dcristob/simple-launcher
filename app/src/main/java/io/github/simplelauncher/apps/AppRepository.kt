package io.github.simplelauncher.apps

import io.github.simplelauncher.search.AppSearch
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

/**
 * The live, alphabetically sorted list of launchable apps, with the user's names and hidden flags
 * applied. A change of [customizations] re-applies them without asking the system for the apps again.
 */
class AppRepository(
    source: AppSource,
    scope: CoroutineScope,
    ioDispatcher: CoroutineDispatcher,
    customizations: Flow<Map<AppKey, AppCustomization>> = flowOf(emptyMap()),
) {
    /** What the system reports, before customization; null until the first load. */
    private val loaded: StateFlow<List<AppInfo>?> =
        merge(flowOf(null), source.changes())
            // A failed load (e.g. a profile vanishing mid-query) keeps the last good list instead of
            // killing the flow; the next change event reloads normally.
            .mapNotNull { withContext(ioDispatcher) { runCatching { source.loadApps() }.getOrNull() } }
            .stateIn(scope, SharingStarted.Eagerly, null)

    /** Every app, renamed apps under their new name, hidden ones included (home icons still need them). */
    val apps: StateFlow<List<AppInfo>> =
        combine(loaded.filterNotNull(), customizations) { list, custom ->
            AppSearch.sortAlphabetically(
                list.map { app ->
                    val c = custom[app.key] ?: return@map app
                    app.copy(label = c.label ?: app.systemLabel, hidden = c.hidden)
                },
            )
        }.flowOn(ioDispatcher).stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** The apps the drawer shows: everything in the drawer and not hidden. */
    val drawerApps: StateFlow<List<AppInfo>> =
        apps.map { list -> list.filter { it.inDrawer && !it.hidden } }.stateIn(scope, SharingStarted.Eagerly, emptyList())
}
