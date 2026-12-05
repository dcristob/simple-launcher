package io.github.simplelauncher.search

import io.github.simplelauncher.apps.AppInfo
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

object AppSearch {

    private val COMBINING_MARKS = Regex("\\p{Mn}+")
    private val WORD_SEPARATORS = Regex("[\\s\\p{Punct}]+")

    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(COMBINING_MARKS, "")
            .lowercase(Locale.ROOT)
            .trim()

    fun sortAlphabetically(apps: List<AppInfo>): List<AppInfo> = apps.sortedWith(alphabetical())

    /**
     * Filters and ranks [apps] by [query], matching a renamed app by either name. Tiers: label prefix, word prefix, substring, subsequence.
     * Ties are alphabetical. A blank query returns every app alphabetically.
     */
    fun search(apps: List<AppInfo>, query: String): List<AppInfo> {
        val q = normalize(query)
        if (q.isEmpty()) return sortAlphabetically(apps)
        return apps
            .mapNotNull { app -> rankOf(app, q)?.let { it to app } }
            .sortedWith(compareBy<Pair<Int, AppInfo>> { it.first }.thenBy(alphabetical()) { it.second })
            .map { it.second }
    }

    /** The better tier of the shown name and, for a renamed app, its own name. */
    private fun rankOf(app: AppInfo, q: String): Int? {
        val own = rank(normalize(app.label), q)
        if (app.systemLabel == app.label) return own
        val system = rank(normalize(app.systemLabel), q)
        return listOfNotNull(own, system).minOrNull()
    }

    private fun rank(label: String, q: String): Int? = when {
        label.startsWith(q) -> 0
        label.split(WORD_SEPARATORS).any { it.startsWith(q) } -> 1
        label.contains(q) -> 2
        isSubsequence(q, label) -> 3
        else -> null
    }

    private fun isSubsequence(needle: String, haystack: String): Boolean {
        var i = 0
        for (c in haystack) {
            if (i < needle.length && needle[i] == c) i++
        }
        return i == needle.length
    }

    private fun alphabetical(): Comparator<AppInfo> {
        val collator = Collator.getInstance()
        return compareBy<AppInfo, String>(collator) { it.label }.thenBy { it.key.flatten() }
    }
}
