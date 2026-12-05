package io.github.simplelauncher.icons

import android.graphics.Path
import io.github.simplelauncher.settings.IconShape
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/** The outline for [shape] in a [sizePx] square, or null for [IconShape.SYSTEM] (the icon's own mask). */
fun shapePath(shape: IconShape, sizePx: Int): Path? {
    val s = sizePx.toFloat()
    val half = s / 2
    return when (shape) {
        IconShape.SYSTEM -> null
        IconShape.CIRCLE -> Path().apply { addCircle(half, half, half, Path.Direction.CW) }
        IconShape.SQUARE -> Path().apply { addRect(0f, 0f, s, s, Path.Direction.CW) }
        IconShape.ROUNDED_SQUARE -> Path().apply { addRoundRect(0f, 0f, s, s, s * 0.25f, s * 0.25f, Path.Direction.CW) }
        // AOSP's teardrop: round everywhere except a small bottom-right corner.
        IconShape.TEARDROP -> Path().apply {
            val small = s * 0.15f
            addRoundRect(0f, 0f, s, s, floatArrayOf(half, half, half, half, small, small, half, half), Path.Direction.CW)
        }
        // A superellipse |x|⁴ + |y|⁴ = 1.
        IconShape.SQUIRCLE -> Path().apply {
            val steps = 96
            for (i in 0..steps) {
                val t = 2 * Math.PI * i / steps
                val c = cos(t)
                val n = sin(t)
                val x = half + half * sign(c) * abs(c).pow(0.5)
                val y = half + half * sign(n) * abs(n).pow(0.5)
                if (i == 0) moveTo(x.toFloat(), y.toFloat()) else lineTo(x.toFloat(), y.toFloat())
            }
            close()
        }
    }
}
