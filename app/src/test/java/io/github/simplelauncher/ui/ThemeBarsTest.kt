package io.github.simplelauncher.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.WindowCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.settings.GeneralSettings
import io.github.simplelauncher.settings.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A forced light or dark theme gets bar icons that are visible on it (not the system theme's). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ThemeBarsTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun lightBars(): Boolean = rule.activity.window.let { WindowCompat.getInsetsController(it, it.decorView).isAppearanceLightStatusBars }

    @Test fun lightThemeGetsDarkIcons() {
        rule.setContent { LauncherTheme(GeneralSettings(theme = ThemeMode.LIGHT)) {} }
        rule.waitForIdle()
        assertEquals(true, lightBars())
    }

    @Test fun darkThemeGetsLightIcons() {
        rule.setContent { LauncherTheme(GeneralSettings(theme = ThemeMode.DARK)) {} }
        rule.waitForIdle()
        assertEquals(false, lightBars())
    }

    @Test fun homeKeepsItsOwnBars() {
        rule.activity.window.let { WindowCompat.getInsetsController(it, it.decorView).isAppearanceLightStatusBars = false }
        rule.setContent { LauncherTheme(GeneralSettings(theme = ThemeMode.LIGHT), systemBars = false) {} }
        rule.waitForIdle()
        assertEquals(false, lightBars())
    }
}
