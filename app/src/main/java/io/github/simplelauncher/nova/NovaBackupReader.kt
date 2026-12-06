package io.github.simplelauncher.nova

import java.io.File
import java.io.InputStream

/**
 * A `.novabackup` → [NovaImport]: the archive ([NovaZip]), the database ([NovaDb], a private temp
 * copy that is always deleted), the preferences ([NovaPrefs]) and the mapping ([NovaMapper]).
 */
class NovaBackupReader(private val tempDir: File) {

    /** Throws [io.github.simplelauncher.backup.BackupException]; leaves [tempDir] empty either way. */
    fun read(input: InputStream): NovaImport {
        // Copies left by a crash in an earlier read.
        tempDir.listFiles()?.forEach { it.delete() }
        val archive = NovaZip.read(input, tempDir)
        try {
            val tables = NovaDb.read(archive.db)
            val prefs = archive.prefsXml?.let { NovaPrefs.read(it.inputStream()) }.orEmpty()
            return NovaMapper.toBackup(tables, prefs, archive.createdAt)
        } finally {
            for (suffix in listOf("", "-journal", "-wal", "-shm")) File(archive.db.path + suffix).delete()
        }
    }
}
