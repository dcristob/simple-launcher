package io.github.simplelauncher.settings

import kotlinx.coroutines.CancellationException

/**
 * Runs a settings or layout write; a write that reports false, or throws (a full disk, a SQLite
 * error), calls [onFailure] instead of crashing the launcher. Cancellation still propagates.
 */
suspend fun guardedSave(block: suspend () -> Boolean, onFailure: () -> Unit) {
    val ok = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }
    if (!ok) onFailure()
}
