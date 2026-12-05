package io.github.simplelauncher.widget

/** Host IDs that no layout row and no add in progress uses: safe to free. */
fun orphanWidgetIds(hostIds: IntArray, layoutIds: Set<Int>, pendingId: Int?): Set<Int> =
    hostIds.toSet() - layoutIds - setOfNotNull(pendingId)

/**
 * Frees widget IDs nothing uses any more: one place for every path that drops a widget (Remove,
 * uninstall, reconcile, a failed placement). [sweep] reads, in this order, the host's IDs, the ID of
 * the add in progress, then the layout's IDs fresh from the database: an ID allocated after the
 * first read isn't seen, and one placed after the second is already stored. Call it on the thread
 * that allocates IDs and clears the pending one (the main thread).
 */
class WidgetJanitor(
    private val hostIds: () -> IntArray,
    private val binder: WidgetBinder,
    private val pendingId: () -> Int?,
    private val layoutIds: suspend () -> Set<Int>,
) {
    suspend fun sweep() {
        val host = hostIds()
        val pending = pendingId()
        orphanWidgetIds(host, layoutIds(), pending).forEach(binder::deleteId)
    }
}
