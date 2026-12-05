package io.github.simplelauncher.ui

import android.view.Window
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.simplelauncher.settings.StatusIcons
import io.github.simplelauncher.settings.ThemeMode

/** Whether the launcher uses its dark colours. */
fun darkTheme(mode: ThemeMode, systemDark: Boolean): Boolean = when (mode) {
    ThemeMode.SYSTEM -> systemDark
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/**
 * Whether the status and navigation bars use dark icons ("light appearance"). [StatusIcons.AUTO]:
 * light icons over the wallpaper, theme icons over the drawer.
 */
fun statusBarIcons(mode: StatusIcons, drawerOpen: Boolean, dark: Boolean): Boolean = when (mode) {
    StatusIcons.AUTO -> drawerOpen && !dark
    StatusIcons.LIGHT -> false
    StatusIcons.DARK -> true
}

/** Shows or hides the status bar; hidden, a swipe from the top edge shows it for a moment. */
fun applyStatusBar(window: Window, show: Boolean) {
    WindowCompat.getInsetsController(window, window.decorView).apply {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (show) show(WindowInsetsCompat.Type.statusBars()) else hide(WindowInsetsCompat.Type.statusBars())
    }
}

/**
 * The top inset that keeps content clear of the status bar and, when it is hidden, of the camera
 * cutout (edge-to-edge windows draw into the cutout, and a hidden status bar has no inset).
 */
val WindowInsets.Companion.safeTop: WindowInsets
    @Composable get() = WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top)
