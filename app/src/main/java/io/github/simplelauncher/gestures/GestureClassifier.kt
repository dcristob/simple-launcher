package io.github.simplelauncher.gestures

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.max

/** One pointer in a [TouchFrame]. [consumed]: a child (icon, pager, folder) consumed this change. */
data class TouchPointer(val id: Long, val position: Offset, val down: Boolean, val consumed: Boolean)

/** One pointer event. [velocityY] (px/s) is only read on the frame where the last pointer goes up. */
data class TouchFrame(val timeMs: Long, val pointers: List<TouchPointer>, val velocityY: Float = 0f)

/** Distances in px, times in ms. */
data class GestureThresholds(
    val touchSlop: Float,
    val swipeDistance: Float,
    val flingVelocity: Float = 1000f,
    val longPressMs: Long,
    val doubleTapMs: Long,
    val doubleTapSlop: Float,
    val pinchRatio: Float = 0.75f,
)

/** What a touch on the home screen turned out to be. */
sealed interface HomeTouch {
    data class Fired(val gesture: Gesture) : HomeTouch
    data class LongPress(val at: Offset) : HomeTouch
}

/**
 * Classifies touches on the home screen into [Gesture]s, without stealing them from what's below:
 * - A move a child consumed (the pager, an icon drag, a folder's swipe up) abandons the gesture.
 * - A down a child consumed (an icon) rules out tap, double tap and long press, but not swipes.
 * - A second finger on an undecided, unconsumed gesture makes it a two-finger one; from then on
 *   [claimsMultiTouch] tells the caller to consume the events before the children see them.
 * - A gesture starting where [blocked] says (a widget, from M5) is ignored.
 */
class GestureClassifier(private val t: GestureThresholds, private val blocked: (Offset) -> Boolean = { false }) {

    private enum class Phase { IDLE, ONE, SWIPE, LONG_PRESSED, TWO, TWO_SWIPE, PINCH, ABANDONED }

    private var phase = Phase.IDLE
    private var ids = mutableListOf<Long>()
    private val last = HashMap<Long, Offset>()

    private var downTime = 0L
    private var downPos = Offset.Zero
    private var downConsumed = false
    private var moved = false

    private var startCentroid = Offset.Zero
    private var startSpan = 0f
    private var lastCentroid = Offset.Zero
    private var lastSpan = 0f

    private var lastTapUp: Long? = null
    private var lastTapPos = Offset.Zero

    /** True while a one-finger vertical swipe is ours: the caller consumes it so the pager can't take it over. */
    val claimsSwipe: Boolean get() = phase == Phase.SWIPE

    val claimsMultiTouch: Boolean get() = phase == Phase.TWO || phase == Phase.TWO_SWIPE || phase == Phase.PINCH

    fun reset() {
        phase = Phase.IDLE
        ids.clear()
        last.clear()
        lastTapUp = null
    }

    fun onFrame(frame: TouchFrame): HomeTouch? {
        if (phase == Phase.IDLE) {
            val first = frame.pointers.firstOrNull { it.down } ?: return null
            start(frame, first)
            return null
        }
        for (p in frame.pointers) {
            if (p.down && p.id !in ids) onNewPointer(p)
            if (p.id in ids) last[p.id] = p.position
        }
        when (phase) {
            Phase.ONE, Phase.SWIPE -> trackOne(frame)
            Phase.TWO -> trackTwo(frame, decide = true)
            Phase.TWO_SWIPE, Phase.PINCH -> trackTwo(frame, decide = false)
            else -> Unit
        }
        if (frame.pointers.any { it.down }) return null
        val result = finish(frame)
        phase = Phase.IDLE
        ids.clear()
        last.clear()
        return result
    }

    fun onLongPressTimeout(): HomeTouch? {
        if (phase != Phase.ONE || moved || downConsumed) return null
        phase = Phase.LONG_PRESSED
        return HomeTouch.LongPress(downPos)
    }

    private fun start(frame: TouchFrame, first: TouchPointer) {
        ids = mutableListOf(first.id)
        last[first.id] = first.position
        downTime = frame.timeMs
        downPos = first.position
        downConsumed = first.consumed
        moved = false
        phase = if (blocked(first.position)) Phase.ABANDONED else Phase.ONE
        frame.pointers.filter { it.down && it.id != first.id }.forEach(::onNewPointer)
    }

    private fun onNewPointer(p: TouchPointer) {
        ids += p.id
        last[p.id] = p.position
        when {
            ids.size > 2 -> phase = Phase.ABANDONED
            phase == Phase.ONE -> {
                phase = Phase.TWO
                startCentroid = centroid()
                startSpan = span()
                lastCentroid = startCentroid
                lastSpan = startSpan
            }
            // A swipe already claimed, a long press, or an abandoned gesture: extra fingers change nothing.
            else -> Unit
        }
    }

    private fun trackOne(frame: TouchFrame) {
        val p = frame.pointers.firstOrNull { it.id == ids[0] } ?: return
        if (!p.down) return
        if (p.consumed) {
            phase = Phase.ABANDONED
            return
        }
        val total = p.position - downPos
        if (phase == Phase.ONE && total.getDistance() > t.touchSlop) {
            moved = true
            phase = if (abs(total.y) > abs(total.x)) Phase.SWIPE else Phase.ABANDONED
        }
    }

    private fun trackTwo(frame: TouchFrame, decide: Boolean) {
        // Only while both fingers are in this frame; once one lifts, the last values stand.
        if (frame.pointers.count { it.id == ids[0] || it.id == ids[1] } < 2) return
        lastCentroid = centroid()
        lastSpan = span()
        if (!decide) return
        val move = lastCentroid - startCentroid
        val centroidMove = move.getDistance()
        val spanChange = abs(lastSpan - startSpan)
        if (max(centroidMove, spanChange) <= 2 * t.touchSlop) return
        phase = when {
            spanChange > centroidMove -> Phase.PINCH
            abs(move.y) > abs(move.x) -> Phase.TWO_SWIPE
            else -> Phase.ABANDONED
        }
    }

    private fun finish(frame: TouchFrame): HomeTouch? {
        val tap = phase == Phase.ONE && !moved && !downConsumed && frame.timeMs - downTime < t.longPressMs
        if (!tap) lastTapUp = null
        return when (phase) {
            Phase.ONE -> if (tap) onTap(frame.timeMs) else null
            Phase.SWIPE -> vertical((last[ids[0]] ?: downPos).y - downPos.y, frame.velocityY, Gesture.SWIPE_UP, Gesture.SWIPE_DOWN)
            Phase.TWO_SWIPE -> vertical(lastCentroid.y - startCentroid.y, frame.velocityY, Gesture.TWO_FINGER_SWIPE_UP, Gesture.TWO_FINGER_SWIPE_DOWN)
            Phase.PINCH -> if (lastSpan <= startSpan * t.pinchRatio) HomeTouch.Fired(Gesture.PINCH_IN) else null
            else -> null
        }
    }

    private fun onTap(upTime: Long): HomeTouch? {
        val previous = lastTapUp
        if (previous != null && downTime - previous <= t.doubleTapMs && (downPos - lastTapPos).getDistance() <= t.doubleTapSlop) {
            lastTapUp = null
            return HomeTouch.Fired(Gesture.DOUBLE_TAP)
        }
        lastTapUp = upTime
        lastTapPos = downPos
        return null
    }

    /** A vertical swipe fires if it went far enough, or was flung fast enough the same way. */
    private fun vertical(dy: Float, vy: Float, up: Gesture, down: Gesture): HomeTouch? {
        val far = abs(dy) >= t.swipeDistance
        val flung = abs(vy) >= t.flingVelocity && (vy < 0) == (dy < 0)
        if (!far && !flung) return null
        return HomeTouch.Fired(if (dy < 0) up else down)
    }

    private fun centroid(): Offset {
        val a = last.getValue(ids[0])
        val b = last.getValue(ids[1])
        return (a + b) / 2f
    }

    private fun span(): Float = (last.getValue(ids[0]) - last.getValue(ids[1])).getDistance()
}
