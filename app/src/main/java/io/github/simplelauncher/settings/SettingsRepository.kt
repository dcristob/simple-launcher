package io.github.simplelauncher.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import io.github.simplelauncher.gestures.ActionCodec
import io.github.simplelauncher.gestures.Gesture
import io.github.simplelauncher.gestures.GestureBindings
import io.github.simplelauncher.gestures.LauncherAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import java.io.File
import java.io.IOException

/** The launcher's settings (the layout lives in Room). One instance per process, from AppContainer. */
class SettingsRepository(private val store: DataStore<Preferences>) {

    /**
     * Every stored value. A read error gives the defaults once, then the file is read again a little
     * later: the flow never ends, so screens keep following later changes.
     */
    private val prefs: Flow<Preferences> = store.data.retryWhen { e, attempt ->
        if (e !is IOException) return@retryWhen false
        if (attempt == 0L) emit(emptyPreferences())
        delay(RETRY_MS)
        true
    }

    /** Gesture bindings; an unreadable file or value gives the defaults. */
    val gestures: Flow<GestureBindings> =
        prefs.map { p -> GestureBindings.fromTokens(Gesture.entries.associateWith { p[keyFor(it)] }) }.distinctUntilChanged()

    /** Icon and label settings; unreadable values give the defaults. */
    val appearance: Flow<Appearance> = prefs.map(AppearanceCodec::read).distinctUntilChanged()

    /** Search bar and engine settings; unreadable values give the defaults. */
    val search: Flow<SearchSettings> = prefs.map(SearchCodec::read).distinctUntilChanged()

    /**
     * The settings as actually stored: nothing is emitted for a failed read (it is retried), never
     * the defaults in its place. The layout reads its grid from here, because fitting items to a
     * default grid that isn't the user's would move them for good.
     */
    val storedAppearance: Flow<Appearance> = store.data
        .retryWhen { e, _ ->
            if (e !is IOException) return@retryWhen false
            delay(RETRY_MS)
            true
        }
        .map(AppearanceCodec::read)
        .distinctUntilChanged()

    /** False if the settings file couldn't be written. */
    suspend fun setGesture(gesture: Gesture, action: LauncherAction): Boolean =
        write { it[keyFor(gesture)] = ActionCodec.encode(action) }

    suspend fun setIcons(icons: IconSettings): Boolean = update { it.copy(icons = icons) }

    suspend fun setLabelStyle(area: LabelArea, style: LabelStyle): Boolean =
        update { it.copy(labels = it.labels + (area to style)) }

    /**
     * Changes the appearance settings from their stored value, read and written in one edit, so two
     * quick changes never overwrite each other. False if the settings file couldn't be written.
     */
    suspend fun update(change: (Appearance) -> Appearance): Boolean =
        write { prefs -> AppearanceCodec.write(prefs, change(AppearanceCodec.read(prefs))) }

    /** Like [update], for the search settings. */
    suspend fun updateSearch(change: (SearchSettings) -> SearchSettings): Boolean =
        write { prefs -> SearchCodec.write(prefs, change(SearchCodec.read(prefs))) }

    private suspend fun write(change: (MutablePreferences) -> Unit): Boolean = try {
        store.edit(change)
        true
    } catch (_: IOException) {
        false
    }

    private fun keyFor(gesture: Gesture) = SettingsCodec.gestureKey(gesture)

    /** Every stored value, by key name (for a backup). Throws [IOException] if the file can't be read. */
    suspend fun storedValues(): Map<String, Any> = with(SettingsCodec) { store.data.first().values() }

    /** Replaces every stored value with [values], in one edit. False if the file couldn't be written. */
    suspend fun replaceAll(values: Map<String, Any>): Boolean = write { prefs ->
        prefs.clear()
        with(SettingsCodec) { values.forEach { (k, v) -> prefs.putValue(k, v) } }
    }

    private companion object {
        const val RETRY_MS = 1_000L
    }
}

/** A Preferences DataStore that starts over (defaults) if its file is corrupt. */
fun settingsDataStore(scope: CoroutineScope, file: () -> File): DataStore<Preferences> =
    PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        scope = scope,
        produceFile = file,
    )
