package io.github.simplelauncher.folder

/**
 * The open folder panel's top edge, centered on the folder icon ([anchorCenterY]) and kept inside
 * [minTop]..[maxBottom]. A panel taller than that space starts at [minTop] (and scrolls).
 */
fun panelTop(anchorCenterY: Float, panelHeight: Float, minTop: Float, maxBottom: Float): Float =
    (anchorCenterY - panelHeight / 2).coerceIn(minTop, maxOf(minTop, maxBottom - panelHeight))

/**
 * A home-screen folder's panel top: just above its icon ([anchorTop]) when it fits below [minTop],
 * else just below it ([anchorBottom]) when it fits above [maxBottom]; [margin] separates the two.
 * A panel that fits on neither side falls back to [panelTop] and covers the icon.
 */
fun panelTopBesideAnchor(
    anchorTop: Float,
    anchorBottom: Float,
    panelHeight: Float,
    minTop: Float,
    maxBottom: Float,
    margin: Float,
): Float {
    val above = anchorTop - margin - panelHeight
    if (above >= minTop) return above
    val below = anchorBottom + margin
    if (below + panelHeight <= maxBottom) return below
    return panelTop((anchorTop + anchorBottom) / 2, panelHeight, minTop, maxBottom)
}

/** The lowest the panel may reach: above the folder icon for a dock folder (Nova), else the screen bottom. */
fun panelBottomLimit(anchorTop: Float, screenBottom: Float, aboveAnchor: Boolean): Float =
    if (aboveAnchor) minOf(anchorTop, screenBottom) else screenBottom
