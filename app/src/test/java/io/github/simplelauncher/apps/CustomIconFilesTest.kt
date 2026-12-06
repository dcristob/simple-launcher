package io.github.simplelauncher.apps

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CustomIconFilesTest {

    @get:Rule val tmp = TemporaryFolder()

    private val dir by lazy { File(tmp.root, "icons") }
    private val files by lazy { CustomIconFiles(dir) }

    private fun png(w: Int, h: Int): ByteArray {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF336699.toInt()) }
        return ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    @Test fun importDownscalesToPng() {
        val name = files.import(png(1000, 500).inputStream())
        assertNotNull(name)
        val f = files.file(name!!)
        assertNotNull(f)
        val decoded = BitmapFactory.decodeFile(f!!.path)
        assertEquals(192, decoded.width)
        assertEquals(192, decoded.height)
    }

    /** A 300×100 image in red | green | blue thirds keeps only its green centre, unsquashed. */
    @Test fun importCropsToSquareCentre() {
        val bmp = Bitmap.createBitmap(300, 100, Bitmap.Config.ARGB_8888)
        Canvas(bmp).apply {
            drawRect(0f, 0f, 100f, 100f, Paint().apply { color = Color.RED })
            drawRect(100f, 0f, 200f, 100f, Paint().apply { color = Color.GREEN })
            drawRect(200f, 0f, 300f, 100f, Paint().apply { color = Color.BLUE })
        }
        val bytes = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val decoded = BitmapFactory.decodeFile(files.file(files.import(bytes.inputStream())!!)!!.path)
        assertEquals(decoded.width, decoded.height)
        assertEquals(Color.GREEN, decoded.getPixel(5, decoded.height / 2))
        assertEquals(Color.GREEN, decoded.getPixel(decoded.width - 5, decoded.height / 2))
    }

    /** A portrait camera photo (stored landscape-sideways with an EXIF rotation) comes out upright. */
    @Test fun importAppliesExifRotation() {
        // Stored 100 wide × 200 tall: red top half, blue bottom half; EXIF says rotate 90° clockwise,
        // so upright it is 200×100 with red on the right; its square centre is blue left, red right.
        val bmp = Bitmap.createBitmap(100, 200, Bitmap.Config.ARGB_8888)
        Canvas(bmp).apply {
            drawRect(0f, 0f, 100f, 100f, Paint().apply { color = Color.RED })
            drawRect(0f, 100f, 100f, 200f, Paint().apply { color = Color.BLUE })
        }
        val jpg = File(tmp.root, "photo.jpg")
        jpg.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 100, it) }
        ExifInterface(jpg.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }
        val decoded = BitmapFactory.decodeFile(files.file(files.import(jpg.inputStream())!!)!!.path)
        assertEquals(decoded.width, decoded.height)
        val left = decoded.getPixel(20, decoded.height / 2)
        val right = decoded.getPixel(decoded.width - 20, decoded.height / 2)
        assertTrue("left should be blue: ${Integer.toHexString(left)}", Color.blue(left) > 200 && Color.red(left) < 60)
        assertTrue("right should be red: ${Integer.toHexString(right)}", Color.red(right) > 200 && Color.blue(right) < 60)
    }

    @Test fun importRejectsNonImage() {
        assertNull(files.import("hello".byteInputStream()))
        assertEquals(0, dir.listFiles()?.size ?: 0)
    }

    @Test fun fileRejectsTraversal() {
        File(tmp.root, "settings.preferences_pb").writeText("x")
        dir.mkdirs()
        assertNull(files.file("../settings.preferences_pb"))
        assertNull(files.file("a/b.png"))
        assertNull(files.file("missing.png"))
    }

    @Test fun sweepKeepsReferenced() {
        dir.mkdirs()
        File(dir, "a.png").writeText("a")
        File(dir, "b.png").writeText("b")
        files.sweep(setOf("a.png"))
        assertEquals(listOf("a.png"), dir.list()!!.toList())
    }

    /** A thin, tall image is sampled on its long side too, so decoding it can't take huge memory. */
    @Test fun sampleSizeBoundsBothSides() {
        assertEquals(2, CustomIconFiles.sampleSize(1000, 500))
        val tall = CustomIconFiles.sampleSize(1, 300_000)
        assertTrue(300_000 / tall <= CustomIconFiles.MAX_DECODE_PX)
        val huge = CustomIconFiles.sampleSize(50_000, 40_000)
        assertTrue(50_000 / huge <= CustomIconFiles.MAX_DECODE_PX && 40_000 / huge <= CustomIconFiles.MAX_DECODE_PX)
        assertNotNull(files.import(png(4, 20_000).inputStream()))
    }
}
