package io.github.simplelauncher.settings

import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.gestures.Gesture
import io.github.simplelauncher.gestures.GestureBindings
import io.github.simplelauncher.gestures.LauncherAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList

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

    @Test fun appearancePersists() = runTest {
        val (repo, job) = open()
        val icons = IconSettings("com.pack", IconShape.TEARDROP, 90)
        val dock = LabelStyle(true, 10, 0xFFFF0000, false, 2)
        repo.setIcons(icons)
        repo.setLabelStyle(LabelArea.DOCK, dock)
        job.cancelAndJoin()
        val (again, job2) = open()
        val a = again.appearance.first()
        assertEquals(icons, a.icons)
        assertEquals(dock, a.label(LabelArea.DOCK))
        job2.cancelAndJoin()
    }

    @Test fun gesturesSurviveAppearanceWrites() = runTest {
        val (repo, job) = open()
        repo.setGesture(Gesture.DOUBLE_TAP, LauncherAction.None)
        repo.setLabelStyle(LabelArea.HOME, LabelStyle(false, 12, null, true, 1))
        assertEquals(LauncherAction.None, repo.gestures.first()[Gesture.DOUBLE_TAP])
        job.cancelAndJoin()
    }

    /** A store whose first read fails, and whose writes always fail. */
    private class FlakyStore(private val stored: Preferences) : DataStore<Preferences> {
        var readFailures = 1
        override val data: Flow<Preferences> = flow {
            if (readFailures-- > 0) throw IOException("disk")
            emit(stored)
        }
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = throw IOException("disk")
    }

    @Test fun readErrorDoesNotEndFlow() = runTest {
        val stored = mutablePreferencesOf().also { AppearanceCodec.writeIcons(it, IconSettings("p", IconShape.CIRCLE, 100)) }
        val repo = SettingsRepository(FlakyStore(stored))
        val seen = repo.appearance.take(2).toList()
        assertEquals(listOf(Appearance(), Appearance(icons = IconSettings("p", IconShape.CIRCLE, 100))), seen)
    }

    @Test fun writeErrorReturnsFalse() = runTest {
        val repo = SettingsRepository(FlakyStore(mutablePreferencesOf()))
        assertEquals(false, repo.setGesture(Gesture.DOUBLE_TAP, LauncherAction.None))
        assertEquals(false, repo.setIcons(IconSettings(shape = IconShape.CIRCLE)))
        assertEquals(false, repo.setLabelStyle(LabelArea.HOME, LabelStyle.defaultFor(LabelArea.DOCK)))
    }

    @Test fun updateReadsInsideEdit() = runTest {
        val (repo, job) = open()
        val a = async(Dispatchers.Default) { repo.update { it.copy(drawer = it.drawer.copy(columns = 4)) } }
        val b = async(Dispatchers.Default) { repo.update { it.copy(icons = it.icons.copy(sizePercent = 120)) } }
        assertEquals(true, a.await())
        assertEquals(true, b.await())
        val now = repo.appearance.first()
        assertEquals(4, now.drawer.columns)
        assertEquals(120, now.icons.sizePercent)
        job.cancelAndJoin()
    }

    /** A failed read must never hand the layout the default grid: it would move items for good. */
    @Test fun storedAppearanceSkipsReadErrors() = runTest {
        val stored = mutablePreferencesOf().also { AppearanceCodec.write(it, Appearance().withLayout(6, 7, 7)) }
        val repo = SettingsRepository(FlakyStore(stored))
        assertEquals(io.github.simplelauncher.layout.LayoutConfig(6, 7, 7), repo.storedAppearance.first().layout)
    }
}
