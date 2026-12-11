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
import io.github.simplelauncher.apps.Browsers
import io.github.simplelauncher.apps.PinnedShortcuts
import io.github.simplelauncher.apps.isShortcut
import io.github.simplelauncher.apps.component
import io.github.simplelauncher.apps.userFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Everything the launcher can do *to* an app: launch it, show its info, uninstall it, run its shortcuts. */
class AppActions(
    private val context: Context,
    private val launcherApps: LauncherApps,
    private val pins: PinnedShortcuts,
    private val browsers: Browsers,
) : AppMenuActions {


    private val ioScope = CoroutineScope(Dispatchers.IO)
    private val userManager = context.getSystemService(UserManager::class.java)

    fun launch(key: AppKey, sourceBounds: Rect?) = guarded(key) {
        if (key.isShortcut) {
            pins.start(key, sourceBounds)
            onLaunched(key)
            return@guarded
        }
        val user = userManager.userFor(key) ?: throw ActivityNotFoundException()
        launcherApps.startMainActivity(key.component, user, sourceBounds, null)
        onLaunched(key)
    }

    /** Called after each successful launch (the drawer's recent/frequent row records it). */
    var onLaunched: (AppKey) -> Unit = {}

    override fun openAppInfo(key: AppKey) = guarded(key) {
        val user = userManager.userFor(key) ?: throw ActivityNotFoundException()
        launcherApps.startAppDetailsActivity(key.component, user, null, null)
    }

    /** System apps (unless updated) can't be uninstalled, so the menu hides the entry for them. */
    override fun canUninstall(key: AppKey): Boolean {
        if (key.isShortcut) return browsers.isBrowser(key.packageName)
        val user = userManager.userFor(key) ?: return false
        val info = runCatching { launcherApps.getApplicationInfo(key.packageName, 0, user) }.getOrNull() ?: return false
        val system = info.flags and ApplicationInfo.FLAG_SYSTEM != 0
        val updated = info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
        return !system || updated
    }

    override fun uninstall(key: AppKey) {
        if (key.isShortcut) {
            // Unpinning is a binder call and this runs from a click: keep it off the main thread.
            ioScope.launch { try { pins.unpin(key) } catch (_: RuntimeException) { } }
            return
        }
        uninstallPackage(key)
    }

    private fun uninstallPackage(key: AppKey) = guarded(key) {
        val user = userManager.userFor(key) ?: throw ActivityNotFoundException()
        val intent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", key.packageName, null))
            .putExtra(Intent.EXTRA_USER, user)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /** The app's shortcuts, as shown in its long-press menu. Empty unless we are the default launcher. */
    override fun shortcuts(key: AppKey): List<ShortcutInfo> {
        if (key.isShortcut) return emptyList()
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

    override fun shortcutIcon(shortcut: ShortcutInfo) =
        runCatching {
            launcherApps.getShortcutIconDrawable(shortcut, context.resources.displayMetrics.densityDpi)
        }.getOrNull()

    override fun startShortcut(shortcut: ShortcutInfo) = guarded(null) {
        launcherApps.startShortcut(shortcut, null, null)
    }

    private inline fun guarded(key: AppKey?, block: () -> Unit) {
        try {
            block()
        } catch (_: ActivityNotFoundException) {
            notAvailable(key)
        } catch (_: SecurityException) {
            notAvailable(key)
        } catch (_: IllegalStateException) {
            notAvailable(key)
        }
    }

    private fun notAvailable(key: AppKey?) {
        // A pinned shortcut may carry the reason it is disabled.
        val reason = key?.takeIf { it.isShortcut }
            ?.let { runCatching { pins.info(it)?.disabledMessage }.getOrNull() }
            ?.takeIf { it.isNotBlank() }
        if (reason != null) Toast.makeText(context, reason, Toast.LENGTH_SHORT).show()
        else Toast.makeText(context, R.string.error_app_not_available, Toast.LENGTH_SHORT).show()
    }

    private companion object {
        const val MAX_SHORTCUTS = 5
    }
}
