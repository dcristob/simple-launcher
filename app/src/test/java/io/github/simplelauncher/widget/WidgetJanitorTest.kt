package io.github.simplelauncher.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetJanitorTest {

    @Test fun orphansAreHostIdsNotInLayout() =
        assertEquals(setOf(3), orphanWidgetIds(intArrayOf(3, 7, 9), setOf(7), pendingId = 9))

    @Test fun nothingToFree() = assertEquals(emptySet<Int>(), orphanWidgetIds(intArrayOf(7), setOf(7), null))

    @Test fun sweepDeletesOnlyOrphans() {
        val binder = FakeBinder()
        WidgetJanitor(hostIds = { intArrayOf(3, 7) }, binder = binder, pendingId = { null }).sweep(setOf(7))
        assertEquals(listOf(3), binder.deleted)
    }

    @Test fun sweepSparesPending() {
        val binder = FakeBinder()
        WidgetJanitor(hostIds = { intArrayOf(3, 7) }, binder = binder, pendingId = { 3 }).sweep(setOf(7))
        assertEquals(emptyList<Int>(), binder.deleted)
    }
}
