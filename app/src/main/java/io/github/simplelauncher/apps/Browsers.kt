package io.github.simplelauncher.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import java.util.concurrent.atomic.AtomicInteger

/** The packages that can open a web link; their pinned shortcuts are shown as web apps. */
class Browsers(private val context: Context) {
    @Volatile
    private var cache: Set<String>? = null

    /** Bumped by [invalidate]; a set computed across a bump is used once but not cached. */
    private val generation = AtomicInteger()

    fun isBrowser(packageName: String): Boolean = (cache ?: load()).contains(packageName)

    /** Forgets the cached set, e.g. after a package was installed or removed. */
    fun invalidate() {
        generation.incrementAndGet()
        cache = null
    }

    private fun load(): Set<String> {
        val started = generation.get()
        val set = compute()
        if (generation.get() == started) {
            cache = set
            // An invalidate between the check and the store: drop what was just stored.
            if (generation.get() != started) cache = null
        }
        return set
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
