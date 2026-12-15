package io.github.simplelauncher.settings

import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.simplelauncher.search.EngineKind
import io.github.simplelauncher.search.SearchEngine
import io.github.simplelauncher.search.SearchEngines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchCodecTest {

    @Test fun defaultsStoreNothing() {
        val p = mutablePreferencesOf()
        SearchCodec.write(p, SearchSettings())
        assertTrue(p.asMap().isEmpty())
        assertEquals(SearchSettings(), SearchCodec.read(p))
    }

    @Test fun roundTrip() {
        val s = SearchSettings(
            SearchBarPosition.BELOW_DOCK, true,
            listOf(SearchEngines.DUCKDUCKGO, SearchEngine("YT", EngineKind.APP_SEARCH, packageName = "com.google.android.youtube")),
        )
        val p = mutablePreferencesOf(); SearchCodec.write(p, s)
        assertEquals(s, SearchCodec.read(p))
    }

    @Test fun emptyListIsCountZero() {
        val p = mutablePreferencesOf(); SearchCodec.write(p, SearchSettings(engines = emptyList()))
        assertEquals(0, p[intPreferencesKey("search.engines.count")])
        assertEquals(emptyList<SearchEngine>(), SearchCodec.read(p).engines)
    }

    @Test fun shrinkingRemovesStaleIndexedKeys() {
        val p = mutablePreferencesOf()
        SearchCodec.write(p, SearchSettings(engines = List(5) { SearchEngines.GOOGLE.copy(name = "G$it") }))
        SearchCodec.write(p, SearchSettings(engines = listOf(SearchEngines.GOOGLE.copy(name = "only"))))
        assertTrue(p.asMap().keys.none { it.name.startsWith("search.engine.1.") })
    }

    @Test fun backToDefaultsRemovesEngineKeys() {
        val p = mutablePreferencesOf()
        SearchCodec.write(p, SearchSettings(engines = listOf(SearchEngines.GOOGLE.copy(name = "x"))))
        SearchCodec.write(p, SearchSettings())
        assertTrue(p.asMap().isEmpty())
    }

    @Test fun badStoredEnginesDropped() {
        val p = mutablePreferencesOf(
            intPreferencesKey("search.engines.count") to 50,
            stringPreferencesKey("search.engine.0.name") to "Bad", stringPreferencesKey("search.engine.0.kind") to "LINK",
            stringPreferencesKey("search.engine.0.template") to "javascript:%s",
            // index 1 missing entirely
            stringPreferencesKey("search.engine.2.name") to "Ok", stringPreferencesKey("search.engine.2.kind") to "LINK",
            stringPreferencesKey("search.engine.2.template") to "https://x/?q=%s",
            stringPreferencesKey("search.engine.3.name") to "K", stringPreferencesKey("search.engine.3.kind") to "NOPE",
        )
        assertEquals(listOf(SearchEngine("Ok", EngineKind.LINK, "https://x/?q=%s")), SearchCodec.read(p).engines)
    }

    @Test fun overLongPackageDropped() {
        val p = mutablePreferencesOf(
            intPreferencesKey("search.engines.count") to 1,
            stringPreferencesKey("search.engine.0.name") to "Long", stringPreferencesKey("search.engine.0.kind") to "APP_SEARCH",
            stringPreferencesKey("search.engine.0.package") to "a".repeat(1_025),
        )
        assertEquals(emptyList<SearchEngine>(), SearchCodec.read(p).engines)
    }

    @Test fun storedNameIsTrimmed() {
        val p = mutablePreferencesOf(
            intPreferencesKey("search.engines.count") to 1,
            stringPreferencesKey("search.engine.0.name") to "  Ok ", stringPreferencesKey("search.engine.0.kind") to "LINK",
            stringPreferencesKey("search.engine.0.template") to "https://x/?q=%s",
        )
        assertEquals("Ok", SearchCodec.read(p).engines.single().name)
    }

    @Test fun unknownBarIsOff() =
        assertEquals(SearchBarPosition.OFF, SearchCodec.read(mutablePreferencesOf(stringPreferencesKey("search.bar") to "TOP")).bar)
}
