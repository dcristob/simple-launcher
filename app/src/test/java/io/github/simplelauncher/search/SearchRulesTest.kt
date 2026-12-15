package io.github.simplelauncher.search

import io.github.simplelauncher.apps.app
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchRulesTest {
    private val g = SearchEngines.GOOGLE
    private val d = SearchEngines.DUCKDUCKGO

    @Test fun enterPrefersApp() {
        val a = app("Maps")
        assertEquals(EnterAction.Launch(a), enterAction("map", listOf(a), listOf(g, d)))
    }

    @Test fun enterFallsToFirstEngine() {
        assertEquals(EnterAction.Search(g), enterAction("zzz", emptyList(), listOf(g, d)))
    }

    @Test fun enterNullWhenNothing() {
        assertNull(enterAction("zzz", emptyList(), emptyList()))
    }

    @Test fun enterNullForBlank() {
        assertNull(enterAction("  ", listOf(app("Maps")), listOf(g)))
    }

    @Test fun shownAppCount() {
        assertEquals(6, shownAppCount(10, 6, false, true))
        assertEquals(10, shownAppCount(10, 6, true, true))
        assertEquals(10, shownAppCount(10, 6, false, false))
        assertEquals(3, shownAppCount(3, 6, false, true))
    }
}
