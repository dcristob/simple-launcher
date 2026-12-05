package io.github.simplelauncher.system

import android.annotation.SuppressLint
import android.content.Context

/**
 * The status bar service's `expandNotificationsPanel` / `expandSettingsPanel` (hidden API, permission
 * EXPAND_STATUS_BAR), as Nova uses when it has no accessibility service. Any failure returns false.
 */
class AndroidStatusBarPanels(private val context: Context) : StatusBarPanels {

    override fun expandNotifications() = call("expandNotificationsPanel")

    override fun expandQuickSettings() = call("expandSettingsPanel")

    // "statusbar" is Context.STATUS_BAR_SERVICE, which is hidden.
    @SuppressLint("WrongConstant")
    private fun call(method: String): Boolean = try {
        val statusBar = context.getSystemService("statusbar")
        if (statusBar == null) {
            false
        } else {
            statusBar.javaClass.getMethod(method).invoke(statusBar)
            true
        }
    } catch (_: ReflectiveOperationException) {
        false
    } catch (_: SecurityException) {
        false
    } catch (_: RuntimeException) {
        false
    }
}
