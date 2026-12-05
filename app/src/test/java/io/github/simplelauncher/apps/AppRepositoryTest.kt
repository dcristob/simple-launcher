package io.github.simplelauncher.apps

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppRepositoryTest {

    private suspend fun ReceiveTurbine<List<AppInfo>>.awaitNonEmpty(): List<AppInfo> {
        var item = awaitItem()
        while (item.isEmpty()) item = awaitItem()
        return item
    }

    private fun TestScope.repo(src: FakeAppSource) =
        AppRepository(src, backgroundScope, StandardTestDispatcher(testScheduler))

    @Test
    fun loadsInitialAppsSorted() = runTest {
        val src = FakeAppSource(mutableListOf(app("Zed"), app("Alpha")))
        repo(src).apps.test {
            assertEquals(listOf("Alpha", "Zed"), awaitNonEmpty().map { it.label })
        }
    }

    @Test
    fun reloadsWhenSourceSignalsChange() = runTest {
        val src = FakeAppSource(mutableListOf(app("Alpha")))
        repo(src).apps.test {
            awaitNonEmpty()
            src.list += app("Maps")
            src.emitChange("maps")
            assertTrue(awaitItem().any { it.label == "Maps" })
        }
    }

    @Test
    fun removedAppDisappears() = runTest {
        val maps = app("Maps")
        val src = FakeAppSource(mutableListOf(app("Alpha"), maps))
        repo(src).apps.test {
            awaitNonEmpty()
            src.list -= maps
            src.emitChange("maps")
            assertFalse(awaitItem().any { it.label == "Maps" })
        }
    }

    @Test
    fun multipleActivitiesSamePackageAreDistinct() = runTest {
        val src = FakeAppSource(
            mutableListOf(app("X Camera", "com.x", "com.x.A"), app("X Gallery", "com.x", "com.x.B")),
        )
        repo(src).apps.test {
            assertEquals(2, awaitNonEmpty().size)
        }
    }

    @Test
    fun sameAppInTwoProfilesIsDistinct() = runTest {
        val src = FakeAppSource(mutableListOf(app("Gmail", user = 0), app("Gmail", user = 10)))
        repo(src).apps.test {
            assertEquals(2, awaitNonEmpty().size)
        }
    }
}
