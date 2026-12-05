package io.github.simplelauncher.layout

/** Ordering of the apps inside a folder. */
object FolderOrder {

    /** [entries] with [entryId] moved to [toRank] (clamped); unchanged if the id is absent. */
    fun move(entries: List<FolderEntry>, entryId: Long, toRank: Int): List<FolderEntry> {
        val entry = entries.firstOrNull { it.id == entryId } ?: return entries
        val rest = entries - entry
        return rest.toMutableList().apply { add(toRank.coerceIn(0, rest.size), entry) }
    }
}
