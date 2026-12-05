package io.github.simplelauncher.layout

import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.widget.WidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LayoutFitTest {

    private val big = LayoutConfig(5, 6, 5)

    private fun app(id: Long, x: Int, y: Int, page: Int = 0, container: Container = Container.DESKTOP) =
        HomeItem(id, container, page, x, y, ItemContent.App(AppKey("p$id", "p$id.Main", 0)))

    private fun widget(id: Long, x: Int, y: Int, spanX: Int, spanY: Int, page: Int = 0) =
        HomeItem(id, Container.DESKTOP, page, x, y, ItemContent.Widget(WidgetProvider("w", "w.P", 0), 1), spanX, spanY)

    private fun dock(id: Long, slot: Int) = app(id, slot, 0, container = Container.DOCK)

    private fun fullPage(cols: Int, rows: Int, page: Int = 0, firstId: Long = 1000): List<HomeItem> =
        (0 until rows).flatMap { y -> (0 until cols).map { x -> app(firstId + y * cols + x, x, y, page) } }

    /** The layout after applying [plan] to [items]. */
    private fun apply(items: List<HomeItem>, plan: FitPlan): List<HomeItem> {
        val byId = plan.changes.associateBy { it.id }
        return items.map { i ->
            byId[i.id]?.let { c -> i.copy(container = c.container, page = c.page, x = c.x, y = c.y, spanX = c.spanX, spanY = c.spanY) } ?: i
        }
    }

    @Test fun growingChangesNothing() {
        val items = fullPage(5, 6) + widget(1, 0, 0, 2, 2, page = 1) + dock(2, 4)
        val plan = LayoutFit.plan(items, 2, LayoutConfig(6, 7, 6))
        assertEquals(emptyList<FitChange>(), plan.changes)
        assertEquals(2, plan.pageCount)
    }

    @Test fun fittingItemsKeepTheirCell() {
        val plan = LayoutFit.plan(listOf(app(1, 1, 1), app(2, 4, 5)), 1, LayoutConfig(4, 5, 5))
        assertTrue(plan.changes.none { it.id == 1L })
    }

    @Test fun overflowMovesToNearestFreeOnPage() {
        // (4,0) leaves a 4-wide grid; (3,0) is taken, so the nearest free cell to (3,0) is (2,0).
        val plan = LayoutFit.plan(listOf(app(1, 4, 0), app(2, 3, 0)), 1, LayoutConfig(4, 6, 5))
        assertEquals(listOf(FitChange(1, Container.DESKTOP, 0, 2, 0, 1, 1)), plan.changes)
        assertEquals(1, plan.pageCount)
    }

    @Test fun keptItemsAreNotDisplacedByMovedOnes() {
        // (4,0) is processed first in reading order, but (3,1) still fits and must keep its cell.
        val items = fullPage(4, 4).filterNot { it.x == 3 && it.y == 1 } + app(1, 4, 0) + app(2, 3, 1)
        val after = apply(items, LayoutFit.plan(items, 1, LayoutConfig(4, 4, 5)))
        assertEquals(Pair(3, 1), after.first { it.id == 2L }.let { it.x to it.y })
    }

    @Test fun fullPageSpillsToNewPage() {
        val items = fullPage(4, 4) + app(1, 4, 4)
        val plan = LayoutFit.plan(items, 1, LayoutConfig(4, 4, 5))
        assertEquals(listOf(FitChange(1, Container.DESKTOP, 1, 0, 0, 1, 1)), plan.changes)
        assertEquals(2, plan.pageCount)
    }

    @Test fun spillsFillNewPageBeforeNext() {
        // A full 5×5 page shrunk to 4×4: the 9 apps outside go to page 1 in reading order.
        val items = fullPage(5, 5)
        val plan = LayoutFit.plan(items, 1, LayoutConfig(4, 4, 5))
        val moved = plan.changes.sortedBy { it.y * 10 + it.x }
        assertEquals(9, moved.size)
        assertTrue(moved.all { it.page == 1 })
        assertEquals(listOf(0 to 0, 1 to 0, 2 to 0, 3 to 0, 0 to 1, 1 to 1, 2 to 1, 3 to 1, 0 to 2), moved.map { it.x to it.y })
        // Reading order of the originals: (4,0), (4,1), (4,2), (4,3), (0,4) … (4,4).
        assertEquals(1004L, plan.changes.first { it.x == 0 && it.y == 0 }.id)
        val two = LayoutFit.plan(fullPage(5, 5) + fullPage(4, 4, page = 1, firstId = 2000), 2, LayoutConfig(4, 4, 5))
        assertEquals(3, two.pageCount)
        assertTrue(two.changes.all { it.page == 2 })
    }

    @Test fun wideWidgetClampedToGrid() {
        val plan = LayoutFit.plan(listOf(widget(1, 0, 0, 5, 2)), 1, LayoutConfig(4, 6, 5))
        assertEquals(listOf(FitChange(1, Container.DESKTOP, 0, 0, 0, 4, 2)), plan.changes)
    }

    @Test fun widgetKeepsSpanWhenItFits() {
        val plan = LayoutFit.plan(listOf(widget(1, 3, 3, 2, 2)), 1, LayoutConfig(4, 5, 5))
        assertEquals(listOf(FitChange(1, Container.DESKTOP, 0, 2, 3, 2, 2)), plan.changes)
    }

    @Test fun readingOrderDecidesWhoStays() {
        // Two items that both fit but overlap (a stored state that shouldn't exist): the first in (y, x, id) stays.
        val plan = LayoutFit.plan(listOf(app(2, 1, 1), app(1, 1, 1)), 1, big)
        assertEquals(listOf(2L), plan.changes.map { it.id })
    }

    @Test fun dockCompactsLeft() {
        val plan = LayoutFit.plan(listOf(dock(1, 0), dock(2, 3), dock(3, 4)), 1, LayoutConfig(5, 6, 3))
        val after = apply(listOf(dock(1, 0), dock(2, 3), dock(3, 4)), plan)
        assertEquals(listOf(1L to 0, 2L to 1, 3L to 2), after.sortedBy { it.x }.map { it.id to it.x })
        assertTrue(after.all { it.container == Container.DOCK })
    }

    @Test fun dockOverflowGoesHome() {
        val items = (0..4).map { dock(it + 1L, it) } + app(10, 0, 0, page = 1)
        val plan = LayoutFit.plan(items, 2, LayoutConfig(5, 6, 3), homePage = 1)
        val after = apply(items, plan)
        assertEquals(listOf(1L, 2L, 3L), after.filter { it.container == Container.DOCK }.map { it.id })
        val moved = after.filter { it.id in setOf(4L, 5L) }
        assertTrue(moved.all { it.container == Container.DESKTOP && it.page == 1 })
        assertEquals(listOf(1 to 0, 2 to 0), moved.map { it.x to it.y })
    }

    @Test fun dockOverflowToNewPageWhenFull() {
        val items = fullPage(5, 6) + (0..4).map { dock(it + 1L, it) }
        val plan = LayoutFit.plan(items, 1, LayoutConfig(5, 6, 4))
        val moved = apply(items, plan).first { it.id == 5L }
        assertEquals(Triple(Container.DESKTOP, 1, 0 to 0), Triple(moved.container, moved.page, moved.x to moved.y))
        assertEquals(2, plan.pageCount)
    }

    @Test fun neverLosesAnItem() {
        val rnd = Random(42)
        repeat(200) { round ->
            val from = LayoutConfig(rnd.nextInt(3, 9), rnd.nextInt(3, 11), rnd.nextInt(3, 8))
            val pages = rnd.nextInt(1, 4)
            val items = mutableListOf<HomeItem>()
            var id = 1L
            for (page in 0 until pages) {
                repeat(rnd.nextInt(0, from.columns * from.rows)) {
                    val sx = if (rnd.nextInt(5) == 0) rnd.nextInt(1, minOf(4, from.columns) + 1) else 1
                    val sy = if (sx > 1) rnd.nextInt(1, minOf(3, from.rows) + 1) else 1
                    val x = rnd.nextInt(0, from.columns - sx + 1)
                    val y = rnd.nextInt(0, from.rows - sy + 1)
                    val area = Area(x, y, sx, sy)
                    if (items.none { it.container == Container.DESKTOP && it.page == page && it.area.overlaps(area) }) {
                        items += if (sx > 1 || sy > 1) widget(id++, x, y, sx, sy, page) else app(id++, x, y, page)
                    }
                }
            }
            (0 until from.dockSlots).filter { rnd.nextBoolean() }.forEach { items += dock(id++, it) }
            val to = LayoutConfig(rnd.nextInt(3, 9), rnd.nextInt(3, 11), rnd.nextInt(3, 8))
            val plan = LayoutFit.plan(items, pages, to, homePage = rnd.nextInt(0, pages))
            val after = apply(items, plan)
            assertEquals("round $round: ids", items.map { it.id }.toSet(), after.map { it.id }.toSet())
            for (i in after) {
                val (cols, rows) = if (i.container == Container.DOCK) to.dockSlots to 1 else to.columns to to.rows
                assertTrue("round $round: $i in bounds of $to", i.x >= 0 && i.y >= 0 && i.x + i.spanX <= cols && i.y + i.spanY <= rows)
                assertTrue("round $round: page", i.page in 0 until plan.pageCount || i.container == Container.DOCK)
            }
            for ((a, b) in after.flatMapIndexed { n, a -> after.drop(n + 1).map { a to it } }) {
                val samePlace = a.container == b.container && (a.container == Container.DOCK || a.page == b.page)
                assertFalse("round $round: $a overlaps $b", samePlace && a.area.overlaps(b.area))
            }
        }
    }
}
