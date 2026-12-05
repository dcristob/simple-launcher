package io.github.simplelauncher.drag

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.layout.Cell
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.layout.DropTarget
import io.github.simplelauncher.layout.ItemContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class DragControllerTest {

    private var clock = 0L
    private val controller = DragController(now = { clock })
    private val app = AppKey("com.x", "com.x.Main", 0)

    private fun startAt(source: DragSource, x: Float, y: Float) {
        controller.start(DragSubject(ItemContent.App(app), if (source == DragSource.DRAWER) null else 1L, source), Offset(x, y))
    }

    @Test
    fun resolve_gridCellFromPointer() {
        controller.register("page-0", GridZone(Rect(0f, 0f, 500f, 600f), page = 0, columns = 5, rows = 6))
        startAt(DragSource.DRAWER, 250f, 350f)
        assertEquals(DropResult.OnCell(DropTarget(Container.DESKTOP, 0, Cell(2, 3))), controller.resolve())
    }

    @Test
    fun resolve_clampsToGrid() {
        controller.register("page-0", GridZone(Rect(0f, 0f, 500f, 600f), page = 0, columns = 5, rows = 6))
        startAt(DragSource.DRAWER, 500f, 600f)
        assertEquals(DropResult.OnCell(DropTarget(Container.DESKTOP, 0, Cell(4, 5))), controller.resolve())
    }

    @Test
    fun resolve_ignoresOtherPagesGrid() {
        controller.register("page-0", GridZone(Rect(0f, 0f, 500f, 600f), page = 0, columns = 5, rows = 6))
        controller.register("page-1", GridZone(Rect(0f, 0f, 500f, 600f), page = 1, columns = 5, rows = 6))
        controller.currentPage = 1
        startAt(DragSource.DRAWER, 50f, 50f)
        assertEquals(DropResult.OnCell(DropTarget(Container.DESKTOP, 1, Cell(0, 0))), controller.resolve())
    }

    @Test
    fun resolve_dockSlot() {
        controller.register("dock", DockZone(Rect(0f, 700f, 500f, 800f), slots = 5))
        startAt(DragSource.DRAWER, 420f, 750f)
        assertEquals(DropResult.OnCell(DropTarget(Container.DOCK, 0, Cell(4, 0))), controller.resolve())
    }

    @Test
    fun resolve_removeZoneForHomeItem() {
        controller.register("remove", RemoveZone(Rect(0f, 0f, 500f, 100f)))
        controller.register("page-0", GridZone(Rect(0f, 0f, 500f, 600f), page = 0, columns = 5, rows = 6))
        startAt(DragSource.HOME, 250f, 50f)
        assertEquals(DropResult.Remove, controller.resolve())
    }

    @Test
    fun resolve_removeZoneIgnoredForDrawer() {
        controller.register("remove", RemoveZone(Rect(0f, 0f, 500f, 100f)))
        controller.register("page-0", GridZone(Rect(0f, 0f, 500f, 600f), page = 0, columns = 5, rows = 6))
        startAt(DragSource.DRAWER, 250f, 50f)
        assertEquals(DropResult.OnCell(DropTarget(Container.DESKTOP, 0, Cell(2, 0))), controller.resolve())
    }

    @Test
    fun resolve_outsideEverythingIsNothing() {
        controller.register("page-0", GridZone(Rect(0f, 0f, 500f, 600f), page = 0, columns = 5, rows = 6))
        startAt(DragSource.DRAWER, 900f, 900f)
        assertEquals(DropResult.Nothing, controller.resolve())
    }

    @Test
    fun edgeHover_firesAfter600ms() {
        startAt(DragSource.HOME, 5f, 300f)
        clock = 0
        assertEquals(0, controller.edgeHover(screenWidth = 500f, edgePx = 40f))
        clock = 599
        assertEquals(0, controller.edgeHover(500f, 40f))
        clock = 600
        assertEquals(-1, controller.edgeHover(500f, 40f))
        clock = 650
        assertEquals(0, controller.edgeHover(500f, 40f))
    }

    @Test
    fun edgeHover_resetsWhenLeavingEdge() {
        startAt(DragSource.HOME, 495f, 300f)
        clock = 0
        assertEquals(0, controller.edgeHover(500f, 40f))
        clock = 400
        controller.move(Offset(250f, 300f))
        assertEquals(0, controller.edgeHover(500f, 40f))
        clock = 500
        controller.move(Offset(495f, 300f))
        assertEquals(0, controller.edgeHover(500f, 40f))
        clock = 1000
        assertEquals(0, controller.edgeHover(500f, 40f))
        clock = 1100
        assertEquals(1, controller.edgeHover(500f, 40f))
    }

    @Test
    fun end_returnsSubjectAndClears() {
        controller.register("page-0", GridZone(Rect(0f, 0f, 500f, 600f), page = 0, columns = 5, rows = 6))
        startAt(DragSource.DRAWER, 50f, 50f)
        val (subject, result) = controller.end()!!
        assertEquals(ItemContent.App(app), subject.content)
        assertEquals(DropResult.OnCell(DropTarget(Container.DESKTOP, 0, Cell(0, 0))), result)
        assertFalse(controller.isDragging)
        assertNull(controller.end())
    }
}
