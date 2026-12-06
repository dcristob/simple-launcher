package io.github.simplelauncher.nova

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.backup.BackupError
import io.github.simplelauncher.backup.BackupException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class NovaBackupReaderTest {

    @get:Rule val tmp = TemporaryFolder()

    @Test fun tempFilesAlwaysDeleted() {
        val dir = tmp.newFolder("nova-import")
        val reader = NovaBackupReader(dir)
        File(dir, "stale.db").writeText("left by a crash")

        val ok = reader.read(ByteArrayInputStream(NovaFixture.backup(tmp.newFolder(), listOf(NovaFixture.app(1, -100, 0, 0.0, 0.0, "com.example.a")))))
        assertEquals(1, ok.backup.items.size)
        assertTrue(dir.list().isNullOrEmpty())

        fun fails(expected: BackupError, bytes: ByteArray) {
            try {
                reader.read(ByteArrayInputStream(bytes))
                fail("expected $expected")
            } catch (e: BackupException) {
                assertEquals(expected, e.error)
            }
            assertTrue(dir.list().isNullOrEmpty())
        }
        fails(BackupError.DAMAGED, NovaFixture.zip(listOf("nova.db" to "SQLite format 3\u0000 but then garbage".padEnd(5000, 'x').toByteArray())))
        fails(BackupError.TOO_LARGE, NovaFixture.zip(listOf("nova.db" to ByteArray(1)) + (1..64).map { "e$it" to ByteArray(1) }))
    }
}
