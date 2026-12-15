package io.github.simplelauncher.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EngineListOpsTest {
    private fun e(n: String) = SearchEngine(n, EngineKind.LINK, "https://x/?q=%s")
    private val list = listOf(e("a"), e("b"), e("c"))

    @Test fun moveUpAtTopIsNoOp() = assertEquals(list, EngineListOps.moveUp(list, 0))
    @Test fun moveDownAtEndIsNoOp() = assertEquals(list, EngineListOps.moveDown(list, 2))
    @Test fun moveUpSwaps() = assertEquals(listOf(e("b"), e("a"), e("c")), EngineListOps.moveUp(list, 1))
    @Test fun moveDownSwaps() = assertEquals(listOf(e("a"), e("c"), e("b")), EngineListOps.moveDown(list, 1))
    @Test fun outOfRangeIsNoOp() {
        assertEquals(list, EngineListOps.moveUp(list, 9))
        assertEquals(list, EngineListOps.moveDown(list, -1))
        assertEquals(list, EngineListOps.remove(list, 3))
    }

    @Test fun removeDropsRightItem() = assertEquals(listOf(e("a"), e("c")), EngineListOps.remove(list, 1))

    @Test fun upsertAppends() = assertEquals(list + e("d"), EngineListOps.upsert(list, null, e("d")))
    @Test fun upsertNullAtLimit() {
        val full = List(SearchEngines.MAX_ENGINES) { e("n$it") }
        assertNull(EngineListOps.upsert(full, null, e("x")))
        assertEquals(full.size, EngineListOps.upsert(full, 3, e("x"))!!.size)
    }
    @Test fun upsertReplacesInPlace() = assertEquals(listOf(e("a"), e("z"), e("c")), EngineListOps.upsert(list, 1, e("z")))
    @Test fun upsertNullForInvalid() {
        assertNull(EngineListOps.upsert(list, null, SearchEngine("", EngineKind.LINK, "https://x/?q=%s")))
        assertNull(EngineListOps.upsert(list, 1, SearchEngine("ok", EngineKind.LINK, "ftp://x/%s")))
    }
    @Test fun upsertOutOfRangeIndexIsUnchanged() = assertEquals(list, EngineListOps.upsert(list, 7, e("z")))
}
