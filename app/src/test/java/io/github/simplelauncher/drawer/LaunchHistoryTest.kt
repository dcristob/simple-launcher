package io.github.simplelauncher.drawer

import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.settings.DrawerRow
import org.junit.Assert.assertEquals
import org.junit.Test

class LaunchHistoryTest {

    private fun k(p: String) = AppKey(p, "$p.Main", 0)

    @Test fun recordCountsAndStamps() {
        var list = LaunchHistory.record(emptyList(), k("a"), 10)
        list = LaunchHistory.record(list, k("a"), 20)
        list = LaunchHistory.record(list, k("b"), 15)
        assertEquals(Launch(k("a"), 2, 20), list.single { it.key == k("a") })
        assertEquals(Launch(k("b"), 1, 15), list.single { it.key == k("b") })
    }

    @Test fun keepsFiftyMostRecent() {
        var list = emptyList<Launch>()
        repeat(60) { list = LaunchHistory.record(list, k("p$it"), it.toLong()) }
        assertEquals(50, list.size)
        assertEquals((10 until 60).map { k("p$it") }.toSet(), list.map { it.key }.toSet())
    }

    @Test fun frequentOrdersByCountThenRecency() {
        val list = listOf(Launch(k("a"), 3, 1), Launch(k("b"), 5, 2), Launch(k("c"), 3, 9))
        assertEquals(listOf(k("b"), k("c"), k("a")), LaunchHistory.ranked(list, DrawerRow.FREQUENT))
        assertEquals(listOf(k("c"), k("b"), k("a")), LaunchHistory.ranked(list, DrawerRow.RECENT))
        assertEquals(emptyList<AppKey>(), LaunchHistory.ranked(list, DrawerRow.OFF))
    }

    @Test fun decodeSkipsMalformed() {
        val good = Launch(k("x"), 3, 5)
        val text = "bad\n" + LaunchHistory.encode(listOf(good)) + "\nx\tnotanumber\t5"
        assertEquals(listOf(good), LaunchHistory.decode(text))
        assertEquals(listOf(good), LaunchHistory.decode(LaunchHistory.encode(listOf(good))))
    }
}
