package io.github.simplelauncher.layout

import io.github.simplelauncher.layout.appKey
import io.github.simplelauncher.layout.ItemContent
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.layout.db.LauncherDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LayoutRepositoryTest {

    private lateinit var db: LauncherDatabase
    private lateinit var repo: LayoutRepository

    @Before fun setUp() {
        db = inMemoryDb()
        repo = LayoutRepository(db)
    }

    @After fun tearDown() = db.close()

    private suspend fun items() = repo.items.first()
    private suspend fun pages() = repo.pageCount.first()
    private fun desk(x: Int, y: Int, page: Int = 0) = DropTarget(Container.DESKTOP, page, Cell(x, y))

    private suspend fun fillPage(page: Int) {
        for (y in 0 until 6) for (x in 0 until 5) assertTrue(repo.drop(null, key("fill.$page.$x.$y"), desk(x, y, page)))
    }

    @Test
    fun addApp_placesInFirstFreeCellOfPreferredPage() = runTest {
        repo.drop(null, key("a"), desk(0, 0))
        assertTrue(repo.addApp(key("b"), preferredPage = 0))
        val b = items().single { it.appKey == key("b") }
        assertEquals(Triple(0, 1, 0), Triple(b.page, b.x, b.y))
    }

    @Test
    fun addApp_fallsBackToNextPageWithRoom() = runTest {
        fillPage(0)
        repo.drop(null, key("p1"), desk(4, 5, page = 1)) // creates page 1
        assertEquals(2, pages())
        repo.addApp(key("new"), preferredPage = 0)
        val n = items().single { it.appKey == key("new") }
        assertEquals(Triple(1, 0, 0), Triple(n.page, n.x, n.y))
    }

    @Test
    fun addApp_appendsPageWhenAllFull() = runTest {
        fillPage(0)
        assertTrue(repo.addApp(key("new"), preferredPage = 0))
        assertEquals(2, pages())
        val n = items().single { it.appKey == key("new") }
        assertEquals(Triple(1, 0, 0), Triple(n.page, n.x, n.y))
    }

    @Test
    fun drop_newAppOnFreeCellInserts() = runTest {
        assertTrue(repo.drop(null, key("a"), desk(2, 3)))
        val a = items().single()
        assertEquals(Triple(Container.DESKTOP, 2, 3), Triple(a.container, a.x, a.y))
    }

    @Test
    fun drop_displacementMovesBothAtomically() = runTest {
        repo.drop(null, key("a"), desk(0, 0))
        assertTrue(repo.drop(null, key("b"), desk(0, 0)))
        val all = items()
        assertEquals(2, all.size)
        assertEquals(all.size, all.map { Triple(it.container, it.page, it.x to it.y) }.toSet().size)
        assertEquals(Cell(0, 0), all.single { it.appKey == key("b") }.let { Cell(it.x, it.y) })
        assertEquals(Cell(1, 0), all.single { it.appKey == key("a") }.let { Cell(it.x, it.y) })
    }

    @Test
    fun drop_rejectLeavesLayoutUnchanged() = runTest {
        fillPage(0)
        val before = items()
        assertFalse(repo.drop(null, key("x"), desk(2, 2)))
        assertEquals(before, items())
    }

    @Test
    fun drop_existingItemMovesToDock() = runTest {
        repo.drop(null, key("a"), desk(3, 4))
        val id = items().single().id
        assertTrue(repo.drop(id, key("a"), DropTarget(Container.DOCK, 0, Cell(2, 0))))
        val a = items().single()
        assertEquals(listOf(Container.DOCK, 0, 2, 0), listOf(a.container, a.page, a.x, a.y))
    }

    @Test
    fun drop_ontoNewPageAppendsPage() = runTest {
        assertEquals(1, pages())
        assertTrue(repo.drop(null, key("a"), desk(0, 0, page = 1)))
        assertEquals(2, pages())
    }

    @Test
    fun remove_trimsEmptyTrailingPage() = runTest {
        repo.drop(null, key("a"), desk(0, 0, page = 1))
        assertEquals(2, pages())
        repo.remove(items().single().id)
        assertEquals(1, pages())
    }

    @Test
    fun duplicates_areIndependentRows() = runTest {
        repo.addApp(key("a"), 0)
        repo.addApp(key("a"), 0)
        assertEquals(2, items().size)
        repo.remove(items().first().id)
        assertEquals(1, items().size)
    }

    @Test
    fun removePackage_onlyMatchingUser() = runTest {
        repo.addApp(key("a", user = 0), 0)
        repo.addApp(key("a", user = 10), 0)
        repo.removePackage("a", 10)
        assertEquals(listOf(0L), items().map { it.appKey?.userSerial })
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LayoutReconcileTest {
    private lateinit var db: LauncherDatabase
    private lateinit var repo: LayoutRepository

    @Before fun setUp() {
        db = inMemoryDb()
        repo = LayoutRepository(db)
    }

    @After fun tearDown() = db.close()

    @Test
    fun reconcile_removesMissingRemapsMovedKeepsUnknown() = runTest {
        repo.addApp(key("present"), 0)
        repo.addApp(key("missing"), 0)
        repo.addApp(key("moved"), 0)
        repo.addApp(key("paused", user = 10), 0)
        val movedTo = io.github.simplelauncher.apps.AppKey("moved", "moved.NewMain", 0)
        repo.reconcile { k ->
            when (k.packageName) {
                "present" -> AppPresence.Present
                "missing" -> AppPresence.Missing
                "moved" -> AppPresence.Moved(movedTo)
                else -> AppPresence.Unknown
            }
        }
        val keys = repo.items.first().map { it.appKey }.toSet()
        assertEquals(setOf(key("present"), movedTo, key("paused", user = 10)), keys)
    }

    @Test
    fun reconcile_trimsPagesLeftEmpty() = runTest {
        repo.drop(null, key("missing"), DropTarget(Container.DESKTOP, 1, Cell(0, 0)))
        assertEquals(2, repo.pageCount.first())
        repo.reconcile { AppPresence.Missing }
        assertEquals(1, repo.pageCount.first())
    }
}
