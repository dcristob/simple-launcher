package io.github.simplelauncher.home

import android.content.pm.ActivityInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeOrientationTest {
    @Test fun rotationAllowedFollowsTheSystem() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, homeOrientation(rotate = true))
    }

    @Test fun rotationOffKeepsPortrait() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, homeOrientation(rotate = false))
    }
}
