package io.github.simplelauncher.ui

import android.content.pm.ShortcutInfo
import android.graphics.drawable.Drawable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.apps.shortcutKey
import io.github.simplelauncher.launch.AppMenuActions
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AppMenuTest {

    @get:Rule val rule = createComposeRule()

    private val actions = object : AppMenuActions {
        override fun shortcuts(key: AppKey): List<ShortcutInfo> = emptyList()
        override fun shortcutIcon(shortcut: ShortcutInfo): Drawable? = null
        override fun startShortcut(shortcut: ShortcutInfo) = Unit
        override fun canUninstall(key: AppKey) = true
        override fun openAppInfo(key: AppKey) = Unit
        override fun uninstall(key: AppKey) = Unit
    }

    private fun show(key: AppKey) {
        rule.setContent { AppMenu(app = key, actions = actions, expanded = true, onDismiss = {}) }
        rule.waitForIdle()
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithText("Edit").assertExists() }.isSuccess }
    }

    @Test fun shortcutHasRemoveAndNoAppInfo() {
        show(shortcutKey("com.example.browser", "site1", 0))
        rule.onNodeWithText("App info").assertDoesNotExist()
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithText("Remove app").assertExists() }.isSuccess }
        rule.onNodeWithText("Uninstall").assertDoesNotExist()
    }

    @Test fun activityKeepsAppInfoAndUninstall() {
        show(AppKey("com.example", "com.example.Main", 0))
        rule.onNodeWithText("App info").assertExists()
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithText("Uninstall").assertExists() }.isSuccess }
        rule.onNodeWithText("Remove app").assertDoesNotExist()
    }
}
