package io.github.simplelauncher.icons

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.settings.IconShape
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IconRendererTest {

    private val adaptive get() = AdaptiveIconDrawable(ColorDrawable(Color.RED), ColorDrawable(Color.TRANSPARENT))

    private fun Bitmap.alphaAt(x: Int, y: Int) = Color.alpha(getPixel(x, y))
    private fun Bitmap.opaque(x: Int, y: Int) = alphaAt(x, y) > 200
    private fun Bitmap.clear(x: Int, y: Int) = alphaAt(x, y) < 50

    @Test fun circleClipsCorners() {
        val b = IconRenderer.render(adaptive, 100, IconShape.CIRCLE)
        assert(b.clear(2, 2)) { "corner alpha ${b.alphaAt(2, 2)}" }
        assert(b.opaque(50, 50))
        assertEquals(Color.RED, b.getPixel(50, 50))
    }

    @Test fun squareKeepsCorners() {
        val b = IconRenderer.render(adaptive, 100, IconShape.SQUARE)
        assert(b.opaque(2, 2))
        assert(b.opaque(97, 97))
    }

    @Test fun teardropOnlyBottomRightSquare() {
        val b = IconRenderer.render(adaptive, 100, IconShape.TEARDROP)
        // A circle would leave (92,92) empty; the teardrop's small bottom-right corner covers it.
        assert(b.opaque(92, 92)) { "alpha ${b.alphaAt(92, 92)}" }
        assert(b.clear(2, 2))
        assert(b.clear(97, 2))
        assert(b.clear(2, 97))
    }

    @Test fun bitmapIconNotReshaped() {
        val b = IconRenderer.render(ColorDrawable(Color.GREEN), 100, IconShape.CIRCLE)
        assert(b.opaque(2, 2))
    }

    @Test fun wrapUsesBackMaskUpon() {
        // The mask covers the left half: there the icon is cut away and the back shows.
        val mask = object : ColorDrawable(Color.BLACK) {
            override fun draw(canvas: android.graphics.Canvas) {
                canvas.save()
                canvas.clipRect(0, 0, bounds.width() / 2, bounds.height())
                super.draw(canvas)
                canvas.restore()
            }
        }
        val upon = object : ColorDrawable(Color.YELLOW) {
            override fun draw(canvas: android.graphics.Canvas) {
                canvas.save()
                canvas.clipRect(0, 0, 5, 5)
                super.draw(canvas)
                canvas.restore()
            }
        }
        val b = IconRenderer.wrap(ColorDrawable(Color.GREEN), ColorDrawable(Color.BLUE), mask, upon, 0.5f, 100)
        assertEquals(Color.BLUE, b.getPixel(10, 50))  // outside the scaled icon
        assertEquals(Color.BLUE, b.getPixel(30, 50))  // icon masked away
        assertEquals(Color.GREEN, b.getPixel(60, 50)) // icon
        assertEquals(Color.BLUE, b.getPixel(90, 10))
        assertEquals(Color.YELLOW, b.getPixel(2, 2))  // upon on top
    }
}
