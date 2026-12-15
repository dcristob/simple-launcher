package io.github.simplelauncher.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.simplelauncher.backup.BackupJson
import io.github.simplelauncher.search.EngineKind
import io.github.simplelauncher.search.SearchEngine
import io.github.simplelauncher.search.SearchEngines
import io.github.simplelauncher.search.problem

/** Where the home search bar sits relative to the dock; [OFF] hides it. */
enum class SearchBarPosition { OFF, BELOW_DOCK, ABOVE_DOCK }

data class SearchSettings(
    val bar: SearchBarPosition = SearchBarPosition.OFF,
    val contacts: Boolean = false,
    val engines: List<SearchEngine> = SearchEngines.DEFAULTS,
)

/** Stored keys (never rename them). A default value is stored as no key at all. */
object SearchCodec {
    private val BAR = stringPreferencesKey("search.bar")
    private val CONTACTS = booleanPreferencesKey("search.contacts")
    private val COUNT = intPreferencesKey("search.engines.count")
    private const val ENGINE_PREFIX = "search.engine"

    private fun name(i: Int) = stringPreferencesKey("search.engine.$i.name")
    private fun kind(i: Int) = stringPreferencesKey("search.engine.$i.kind")
    private fun template(i: Int) = stringPreferencesKey("search.engine.$i.template")
    private fun pkg(i: Int) = stringPreferencesKey("search.engine.$i.package")

    fun read(prefs: Preferences): SearchSettings {
        val d = SearchSettings()
        val bar = prefs[BAR]?.let { s -> SearchBarPosition.entries.firstOrNull { it.name == s } } ?: d.bar
        val engines = prefs[COUNT]?.let { count ->
            (0 until count.coerceIn(0, SearchEngines.MAX_ENGINES)).mapNotNull { readEngine(prefs, it) }
        } ?: d.engines
        return SearchSettings(bar, prefs[CONTACTS] ?: d.contacts, engines.take(SearchEngines.MAX_ENGINES))
    }

    private fun readEngine(prefs: Preferences, i: Int): SearchEngine? {
        val kind = prefs[kind(i)]?.let { s -> EngineKind.entries.firstOrNull { it.name == s } } ?: return null
        val engine = SearchEngine(prefs[name(i)]?.trim() ?: return null, kind, prefs[template(i)], prefs[pkg(i)])
        val tooLong = listOfNotNull(engine.name, engine.template, engine.packageName).any { it.length > BackupJson.MAX_STRING }
        return engine.takeIf { !tooLong && it.problem() == null }
    }

    /** Writes every search setting of [s]; a default value removes its key. */
    fun write(prefs: MutablePreferences, s: SearchSettings) {
        val d = SearchSettings()
        prefs.put(BAR, s.bar.name, d.bar.name)
        prefs.put(CONTACTS, s.contacts, d.contacts)
        prefs.asMap().keys.filter { it.name.startsWith(ENGINE_PREFIX) }.forEach { prefs.remove(it) }
        if (s.engines == d.engines) return
        val engines = s.engines.take(SearchEngines.MAX_ENGINES)
        prefs[COUNT] = engines.size
        engines.forEachIndexed { i, e ->
            prefs[name(i)] = e.name.trim()
            prefs[kind(i)] = e.kind.name
            prefs.put(template(i), e.template, null)
            prefs.put(pkg(i), e.packageName, null)
        }
    }

    private fun <T> MutablePreferences.put(key: Preferences.Key<T>, value: T?, default: T?) {
        if (value == null || value == default) remove(key) else set(key, value)
    }
}
