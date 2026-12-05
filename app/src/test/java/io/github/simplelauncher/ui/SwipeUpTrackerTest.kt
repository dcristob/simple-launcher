package io.github.simplelauncher.ui

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeUpTrackerTest {

    private val t = SwipeUpTracker(slop = 16f, minDistance = 60f)

    @Test fun jitterBelowHalfSlopUndecided() {
        assertFalse(t.onMove(Offset(0f, -7f)))
        assertFalse(t.onUp(Offset(0f, -7f)))
    }

    @Test fun upwardIsClaimedAndConsumed() = assertTrue(t.onMove(Offset(2f, -9f)))

    @Test fun horizontalRejectedForGood() {
        assertFalse(t.onMove(Offset(12f, -2f)))
        assertFalse(t.onMove(Offset(12f, -80f)))
        assertFalse(t.onUp(Offset(12f, -80f)))
    }

    @Test fun downwardRejected() {
        assertFalse(t.onMove(Offset(0f, 20f)))
        assertFalse(t.onUp(Offset(0f, -80f)))
    }

    @Test fun firesOnlyPastMinDistance() {
        assertTrue(t.onMove(Offset(0f, -20f)))
        assertFalse(t.onUp(Offset(0f, -59f)))
        t.reset()
        assertTrue(t.onMove(Offset(0f, -20f)))
        assertTrue(t.onUp(Offset(0f, -60f)))
    }

    @Test fun resetStartsFresh() {
        assertFalse(t.onMove(Offset(20f, 0f)))
        t.reset()
        assertTrue(t.onMove(Offset(0f, -20f)))
    }

    @Test fun longPressBeforeDecisionRejects() {
        assertFalse(t.onMove(Offset(0f, -3f)))
        t.onLongPress()
        assertFalse(t.onMove(Offset(0f, -80f)))
        assertFalse(t.onUp(Offset(0f, -80f)))
    }

    @Test fun longPressAfterClaimKeepsClaim() {
        assertTrue(t.onMove(Offset(0f, -20f)))
        t.onLongPress()
        assertTrue(t.onMove(Offset(0f, -70f)))
        assertTrue(t.onUp(Offset(0f, -70f)))
    }
}
