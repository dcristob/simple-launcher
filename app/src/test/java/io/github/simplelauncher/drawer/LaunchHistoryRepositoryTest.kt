package io.github.simplelauncher.drawer

import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.settings.DrawerRow
import io.github.simplelauncher.settings.settingsDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LaunchHistoryRepositoryTest {

    @get:Rule val tmp = TemporaryFolder()

    /** Turning the row off forgets the history, so turning it on again starts empty (decision 5). */
    @Test fun turningRowOffClearsHistory() = runTest {
        val job = Job()
        val repo = LaunchHistoryRepository(settingsDataStore(CoroutineScope(Dispatchers.IO + job)) { File(tmp.root, "usage.preferences_pb") })
        repo.record(AppKey("a", "a.Main", 0))
        assertEquals(1, repo.launches.first().size)
        repo.clearWhenOff(flowOf(DrawerRow.RECENT))
        assertEquals(1, repo.launches.first().size)
        repo.clearWhenOff(flowOf(DrawerRow.RECENT, DrawerRow.OFF))
        assertEquals(emptyList<Launch>(), repo.launches.first())
        job.cancelAndJoin()
    }
}
