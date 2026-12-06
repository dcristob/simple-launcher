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
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.take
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

    @Test fun historyKeepsFlowingAfterReadError() = runTest {
        val k = io.github.simplelauncher.apps.AppKey("p", "p.Main", 0)
        var reads = 0
        val store = object : androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> {
            override val data = kotlinx.coroutines.flow.flow {
                if (reads++ == 0) throw java.io.IOException("disk")
                emit(androidx.datastore.preferences.core.preferencesOf(androidx.datastore.preferences.core.stringPreferencesKey("launches") to LaunchHistory.encode(listOf(Launch(k, 2, 5)))))
            }
            override suspend fun updateData(
                transform: suspend (t: androidx.datastore.preferences.core.Preferences) -> androidx.datastore.preferences.core.Preferences,
            ) = throw java.io.IOException("disk")
        }
        val seen = LaunchHistoryRepository(store).launches.take(2).toList()
        org.junit.Assert.assertEquals(listOf(emptyList(), listOf(Launch(k, 2, 5))), seen)
    }
}
