package io.github.simplelauncher.home

import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.gestures.LauncherAction
import io.github.simplelauncher.system.GlobalActionPerformer
import io.github.simplelauncher.system.StatusBarPanels
import io.github.simplelauncher.system.SystemActions
import org.junit.Assert.assertEquals
import org.junit.Test

class ActionDispatcherTest {

    private val calls = mutableListOf<String>()
    private val ui = object : HomeUi {
        override fun openDrawer(focusSearch: Boolean) { calls += "drawer:$focusSearch" }
        override fun goToDefaultPage() { calls += "defaultPage" }
        override fun openSettings() { calls += "settings" }
        override fun launchApp(app: AppKey) { calls += "launch:${app.packageName}" }
        override fun showAccessibilityHelp() { calls += "help" }
    }
    private val noStatusBar = object : StatusBarPanels {
        override fun expandNotifications() = false
        override fun expandQuickSettings() = false
    }

    private fun dispatcher(serviceOn: Boolean) =
        ActionDispatcher(SystemActions({ if (serviceOn) GlobalActionPerformer { true } else null }, noStatusBar), ui)

    @Test fun openDrawerAndSearch() {
        dispatcher(true).run(LauncherAction.OpenDrawer)
        dispatcher(true).run(LauncherAction.FocusDrawerSearch)
        assertEquals(listOf("drawer:false", "drawer:true"), calls)
    }

    @Test fun lockFailureShowsHelp() {
        dispatcher(false).run(LauncherAction.LockScreen)
        assertEquals(listOf("help"), calls)
    }

    @Test fun lockSuccessShowsNothing() {
        dispatcher(true).run(LauncherAction.LockScreen)
        assertEquals(emptyList<String>(), calls)
    }

    @Test fun launchAppSettingsDefaultPage() {
        val d = dispatcher(true)
        d.run(LauncherAction.LaunchApp(AppKey("x", "x.Main", 0)))
        d.run(LauncherAction.OpenSettings)
        d.run(LauncherAction.DefaultPage)
        assertEquals(listOf("launch:x", "settings", "defaultPage"), calls)
    }

    @Test fun noneDoesNothing() {
        dispatcher(false).run(LauncherAction.None)
        assertEquals(emptyList<String>(), calls)
    }
}
