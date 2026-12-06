package io.github.simplelauncher.backup

import android.content.Context
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Process
import android.os.UserManager

/** This install's user profiles: serial ↔ kind. Serials are per install; a backup stores kinds. */
class ProfileMap(private val kinds: Map<Long, ProfileKind>) {

    fun kindOf(serial: Long): ProfileKind? = kinds[serial]

    /** The profile of [kind] here (the lowest serial if there are several), or null if there is none. */
    fun serialFor(kind: ProfileKind): Long? = kinds.filterValues { it == kind }.keys.minOrNull()
}

/**
 * The device's profiles as the launcher sees them. The own user is PERSONAL; on API 35+ a private
 * space is PRIVATE; every other profile (managed, clone, unknown) is WORK.
 */
fun androidProfileMap(context: Context): ProfileMap {
    val users = context.getSystemService(UserManager::class.java)
    val launcherApps = context.getSystemService(LauncherApps::class.java)
    val me = Process.myUserHandle()
    return ProfileMap(
        users.userProfiles.associate { user ->
            val kind = when {
                user == me -> ProfileKind.PERSONAL
                Build.VERSION.SDK_INT >= 35 &&
                    runCatching { launcherApps.getLauncherUserInfo(user)?.userType }.getOrNull() == UserManager.USER_TYPE_PROFILE_PRIVATE ->
                    ProfileKind.PRIVATE
                else -> ProfileKind.WORK
            }
            users.getSerialNumberForUser(user) to kind
        },
    )
}
