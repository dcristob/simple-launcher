package io.github.simplelauncher.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.simplelauncher.layout.LayoutConfig

/** The outline adaptive icons are cut to. [SYSTEM] keeps the device's own mask. */
enum class IconShape { SYSTEM, CIRCLE, SQUIRCLE, ROUNDED_SQUARE, SQUARE, TEARDROP }

/** Icon pack (a package name; null = system icons), shape for adaptive icons, and size in percent. */
data class IconSettings(
    val pack: String? = null,
    val shape: IconShape = IconShape.SYSTEM,
    val sizePercent: Int = 100,
) {
    companion object {
        const val MIN_SIZE = 50
        const val MAX_SIZE = 150
    }
}

/** Where a label is drawn; each area has its own style. */
enum class LabelArea { HOME, DOCK, DRAWER, FOLDER }

/** How an area's app labels look. [color] is ARGB; null means the area's default colour. */
data class LabelStyle(
    val show: Boolean,
    val sizeSp: Int = 12,
    val color: Long? = null,
    val shadow: Boolean,
    val maxLines: Int = 1,
) {
    companion object {
        const val MIN_SIZE = 8
        const val MAX_SIZE = 18

        /** The look before labels were configurable: shadowed labels over the wallpaper, none in the dock. */
        fun defaultFor(area: LabelArea): LabelStyle = when (area) {
            LabelArea.HOME -> LabelStyle(show = true, shadow = true)
            LabelArea.DOCK -> LabelStyle(show = false, shadow = true)
            LabelArea.DRAWER, LabelArea.FOLDER -> LabelStyle(show = true, shadow = false)
        }
    }
}

data class Appearance(
    val icons: IconSettings = IconSettings(),
    val labels: Map<LabelArea, LabelStyle> = LabelArea.entries.associateWith(LabelStyle::defaultFor),
    val grid: GridSize = GridSize(),
    val dock: DockStyle = DockStyle(),
    val drawer: DrawerStyle = DrawerStyle(),
    val folders: FolderStyle = FolderStyle(),
    val general: GeneralSettings = GeneralSettings(),
) {
    fun label(area: LabelArea): LabelStyle = labels[area] ?: LabelStyle.defaultFor(area)

    /** The home grid and dock size, as the layout uses them. */
    val layout: LayoutConfig get() = LayoutConfig(grid.columns, grid.rows, dock.slots)

    fun withLayout(columns: Int, rows: Int, dockSlots: Int): Appearance =
        copy(grid = GridSize(columns, rows), dock = dock.copy(slots = dockSlots))
}

/** Stored keys (never rename them). A default value is stored as no key at all. */
object AppearanceCodec {
    private val PACK = stringPreferencesKey("icons.pack")
    private val SHAPE = stringPreferencesKey("icons.shape")
    private val SIZE = intPreferencesKey("icons.size")

    private val COLUMNS = intPreferencesKey("grid.columns")
    private val ROWS = intPreferencesKey("grid.rows")
    private val DEFAULT_PAGE = intPreferencesKey("home.defaultPage")
    private val DOCK_SLOTS = intPreferencesKey("dock.slots")
    private val DOCK_BACKGROUND = stringPreferencesKey("dock.background")
    private val DOCK_COLOR = longPreferencesKey("dock.color")
    private val DOCK_OPACITY = intPreferencesKey("dock.opacity")
    private val DOCK_PADDING = intPreferencesKey("dock.padding")
    private val DRAWER_LAYOUT = stringPreferencesKey("drawer.layout")
    private val DRAWER_COLUMNS = intPreferencesKey("drawer.columns")
    private val DRAWER_COLOR = longPreferencesKey("drawer.color")
    private val DRAWER_OPACITY = intPreferencesKey("drawer.opacity")
    private val DRAWER_SEARCH = stringPreferencesKey("drawer.search")
    private val DRAWER_ROW = stringPreferencesKey("drawer.row")
    private val FOLDER_PREVIEW = stringPreferencesKey("folders.preview")
    private val FOLDER_COLOR = longPreferencesKey("folders.color")
    private val FOLDER_OPACITY = intPreferencesKey("folders.opacity")
    private val THEME = stringPreferencesKey("general.theme")
    private val DYNAMIC = booleanPreferencesKey("general.dynamicColor")
    private val STATUS_BAR = booleanPreferencesKey("general.statusBar")
    private val STATUS_ICONS = stringPreferencesKey("general.statusIcons")
    private val LOCK = booleanPreferencesKey("general.lockLayout")
    private val ROTATE = booleanPreferencesKey("general.rotateHome")

    private fun show(a: LabelArea) = booleanPreferencesKey("labels.${a.name}.show")
    private fun size(a: LabelArea) = intPreferencesKey("labels.${a.name}.size")
    private fun color(a: LabelArea) = longPreferencesKey("labels.${a.name}.color")
    private fun shadow(a: LabelArea) = booleanPreferencesKey("labels.${a.name}.shadow")
    private fun lines(a: LabelArea) = intPreferencesKey("labels.${a.name}.lines")

    fun read(prefs: Preferences): Appearance {
        val d = IconSettings()
        val icons = IconSettings(
            pack = prefs[PACK]?.takeIf { it.isNotBlank() },
            shape = prefs[SHAPE]?.let { s -> IconShape.entries.firstOrNull { it.name == s } } ?: d.shape,
            sizePercent = (prefs[SIZE] ?: d.sizePercent).coerceIn(IconSettings.MIN_SIZE, IconSettings.MAX_SIZE),
        )
        val labels = LabelArea.entries.associateWith { a ->
            val def = LabelStyle.defaultFor(a)
            LabelStyle(
                show = prefs[show(a)] ?: def.show,
                sizeSp = (prefs[size(a)] ?: def.sizeSp).coerceIn(LabelStyle.MIN_SIZE, LabelStyle.MAX_SIZE),
                color = prefs[color(a)] ?: def.color,
                shadow = prefs[shadow(a)] ?: def.shadow,
                maxLines = (prefs[lines(a)] ?: def.maxLines).coerceIn(1, 2),
            )
        }
        val g = GridSize()
        val grid = GridSize(
            columns = (prefs[COLUMNS] ?: g.columns).coerceIn(GridSize.MIN_COLUMNS, GridSize.MAX_COLUMNS),
            rows = (prefs[ROWS] ?: g.rows).coerceIn(GridSize.MIN_ROWS, GridSize.MAX_ROWS),
        )
        val dd = DockStyle()
        val dock = DockStyle(
            slots = (prefs[DOCK_SLOTS] ?: dd.slots).coerceIn(DockStyle.MIN_SLOTS, DockStyle.MAX_SLOTS),
            background = prefs.enum(DOCK_BACKGROUND, dd.background),
            color = prefs[DOCK_COLOR] ?: dd.color,
            opacity = (prefs[DOCK_OPACITY] ?: dd.opacity).coerceIn(0, 100),
            paddingDp = (prefs[DOCK_PADDING] ?: dd.paddingDp).coerceIn(0, DockStyle.MAX_PADDING),
        )
        val dr = DrawerStyle()
        val drawer = DrawerStyle(
            layout = prefs.enum(DRAWER_LAYOUT, dr.layout),
            columns = (prefs[DRAWER_COLUMNS] ?: dr.columns).coerceIn(DrawerStyle.MIN_COLUMNS, DrawerStyle.MAX_COLUMNS),
            color = prefs[DRAWER_COLOR] ?: dr.color,
            opacity = (prefs[DRAWER_OPACITY] ?: dr.opacity).coerceIn(0, 100),
            search = prefs.enum(DRAWER_SEARCH, dr.search),
            row = prefs.enum(DRAWER_ROW, dr.row),
        )
        val fd = FolderStyle()
        val folders = FolderStyle(
            preview = prefs.enum(FOLDER_PREVIEW, fd.preview),
            color = prefs[FOLDER_COLOR] ?: fd.color,
            opacity = (prefs[FOLDER_OPACITY] ?: fd.opacity).coerceIn(0, 100),
        )
        val gd = GeneralSettings()
        val general = GeneralSettings(
            theme = prefs.enum(THEME, gd.theme),
            dynamicColor = prefs[DYNAMIC] ?: gd.dynamicColor,
            statusBar = prefs[STATUS_BAR] ?: gd.statusBar,
            statusIcons = prefs.enum(STATUS_ICONS, gd.statusIcons),
            lockLayout = prefs[LOCK] ?: gd.lockLayout,
            defaultPage = (prefs[DEFAULT_PAGE] ?: gd.defaultPage).coerceAtLeast(0),
            rotateHome = prefs[ROTATE] ?: gd.rotateHome,
        )
        return Appearance(icons, labels, grid, dock, drawer, folders, general)
    }

    /** Writes every setting of [a]; a default value removes its key. */
    fun write(prefs: MutablePreferences, a: Appearance) {
        writeIcons(prefs, a.icons)
        LabelArea.entries.forEach { writeLabel(prefs, it, a.label(it)) }
        val g = GridSize()
        prefs.put(COLUMNS, a.grid.columns, g.columns)
        prefs.put(ROWS, a.grid.rows, g.rows)
        val dd = DockStyle()
        prefs.put(DOCK_SLOTS, a.dock.slots, dd.slots)
        prefs.put(DOCK_BACKGROUND, a.dock.background.name, dd.background.name)
        prefs.put(DOCK_COLOR, a.dock.color, dd.color)
        prefs.put(DOCK_OPACITY, a.dock.opacity, dd.opacity)
        prefs.put(DOCK_PADDING, a.dock.paddingDp, dd.paddingDp)
        val dr = DrawerStyle()
        prefs.put(DRAWER_LAYOUT, a.drawer.layout.name, dr.layout.name)
        prefs.put(DRAWER_COLUMNS, a.drawer.columns, dr.columns)
        prefs.put(DRAWER_COLOR, a.drawer.color, dr.color)
        prefs.put(DRAWER_OPACITY, a.drawer.opacity, dr.opacity)
        prefs.put(DRAWER_SEARCH, a.drawer.search.name, dr.search.name)
        prefs.put(DRAWER_ROW, a.drawer.row.name, dr.row.name)
        val fd = FolderStyle()
        prefs.put(FOLDER_PREVIEW, a.folders.preview.name, fd.preview.name)
        prefs.put(FOLDER_COLOR, a.folders.color, fd.color)
        prefs.put(FOLDER_OPACITY, a.folders.opacity, fd.opacity)
        val gd = GeneralSettings()
        prefs.put(THEME, a.general.theme.name, gd.theme.name)
        prefs.put(DYNAMIC, a.general.dynamicColor, gd.dynamicColor)
        prefs.put(STATUS_BAR, a.general.statusBar, gd.statusBar)
        prefs.put(STATUS_ICONS, a.general.statusIcons.name, gd.statusIcons.name)
        prefs.put(LOCK, a.general.lockLayout, gd.lockLayout)
        prefs.put(DEFAULT_PAGE, a.general.defaultPage, gd.defaultPage)
        prefs.put(ROTATE, a.general.rotateHome, gd.rotateHome)
    }

    private inline fun <reified E : Enum<E>> Preferences.enum(key: Preferences.Key<String>, default: E): E =
        this[key]?.let { s -> enumValues<E>().firstOrNull { it.name == s } } ?: default

    fun writeIcons(prefs: MutablePreferences, icons: IconSettings) {
        val d = IconSettings()
        prefs.put(PACK, icons.pack, d.pack)
        prefs.put(SHAPE, icons.shape.name, d.shape.name)
        prefs.put(SIZE, icons.sizePercent, d.sizePercent)
    }

    fun writeLabel(prefs: MutablePreferences, area: LabelArea, style: LabelStyle) {
        val d = LabelStyle.defaultFor(area)
        prefs.put(show(area), style.show, d.show)
        prefs.put(size(area), style.sizeSp, d.sizeSp)
        prefs.put(color(area), style.color, d.color)
        prefs.put(shadow(area), style.shadow, d.shadow)
        prefs.put(lines(area), style.maxLines, d.maxLines)
    }

    private fun <T> MutablePreferences.put(key: Preferences.Key<T>, value: T?, default: T?) {
        if (value == null || value == default) remove(key) else set(key, value)
    }
}
