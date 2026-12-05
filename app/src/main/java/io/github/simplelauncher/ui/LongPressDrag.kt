package io.github.simplelauncher.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.CancellationException

/**
 * Nova-style press handling:
 * - tap → [onTap]
 * - long press and release → [onLongPress] (open the menu)
 * - long press then move past touch slop → [onDragStart], [onDrag]…, then [onDragEnd] or [onDragCancel]
 *
 * Positions are reported in window coordinates.
 */
fun Modifier.longPressDrag(
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onDragStart: (Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
): Modifier = composed {
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val tap by rememberUpdatedState(onTap)
    val longPress by rememberUpdatedState(onLongPress)
    val dragStart by rememberUpdatedState(onDragStart)
    val drag by rememberUpdatedState(onDrag)
    val dragEnd by rememberUpdatedState(onDragEnd)
    val dragCancel by rememberUpdatedState(onDragCancel)

    fun toWindow(local: Offset): Offset = coords[0]?.takeIf { it.isAttached }?.localToWindow(local) ?: local

    this
        .onGloballyPositioned { coords[0] = it }
        // A no-op onLongPress stops detectTapGestures from treating a long press release as a tap.
        .pointerInput(Unit) { detectTapGestures(onTap = { tap() }, onLongPress = {}) }
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val pressed = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                longPress()
                var dragging = false
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pressed.id }
                        if (change == null) {
                            if (dragging) dragCancel()
                            break
                        }
                        if (!change.pressed) {
                            // A real finger-up reaches us unconsumed. A system cancel (rotation, screen
                            // off, focus loss) arrives as an already-consumed "up": never commit that.
                            if (dragging) {
                                if (change.isConsumed) dragCancel() else dragEnd()
                            }
                            break
                        }
                        if (!dragging && (change.position - pressed.position).getDistance() > viewConfiguration.touchSlop) {
                            dragging = true
                            dragStart(toWindow(change.position))
                        }
                        if (dragging) {
                            drag(toWindow(change.position))
                            change.consume()
                        }
                    }
                } catch (e: CancellationException) {
                    if (dragging) dragCancel()
                    throw e
                }
            }
        }
}
