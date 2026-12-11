package io.github.simplelauncher.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

/** The packages that can open a web link; their pinned shortcuts are shown as web apps. */
class Browsers(private val context: Context) {
    @Volatile
    private var cache: Set<String>? = null

    fun isBrowser(packageName: String): Boolean = (cache ?: compute().also { cache = it }).contains(packageName)

    /** Forgets the cached set, e.g. after a package was installed or removed. */
    fun invalidate() {
        cache = null
    }

    private fun compute(): Set<String> {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("http://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)
        return try {
            context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
                .mapNotNull { it.activityInfo?.packageName }
                .toSet()
        } catch (_: RuntimeException) {
            emptySet()
        }
    }
}
