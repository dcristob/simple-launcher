package io.github.simplelauncher.widget

import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.CancellationException

/**
 * Long press and drag for a hosted widget, without taking anything else from it. Put it on the
 * `AndroidView` that holds the widget (or on its placeholder). Nova-style:
 * - a tap, a scroll inside the widget and a page swipe starting on it go where they would anyway:
 *   this only watches (Initial pass, before the widget's view; Final pass, to see what others took);
 * - a still finger held for the long-press timeout → [onLongPress]; from then on every change is
 *   consumed at the Initial pass, so the widget gets ACTION_CANCEL and the pager and global
 *   gestures let go;
 * - moving past touch slop after that → [onDragStart], [onDrag]…, then [onDragEnd] (or
 *   [onDragCancel] for a system cancel).
 * Moving first, a second finger, lifting, or a change someone else consumed (the pager, a
 * scrolling list) cancels the long press. Positions are in window coordinates.
 */
fun Modifier.widgetTouch(
    enabled: Boolean,
    onLongPress: () -> Unit,
    onDragStart: (Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
): Modifier = composed {
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val isEnabled by rememberUpdatedState(enabled)
    val longPress by rememberUpdatedState(onLongPress)
    val dragStart by rememberUpdatedState(onDragStart)
    val drag by rememberUpdatedState(onDrag)
    val dragEnd by rememberUpdatedState(onDragEnd)
    val dragCancel by rememberUpdatedState(onDragCancel)

    fun toWindow(local: Offset): Offset = coords[0]?.takeIf { it.isAttached }?.localToWindow(local) ?: local

    this
        .onGloballyPositioned { coords[0] = it }
        .pointerInput(Unit) {
            val slop = viewConfiguration.touchSlop
            awaitPointerEventScope {
                while (true) {
                    val first = awaitPointerEvent(PointerEventPass.Initial)
                    val down = first.changes.singleOrNull { it.changedToDownIgnoreConsumed() }
                    if (!isEnabled || down == null || first.changes.count { it.pressed } != 1) {
                        awaitAllUp()
                        continue
                    }
                    awaitPointerEvent(PointerEventPass.Final)
                    val held = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        stillPressed(down.id, down.position, slop)
                    }
                    if (held != null) {
                        // Lifted, moved, a second finger, or taken by someone else.
                        awaitAllUp()
                        continue
                    }
                    longPress()
                    followDrag(down.id, down.position, slop, ::toWindow, dragStart, drag, dragEnd, dragCancel)
                }
            }
        }
}

/** Returns (false) as soon as the press stops being a candidate long press; never returns otherwise. */
private suspend fun AwaitPointerEventScope.stillPressed(id: PointerId, start: Offset, slop: Float): Boolean {
    while (true) {
        val initial = awaitPointerEvent(PointerEventPass.Initial)
        val c = initial.changes.firstOrNull { it.id == id }
        if (c == null || !c.pressed || initial.changes.count { it.pressed } > 1) return false
        if ((c.position - start).getDistance() > slop) return false
        val final = awaitPointerEvent(PointerEventPass.Final)
        if (final.changes.any { it.id == id && it.isConsumed }) return false
    }
}

private suspend fun AwaitPointerEventScope.followDrag(
    id: PointerId,
    start: Offset,
    slop: Float,
    toWindow: (Offset) -> Offset,
    dragStart: (Offset) -> Unit,
    drag: (Offset) -> Unit,
    dragEnd: () -> Unit,
    dragCancel: () -> Unit,
) {
    var dragging = false
    try {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == id }
            // A system cancel (rotation, screen off, focus loss) arrives as an already-consumed up.
            val systemCancel = change != null && !change.pressed && change.isConsumed
            event.changes.forEach { it.consume() }
            if (change == null) {
                if (dragging) dragCancel()
                break
            }
            if (!change.pressed) {
                if (dragging) {
                    if (systemCancel) dragCancel() else dragEnd()
                }
                break
            }
            if (!dragging && (change.position - start).getDistance() > slop) {
                dragging = true
                dragStart(toWindow(change.position))
            }
            if (dragging) drag(toWindow(change.position))
        }
    } catch (e: CancellationException) {
        if (dragging) dragCancel()
        throw e
    }
    awaitAllUp()
}

private suspend fun AwaitPointerEventScope.awaitAllUp() {
    while (currentEvent.changes.any { it.pressed }) awaitPointerEvent(PointerEventPass.Initial)
}
