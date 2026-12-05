package io.github.simplelauncher.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.simplelauncher.gestures.ActionCodec
import io.github.simplelauncher.gestures.Gesture
import io.github.simplelauncher.gestures.GestureBindings
import io.github.simplelauncher.gestures.LauncherAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.File
import java.io.IOException

/** The launcher's settings (the layout lives in Room). One instance per process, from AppContainer. */
class SettingsRepository(private val store: DataStore<Preferences>) {

    /** Gesture bindings; an unreadable file or value gives the defaults. */
    val gestures: Flow<GestureBindings> = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs -> GestureBindings.fromTokens(Gesture.entries.associateWith { prefs[keyFor(it)] }) }

    suspend fun setGesture(gesture: Gesture, action: LauncherAction) {
        store.edit { it[keyFor(gesture)] = ActionCodec.encode(action) }
    }

    private fun keyFor(gesture: Gesture) = stringPreferencesKey("gesture.${gesture.name}")
}

/** A Preferences DataStore that starts over (defaults) if its file is corrupt. */
fun settingsDataStore(scope: CoroutineScope, file: () -> File): DataStore<Preferences> =
    PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        scope = scope,
        produceFile = file,
    )
