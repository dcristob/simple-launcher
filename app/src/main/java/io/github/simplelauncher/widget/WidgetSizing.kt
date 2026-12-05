package io.github.simplelauncher.widget

import io.github.simplelauncher.layout.Span
import kotlin.math.ceil

/** Turns a provider's dp sizes into cell spans on the home grid. */
object WidgetSizing {

    /** The spans of [spec] on a [columns] × [rows] grid of [cell]s; null if it can't fit at all. */
    fun spans(spec: WidgetSpec, cell: CellSize, columns: Int, rows: Int): WidgetSpans? {
        val x = axis(
            min = spec.minWidthDp, minResize = spec.minResizeWidthDp, maxResize = spec.maxResizeWidthDp,
            target = spec.targetCellWidth.takeIf { spec.targetCellHeight > 0 } ?: 0,
            resizable = spec.resizeHorizontal, cellDp = cell.widthDp, grid = columns,
        ) ?: return null
        val y = axis(
            min = spec.minHeightDp, minResize = spec.minResizeHeightDp, maxResize = spec.maxResizeHeightDp,
            target = spec.targetCellHeight.takeIf { spec.targetCellWidth > 0 } ?: 0,
            resizable = spec.resizeVertical, cellDp = cell.heightDp, grid = rows,
        ) ?: return null
        return WidgetSpans(Span(x.default, y.default), Span(x.min, y.min), Span(x.max, y.max))
    }

    private class Axis(val default: Int, val min: Int, val max: Int)

    private fun axis(min: Int, minResize: Int, maxResize: Int, target: Int, resizable: Boolean, cellDp: Float, grid: Int): Axis? {
        val minCells = cells(min, cellDp)
        val smallest = if (resizable && minResize in 1 until min) cells(minResize, cellDp) else minCells
        if (smallest > grid) return null
        val default = (if (target > 0) target else minCells).coerceIn(smallest, grid)
        if (!resizable) return Axis(default, default, default)
        val max = (if (maxResize > 0) maxOf(cells(maxResize, cellDp), default) else grid).coerceAtMost(grid)
        return Axis(default, smallest, max)
    }

    private fun cells(dp: Int, cellDp: Float): Int = maxOf(1, ceil(dp / cellDp).toInt())
}
