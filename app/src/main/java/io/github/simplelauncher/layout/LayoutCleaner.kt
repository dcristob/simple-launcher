package io.github.simplelauncher.layout

import io.github.simplelauncher.apps.AppSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Removes home items for apps that get uninstalled. */
class LayoutCleaner(
    private val source: AppSource,
    private val repository: LayoutRepository,
    private val scope: CoroutineScope,
) {
    fun start() {
        scope.launch {
            source.removals().collect { repository.removePackage(it.packageName, it.userSerial) }
        }
    }
}
