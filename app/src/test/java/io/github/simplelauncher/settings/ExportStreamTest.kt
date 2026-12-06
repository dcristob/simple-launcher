package io.github.simplelauncher.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.OutputStream

class ExportStreamTest {

    @Test fun exportFallsBackToW() {
        val w = ByteArrayOutputStream()
        val modes = mutableListOf<String>()
        val out = openForExport { mode -> modes += mode; if (mode == "wt") throw IllegalArgumentException("no wt") else w }
        assertSame(w, out)
        assertEquals(listOf("wt", "w"), modes)
    }

    @Test fun fallsBackOnFileNotFound() {
        val w = ByteArrayOutputStream()
        assertSame(w, openForExport { mode -> if (mode == "wt") throw FileNotFoundException("wt") else w })
    }

    @Test fun usesWtWhenSupported() {
        val wt = ByteArrayOutputStream()
        val modes = mutableListOf<String>()
        assertSame(wt, openForExport { mode -> modes += mode; wt })
        assertEquals(listOf("wt"), modes)
    }

    @Test(expected = java.io.IOException::class)
    fun nullStreamIsAnError() {
        openForExport { _ -> null as OutputStream? }
    }
}
