package io.github.simplelauncher.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchEngineTest {
    @Test fun encodesOnceAsPercentTwenty() {
        assertEquals("a%20b%26c%23d%25e%2Bf", SearchEngines.encode("a b&c#d%e+f"))
        assertEquals("%C3%B1and%C3%BA", SearchEngines.encode("ñandú"))
    }

    @Test fun expandFillsEveryPlaceholder() {
        assertEquals("https://x/?q=a%20b&r=a%20b", SearchEngines.expand("https://x/?q=%s&r=%s", "a b"))
    }

    @Test fun literalPercentSInQueryIsNotReexpanded() {
        assertEquals("https://x/?q=%25s", SearchEngines.expand("https://x/?q=%s", "%s"))
    }

    @Test fun builtInsAreValid() = SearchEngines.DEFAULTS.forEach { assertNull(it.name, it.problem()) }

    @Test fun refusedSchemes() {
        for (t in listOf("javascript:%s", "intent://%s#Intent;end", "file:///%s", "content://x/%s", "%s"))
            assertEquals(t, EngineProblem.SCHEME, SearchEngine("x", EngineKind.LINK, t).problem())
        assertNull(SearchEngine("x", EngineKind.LINK, "HTTPS://x/?q=%s").problem())
        assertNull(SearchEngine("x", EngineKind.LINK, "geo:0,0?q=%s").problem())
    }

    @Test fun otherProblems() {
        assertEquals(EngineProblem.NAME, SearchEngine("  ", EngineKind.LINK, "https://x/%s").problem())
        assertEquals(EngineProblem.NAME, SearchEngine("n".repeat(41), EngineKind.LINK, "https://x/%s").problem())
        assertEquals(EngineProblem.TEMPLATE_MISSING_QUERY, SearchEngine("x", EngineKind.LINK, "https://x/").problem())
        assertEquals(EngineProblem.TEMPLATE_TOO_LONG, SearchEngine("x", EngineKind.LINK, "https://x/%s" + "a".repeat(1000)).problem())
        assertEquals(EngineProblem.PACKAGE, SearchEngine("x", EngineKind.APP_SEARCH).problem())
        assertNull(SearchEngine("YouTube", EngineKind.APP_SEARCH, packageName = "com.google.android.youtube").problem())
    }
}
