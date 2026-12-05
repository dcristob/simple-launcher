package io.github.simplelauncher.widget

import io.github.simplelauncher.layout.Span

/**
 * What the launcher needs to know about a widget provider, read from its `AppWidgetProviderInfo`.
 * Sizes are in dp; 0 means "not given". [needsConfigure] already accounts for the "configuration
 * optional" feature, and [showInPicker] for the home-screen category and the "hide from picker" flag.
 */
data class WidgetSpec(
    val provider: WidgetProvider,
    val label: String,
    val minWidthDp: Int,
    val minHeightDp: Int,
    val minResizeWidthDp: Int = 0,
    val minResizeHeightDp: Int = 0,
    val maxResizeWidthDp: Int = 0,
    val maxResizeHeightDp: Int = 0,
    val targetCellWidth: Int = 0,
    val targetCellHeight: Int = 0,
    val resizeHorizontal: Boolean = false,
    val resizeVertical: Boolean = false,
    val needsConfigure: Boolean = false,
    val showInPicker: Boolean = true,
)

/** One home-grid cell, in dp. */
data class CellSize(val widthDp: Float, val heightDp: Float)

/** A widget's size in cells: where it starts, and how far it may be resized. */
data class WidgetSpans(val default: Span, val min: Span, val max: Span)
