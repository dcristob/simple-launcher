package io.github.simplelauncher.nova

import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.backup.SettingValue
import io.github.simplelauncher.search.SearchEngines
import io.github.simplelauncher.settings.SearchBarPosition
import io.github.simplelauncher.settings.SearchCodec
import io.github.simplelauncher.settings.SearchSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class NovaSearchTest {

    /** The imported settings read back through the codec. */
    private fun read(r: NovaSearchImport): SearchSettings {
        val p = mutablePreferencesOf()
        for ((k, v) in r.settings) {
            if (v is SettingValue.Str) p[stringPreferencesKey(k)] = v.value
            if (v is SettingValue.Int) p[androidx.datastore.preferences.core.intPreferencesKey(k)] = v.value
        }
        return SearchCodec.read(p)
    }

    @Test fun ownersSetup() {
        val r = NovaSearch.map(mapOf("searchbar_placement" to "DOCK_BELOW_ICONS", "drawer_search_providers" to """[["GOOGLE"],["DDG"],["PLAY"]]"""))
        val s = read(r)
        assertEquals(SearchBarPosition.BELOW_DOCK, s.bar)
        assertEquals(listOf(SearchEngines.GOOGLE, SearchEngines.DUCKDUCKGO, SearchEngines.PLAY_STORE), s.engines)
        assertEquals(0, r.skippedProviders)
    }

    @Test fun unknownProvidersCounted() {
        val r = NovaSearch.map(mapOf("drawer_search_providers" to """[["GOOGLE"],["BING"],["AMAZON"]]"""))
        assertEquals(listOf(SearchEngines.GOOGLE), read(r).engines)
        assertEquals(2, r.skippedProviders)
    }

    @Test fun malformedProvidersIgnored() {
        val r = NovaSearch.map(mapOf("drawer_search_providers" to "[[GOOGLE"))
        assertTrue(r.settings.keys.none { it.startsWith("search.engine") })
        assertEquals(0, r.skippedProviders)
    }

    @Test fun emptyProviderListIsWritten() {
        val r = NovaSearch.map(mapOf("drawer_search_providers" to "[]"))
        assertEquals(SettingValue.Int(0), r.settings["search.engines.count"])
    }

    @Test fun duplicatesCollapse() {
        val r = NovaSearch.map(mapOf("drawer_search_providers" to """[["DDG"],["DDG"]]"""))
        assertEquals(listOf(SearchEngines.DUCKDUCKGO), read(r).engines)
    }

    @Test fun otherPlacementIsOff() {
        val r = NovaSearch.map(mapOf("searchbar_placement" to "DOCK_ABOVE_ICONS"))
        assertFalse("search.bar" in r.settings)
    }

    @Test fun contactsFlagReportedNotSet() {
        val r = NovaSearch.map(mapOf("branch_search_contacts" to true))
        assertTrue(r.contactsWasOn)
        assertFalse("search.contacts" in r.settings)
    }
}
