package io.github.simplelauncher.ui

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs

/**
 * Decides whether a gesture on an icon is a swipe up. It decides once, as soon as the finger has
 * moved the full touch slop (as far as a tap or long press tolerates): upward-dominant movement claims the gesture (and its events are then
 * consumed, so the home screen's own swipe-up and the pager don't also react); anything else is
 * left alone for the rest of the gesture.
 */
class SwipeUpTracker(private val slop: Float, private val minDistance: Float) {

    private enum class State { UNDECIDED, CLAIMED, REJECTED }

    private var state = State.UNDECIDED

    /** [total] is the offset from the down position. Returns true when the change should be consumed. */
    fun onMove(total: Offset): Boolean {
        if (state == State.UNDECIDED && total.getDistance() > slop) {
            state = if (-total.y > abs(total.x)) State.CLAIMED else State.REJECTED
        }
        return state == State.CLAIMED
    }

    /** Returns true when the swipe action should run. */
    fun onUp(total: Offset): Boolean = state == State.CLAIMED && -total.y >= minDistance

    /** The press became a long press (menu or drag): an undecided gesture is no longer a swipe. */
    fun onLongPress() {
        if (state == State.UNDECIDED) state = State.REJECTED
    }

    /** Not a swipe on this icon after all (a second finger, or the home screen took the touch), even if claimed. */
    fun reject() {
        state = State.REJECTED
    }

    fun reset() {
        state = State.UNDECIDED
    }
}
