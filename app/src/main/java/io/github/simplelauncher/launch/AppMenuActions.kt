package io.github.simplelauncher.launch

import android.content.pm.ShortcutInfo
import android.graphics.drawable.Drawable
import io.github.simplelauncher.apps.AppKey

/** What the long-press app menu asks of [AppActions]; a seam so the menu can be tested without Android services. */
interface AppMenuActions {
    fun shortcuts(key: AppKey): List<ShortcutInfo>
    fun shortcutIcon(shortcut: ShortcutInfo): Drawable?
    fun startShortcut(shortcut: ShortcutInfo)
    fun canUninstall(key: AppKey): Boolean
    fun openAppInfo(key: AppKey)
    fun uninstall(key: AppKey)
}
