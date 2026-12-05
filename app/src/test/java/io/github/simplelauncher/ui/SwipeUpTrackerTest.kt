package io.github.simplelauncher.ui

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeUpTrackerTest {

    private val t = SwipeUpTracker(slop = 16f, minDistance = 60f)

    /** Tap and long press tolerate movement up to the full slop; a swipe mustn't claim (and cancel) them earlier. */
    @Test fun upwardWobbleWithinSlopUndecided() {
        assertFalse(t.onMove(Offset(0f, -12f)))
        assertFalse(t.onMove(Offset(3f, -15f)))
        t.onLongPress()
        assertFalse(t.onMove(Offset(0f, -80f)))
    }

    @Test fun jitterBelowHalfSlopUndecided() {
        assertFalse(t.onMove(Offset(0f, -7f)))
        assertFalse(t.onUp(Offset(0f, -7f)))
    }

    @Test fun upwardIsClaimedAndConsumed() = assertTrue(t.onMove(Offset(2f, -17f)))

    @Test fun horizontalRejectedForGood() {
        assertFalse(t.onMove(Offset(17f, -2f)))
        assertFalse(t.onMove(Offset(17f, -80f)))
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

    /** A second finger (a two-finger swipe or pinch starting on a folder) ends the folder's swipe, even once claimed. */
    @Test fun rejectAfterClaimNeverFires() {
        assertTrue(t.onMove(Offset(0f, -20f)))
        t.reject()
        assertFalse(t.onMove(Offset(0f, -80f)))
        assertFalse(t.onUp(Offset(0f, -80f)))
    }

    @Test fun rejectWhileUndecided() {
        t.reject()
        assertFalse(t.onMove(Offset(0f, -80f)))
        assertFalse(t.onUp(Offset(0f, -80f)))
    }
}
