package io.github.simplelauncher.widget

import io.github.simplelauncher.layout.Area
import kotlin.math.roundToInt

enum class Edge { LEFT, TOP, RIGHT, BOTTOM }

/**
 * [start] with [edge] moved by [deltaCells] (the opposite edge stays), its size kept within
 * [spans]' min and max and the area inside the [columns] × [rows] grid.
 */
fun resizeArea(start: Area, edge: Edge, deltaCells: Int, spans: WidgetSpans, columns: Int, rows: Int): Area {
    var left = start.x
    var top = start.y
    var right = start.x + start.spanX
    var bottom = start.y + start.spanY
    fun clamp(v: Int, lo: Int, hi: Int) = if (lo > hi) v.coerceIn(hi, lo) else v.coerceIn(lo, hi)
    when (edge) {
        Edge.LEFT -> left = clamp(left + deltaCells, maxOf(0, right - spans.max.x), right - spans.min.x)
        Edge.RIGHT -> right = clamp(right + deltaCells, left + spans.min.x, minOf(columns, left + spans.max.x))
        Edge.TOP -> top = clamp(top + deltaCells, maxOf(0, bottom - spans.max.y), bottom - spans.min.y)
        Edge.BOTTOM -> bottom = clamp(bottom + deltaCells, top + spans.min.y, minOf(rows, top + spans.max.y))
    }
    return Area(left, top, right - left, bottom - top)
}

/** Whole cells a handle moved by: [deltaPx] rounded to the nearest multiple of [cellPx]. */
fun deltaCells(deltaPx: Float, cellPx: Float): Int = (deltaPx / cellPx).roundToInt()
