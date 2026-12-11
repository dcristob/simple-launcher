package io.github.simplelauncher.apps

/**
 * Identifies one launchable activity for one user profile. A package can expose several launcher
 * activities, and the same app can exist in the personal and work profiles, so the package name
 * alone is never a key.
 */
data class AppKey(val packageName: String, val className: String, val userSerial: Long) {

    fun flatten(): String = "$packageName/$className#$userSerial"

    companion object {
        private val PATTERN = Regex("""^([^/#]+)/([^/#]+)#(-?\d+)$""")

        fun unflatten(s: String): AppKey? {
            val m = PATTERN.matchEntire(s) ?: return null
            val (pkg, cls, user) = m.destructured
            return AppKey(pkg, cls, user.toLongOrNull() ?: return null)
        }
    }
}

/**
 * A launchable app as the launcher shows it: [label] is the user's name for it if they renamed it,
 * else [systemLabel]. [hidden] apps are left out of the drawer and its search. Apps not [inDrawer]
 * (pinned shortcuts of non-browser apps) only ever show where they are placed on home.
 */
data class AppInfo(
    val key: AppKey,
    val label: String,
    val systemLabel: String = label,
    val hidden: Boolean = false,
    val inDrawer: Boolean = true,
)
