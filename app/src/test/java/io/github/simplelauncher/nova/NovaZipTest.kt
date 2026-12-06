package io.github.simplelauncher.nova

import io.github.simplelauncher.backup.BackupError
import io.github.simplelauncher.backup.BackupException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.InputStream

class NovaZipTest {

    @get:Rule val tmp = TemporaryFolder()

    private val db = "SQLite format 3\u0000 fake db".toByteArray()

    private fun read(bytes: ByteArray, limits: NovaLimits = NovaLimits()) =
        NovaZip.read(ByteArrayInputStream(bytes), tmp.root, limits)

    private fun assertError(expected: BackupError, bytes: ByteArray, limits: NovaLimits = NovaLimits()) {
        try {
            read(bytes, limits).db.delete()
            fail("expected $expected")
        } catch (e: BackupException) {
            assertEquals(expected, e.error)
        }
        assertTrue("temp dir not empty: ${tmp.root.list()?.toList()}", tmp.root.list().isNullOrEmpty())
    }

    @Test fun readsDbAndPrefs() {
        val a = read(
            NovaFixture.zip(
                listOf(
                    "nova.xml" to "<map/>".toByteArray(),
                    "supportDetails.txt" to "x".toByteArray(),
                    "nova.db" to db,
                    "cards.datastore" to ByteArray(10),
                ),
            ),
        )
        assertArrayEquals(db, a.db.readBytes())
        assertEquals("<map/>", a.prefsXml!!.toString(Charsets.UTF_8))
        assertEquals(tmp.root, a.db.parentFile)
        assertTrue(a.createdAt > 0)
    }

    @Test fun prefsOptional() {
        assertNull(read(NovaFixture.zip(listOf("nova.db" to db))).prefsXml)
    }

    @Test fun zipSlipNamesDamaged() {
        for (name in listOf("../nova.db", "a/nova.db", "/nova.db", "x\\y", "..", ".")) {
            assertError(BackupError.DAMAGED, NovaFixture.zip(listOf("nova.db" to db, name to db)))
        }
    }

    @Test fun duplicateDbDamaged() {
        assertError(BackupError.DAMAGED, NovaFixture.zip(listOf("nova.db" to db, "nova.db" to db)))
        assertError(BackupError.DAMAGED, NovaFixture.zip(listOf("nova.db" to db, "nova.xml" to db, "nova.xml" to db)))
    }

    @Test fun missingDbNotABackup() {
        assertError(BackupError.NOT_A_BACKUP, NovaFixture.zip(listOf("nova.xml" to "<map/>".toByteArray())))
    }

    @Test fun notAZipNotABackup() {
        assertError(BackupError.NOT_A_BACKUP, ByteArray(4096) { (it * 31 + 7).toByte() })
        assertError(BackupError.NOT_A_BACKUP, ByteArray(0))
    }

    @Test fun truncatedDamaged() {
        val big = ByteArray(200_000) { (it * 7919 % 251).toByte() }
        val full = NovaFixture.zip(listOf("nova.db" to big, "nova.xml" to "<map/>".toByteArray()))
        assertError(BackupError.DAMAGED, full.copyOf(full.size / 2))
    }

    @Test fun dbInflationLimited() {
        var served = 0L
        val bytes = NovaFixture.zip(listOf("nova.db" to ByteArray(8 shl 20)))
        val counting = object : InputStream() {
            val inner = ByteArrayInputStream(bytes)
            override fun read(): Int = inner.read().also { if (it >= 0) served++ }
            override fun read(b: ByteArray, off: Int, len: Int): Int = inner.read(b, off, len).also { if (it > 0) served += it }
        }
        try {
            NovaZip.read(counting, tmp.root, NovaLimits(dbBytes = 1L shl 20)).db.delete()
            fail("expected TOO_LARGE")
        } catch (e: BackupException) {
            assertEquals(BackupError.TOO_LARGE, e.error)
        }
        assertTrue("read on after the limit: $served of ${bytes.size}", served < bytes.size)
        assertTrue(tmp.root.list().isNullOrEmpty())
    }

    @Test fun otherEntriesLimited() {
        assertError(
            BackupError.TOO_LARGE,
            NovaFixture.zip(listOf("nova.db" to db, "junk.bin" to ByteArray(2 shl 20))),
            NovaLimits(otherBytes = 1L shl 20),
        )
    }

    @Test fun tooManyEntries() {
        assertError(BackupError.TOO_LARGE, NovaFixture.zip(listOf("nova.db" to db) + (1..64).map { "e$it" to ByteArray(1) }))
    }
}
