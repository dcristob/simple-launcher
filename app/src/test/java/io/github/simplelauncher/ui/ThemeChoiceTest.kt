package io.github.simplelauncher.ui

import io.github.simplelauncher.settings.StatusIcons
import io.github.simplelauncher.settings.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeChoiceTest {

    @Test fun themeFollowsChoice() {
        assertEquals(true, darkTheme(ThemeMode.SYSTEM, systemDark = true))
        assertEquals(false, darkTheme(ThemeMode.SYSTEM, systemDark = false))
        assertEquals(false, darkTheme(ThemeMode.LIGHT, systemDark = true))
        assertEquals(true, darkTheme(ThemeMode.DARK, systemDark = false))
    }

    @Test fun statusIconsAutoMatches6a() {
        // 6a: dark (light-appearance) icons only over a light drawer.
        for (drawerOpen in listOf(false, true)) for (dark in listOf(false, true)) {
            assertEquals(drawerOpen && !dark, statusBarIcons(StatusIcons.AUTO, drawerOpen, dark))
        }
    }

    @Test fun statusIconsForced() {
        assertEquals(false, statusBarIcons(StatusIcons.LIGHT, drawerOpen = true, dark = false))
        assertEquals(true, statusBarIcons(StatusIcons.DARK, drawerOpen = false, dark = true))
    }
}
