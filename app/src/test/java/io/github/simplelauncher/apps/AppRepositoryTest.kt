package io.github.simplelauncher.apps

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import kotlinx.coroutines.flow.MutableStateFlow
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

    private fun TestScope.repo(src: FakeAppSource, custom: MutableStateFlow<Map<AppKey, AppCustomization>>) =
        AppRepository(src, backgroundScope, StandardTestDispatcher(testScheduler), custom)

    @Test
    fun renameAppliesAndResorts() = runTest {
        val beta = app("Beta")
        val custom = MutableStateFlow<Map<AppKey, AppCustomization>>(emptyMap())
        repo(FakeAppSource(mutableListOf(app("Alpha"), beta)), custom).apps.test {
            assertEquals(listOf("Alpha", "Beta"), awaitNonEmpty().map { it.label })
            custom.value = mapOf(beta.key to AppCustomization(beta.key, label = "Aardvark"))
            val renamed = awaitItem()
            assertEquals(listOf("Aardvark", "Alpha"), renamed.map { it.label })
            assertEquals("Beta", renamed.first().systemLabel)
        }
    }

    @Test
    fun renameIsPerProfile() = runTest {
        val mine = app("Gmail", user = 0)
        val work = app("Gmail", user = 10)
        val custom = MutableStateFlow(mapOf(mine.key to AppCustomization(mine.key, label = "Mail")))
        repo(FakeAppSource(mutableListOf(mine, work)), custom).apps.test {
            val list = awaitNonEmpty()
            assertEquals("Mail", list.single { it.key == mine.key }.label)
            assertEquals("Gmail", list.single { it.key == work.key }.label)
        }
    }

    @Test
    fun hiddenOnlyLeavesDrawer() = runTest {
        val beta = app("Beta")
        val custom = MutableStateFlow(mapOf(beta.key to AppCustomization(beta.key, hidden = true)))
        val r = repo(FakeAppSource(mutableListOf(app("Alpha"), beta)), custom)
        r.apps.test { assertTrue(awaitNonEmpty().single { it.key == beta.key }.hidden) }
        r.drawerApps.test { assertEquals(listOf("Alpha"), awaitNonEmpty().map { it.label }) }
    }

    @Test
    fun notInDrawerAppIsInAppsButNotDrawerApps() = runTest {
        val pin = AppInfo(shortcutKey("maps", "route", 0), "Route", inDrawer = false)
        val r = repo(FakeAppSource(mutableListOf(app("Alpha"), pin)))
        r.apps.test { assertTrue(awaitNonEmpty().any { it.key == pin.key }) }
        r.drawerApps.test { assertEquals(listOf("Alpha"), awaitNonEmpty().map { it.label }) }
    }

    @Test
    fun customizationChangeDoesNotReload() = runTest {
        val beta = app("Beta")
        val src = FakeAppSource(mutableListOf(app("Alpha"), beta))
        val custom = MutableStateFlow<Map<AppKey, AppCustomization>>(emptyMap())
        repo(src, custom).apps.test {
            awaitNonEmpty()
            listOf("B1", "B2", "B3").forEach {
                custom.value = mapOf(beta.key to AppCustomization(beta.key, label = it))
                awaitItem()
            }
            assertEquals(1, src.loadCount)
        }
    }

    @Test
    fun customizationForUnknownAppIgnored() = runTest {
        val ghost = AppKey("ghost", "ghost.Main", 0)
        val custom = MutableStateFlow(mapOf(ghost to AppCustomization(ghost, label = "Ghost")))
        repo(FakeAppSource(mutableListOf(app("Alpha"))), custom).apps.test {
            assertEquals(listOf("Alpha"), awaitNonEmpty().map { it.label })
        }
    }
}
