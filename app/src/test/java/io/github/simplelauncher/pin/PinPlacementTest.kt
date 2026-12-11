package io.github.simplelauncher.pin

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.apps.shortcutKey
import io.github.simplelauncher.layout.Cell
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.layout.DropTarget
import io.github.simplelauncher.layout.LayoutRepository
import io.github.simplelauncher.layout.db.LauncherDatabase
import io.github.simplelauncher.layout.appKey
import io.github.simplelauncher.layout.inMemoryDb
import io.github.simplelauncher.layout.key
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class PinPlacementTest {

    private lateinit var db: LauncherDatabase
    private lateinit var repo: LayoutRepository
    private val pin = shortcutKey("com.browser", "https://example.com/", 0)

    @Before fun setUp() {
        db = inMemoryDb()
        repo = LayoutRepository(db)
    }

    @After fun tearDown() = db.close()

    @Test
    fun `places a new pin`() = runTest {
        assertTrue(placePinned(pin, repo, 0))
        assertEquals(listOf(pin), repo.items.first().map { it.appKey })
    }

    @Test
    fun `does not place a pin already on home`() = runTest {
        assertTrue(placePinned(pin, repo, 0))
        assertFalse(placePinned(pin, repo, 0))
        assertEquals(1, repo.items.first().size)
    }

    @Test
    fun `does not place a pin already in a folder`() = runTest {
        repo.drop(null, key("a"), DropTarget(Container.DESKTOP, 0, Cell(0, 0)))
        repo.drop(null, pin, DropTarget(Container.DESKTOP, 0, Cell(0, 0)), center = true)
        assertFalse(placePinned(pin, repo, 0))
        assertTrue(repo.containsApp(pin))
        assertEquals(1, repo.items.first().size)
    }

    @Test
    fun `two placements at once add one icon`() = runTest {
        listOf(launch { placePinned(pin, repo, 0) }, launch { placePinned(pin, repo, 0) }).joinAll()
        assertEquals(1, repo.items.first().size)
    }
}
