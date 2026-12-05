package io.github.simplelauncher.layout

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.layout.db.HomeItemEntity
import io.github.simplelauncher.layout.db.LauncherDatabase
import io.github.simplelauncher.widget.WidgetProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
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
}
