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
}
