package io.github.simplelauncher.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.gestures.GestureClassifier
import io.github.simplelauncher.gestures.GestureThresholds
import io.github.simplelauncher.gestures.HomeTouch
import io.github.simplelauncher.gestures.TouchFrame
import io.github.simplelauncher.gestures.TouchPointer

/** How close the second tap of a double tap must land to the first (Android's double-tap slop). */
private val DOUBLE_TAP_SLOP = 100.dp

/**
 * Global gestures over the home screen (see [GestureClassifier]). Put it on the container of the
 * pager and dock. Each event is read twice: at the Initial pass, where a claimed two-finger gesture
 * consumes it before the pager and icons see it; and at the Final pass, after the children's Main
 * pass, where the classifier learns what they consumed (and a claimed one-finger swipe is consumed,
 * which stops the pager, whose own slop check runs later in the Final pass). While [enabled] is false nothing is tracked, and turning it
 * back on starts fresh (no half-remembered double tap) from the next touch. The pointer node stays in
 * place either way: removing it mid-touch would cancel the children's gestures too (an icon drag
 * disables the gestures as it starts).
 */
fun Modifier.homeGestures(
    enabled: Boolean,
    onTouch: (HomeTouch) -> Unit,
    blocked: (Offset) -> Boolean = { false },
): Modifier = composed {
    val callback by rememberUpdatedState(onTouch)
    val isBlocked by rememberUpdatedState(blocked)
    val isEnabled by rememberUpdatedState(enabled)
    val tapSlop = with(LocalDensity.current) { DOUBLE_TAP_SLOP.toPx() }
    pointerInput(tapSlop) {
        val classifier = GestureClassifier(
            GestureThresholds(
                touchSlop = viewConfiguration.touchSlop,
                swipeDistance = size.height / 6f,
                longPressMs = viewConfiguration.longPressTimeoutMillis,
                doubleTapMs = viewConfiguration.doubleTapTimeoutMillis,
                doubleTapSlop = tapSlop,
            ),
            blocked = { isBlocked(it) },
        )
        val velocity = VelocityTracker()
        var fingers = 0
        // Set by a single-finger down; cleared once the long-press timeout has been reported or can't apply.
        var longPressDeadline: Long? = null
        var lastUptime = 0L
        // Set while disabled, and until every finger is up after that: never classify half a touch.
        var idle = false
        awaitPointerEventScope {
            while (true) {
                val deadline = longPressDeadline
                val initial: PointerEvent? = if (deadline == null) {
                    awaitPointerEvent(PointerEventPass.Initial)
                } else {
                    withTimeoutOrNull((deadline - lastUptime).coerceAtLeast(0)) { awaitPointerEvent(PointerEventPass.Initial) }
                }
                if (initial == null) {
                    longPressDeadline = null
                    if (isEnabled) classifier.onLongPressTimeout()?.let(callback)
                    continue
                }
                if (!isEnabled || idle) {
                    if (!idle) {
                        classifier.reset()
                        fingers = 0
                        longPressDeadline = null
                        idle = true
                    }
                    // Back to work only on a touch that starts now, never in the middle of one.
                    val pressedNow = initial.changes.filter { it.pressed }
                    val freshTouch = pressedNow.isNotEmpty() && pressedNow.all { it.changedToDown() }
                    if (!isEnabled || !freshTouch) {
                        awaitPointerEvent(PointerEventPass.Final)
                        continue
                    }
                    idle = false
                }
                if (classifier.claimsMultiTouch) initial.changes.forEach { it.consume() }
                val event = awaitPointerEvent(PointerEventPass.Final)
                val pressed = event.changes.filter { it.pressed }
                val time = event.changes.maxOf { it.uptimeMillis }
                lastUptime = time

                if (event.changes.any { it.changedToDown() } && pressed.size == 1 && fingers == 0) velocity.resetTracking()
                fingers = maxOf(fingers, pressed.size)
                longPressDeadline = when {
                    pressed.size != 1 || fingers > 1 -> null
                    event.changes.any { it.changedToDown() } -> time + viewConfiguration.longPressTimeoutMillis
                    else -> longPressDeadline
                }
                // Track the finger (or the two fingers' centre) only while all of them are down.
                if (pressed.isNotEmpty() && pressed.size == fingers) {
                    val centre = pressed.fold(Offset.Zero) { acc, c -> acc + c.position } / pressed.size.toFloat()
                    velocity.addPosition(time, centre)
                }
                val allUp = pressed.isEmpty()
                val frame = TouchFrame(
                    timeMs = time,
                    pointers = event.changes.map { TouchPointer(it.id.value, it.position, it.pressed, it.isConsumed) },
                    velocityY = if (allUp) velocity.calculateVelocity().y else 0f,
                )
                classifier.onFrame(frame)?.let(callback)
                // Consumed only after the classifier read what the children did. At the Final pass we
                // run before the pager, which then sees the swipe as taken and never starts a scroll.
                if (classifier.claimsSwipe) event.changes.forEach { it.consume() }
                if (allUp) {
                    fingers = 0
                    longPressDeadline = null
                }
            }
        }
    }
}
