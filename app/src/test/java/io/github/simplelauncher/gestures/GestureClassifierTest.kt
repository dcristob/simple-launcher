package io.github.simplelauncher.gestures

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureClassifierTest {

    private val t = GestureThresholds(
        touchSlop = 10f, swipeDistance = 300f, longPressMs = 400, doubleTapMs = 300, doubleTapSlop = 100f,
    )
    private var blocked: (Offset) -> Boolean = { false }
    private val c by lazy { GestureClassifier(t, blocked) }

    private fun p(id: Long, x: Float, y: Float, down: Boolean = true, consumed: Boolean = false) =
        TouchPointer(id, Offset(x, y), down, consumed)

    private fun frame(time: Long, vararg pointers: TouchPointer, vy: Float = 0f) = c.onFrame(TouchFrame(time, pointers.toList(), vy))

    /** A one-finger drag from (x0,y0) to (x1,y1) in 5 steps; returns the result of the up frame. */
    private fun swipe(
        x0: Float, y0: Float, x1: Float, y1: Float, t0: Long = 0, vy: Float = 0f,
        downConsumed: Boolean = false, movesConsumed: Boolean = false,
    ): HomeTouch? {
        assertNull(frame(t0, p(1, x0, y0, consumed = downConsumed)))
        for (i in 1..5) {
            val f = i / 5f
            frame(t0 + i * 10L, p(1, x0 + (x1 - x0) * f, y0 + (y1 - y0) * f, consumed = movesConsumed))
        }
        return frame(t0 + 60, p(1, x1, y1, down = false), vy = vy)
    }

    private fun tap(x: Float, y: Float, at: Long, consumed: Boolean = false, holdMs: Long = 50): HomeTouch? {
        assertNull(frame(at, p(1, x, y, consumed = consumed)))
        return frame(at + holdMs, p(1, x, y, down = false, consumed = consumed))
    }

    /** Two fingers move from (a0,b0) to (a1,b1) in 5 steps; returns the result of the last up frame. */
    private fun twoFinger(a0: Offset, b0: Offset, a1: Offset, b1: Offset, vy: Float = 0f): HomeTouch? {
        frame(0, p(1, a0.x, a0.y))
        frame(5, p(1, a0.x, a0.y), p(2, b0.x, b0.y))
        for (i in 1..5) {
            val f = i / 5f
            val a = a0 + (a1 - a0) * f
            val b = b0 + (b1 - b0) * f
            frame(5 + i * 10L, p(1, a.x, a.y), p(2, b.x, b.y))
        }
        frame(70, p(1, a1.x, a1.y, down = false), p(2, b1.x, b1.y))
        return frame(75, p(2, b1.x, b1.y, down = false), vy = vy)
    }

    @Test fun swipeUpPastDistanceFires() =
        assertEquals(HomeTouch.Fired(Gesture.SWIPE_UP), swipe(500f, 1500f, 510f, 1100f))

    @Test fun shortFastSwipeUpFires() =
        assertEquals(HomeTouch.Fired(Gesture.SWIPE_UP), swipe(500f, 1500f, 500f, 1440f, vy = -1500f))

    @Test fun shortSlowSwipeDoesNothing() = assertNull(swipe(500f, 1500f, 500f, 1440f, vy = -200f))

    @Test fun swipeDownFires() =
        assertEquals(HomeTouch.Fired(Gesture.SWIPE_DOWN), swipe(500f, 500f, 490f, 900f))

    @Test fun horizontalSwipeIsIgnored() = assertNull(swipe(100f, 800f, 500f, 750f))

    @Test fun consumedMoveAbandons() = assertNull(swipe(500f, 1500f, 500f, 1000f, movesConsumed = true))

    @Test fun swipeStartingOnIconStillCounts() =
        assertEquals(HomeTouch.Fired(Gesture.SWIPE_UP), swipe(500f, 1500f, 500f, 1100f, downConsumed = true))

    @Test fun doubleTapFires() {
        assertNull(tap(200f, 200f, at = 0))
        assertEquals(HomeTouch.Fired(Gesture.DOUBLE_TAP), tap(220f, 210f, at = 150))
    }

    @Test fun slowSecondTapIsNotDoubleTap() {
        assertNull(tap(200f, 200f, at = 0))
        assertNull(tap(200f, 200f, at = 450))
    }

    @Test fun farSecondTapIsNotDoubleTap() {
        assertNull(tap(200f, 200f, at = 0))
        assertNull(tap(500f, 200f, at = 150))
    }

    @Test fun tapOnIconBreaksDoubleTap() {
        assertNull(tap(200f, 200f, at = 0))
        assertNull(tap(200f, 200f, at = 150, consumed = true))
    }

    @Test fun thirdTapStartsOver() {
        assertNull(tap(200f, 200f, at = 0))
        assertEquals(HomeTouch.Fired(Gesture.DOUBLE_TAP), tap(200f, 200f, at = 150))
        assertNull(tap(200f, 200f, at = 300))
    }

    @Test fun heldPressIsNotATap() {
        assertNull(tap(200f, 200f, at = 0, holdMs = 500))
        assertNull(tap(200f, 200f, at = 600))
    }

    @Test fun longPressOnEmptySpace() {
        frame(0, p(1, 300f, 400f))
        frame(100, p(1, 303f, 402f))
        assertEquals(HomeTouch.LongPress(Offset(300f, 400f)), c.onLongPressTimeout())
        // Releasing after the long press is not a tap.
        assertNull(frame(500, p(1, 303f, 402f, down = false)))
    }

    @Test fun longPressOnIconIgnored() {
        frame(0, p(1, 300f, 400f, consumed = true))
        assertNull(c.onLongPressTimeout())
    }

    @Test fun twoFingerSwipeUpFires() = assertEquals(
        HomeTouch.Fired(Gesture.TWO_FINGER_SWIPE_UP),
        twoFinger(Offset(300f, 1500f), Offset(600f, 1500f), Offset(300f, 1100f), Offset(600f, 1100f)),
    )

    @Test fun twoFingerSwipeDownFires() = assertEquals(
        HomeTouch.Fired(Gesture.TWO_FINGER_SWIPE_DOWN),
        twoFinger(Offset(300f, 500f), Offset(600f, 500f), Offset(300f, 900f), Offset(600f, 900f)),
    )

    @Test fun secondFingerClaimsMultiTouch() {
        frame(0, p(1, 300f, 500f))
        assertFalse(c.claimsMultiTouch)
        frame(5, p(1, 300f, 500f), p(2, 600f, 500f))
        assertTrue(c.claimsMultiTouch)
        frame(20, p(1, 300f, 500f, down = false), p(2, 600f, 500f))
        frame(30, p(2, 600f, 500f, down = false))
        assertFalse(c.claimsMultiTouch)
    }

    @Test fun pinchInFires() = assertEquals(
        HomeTouch.Fired(Gesture.PINCH_IN),
        twoFinger(Offset(200f, 800f), Offset(800f, 800f), Offset(350f, 800f), Offset(650f, 800f)),
    )

    @Test fun pinchOutDoesNothing() =
        assertNull(twoFinger(Offset(350f, 800f), Offset(650f, 800f), Offset(200f, 800f), Offset(800f, 800f)))

    @Test fun threeFingersAbandon() {
        frame(0, p(1, 300f, 1500f))
        frame(5, p(1, 300f, 1500f), p(2, 600f, 1500f))
        frame(10, p(1, 300f, 1500f), p(2, 600f, 1500f), p(3, 800f, 1500f))
        frame(20, p(1, 300f, 1000f), p(2, 600f, 1000f), p(3, 800f, 1000f))
        frame(30, p(1, 300f, 1000f, down = false), p(2, 600f, 1000f), p(3, 800f, 1000f))
        frame(40, p(2, 600f, 1000f, down = false), p(3, 800f, 1000f))
        assertNull(frame(50, p(3, 800f, 1000f, down = false)))
    }

    @Test fun secondFingerAfterClaimedSwipeIgnored() {
        frame(0, p(1, 500f, 1500f))
        frame(10, p(1, 500f, 1400f))
        frame(20, p(1, 500f, 1400f), p(2, 700f, 1400f))
        assertFalse(c.claimsMultiTouch)
        frame(30, p(1, 500f, 1100f), p(2, 700f, 1400f))
        frame(40, p(1, 500f, 1100f), p(2, 700f, 1400f, down = false))
        assertEquals(HomeTouch.Fired(Gesture.SWIPE_UP), frame(50, p(1, 500f, 1100f, down = false)))
    }

    @Test fun secondFingerAfterPagerTookItIgnored() {
        frame(0, p(1, 100f, 800f))
        frame(10, p(1, 200f, 800f, consumed = true))
        frame(20, p(1, 250f, 800f, consumed = true), p(2, 600f, 800f))
        assertFalse(c.claimsMultiTouch)
        frame(30, p(1, 250f, 800f, down = false), p(2, 600f, 400f))
        assertNull(frame(40, p(2, 600f, 400f, down = false)))
    }

    @Test fun blockedStartIsIgnored() {
        blocked = { it.y < 100f }
        assertNull(swipe(500f, 50f, 500f, 600f))
    }

    @Test fun resetForgetsFirstTap() {
        assertNull(tap(200f, 200f, at = 0))
        c.reset()
        assertNull(tap(200f, 200f, at = 150))
    }

    @Test fun verticalSwipeClaimsTouchUntilUp() {
        frame(0, p(1, 500f, 1500f))
        assertFalse(c.claimsSwipe)
        frame(10, p(1, 505f, 1480f))
        assertTrue(c.claimsSwipe)
        frame(20, p(1, 505f, 1480f, down = false))
        assertFalse(c.claimsSwipe)
    }

    @Test fun horizontalSwipeNeverClaims() {
        frame(0, p(1, 500f, 1500f))
        frame(10, p(1, 530f, 1495f))
        assertFalse(c.claimsSwipe)
    }
}
