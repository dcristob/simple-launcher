package io.github.simplelauncher.widget

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetJanitorTest {

    @Test fun orphansAreHostIdsNotInLayout() =
        assertEquals(setOf(3), orphanWidgetIds(intArrayOf(3, 7, 9), setOf(7), pendingId = 9))

    @Test fun nothingToFree() = assertEquals(emptySet<Int>(), orphanWidgetIds(intArrayOf(7), setOf(7), null))

    @Test fun sweepDeletesOnlyOrphans() = runTest {
        val binder = FakeBinder()
        WidgetJanitor(hostIds = { intArrayOf(3, 7) }, binder = binder, pendingId = { null }, layoutIds = { setOf(7) }).sweep()
        assertEquals(listOf(3), binder.deleted)
    }

    @Test fun sweepSparesPending() = runTest {
        val binder = FakeBinder()
        WidgetJanitor(hostIds = { intArrayOf(3, 7) }, binder = binder, pendingId = { 3 }, layoutIds = { setOf(7) }).sweep()
        assertEquals(emptyList<Int>(), binder.deleted)
    }

    /**
     * Host IDs first, then the pending ID, then the layout: an ID allocated after the host read is
     * never seen, and one placed after the pending read is already in the layout.
     */
    @Test fun readsHostThenPendingThenLayout() = runTest {
        val order = mutableListOf<String>()
        WidgetJanitor(
            hostIds = { order += "host"; intArrayOf() },
            binder = FakeBinder(),
            pendingId = { order += "pending"; null },
            layoutIds = { order += "layout"; emptySet() },
        ).sweep()
        assertEquals(listOf("host", "pending", "layout"), order)
    }
}
