package io.github.simplelauncher.apps

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.UUID
import kotlin.math.min

/**
 * Icons the user picked from their images, kept as PNGs in [dir] (app-private, so a backup can zip
 * the folder). Only plain names made here are ever resolved: a stored name can't reach other files.
 */
class CustomIconFiles(private val dir: File) {

    /**
     * Saves the image in [input] as a square PNG of at most [MAX_PX]: turned upright by its EXIF
     * orientation (camera photos), and cut to its centre square so it isn't squashed into the icon.
     * Its file name, or null if it isn't an image.
     */
    fun import(input: InputStream): String? {
        val bytes = runCatching { input.use { it.readBytes() } }.getOrNull() ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val sample = sampleSize(bounds.outWidth, bounds.outHeight)
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        val side = min(decoded.width, decoded.height)
        val out = min(side, MAX_PX)
        val matrix = orientation(bytes).apply { postScale(out.toFloat() / side, out.toFloat() / side) }
        val bitmap = Bitmap.createBitmap(decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side, matrix, true)
        dir.mkdirs()
        val name = "${UUID.randomUUID()}.png"
        val ok = runCatching { File(dir, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }.getOrDefault(false)
        if (!ok) {
            File(dir, name).delete()
            return null
        }
        return name
    }

    /** The file for [name], or null if the name isn't one of ours or the file is gone. */
    fun file(name: String): File? {
        if (!NAME.matches(name)) return null
        return File(dir, name).takeIf { it.isFile }
    }

    fun delete(name: String) {
        file(name)?.delete()
    }

    /** Deletes every file not in [keep] (left behind by a crash between saving and storing). */
    fun sweep(keep: Set<String>) {
        dir.listFiles()?.forEach { if (it.name !in keep) it.delete() }
    }

    /** The rotation or flip a JPEG's EXIF orientation asks for; identity when there is none. */
    private fun orientation(bytes: ByteArray): Matrix {
        val m = Matrix()
        val o = runCatching { ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }
            .getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        when (o) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.setRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> m.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.setRotate(-90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> m.setRotate(-90f)
        }
        return m
    }

    companion object {
        private const val MAX_PX = 192
        private val NAME = Regex("""[A-Za-z0-9-]+\.png""")

        /** Whether [name] is one this class could have made: a plain name, no path. */
        /** No side is decoded larger than this, so a thin, very tall image can't take huge memory. */
        const val MAX_DECODE_PX = 4096

        /**
         * The power-of-two `inSampleSize` for a [width]×[height] image: as large as keeps the short side
         * at least [MAX_PX], and at least large enough that both sides decode to [MAX_DECODE_PX] or less.
         */
        fun sampleSize(width: Int, height: Int): Int {
            var sample = 1
            while (minOf(width, height) / (sample * 2) >= MAX_PX) sample *= 2
            while (maxOf(width, height) / sample > MAX_DECODE_PX) sample *= 2
            return sample
        }

        fun isValidName(name: String): Boolean = NAME.matches(name)
    }
}
