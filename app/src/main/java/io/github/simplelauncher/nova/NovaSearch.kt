package io.github.simplelauncher.nova

import androidx.datastore.preferences.core.mutablePreferencesOf
import io.github.simplelauncher.backup.SettingValue
import io.github.simplelauncher.search.SearchEngine
import io.github.simplelauncher.search.SearchEngines
import io.github.simplelauncher.settings.SearchBarPosition
import io.github.simplelauncher.settings.SearchCodec
import io.github.simplelauncher.settings.SearchSettings
import org.json.JSONArray
import org.json.JSONException

/** What Nova's search prefs give us: settings to import, providers we don't have, and whether contacts search was on. */
data class NovaSearchImport(
    val settings: Map<String, SettingValue>,
    val skippedProviders: Int,
    val contactsWasOn: Boolean,
)

/** Nova's search bar placement and drawer search providers → our search settings. Pure. */
object NovaSearch {
    private val PROVIDERS = mapOf(
        "GOOGLE" to SearchEngines.GOOGLE,
        "DDG" to SearchEngines.DUCKDUCKGO,
        "PLAY" to SearchEngines.PLAY_STORE,
    )

    fun map(prefs: Map<String, Any>): NovaSearchImport {
        // "Above" isn't mapped: no backup confirms how Nova spells it.
        val bar = if (prefs["searchbar_placement"] == "DOCK_BELOW_ICONS") SearchBarPosition.BELOW_DOCK else SearchBarPosition.OFF
        var skipped = 0
        var engines: List<SearchEngine>? = null
        (prefs["drawer_search_providers"] as? String)?.let(::names)?.let { names ->
            val mapped = LinkedHashSet<SearchEngine>()
            for (n in names) PROVIDERS[n]?.let { mapped += it } ?: run { skipped++ }
            engines = mapped.toList()
        }

        val stored = mutablePreferencesOf()
        SearchCodec.write(stored, SearchSettings(bar = bar, engines = engines ?: SearchEngines.DEFAULTS))
        val settings = LinkedHashMap<String, SettingValue>()
        for ((key, value) in stored.asMap()) {
            settings[key.name] = when (value) {
                is Int -> SettingValue.Int(value)
                is String -> SettingValue.Str(value)
                is Boolean -> SettingValue.Bool(value)
                is Long -> SettingValue.Long(value)
                else -> continue
            }
        }
        return NovaSearchImport(settings, skipped, prefs["branch_search_contacts"] == true)
    }

    /** The first element of each inner array, or null if the text isn't an array of arrays. */
    private fun names(json: String): List<String>? = try {
        val outer = JSONArray(json)
        (0 until outer.length()).map { outer.getJSONArray(it).getString(0) }
    } catch (_: JSONException) {
        null
    }
}
