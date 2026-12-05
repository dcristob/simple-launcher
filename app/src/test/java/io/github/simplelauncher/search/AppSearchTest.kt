package io.github.simplelauncher.search

import io.github.simplelauncher.apps.AppInfo
import io.github.simplelauncher.apps.AppKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSearchTest {

    private fun app(label: String, pkg: String = label.lowercase().replace(" ", ""), user: Long = 0) =
        AppInfo(AppKey(pkg, "$pkg.Main", user), label)

    @Test
    fun normalize_stripsAccentsAndCase() {
        assertEquals("cafe", AppSearch.normalize("Café"))
    }

    @Test
    fun search_isAccentInsensitive() {
        assertEquals(listOf("Café"), AppSearch.search(listOf(app("Café"), app("Maps")), "cafe").map { it.label })
    }

    @Test
    fun search_isCaseInsensitive() {
        assertEquals(listOf("Maps"), AppSearch.search(listOf(app("Maps"), app("Phone")), "MAPS").map { it.label })
    }

    @Test
    fun search_rankOrder() {
        // label-prefix > word-prefix > substring > subsequence; ties alphabetical
        val apps = listOf(app("Google Maps"), app("Maps"), app("Amazon"), app("Mail Assistant"), app("Contacts"))
        assertEquals(
            listOf("Mail Assistant", "Maps", "Google Maps", "Amazon"),
            AppSearch.search(apps, "ma").map { it.label },
        )
    }

    @Test
    fun search_subsequenceMatches() {
        assertEquals(listOf("WhatsApp"), AppSearch.search(listOf(app("WhatsApp"), app("Phone")), "wap").map { it.label })
    }

    @Test
    fun search_blankQueryReturnsAllAlphabetical() {
        assertEquals(
            listOf("alpha", "Beta", "Zed"),
            AppSearch.search(listOf(app("Zed"), app("Beta"), app("alpha")), "  ").map { it.label },
        )
    }

    @Test
    fun search_noMatchReturnsEmpty() {
        assertTrue(AppSearch.search(listOf(app("Maps")), "xyz").isEmpty())
    }

    @Test
    fun search_keepsSameLabelDifferentUsers() {
        assertEquals(2, AppSearch.search(listOf(app("Gmail", user = 0), app("Gmail", user = 10)), "gm").size)
    }

    @Test
    fun appKey_roundTrips() {
        val k = AppKey("a.b", "a.b.C", 10)
        assertEquals(k, AppKey.unflatten(k.flatten()))
    }

    @Test
    fun appKey_unflattenGarbageIsNull() {
        assertNull(AppKey.unflatten("nonsense"))
    }

    @Test
    fun matchesCustomOrSystemName() {
        val mail = AppInfo(AppKey("g", "g.Main", 0), "Mail", systemLabel = "Gmail")
        val apps = listOf(mail, app("Maps"))
        assertEquals(listOf(mail), AppSearch.search(apps, "gm"))
        assertEquals(listOf(mail), AppSearch.search(apps, "mai"))
        // "ma" is a label prefix for both; "Mail" stays a prefix match although "Gmail" only contains it.
        assertEquals(listOf("Mail", "Maps"), AppSearch.search(apps, "ma").map { it.label })
    }
}
