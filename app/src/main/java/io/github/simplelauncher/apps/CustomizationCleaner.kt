package io.github.simplelauncher.apps

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Keeps per-app customizations to installed apps, as [io.github.simplelauncher.layout.LayoutCleaner]
 * does for the layout: forgets a package as it is uninstalled, and reconciles every row on start and
 * on app changes (uninstalls while the launcher wasn't running, renamed launcher activities). Image
 * files no row uses any more go to [deleteFile], on [ioDispatcher].
 */
class CustomizationCleaner(
    private val source: AppSource,
    private val repository: CustomizationRepository,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val deleteFile: (String) -> Unit,
) {
    fun start() {
        scope.launch {
            source.removals().collect { removal ->
                runCatching { drop(repository.removePackage(removal.packageName, removal.userSerial)) }
            }
        }
        scope.launch {
            merge(flowOf(null), source.changes()).collect {
                runCatching { drop(repository.reconcile { key -> withContext(ioDispatcher) { source.presence(key) } }) }
            }
        }
    }

    private suspend fun drop(files: List<String>) {
        if (files.isNotEmpty()) withContext(ioDispatcher) { files.forEach(deleteFile) }
    }
}
