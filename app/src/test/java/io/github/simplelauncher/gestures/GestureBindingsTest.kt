package io.github.simplelauncher.gestures

import org.junit.Assert.assertEquals
import org.junit.Test

class GestureBindingsTest {

    @Test fun defaultsMatchSpec() {
        val d = GestureBindings.DEFAULT
        assertEquals(LauncherAction.LockScreen, d[Gesture.DOUBLE_TAP])
        assertEquals(LauncherAction.OpenDrawer, d[Gesture.SWIPE_UP])
        assertEquals(LauncherAction.ExpandNotifications, d[Gesture.SWIPE_DOWN])
        assertEquals(LauncherAction.DefaultPage, d[Gesture.HOME_PRESSED])
        assertEquals(LauncherAction.None, d[Gesture.TWO_FINGER_SWIPE_UP])
        assertEquals(LauncherAction.None, d[Gesture.TWO_FINGER_SWIPE_DOWN])
        assertEquals(LauncherAction.None, d[Gesture.PINCH_IN])
    }

    @Test fun overrideWins() {
        val b = GestureBindings.fromTokens(mapOf(Gesture.DOUBLE_TAP to "NONE"))
        assertEquals(LauncherAction.None, b[Gesture.DOUBLE_TAP])
        assertEquals(LauncherAction.OpenDrawer, b[Gesture.SWIPE_UP])
    }

    @Test fun unknownTokenFallsBackToDefault() =
        assertEquals(LauncherAction.LockScreen, GestureBindings.fromTokens(mapOf(Gesture.DOUBLE_TAP to "FUTURE_THING"))[Gesture.DOUBLE_TAP])
}
