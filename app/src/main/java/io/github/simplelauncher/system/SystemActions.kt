package io.github.simplelauncher.system

import android.accessibilityservice.AccessibilityService

/** System-level things a gesture can do. */
enum class SystemAction { LOCK, NOTIFICATIONS, QUICK_SETTINGS, RECENTS }

/** Performs an `AccessibilityService.GLOBAL_ACTION_*`: our accessibility service, when it's running. */
fun interface GlobalActionPerformer {
    fun perform(globalAction: Int): Boolean
}

/** Opens the notification shade or quick settings without the accessibility service, where Android allows it. */
interface StatusBarPanels {
    fun expandNotifications(): Boolean
    fun expandQuickSettings(): Boolean
}

/**
 * Runs a [SystemAction] through the accessibility service ([service] returns null when it isn't
 * enabled). Notifications and quick settings fall back to [statusBar]. Returns false when nothing
 * could do it, so the caller explains how to turn the service on instead of failing silently.
 */
class SystemActions(private val service: () -> GlobalActionPerformer?, private val statusBar: StatusBarPanels) {

    fun run(action: SystemAction): Boolean {
        val global = when (action) {
            SystemAction.LOCK -> AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
            SystemAction.NOTIFICATIONS -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
            SystemAction.QUICK_SETTINGS -> AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
            SystemAction.RECENTS -> AccessibilityService.GLOBAL_ACTION_RECENTS
        }
        if (service()?.perform(global) == true) return true
        return when (action) {
            SystemAction.NOTIFICATIONS -> statusBar.expandNotifications()
            SystemAction.QUICK_SETTINGS -> statusBar.expandQuickSettings()
            SystemAction.LOCK, SystemAction.RECENTS -> false
        }
    }
}
