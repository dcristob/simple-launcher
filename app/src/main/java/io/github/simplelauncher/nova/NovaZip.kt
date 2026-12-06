package io.github.simplelauncher.nova

import io.github.simplelauncher.backup.BackupError
import io.github.simplelauncher.backup.BackupException
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

/** Hard limits on what [NovaZip.read] inflates; they count real bytes, never what headers claim. */
data class NovaLimits(
    val dbBytes: Long = 64L shl 20,
    val prefsBytes: Int = 1 shl 20,
    val otherBytes: Long = 16L shl 20,
    val entries: Int = 64,
)

/** A `.novabackup` unpacked: its `nova.db` as a private temp file (the caller deletes it), and `nova.xml`. */
class NovaArchive(val db: File, val prefsXml: ByteArray?, val createdAt: Long)

/**
 * The zip around a Nova backup. Only `nova.db` (once, required) and `nova.xml` (at most once) are
 * kept; other plainly named entries are read and dropped. Names are compared, never used as paths.
 */
object NovaZip {
    const val DB = "nova.db"
    const val PREFS = "nova.xml"

    /** Throws [BackupException]; on any failure the temp file is already deleted. */
    fun read(input: InputStream, tempDir: File, limits: NovaLimits = NovaLimits()): NovaArchive {
        var db: File? = null
        var prefs: ByteArray? = null
        var createdAt = 0L
        var entries = 0
        var other = 0L
        try {
            val zip = ZipInputStream(input)
            while (true) {
                val entry = zip.nextEntry ?: break
                if (++entries > limits.entries) throw BackupException(BackupError.TOO_LARGE)
                val name = entry.name
                if (!isPlain(name)) throw BackupException(BackupError.DAMAGED)
                when (name) {
                    DB -> {
                        if (db != null) throw BackupException(BackupError.DAMAGED)
                        tempDir.mkdirs()
                        db = File.createTempFile("nova", ".db", tempDir)
                        db.outputStream().use { copyLimited(zip, it, limits.dbBytes) }
                        createdAt = entry.time.coerceAtLeast(0)
                    }
                    PREFS -> {
                        if (prefs != null) throw BackupException(BackupError.DAMAGED)
                        prefs = ByteArrayOutputStream().also { copyLimited(zip, it, limits.prefsBytes.toLong()) }.toByteArray()
                    }
                    else -> other += copyLimited(zip, Discard, limits.otherBytes - other)
                }
            }
            return NovaArchive(db ?: throw BackupException(BackupError.NOT_A_BACKUP), prefs, createdAt)
        } catch (e: Exception) {
            db?.delete()
            throw when (e) {
                is BackupException -> e
                is ZipException, is EOFException -> BackupException(if (entries == 0) BackupError.NOT_A_BACKUP else BackupError.DAMAGED, e)
                // ZipInputStream throws it for entry names that aren't valid in the zip's charset.
                is IllegalArgumentException -> BackupException(BackupError.DAMAGED, e)
                is IOException -> BackupException(BackupError.READ_FAILED, e)
                else -> e
            }
        }
    }

    /** Drops what is written ([OutputStream.nullOutputStream] needs API 33). */
    private object Discard : OutputStream() {
        override fun write(b: Int) = Unit
        override fun write(b: ByteArray, off: Int, len: Int) = Unit
    }

    /** A bare file name: 1–255 chars, no separators, NUL, `.` or `..`. */
    private fun isPlain(name: String): Boolean =
        name.length in 1..255 && name != "." && name != ".." && name.none { it == '/' || it == '\\' || it == '\u0000' }

    /** Copies the entry to [out]; [BackupError.TOO_LARGE] as soon as more than [max] bytes are inflated. */
    private fun copyLimited(zip: ZipInputStream, out: OutputStream, max: Long): Long {
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val n = zip.read(buf)
            if (n < 0) return total
            total += n
            if (total > max) throw BackupException(BackupError.TOO_LARGE)
            out.write(buf, 0, n)
        }
    }
}
