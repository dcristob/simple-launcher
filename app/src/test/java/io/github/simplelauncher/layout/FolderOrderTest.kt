package io.github.simplelauncher.layout

import io.github.simplelauncher.apps.AppKey
import org.junit.Assert.assertEquals
import org.junit.Test

class FolderOrderTest {

    private val entries = listOf("a", "b", "c", "d").mapIndexed { i, n -> FolderEntry(i + 1L, AppKey(n, "$n.Main", 0)) }
    private fun names(list: List<FolderEntry>) = list.joinToString("") { it.app.packageName }

    @Test fun move_forward() = assertEquals("bcad", names(FolderOrder.move(entries, 1, 2)))

    @Test fun move_backward() = assertEquals("dabc", names(FolderOrder.move(entries, 4, 0)))

    @Test fun move_clampsRank() {
        assertEquals("bcda", names(FolderOrder.move(entries, 1, 99)))
        assertEquals("cabd", names(FolderOrder.move(entries, 3, -1)))
    }

    @Test fun move_unknownIdNoop() = assertEquals(entries, FolderOrder.move(entries, 42, 0))
}
