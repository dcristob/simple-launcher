package io.github.simplelauncher.backup

import io.github.simplelauncher.apps.CustomIconFiles
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Hard limits on what [BackupZip.read] inflates; they count real bytes, never what headers claim. */
data class ZipLimits(
    val jsonBytes: Int = 4 shl 20,
    val imageBytes: Int = 1 shl 20,
    val totalImageBytes: Int = 32 shl 20,
    val entries: Int = 2_000,
)

/** What a backup archive holds: `backup.json` and the icon images, by their plain file names. */
class BackupArchive(val json: String, val images: Map<String, ByteArray>)

/**
 * The `.zip` around `backup.json`. Only `backup.json` and `icons/<name>` (a name [CustomIconFiles]
 * could have made) are allowed, each once; entry names are only ever compared, never used as paths.
 */
object BackupZip {
    const val JSON = "backup.json"
    private const val ICONS = "icons/"

    fun write(out: OutputStream, json: String, images: Map<String, File>) {
        val zip = ZipOutputStream(out)
        zip.putNextEntry(ZipEntry(JSON))
        zip.write(json.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
        for ((name, file) in images) {
            zip.putNextEntry(ZipEntry(ICONS + name))
            file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
        zip.finish()
        zip.flush()
    }

    /** Reads and checks an archive. Throws [BackupException]; never returns a partial archive. */
    fun read(input: InputStream, limits: ZipLimits = ZipLimits()): BackupArchive {
        var json: String? = null
        val images = LinkedHashMap<String, ByteArray>()
        var entries = 0
        var imageTotal = 0L
        try {
            val zip = ZipInputStream(input)
            while (true) {
                val entry = zip.nextEntry ?: break
                if (++entries > limits.entries) throw BackupException(BackupError.TOO_LARGE)
                val name = entry.name
                when {
                    name == JSON -> {
                        if (json != null) throw BackupException(BackupError.DAMAGED)
                        json = readLimited(zip, limits.jsonBytes).toString(Charsets.UTF_8)
                    }
                    name.startsWith(ICONS) && CustomIconFiles.isValidName(name.removePrefix(ICONS)) -> {
                        val file = name.removePrefix(ICONS)
                        if (file in images) throw BackupException(BackupError.DAMAGED)
                        val bytes = readLimited(zip, limits.imageBytes)
                        imageTotal += bytes.size
                        if (imageTotal > limits.totalImageBytes) throw BackupException(BackupError.TOO_LARGE)
                        images[file] = bytes
                    }
                    else -> throw BackupException(BackupError.DAMAGED)
                }
            }
        } catch (e: BackupException) {
            throw e
        } catch (e: ZipException) {
            throw BackupException(if (entries == 0) BackupError.NOT_A_BACKUP else BackupError.DAMAGED, e)
        } catch (e: EOFException) {
            throw BackupException(if (entries == 0) BackupError.NOT_A_BACKUP else BackupError.DAMAGED, e)
        } catch (e: IllegalArgumentException) {
            // ZipInputStream throws it for entry names that aren't valid in the zip's charset.
            throw BackupException(BackupError.DAMAGED, e)
        } catch (e: IOException) {
            throw BackupException(BackupError.READ_FAILED, e)
        }
        return BackupArchive(json ?: throw BackupException(BackupError.NOT_A_BACKUP), images)
    }

    /** The entry's bytes; [BackupError.TOO_LARGE] as soon as more than [max] have been inflated. */
    private fun readLimited(zip: ZipInputStream, max: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val n = zip.read(buf)
            if (n < 0) break
            if (out.size() + n > max) throw BackupException(BackupError.TOO_LARGE)
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}
