package io.github.simplelauncher.layout

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.layout.db.HomeItemEntity
import io.github.simplelauncher.layout.db.LauncherDatabase
import io.github.simplelauncher.widget.NewWidget
import io.github.simplelauncher.widget.WidgetProvider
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
class WidgetRepositoryTest {

    private lateinit var db: LauncherDatabase
    private lateinit var repo: LayoutRepository
    private val clock = WidgetProvider("w.p", "w.p.Clock", 0)

    @Before fun setUp() {
        db = inMemoryDb()
        repo = LayoutRepository(db)
    }

    @After fun tearDown() = db.close()

    private suspend fun items() = repo.items.first()

    private suspend fun insertWidget(
        id: Int?,
        provider: String? = "w.p/w.p.Clock",
        user: Long = 0,
        x: Int = 0,
        y: Int = 0,
        spanX: Int = 2,
        spanY: Int = 2,
        page: Int = 0,
    ): Long = db.layoutDao().insert(
        HomeItemEntity(
            container = "DESKTOP", page = page, x = x, y = y, spanX = spanX, spanY = spanY,
            kind = HomeItemEntity.KIND_WIDGET, appKey = null, packageName = "w.p", userSerial = user,
            appWidgetId = id, widgetProvider = provider,
        ),
    )

    @Test
    fun widgetRowReadsAsWidget() = runTest {
        val row = insertWidget(7)
        assertEquals(
            listOf(HomeItem(row, Container.DESKTOP, 0, 0, 0, ItemContent.Widget(clock, 7), spanX = 2, spanY = 2)),
            items(),
        )
    }

    @Test
    fun widgetWithoutIdReadsAsNeedsSetup() = runTest {
        insertWidget(null)
        assertEquals(ItemContent.Widget(clock, null), items().single().content)
    }

    @Test
    fun unparsableProviderIsSkipped() = runTest {
        insertWidget(7, provider = "nonsense")
        assertTrue(items().isEmpty())
    }

    @Test
    fun uninstallRemovesWidgetRow() = runTest {
        insertWidget(7)
        val other = insertWidget(8, user = 10, x = 2)
        repo.removePackage("w.p", 0)
        assertEquals(listOf(other), items().map { it.id })
    }

    // --- Task 3: widget operations ---

    private fun desk(x: Int, y: Int, page: Int = 0) = DropTarget(Container.DESKTOP, page, Cell(x, y))
    private fun widget(id: Int, span: Span = Span(2, 2)) = NewWidget(clock, id, span)
    private suspend fun widgets() = items().filter { it.content is ItemContent.Widget }
    private suspend fun at(pkg: String) = items().single { it.appKey == key(pkg) }.let { Cell(it.x, it.y) }

    private suspend fun fillPage(page: Int) {
        for (y in 0 until 6) for (x in 0 until 5) assertTrue(repo.drop(null, key("fill.$page.$x.$y"), desk(x, y, page)))
    }

    @Test
    fun addWidgetFirstFreeArea() = runTest {
        repo.drop(null, key("a"), desk(0, 0))
        repo.drop(null, key("b"), desk(1, 0))
        assertTrue(repo.addWidget(widget(7), null, 0))
        val w = widgets().single()
        assertEquals(listOf(0, 2, 0, 2, 2), listOf(w.page, w.x, w.y, w.spanX, w.spanY))
        assertEquals(ItemContent.Widget(clock, 7), w.content)
    }

    @Test
    fun addWidgetNewPageWhenFull() = runTest {
        fillPage(0)
        assertTrue(repo.addWidget(widget(7), null, 0))
        val w = widgets().single()
        assertEquals(listOf(1, 0, 0), listOf(w.page, w.x, w.y))
        assertEquals(2, repo.pageCount.first())
    }

    @Test
    fun addWidgetAtTargetReflows() = runTest {
        repo.drop(null, key("a"), desk(1, 1))
        assertTrue(repo.addWidget(widget(7, Span(2, 1)), desk(1, 1), 0))
        val w = widgets().single()
        assertEquals(listOf(1, 1, 2, 1), listOf(w.x, w.y, w.spanX, w.spanY))
        assertEquals(Cell(1, 0), at("a"))
    }

    @Test
    fun addWidgetAtTargetRejected() = runTest {
        fillPage(0)
        assertFalse(repo.addWidget(widget(7), desk(0, 0), 0))
        assertTrue(widgets().isEmpty())
        assertEquals(1, repo.pageCount.first())
    }

    @Test
    fun addWidgetAtTrimmedPage() = runTest {
        assertFalse(repo.addWidget(widget(7), desk(0, 0, page = 3), 0))
        assertTrue(widgets().isEmpty())
    }

    @Test
    fun dragWidgetKeepsSpan() = runTest {
        repo.addWidget(widget(7), null, 0)
        val id = widgets().single().id
        assertTrue(repo.drop(id, null, desk(3, 4)))
        val w = widgets().single()
        assertEquals(listOf(3, 4, 2, 2), listOf(w.x, w.y, w.spanX, w.spanY))
    }

    @Test
    fun resizeWidgetPushesNeighbours() = runTest {
        repo.addWidget(widget(7), null, 0)
        repo.drop(null, key("a"), desk(2, 0))
        val id = widgets().single().id
        assertTrue(repo.resizeWidget(id, Area(0, 0, 3, 2)))
        val snapshot = items()
        val w = snapshot.single { it.id == id }
        assertEquals(listOf(0, 0, 3, 2), listOf(w.x, w.y, w.spanX, w.spanY))
        assertEquals(Cell(3, 0), snapshot.single { it.appKey == key("a") }.let { Cell(it.x, it.y) })
    }

    @Test
    fun resizeRejectedLeavesLayout() = runTest {
        fillPage(0)
        // Make room for exactly one 2×2 widget at (0,0).
        for (c in listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1)) {
            repo.remove(items().single { it.appKey == key("fill.0.${c.first}.${c.second}") }.id)
        }
        assertTrue(repo.addWidget(widget(7), desk(0, 0), 0))
        val before = items()
        val id = widgets().single().id
        assertFalse(repo.resizeWidget(id, Area(0, 0, 3, 2)))
        assertEquals(before, items())
    }

    @Test
    fun setWidgetIdOnPlaceholder() = runTest {
        val row = insertWidget(null)
        assertTrue(repo.setWidgetId(row, 42))
        assertEquals(ItemContent.Widget(clock, 42), items().single().content)
        assertFalse(repo.setWidgetId(9999, 43))
    }

    @Test
    fun setWidgetIdRefusesNonWidget() = runTest {
        repo.drop(null, key("a"), desk(0, 0))
        assertFalse(repo.setWidgetId(items().single().id, 43))
    }

    @Test
    fun widgetIdsFlow() = runTest {
        insertWidget(7)
        insertWidget(9, x = 2)
        insertWidget(null, x = 0, y = 3)
        assertEquals(setOf(7, 9), repo.widgetIds.first())
    }

    @Test
    fun reconcileDeletesMissingProvider() = runTest {
        repo.drop(null, key("a"), desk(4, 5))
        insertWidget(7)
        repo.reconcile({ AppPresence.Unknown }) { AppPresence.Present }
        assertEquals(1, widgets().size)
        repo.reconcile({ AppPresence.Missing }) { AppPresence.Present }
        assertTrue(widgets().isEmpty())
        assertEquals(1, items().size)
    }

    @Test
    fun removeWidget() = runTest {
        repo.drop(null, key("a"), desk(0, 0))
        repo.addWidget(widget(7), desk(0, 0, page = 1), 0)
        assertEquals(2, repo.pageCount.first())
        repo.remove(widgets().single().id)
        assertTrue(widgets().isEmpty())
        assertEquals(1, repo.pageCount.first())
    }
}
