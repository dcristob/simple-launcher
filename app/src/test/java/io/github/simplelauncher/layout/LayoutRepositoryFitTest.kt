package io.github.simplelauncher.layout

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.layout.db.LauncherDatabase
import io.github.simplelauncher.widget.NewWidget
import io.github.simplelauncher.widget.WidgetProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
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
class LayoutRepositoryFitTest {

    private lateinit var db: LauncherDatabase

    @Before fun setUp() {
        db = inMemoryDb()
    }

    @After fun tearDown() = db.close()

    private fun inBounds(items: List<HomeItem>, c: LayoutConfig) = items.filter { it.container == Container.DESKTOP }
        .all { it.x >= 0 && it.y >= 0 && it.x + it.spanX <= c.columns && it.y + it.spanY <= c.rows }

    @Test fun fitToMovesAndAddsPages() = runTest {
        val repo = LayoutRepository(db, LayoutConfig(5, 6, 5))
        repeat(30) { repo.addApp(key("a$it"), 0) }
        assertTrue(repo.addWidget(NewWidget(WidgetProvider("w", "w.P", 0), 7, Span(5, 1)), null, 0))
        val small = LayoutConfig(4, 4, 5)
        repo.fitTo(small)
        val items = repo.items.first()
        assertEquals(31, items.size)
        assertTrue(inBounds(items, small))
        assertEquals(4, items.single { it.content is ItemContent.Widget }.spanX)
        assertTrue(repo.pageCount.first() >= 3)
    }

    @Test fun fitAtStartRepairsOutOfBounds() = runTest {
        val wide = LayoutRepository(db, LayoutConfig(6, 6, 5))
        assertTrue(wide.drop(null, key("edge"), DropTarget(Container.DESKTOP, 0, Cell(5, 0))))
        // As after a crash between fitting and saving a smaller grid: the stored row is outside 5×6.
        val repo = LayoutRepository(db, LayoutConfig(5, 6, 5))
        repo.fitTo(LayoutConfig(5, 6, 5))
        val items = repo.items.first()
        assertEquals(1, items.size)
        assertTrue(inBounds(items, LayoutConfig(5, 6, 5)))
    }

    @Test fun operationsWaitForConfig() = runTest {
        val config = MutableStateFlow<LayoutConfig?>(null)
        val repo = LayoutRepository(db, config)
        val pending = async { repo.addApp(key("a"), 0) }
        testScheduler.runCurrent()
        assertFalse(pending.isCompleted)
        config.value = LayoutConfig(4, 4, 5)
        assertTrue(pending.await())
        assertEquals(Cell(0, 0), repo.items.first().single().let { Cell(it.x, it.y) })
    }

    @Test fun dropUsesLiveConfig() = runTest {
        val config = MutableStateFlow<LayoutConfig?>(LayoutConfig(5, 6, 5))
        val repo = LayoutRepository(db, config)
        config.value = LayoutConfig(4, 4, 5)
        assertFalse(repo.drop(null, key("a"), DropTarget(Container.DESKTOP, 0, Cell(4, 0))))
    }
}
