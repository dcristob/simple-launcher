package io.github.simplelauncher.backup

import android.graphics.Bitmap
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.apps.CustomIconFiles
import io.github.simplelauncher.apps.CustomizationRepository
import io.github.simplelauncher.layout.AppPresence
import io.github.simplelauncher.layout.LayoutRepository
import io.github.simplelauncher.layout.LayoutSettingsWriter
import io.github.simplelauncher.layout.db.LauncherDatabase
import io.github.simplelauncher.layout.inMemoryDb
import io.github.simplelauncher.settings.SettingsRepository
import io.github.simplelauncher.settings.settingsDataStore
import io.github.simplelauncher.widget.WidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.Mutex
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

/** A launcher's storage in [dir]: a fresh in-memory database, a settings file, an icons folder. */
class BackupFixture(val dir: File, val db: LauncherDatabase = inMemoryDb()) {
    val job = Job()
    val settings = SettingsRepository(settingsDataStore(CoroutineScope(Dispatchers.IO + job)) { File(dir, "settings.preferences_pb") })
    val iconsDir = File(dir, "icons")
    val iconFiles = CustomIconFiles(iconsDir)
    val layout = LayoutRepository(db)
    val customizations = CustomizationRepository(db)
    val writer = LayoutSettingsWriter(layout, settings) { 0 }
    val lock = Mutex()
    val backupsDir = File(dir, "backups")
    val pending = PendingSettings(File(backupsDir, "pending-settings.json"))
    var profiles = ProfileMap(mapOf(0L to ProfileKind.PERSONAL, 10L to ProfileKind.WORK))
    var missing: Set<String> = emptySet()

    fun manager(store: SnapshotStore = SnapshotStore(db), backups: File = backupsDir, rename: (File, File) -> Boolean = File::renameTo) = BackupManager(
        store = store,
        settings = settings,
        iconFiles = iconFiles,
        backupsDir = backups,
        pending = pending,
        iconFilesLock = lock,
        writer = writer,
        profiles = { profiles },
        presence = { k: AppKey -> if (k.packageName in missing) AppPresence.Missing else AppPresence.Present },
        widgetPresence = { _: WidgetProvider -> AppPresence.Present },
        packInstalled = { true },
        appVersion = "test",
        now = { 1_765_000_000_000 },
        novaReader = io.github.simplelauncher.nova.NovaBackupReader(File(dir, "nova-import")),
        rename = rename,
    )

    /** A new image in the icons folder, a solid [color] square. */
    fun image(color: Int, side: Int = 64): String {
        val bmp = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        val bytes = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        return iconFiles.import(ByteArrayInputStream(bytes))!!
    }

    fun iconNames(): Set<String> = iconsDir.listFiles()?.map { it.name }?.toSet().orEmpty()

    fun close() {
        job.cancel()
        db.close()
    }
}
