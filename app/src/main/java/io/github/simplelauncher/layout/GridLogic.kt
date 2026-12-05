package io.github.simplelauncher.layout

/** Pure placement rules for the home grid and dock. */
object GridLogic {

    fun isFree(
        items: List<HomeItem>,
        container: Container,
        page: Int,
        cell: Cell,
        config: LayoutConfig,
        ignoreId: Long? = null,
    ): Boolean = inBounds(container, cell, config) && occupant(items, container, page, cell, ignoreId) == null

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

    /**
     * What dropping [draggedId] (or a new app, when null) on [target] does. [center] means the finger is
     * over the middle of the cell: an app dropped there joins the occupant in a folder (Nova).
     * An id not in [items] (a drawer app, or an app dragged out of a folder) counts as an app.
     */
    fun planDrop(
        items: List<HomeItem>,
        draggedId: Long?,
        target: DropTarget,
        config: LayoutConfig,
        center: Boolean = false,
    ): DropPlan {
        val (container, page, cell) = target
        if (!inBounds(container, cell, config)) return DropPlan.Reject
        val occupant = occupant(items, container, page, cell, ignoreId = draggedId) ?: return DropPlan.Place(target)
        val draggedIsFolder = items.firstOrNull { it.id == draggedId }?.content is ItemContent.Folder
        if (center && !draggedIsFolder) {
            return when (occupant.content) {
                is ItemContent.Folder -> DropPlan.AddToFolder(occupant.id)
                is ItemContent.App -> DropPlan.CreateFolder(occupant.id)
                is ItemContent.Widget -> DropPlan.Reject // Task 2 replaces this with a reflow
            }
        }
        val to = nearestFree(items, container, page, cell, config, ignoreId = draggedId) ?: return DropPlan.Reject
        return DropPlan.PlaceAndDisplace(target, occupant.id, to)
    }

    private fun occupant(items: List<HomeItem>, container: Container, page: Int, cell: Cell, ignoreId: Long?) =
        items.firstOrNull {
            it.id != ignoreId && it.container == container && pageOf(it) == normalizedPage(container, page) &&
                cell.x in it.x until it.x + it.spanX && cell.y in it.y until it.y + it.spanY
        }

    private fun pageOf(item: HomeItem) = normalizedPage(item.container, item.page)
    private fun normalizedPage(container: Container, page: Int) = if (container == Container.DOCK) 0 else page

    private fun inBounds(container: Container, cell: Cell, config: LayoutConfig): Boolean {
        val (cols, rows) = dims(container, config)
        return cell.x in 0 until cols && cell.y in 0 until rows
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
