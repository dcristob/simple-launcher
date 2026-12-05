package io.github.simplelauncher.layout

import io.github.simplelauncher.apps.AppSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import io.github.simplelauncher.widget.WidgetProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

/**
 * Keeps the layout free of entries for apps that no longer exist: removes them as they are
 * uninstalled, and reconciles everything on start and on app changes (catching uninstalls that
 * happened while the launcher wasn't running, deleted profiles and renamed launcher activities).
 * Widgets whose provider is gone are removed too, also when the system's providers change.
 */
class LayoutCleaner(
    private val source: AppSource,
    private val repository: LayoutRepository,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    /** Whether a widget's provider still exists. Blocking (binder calls); runs on [ioDispatcher]. */
    private val widgetPresence: (WidgetProvider) -> AppPresence = { AppPresence.Unknown },
    /** Emits when the system's widget providers change (an app update dropped or added one). */
    private val providerChanges: Flow<Unit> = emptyFlow(),
) {
    fun start() {
        scope.launch {
            source.removals().collect { repository.removePackage(it.packageName, it.userSerial) }
        }
        scope.launch {
            merge(flowOf(null), source.changes(), providerChanges.map { null }).collect {
                runCatching {
                    repository.reconcile(
                        check = { key -> withContext(ioDispatcher) { source.presence(key) } },
                        widgetCheck = { p -> withContext(ioDispatcher) { widgetPresence(p) } },
                    )
                }
            }
        }
    }
}
