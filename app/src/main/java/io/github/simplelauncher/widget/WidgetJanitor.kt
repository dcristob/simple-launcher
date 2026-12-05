package io.github.simplelauncher.widget

/** Host IDs that no layout row and no add in progress uses: safe to free. */
fun orphanWidgetIds(hostIds: IntArray, layoutIds: Set<Int>, pendingId: Int?): Set<Int> =
    hostIds.toSet() - layoutIds - setOfNotNull(pendingId)

/**
 * Frees widget IDs nothing uses any more: one place for every path that drops a widget (Remove,
 * uninstall, reconcile, a failed placement). Feed [sweep] only with IDs read from the database,
 * never a placeholder value, or it would free live widgets.
 */
class WidgetJanitor(
    private val hostIds: () -> IntArray,
    private val binder: WidgetBinder,
    private val pendingId: () -> Int?,
) {
    fun sweep(layoutIds: Set<Int>) {
        orphanWidgetIds(hostIds(), layoutIds, pendingId()).forEach(binder::deleteId)
    }
}
