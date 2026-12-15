package io.github.simplelauncher.settings

import io.github.simplelauncher.search.EngineKind
import io.github.simplelauncher.search.EngineListOps
import io.github.simplelauncher.search.SearchEngine
import org.junit.Assert.assertEquals
import org.junit.Test

class EngineEditTest {
    private fun e(n: String) = SearchEngine(n, EngineKind.LINK, "https://x/?q=%s")

    @Test fun successiveEditsBothApplyToTheStoredValue() {
        var stored = SearchSettings(engines = listOf(e("a"), e("b"), e("c")))
        val update = { change: (SearchSettings) -> SearchSettings -> stored = change(stored) }
        // Both taps were composed against the same three-engine list.
        update(engineEdit { EngineListOps.moveUp(it, 2) })
        update(engineEdit { EngineListOps.remove(it, 0) })
        assertEquals(listOf(e("c"), e("b")), stored.engines)
    }

    @Test fun nullResultLeavesSettingsUnchanged() {
        val s = SearchSettings(engines = listOf(e("a")))
        assertEquals(s, engineEdit { EngineListOps.upsert(it, null, SearchEngine("", EngineKind.LINK, "x")) }(s))
    }
}
