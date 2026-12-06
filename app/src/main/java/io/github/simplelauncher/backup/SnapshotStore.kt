package io.github.simplelauncher.backup

import androidx.room.withTransaction
import io.github.simplelauncher.layout.db.LauncherDatabase
import io.github.simplelauncher.layout.db.LayoutMetaEntity

/** The whole database (layout and customizations), read or replaced in one transaction. */
open class SnapshotStore(private val db: LauncherDatabase) {

    private val layout = db.layoutDao()
    private val customizations = db.customizationDao()

    open suspend fun read(): DbSnapshot = db.withTransaction {
        DbSnapshot(layout.allItems(), layout.allFolders(), layout.pageCount() ?: 1, customizations.allRows())
    }

    /**
     * Replaces everything with [build]'s rows, in one transaction. [build] gets the first id to use:
     * above every id this table has ever handed out, so a check computed against the old rows (a
     * reconcile in flight) can never name a new one. Returns what was written.
     */
    open suspend fun replace(build: (firstId: Long) -> DbSnapshot): DbSnapshot = db.withTransaction {
        val snapshot = build(maxOf(layout.maxItemId() ?: 0, highestIssuedId()) + 1)
        layout.clearItems()
        layout.clearFolders()
        layout.clearMeta()
        customizations.clear()
        layout.insertAll(snapshot.items)
        layout.insertFolders(snapshot.folders)
        layout.putMeta(LayoutMetaEntity(pageCount = snapshot.pageCount))
        customizations.putAll(snapshot.customizations)
        snapshot
    }

    /**
     * Whether the database holds the import whose rows start at [firstId]: no row older than it, and
     * (if it wrote any rows) at least one of its own. False means that import never committed.
     */
    open suspend fun holdsImport(firstId: Long, rows: Int): Boolean = db.withTransaction {
        layout.countBelow(firstId) == 0 && (rows == 0 || (layout.maxItemId() ?: 0) >= firstId)
    }

    /** `home_items`' AUTOINCREMENT counter (ids of rows since deleted included); 0 if it has none yet. */
    private fun highestIssuedId(): Long =
        db.openHelper.writableDatabase.query("SELECT seq FROM sqlite_sequence WHERE name = 'home_items'").use { c ->
            if (c.moveToFirst()) c.getLong(0) else 0
        }
}
