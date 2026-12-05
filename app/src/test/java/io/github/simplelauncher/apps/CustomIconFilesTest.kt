package io.github.simplelauncher.apps

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
        assertEquals(96, decoded.height)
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
}
