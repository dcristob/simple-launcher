package io.github.simplelauncher.layout

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.layout.db.LauncherDatabase
import io.github.simplelauncher.settings.SettingsRepository
import io.github.simplelauncher.settings.settingsDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LayoutSettingsWriterTest {

    @get:Rule val tmp = TemporaryFolder()
    private lateinit var db: LauncherDatabase

    @Before fun setUp() {
        db = inMemoryDb()
    }

    @After fun tearDown() = db.close()

    private class BrokenStore : DataStore<Preferences> {
        override val data: Flow<Preferences> = flowOf(emptyPreferences())
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = throw IOException("disk")
    }

    private fun inBounds(items: List<HomeItem>, c: LayoutConfig) = items.all {
        val (cols, rows) = if (it.container == Container.DOCK) c.dockSlots to 1 else c.columns to c.rows
        it.x + it.spanX <= cols && it.y + it.spanY <= rows
    }

    @Test fun writerFitsBeforeSaving() = runTest {
        val settings = SettingsRepository(BrokenStore())
        val repo = LayoutRepository(db, settings.appearance.map { it.layout })
        repeat(30) { repo.addApp(key("a$it"), 0) }
        val writer = LayoutSettingsWriter(repo, settings) { 0 }
        assertFalse(writer.setGrid(4, 4))
        assertTrue(inBounds(repo.items.first(), LayoutConfig(4, 4, 5)))
        assertEquals(30, repo.items.first().size)
    }

    @Test fun columnsThenRowsBothKept() = runTest {
        val job = Job()
        val settings = SettingsRepository(settingsDataStore(CoroutineScope(Dispatchers.IO + job)) { File(tmp.root, "c.preferences_pb") })
        val repo = LayoutRepository(db, settings.appearance.map { it.layout })
        val writer = LayoutSettingsWriter(repo, settings) { 0 }
        val a = async(Dispatchers.Default) { writer.setColumns(4) }
        val b = async(Dispatchers.Default) { writer.setRows(4) }
        assertTrue(a.await() && b.await())
        val grid = settings.appearance.first().grid
        assertEquals(4 to 4, grid.columns to grid.rows)
        job.cancelAndJoin()
    }

    @Test fun writerSerializesChanges() = runTest {
        val job = Job()
        val settings = SettingsRepository(settingsDataStore(CoroutineScope(Dispatchers.IO + job)) { File(tmp.root, "s.preferences_pb") })
        val repo = LayoutRepository(db, settings.appearance.map { it.layout })
        repeat(30) { repo.addApp(key("a$it"), 0) }
        val writer = LayoutSettingsWriter(repo, settings) { 0 }
        val a = async(Dispatchers.Default) { writer.setGrid(4, 4) }
        val b = async(Dispatchers.Default) { writer.setGrid(3, 3) }
        assertTrue(a.await() && b.await())
        val stored = settings.appearance.first().layout
        assertTrue(inBounds(repo.items.first(), stored))
        assertEquals(30, repo.items.first().size)
        job.cancelAndJoin()
    }

    @Test fun dockSlotsFitThenSave() = runTest {
        val job = Job()
        val settings = SettingsRepository(settingsDataStore(CoroutineScope(Dispatchers.IO + job)) { File(tmp.root, "d.preferences_pb") })
        val repo = LayoutRepository(db, settings.appearance.map { it.layout })
        (0 until 5).forEach { assertTrue(repo.drop(null, key("d$it"), DropTarget(Container.DOCK, 0, Cell(it, 0)))) }
        val writer = LayoutSettingsWriter(repo, settings) { 0 }
        assertTrue(writer.setDockSlots(3))
        val items = repo.items.first()
        assertEquals(3, items.count { it.container == Container.DOCK })
        assertEquals(2, items.count { it.container == Container.DESKTOP })
        assertEquals(3, settings.appearance.first().dock.slots)
        job.cancelAndJoin()
    }
}
