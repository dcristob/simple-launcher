package io.github.simplelauncher.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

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
) {
    fun label(area: LabelArea): LabelStyle = labels[area] ?: LabelStyle.defaultFor(area)
}

/** Stored keys (never rename them). A default value is stored as no key at all. */
object AppearanceCodec {
    private val PACK = stringPreferencesKey("icons.pack")
    private val SHAPE = stringPreferencesKey("icons.shape")
    private val SIZE = intPreferencesKey("icons.size")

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
        return Appearance(icons, labels)
    }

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
