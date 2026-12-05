package io.github.simplelauncher.widget

import io.github.simplelauncher.layout.Area
import io.github.simplelauncher.layout.Span
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetResizeTest {

    private val spans = WidgetSpans(default = Span(2, 2), min = Span(2, 1), max = Span(4, 3))
    private val start = Area(1, 1, 2, 2)

    private fun resize(edge: Edge, delta: Int, from: Area = start) = resizeArea(from, edge, delta, spans, 5, 6)

    @Test fun dragRightGrows() = assertEquals(Area(1, 1, 3, 2), resize(Edge.RIGHT, 1))

    @Test fun dragLeftGrowsLeftward() = assertEquals(Area(0, 1, 3, 2), resize(Edge.LEFT, -1))

    @Test fun clampedToMax() = assertEquals(4, resize(Edge.RIGHT, 5).spanX)

    @Test fun clampedToMin() = assertEquals(1, resize(Edge.BOTTOM, -3).spanY)

    @Test fun neverLeavesGrid() {
        assertEquals(Area(1, 0, 2, 3), resize(Edge.TOP, -5))
        assertEquals(Area(0, 1, 3, 2), resize(Edge.LEFT, -5))
        assertEquals(Area(3, 1, 2, 2), resize(Edge.RIGHT, 5, from = Area(3, 1, 2, 2)))
    }

    @Test fun leftShrinkKeepsRightEdge() = assertEquals(Area(2, 1, 2, 2), resize(Edge.LEFT, 1, from = Area(1, 1, 3, 2)))

    @Test fun deltaRounds() {
        assertEquals(2, deltaCells(130f, 80f))
        assertEquals(0, deltaCells(-30f, 80f))
        assertEquals(-1, deltaCells(-50f, 80f))
    }
}
