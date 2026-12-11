package io.github.simplelauncher.apps

import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.UserHandle
import android.os.UserManager
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.merge

/** Shortcuts pinned to this launcher, read through [LauncherApps]. Needs to be the default home app. */
class PinnedShortcuts(context: Context, private val launcherApps: LauncherApps) {
    private val userManager = context.getSystemService(UserManager::class.java)
    private val packageManager = context.packageManager

    /**
     * Packages that had a pinned shortcut in the last [all]; lets [changes] notice the last pin going
     * away. Replaced whole, never edited, so a reader never sees it half-filled.
     */
    @Volatile
    private var pinPackages: Set<String> = emptySet()

    private val manual = MutableSharedFlow<String>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    private fun usable(user: UserHandle): Boolean =
        !userManager.isQuietModeEnabled(user) && userManager.isUserUnlocked(user)

    private fun query(packageName: String?, ids: List<String>?, user: UserHandle): List<ShortcutInfo> {
        val q = LauncherApps.ShortcutQuery().setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
        packageName?.let { q.setPackage(it) }
        ids?.let { q.setShortcutIds(it) }
        return launcherApps.getShortcuts(q, user).orEmpty()
    }

    /** Every pinned shortcut across usable profiles; empty without host permission. */
    fun all(): List<PinnedShortcut> {
        if (!hasPermission()) {
            pinPackages = emptySet()
            return emptyList()
        }
        val result = ArrayList<PinnedShortcut>()
        for (user in userManager.userProfiles) {
            if (!usable(user)) continue
            val infos = try {
                query(null, null, user)
            } catch (_: SecurityException) {
                continue
            } catch (_: IllegalStateException) {
                continue
            }
            val serial = userManager.getSerialNumberForUser(user)
            for (info in infos) {
                val label = (info.shortLabel ?: info.longLabel)?.toString() ?: appLabel(info.`package`, user)
                result += PinnedShortcut(shortcutKey(info.`package`, info.id, serial), label, info.isEnabled)
            }
        }
        pinPackages = result.mapTo(HashSet()) { it.key.packageName }
        return result
    }

    /** The label of the app that published a pin without one, else its package name. */
    private fun appLabel(packageName: String, user: UserHandle): String =
        try {
            launcherApps.getApplicationInfo(packageName, 0, user).loadLabel(packageManager).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        } catch (_: RuntimeException) {
            packageName
        }

    private fun hasPermission(): Boolean =
        try {
            launcherApps.hasShortcutHostPermission()
        } catch (_: RuntimeException) {
            false
        }

    private fun infoOf(key: AppKey): PinLookup {
        val id = key.shortcutId ?: return PinLookup.NotPinned
        val user = userManager.getUserForSerialNumber(key.userSerial) ?: return PinLookup.NotPinned
        if (!usable(user)) return PinLookup.ProfileUnavailable
        if (!hasPermission()) return PinLookup.Failed
        return try {
            val info = query(key.packageName, listOf(id), user).firstOrNull { it.id == id }
            val label = (info?.shortLabel ?: info?.longLabel)?.toString()
            if (info == null) PinLookup.NotPinned
            else PinLookup.Found(PinnedShortcut(key, label.orEmpty(), info.isEnabled))
        } catch (_: SecurityException) {
            PinLookup.Failed
        } catch (_: IllegalStateException) {
            PinLookup.Failed
        }
    }

    fun lookup(key: AppKey): PinLookup = infoOf(key)

    /** The live [ShortcutInfo] for [key], or null when it is not pinned or cannot be read. */
    fun info(key: AppKey): ShortcutInfo? {
        val id = key.shortcutId ?: return null
        val user = userManager.getUserForSerialNumber(key.userSerial) ?: return null
        return try {
            query(key.packageName, listOf(id), user).firstOrNull { it.id == id }
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalStateException) {
            null
        }
    }

    fun icon(key: AppKey, densityDpi: Int): Drawable? {
        val info = info(key) ?: return null
        return try {
            launcherApps.getShortcutIconDrawable(info, densityDpi)
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalStateException) {
            null
        }
    }

    /** Starts the shortcut; throws like [LauncherApps.startShortcut] (also when it is no longer pinned). */
    fun start(key: AppKey, bounds: Rect?) {
        val info = info(key) ?: throw IllegalStateException("shortcut is not pinned")
        launcherApps.startShortcut(info, bounds, null)
    }

    /** Removes the pin of [key] by re-pinning the package's other pinned ids. */
    fun unpin(key: AppKey) {
        val id = key.shortcutId ?: return
        val user = userManager.getUserForSerialNumber(key.userSerial) ?: return
        try {
            val remaining = query(key.packageName, null, user).map { it.id }.filter { it != id }
            launcherApps.pinShortcuts(key.packageName, remaining, user)
        } catch (_: SecurityException) {
            return
        } catch (_: IllegalStateException) {
            return
        }
        manual.tryEmit(key.packageName)
    }

    /** Call after a pin request was accepted so the list refreshes. */
    fun accepted(packageName: String) {
        manual.tryEmit(packageName)
    }

    /** Package names whose pinned shortcuts may have changed. */
    fun changes(): Flow<String> = merge(manual, callbackFlow {
        val callback = object : LauncherApps.Callback() {
            override fun onShortcutsChanged(packageName: String, shortcuts: List<ShortcutInfo>, user: UserHandle) {
                if (shortcuts.any { it.isPinned } || packageName in pinPackages) trySend(packageName)
            }
            override fun onPackageRemoved(packageName: String, user: UserHandle) = Unit
            override fun onPackageAdded(packageName: String, user: UserHandle) = Unit
            override fun onPackageChanged(packageName: String, user: UserHandle) = Unit
            override fun onPackagesAvailable(packageNames: Array<String>, user: UserHandle, replacing: Boolean) = Unit
            override fun onPackagesUnavailable(packageNames: Array<String>, user: UserHandle, replacing: Boolean) = Unit
        }
        launcherApps.registerCallback(callback)
        awaitClose { launcherApps.unregisterCallback(callback) }
    })
}
