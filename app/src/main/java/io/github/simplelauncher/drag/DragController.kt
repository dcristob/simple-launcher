package io.github.simplelauncher.drag

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import io.github.simplelauncher.layout.Cell
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.layout.DropTarget
import kotlin.math.floor

/** Hover time at a screen edge before the pager flips a page. */
private const val EDGE_HOVER_MS = 600L

/**
 * Activity-wide drag-and-drop state: what is dragged, where the finger is, and which zones accept
 * drops. Pure geometry, so drop resolution is testable without a UI.
 */
class DragController(private val now: () -> Long = System::currentTimeMillis) {

    var subject: DragSubject? by mutableStateOf(null)
        private set
    var pointer: Offset by mutableStateOf(Offset.Zero)
        private set
    var currentPage: Int by mutableIntStateOf(0)

    val isDragging: Boolean get() = subject != null

    private val zones = LinkedHashMap<String, DropZone>()
    private var edgeEnteredAt: Long? = null

    fun register(key: String, zone: DropZone) {
        zones[key] = zone
    }

    fun unregister(key: String) {
        zones.remove(key)
    }

    fun start(subject: DragSubject, at: Offset) {
        this.subject = subject
        pointer = at
        edgeEnteredAt = null
    }

    fun move(to: Offset) {
        pointer = to
    }

    fun resolve(): DropResult {
        val s = subject ?: return DropResult.Nothing
        val p = pointer
        if (s.source != DragSource.DRAWER && zones.values.any { it is RemoveZone && it.bounds.contains(p) }) {
            return DropResult.Remove
        }
        zones.values.filterIsInstance<GridZone>()
            .firstOrNull { it.page == currentPage && it.bounds.containsInclusive(p) }
            ?.let { return DropResult.OnCell(DropTarget(Container.DESKTOP, it.page, cellIn(it.bounds, p, it.columns, it.rows))) }
        zones.values.filterIsInstance<DockZone>()
            .firstOrNull { it.bounds.containsInclusive(p) }
            ?.let { return DropResult.OnCell(DropTarget(Container.DOCK, 0, cellIn(it.bounds, p, it.slots, 1))) }
        return DropResult.Nothing
    }

    fun end(): Pair<DragSubject, DropResult>? {
        val s = subject ?: return null
        val result = resolve()
        subject = null
        edgeEnteredAt = null
        return s to result
    }

    /** Called by [finish] with the outcome of a completed drag. Set by the host activity. */
    var onDrop: ((DragSubject, DropResult) -> Unit)? = null

    /** Ends the drag and hands the result to [onDrop]. */
    fun finish() {
        end()?.let { (subject, result) -> onDrop?.invoke(subject, result) }
    }

    fun cancel() {
        subject = null
        edgeEnteredAt = null
    }

    /**
     * Returns -1 or +1 once the pointer has stayed within [edgePx] of the left or right edge for
     * [EDGE_HOVER_MS], then restarts the timer; 0 otherwise.
     */
    fun edgeHover(screenWidth: Float, edgePx: Float): Int {
        val direction = when {
            pointer.x <= edgePx -> -1
            pointer.x >= screenWidth - edgePx -> 1
            else -> 0
        }
        if (!isDragging || direction == 0) {
            edgeEnteredAt = null
            return 0
        }
        val t = now()
        val since = edgeEnteredAt ?: run { edgeEnteredAt = t; return 0 }
        if (t - since < EDGE_HOVER_MS) return 0
        edgeEnteredAt = t
        return direction
    }

    private fun Rect.containsInclusive(p: Offset) = p.x in left..right && p.y in top..bottom

    private fun cellIn(bounds: Rect, p: Offset, columns: Int, rows: Int): Cell {
        val x = floor((p.x - bounds.left) / (bounds.width / columns)).toInt().coerceIn(0, columns - 1)
        val y = floor((p.y - bounds.top) / (bounds.height / rows)).toInt().coerceIn(0, rows - 1)
        return Cell(x, y)
    }
}
