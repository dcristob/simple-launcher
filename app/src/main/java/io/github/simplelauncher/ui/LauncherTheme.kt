package io.github.simplelauncher.ui

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import io.github.simplelauncher.settings.GeneralSettings

/**
 * Material 3 in the chosen theme (light, dark or the system's), with dynamic colour on Android 12+
 * when on. [systemBars]: also colour the bar icons for this theme (home manages its own).
 */
@Composable
fun LauncherTheme(general: GeneralSettings = GeneralSettings(), systemBars: Boolean = true, content: @Composable () -> Unit) {
    val dark = darkTheme(general.theme, isSystemInDarkTheme())
    val context = LocalContext.current
    val scheme = when {
        general.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    if (systemBars) {
        // Bar icons visible on this theme, which may differ from the system's (Light or Dark chosen).
        val view = LocalView.current
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
