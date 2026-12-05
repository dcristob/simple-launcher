package io.github.simplelauncher.icons

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import androidx.core.graphics.createBitmap
import io.github.simplelauncher.settings.IconShape

/** Draws icon drawables into square bitmaps. */
object IconRenderer {

    /** [drawable] at [sizePx]; an adaptive icon is cut to [shape] (anything else is drawn as it is). */
    fun render(drawable: Drawable, sizePx: Int, shape: IconShape): Bitmap {
        val path = if (drawable is AdaptiveIconDrawable) shapePath(shape, sizePx) else null
        if (path == null || drawable !is AdaptiveIconDrawable) return draw(drawable, sizePx)
        // Both layers, unmasked; then the outline filled with them (anti-aliased, unlike clipPath).
        val layers = createBitmap(sizePx, sizePx)
        Canvas(layers).also { c ->
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.background?.draw(c)
            drawable.foreground?.draw(c)
        }
        val out = createBitmap(sizePx, sizePx)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(layers, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        Canvas(out).drawPath(path, paint)
        layers.recycle()
        return out
    }

    /**
     * An app the icon pack doesn't theme, dressed the ADW/Nova way: [icon] shrunk to [scale], with
     * [mask]'s opaque pixels cut out of it, over [back], and [upon] drawn on top.
     */
    fun wrap(icon: Drawable, back: Drawable?, mask: Drawable?, upon: Drawable?, scale: Float, sizePx: Int): Bitmap {
        val inner = createBitmap(sizePx, sizePx)
        val c = Canvas(inner)
        val inset = (sizePx * (1 - scale) / 2).toInt()
        icon.setBounds(inset, inset, sizePx - inset, sizePx - inset)
        icon.draw(c)
        if (mask != null) {
            val maskBitmap = draw(mask, sizePx)
            c.drawBitmap(maskBitmap, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) })
            maskBitmap.recycle()
        }
        val out = createBitmap(sizePx, sizePx)
        val canvas = Canvas(out)
        back?.let { it.setBounds(0, 0, sizePx, sizePx); it.draw(canvas) }
        canvas.drawBitmap(inner, 0f, 0f, null)
        inner.recycle()
        upon?.let { it.setBounds(0, 0, sizePx, sizePx); it.draw(canvas) }
        return out
    }

    private fun draw(drawable: Drawable, sizePx: Int): Bitmap {
        val out = createBitmap(sizePx, sizePx)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(Canvas(out))
        return out
    }
}
