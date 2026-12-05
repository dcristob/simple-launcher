package io.github.simplelauncher.layout

/** An item's new place and size after a grid or dock change. */
data class FitChange(val id: Long, val container: Container, val page: Int, val x: Int, val y: Int, val spanX: Int, val spanY: Int)

/** The items that change ([changes]) and the page count afterwards (it grows when items spill over). */
data class FitPlan(val changes: List<FitChange>, val pageCount: Int)

/**
 * Fits a stored layout into a (possibly smaller) grid and dock without ever deleting an item, as
 * Nova does: what still fits stays, the rest moves as close as it can, and what has no room on its
 * page goes to new pages at the end. Pure; the repository applies the plan in one transaction.
 */
object LayoutFit {

    /**
     * Home pages, page by page:
     * 1. A widget wider or taller than [to] is clamped to the grid.
     * 2. Items whose area still fits and overlaps nothing kept so far keep their cell, in (y, x, id) order.
     * 3. The others take the free area of their size nearest their old top-left (clamped into the grid).
     * 4. What still has no room goes to new pages after the last one, in reading order.
     *
     * Dock: items past the last slot move into free slots, left to right, in their old order; the rest
     * go to the first free cell of [homePage], then later pages, then earlier ones, then a new page.
     */
    fun plan(items: List<HomeItem>, pageCount: Int, to: LayoutConfig, homePage: Int = 0): FitPlan {
        val placed = mutableMapOf<Long, FitChange>()
        val taken = mutableMapOf<Int, MutableList<Area>>()
        fun takenOn(page: Int) = taken.getOrPut(page) { mutableListOf() }
        val desktop = items.filter { it.container == Container.DESKTOP }
        val pages = maxOf(pageCount, (desktop.maxOfOrNull { it.page } ?: -1) + 1, 1)
        val spilled = mutableListOf<Pair<HomeItem, Span>>()

        for (page in 0 until pages) {
            val onPage = desktop.filter { it.page == page }.sortedWith(ORDER)
            val rest = mutableListOf<Pair<HomeItem, Span>>()
            for (item in onPage) {
                val span = Span(minOf(item.spanX, to.columns), minOf(item.spanY, to.rows))
                val area = Area(item.x, item.y, span.x, span.y)
                if (inGrid(area, to.columns, to.rows) && takenOn(page).none { it.overlaps(area) }) {
                    takenOn(page) += area
                    placed[item.id] = change(item, Container.DESKTOP, page, item.x, item.y, span)
                } else {
                    rest += item to span
                }
            }
            for ((item, span) in rest) {
                val from = Cell(item.x.coerceAtMost(to.columns - span.x), item.y.coerceAtMost(to.rows - span.y))
                val spot = cells(to.columns, to.rows)
                    .filter { fitsOn(takenOn(page), Area(it.x, it.y, span.x, span.y), to.columns, to.rows) }
                    .minWithOrNull(compareBy<Cell>({ distance2(it, from) }, { it.y }, { it.x }))
                if (spot == null) {
                    spilled += item to span
                } else {
                    takenOn(page) += Area(spot.x, spot.y, span.x, span.y)
                    placed[item.id] = change(item, Container.DESKTOP, page, spot.x, spot.y, span)
                }
            }
        }

        var lastPage = pages - 1
        var spillPage = pages
        for ((item, span) in spilled) {
            while (true) {
                val cell = firstFree(takenOn(spillPage), span, to)
                if (cell != null) {
                    takenOn(spillPage) += Area(cell.x, cell.y, span.x, span.y)
                    placed[item.id] = change(item, Container.DESKTOP, spillPage, cell.x, cell.y, span)
                    lastPage = maxOf(lastPage, spillPage)
                    break
                }
                spillPage++
            }
        }

        val dock = items.filter { it.container == Container.DOCK }.sortedWith(compareBy({ it.x }, { it.id }))
        val usedSlots = mutableSetOf<Int>()
        val outside = mutableListOf<HomeItem>()
        for (item in dock) {
            if (item.x in 0 until to.dockSlots && usedSlots.add(item.x)) {
                placed[item.id] = change(item, Container.DOCK, 0, item.x, 0, Span(1, 1))
            } else {
                outside += item
            }
        }
        val home = homePage.coerceIn(0, pages - 1)
        for (item in outside) {
            val slot = (0 until to.dockSlots).firstOrNull { it !in usedSlots }
            if (slot != null) {
                usedSlots += slot
                placed[item.id] = change(item, Container.DOCK, 0, slot, 0, Span(1, 1))
                continue
            }
            val order = (home..lastPage) + (0 until home)
            var target = order.firstNotNullOfOrNull { page -> firstFree(takenOn(page), Span(1, 1), to)?.let { page to it } }
            if (target == null) {
                lastPage++
                target = lastPage to Cell(0, 0)
            }
            val (page, cell) = target
            takenOn(page) += Area(cell.x, cell.y, 1, 1)
            placed[item.id] = change(item, Container.DESKTOP, page, cell.x, cell.y, Span(1, 1))
        }

        val byId = items.associateBy { it.id }
        val changes = placed.values.filter { c ->
            val i = byId.getValue(c.id)
            i.container != c.container || i.page != c.page || i.x != c.x || i.y != c.y || i.spanX != c.spanX || i.spanY != c.spanY
        }.sortedBy { it.id }
        return FitPlan(changes, maxOf(pageCount, lastPage + 1))
    }

    private val ORDER = compareBy<HomeItem>({ it.y }, { it.x }, { it.id })

    private fun change(item: HomeItem, container: Container, page: Int, x: Int, y: Int, span: Span) =
        FitChange(item.id, container, if (container == Container.DOCK) 0 else page, x, y, span.x, span.y)

    private fun firstFree(taken: List<Area>, span: Span, to: LayoutConfig): Cell? =
        cells(to.columns, to.rows).firstOrNull { fitsOn(taken, Area(it.x, it.y, span.x, span.y), to.columns, to.rows) }

    private fun fitsOn(taken: List<Area>, area: Area, cols: Int, rows: Int) =
        inGrid(area, cols, rows) && taken.none { it.overlaps(area) }

    private fun inGrid(a: Area, cols: Int, rows: Int) =
        a.x >= 0 && a.y >= 0 && a.spanX >= 1 && a.spanY >= 1 && a.x + a.spanX <= cols && a.y + a.spanY <= rows

    private fun cells(cols: Int, rows: Int): Sequence<Cell> = sequence { for (y in 0 until rows) for (x in 0 until cols) yield(Cell(x, y)) }

    private fun distance2(a: Cell, b: Cell): Int {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return dx * dx + dy * dy
    }
}
