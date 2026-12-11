package io.github.simplelauncher.layout

import io.github.simplelauncher.layout.appKey
import io.github.simplelauncher.layout.ItemContent
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.apps.FakeAppSource
import io.github.simplelauncher.apps.shortcutKey
import io.github.simplelauncher.layout.db.LauncherDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LayoutCleanerTest {

    private lateinit var db: LauncherDatabase
    private lateinit var repo: LayoutRepository
    private val source = FakeAppSource(mutableListOf())

    @Before fun setUp() {
        db = inMemoryDb()
        repo = LayoutRepository(db)
    }

    @After fun tearDown() = db.close()

    private fun kotlinx.coroutines.test.TestScope.startCleaner(scope: kotlinx.coroutines.CoroutineScope) =
        LayoutCleaner(source, repo, scope, kotlinx.coroutines.test.StandardTestDispatcher(testScheduler)).start()

    @Test
    fun uninstallRemovesItems() = runTest {
        repo.addApp(key("com.x"), 0)
        repo.addApp(key("com.y"), 0)
        startCleaner(backgroundScope)
        testScheduler.runCurrent()
        source.emitRemoval("com.x", 0)
        testScheduler.advanceUntilIdle()
        assertEquals(listOf("com.y"), repo.items.first().map { it.appKey?.packageName })
    }

    @Test
    fun missingPresenceRemovesShortcutHomeRow() = runTest {
        val pin = shortcutKey("com.vivaldi.browser", "a/b#c%", 0)
        repo.addApp(pin, 0)
        repo.addApp(key("com.y"), 0)
        source.presence["com.vivaldi.browser"] = AppPresence.Missing
        startCleaner(backgroundScope)
        testScheduler.advanceUntilIdle()
        assertEquals(listOf("com.y"), repo.items.first { it.size == 1 }.map { it.appKey?.packageName })
    }

    @Test
    fun changeEventDoesNotRemoveItems() = runTest {
        repo.addApp(key("com.x"), 0)
        startCleaner(backgroundScope)
        testScheduler.runCurrent()
        source.emitChange("com.x")
        testScheduler.advanceUntilIdle()
        assertEquals(1, repo.items.first().size)
    }

    @Test
    fun otherProfileUnaffected() = runTest {
        repo.addApp(key("com.x", user = 0), 0)
        startCleaner(backgroundScope)
        testScheduler.runCurrent()
        source.emitRemoval("com.x", 10)
        testScheduler.advanceUntilIdle()
        assertEquals(listOf(0L), repo.items.first().map { it.appKey?.userSerial })
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LayoutCleanerReconcileTest {
    @Test
    fun startReconcilesAgainstSource() = runTest {
        val db = inMemoryDb()
        val repo = LayoutRepository(db)
        repo.addApp(key("ghost"), 0)
        repo.addApp(key("real"), 0)
        val source = FakeAppSource(mutableListOf()).apply { presence["ghost"] = io.github.simplelauncher.layout.AppPresence.Missing }
        LayoutCleaner(source, repo, backgroundScope, kotlinx.coroutines.test.StandardTestDispatcher(testScheduler)).start()
        testScheduler.advanceUntilIdle()
        // Room commits on its own executor: wait for the emission rather than the test scheduler.
        assertEquals(listOf("real"), repo.items.first { it.size == 1 }.map { it.appKey?.packageName })
        db.close()
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LayoutCleanerWidgetTest {

    private fun kotlinx.coroutines.test.TestScope.widgetRow(db: LauncherDatabase) = kotlinx.coroutines.runBlocking {
        db.layoutDao().insert(
            io.github.simplelauncher.layout.db.HomeItemEntity(
                container = "DESKTOP", page = 0, x = 0, y = 0, spanX = 2, spanY = 2,
                kind = io.github.simplelauncher.layout.db.HomeItemEntity.KIND_WIDGET, appKey = null,
                packageName = "w.p", userSerial = 0, appWidgetId = 7, widgetProvider = "w.p/w.p.Clock",
            ),
        )
    }

    @Test
    fun providerChangeReconcilesWidgets() = runTest {
        val db = inMemoryDb()
        val repo = LayoutRepository(db)
        widgetRow(db)
        var presence: AppPresence = AppPresence.Present
        val changes = kotlinx.coroutines.flow.MutableSharedFlow<Unit>()
        LayoutCleaner(
            FakeAppSource(mutableListOf()), repo, backgroundScope, kotlinx.coroutines.test.StandardTestDispatcher(testScheduler),
            widgetPresence = { presence }, providerChanges = changes,
        ).start()
        testScheduler.advanceUntilIdle()
        assertEquals(1, repo.items.first().size)
        presence = AppPresence.Missing
        changes.emit(Unit)
        testScheduler.advanceUntilIdle()
        assertEquals(0, repo.items.first { it.isEmpty() }.size)
        db.close()
    }

    @Test
    fun unknownPresenceKeepsWidgets() = runTest {
        val db = inMemoryDb()
        val repo = LayoutRepository(db)
        widgetRow(db)
        val changes = kotlinx.coroutines.flow.MutableSharedFlow<Unit>()
        LayoutCleaner(
            FakeAppSource(mutableListOf()), repo, backgroundScope, kotlinx.coroutines.test.StandardTestDispatcher(testScheduler),
            widgetPresence = { AppPresence.Unknown }, providerChanges = changes,
        ).start()
        testScheduler.advanceUntilIdle()
        changes.emit(Unit)
        testScheduler.advanceUntilIdle()
        assertEquals(1, repo.items.first().size)
        db.close()
    }
}
