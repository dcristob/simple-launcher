package io.github.simplelauncher.apps

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.layout.AppPresence
import io.github.simplelauncher.layout.inMemoryDb
import io.github.simplelauncher.layout.key
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.Collections

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class CustomizationCleanerTest {

    /** An app hidden and then uninstalled while the launcher wasn't running comes back visible on reinstall. */
    @Test fun startForgetsAppsUninstalledMeanwhile() = runTest {
        val db = inMemoryDb()
        val repo = CustomizationRepository(db)
        repo.setHidden(key("ghost"), true)
        repo.setIcon(key("ghost", 10), IconOverride.Image("w.png"))
        repo.setLabel(key("real"), "Real")
        val source = FakeAppSource(mutableListOf()).apply { presence["ghost"] = AppPresence.Missing }
        val deleted = Collections.synchronizedList(mutableListOf<String>())
        CustomizationCleaner(source, repo, backgroundScope, StandardTestDispatcher(testScheduler)) { deleted += it }.start()
        testScheduler.advanceUntilIdle()
        assertEquals(setOf(key("real")), repo.all.first { it.size == 1 }.keys)
        testScheduler.advanceUntilIdle()
        assertEquals(listOf("w.png"), deleted.toList())
        db.close()
    }

    @Test fun uninstallForgetsPackageAndDeletesFiles() = runTest {
        val db = inMemoryDb()
        val repo = CustomizationRepository(db)
        repo.setIcon(key("x"), IconOverride.Image("x.png"))
        repo.setLabel(key("x", 10), "Work")
        val source = FakeAppSource(mutableListOf())
        val deleted = Collections.synchronizedList(mutableListOf<String>())
        CustomizationCleaner(source, repo, backgroundScope, StandardTestDispatcher(testScheduler)) { deleted += it }.start()
        // Wait until the cleaner listens: a removal sent before that is dropped, as on the device.
        withTimeout(5_000) { while (source.removalSubscribers() == 0) yield() }
        source.emitRemoval("x", 0)
        testScheduler.advanceUntilIdle()
        assertEquals(setOf(key("x", 10)), repo.all.first { it.size == 1 }.keys)
        withContext(Dispatchers.Default) { withTimeout(5_000) { while (deleted.isEmpty()) delay(10) } }
        assertEquals(listOf("x.png"), deleted.toList())
        db.close()
    }
}
