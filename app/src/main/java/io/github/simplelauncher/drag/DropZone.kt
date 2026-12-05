package io.github.simplelauncher.drag

import androidx.compose.ui.geometry.Rect
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.layout.DropTarget

/** FOLDER: an app dragged out of an open folder; its itemId is that folder entry's row id. */
enum class DragSource { HOME, DOCK, DRAWER, FOLDER }

/** What is being dragged. [itemId] is null for an app dragged out of the drawer. */
data class DragSubject(val content: ItemContent, val itemId: Long?, val source: DragSource)

/** A screen area that accepts drops, in window coordinates. */
sealed interface DropZone {
    val bounds: Rect
}

data class GridZone(override val bounds: Rect, val page: Int, val columns: Int, val rows: Int) : DropZone
data class DockZone(override val bounds: Rect, val slots: Int) : DropZone
data class RemoveZone(override val bounds: Rect) : DropZone

sealed interface DropResult {
    data class OnCell(val target: DropTarget) : DropResult
    data object Remove : DropResult
    data object Nothing : DropResult
}
