package io.github.simplelauncher.layout

/** Pure placement rules for the home grid and dock. Items may span several cells (widgets). */
object GridLogic {

    fun isFree(
        items: List<HomeItem>,
        container: Container,
        page: Int,
        cell: Cell,
        config: LayoutConfig,
        ignoreId: Long? = null,
    ): Boolean = fits(items, container, page, Area(cell.x, cell.y, 1, 1), config, ignoreId)

    /** Whether [area] is inside the grid and overlaps no item (other than [ignoreId]). */
    fun fits(
        items: List<HomeItem>,
        container: Container,
        page: Int,
        area: Area,
        config: LayoutConfig,
        ignoreId: Long? = null,
    ): Boolean = inBounds(container, area, config) && occupants(items, container, page, area, ignoreId).isEmpty()

    fun firstFree(items: List<HomeItem>, container: Container, page: Int, config: LayoutConfig): Cell? =
        cells(container, config).firstOrNull { isFree(items, container, page, it, config) }

    fun nearestFree(
        items: List<HomeItem>,
        container: Container,
        page: Int,
        from: Cell,
        config: LayoutConfig,
        ignoreId: Long? = null,
    ): Cell? = cells(container, config)
        .filter { it != from && isFree(items, container, page, it, config, ignoreId) }
        .minWithOrNull(compareBy<Cell>({ distance2(it, from) }, { it.y }, { it.x }))

    /** The first top-left (row by row) where an item of [span] fits on a home page. */
    fun firstFreeArea(items: List<HomeItem>, page: Int, span: Span, config: LayoutConfig): Cell? =
        cells(Container.DESKTOP, config).firstOrNull {
            fits(items, Container.DESKTOP, page, Area(it.x, it.y, span.x, span.y), config)
        }

    /**
     * What dropping [draggedId] (or a new item widget of [span], or a 1×1 app when [span] is null, when [draggedId] is null) on [target] does.
     * [center] means the finger is over the middle of the cell: an app dropped there joins the app or
     * folder it lands on in a folder (Nova). An id not in [items] (a drawer app, or an app dragged out
     * of a folder) counts as a 1×1 app. Items in the way move to the nearest free area of their own
     * size ([reflow]); if one can't, the drop is rejected. Widgets never go in the dock.
     */
    fun planDrop(
        items: List<HomeItem>,
        draggedId: Long?,
        target: DropTarget,
        config: LayoutConfig,
        center: Boolean = false,
        span: Span? = null,
    ): DropPlan {
        val (container, page, cell) = target
        val dragged = items.firstOrNull { it.id == draggedId }
        val size = dragged?.span ?: span ?: Span(1, 1)
        // A new item with an explicit span is a widget (apps and folders are always 1×1).
        val isWidget = dragged?.content is ItemContent.Widget || dragged == null && span != null
        if (container == Container.DOCK && (isWidget || size != Span(1, 1))) return DropPlan.Reject
        val area = Area(cell.x, cell.y, size.x, size.y)
        if (!inBounds(container, area, config)) return DropPlan.Reject
        val occupant = occupants(items, container, page, area, ignoreId = draggedId).firstOrNull()
            ?: return DropPlan.Place(target)
        val draggedIsApp = !isWidget && dragged?.content !is ItemContent.Folder
        if (center && draggedIsApp) {
            when (occupant.content) {
                is ItemContent.Folder -> return DropPlan.AddToFolder(occupant.id)
                is ItemContent.App -> return DropPlan.CreateFolder(occupant.id)
                is ItemContent.Widget -> Unit // widgets move out of the way instead
            }
        }
        return reflow(items, container, page, area, draggedId, config)
    }

    /** Resizing (and possibly moving) widget [widgetId] to [area]; items in the way reflow. */
    fun planResize(items: List<HomeItem>, widgetId: Long, area: Area, config: LayoutConfig): DropPlan {
        val widget = items.firstOrNull { it.id == widgetId } ?: return DropPlan.Reject
        if (widget.container != Container.DESKTOP || !inBounds(Container.DESKTOP, area, config)) return DropPlan.Reject
        return reflow(items, Container.DESKTOP, widget.page, area, widgetId, config)
    }

    /**
     * Places [area] (for [movingId], whose own old place counts as free) and moves every item in the
     * way to the free area of its size nearest its old top-left, in (y, x, id) order. Rejects when
     * one has nowhere to go.
     */
    private fun reflow(
        items: List<HomeItem>,
        container: Container,
        page: Int,
        area: Area,
        movingId: Long?,
        config: LayoutConfig,
    ): DropPlan {
        val target = DropTarget(container, page, Cell(area.x, area.y))
        val inWay = occupants(items, container, page, area, movingId).sortedWith(compareBy({ it.y }, { it.x }, { it.id }))
        if (inWay.isEmpty()) return DropPlan.Place(target)
        val taken = items
            .filter { it.id != movingId && it.container == container && pageOf(it) == normalizedPage(container, page) }
            .mapTo(mutableListOf()) { it.area }
        taken += area
        val moves = mutableListOf<Move>()
        for (o in inWay) {
            val from = Cell(o.x, o.y)
            val spot = cells(container, config)
                .filter { c ->
                    val a = Area(c.x, c.y, o.spanX, o.spanY)
                    inBounds(container, a, config) && taken.none { it.overlaps(a) }
                }
                .minWithOrNull(compareBy<Cell>({ distance2(it, from) }, { it.y }, { it.x }))
                ?: return DropPlan.Reject
            taken += Area(spot.x, spot.y, o.spanX, o.spanY)
            moves += Move(o.id, spot)
        }
        return DropPlan.PlaceAndDisplace(target, moves)
    }

    private fun occupants(items: List<HomeItem>, container: Container, page: Int, area: Area, ignoreId: Long?) =
        items.filter {
            it.id != ignoreId && it.container == container && pageOf(it) == normalizedPage(container, page) &&
                it.area.overlaps(area)
        }

    private fun pageOf(item: HomeItem) = normalizedPage(item.container, item.page)
    private fun normalizedPage(container: Container, page: Int) = if (container == Container.DOCK) 0 else page

    private fun inBounds(container: Container, area: Area, config: LayoutConfig): Boolean {
        val (cols, rows) = dims(container, config)
        return area.spanX >= 1 && area.spanY >= 1 && area.x >= 0 && area.y >= 0 &&
            area.x + area.spanX <= cols && area.y + area.spanY <= rows
    }

    private fun dims(container: Container, config: LayoutConfig) = when (container) {
        Container.DESKTOP -> config.columns to config.rows
        Container.DOCK -> config.dockSlots to 1
        Container.FOLDER -> 0 to 0
    }

    private fun cells(container: Container, config: LayoutConfig): Sequence<Cell> {
        val (cols, rows) = dims(container, config)
        return sequence { for (y in 0 until rows) for (x in 0 until cols) yield(Cell(x, y)) }
    }

    private fun distance2(a: Cell, b: Cell): Int {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return dx * dx + dy * dy
    }
}
