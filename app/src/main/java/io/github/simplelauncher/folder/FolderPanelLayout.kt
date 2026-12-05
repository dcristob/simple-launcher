package io.github.simplelauncher.folder

/**
 * The open folder panel's top edge: centered on the folder icon ([anchorCenterY]) and kept inside
 * [minTop]..[maxBottom]. A panel taller than that space starts at [minTop] (and scrolls).
 */
fun panelTop(anchorCenterY: Float, panelHeight: Float, minTop: Float, maxBottom: Float): Float =
    (anchorCenterY - panelHeight / 2).coerceIn(minTop, maxOf(minTop, maxBottom - panelHeight))

/** The lowest the panel may reach: above the folder icon for a dock folder (Nova), else the screen bottom. */
fun panelBottomLimit(anchorTop: Float, screenBottom: Float, aboveAnchor: Boolean): Float =
    if (aboveAnchor) minOf(anchorTop, screenBottom) else screenBottom
