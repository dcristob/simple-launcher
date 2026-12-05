package io.github.simplelauncher.settings

import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.gestures.Gesture
import io.github.simplelauncher.gestures.GestureBindings
import io.github.simplelauncher.gestures.LauncherAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SettingsRepositoryTest {

    @get:Rule val tmp = TemporaryFolder()

    private val file: File by lazy { File(tmp.root, "settings.preferences_pb") }

    /** Opens a store on [file]; cancel the returned job before opening another on the same file. */
    private fun open(): Pair<SettingsRepository, Job> {
        val job = Job()
        return SettingsRepository(settingsDataStore(CoroutineScope(Dispatchers.IO + job)) { file }) to job
    }

    @Test fun emptyStoreGivesDefaults() = runTest {
        val (repo, job) = open()
        assertEquals(GestureBindings.DEFAULT, repo.gestures.first())
        job.cancelAndJoin()
    }

    @Test fun setGesturePersists() = runTest {
        val (repo, job) = open()
        repo.setGesture(Gesture.DOUBLE_TAP, LauncherAction.None)
        job.cancelAndJoin()
        val (again, job2) = open()
        assertEquals(LauncherAction.None, again.gestures.first()[Gesture.DOUBLE_TAP])
        assertEquals(LauncherAction.OpenDrawer, again.gestures.first()[Gesture.SWIPE_UP])
        job2.cancelAndJoin()
    }

    @Test fun setAppBinding() = runTest {
        val (repo, job) = open()
        val k = AppKey("x.y", "x.y.Main", 0)
        repo.setGesture(Gesture.PINCH_IN, LauncherAction.LaunchApp(k))
        assertEquals(LauncherAction.LaunchApp(k), repo.gestures.first()[Gesture.PINCH_IN])
        job.cancelAndJoin()
    }

    @Test fun corruptFileGivesDefaults() = runTest {
        file.writeBytes(byteArrayOf(0x7f, 0x13, 0x00, 0x42, 0x55, 0x01))
        val (repo, job) = open()
        assertEquals(GestureBindings.DEFAULT, repo.gestures.first())
        repo.setGesture(Gesture.SWIPE_DOWN, LauncherAction.ExpandQuickSettings)
        assertEquals(LauncherAction.ExpandQuickSettings, repo.gestures.first()[Gesture.SWIPE_DOWN])
        job.cancelAndJoin()
    }
}
