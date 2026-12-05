package io.github.simplelauncher.gestures

import io.github.simplelauncher.apps.AppKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActionCodecTest {

    private val k = AppKey("a.b", "a.b.Main", 10)

    @Test fun roundTripsEveryAction() {
        (PICKABLE_ACTIONS + LauncherAction.LaunchApp(k)).forEach { action ->
            assertEquals(action, ActionCodec.decode(ActionCodec.encode(action)))
        }
    }

    @Test fun tokensAreStable() {
        assertEquals("LOCK_SCREEN", ActionCodec.encode(LauncherAction.LockScreen))
        assertEquals("NOTIFICATIONS", ActionCodec.encode(LauncherAction.ExpandNotifications))
        assertEquals("APP:a.b/a.b.Main#10", ActionCodec.encode(LauncherAction.LaunchApp(k)))
        assertEquals(
            listOf("NONE", "OPEN_DRAWER", "DRAWER_SEARCH", "LOCK_SCREEN", "NOTIFICATIONS", "QUICK_SETTINGS", "RECENTS", "DEFAULT_PAGE", "SETTINGS"),
            PICKABLE_ACTIONS.map(ActionCodec::encode),
        )
    }

    @Test fun unknownTokenIsNull() {
        assertNull(ActionCodec.decode("TELEPORT"))
        assertNull(ActionCodec.decode(""))
        assertNull(ActionCodec.decode(null))
    }

    @Test fun malformedAppIsNull() = assertNull(ActionCodec.decode("APP:nonsense"))
}
