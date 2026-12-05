package io.github.simplelauncher.icons

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Xml
import androidx.core.content.res.ResourcesCompat
import io.github.simplelauncher.apps.AppKey
import java.text.Collator
import java.util.concurrent.ConcurrentHashMap

data class IconPackInfo(val packageName: String, val label: String)

/**
 * Installed ADW/Nova-standard icon packs. A pack's `appfilter.xml` is parsed once and kept until
 * [invalidate] (its package changed). Every call tolerates a pack that vanished or is broken.
 */
class IconPacks(
    context: Context,
    /** Reads a pack's mappings; replaceable in tests. */
    private val load: ((String) -> AppFilter?)? = null,
) : IconPackSource {

    private val pm = context.packageManager
    private val densityDpi = context.resources.displayMetrics.densityDpi
    private val filters = ConcurrentHashMap<String, AppFilter>()
    private val locks = ConcurrentHashMap<String, Any>()
    /** Bumped by [invalidate], so a read that was running when the pack changed isn't kept. */
    private val generations = ConcurrentHashMap<String, Int>()

    /** Packs declaring either standard action, once each, sorted by name. Blocking. */
    fun installed(): List<IconPackInfo> {
        val collator = Collator.getInstance()
        return ACTIONS
            .flatMap { action -> runCatching { pm.queryIntentActivities(Intent(action), 0) }.getOrDefault(emptyList()) }
            .distinctBy { it.activityInfo.packageName }
            .map { IconPackInfo(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .sortedWith(compareBy<IconPackInfo, String>(collator) { it.label }.thenBy { it.packageName })
    }

    /**
     * The pack's mappings, or null if it isn't installed or can't be read right now. Blocking the
     * first time. Each pack is parsed by one caller while the others wait (a big pack's file is
     * several MB), and only a successful read is kept, so a failure is retried later.
     */
    override fun filter(packageName: String): AppFilter? {
        filters[packageName]?.let { return it }
        val lock = locks.computeIfAbsent(packageName) { Any() }
        return synchronized(lock) {
            filters[packageName]?.let { return it }
            val generation = generations[packageName] ?: 0
            val read = (load ?: ::loadFilter)(packageName) ?: return null
            // Kept only if the pack didn't change while it was being read; this caller still gets it.
            if ((generations[packageName] ?: 0) == generation) filters[packageName] = read
            read
        }
    }

    override fun invalidate(packageName: String) {
        generations.merge(packageName, 1, Int::plus)
        filters.remove(packageName)
    }

    /** One of the pack's drawables, or null if it doesn't exist or can't be loaded. Blocking. */
    override fun drawable(packageName: String, name: String): Drawable? = runCatching {
        val res = resources(packageName) ?: return null
        val id = res.getIdentifier(name, "drawable", packageName).takeIf { it != 0 }
            ?: res.getIdentifier(name, "mipmap", packageName).takeIf { it != 0 }
            ?: return null
        ResourcesCompat.getDrawableForDensity(res, id, densityDpi, null)
    }.getOrNull()

    /** Every drawable the pack offers for manual picking: its `drawable.xml`, else its mapped drawables. */
    fun drawableNames(packageName: String): List<String> {
        val res = resources(packageName) ?: return emptyList()
        val listed = runCatching {
            val id = res.getIdentifier("drawable", "xml", packageName)
            if (id == 0) null else res.getXml(id).use(IconPackParser::parseDrawableList)
        }.getOrNull()
        return listed?.takeIf { it.isNotEmpty() } ?: filter(packageName)?.icons?.values?.distinct()?.sorted().orEmpty()
    }

    /** The pack's own drawable for [key], if it themes that app. */
    fun matchFor(packageName: String, key: AppKey): String? = filter(packageName)?.drawableFor(key.packageName, key.className)

    private fun resources(packageName: String): Resources? =
        runCatching { pm.getResourcesForApplication(packageName) }.getOrNull()

    /** Null when the file exists but couldn't be read; [AppFilter.EMPTY] when the pack has none. */
    private fun loadFilter(packageName: String): AppFilter? {
        val res = resources(packageName) ?: return null
        val id = res.getIdentifier("appfilter", "xml", packageName)
        if (id != 0) return runCatching { res.getXml(id).use(IconPackParser::parseAppFilter) }.getOrNull()
        val stream = runCatching { res.assets.open("appfilter.xml") }.getOrNull() ?: return AppFilter.EMPTY
        return runCatching {
            stream.use { IconPackParser.parseAppFilter(Xml.newPullParser().apply { setInput(it, null) }) }
        }.getOrNull()
    }

    private companion object {
        val ACTIONS = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME")
    }
}
