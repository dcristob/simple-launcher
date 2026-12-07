package io.github.simplelauncher.home

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

/** Where the home menu card goes: its top-left, whether it sits above the finger, and where its pointer is (from the card's left). */
data class MenuPlacement(val topLeft: IntOffset, val above: Boolean, val pointerX: Int)

/**
 * Centres a [menu] of the given size on the [touch] horizontally, [gap] px above it, kept inside [area].
 * When it doesn't fit above, it opens below, never higher than [area]'s top. The pointer follows the finger but stays [pointerInset]
 * px from the card's sides, clear of the rounded corners.
 */
fun homeMenuPlacement(touch: Offset, menu: IntSize, area: IntRect, gap: Int, pointerInset: Int): MenuPlacement {
    val tx = touch.x.roundToInt()
    val ty = touch.y.roundToInt()
    val x = (tx - menu.width / 2).coerceAtMost(area.right - menu.width).coerceAtLeast(area.left)
    val aboveY = ty - gap - menu.height
    val above = aboveY >= area.top
    val y = if (above) aboveY else minOf(maxOf(ty + gap, area.top), area.bottom - menu.height)
    val pointerX = (tx - x).coerceAtMost(menu.width - pointerInset).coerceAtLeast(pointerInset)
    return MenuPlacement(IntOffset(x, y), above, pointerX)
}
