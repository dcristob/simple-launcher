package io.github.simplelauncher.widget

import io.github.simplelauncher.layout.Span
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetSizingTest {

    private val cell = CellSize(80f, 115f)
    private val p = WidgetProvider("w", "w.W", 0)

    private fun spec(
        minW: Int, minH: Int,
        minResizeW: Int = 0, minResizeH: Int = 0, maxResizeW: Int = 0, maxResizeH: Int = 0,
        targetW: Int = 0, targetH: Int = 0, h: Boolean = false, v: Boolean = false,
    ) = WidgetSpec(p, "W", minW, minH, minResizeW, minResizeH, maxResizeW, maxResizeH, targetW, targetH, h, v)

    private fun spans(s: WidgetSpec) = WidgetSizing.spans(s, cell, 5, 6)!!

    @Test fun defaultFromMinSize() = assertEquals(Span(4, 1), spans(spec(250, 110)).default)

    @Test fun targetCellsWin() = assertEquals(Span(4, 2), spans(spec(40, 40, targetW = 4, targetH = 2)).default)

    @Test fun targetClampedToGrid() = assertEquals(Span(5, 2), spans(spec(300, 40, targetW = 6, targetH = 2)).default)

    @Test fun notResizableIsFixed() {
        val s = spans(spec(250, 110))
        assertEquals(s.default, s.min)
        assertEquals(s.default, s.max)
    }

    @Test fun minResizeSmallerThanMin() {
        val s = spans(spec(250, 110, minResizeW = 110, minResizeH = 40, h = true, v = true))
        assertEquals(Span(2, 1), s.min)
        assertEquals(Span(5, 6), s.max)
    }

    @Test fun maxResizeLimits() =
        assertEquals(Span(4, 2), spans(spec(100, 100, maxResizeW = 320, maxResizeH = 230, h = true, v = true)).max)

    @Test fun horizontalOnly() {
        val s = spans(spec(250, 110, minResizeW = 110, h = true))
        assertEquals(s.default.y, s.min.y)
        assertEquals(s.default.y, s.max.y)
        assertEquals(2, s.min.x)
        assertEquals(5, s.max.x)
    }

    @Test fun tooWideIsNull() = assertNull(WidgetSizing.spans(spec(500, 40), cell, 5, 6))

    @Test fun tinyStillOneCell() = assertEquals(Span(1, 1), spans(spec(1, 1)).default)
}
