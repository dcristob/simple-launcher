package io.github.simplelauncher.apps

import io.github.simplelauncher.search.AppSearch
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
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
            .map { withContext(ioDispatcher) { AppSearch.sortAlphabetically(source.loadApps()) } }
            .stateIn(scope, SharingStarted.Eagerly, emptyList())
}
