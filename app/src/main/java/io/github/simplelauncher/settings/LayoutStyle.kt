package io.github.simplelauncher.settings

/** Home grid size. Ranges in [MIN_COLUMNS]..[MAX_COLUMNS] and [MIN_ROWS]..[MAX_ROWS]. */
data class GridSize(val columns: Int = 5, val rows: Int = 6) {
    companion object {
        const val MIN_COLUMNS = 3
        const val MAX_COLUMNS = 8
        const val MIN_ROWS = 3
        const val MAX_ROWS = 10
    }
}

enum class DockBackground { NONE, RECTANGLE, ROUNDED, PILL }

/** The dock: slot count, background (colour is RGB, alpha ignored; null = black) and side padding. */
data class DockStyle(
    val slots: Int = 5,
    val background: DockBackground = DockBackground.NONE,
    val color: Long? = null,
    val opacity: Int = 30,
    val paddingDp: Int = 8,
) {
    companion object {
        const val MIN_SLOTS = 3
        const val MAX_SLOTS = 7
        const val MAX_PADDING = 32
    }
}

enum class DrawerLayout { GRID, LIST }
enum class SearchPosition { TOP, BOTTOM }
enum class DrawerRow { OFF, RECENT, FREQUENT }

/** The drawer: layout, columns (grid only), background (null colour = the theme's surface), search box, apps row. */
data class DrawerStyle(
    val layout: DrawerLayout = DrawerLayout.GRID,
    val columns: Int = 5,
    val color: Long? = null,
    val opacity: Int = 95,
    val search: SearchPosition = SearchPosition.TOP,
    val row: DrawerRow = DrawerRow.OFF,
) {
    companion object {
        const val MIN_COLUMNS = 3
        const val MAX_COLUMNS = 8
    }
}

enum class FolderPreview { GRID, STACKED }

/** Folders: how a folder without a custom icon is drawn, and the open panel's background (null = theme). */
data class FolderStyle(
    val preview: FolderPreview = FolderPreview.GRID,
    val color: Long? = null,
    val opacity: Int = 100,
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Status bar icon colour: [AUTO] follows what is behind them. */
enum class StatusIcons { AUTO, LIGHT, DARK }

data class GeneralSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val statusBar: Boolean = true,
    val statusIcons: StatusIcons = StatusIcons.AUTO,
    val lockLayout: Boolean = false,
    /** The page "Go to default page" goes to (0-based; clamped to the pages that exist). */
    val defaultPage: Int = 0,
    /** The home screen turns with the phone (when the system's auto-rotate is on); off keeps it portrait. */
    val rotateHome: Boolean = true,
)
