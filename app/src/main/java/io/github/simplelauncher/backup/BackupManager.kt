package io.github.simplelauncher.backup

import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.apps.CustomIconFiles
import io.github.simplelauncher.layout.AppPresence
import io.github.simplelauncher.layout.LayoutSettingsWriter
import io.github.simplelauncher.layout.db.HomeItemEntity
import io.github.simplelauncher.nova.NovaBackupReader
import io.github.simplelauncher.nova.NovaSummary
import io.github.simplelauncher.settings.SettingsRepository
import io.github.simplelauncher.widget.WidgetProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** What an import will bring, shown before anything is changed. */
data class ImportPreview(
    val createdAt: Long,
    val pages: Int,
    /** Apps placed on home, in the dock and in folders. */
    val apps: Int,
    val folders: Int,
    val widgets: Int,
    val columns: Int,
    val rows: Int,
    val report: ImportReport,
    /** For a Nova backup: what it brings and skips beyond the layout; null for our own backups. */
    val nova: NovaSummary? = null,
)

/** A backup read, checked and resolved against this install, waiting to be applied. */
class ReadyImport internal constructor(
    val preview: ImportPreview,
    internal val plan: RestorePlan,
    internal val images: Map<String, ByteArray>,
)

/**
 * Export and import of the whole setup. Import: the current setup is saved to `before-import.zip`
 * first; then, under the grid-change lock and the icon-files lock, the images are saved under new
 * names, the settings are journaled ([PendingSettings]), one Room transaction replaces the database,
 * one DataStore edit replaces the settings, and unused images are swept.
 */
class BackupManager(
    private val store: SnapshotStore,
    private val settings: SettingsRepository,
    private val iconFiles: CustomIconFiles,
    private val backupsDir: File,
    private val pending: PendingSettings,
    private val iconFilesLock: Mutex,
    private val writer: LayoutSettingsWriter,
    private val profiles: () -> ProfileMap,
    private val presence: suspend (AppKey) -> AppPresence,
    private val widgetPresence: suspend (WidgetProvider) -> AppPresence,
    private val packInstalled: (String) -> Boolean,
    private val appVersion: String,
    private val novaReader: NovaBackupReader,
    private val now: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** Moves the pre-import copy into place; a parameter so tests can make it fail. */
    private val rename: (File, File) -> Boolean = File::renameTo,
) {
    private val beforeImport get() = File(backupsDir, BEFORE_IMPORT)

    /** Writes the current setup to [out] as a backup archive. Throws [BackupException] (READ_FAILED, WRITE_FAILED). */
    suspend fun export(out: OutputStream) = withContext(io) {
        val snapshot = try {
            store.read()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw BackupException(BackupError.READ_FAILED, e)
        }
        val values = try {
            settings.storedValues()
        } catch (e: IOException) {
            throw BackupException(BackupError.READ_FAILED, e)
        }
        val backup = BackupExport.toBackup(snapshot, values, profiles(), { iconFiles.file(it) != null }, now(), appVersion)
        val images = imagesOf(backup).mapNotNull { name -> iconFiles.file(name)?.let { name to it } }.toMap()
        try {
            BackupZip.write(out, BackupJson.encode(backup), images)
        } catch (e: IOException) {
            throw BackupException(BackupError.WRITE_FAILED, e)
        }
    }

    /** Reads and checks a backup and works out what it will restore here. Changes nothing. Throws [BackupException]. */
    suspend fun read(input: InputStream): ReadyImport = withContext(io) {
        val archive = BackupZip.read(input)
        val backup = BackupJson.decode(archive.json)
        // Our exports only name images they contain: a missing one means a cut-off or altered file.
        if (!archive.images.keys.containsAll(imagesOf(backup))) throw BackupException(BackupError.DAMAGED)
        prepare(backup, archive.images, nova = null)
    }

    /**
     * Reads a Nova Launcher backup and works out what it will restore here. Changes nothing. Nova
     * brings the layout, grid sizes and the gestures it maps; the current customizations and every
     * other setting are kept (M8 decision 1). Throws [BackupException].
     */
    suspend fun readNova(input: InputStream): ReadyImport = withContext(io) {
        val nova = novaReader.read(input)
        val snapshot = try {
            store.read()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw BackupException(BackupError.READ_FAILED, e)
        }
        val values = try {
            settings.storedValues()
        } catch (e: IOException) {
            throw BackupException(BackupError.READ_FAILED, e)
        }
        val current = BackupExport.toBackup(snapshot, values, profiles(), { iconFiles.file(it) != null }, now(), appVersion)
        // Nova decides the search bar, and its engine list replaces ours whole: a default value is stored as no
        // key, so a surviving current key would otherwise sit under Nova's engine at the same index.
        val kept = current.settings.filterKeys { key ->
            key != "search.bar" && !(nova.backup.settings.containsKey("search.engines.count") && key.startsWith("search.engine"))
        }
        val merged = nova.backup.copy(customizations = current.customizations, settings = kept + nova.backup.settings)
        // Through the codec, so a Nova backup meets every check and limit our own backups do.
        val backup = BackupJson.decode(BackupJson.encode(merged))
        val images = imagesOf(backup).associateWith { name ->
            try {
                iconFiles.file(name)?.readBytes() ?: throw BackupException(BackupError.READ_FAILED)
            } catch (e: IOException) {
                throw BackupException(BackupError.READ_FAILED, e)
            }
        }
        prepare(backup, images, nova.summary)
    }

    /** A checked backup resolved against this install, with its preview. */
    private suspend fun prepare(backup: Backup, images: Map<String, ByteArray>, nova: NovaSummary?): ReadyImport {
        val plan = BackupRestore.plan(backup, profiles(), presence, widgetPresence, packInstalled)
        val config = BackupRestore.layoutConfig(plan)
        val rows = BackupRestore.toRows(plan, config, 1, emptyMap())
        val preview = ImportPreview(
            createdAt = backup.createdAt,
            pages = rows.pageCount,
            apps = rows.items.count { it.kind == HomeItemEntity.KIND_APP },
            folders = rows.items.count { it.kind == HomeItemEntity.KIND_FOLDER },
            widgets = rows.items.count { it.kind == HomeItemEntity.KIND_WIDGET },
            columns = config.columns,
            rows = config.rows,
            report = plan.report,
            nova = nova,
        )
        return ReadyImport(preview, plan, images)
    }

    /**
     * Replaces the current setup with [ready]'s. Throws [BackupException]: SAVE_CURRENT_FAILED or
     * WRITE_FAILED, and then nothing has changed. If only the settings can't be written, they stay
     * journaled and are written at the next start.
     */
    suspend fun apply(ready: ReadyImport): ImportReport = withContext(io) {
        writer.exclusive {
            // Becomes the undo copy only once the import is committed: a failed import keeps the old one.
            val current = saveBeforeImport()
            try {
                iconFilesLock.withLock {
                    val plan = ready.plan
                    val saved = HashMap<String, String>()
                    try {
                        for (name in imagesOf(plan)) {
                            val bytes = ready.images[name] ?: continue
                            iconFiles.import(ByteArrayInputStream(bytes))?.let { saved[name] = it }
                        }
                        val config = BackupRestore.layoutConfig(plan)
                        store.replace { firstId ->
                            BackupRestore.toRows(plan, config, firstId, saved).also { rows ->
                                // Journaled inside the transaction, tagged with its rows: see PendingSettings.
                                pending.write(plan.settings, firstId, rows.items.size)
                            }
                        }
                    } catch (e: Exception) {
                        saved.values.forEach { runCatching { iconFiles.delete(it) } }
                        pending.delete()
                        if (e is CancellationException) throw e
                        throw BackupException(BackupError.WRITE_FAILED, e)
                    }
                    // If the copy can't take its place, offer no undo rather than an older import's copy.
                    if (!rename(current, beforeImport)) beforeImport.delete()
                    val written = finishSettings() || finishSettings()
                    sweepLocked()
                    ready.plan.report.copy(settingsPending = !written)
                }
            } finally {
                current.delete()
            }
        }
    }

    private suspend fun finishSettings(): Boolean =
        runCatching { pending.finish(settings) { id, rows -> store.holdsImport(id, rows) } }.getOrDefault(false)

    /** Whether the database holds the import a settings journal belongs to (for [layoutConfigFlow]). */
    suspend fun holdsImport(firstId: Long, rows: Int): Boolean = store.holdsImport(firstId, rows)

    /** When the setup before the last import was saved, or null if there is no such copy. */
    fun lastBeforeImport(): Long? = beforeImport.takeIf { it.isFile }?.lastModified()

    /** The setup from before the last import, ready to be applied like any backup. */
    suspend fun readBeforeImport(): ReadyImport = withContext(io) {
        val input = try {
            FileInputStream(beforeImport)
        } catch (e: IOException) {
            throw BackupException(BackupError.READ_FAILED, e)
        }
        input.use { read(it) }
    }

    /** Deletes icon images nothing uses (left by a crash), never one an import or Edit is about to store. */
    suspend fun sweepUnusedIcons() = withContext(io) {
        iconFilesLock.withLock { sweepLocked() }
    }

    private suspend fun sweepLocked() {
        runCatching {
            val db = store.read()
            iconFiles.sweep((db.folders.mapNotNull { it.iconFile } + db.customizations.mapNotNull { it.iconFile }).toSet())
        }
    }

    /** Exports the current setup to `before-import.zip.tmp` and returns it, or throws SAVE_CURRENT_FAILED. */
    private suspend fun saveBeforeImport(): File {
        val tmp = File(backupsDir, "$BEFORE_IMPORT.tmp")
        try {
            backupsDir.mkdirs()
            FileOutputStream(tmp).use { out ->
                export(out)
                out.fd.sync()
            }
            return tmp
        } catch (e: CancellationException) {
            tmp.delete()
            throw e
        } catch (e: Exception) {
            tmp.delete()
            throw BackupException(BackupError.SAVE_CURRENT_FAILED, e)
        }
    }

    private fun imagesOf(b: Backup): Set<String> =
        (b.items.mapNotNull { ((it as? BackupItem.Folder)?.icon as? BackupIcon.Image)?.file } +
            b.customizations.mapNotNull { (it.icon as? BackupIcon.Image)?.file }).toSet()

    private fun imagesOf(p: RestorePlan): Set<String> =
        (p.items.mapNotNull { ((it as? RestoredItem.Folder)?.icon as? BackupIcon.Image)?.file } +
            p.customizations.mapNotNull { (it.second.icon as? BackupIcon.Image)?.file }).toSet()

    private companion object {
        const val BEFORE_IMPORT = "before-import.zip"
    }
}
