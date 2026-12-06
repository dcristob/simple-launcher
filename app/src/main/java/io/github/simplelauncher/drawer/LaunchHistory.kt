package io.github.simplelauncher.drawer

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.settings.DrawerRow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

/** How often and how recently an app was launched from the launcher. */
data class Launch(val key: AppKey, val count: Int, val last: Long)

/** Pure rules for the drawer's recent/frequent row. */
object LaunchHistory {
    const val MAX_ENTRIES = 50

    /** [key] launched at [now]; keeps the [MAX_ENTRIES] most recently launched apps. */
    fun record(list: List<Launch>, key: AppKey, now: Long): List<Launch> {
        val old = list.firstOrNull { it.key == key }
        val updated = Launch(key, (old?.count ?: 0) + 1, now)
        return (list.filterNot { it.key == key } + updated).sortedByDescending { it.last }.take(MAX_ENTRIES)
    }

    fun ranked(list: List<Launch>, row: DrawerRow): List<AppKey> = when (row) {
        DrawerRow.OFF -> emptyList()
        DrawerRow.RECENT -> list.sortedByDescending { it.last }.map { it.key }
        DrawerRow.FREQUENT -> list.sortedWith(compareByDescending<Launch> { it.count }.thenByDescending { it.last }).map { it.key }
    }

    /** One line per app: `flatKey \t count \t lastMillis`. */
    fun encode(list: List<Launch>): String = list.joinToString("\n") { "${it.key.flatten()}\t${it.count}\t${it.last}" }

    /** Lines that don't parse are skipped. */
    fun decode(text: String): List<Launch> = text.lineSequence().mapNotNull { line ->
        val parts = line.split('\t')
        if (parts.size != 3) return@mapNotNull null
        val key = AppKey.unflatten(parts[0]) ?: return@mapNotNull null
        val count = parts[1].toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
        val last = parts[2].toLongOrNull() ?: return@mapNotNull null
        Launch(key, count, last)
    }.toList()
}

/** Launch history in its own small DataStore file (local usage, not a setting). */
class LaunchHistoryRepository(private val store: DataStore<Preferences>, private val now: () -> Long = System::currentTimeMillis) {
    private val key = stringPreferencesKey("launches")

    /** A read error gives an empty history once, then the file is read again: the flow never ends. */
    val launches: Flow<List<Launch>> = store.data
        .retryWhen { e, attempt ->
            if (e !is IOException) return@retryWhen false
            if (attempt == 0L) emit(emptyPreferences())
            delay(RETRY_MS)
            true
        }
        .map { LaunchHistory.decode(it[key].orEmpty()) }

    suspend fun record(app: AppKey) {
        runCatching {
            store.edit { it[key] = LaunchHistory.encode(LaunchHistory.record(LaunchHistory.decode(it[key].orEmpty()), app, now())) }
        }
    }

    /** Forgets every launch. */
    suspend fun clear() {
        runCatching { store.edit { it.remove(key) } }
    }

    /** Clears the history whenever [rows] turns the drawer row off, so turning it on starts empty. */
    suspend fun clearWhenOff(rows: Flow<DrawerRow>) {
        rows.distinctUntilChanged().collect { if (it == DrawerRow.OFF) clear() }
    }

    private companion object {
        const val RETRY_MS = 1_000L
    }
}
