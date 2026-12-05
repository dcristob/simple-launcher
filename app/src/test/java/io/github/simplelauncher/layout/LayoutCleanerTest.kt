package io.github.simplelauncher.layout

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.apps.FakeAppSource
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

    private fun startCleaner(scope: kotlinx.coroutines.CoroutineScope) = LayoutCleaner(source, repo, scope).start()

    @Test
    fun uninstallRemovesItems() = runTest {
        repo.addApp(key("com.x"), 0)
        repo.addApp(key("com.y"), 0)
        startCleaner(backgroundScope)
        testScheduler.runCurrent()
        source.emitRemoval("com.x", 0)
        testScheduler.advanceUntilIdle()
        assertEquals(listOf("com.y"), repo.items.first().map { it.app.packageName })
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
        assertEquals(listOf(0L), repo.items.first().map { it.app.userSerial })
    }
}
