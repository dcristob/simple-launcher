package io.github.simplelauncher.settings

import java.io.FileNotFoundException
import java.io.IOException
import java.io.OutputStream

/**
 * Opens the export document with [open]: "wt" (truncate) first, then plain "w" for providers that
 * don't support "wt". Throws [IOException] if neither gives a stream.
 */
fun openForExport(open: (mode: String) -> OutputStream?): OutputStream {
    val truncating = try {
        open("wt")
    } catch (e: IllegalArgumentException) {
        null
    } catch (e: FileNotFoundException) {
        null
    } catch (e: UnsupportedOperationException) {
        null
    }
    return truncating ?: open("w") ?: throw IOException("no stream")
}
