package io.github.simplelauncher.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetCatalogTest {

    private val cell = CellSize(80f, 115f)

    private fun spec(pkg: String, label: String, user: Long = 0, minW: Int = 100, show: Boolean = true) =
        WidgetSpec(WidgetProvider(pkg, "$pkg.$label", user), label, minW, 100, showInPicker = show)

    private val labels = mapOf("z" to "Zed", "a1" to "Ápple", "a2" to "apple")

    private fun groups(specs: List<WidgetSpec>, label: (String, Long) -> String? = { p, _ -> labels[p] }) =
        WidgetCatalog.groups(specs, label, cell, 5, 6)

    @Test fun groupsByAppSortedByLabel() {
        val g = groups(listOf(spec("z", "Clock"), spec("a1", "Weather"), spec("a2", "Notes"), spec("z", "Alarm")))
        assertEquals(setOf("Ápple", "apple"), g.take(2).map { it.appLabel }.toSet())
        assertEquals("Zed", g[2].appLabel)
        assertEquals(listOf("Alarm", "Clock"), g[2].widgets.map { it.spec.label })
    }

    @Test fun sameAppOtherUserIsOwnGroup() {
        val g = groups(listOf(spec("z", "Clock", user = 0), spec("z", "Clock", user = 10)))
        assertEquals(listOf(0L, 10L), g.map { it.userSerial })
    }

    @Test fun hiddenAndTooBigDropped() {
        val g = groups(listOf(spec("z", "Hidden", show = false), spec("a1", "Huge", minW = 600), spec("a2", "Notes")))
        assertEquals(listOf("apple"), g.map { it.appLabel })
    }

    @Test fun labelFallsBackToPackage() {
        assertEquals("z", groups(listOf(spec("z", "Clock")), { _, _ -> null }).single().appLabel)
    }
}
