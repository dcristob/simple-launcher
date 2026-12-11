package io.github.simplelauncher.folder

/**
 * The open folder panel's top edge. With [atTop] (home-screen folders) it sits at [minTop], clear of
 * the folder icon; otherwise it is centered on the icon ([anchorCenterY]) and kept inside
 * [minTop]..[maxBottom]. A panel taller than that space starts at [minTop] (and scrolls).
 */
fun panelTop(anchorCenterY: Float, panelHeight: Float, minTop: Float, maxBottom: Float, atTop: Boolean = false): Float =
    if (atTop) minTop else (anchorCenterY - panelHeight / 2).coerceIn(minTop, maxOf(minTop, maxBottom - panelHeight))

/** The lowest the panel may reach: above the folder icon for a dock folder (Nova), else the screen bottom. */
fun panelBottomLimit(anchorTop: Float, screenBottom: Float, aboveAnchor: Boolean): Float =
    if (aboveAnchor) minOf(anchorTop, screenBottom) else screenBottom
