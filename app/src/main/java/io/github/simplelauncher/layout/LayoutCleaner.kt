package io.github.simplelauncher.layout

import io.github.simplelauncher.apps.AppSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

/**
 * Keeps the layout free of entries for apps that no longer exist: removes them as they are
 * uninstalled, and reconciles everything on start and on app changes (catching uninstalls that
 * happened while the launcher wasn't running, deleted profiles and renamed launcher activities).
 */
class LayoutCleaner(
    private val source: AppSource,
    private val repository: LayoutRepository,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    fun start() {
        scope.launch {
            source.removals().collect { repository.removePackage(it.packageName, it.userSerial) }
        }
        scope.launch {
            merge(flowOf(null), source.changes()).collect {
                runCatching { repository.reconcile { key -> withContext(ioDispatcher) { source.presence(key) } } }
            }
        }
    }
}
