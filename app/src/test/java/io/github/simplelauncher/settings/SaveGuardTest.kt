package io.github.simplelauncher.settings

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class SaveGuardTest {

    @Test fun guardReportsFalse() = runTest {
        var failures = 0
        guardedSave({ false }) { failures++ }
        assertEquals(1, failures)
    }

    @Test fun guardQuietOnSuccess() = runTest {
        var failures = 0
        guardedSave({ true }) { failures++ }
        assertEquals(0, failures)
    }

    @Test fun guardReportsException() = runTest {
        var failures = 0
        guardedSave({ throw IllegalStateException("disk I/O error") }) { failures++ }
        assertEquals(1, failures)
    }

    @Test fun guardRethrowsCancellation() = runTest {
        var failures = 0
        try {
            guardedSave({ throw CancellationException("gone") }) { failures++ }
            fail("cancellation swallowed")
        } catch (_: CancellationException) {
        }
        assertEquals(0, failures)
    }
}
