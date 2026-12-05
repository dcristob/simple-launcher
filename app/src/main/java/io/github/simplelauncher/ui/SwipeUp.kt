package io.github.simplelauncher.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** How far up a finger must travel for a swipe up on an icon. */
private val SWIPE_UP_MIN = 24.dp

/**
 * Swipe up on an icon. Apply it **after** `longPressDrag` in the modifier chain, so it sees each
 * event first: once it claims a gesture it consumes it, which cancels the tap, the long press and
 * the home screen's swipe-up-for-drawer. A gesture still undecided at the long-press timeout is left
 * to `longPressDrag` (menu or drag).
 */
fun Modifier.swipeUp(onSwipeUp: () -> Unit): Modifier = composed {
    val callback by rememberUpdatedState(onSwipeUp)
    val minPx = with(LocalDensity.current) { SWIPE_UP_MIN.toPx() }
    pointerInput(minPx) {
        val tracker = SwipeUpTracker(viewConfiguration.touchSlop, minPx)
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            tracker.reset()
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                // A second finger makes it a two-finger gesture or pinch, not this icon's swipe; and a
                // change already consumed before us (the home screen claimed the touch) isn't ours either.
                if (event.changes.count { it.pressed } > 1 || change.isConsumed) tracker.reject()
                if (change.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis) tracker.onLongPress()
                val total = change.position - down.position
                if (!change.pressed) {
                    if (tracker.onUp(total)) {
                        change.consume()
                        callback()
                    }
                    break
                }
                if (tracker.onMove(total)) change.consume()
            }
        }
    }
}
