package io.github.simplelauncher.layout

import io.github.simplelauncher.apps.AppKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GridLogicTest {

    private val config = LayoutConfig(columns = 5, rows = 6, dockSlots = 5)

    private fun item(id: Long, x: Int, y: Int, container: Container = Container.DESKTOP, page: Int = 0) =
        HomeItem(id, container, page, x, y, ItemContent.App(AppKey("p$id", "p$id.Main", 0)))

    private fun folder(id: Long, x: Int, y: Int, container: Container = Container.DESKTOP) =
        HomeItem(id, container, 0, x, y, ItemContent.Folder("", listOf(FolderEntry(id * 10, AppKey("f$id", "f$id.Main", 0)))))

    private fun dock(slot: Int) = DropTarget(Container.DOCK, 0, Cell(slot, 0))

    private fun fullPage(page: Int = 0, skip: Set<Pair<Int, Int>> = emptySet()): List<HomeItem> {
        var id = 100L
        return (0 until 6).flatMap { y -> (0 until 5).map { x -> x to y } }
            .filterNot { it in skip }
            .map { (x, y) -> item(id++, x, y, page = page) }
    }

    private fun desk(x: Int, y: Int, page: Int = 0) = DropTarget(Container.DESKTOP, page, Cell(x, y))

    @Test
    fun firstFree_scansRowMajor() {
        assertEquals(Cell(2, 0), GridLogic.firstFree(listOf(item(1, 0, 0), item(2, 1, 0)), Container.DESKTOP, 0, config))
    }

    @Test
    fun firstFree_nullWhenPageFull() {
        assertNull(GridLogic.firstFree(fullPage(), Container.DESKTOP, 0, config))
    }

    @Test
    fun firstFree_dockUsesSlots() {
        val two = listOf(item(1, 0, 0, Container.DOCK), item(2, 1, 0, Container.DOCK))
        assertEquals(Cell(2, 0), GridLogic.firstFree(two, Container.DOCK, 0, config))
        val five = (0 until 5).map { item(it.toLong(), it, 0, Container.DOCK) }
        assertNull(GridLogic.firstFree(five, Container.DOCK, 0, config))
    }

    @Test
    fun isFree_ignoresDraggedItemItself() {
        assertTrue(GridLogic.isFree(listOf(item(7, 1, 1)), Container.DESKTOP, 0, Cell(1, 1), config, ignoreId = 7))
        assertFalse(GridLogic.isFree(listOf(item(7, 1, 1)), Container.DESKTOP, 0, Cell(1, 1), config))
    }

    @Test
    fun isFree_outOfBoundsIsFalse() {
        assertFalse(GridLogic.isFree(emptyList(), Container.DESKTOP, 0, Cell(5, 0), config))
        assertFalse(GridLogic.isFree(emptyList(), Container.DESKTOP, 0, Cell(0, 6), config))
    }

    @Test
    fun nearestFree_prefersClosestThenTopLeft() {
        val items = listOf(item(1, 2, 2), item(2, 2, 1), item(3, 1, 2), item(4, 3, 2), item(5, 2, 3))
        assertEquals(Cell(1, 1), GridLogic.nearestFree(items, Container.DESKTOP, 0, Cell(2, 2), config))
    }

    @Test
    fun planDrop_emptyCellPlaces() {
        assertEquals(DropPlan.Place(desk(3, 3)), GridLogic.planDrop(listOf(item(1, 0, 0)), null, desk(3, 3), config))
    }

    @Test
    fun planDrop_ontoOwnCellPlaces() {
        assertEquals(DropPlan.Place(desk(0, 0)), GridLogic.planDrop(listOf(item(1, 0, 0)), 1, desk(0, 0), config))
    }

    @Test
    fun planDrop_occupiedDisplacesToNearest() {
        assertEquals(
            DropPlan.PlaceAndDisplace(desk(0, 0), listOf(Move(2, Cell(1, 0)))),
            GridLogic.planDrop(listOf(item(2, 0, 0)), null, desk(0, 0), config),
        )
    }

    @Test
    fun planDrop_movingItemFreesItsOldCell() {
        val items = fullPage(skip = setOf(0 to 0, 4 to 5)) + item(2, 0, 0) + item(1, 4, 5)
        assertEquals(
            DropPlan.PlaceAndDisplace(desk(0, 0), listOf(Move(2, Cell(4, 5)))),
            GridLogic.planDrop(items, 1, desk(0, 0), config),
        )
    }

    @Test
    fun planDrop_fullPageRejects() {
        assertEquals(DropPlan.Reject, GridLogic.planDrop(fullPage(), null, desk(2, 2), config))
    }

    @Test
    fun planDrop_fullDockRejects() {
        val five = (0 until 5).map { item(it.toLong(), it, 0, Container.DOCK) }
        assertEquals(
            DropPlan.Reject,
            GridLogic.planDrop(five, null, DropTarget(Container.DOCK, 0, Cell(2, 0)), config),
        )
    }

    @Test
    fun planDrop_otherPageIsIndependent() {
        assertEquals(DropPlan.Place(desk(0, 0, page = 1)), GridLogic.planDrop(fullPage(), null, desk(0, 0, page = 1), config))
    }

    @Test
    fun planDrop_centerOnAppCreatesFolder() {
        assertEquals(DropPlan.CreateFolder(2), GridLogic.planDrop(listOf(item(2, 0, 0)), null, desk(0, 0), config, center = true))
    }

    @Test
    fun planDrop_centerOnFolderAddsToIt() {
        val items = listOf(item(1, 0, 0), folder(3, 1, 1))
        assertEquals(DropPlan.AddToFolder(3), GridLogic.planDrop(items, 1, desk(1, 1), config, center = true))
    }

    @Test
    fun planDrop_offCenterOnAppDisplaces() {
        val plan = GridLogic.planDrop(listOf(item(2, 0, 0)), null, desk(0, 0), config, center = false)
        assertEquals(DropPlan.PlaceAndDisplace(desk(0, 0), listOf(Move(2, Cell(1, 0)))), plan)
    }

    @Test
    fun planDrop_centerOnEmptyCellPlaces() {
        assertEquals(DropPlan.Place(desk(3, 3)), GridLogic.planDrop(listOf(item(2, 0, 0)), null, desk(3, 3), config, center = true))
    }

    @Test
    fun planDrop_centerOnOwnCellPlaces() {
        assertEquals(DropPlan.Place(desk(0, 0)), GridLogic.planDrop(listOf(item(1, 0, 0)), 1, desk(0, 0), config, center = true))
    }

    @Test
    fun planDrop_folderOntoAppCenterDisplaces() {
        val items = listOf(item(2, 0, 0), folder(3, 4, 4))
        val plan = GridLogic.planDrop(items, 3, desk(0, 0), config, center = true)
        assertTrue(plan is DropPlan.PlaceAndDisplace)
        assertEquals(listOf(2L), (plan as DropPlan.PlaceAndDisplace).moves.map { it.id })
    }

    @Test
    fun planDrop_centerOnFullDockAppCreatesFolder() {
        val items = (0 until 5).map { item(it + 1L, it, 0, container = Container.DOCK) }
        assertEquals(DropPlan.CreateFolder(3), GridLogic.planDrop(items, null, dock(2), config, center = true))
    }

    @Test
    fun planDrop_centerOnFullPageAppCreatesFolder() {
        assertEquals(DropPlan.CreateFolder(100), GridLogic.planDrop(fullPage(), null, desk(0, 0), config, center = true))
    }

    // --- Multi-cell items (widgets) ---

    private val wp = io.github.simplelauncher.widget.WidgetProvider("w", "w.W", 0)

    private fun widget(id: Long, x: Int, y: Int, sx: Int, sy: Int, page: Int = 0) =
        HomeItem(id, Container.DESKTOP, page, x, y, ItemContent.Widget(wp, id.toInt()), sx, sy)

    private fun app(id: Long, x: Int, y: Int) = item(id, x, y)

    @Test
    fun firstFreeAreaSkipsWidgets() {
        val items = listOf(widget(1, 0, 0, 2, 2))
        assertEquals(Cell(2, 0), GridLogic.firstFree(items, Container.DESKTOP, 0, config))
        assertEquals(Cell(2, 0), GridLogic.firstFreeArea(items, 0, Span(2, 2), config))
    }

    @Test
    fun firstFreeAreaNoneWhenFull() {
        assertNull(GridLogic.firstFreeArea(fullPage(skip = setOf(3 to 3)), 0, Span(2, 1), config))
        assertEquals(Cell(3, 3), GridLogic.firstFreeArea(fullPage(skip = setOf(3 to 3)), 0, Span(1, 1), config))
    }

    @Test
    fun fitsChecksBoundsAndOverlap() {
        val items = listOf(widget(1, 0, 0, 2, 2))
        assertFalse(GridLogic.fits(items, Container.DESKTOP, 0, Area(1, 1, 2, 2), config))
        assertTrue(GridLogic.fits(items, Container.DESKTOP, 0, Area(1, 1, 2, 2), config, ignoreId = 1))
        assertFalse(GridLogic.fits(emptyList(), Container.DESKTOP, 0, Area(4, 0, 2, 1), config))
    }

    @Test
    fun widgetDropOnFreeAreaPlaces() {
        assertEquals(DropPlan.Place(desk(3, 4)), GridLogic.planDrop(emptyList(), null, desk(3, 4), config, span = Span(2, 2)))
    }

    @Test
    fun widgetDropOffGridRejected() {
        assertEquals(DropPlan.Reject, GridLogic.planDrop(emptyList(), null, desk(4, 0), config, span = Span(2, 2)))
    }

    @Test
    fun widgetDropMovesNeighbours() {
        val plan = GridLogic.planDrop(listOf(app(1, 1, 1), app(2, 2, 1)), null, desk(1, 1), config, span = Span(2, 1))
        assertEquals(DropPlan.PlaceAndDisplace(desk(1, 1), listOf(Move(1, Cell(1, 0)), Move(2, Cell(2, 0)))), plan)
    }

    @Test
    fun widgetDropRejectedWhenNoRoom() {
        // The 2×1 area at (0,1) holds two apps, and only one cell is free for them.
        val items = fullPage(skip = setOf(0 to 0))
        assertEquals(DropPlan.Reject, GridLogic.planDrop(items, null, desk(0, 1), config, span = Span(2, 1)))
    }

    @Test
    fun appOnWidgetMovesWidget() {
        val plan = GridLogic.planDrop(listOf(widget(1, 0, 0, 2, 2)), null, desk(1, 1), config, center = true)
        assertEquals(DropPlan.PlaceAndDisplace(desk(1, 1), listOf(Move(1, Cell(2, 0)))), plan)
    }

    @Test
    fun appOnWidgetRejectedIfWidgetCannotMove() {
        // Everything outside the widget is full except one cell: no other 2×2 hole.
        val items = fullPage(skip = setOf(0 to 0, 1 to 0, 0 to 1, 1 to 1, 4 to 5)) + widget(1, 0, 0, 2, 2)
        assertEquals(DropPlan.Reject, GridLogic.planDrop(items, null, desk(0, 0), config, center = true))
    }

    @Test
    fun widgetNeverInDock() {
        assertEquals(DropPlan.Reject, GridLogic.planDrop(emptyList(), null, dock(0), config, span = Span(2, 1)))
        assertEquals(DropPlan.Reject, GridLogic.planDrop(listOf(widget(1, 0, 0, 1, 1)), 1, dock(0), config))
    }

    @Test
    fun widgetCenterDropMakesNoFolder() {
        val plan = GridLogic.planDrop(listOf(widget(1, 0, 0, 1, 1), app(2, 3, 3)), 1, desk(3, 3), config, center = true)
        assertEquals(DropPlan.PlaceAndDisplace(desk(3, 3), listOf(Move(2, Cell(3, 2)))), plan)
    }

    @Test
    fun resizeIntoFreeSpace() {
        assertEquals(DropPlan.Place(desk(0, 0)), GridLogic.planResize(listOf(widget(1, 0, 0, 2, 2)), 1, Area(0, 0, 3, 2), config))
    }

    @Test
    fun resizePushesNeighbour() {
        val plan = GridLogic.planResize(listOf(widget(1, 0, 0, 2, 2), app(2, 2, 0)), 1, Area(0, 0, 3, 2), config)
        assertEquals(DropPlan.PlaceAndDisplace(desk(0, 0), listOf(Move(2, Cell(3, 0)))), plan)
    }

    @Test
    fun resizeIgnoresItself() {
        assertEquals(DropPlan.Place(desk(0, 0)), GridLogic.planResize(listOf(widget(1, 0, 0, 3, 3)), 1, Area(0, 0, 2, 2), config))
    }

    @Test
    fun resizeOffGridRejected() {
        assertEquals(DropPlan.Reject, GridLogic.planResize(listOf(widget(1, 4, 0, 1, 1)), 1, Area(4, 0, 2, 1), config))
    }

    @Test
    fun addAppNeverInsideWidget() {
        val items = listOf(widget(1, 0, 0, 5, 1))
        assertFalse(GridLogic.isFree(items, Container.DESKTOP, 0, Cell(3, 0), config))
        assertEquals(Cell(0, 1), GridLogic.firstFree(items, Container.DESKTOP, 0, config))
    }
}
