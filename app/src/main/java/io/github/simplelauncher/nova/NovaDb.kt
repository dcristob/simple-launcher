package io.github.simplelauncher.nova

import android.database.Cursor
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import io.github.simplelauncher.backup.BackupError
import io.github.simplelauncher.backup.BackupException
import io.github.simplelauncher.backup.BackupJson
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/** One row of Nova's `favorites` table, as stored (positions and spans are REAL: Nova's subgrid). */
data class NovaRow(
    val id: Long,
    val container: Long?,
    val screen: Int,
    val cellX: Double,
    val cellY: Double,
    val spanX: Double,
    val spanY: Double,
    val itemType: Int,
    val intent: String?,
    val provider: String?,
    val profileId: Long?,
    val rank: Int,
    val title: String?,
    val flingUp: String?,
)

/** What is read from `nova.db`: the layout rows and how many drawer category folders Nova had. */
data class NovaTables(val rows: List<NovaRow>, val drawerFolders: Int)

/**
 * Reads a private copy of Nova's database, read-only: only `SELECT` and `PRAGMA table_info` run on it.
 * Deleting the file is the caller's job.
 */
object NovaDb {
    /** The longest text value read from a row; a longer one is TOO_LARGE (a hostile file, not a layout). */
    const val MAX_TEXT = 8_192
    private val MAGIC = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
    private val REQUIRED = listOf(
        "_id", "container", "screen", "cellX", "cellY", "spanX", "spanY", "itemType", "intent",
        "appWidgetProvider", "profileId", "rank", "title",
    )

    /** Throws [BackupException]: NOT_A_BACKUP (not SQLite), DAMAGED, TOO_LARGE (more than [maxRows] rows). */
    fun read(file: File, maxRows: Int = BackupJson.MAX_ITEMS): NovaTables {
        prepareHeader(file)
        val db = try {
            // A no-op error handler: the default one deletes a file it finds corrupt.
            SQLiteDatabase.openDatabase(
                file.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
                DatabaseErrorHandler { },
            )
        } catch (e: SQLiteException) {
            throw BackupException(BackupError.DAMAGED, e)
        }
        try {
            return NovaTables(readFavorites(db, maxRows), drawerFolders(db))
        } catch (e: SQLiteException) {
            throw BackupException(BackupError.DAMAGED, e)
        } catch (e: IllegalStateException) {
            throw BackupException(BackupError.DAMAGED, e)
        } finally {
            db.close()
        }
    }

    /**
     * Checks the SQLite magic and, if the header says WAL (bytes 18–19 = 2), turns it to the rollback
     * journal (1) on this private copy, so a read-only open needs no `-shm` file.
     */
    private fun prepareHeader(file: File) {
        try {
            RandomAccessFile(file, "rw").use { raf ->
                val header = ByteArray(20)
                if (raf.length() < header.size) throw BackupException(BackupError.NOT_A_BACKUP)
                raf.readFully(header)
                if (!header.copyOf(MAGIC.size).contentEquals(MAGIC)) throw BackupException(BackupError.NOT_A_BACKUP)
                if (header[18].toInt() == 2 || header[19].toInt() == 2) {
                    raf.seek(18)
                    raf.write(byteArrayOf(1, 1))
                }
            }
        } catch (e: IOException) {
            throw BackupException(BackupError.READ_FAILED, e)
        }
    }

    private fun readFavorites(db: SQLiteDatabase, maxRows: Int): List<NovaRow> {
        // A plain table only: a virtual table (fts, rtree…) would run module code over the file's data.
        val (type, schema) = db.rawQuery("SELECT type, sql FROM sqlite_master WHERE name = 'favorites'", null).use { c ->
            if (c.moveToFirst()) c.getString(0) to c.getString(1) else null to null
        }
        if (type != "table" || schema == null || !schema.trimStart().startsWith("CREATE TABLE", ignoreCase = true)) {
            throw BackupException(BackupError.DAMAGED)
        }
        val columns = db.rawQuery("PRAGMA table_info(favorites)", null).use { c ->
            val name = c.getColumnIndexOrThrow("name")
            buildSet { while (c.moveToNext()) add(c.getString(name)) }
        }
        if (!columns.containsAll(REQUIRED)) throw BackupException(BackupError.DAMAGED)
        val fling = if ("flingUpIntent" in columns) "flingUpIntent" else "NULL AS flingUpIntent"
        // Text longer than any real layout holds is refused before it is read into memory.
        val text = listOf("intent", "appWidgetProvider", "title", if ("flingUpIntent" in columns) "flingUpIntent" else null).filterNotNull()
        val tooLong = text.joinToString(" OR ") { "length($it) > $MAX_TEXT" }
        db.rawQuery("SELECT EXISTS (SELECT 1 FROM favorites WHERE $tooLong)", null).use { c ->
            if (c.moveToFirst() && c.getInt(0) != 0) throw BackupException(BackupError.TOO_LARGE)
        }
        val sql = "SELECT ${REQUIRED.joinToString()}, $fling FROM favorites LIMIT ${maxRows + 1}"
        return db.rawQuery(sql, null).use { c ->
            if (c.count > maxRows) throw BackupException(BackupError.TOO_LARGE)
            buildList {
                while (c.moveToNext()) {
                    add(
                        NovaRow(
                            id = c.getLong(0),
                            container = c.longOrNull(1),
                            screen = c.getInt(2),
                            cellX = c.getDouble(3),
                            cellY = c.getDouble(4),
                            spanX = c.getDouble(5),
                            spanY = c.getDouble(6),
                            itemType = c.getInt(7),
                            intent = c.stringOrNull(8),
                            provider = c.stringOrNull(9),
                            profileId = c.longOrNull(10),
                            rank = c.getInt(11),
                            title = c.stringOrNull(12),
                            flingUp = c.stringOrNull(13),
                        ),
                    )
                }
            }
        }
    }

    /** Nova 9's automatic drawer category folders; 0 when the table or column isn't there. */
    private fun drawerFolders(db: SQLiteDatabase): Int = try {
        db.rawQuery("SELECT COUNT(*) FROM drawer_groups WHERE groupType = 'FOLDER_APP_GROUP'", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
    } catch (e: SQLiteException) {
        0
    }

    private fun Cursor.longOrNull(i: Int): Long? = if (isNull(i)) null else getLong(i)

    private fun Cursor.stringOrNull(i: Int): String? = if (isNull(i)) null else getString(i)
}
