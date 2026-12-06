package io.github.simplelauncher.nova

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.backup.BackupError
import io.github.simplelauncher.backup.BackupException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class NovaDbTest {

    @get:Rule val tmp = TemporaryFolder()

    private fun file() = File(tmp.root, "nova-${System.nanoTime()}.db")

    private fun assertError(expected: BackupError, f: File, maxRows: Int = 10_000) {
        try {
            NovaDb.read(f, maxRows)
            fail("expected $expected")
        } catch (e: BackupException) {
            assertEquals(expected, e.error)
        }
    }

    private val rows = listOf(
        NovaFixture.app(1, -100, 0, 1.0, 2.0, "com.example.a"),
        NovaFixture.folder(2, -101, 0, 3.0, 0.0, "Tools", NovaFixture.novaAction("FIRST_ITEM_IN_FOLDER")),
        NovaFixture.app(3, 2, 0, -0.5, -0.5, "com.example.b", rank = 1, profileId = 10),
        NovaFixture.widget(4, 1, 0.5, 0.0, 4.5, 5.0, "com.example.w/.Big"),
        NovaRow(-1, null, 0, 0.0, 0.0, 5.0, 5.0, -1, null, null, -1, 37, null, null),
        NovaFixture.app(5, -100, 0, 0.0, 0.0, "com.example.c", profileId = null),
    )

    @Test fun readsFavoritesRows() {
        val t = NovaDb.read(NovaFixture.db(file(), rows))
        assertEquals(rows.sortedBy { it.id }, t.rows.sortedBy { it.id })
        assertEquals(0, t.drawerFolders)
    }

    @Test fun countsDrawerCategoryFolders() {
        assertEquals(2, NovaDb.read(NovaFixture.db(file(), rows, drawerFolders = 2)).drawerFolders)
        val noGroups = NovaFixture.db(file(), rows, extraSql = listOf("DROP TABLE drawer_groups"))
        assertEquals(0, NovaDb.read(noGroups).drawerFolders)
    }

    @Test fun notSqliteNotABackup() {
        val f = file().apply { writeText("this is not a database, it is plain text, long enough to have a header") }
        assertError(BackupError.NOT_A_BACKUP, f)
        assertError(BackupError.NOT_A_BACKUP, file().apply { writeBytes(ByteArray(0)) })
    }

    @Test fun noFavoritesDamaged() {
        val f = file()
        SQLiteDatabase.openOrCreateDatabase(f, null).use { it.execSQL("CREATE TABLE other (x INTEGER)") }
        assertError(BackupError.DAMAGED, f)
    }

    @Test fun favoritesViewDamaged() {
        val f = file()
        SQLiteDatabase.openOrCreateDatabase(f, null).use { it.execSQL("CREATE VIEW favorites AS SELECT 1 AS _id") }
        assertError(BackupError.DAMAGED, f)
    }

    @Test fun missingColumnDamaged() {
        val f = file()
        SQLiteDatabase.openOrCreateDatabase(f, null).use {
            it.execSQL(NovaFixture.FAVORITES_SCHEMA.replace("cellX REAL,", ""))
        }
        assertError(BackupError.DAMAGED, f)
    }

    @Test fun corruptPageDamaged() {
        val f = NovaFixture.db(file(), (1L..400L).map { NovaFixture.app(it, -100, 0, 0.0, 0.0, "com.example.app$it") })
        RandomAccessFile(f, "rw").use { raf ->
            val pageSize = 4096
            for (page in 1 until (raf.length() / pageSize).toInt()) {
                raf.seek(page.toLong() * pageSize)
                raf.write(ByteArray(pageSize) { 0xFF.toByte() })
            }
        }
        assertError(BackupError.DAMAGED, f)
    }

    @Test fun walHeaderOpens() {
        val f = NovaFixture.db(file(), rows)
        RandomAccessFile(f, "rw").use { raf ->
            raf.seek(18)
            raf.write(byteArrayOf(2, 2))
        }
        File(f.path + "-wal").delete()
        File(f.path + "-shm").delete()
        assertEquals(rows.size, NovaDb.read(f).rows.size)
    }

    @Test fun rowLimit() {
        val f = NovaFixture.db(file(), (1L..11L).map { NovaFixture.app(it, -100, 0, 0.0, 0.0, "com.example.app$it") })
        assertError(BackupError.TOO_LARGE, f, maxRows = 10)
        assertEquals(11, NovaDb.read(f, maxRows = 11).rows.size)
    }

    @Test fun neverWrites() {
        val f = NovaFixture.db(file(), rows)
        val before = f.readBytes()
        val mtime = f.lastModified()
        NovaDb.read(f)
        assertArrayEquals(before, f.readBytes())
        assertEquals(mtime, f.lastModified())
    }

    @Test fun longTextTooLarge() {
        val long = NovaFixture.app(1, -100, 0, 0.0, 0.0, "com.example.a").copy(title = "x".repeat(NovaDb.MAX_TEXT + 1))
        assertError(BackupError.TOO_LARGE, NovaFixture.db(file(), listOf(long)))
    }

    @Test fun virtualTableDamaged() {
        val f = file()
        SQLiteDatabase.openOrCreateDatabase(f, null).use {
            it.execSQL(
                "CREATE VIRTUAL TABLE favorites USING fts4(_id, container, screen, cellX, cellY, spanX, spanY, itemType, intent, " +
                    "appWidgetProvider, profileId, rank, title)",
            )
        }
        assertError(BackupError.DAMAGED, f)
    }
}
