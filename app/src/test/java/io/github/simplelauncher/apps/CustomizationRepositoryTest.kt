package io.github.simplelauncher.apps

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.layout.AppPresence
import io.github.simplelauncher.layout.db.LauncherDatabase
import io.github.simplelauncher.layout.inMemoryDb
import io.github.simplelauncher.layout.key
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class CustomizationRepositoryTest {

    private lateinit var db: LauncherDatabase
    private lateinit var repo: CustomizationRepository
    private val k = key("com.a")

    @Before fun setUp() {
        db = inMemoryDb()
        repo = CustomizationRepository(db)
    }

    @After fun tearDown() = db.close()

    private suspend fun all() = repo.all.first()

    @Test fun renameStoresTrimmed() = runTest {
        repo.setLabel(k, "  Mail ")
        assertEquals("Mail", all()[k]?.label)
    }

    @Test fun blankRenameClearsRow() = runTest {
        repo.setLabel(k, "Mail")
        repo.setLabel(k, " ")
        assertFalse(k in all())
        db.query("SELECT COUNT(*) FROM app_customizations", null).use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
    }

    @Test fun iconOverrideReplacesAndReturnsOldFile() = runTest {
        assertNull(repo.setIcon(k, IconOverride.Image("a.png")))
        assertEquals("a.png", repo.setIcon(k, IconOverride.Pack("p", "d")))
        assertEquals(IconOverride.Pack("p", "d"), all()[k]?.icon)
        assertNull(repo.setIcon(k, null))
        assertFalse(k in all())
    }

    @Test fun hiddenKeepsLabel() = runTest {
        repo.setLabel(k, "Mail")
        repo.setHidden(k, true)
        assertEquals(AppCustomization(k, label = "Mail", hidden = true), all()[k])
        repo.setHidden(k, false)
        assertEquals(AppCustomization(k, label = "Mail"), all()[k])
    }

    @Test fun perUserRows() = runTest {
        val work = key("com.a", 10)
        repo.setLabel(k, "Mine")
        assertEquals("Mine", all()[k]?.label)
        assertFalse(work in all())
    }

    @Test fun removePackageReturnsFiles() = runTest {
        val other = AppKey("x", "x.Other", 0)
        repo.setIcon(key("x"), IconOverride.Image("b.png"))
        repo.setLabel(other, "Other")
        repo.setLabel(key("x", 10), "Work")
        assertEquals(listOf("b.png"), repo.removePackage("x", 0))
        assertEquals(setOf(key("x", 10)), all().keys)
    }

    @Test fun imageFilesListsStoredNames() = runTest {
        repo.setIcon(key("x"), IconOverride.Image("b.png"))
        repo.setIcon(key("y"), IconOverride.Pack("p", "d"))
        assertEquals(setOf("b.png"), repo.imageFiles())
        assertTrue(repo.imageFiles().none { it.isEmpty() })
    }

    @Test fun reconcileDeletesMissingAndReturnsFiles() = runTest {
        repo.setIcon(key("gone"), IconOverride.Image("g.png"))
        repo.setHidden(key("gone", 10), true)
        repo.setLabel(key("here"), "Here")
        val files = repo.reconcile { if (it.packageName == "gone") AppPresence.Missing else AppPresence.Present }
        assertEquals(listOf("g.png"), files)
        assertEquals(setOf(key("here")), all().keys)
    }

    @Test fun reconcileKeepsUnknown() = runTest {
        repo.setHidden(key("paused", 10), true)
        assertEquals(emptyList<String>(), repo.reconcile { AppPresence.Unknown })
        assertEquals(setOf(key("paused", 10)), all().keys)
    }

    @Test fun reconcileFollowsMovedActivity() = runTest {
        val old = AppKey("m", "m.Old", 0)
        val new = AppKey("m", "m.New", 0)
        repo.setLabel(old, "Mine")
        repo.setIcon(old, IconOverride.Image("m.png"))
        assertEquals(emptyList<String>(), repo.reconcile { if (it == old) AppPresence.Moved(new) else AppPresence.Present })
        assertEquals(mapOf(new to AppCustomization(new, "Mine", IconOverride.Image("m.png"))), all())
    }

    @Test fun reconcileMovedOntoCustomizedKeepsTarget() = runTest {
        val old = AppKey("m", "m.Old", 0)
        val new = AppKey("m", "m.New", 0)
        repo.setIcon(old, IconOverride.Image("old.png"))
        repo.setLabel(new, "Kept")
        assertEquals(listOf("old.png"), repo.reconcile { if (it == old) AppPresence.Moved(new) else AppPresence.Present })
        assertEquals(mapOf(new to AppCustomization(new, "Kept")), all())
    }
}
