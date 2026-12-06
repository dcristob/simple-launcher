package io.github.simplelauncher.backup

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.apps.IconOverride
import io.github.simplelauncher.layout.AppPresence
import io.github.simplelauncher.layout.LayoutConfig
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.layout.key
import io.github.simplelauncher.settings.SettingsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BackupManagerTest {

    @get:Rule val tmp = TemporaryFolder()
    private lateinit var old: BackupFixture

    @Before fun setUp() {
        old = BackupFixture(tmp.newFolder("old"))
    }

    @After fun tearDown() = old.close()

    /** A backup of a different setup: apps x and y, grid 4×5, with an override image. */
    private suspend fun otherBackup(): ByteArray {
        val other = BackupFixture(tmp.newFolder())
        other.layout.addApp(key("x"), 0)
        other.layout.addApp(key("y"), 0)
        other.customizations.setIcon(key("x"), IconOverride.Image(other.image(0xFF0000FF.toInt())))
        other.writer.setGrid(4, 5)
        return ByteArrayOutputStream().also { other.manager().export(it) }.toByteArray().also { other.close() }
    }

    private suspend fun seedOld() {
        old.layout.addApp(key("a"), 0)
        old.layout.addApp(key("b"), 0)
        old.layout.addApp(key("c"), 0)
        old.customizations.setIcon(key("a"), IconOverride.Image(old.image(0xFFFF0000.toInt())))
        old.settings.update { it.copy(drawer = it.drawer.copy(columns = 3)) }
    }

    private suspend fun state() = Triple(SnapshotStore(old.db).read(), old.settings.storedValues(), old.iconNames())

    private suspend fun expectError(expected: BackupError, block: suspend () -> Unit) {
        try {
            block()
            fail("expected $expected")
        } catch (e: BackupException) {
            assertEquals(expected, e.error)
        }
    }

    @Test fun applyReplacesEverything() = runTest {
        seedOld()
        val bytes = otherBackup()
        val m = old.manager()
        m.apply(m.read(ByteArrayInputStream(bytes)))
        val items = old.layout.items.first()
        assertEquals(setOf("x", "y"), items.mapNotNull { (it.content as? ItemContent.App)?.key?.packageName }.toSet())
        assertEquals(setOf("x"), old.customizations.all.first().keys.map { it.packageName }.toSet())
        assertEquals(4, old.settings.storedValues()["grid.columns"])
        assertNull(old.settings.storedValues()["drawer.columns"])
        assertEquals(1, old.layout.pageCount.first())
        assertFalse(File(old.backupsDir, "pending-settings.json").exists())
    }

    @Test fun beforeImportSaved() = runTest {
        seedOld()
        val m = old.manager()
        assertNull(m.lastBeforeImport())
        m.apply(m.read(ByteArrayInputStream(otherBackup())))
        assertNotNull(m.lastBeforeImport())
        val undo = m.readBeforeImport()
        assertEquals(3, undo.preview.apps)
        m.apply(undo)
        assertEquals(setOf("a", "b", "c"), old.layout.items.first().mapNotNull { (it.content as? ItemContent.App)?.key?.packageName }.toSet())
        assertEquals(3, old.settings.storedValues()["drawer.columns"])
    }

    @Test fun beforeImportSaveFailureAborts() = runTest {
        seedOld()
        val blocked = tmp.newFile("not-a-dir")
        val m = old.manager(backups = blocked)
        val ready = m.read(ByteArrayInputStream(otherBackup()))
        val before = state()
        expectError(BackupError.SAVE_CURRENT_FAILED) { m.apply(ready) }
        assertEquals(before, state())
    }

    @Test fun applyFailureInRoomChangesNothing() = runTest {
        seedOld()
        val broken = object : SnapshotStore(old.db) {
            override suspend fun replace(build: (Long) -> DbSnapshot): DbSnapshot = throw IllegalStateException("disk I/O")
        }
        val m = old.manager(store = broken)
        val ready = m.read(ByteArrayInputStream(otherBackup()))
        val before = state()
        expectError(BackupError.WRITE_FAILED) { m.apply(ready) }
        assertEquals(before, state())
        assertFalse(File(old.backupsDir, "pending-settings.json").exists())
    }

    @Test fun badArchiveChangesNothing() = runTest {
        seedOld()
        val evil = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z ->
                z.putNextEntry(ZipEntry("backup.json")); z.write("{}".toByteArray()); z.closeEntry()
                z.putNextEntry(ZipEntry("icons/../../x.png")); z.write(byteArrayOf(1)); z.closeEntry()
            }
        }.toByteArray()
        val before = state()
        expectError(BackupError.DAMAGED) { old.manager().read(ByteArrayInputStream(evil)) }
        assertEquals(before, state())
        assertFalse(old.backupsDir.exists() && old.backupsDir.list()!!.isNotEmpty())
    }

    private fun committed(store: SnapshotStore = SnapshotStore(old.db)): suspend (Long, Int) -> Boolean = { id, rows -> store.holdsImport(id, rows) }

    @Test fun pendingSettingsFinishedAtStart() = runTest {
        old.pending.write(mapOf("grid.columns" to 4, "grid.rows" to 4), firstId = 1, rows = 0)
        assertEquals(LayoutConfig(4, 4, 5), layoutConfigFlow(old.pending, old.settings, committed()).first())
        assertFalse(File(old.backupsDir, "pending-settings.json").exists())
        assertEquals(mapOf<String, Any>("grid.columns" to 4, "grid.rows" to 4), old.settings.storedValues())
    }

    @Test fun journalWithoutCommitIsDiscarded() = runTest {
        seedOld()
        // Written for an import whose transaction never committed (the process died in between).
        old.pending.write(mapOf("grid.columns" to 4, "grid.rows" to 4), firstId = 1_000, rows = 2)
        assertEquals(LayoutConfig(5, 6, 5), layoutConfigFlow(old.pending, old.settings, committed()).first())
        assertNull(old.settings.storedValues()["grid.columns"])
        assertFalse(File(old.backupsDir, "pending-settings.json").exists())
    }

    @Test fun settingsWriteFailureReported() = runTest {
        seedOld()
        val bytes = otherBackup()
        var failWrites = false
        val flaky = object : DataStore<Preferences> {
            val real = io.github.simplelauncher.settings.settingsDataStore(kotlinx.coroutines.CoroutineScope(Dispatchers.IO + old.job)) { File(tmp.root, "flaky.preferences_pb") }
            override val data: Flow<Preferences> = real.data
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                if (failWrites) throw IOException("disk full") else real.updateData(transform)
        }
        val settings = SettingsRepository(flaky)
        val writer = io.github.simplelauncher.layout.LayoutSettingsWriter(old.layout, settings) { 0 }
        val m = BackupManager(
            SnapshotStore(old.db), settings, old.iconFiles, old.backupsDir, old.pending, old.lock, writer,
            { old.profiles }, { AppPresence.Present }, { AppPresence.Present }, { true }, "t",
            io.github.simplelauncher.nova.NovaBackupReader(File(old.dir, "nova-import")), { 0L },
        )
        val ready = m.read(ByteArrayInputStream(bytes))
        failWrites = true
        assertTrue(m.apply(ready).settingsPending)
        assertNotNull(old.pending.read())
        failWrites = false
        assertEquals(LayoutConfig(4, 5, 5), layoutConfigFlow(old.pending, settings, committed()).first())
    }

    @Test fun missingReferencedImageIsDamaged() = runTest {
        val bytes = otherBackup()
        val zin = java.util.zip.ZipInputStream(ByteArrayInputStream(bytes))
        val json = generateSequence { zin.nextEntry }.first { it.name == "backup.json" }.let { zin.readBytes() }
        val truncated = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z -> z.putNextEntry(ZipEntry("backup.json")); z.write(json); z.closeEntry() }
        }.toByteArray()
        expectError(BackupError.DAMAGED) { old.manager().read(ByteArrayInputStream(truncated)) }
    }

    @Test fun pendingSettingsKeptWhenWriteFails() = runTest {
        val broken = SettingsRepository(object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IOException("disk") }
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = throw IOException("disk")
        })
        old.pending.write(mapOf("grid.columns" to 4), firstId = 1, rows = 0)
        assertFalse(old.pending.finish(broken, committed()))
        assertEquals(mapOf<String, Any>("grid.columns" to 4), old.pending.read()?.values)
    }

    @Test fun staleReconcileCantDeleteNewRows() = runTest {
        seedOld()
        val bytes = otherBackup()
        val m = old.manager()
        val ready = m.read(ByteArrayInputStream(bytes))
        var imported = false
        // Verdicts for the old rows are taken, then the import lands before reconcile's transaction.
        old.layout.reconcile { k ->
            if (!imported) {
                imported = true
                m.apply(ready)
            }
            if (k.packageName in setOf("a", "b", "c")) AppPresence.Missing else AppPresence.Present
        }
        assertEquals(setOf("x", "y"), old.layout.items.first().mapNotNull { (it.content as? ItemContent.App)?.key?.packageName }.toSet())
    }

    @Test fun sweepWaitsForImport() = runTest {
        seedOld()
        val oldImage = old.iconNames().single()
        val gate = CompletableDeferred<Unit>()
        val reached = CompletableDeferred<Unit>()
        val slow = object : SnapshotStore(old.db) {
            override suspend fun replace(build: (Long) -> DbSnapshot): DbSnapshot {
                reached.complete(Unit)
                gate.await()
                return super.replace(build)
            }
        }
        val m = old.manager(store = slow)
        val ready = m.read(ByteArrayInputStream(otherBackup()))
        val applying = async { m.apply(ready) }
        reached.await()
        val staged = old.iconNames() - oldImage
        assertEquals(1, staged.size)
        val sweeping = async(Dispatchers.IO) { old.manager().sweepUnusedIcons() }
        Thread.sleep(200)
        assertTrue(old.iconNames().containsAll(staged))
        gate.complete(Unit)
        applying.await()
        sweeping.await()
        assertEquals(staged, old.iconNames())
    }

    @Test fun oldImagesDeletedAfterImport() = runTest {
        seedOld()
        val oldImage = old.iconNames().single()
        val m = old.manager()
        m.apply(m.read(ByteArrayInputStream(otherBackup())))
        assertFalse(oldImage in old.iconNames())
        assertEquals(1, old.iconNames().size)
    }

    @Test fun exportFailsCleanly() = runTest {
        val broken = SettingsRepository(object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IOException("disk") }
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = throw IOException("disk")
        })
        val m = BackupManager(
            SnapshotStore(old.db), broken, old.iconFiles, old.backupsDir, old.pending, old.lock, old.writer,
            { old.profiles }, { AppPresence.Present }, { AppPresence.Present }, { true }, "t",
            io.github.simplelauncher.nova.NovaBackupReader(File(old.dir, "nova-import")), { 0L },
        )
        val out = ByteArrayOutputStream()
        expectError(BackupError.READ_FAILED) { m.export(out) }
        assertEquals(0, out.size())
    }

    @Test fun previewCountsWhatWillBeRestored() = runTest {
        old.missing = setOf("y")
        val ready = old.manager().read(ByteArrayInputStream(otherBackup()))
        assertEquals(1, ready.preview.apps)
        assertEquals(1, ready.preview.report.skippedApps)
        assertEquals(1, ready.preview.pages)
        assertEquals(4 to 5, ready.preview.columns to ready.preview.rows)
        assertEquals(1_765_000_000_000, ready.preview.createdAt)
    }

    @Test fun failedImportKeepsUndoCopy() = runTest {
        seedOld()
        val m = old.manager()
        m.apply(m.read(ByteArrayInputStream(otherBackup())))
        val broken = object : SnapshotStore(old.db) {
            override suspend fun replace(build: (Long) -> DbSnapshot): DbSnapshot = throw IllegalStateException("disk I/O")
        }
        val failing = old.manager(store = broken)
        expectError(BackupError.WRITE_FAILED) { failing.apply(failing.read(ByteArrayInputStream(otherBackup()))) }
        // The undo copy is still the setup from before the first import (a, b, c), not the current one.
        assertEquals(3, m.readBeforeImport().preview.apps)
        assertFalse(File(old.backupsDir, "before-import.zip.tmp").exists())
    }

    /** If the pre-import copy can't take its place, no stale copy from an older import is offered as undo. */
    @Test fun undoCopyDroppedWhenRenameFails() = runTest {
        seedOld()
        val m = old.manager()
        m.apply(m.read(ByteArrayInputStream(otherBackup())))
        assertNotNull(m.lastBeforeImport())
        val failing = old.manager(rename = { _, _ -> false })
        failing.apply(failing.read(ByteArrayInputStream(otherBackup())))
        assertNull(failing.lastBeforeImport())
        assertFalse(File(old.backupsDir, "before-import.zip.tmp").exists())
    }
}
