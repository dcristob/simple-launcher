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
        assertEquals(DropResult.OnCell(DropTarget(Container.DESKTOP, 0, Cell(2, 3)), center = true), controller.resolve())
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
        assertEquals(DropResult.OnCell(DropTarget(Container.DESKTOP, 1, Cell(0, 0)), center = true), controller.resolve())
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
        assertEquals(DropResult.OnCell(DropTarget(Container.DESKTOP, 0, Cell(2, 0)), center = true), controller.resolve())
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
        assertEquals(DropResult.OnCell(DropTarget(Container.DESKTOP, 0, Cell(0, 0)), center = true), result)
        assertFalse(controller.isDragging)
        assertNull(controller.end())
    }

    private fun page0() = controller.register("page-0", GridZone(Rect(0f, 0f, 500f, 600f), page = 0, columns = 5, rows = 6))
    private fun desk(x: Int, y: Int) = DropTarget(Container.DESKTOP, 0, Cell(x, y))
    private fun folderZone() = controller.register(
        "folder",
        FolderZone(bounds = Rect(50f, 100f, 450f, 400f), grid = Rect(50f, 150f, 450f, 350f), folderId = 9, columns = 4, count = 6),
    )

    @Test
    fun resolve_offCenterIsNotCenter() {
        page0()
        startAt(DragSource.DRAWER, 210f, 310f)
        assertEquals(DropResult.OnCell(desk(2, 3), center = false), controller.resolve())
    }

    @Test
    fun resolve_centerZoneEdges() {
        page0()
        startAt(DragSource.DRAWER, 225f, 325f)
        assertEquals(DropResult.OnCell(desk(2, 3), center = true), controller.resolve())
        controller.move(Offset(224f, 350f))
        assertEquals(DropResult.OnCell(desk(2, 3), center = false), controller.resolve())
    }

    @Test
    fun resolve_dockCenter() {
        controller.register("dock", DockZone(Rect(0f, 700f, 500f, 800f), slots = 5))
        startAt(DragSource.DRAWER, 450f, 750f)
        assertEquals(DropResult.OnCell(DropTarget(Container.DOCK, 0, Cell(4, 0)), center = true), controller.resolve())
        controller.move(Offset(410f, 750f))
        assertEquals(DropResult.OnCell(DropTarget(Container.DOCK, 0, Cell(4, 0)), center = false), controller.resolve())
    }

    @Test
    fun resolve_folderZoneWinsOverGrid() {
        page0()
        folderZone()
        startAt(DragSource.FOLDER, 260f, 260f)
        assertEquals(DropResult.InFolder(9, 5), controller.resolve())
        controller.move(Offset(60f, 160f))
        assertEquals(DropResult.InFolder(9, 0), controller.resolve())
        controller.move(Offset(60f, 120f))
        assertEquals(DropResult.InFolder(9, 0), controller.resolve())
        controller.move(Offset(160f, 160f))
        assertEquals(DropResult.InFolder(9, 1), controller.resolve())
    }

    @Test
    fun resolve_outsideFolderFallsThrough() {
        page0()
        folderZone()
        startAt(DragSource.FOLDER, 20f, 50f)
        assertEquals(DropResult.OnCell(desk(0, 0), center = false), controller.resolve())
    }

    @Test
    fun resolve_removeZoneForFolderSource() {
        controller.register("remove", RemoveZone(Rect(0f, 0f, 500f, 100f)))
        page0()
        startAt(DragSource.FOLDER, 250f, 50f)
        assertEquals(DropResult.Remove, controller.resolve())
    }

    @Test
    fun hoverTarget_onlyWhenCenter() {
        page0()
        assertNull(controller.hoverTarget)
        startAt(DragSource.HOME, 250f, 350f)
        assertEquals(desk(2, 3), controller.hoverTarget)
        controller.move(Offset(210f, 310f))
        assertNull(controller.hoverTarget)
        controller.cancel()
        assertNull(controller.hoverTarget)
    }

    // --- Multi-cell items ---

    private val widget = ItemContent.Widget(io.github.simplelauncher.widget.WidgetProvider("w", "w.W", 0), 7)

    private fun startWide(span: io.github.simplelauncher.layout.Span, grab: Cell, x: Float, y: Float, source: DragSource = DragSource.HOME) {
        controller.start(DragSubject(widget, if (source == DragSource.PICKER) null else 9L, source, span, grab), Offset(x, y))
    }

    private fun grid() = controller.register("page-0", GridZone(Rect(0f, 0f, 500f, 600f), page = 0, columns = 5, rows = 6))

    @Test
    fun wideItemTopLeftFollowsGrab() {
        grid()
        startWide(io.github.simplelauncher.layout.Span(2, 2), Cell(1, 0), 350f, 250f) // finger cell (3,2)
        assertEquals(DropResult.OnCell(DropTarget(Container.DESKTOP, 0, Cell(2, 2)), center = false), controller.resolve())
    }

    @Test
    fun wideItemClampedInsideGrid() {
        grid()
        startWide(io.github.simplelauncher.layout.Span(3, 1), Cell(0, 0), 480f, 50f)
        assertEquals(Cell(2, 0), (controller.resolve() as DropResult.OnCell).target.cell)
    }

    @Test
    fun wideItemOverDockIsNothing() {
        controller.register("dock", DockZone(Rect(0f, 700f, 500f, 800f), slots = 5))
        startWide(io.github.simplelauncher.layout.Span(2, 1), Cell(0, 0), 250f, 750f)
        assertEquals(DropResult.Nothing, controller.resolve())
    }

    @Test
    fun widgetEvenOneByOneOverDockIsNothing() {
        controller.register("dock", DockZone(Rect(0f, 700f, 500f, 800f), slots = 5))
        startWide(io.github.simplelauncher.layout.Span(1, 1), Cell(0, 0), 250f, 750f)
        assertEquals(DropResult.Nothing, controller.resolve())
    }

    @Test
    fun pickerDragNeverRemoves() {
        controller.register("remove", RemoveZone(Rect(0f, 0f, 500f, 100f)))
        startWide(io.github.simplelauncher.layout.Span(2, 1), Cell(0, 0), 250f, 50f, DragSource.PICKER)
        assertEquals(DropResult.Nothing, controller.resolve())
    }

    @Test
    fun hoverAreaForWideItem() {
        grid()
        startWide(io.github.simplelauncher.layout.Span(2, 2), Cell(1, 0), 350f, 250f)
        assertEquals(io.github.simplelauncher.layout.Area(2, 2, 2, 2), controller.hoverArea)
        controller.cancel()
        startAt(DragSource.HOME, 250f, 350f)
        assertNull(controller.hoverArea)
    }

    @Test
    fun noMergeHoverForWideItem() {
        grid()
        startWide(io.github.simplelauncher.layout.Span(1, 1), Cell(0, 0), 250f, 350f) // a cell centre
        assertNull(controller.hoverTarget)
    }
}
