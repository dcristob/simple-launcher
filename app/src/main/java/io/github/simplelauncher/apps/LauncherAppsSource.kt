package io.github.simplelauncher.apps

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import io.github.simplelauncher.layout.AppPresence
import android.os.UserHandle
import android.os.UserManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/** [AppSource] backed by [LauncherApps], covering every user profile (personal and work). */
class LauncherAppsSource(
    private val context: Context,
    private val pins: PinnedShortcuts,
    private val browsers: Browsers,
) : AppSource {

    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)

    override fun loadApps(): List<AppInfo> =
        loadActivities() + pinnedApps(pins.all(), browsers::isBrowser)

    private fun loadActivities(): List<AppInfo> =
        userManager.userProfiles.flatMap { user ->
            val serial = userManager.getSerialNumberForUser(user)
            launcherApps.getActivityList(null, user).map { info ->
                AppInfo(
                    key = AppKey(info.componentName.packageName, info.componentName.className, serial),
                    label = info.label.toString(),
                )
            }
        }

    override fun changes(): Flow<String?> = merge(packageChanges(), pins.changes().map<String, String?> { it })

    private fun packageChanges(): Flow<String?> = callbackFlow {
        val callback = object : LauncherApps.Callback() {
            override fun onPackageAdded(packageName: String, user: UserHandle) { browsers.invalidate(); trySend(packageName) }
            override fun onPackageRemoved(packageName: String, user: UserHandle) { browsers.invalidate(); trySend(packageName) }
            override fun onPackageChanged(packageName: String, user: UserHandle) { browsers.invalidate(); trySend(packageName) }
            override fun onPackagesAvailable(packageNames: Array<String>, user: UserHandle, replacing: Boolean) {
                browsers.invalidate()
                packageNames.forEach { trySend(it) }
            }
            override fun onPackagesUnavailable(packageNames: Array<String>, user: UserHandle, replacing: Boolean) {
                browsers.invalidate()
                packageNames.forEach { trySend(it) }
            }
            override fun onPackagesSuspended(packageNames: Array<String>, user: UserHandle) {
                browsers.invalidate()
                packageNames.forEach { trySend(it) }
            }
            override fun onPackagesUnsuspended(packageNames: Array<String>, user: UserHandle) {
                browsers.invalidate()
                packageNames.forEach { trySend(it) }
            }
        }
        launcherApps.registerCallback(callback)

        val profileReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { browsers.invalidate(); trySend(null) }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_ADDED)
            addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
        }
        ContextCompat.registerReceiver(context, profileReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        awaitClose {
            launcherApps.unregisterCallback(callback)
            context.unregisterReceiver(profileReceiver)
        }
    }

    override fun removals(): Flow<PackageRemoval> = callbackFlow {
        val callback = object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: UserHandle) {
                trySend(PackageRemoval(packageName, userManager.getSerialNumberForUser(user)))
            }
            override fun onPackageAdded(packageName: String, user: UserHandle) = Unit
            override fun onPackageChanged(packageName: String, user: UserHandle) = Unit
            override fun onPackagesAvailable(packageNames: Array<String>, user: UserHandle, replacing: Boolean) = Unit
            override fun onPackagesUnavailable(packageNames: Array<String>, user: UserHandle, replacing: Boolean) = Unit
        }
        launcherApps.registerCallback(callback)
        awaitClose { launcherApps.unregisterCallback(callback) }
    }

    override fun presence(key: AppKey): AppPresence {
        if (key.isShortcut) {
            val lookup = pins.lookup(key)
            if (lookup is PinLookup.Found && !lookup.shortcut.enabled) pins.unpin(key)
            return shortcutPresence(lookup)
        }
        val user = userManager.getUserForSerialNumber(key.userSerial) ?: return AppPresence.Missing
        if (userManager.isQuietModeEnabled(user) || !userManager.isUserUnlocked(user)) return AppPresence.Unknown
        val activities = runCatching { launcherApps.getActivityList(key.packageName, user) }.getOrNull()
            ?: return AppPresence.Unknown
        if (activities.any { it.componentName.className == key.className }) return AppPresence.Present
        activities.firstOrNull()?.let {
            return AppPresence.Moved(AppKey(key.packageName, it.componentName.className, key.userSerial))
        }
        val installed = try {
            launcherApps.getApplicationInfo(key.packageName, 0, user)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: RuntimeException) {
            return AppPresence.Unknown
        }
        return if (installed) AppPresence.Unknown else AppPresence.Missing
    }
}
