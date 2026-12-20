package io.github.simplelauncher.settings

import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceCodecTest {

    @Test fun defaultsMatchM5() {
        val a = AppearanceCodec.read(mutablePreferencesOf())
        assertEquals(Appearance(), a)
        assertEquals(IconSettings(null, IconShape.SYSTEM, 100), a.icons)
        assertEquals(false, a.label(LabelArea.DOCK).show)
        assertEquals(true, a.label(LabelArea.DOCK).shadow)
        assertEquals(LabelStyle(true, 12, null, true, 1), a.label(LabelArea.HOME))
        assertEquals(LabelStyle(true, 12, null, false, 1), a.label(LabelArea.DRAWER))
        assertEquals(LabelStyle(true, 12, null, false, 1), a.label(LabelArea.FOLDER))
    }

    @Test fun roundTrip() {
        val prefs = mutablePreferencesOf()
        val icons = IconSettings("com.pack", IconShape.CIRCLE, 120)
        val drawer = LabelStyle(false, 14, 0xFF112233, true, 2)
        AppearanceCodec.writeIcons(prefs, icons)
        AppearanceCodec.writeLabel(prefs, LabelArea.DRAWER, drawer)
        val a = AppearanceCodec.read(prefs)
        assertEquals(icons, a.icons)
        assertEquals(drawer, a.label(LabelArea.DRAWER))
        assertEquals(LabelStyle.defaultFor(LabelArea.HOME), a.label(LabelArea.HOME))
    }

    @Test fun unknownShapeIsDefault() {
        val prefs = mutablePreferencesOf(stringPreferencesKey("icons.shape") to "BLOB")
        assertEquals(IconShape.SYSTEM, AppearanceCodec.read(prefs).icons.shape)
    }

    @Test fun outOfRangeClamped() {
        fun read(vararg pairs: Pair<String, Int>) =
            AppearanceCodec.read(mutablePreferencesOf(*pairs.map { intPreferencesKey(it.first) to it.second }.toTypedArray()))
        assertEquals(150, read("icons.size" to 400).icons.sizePercent)
        assertEquals(50, read("icons.size" to 10).icons.sizePercent)
        assertEquals(18, read("labels.HOME.size" to 99).label(LabelArea.HOME).sizeSp)
        assertEquals(2, read("labels.HOME.lines" to 5).label(LabelArea.HOME).maxLines)
        assertEquals(1, read("labels.HOME.lines" to 0).label(LabelArea.HOME).maxLines)
    }

    @Test fun defaultValueRemovesKey() {
        val prefs = mutablePreferencesOf()
        AppearanceCodec.writeIcons(prefs, IconSettings("p", IconShape.SQUARE, 80))
        AppearanceCodec.writeLabel(prefs, LabelArea.HOME, LabelStyle(false, 9, 1L, false, 2))
        AppearanceCodec.writeIcons(prefs, IconSettings())
        AppearanceCodec.writeLabel(prefs, LabelArea.HOME, LabelStyle.defaultFor(LabelArea.HOME))
        assertTrue(prefs.asMap().toString(), prefs.asMap().isEmpty())
    }

    @Test fun defaultsMatch6a() {
        val a = AppearanceCodec.read(mutablePreferencesOf())
        assertEquals(Appearance(), a)
        assertEquals(io.github.simplelauncher.layout.LayoutConfig(5, 6, 5), a.layout)
        assertEquals(DockStyle(5, DockBackground.NONE, null, 30, 8), a.dock)
        assertEquals(95, a.drawer.opacity)
        assertEquals(DrawerRow.OFF, a.drawer.row)
        assertEquals(FolderPreview.GRID, a.folders.preview)
        assertTrue(a.general.dynamicColor)
        assertEquals(GeneralSettings(), a.general)
    }

    @Test fun layoutRoundTrip() {
        val prefs = mutablePreferencesOf()
        val want = Appearance().withLayout(4, 5, 4)
        AppearanceCodec.write(prefs, want)
        assertEquals(want, AppearanceCodec.read(prefs))
        assertEquals(4, prefs[intPreferencesKey("grid.columns")])
        assertEquals(5, prefs[intPreferencesKey("grid.rows")])
        assertEquals(4, prefs[intPreferencesKey("dock.slots")])
    }

    @Test fun styleRoundTrip() {
        val prefs = mutablePreferencesOf()
        val want = Appearance(
            dock = DockStyle(5, DockBackground.PILL, 0xFF112233, 60, 16),
            drawer = DrawerStyle(DrawerLayout.LIST, 4, 0xFF000000, 80, SearchPosition.BOTTOM, DrawerRow.FREQUENT),
            folders = FolderStyle(FolderPreview.STACKED, 0xFF00FF00, 70),
            general = GeneralSettings(ThemeMode.DARK, false, false, StatusIcons.LIGHT, true, 2, rotateHome = false),
        )
        AppearanceCodec.write(prefs, want)
        assertEquals(want, AppearanceCodec.read(prefs))
    }

    @Test fun layoutOutOfRangeClamped() {
        val prefs = mutablePreferencesOf(
            intPreferencesKey("grid.columns") to 20,
            intPreferencesKey("grid.rows") to 1,
            intPreferencesKey("dock.slots") to 9,
            intPreferencesKey("drawer.opacity") to -5,
            intPreferencesKey("dock.padding") to 99,
            intPreferencesKey("home.defaultPage") to -3,
        )
        val a = AppearanceCodec.read(prefs)
        assertEquals(io.github.simplelauncher.layout.LayoutConfig(8, 3, 7), a.layout)
        assertEquals(7, a.dock.slots)
        assertEquals(0, a.drawer.opacity)
        assertEquals(32, a.dock.paddingDp)
        assertEquals(0, a.general.defaultPage)
    }

    @Test fun unknownEnumReadsDefault() {
        val prefs = mutablePreferencesOf(
            stringPreferencesKey("dock.background") to "HEXAGON",
            stringPreferencesKey("drawer.row") to "X",
        )
        val a = AppearanceCodec.read(prefs)
        assertEquals(DockBackground.NONE, a.dock.background)
        assertEquals(DrawerRow.OFF, a.drawer.row)
    }

    @Test fun defaultRemovesKey() {
        val prefs = mutablePreferencesOf()
        AppearanceCodec.write(prefs, Appearance(drawer = DrawerStyle(columns = 4, row = DrawerRow.RECENT)))
        AppearanceCodec.write(prefs, Appearance())
        assertTrue(prefs.asMap().keys.none { it.name.startsWith("drawer.") })
        assertTrue(prefs.asMap().isEmpty())
    }
}
