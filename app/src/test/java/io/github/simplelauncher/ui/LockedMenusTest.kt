package io.github.simplelauncher.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.home.HomeMenu
import io.github.simplelauncher.settings.Appearance
import io.github.simplelauncher.settings.GeneralSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LockedMenusTest {

    @get:Rule val rule = createComposeRule()

    private fun homeMenu(locked: Boolean) {
        rule.setContent {
            CompositionLocalProvider(LocalAppearance provides Appearance(general = GeneralSettings(lockLayout = locked))) {
                HomeMenu(Offset(100f, 300f), onDismiss = {}, onWidgets = {}, onWallpaper = {}, onSettings = {})
            }
        }
    }

    @Test fun lockedHomeMenuHasNoWidgets() {
        homeMenu(locked = true)
        rule.onNodeWithText("Widgets").assertDoesNotExist()
        rule.onNodeWithText("Wallpaper").assertExists()
        rule.onNodeWithText("Settings").assertExists()
    }

    @Test fun unlockedHomeMenuUnchanged() {
        homeMenu(locked = false)
        rule.onNodeWithText("Widgets").assertExists()
        rule.onNodeWithText("Wallpaper").assertExists()
        rule.onNodeWithText("Settings").assertExists()
    }

    @Test fun lockedEditingItemsHidden() {
        rule.setContent {
            CompositionLocalProvider(LocalAppearance provides Appearance(general = GeneralSettings(lockLayout = true))) {
                androidx.compose.foundation.layout.Column {
                    LayoutEditItem { androidx.compose.material3.Text("Remove") }
                    androidx.compose.material3.Text("Edit")
                }
            }
        }
        rule.onNodeWithText("Remove").assertDoesNotExist()
        rule.onNodeWithText("Edit").assertExists()
    }
}
