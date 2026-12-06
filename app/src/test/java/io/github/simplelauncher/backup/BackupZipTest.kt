package io.github.simplelauncher.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random

class BackupZipTest {

    @get:Rule val tmp = TemporaryFolder()

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            for ((name, bytes) in entries) {
                z.putNextEntry(ZipEntry(name))
                z.write(bytes)
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun assertError(expected: BackupError, bytes: ByteArray, limits: ZipLimits = ZipLimits()) {
        try {
            BackupZip.read(ByteArrayInputStream(bytes), limits)
            fail("expected $expected")
        } catch (e: BackupException) {
            assertEquals(expected, e.error)
        }
    }

    private val json = "{}".toByteArray()

    @Test fun writeReadRoundTrip() {
        val a = tmp.newFile("a-1.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val b = tmp.newFile("b-2.png").apply { writeBytes(Random(1).nextBytes(5000)) }
        val out = ByteArrayOutputStream()
        BackupZip.write(out, "{\"x\":1}", mapOf("a-1.png" to a, "b-2.png" to b))
        val archive = BackupZip.read(ByteArrayInputStream(out.toByteArray()))
        assertEquals("{\"x\":1}", archive.json)
        assertEquals(setOf("a-1.png", "b-2.png"), archive.images.keys)
        assertArrayEquals(a.readBytes(), archive.images["a-1.png"])
        assertArrayEquals(b.readBytes(), archive.images["b-2.png"])
    }

    @Test fun zipSlipNamesRejected() {
        for (bad in listOf("icons/../evil.png", "/backup.json", "icons/a/b.png", "icons/x.jpg", "other.txt", "../backup.json", "icons/")) {
            assertError(BackupError.DAMAGED, zip("backup.json" to json, bad to byteArrayOf(1)))
        }
    }

    @Test fun duplicateEntryRejected() {
        // ZipOutputStream refuses duplicates, so build the second entry with a different name and patch it.
        val bytes = zip("backup.json" to json, "backup.jsom" to json)
        val patched = String(bytes, Charsets.ISO_8859_1).replace("backup.jsom", "backup.json").toByteArray(Charsets.ISO_8859_1)
        assertError(BackupError.DAMAGED, patched)
        val images = String(zip("backup.json" to json, "icons/a.png" to json, "icons/b.png" to json), Charsets.ISO_8859_1)
            .replace("icons/b.png", "icons/a.png").toByteArray(Charsets.ISO_8859_1)
        assertError(BackupError.DAMAGED, images)
    }

    @Test fun missingJsonRejected() {
        assertError(BackupError.NOT_A_BACKUP, zip("icons/a.png" to byteArrayOf(1)))
    }

    @Test fun truncatedZipIsDamaged() {
        val full = zip("backup.json" to Random(2).nextBytes(20_000), "icons/a.png" to Random(3).nextBytes(20_000))
        assertError(BackupError.DAMAGED, full.copyOf(full.size / 2))
    }

    @Test fun notAZipIsNotABackup() {
        assertError(BackupError.NOT_A_BACKUP, Random(4).nextBytes(4096))
        assertError(BackupError.NOT_A_BACKUP, byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte()))
        assertError(BackupError.NOT_A_BACKUP, ByteArray(0))
    }

    @Test fun inflatedSizeLimited() {
        val bomb = zip("backup.json" to ByteArray(10 shl 20))
        assertTrue(bomb.size < 100_000)
        var read = 0L
        val counting = object : FilterInputStream(ByteArrayInputStream(bomb)) {
            override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) read += it }
            override fun read(): Int = super.read().also { if (it >= 0) read++ }
        }
        try {
            BackupZip.read(counting as InputStream)
            fail()
        } catch (e: BackupException) {
            assertEquals(BackupError.TOO_LARGE, e.error)
        }
        assertTrue("read $read of ${bomb.size}", read < bomb.size)
        assertError(BackupError.TOO_LARGE, zip("backup.json" to json, "icons/a.png" to ByteArray(2 shl 20)))
        assertError(
            BackupError.TOO_LARGE,
            zip("backup.json" to json, "icons/a.png" to ByteArray(600), "icons/b.png" to ByteArray(600)),
            ZipLimits(imageBytes = 1000, totalImageBytes = 1000),
        )
    }

    @Test fun tooManyEntries() {
        val entries = arrayOf("backup.json" to json) + (0..2_000).map { "icons/i$it.png" to ByteArray(0) }
        assertError(BackupError.TOO_LARGE, zip(*entries))
    }
}
