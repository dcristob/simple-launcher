package io.github.simplelauncher.search

/** Pure edits of the engine list, so the settings screen never writes an invalid list. */
object EngineListOps {
    fun moveUp(list: List<SearchEngine>, index: Int): List<SearchEngine> = swap(list, index - 1, index)

    fun moveDown(list: List<SearchEngine>, index: Int): List<SearchEngine> = swap(list, index, index + 1)

    fun remove(list: List<SearchEngine>, index: Int): List<SearchEngine> =
        if (index in list.indices) list.filterIndexed { i, _ -> i != index } else list

    /**
     * Adds [e] ([index] null) or replaces the engine at [index]. Null when [e] is invalid or a new
     * engine would exceed [SearchEngines.MAX_ENGINES]; an out-of-range [index] leaves the list unchanged.
     */
    fun upsert(list: List<SearchEngine>, index: Int?, e: SearchEngine): List<SearchEngine>? {
        if (e.problem() != null) return null
        if (index == null) return if (list.size >= SearchEngines.MAX_ENGINES) null else list + e
        if (index !in list.indices) return list
        return list.mapIndexed { i, old -> if (i == index) e else old }
    }

    private fun swap(list: List<SearchEngine>, a: Int, b: Int): List<SearchEngine> {
        if (a !in list.indices || b !in list.indices) return list
        return list.toMutableList().also { it[a] = list[b]; it[b] = list[a] }
    }
}
