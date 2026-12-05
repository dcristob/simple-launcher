package io.github.simplelauncher.layout

/** Grid dimensions. Fixed defaults for now; user-configurable in milestone 6. */
data class LayoutConfig(val columns: Int = 5, val rows: Int = 6, val dockSlots: Int = 5)
