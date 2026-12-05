package io.github.simplelauncher.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import io.github.simplelauncher.settings.GeneralSettings

/** Material 3 in the chosen theme (light, dark or the system's), with dynamic colour on Android 12+ when on. */
@Composable
fun LauncherTheme(general: GeneralSettings = GeneralSettings(), content: @Composable () -> Unit) {
    val dark = darkTheme(general.theme, isSystemInDarkTheme())
    val context = LocalContext.current
    val scheme = when {
        general.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
