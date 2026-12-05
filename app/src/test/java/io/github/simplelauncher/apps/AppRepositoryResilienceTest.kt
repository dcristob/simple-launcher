package io.github.simplelauncher.apps

import app.cash.turbine.test
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class AppRepositoryResilienceTest {

    private class FlakySource(var apps: List<AppInfo>) : AppSource {
        val changes = MutableSharedFlow<String?>()
        var failNext = false
        override fun loadApps(): List<AppInfo> {
            if (failNext) { failNext = false; throw IllegalStateException("profile vanished") }
            return apps
        }
        override fun changes(): Flow<String?> = changes
        override fun removals(): Flow<PackageRemoval> = kotlinx.coroutines.flow.emptyFlow()
        override fun presence(key: AppKey) = io.github.simplelauncher.layout.AppPresence.Present
    }

    @Test
    fun failedReloadKeepsLastListAndLaterReloadsStillWork() = runTest {
        val src = FlakySource(listOf(app("Alpha")))
        val repo = AppRepository(src, backgroundScope, StandardTestDispatcher(testScheduler))
        repo.apps.test {
            var item = awaitItem()
            while (item.isEmpty()) item = awaitItem()
            assertEquals(listOf("Alpha"), item.map { it.label })

            src.failNext = true
            src.changes.emit(null)
            testScheduler.advanceUntilIdle()

            src.apps = listOf(app("Alpha"), app("Maps"))
            src.changes.emit("maps")
            assertEquals(listOf("Alpha", "Maps"), awaitItem().map { it.label })
        }
    }
}
