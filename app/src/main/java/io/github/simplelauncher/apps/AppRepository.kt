package io.github.simplelauncher.apps

import io.github.simplelauncher.search.AppSearch
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

/** The live, alphabetically sorted list of launchable apps. */
class AppRepository(
    source: AppSource,
    scope: CoroutineScope,
    ioDispatcher: CoroutineDispatcher,
) {
    val apps: StateFlow<List<AppInfo>> =
        merge(flowOf(null), source.changes())
            // A failed load (e.g. a profile vanishing mid-query) keeps the last good list instead of
            // killing the flow; the next change event reloads normally.
            .mapNotNull {
                withContext(ioDispatcher) {
                    runCatching { AppSearch.sortAlphabetically(source.loadApps()) }.getOrNull()
                }
            }
            .stateIn(scope, SharingStarted.Eagerly, emptyList())
}
