package io.github.simplelauncher.layout

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.gestures.LauncherAction
import io.github.simplelauncher.layout.db.HomeItemEntity
import io.github.simplelauncher.layout.db.LauncherDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class FolderRepositoryTest {

    private lateinit var db: LauncherDatabase
    private lateinit var repo: LayoutRepository

    @Before fun setUp() {
        db = inMemoryDb()
        repo = LayoutRepository(db)
    }

    @After fun tearDown() = db.close()

    private fun desk(x: Int, y: Int, page: Int = 0) = DropTarget(Container.DESKTOP, page, Cell(x, y))
    private fun dock(slot: Int) = DropTarget(Container.DOCK, 0, Cell(slot, 0))

    private suspend fun items() = repo.items.first()
    private suspend fun folderItem() = items().single { it.content is ItemContent.Folder }
    private suspend fun folder() = folderItem().content as ItemContent.Folder
    private suspend fun names() = folder().entries.joinToString(",") { it.app.packageName }
    private suspend fun entryId(pkg: String) = folder().entries.single { it.app == key(pkg) }.id
    private suspend fun rows() = db.layoutDao().allItems()
    private suspend fun ids(pkg: String) = items().single { it.appKey == key(pkg) }.id

    /** A folder at [at] holding [pkgs] in order, built through drops. */
    private suspend fun makeFolder(vararg pkgs: String, at: DropTarget = desk(0, 0)) {
        assertTrue(repo.drop(null, key(pkgs[0]), at))
        for (p in pkgs.drop(1)) assertTrue(repo.drop(null, key(p), at, center = true))
    }

    @Test
    fun drop_centerOnAppCreatesFolderWithBothApps() = runTest {
        makeFolder("a", "b")
        val all = items()
        assertEquals(1, all.size)
        assertEquals(Cell(0, 0), Cell(all[0].x, all[0].y))
        assertEquals("a,b", names())
        assertEquals("", folder().name)
        assertEquals(SwipeAction.FirstApp, folder().swipe)
        assertFalse(folder().coverMode)
    }

    @Test
    fun drop_centerOnFolderAppends() = runTest {
        makeFolder("a", "b", "c")
        assertEquals("a,b,c", names())
    }

    @Test
    fun drop_centerOnFullDockCreatesFolder() = runTest {
        for (i in 0 until 5) assertTrue(repo.drop(null, key("d$i"), dock(i)))
        assertTrue(repo.drop(null, key("new"), dock(2), center = true))
        val dockItems = items().filter { it.container == Container.DOCK }
        assertEquals(5, dockItems.size)
        val slot2 = dockItems.single { it.x == 2 }.content as ItemContent.Folder
        assertEquals(listOf(key("d2"), key("new")), slot2.entries.map { it.app })
    }

    @Test
    fun drop_offCenterOnFullPageRejects() = runTest {
        for (y in 0 until 6) for (x in 0 until 5) assertTrue(repo.drop(null, key("f$x$y"), desk(x, y)))
        val before = items()
        assertFalse(repo.drop(null, key("new"), desk(2, 2), center = false))
        assertEquals(before, items())
    }

    @Test
    fun drop_entryOutOfFolderToEmptyCell() = runTest {
        makeFolder("a", "b", "c")
        assertTrue(repo.drop(entryId("b"), null, desk(3, 3)))
        val b = items().single { it.appKey == key("b") }
        assertEquals(Container.DESKTOP, b.container)
        assertEquals(Cell(3, 3), Cell(b.x, b.y))
        assertEquals("a,c", names())
        assertEquals(listOf(0, 1), rows().filter { it.container == "FOLDER" }.sortedBy { it.x }.map { it.x })
        assertNull(rows().single { it.id == b.id }.folderId)
    }

    @Test
    fun drop_secondToLastEntryOutKeepsOneAppFolder() = runTest {
        makeFolder("a", "b")
        assertTrue(repo.drop(entryId("b"), null, desk(3, 3)))
        assertEquals("a", names())
    }

    @Test
    fun drop_lastEntryOutDeletesFolder() = runTest {
        makeFolder("a", "b")
        assertTrue(repo.drop(entryId("b"), null, desk(3, 3)))
        assertTrue(repo.drop(entryId("a"), null, desk(4, 4)))
        assertTrue(items().none { it.content is ItemContent.Folder })
        assertTrue(rows().none { it.kind == HomeItemEntity.KIND_FOLDER || it.folderId != null })
        assertTrue(db.layoutDao().allFolders().isEmpty())
        assertEquals(setOf(key("a"), key("b")), items().map { it.appKey }.toSet())
    }

    @Test
    fun drop_entryOntoOwnFolderCenterIsNoop() = runTest {
        makeFolder("a", "b")
        val before = rows()
        assertTrue(repo.drop(entryId("a"), null, desk(0, 0), center = true))
        assertEquals(before, rows())
    }

    @Test
    fun drop_lastEntryOntoOwnFolderOffCenter() = runTest {
        makeFolder("a", "b")
        assertTrue(repo.drop(entryId("b"), null, desk(3, 3)))
        assertTrue(repo.drop(entryId("a"), null, desk(0, 0), center = false))
        val all = items()
        assertEquals(Cell(0, 0), all.single { it.appKey == key("a") }.let { Cell(it.x, it.y) })
        assertTrue(all.none { it.content is ItemContent.Folder })
        assertTrue(rows().none { it.kind == HomeItemEntity.KIND_FOLDER || it.folderId != null })
        assertTrue(db.layoutDao().allFolders().isEmpty())
    }

    @Test
    fun drop_folderMovesToDock() = runTest {
        makeFolder("a", "b")
        assertTrue(repo.drop(folderItem().id, null, dock(1)))
        val f = folderItem()
        assertEquals(Container.DOCK, f.container)
        assertEquals(1, f.x)
        assertEquals("a,b", names())
    }

    @Test
    fun moveInFolder_reorders() = runTest {
        makeFolder("a", "b", "c")
        repo.moveInFolder(entryId("c"), afterEntryId = null)
        assertEquals("c,a,b", names())
    }

    @Test
    fun remove_folderDeletesEntriesAndMeta() = runTest {
        makeFolder("a", "b")
        repo.remove(folderItem().id)
        assertTrue(rows().isEmpty())
        assertTrue(db.layoutDao().allFolders().isEmpty())
    }

    @Test
    fun remove_entryReranks() = runTest {
        makeFolder("a", "b", "c")
        repo.remove(entryId("a"))
        assertEquals("b,c", names())
        assertEquals(listOf(0, 1), rows().filter { it.container == "FOLDER" }.sortedBy { it.x }.map { it.x })
    }

    @Test
    fun removePackage_insideFolder() = runTest {
        makeFolder("a", "b", "c")
        repo.removePackage("b", 0)
        assertEquals("a,c", names())
        repo.removePackage("a", 0)
        assertEquals("c", names())
        repo.removePackage("c", 0)
        assertTrue(rows().isEmpty())
        assertTrue(db.layoutDao().allFolders().isEmpty())
    }

    @Test
    fun removePackage_resetsStaleSwipeTarget() = runTest {
        makeFolder("a", "b", "c")
        repo.updateFolder(folderItem().id, "F", SwipeAction.App(entryId("b")), coverMode = false)
        repo.removePackage("b", 0)
        assertEquals(SwipeAction.FirstApp, folder().swipe)
    }

    @Test
    fun updateFolder_persistsAllFields() = runTest {
        makeFolder("a", "b")
        val b = entryId("b")
        repo.updateFolder(folderItem().id, "  Games  ", SwipeAction.App(b), coverMode = true)
        assertEquals(ItemContent.Folder("Games", folder().entries, SwipeAction.App(b), true), folder())
        repo.updateFolder(folderItem().id, "Games", SwipeAction.None, coverMode = false)
        assertEquals(SwipeAction.None, folder().swipe)
    }

    @Test
    fun createFolder_rowsAreConsistent() = runTest {
        makeFolder("a", "b")
        val all = rows()
        val folderRow = all.single { it.kind == HomeItemEntity.KIND_FOLDER }
        assertEquals("DESKTOP", folderRow.container)
        assertNull(folderRow.appKey)
        val entries = all.filter { it.container == "FOLDER" }.sortedBy { it.x }
        assertEquals(listOf(folderRow.id, folderRow.id), entries.map { it.folderId })
        assertEquals(listOf(0, 1), entries.map { it.x })
        assertEquals(listOf(folderRow.id), db.layoutDao().allFolders().map { it.id })
        assertEquals(3, all.size)
    }

    @Test
    fun reconcile_checksAppsInsideFolders() = runTest {
        makeFolder("a", "b", "c")
        repo.reconcile { k ->
            when (k.packageName) {
                "b" -> AppPresence.Missing
                "c" -> AppPresence.Moved(AppKey("c", "c.Other", 0))
                else -> AppPresence.Present
            }
        }
        assertEquals(listOf(key("a"), AppKey("c", "c.Other", 0)), folder().entries.map { it.app })
    }

    private suspend fun folderRow() = db.layoutDao().allFolders().single()

    @Test
    fun updateFolder_globalActionRoundTrips() = runTest {
        makeFolder("a", "b")
        repo.updateFolder(folderItem().id, "", SwipeAction.Global(LauncherAction.ExpandNotifications), coverMode = false)
        assertEquals(SwipeAction.Global(LauncherAction.ExpandNotifications), folder().swipe)
        assertEquals("ACTION:NOTIFICATIONS", folderRow().swipeAction)
        assertNull(folderRow().swipeEntryId)
    }

    @Test
    fun globalLaunchAppRoundTrips() = runTest {
        makeFolder("a", "b")
        val action = SwipeAction.Global(LauncherAction.LaunchApp(key("x")))
        repo.updateFolder(folderItem().id, "", action, coverMode = true)
        assertEquals(action, folder().swipe)
    }

    @Test
    fun unknownStoredActionReadsAsFirstApp() = runTest {
        makeFolder("a", "b")
        repo.updateFolder(folderItem().id, "", SwipeAction.None, coverMode = false)
        db.layoutDao().updateFolder(folderRow().copy(swipeAction = "ACTION:FUTURE"))
        assertEquals(SwipeAction.FirstApp, folder().swipe)
    }

    @Test
    fun actionNoneReadsAsNone() = runTest {
        makeFolder("a", "b")
        repo.updateFolder(folderItem().id, "", SwipeAction.FirstApp, coverMode = false)
        db.layoutDao().updateFolder(folderRow().copy(swipeAction = "ACTION:NONE"))
        assertEquals(SwipeAction.None, folder().swipe)
    }

    @Test
    fun removingAnAppKeepsGlobalAction() = runTest {
        makeFolder("a", "b", "c")
        repo.updateFolder(folderItem().id, "", SwipeAction.Global(LauncherAction.LockScreen), coverMode = false)
        repo.remove(entryId("b"))
        assertEquals(SwipeAction.Global(LauncherAction.LockScreen), folder().swipe)
        assertEquals("a,c", names())
    }

    @Test fun folderIconReplacedReturnsOldFile() = runTest {
        makeFolder("a", "b")
        val id = folderItem().id
        assertNull(repo.setFolderIcon(id, io.github.simplelauncher.apps.IconOverride.Image("a.png")))
        assertEquals("a.png", repo.setFolderIcon(id, io.github.simplelauncher.apps.IconOverride.Pack("p", "d")))
        assertEquals(io.github.simplelauncher.apps.IconOverride.Pack("p", "d"), folder().icon)
        assertNull(repo.setFolderIcon(id, null))
        assertNull(folder().icon)
    }

    @Test fun emptyFolderDeletionReturnsFile() = runTest {
        makeFolder("a", "b")
        repo.setFolderIcon(folderItem().id, io.github.simplelauncher.apps.IconOverride.Image("f.png"))
        val files = java.util.Collections.synchronizedList(mutableListOf<String>())
        val job = backgroundScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { repo.deletedFolderFiles.collect { files += it } }
        repo.remove(entryId("a"))
        repo.remove(entryId("b"))
        assertTrue(items().none { it.content is ItemContent.Folder })
        assertEquals(listOf("f.png"), files.toList())
        job.cancel()
    }

    @Test fun removingFolderReturnsFile() = runTest {
        makeFolder("a", "b")
        repo.setFolderIcon(folderItem().id, io.github.simplelauncher.apps.IconOverride.Image("g.png"))
        val files = java.util.Collections.synchronizedList(mutableListOf<String>())
        val job = backgroundScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { repo.deletedFolderFiles.collect { files += it } }
        repo.remove(folderItem().id)
        assertEquals(listOf("g.png"), files.toList())
        job.cancel()
    }

    @Test fun sweepKeepsFolderFiles() = runTest {
        makeFolder("a", "b")
        repo.setFolderIcon(folderItem().id, io.github.simplelauncher.apps.IconOverride.Image("f.png"))
        assertEquals(setOf("f.png"), repo.folderIconFiles())
    }
}
