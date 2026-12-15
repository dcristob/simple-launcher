package io.github.simplelauncher.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.simplelauncher.backup.BackupError
import io.github.simplelauncher.backup.BackupException
import io.github.simplelauncher.gestures.ActionCodec
import io.github.simplelauncher.gestures.Gesture
import io.github.simplelauncher.gestures.GestureBindings

/** The whole settings file as plain values (key name → Int, Long, Boolean or String), for backups. */
object SettingsCodec {

    fun gestureKey(g: Gesture): Preferences.Key<String> = stringPreferencesKey("gesture.${g.name}")

    /** Puts [value] under [name] with the DataStore type matching its Kotlin type; other types are ignored. */
    fun MutablePreferences.putValue(name: String, value: Any) {
        when (value) {
            is Int -> set(intPreferencesKey(name), value)
            is Long -> set(longPreferencesKey(name), value)
            is Boolean -> set(booleanPreferencesKey(name), value)
            is String -> set(stringPreferencesKey(name), value)
        }
    }

    fun Preferences.values(): Map<String, Any> = asMap().mapKeys { it.key.name }

    /**
     * [values] as the codecs would store them: unknown keys dropped, numbers clamped, defaults removed.
     * A value of the wrong type for its key throws [BackupException] (DAMAGED) here, instead of the
     * launcher failing on every later read of the file.
     */
    fun canonical(values: Map<String, Any>): Map<String, Any> {
        val input = mutablePreferencesOf().apply { values.forEach { (k, v) -> putValue(k, v) } }
        val out = mutablePreferencesOf()
        try {
            AppearanceCodec.write(out, AppearanceCodec.read(input))
            SearchCodec.write(out, SearchCodec.read(input))
            val tokens = Gesture.entries.associateWith { g ->
                when (val t = input.asMap()[gestureKey(g)]) {
                    null -> null
                    is String -> t
                    else -> throw ClassCastException("gesture ${g.name}")
                }
            }
            GestureBindings.fromTokens(tokens).overrides.forEach { (g, action) ->
                if (action != g.default) out[gestureKey(g)] = ActionCodec.encode(action)
            }
        } catch (e: ClassCastException) {
            throw BackupException(BackupError.DAMAGED, e)
        }
        return out.values()
    }
}
