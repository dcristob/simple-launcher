package io.github.simplelauncher.drag

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import io.github.simplelauncher.layout.Cell
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.layout.DropTarget
import kotlin.math.abs
import kotlin.math.floor

/** Hover time at a screen edge before the pager flips a page. */
private const val EDGE_HOVER_MS = 600L

/** The middle part of a cell (this fraction of its width and of its height) where a drop makes a folder. */
const val MERGE_ZONE_FRACTION = 0.5f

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

    /**
     * The cell the dragged app would merge into (center of an occupied or empty cell), or null.
     * Icons read this rather than [pointer], so a moving finger only recomposes icons whose hover
     * state changes. (The zone map isn't snapshot state; the pointer changes on every move anyway.)
     */
    val hoverTarget: DropTarget? by derivedStateOf {
        (resolve() as? DropResult.OnCell)?.takeIf { it.center }?.target
    }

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
        zones.values.filterIsInstance<FolderZone>()
            .firstOrNull { it.bounds.containsInclusive(p) }
            ?.let { return DropResult.InFolder(it.folderId, rankIn(it, p)) }
        zones.values.filterIsInstance<GridZone>()
            .firstOrNull { it.page == currentPage && it.bounds.containsInclusive(p) }
            ?.let { return onCell(Container.DESKTOP, it.page, it.bounds, p, it.columns, it.rows) }
        zones.values.filterIsInstance<DockZone>()
            .firstOrNull { it.bounds.containsInclusive(p) }
            ?.let { return onCell(Container.DOCK, 0, it.bounds, p, it.slots, 1) }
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

    private fun onCell(container: Container, page: Int, bounds: Rect, p: Offset, columns: Int, rows: Int): DropResult.OnCell {
        val cell = cellIn(bounds, p, columns, rows)
        val w = bounds.width / columns
        val h = bounds.height / rows
        val cx = bounds.left + (cell.x + 0.5f) * w
        val cy = bounds.top + (cell.y + 0.5f) * h
        val center = abs(p.x - cx) <= w * MERGE_ZONE_FRACTION / 2 && abs(p.y - cy) <= h * MERGE_ZONE_FRACTION / 2
        return DropResult.OnCell(DropTarget(container, page, cell), center)
    }

    private fun rankIn(zone: FolderZone, p: Offset): Int {
        if (zone.count <= 0) return 0
        val rows = (zone.count + zone.columns - 1) / zone.columns
        val cell = cellIn(zone.grid, p, zone.columns, rows)
        return (cell.y * zone.columns + cell.x).coerceIn(0, zone.count - 1)
    }

    private fun cellIn(bounds: Rect, p: Offset, columns: Int, rows: Int): Cell {
        val x = floor((p.x - bounds.left) / (bounds.width / columns)).toInt().coerceIn(0, columns - 1)
        val y = floor((p.y - bounds.top) / (bounds.height / rows)).toInt().coerceIn(0, rows - 1)
        return Cell(x, y)
    }
}
