package io.github.simplelauncher.apps

import io.github.simplelauncher.gestures.ActionCodec
import io.github.simplelauncher.gestures.LauncherAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortcutKeyTest {
    @Test fun `round trips awkward ids through flatten`() {
        for (id in listOf("plain", "a/b#c", "100%", "with space", "ñandú:é", "https://x.org/?a=1#f")) {
            val key = shortcutKey("com.vivaldi.browser", id, 10)
            val back = AppKey.unflatten(key.flatten())
            assertEquals(key, back)
            assertEquals(id, back!!.shortcutId)
            assertTrue(back.isShortcut)
        }
    }

    @Test fun `activity keys are not shortcuts`() {
        val k = AppKey("com.a", "com.a.Main", 0)
        assertFalse(k.isShortcut); assertNull(k.shortcutId)
    }

    @Test fun `malformed shortcut key has no id instead of crashing`() {
        val k = AppKey("com.a", SHORTCUT_PREFIX + "50%", 0)
        assertTrue(k.isShortcut); assertNull(k.shortcutId)
    }

    @Test fun `launch action token round trips a shortcut key`() {
        val k = shortcutKey("com.android.chrome", "a/b#c", 0)
        assertEquals(LauncherAction.LaunchApp(k), ActionCodec.decode(ActionCodec.encode(LauncherAction.LaunchApp(k))))
    }
}
