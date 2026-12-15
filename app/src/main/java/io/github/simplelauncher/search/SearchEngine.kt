package io.github.simplelauncher.search

import java.net.URLEncoder

/** How a [SearchEngine] runs a query. */
enum class EngineKind {
    /** Opens [SearchEngine.template] with the query filled in. */
    LINK,

    /** Hands the query to the app named by [SearchEngine.packageName]. */
    APP_SEARCH,
}

/** A search target shown on the home search bar. */
data class SearchEngine(
    val name: String,
    val kind: EngineKind,
    /** URL with `%s` standing for the query. Used by [EngineKind.LINK] only. */
    val template: String? = null,
    /** Target app: required for [EngineKind.APP_SEARCH], optional for [EngineKind.LINK]. */
    val packageName: String? = null,
)

/** Why a [SearchEngine] is refused. */
enum class EngineProblem { NAME, TEMPLATE_MISSING_QUERY, TEMPLATE_TOO_LONG, SCHEME, PACKAGE }

/** Null when the engine is valid, otherwise the first problem found. */
fun SearchEngine.problem(): EngineProblem? {
    val trimmed = name.trim()
    if (trimmed.isEmpty() || trimmed.length > SearchEngines.MAX_NAME) return EngineProblem.NAME
    if (kind == EngineKind.APP_SEARCH) {
        return if (packageName.isNullOrBlank()) EngineProblem.PACKAGE else null
    }
    val t = template.orEmpty()
    val colon = t.indexOf(':')
    val placeholder = t.indexOf("%s")
    if (colon < 0 || (placeholder in 0 until colon)) return EngineProblem.SCHEME
    if (t.substring(0, colon).lowercase() !in SearchEngines.ALLOWED_SCHEMES) return EngineProblem.SCHEME
    if (placeholder < 0) return EngineProblem.TEMPLATE_MISSING_QUERY
    if (t.length > SearchEngines.MAX_TEMPLATE) return EngineProblem.TEMPLATE_TOO_LONG
    return null
}

/** Built-in engines, limits and query expansion. */
object SearchEngines {
    const val MAX_ENGINES = 20
    const val MAX_NAME = 40
    const val MAX_TEMPLATE = 1000

    /** LINK schemes a template may use, compared case-insensitively. */
    val ALLOWED_SCHEMES = setOf("http", "https", "market", "geo")

    val GOOGLE = SearchEngine("Google", EngineKind.LINK, "https://www.google.com/search?q=%s")
    val DUCKDUCKGO = SearchEngine("DuckDuckGo", EngineKind.LINK, "https://duckduckgo.com/?q=%s")
    val PLAY_STORE = SearchEngine(
        "Play Store", EngineKind.LINK, "market://search?q=%s&c=apps", packageName = "com.android.vending",
    )
    val F_DROID = SearchEngine("F-Droid", EngineKind.LINK, "https://search.f-droid.org/?q=%s")

    val DEFAULTS: List<SearchEngine> = listOf(GOOGLE, DUCKDUCKGO, PLAY_STORE, F_DROID)

    /** Replaces every `%s` in [template] with the encoded [query]; a `%s` typed in the query is not expanded again. */
    fun expand(template: String, query: String): String = template.split("%s").joinToString(encode(query))

    /** Percent-encodes [query] for a URL, with spaces as `%20`. */
    fun encode(query: String): String = URLEncoder.encode(query, Charsets.UTF_8).replace("+", "%20")
}
