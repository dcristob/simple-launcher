package io.github.simplelauncher.home

import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.gestures.LauncherAction
import io.github.simplelauncher.system.SystemAction
import io.github.simplelauncher.system.SystemActions

/** What the home screen can do for an action. */
interface HomeUi {
    fun openDrawer(focusSearch: Boolean)
    fun goToDefaultPage()
    fun openSettings()
    fun launchApp(app: AppKey)
    fun showAccessibilityHelp()
}

/** Runs a [LauncherAction]. A system action that can't run shows the accessibility explanation. */
class ActionDispatcher(private val system: SystemActions, private val ui: HomeUi) {

    fun run(action: LauncherAction) {
        when (action) {
            LauncherAction.None -> Unit
            LauncherAction.OpenDrawer -> ui.openDrawer(focusSearch = false)
            LauncherAction.FocusDrawerSearch -> ui.openDrawer(focusSearch = true)
            LauncherAction.LockScreen -> system(SystemAction.LOCK)
            LauncherAction.ExpandNotifications -> system(SystemAction.NOTIFICATIONS)
            LauncherAction.ExpandQuickSettings -> system(SystemAction.QUICK_SETTINGS)
            LauncherAction.OpenRecents -> system(SystemAction.RECENTS)
            LauncherAction.DefaultPage -> ui.goToDefaultPage()
            LauncherAction.OpenSettings -> ui.openSettings()
            is LauncherAction.LaunchApp -> ui.launchApp(action.app)
        }
    }

    private fun system(action: SystemAction) {
        if (!system.run(action)) ui.showAccessibilityHelp()
    }
}
