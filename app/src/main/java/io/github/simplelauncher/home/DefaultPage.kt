package io.github.simplelauncher.home

/** The page "Go to default page" (and a cold start) shows: the stored one, or the last page if it is gone. */
fun defaultPage(stored: Int, pageCount: Int): Int = stored.coerceIn(0, maxOf(0, pageCount - 1))

/** Shows [content] only once the settings have been read. */
@androidx.compose.runtime.Composable
fun SettingsGate(loaded: Boolean, content: @androidx.compose.runtime.Composable () -> Unit) {
    if (loaded) content()
}
