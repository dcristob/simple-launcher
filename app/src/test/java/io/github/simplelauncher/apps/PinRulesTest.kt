package io.github.simplelauncher.apps

import io.github.simplelauncher.layout.AppPresence
import org.junit.Assert.assertEquals
import org.junit.Test

class PinRulesTest {
    private val isBrowser = { pkg: String -> pkg == "browser" }
    private fun pin(pkg: String, id: String, enabled: Boolean = true) =
        PinnedShortcut(shortcutKey(pkg, id, 0), "label $id", enabled)

    @Test fun `pinnedApps keeps enabled pins, browser ones in the drawer`() {
        val a = pin("browser", "a")
        val c = pin("maps", "c")
        val result = pinnedApps(listOf(a, pin("browser", "b", enabled = false), c, pin("maps", "d", enabled = false)), isBrowser)
        assertEquals(listOf(AppInfo(a.key, "label a"), AppInfo(c.key, "label c", inDrawer = false)), result)
    }

    @Test fun `presence follows lookup`() {
        assertEquals(AppPresence.Unknown, shortcutPresence(PinLookup.ProfileUnavailable))
        assertEquals(AppPresence.Unknown, shortcutPresence(PinLookup.Failed))
        assertEquals(AppPresence.Missing, shortcutPresence(PinLookup.NotPinned))
        assertEquals(AppPresence.Present, shortcutPresence(PinLookup.Found(pin("maps", "a"))))
        assertEquals(AppPresence.Missing, shortcutPresence(PinLookup.Found(pin("maps", "a", enabled = false))))
    }

    @Test fun `orphanedPins lists unplaced non-browser shortcut pins once`() {
        val a = shortcutKey("maps", "a", 0)
        val b = shortcutKey("maps", "b", 0)
        val c = shortcutKey("browser", "c", 0)
        val d = AppKey("maps", "maps.Main", 0)
        val result = orphanedPins(listOf(a, b, c, d, a), { it == b }, isBrowser)
        assertEquals(listOf(a), result)
    }
}
