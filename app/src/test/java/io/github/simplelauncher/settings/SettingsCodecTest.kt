package io.github.simplelauncher.settings

import io.github.simplelauncher.backup.BackupError
import io.github.simplelauncher.backup.BackupException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SettingsCodecTest {

    @get:Rule val tmp = TemporaryFolder()

    private fun damaged(values: Map<String, Any>) {
        try {
            SettingsCodec.canonical(values)
            fail("expected DAMAGED for $values")
        } catch (e: BackupException) {
            assertEquals(BackupError.DAMAGED, e.error)
        }
    }

    @Test fun canonicalKeepsSearchKeys() {
        val out = SettingsCodec.canonical(
            mapOf(
                "search.bar" to "BELOW_DOCK", "search.contacts" to true, "search.engines.count" to 1,
                "search.engine.0.name" to "DDG", "search.engine.0.kind" to "LINK", "search.engine.0.template" to "https://duckduckgo.com/?q=%s",
            ),
        )
        assertEquals("BELOW_DOCK", out["search.bar"]); assertEquals(true, out["search.contacts"]); assertEquals(1, out["search.engines.count"])
    }

    @Test fun canonicalSearchWrongTypeIsDamaged() = damaged(mapOf("search.engines.count" to "three"))

    @Test fun canonicalDropsUnknownAndClamps() {
        val out = SettingsCodec.canonical(
            mapOf("foo" to 1, "grid.columns" to 20, "gesture.DOUBLE_TAP" to "NONE", "gesture.SWIPE_UP" to "OPEN_DRAWER", "gesture.NOPE" to "NONE", "general.lockLayout" to true),
        )
        assertFalse(out.containsKey("foo"))
        assertFalse(out.containsKey("gesture.NOPE"))
        assertFalse(out.containsKey("gesture.SWIPE_UP"))
        assertEquals(8, out["grid.columns"])
        assertEquals("NONE", out["gesture.DOUBLE_TAP"])
        assertEquals(true, out["general.lockLayout"])
    }

    @Test fun canonicalWrongTypeIsDamaged() {
        damaged(mapOf("grid.columns" to "four"))
        damaged(mapOf("general.lockLayout" to 1))
        damaged(mapOf("dock.color" to "red"))
        damaged(mapOf("icons.pack" to 3))
        damaged(mapOf("gesture.DOUBLE_TAP" to 3))
    }

    @Test fun replaceAllIsOneEdit() = runTest {
        val job = Job()
        val repo = SettingsRepository(settingsDataStore(CoroutineScope(Dispatchers.IO + job)) { File(tmp.root, "s.preferences_pb") })
        repo.update { it.copy(drawer = it.drawer.copy(columns = 4)) }
        val values = mapOf<String, Any>("grid.columns" to 4, "dock.color" to 7L, "general.lockLayout" to true, "icons.pack" to "p")
        assertEquals(true, repo.replaceAll(values))
        assertEquals(values, repo.storedValues())
        job.cancelAndJoin()
    }
}
