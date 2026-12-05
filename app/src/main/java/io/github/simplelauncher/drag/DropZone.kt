package io.github.simplelauncher.drag

import androidx.compose.ui.geometry.Rect
import io.github.simplelauncher.layout.Cell
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.layout.Span
import io.github.simplelauncher.layout.DropTarget

/**
 * FOLDER: an app dragged out of an open folder; its itemId is that folder entry's row id.
 * PICKER: a new widget dragged out of the widget picker.
 */
enum class DragSource { HOME, DOCK, DRAWER, FOLDER, PICKER }

/**
 * What is being dragged. [itemId] is null for an app dragged out of the drawer or a widget out of
 * the picker. [span] is its size in cells, and [grab] the cell within it that the finger holds.
 */
data class DragSubject(
    val content: ItemContent,
    val itemId: Long?,
    val source: DragSource,
    val span: Span = Span(1, 1),
    val grab: Cell = Cell(0, 0),
) {
    /** Widgets (any size) and anything bigger than a cell: placed by area, never merged, never docked. */
    val isArea: Boolean get() = content is ItemContent.Widget || span != Span(1, 1)
}

/** A screen area that accepts drops, in window coordinates. */
sealed interface DropZone {
    val bounds: Rect
}

data class GridZone(override val bounds: Rect, val page: Int, val columns: Int, val rows: Int) : DropZone
data class DockZone(override val bounds: Rect, val slots: Int) : DropZone
data class RemoveZone(override val bounds: Rect) : DropZone

/**
 * An open folder. [bounds] is the whole panel; [grid] is the full app grid (it may extend past
 * [bounds] when the folder is scrolled). [count] is the number of apps shown.
 */
data class FolderZone(
    override val bounds: Rect,
    val grid: Rect,
    val folderId: Long,
    val columns: Int,
    val count: Int,
) : DropZone

sealed interface DropResult {
    /** [center]: the finger is over the middle of the cell, which makes or joins a folder. */
    data class OnCell(val target: DropTarget, val center: Boolean = false) : DropResult

    /** Over an open folder: the dragged app would go to position [rank]. */
    data class InFolder(val folderId: Long, val rank: Int) : DropResult
    data object Remove : DropResult
    data object Nothing : DropResult
}
