package io.github.simplelauncher.launch

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.net.Uri
import android.os.UserManager
import android.widget.Toast
import io.github.simplelauncher.R
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.apps.component
import io.github.simplelauncher.apps.userFor

/** Everything the launcher can do *to* an app: launch it, show its info, uninstall it, run its shortcuts. */
class AppActions(private val context: Context, private val launcherApps: LauncherApps) {

    private val userManager = context.getSystemService(UserManager::class.java)

    fun launch(key: AppKey, sourceBounds: Rect?) = guarded {
        val user = userManager.userFor(key) ?: throw ActivityNotFoundException()
        launcherApps.startMainActivity(key.component, user, sourceBounds, null)
        onLaunched(key)
    }

    /** Called after each successful launch (the drawer's recent/frequent row records it). */
    var onLaunched: (AppKey) -> Unit = {}

    fun openAppInfo(key: AppKey) = guarded {
        val user = userManager.userFor(key) ?: throw ActivityNotFoundException()
        launcherApps.startAppDetailsActivity(key.component, user, null, null)
    }

    /** System apps (unless updated) can't be uninstalled, so the menu hides the entry for them. */
    fun canUninstall(key: AppKey): Boolean {
        val user = userManager.userFor(key) ?: return false
        val info = runCatching { launcherApps.getApplicationInfo(key.packageName, 0, user) }.getOrNull() ?: return false
        val system = info.flags and ApplicationInfo.FLAG_SYSTEM != 0
        val updated = info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
        return !system || updated
    }

    fun uninstall(key: AppKey) = guarded {
        val user = userManager.userFor(key) ?: throw ActivityNotFoundException()
        val intent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", key.packageName, null))
            .putExtra(Intent.EXTRA_USER, user)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /** The app's shortcuts, as shown in its long-press menu. Empty unless we are the default launcher. */
    fun shortcuts(key: AppKey): List<ShortcutInfo> {
        if (!launcherApps.hasShortcutHostPermission()) return emptyList()
        val user = userManager.userFor(key) ?: return emptyList()
        val query = LauncherApps.ShortcutQuery()
            .setPackage(key.packageName)
            .setActivity(key.component)
            .setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED,
            )
        val all = runCatching { launcherApps.getShortcuts(query, user) }.getOrNull().orEmpty()
        return all
            .filter { it.isEnabled && (it.isDynamic || it.isDeclaredInManifest) }
            .sortedWith(compareBy({ !it.isDeclaredInManifest }, { it.rank }))
            .take(MAX_SHORTCUTS)
    }

    fun shortcutIcon(shortcut: ShortcutInfo) =
        runCatching {
            launcherApps.getShortcutIconDrawable(shortcut, context.resources.displayMetrics.densityDpi)
        }.getOrNull()

    fun startShortcut(shortcut: ShortcutInfo) = guarded {
        launcherApps.startShortcut(shortcut, null, null)
    }

    private inline fun guarded(block: () -> Unit) {
        try {
            block()
        } catch (_: ActivityNotFoundException) {
            notAvailable()
        } catch (_: SecurityException) {
            notAvailable()
        } catch (_: IllegalStateException) {
            notAvailable()
        }
    }

    private fun notAvailable() {
        Toast.makeText(context, R.string.error_app_not_available, Toast.LENGTH_SHORT).show()
    }

    private companion object {
        const val MAX_SHORTCUTS = 5
    }
}
