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
            DropPlan.PlaceAndDisplace(desk(0, 0), 2, Cell(1, 0)),
            GridLogic.planDrop(listOf(item(2, 0, 0)), null, desk(0, 0), config),
        )
    }

    @Test
    fun planDrop_movingItemFreesItsOldCell() {
        val items = fullPage(skip = setOf(0 to 0, 4 to 5)) + item(2, 0, 0) + item(1, 4, 5)
        assertEquals(
            DropPlan.PlaceAndDisplace(desk(0, 0), 2, Cell(4, 5)),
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
        assertEquals(DropPlan.PlaceAndDisplace(desk(0, 0), 2, Cell(1, 0)), plan)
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
        assertEquals(2L, (plan as DropPlan.PlaceAndDisplace).displacedId)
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
}
