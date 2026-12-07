package io.github.simplelauncher.home

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeMenuPlacementTest {

    private fun place(x: Float, y: Float) =
        homeMenuPlacement(Offset(x, y), IntSize(300, 100), IntRect(0, 0, 1000, 2000), gap = 20, pointerInset = 24)

    @Test fun centredAboveFinger() = assertEquals(MenuPlacement(IntOffset(350, 880), above = true, pointerX = 150), place(500f, 1000f))

    @Test fun leftEdgeClamps() = assertEquals(MenuPlacement(IntOffset(0, 880), above = true, pointerX = 50), place(50f, 1000f))

    @Test fun rightEdgeClampsPointer() = assertEquals(MenuPlacement(IntOffset(700, 880), above = true, pointerX = 276), place(990f, 1000f))

    @Test fun nearTopOpensBelow() = assertEquals(MenuPlacement(IntOffset(350, 80), above = false, pointerX = 150), place(500f, 60f))

    @Test fun respectsAreaTop() =
        assertEquals(false, homeMenuPlacement(Offset(500f, 200f), IntSize(300, 100), IntRect(0, 150, 1000, 2000), 20, 24).above)

    @Test fun widerThanAreaStartsAtLeft() =
        assertEquals(0, homeMenuPlacement(Offset(500f, 1000f), IntSize(1200, 100), IntRect(0, 0, 1000, 2000), 20, 24).topLeft.x)

    @Test fun pressInsideTopInsetOpensBelowTheInset() =
        assertEquals(150, homeMenuPlacement(Offset(500f, 10f), IntSize(300, 100), IntRect(0, 150, 1000, 2000), 20, 24).topLeft.y)
}
