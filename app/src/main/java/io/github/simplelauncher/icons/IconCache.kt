package io.github.simplelauncher.icons

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Process
import android.os.UserManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import io.github.simplelauncher.apps.AppCustomization
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.apps.CustomIconFiles
import io.github.simplelauncher.apps.IconOverride
import io.github.simplelauncher.apps.PinnedShortcuts
import io.github.simplelauncher.apps.component
import io.github.simplelauncher.apps.isShortcut
import io.github.simplelauncher.apps.userFor
import io.github.simplelauncher.settings.IconSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** What [IconCache] needs from icon packs; [IconPacks] on a device, a fake in tests. */
interface IconPackSource {
    fun filter(packageName: String): AppFilter?
    fun drawable(packageName: String, name: String): Drawable?
    fun invalidate(packageName: String)
}

/** The system's own icon for an app, and the work-profile badge. */
interface SystemIcons {
    fun icon(key: AppKey): Drawable?
    fun badge(bitmap: Bitmap, key: AppKey): Bitmap
}

/**
 * App icons, rendered once and kept in memory: from the app's override, the icon pack or the
 * system, shaped and sized per [settings], badged for the work profile. Loads wait until [settings]
 * and [overrides] are known (null = not read yet), so the first frame never shows the wrong icons.
 * A settings change reloads every icon once; an override change reloads that app's icon only.
 */
class IconCache(
    private val density: Float,
    private val packs: IconPackSource,
    private val files: CustomIconFiles?,
    private val settings: StateFlow<IconSettings?>,
    private val overrides: StateFlow<Map<AppKey, AppCustomization>?>,
    scope: CoroutineScope,
    private val system: SystemIcons,
) {
    private val store = IconStore<ImageBitmap>(
        maxSize = (Runtime.getRuntime().maxMemory() / 1024 / 8).toInt(),
        sizeOf = { it.width * it.height * 4 / 1024 },
        load = { key -> withContext(Dispatchers.Default) { load(key)?.asImageBitmap() } },
    )

    init {
        scope.launch {
            var last = settings.value
            settings.collect { if (it != last) { if (last != null) store.clear(); last = it } }
        }
        scope.launch {
            var last = overrides.value
            overrides.collect { now ->
                val before = last
                last = now
                if (before == null || now == null || before === now) return@collect
                (before.keys + now.keys).filter { before[it]?.icon != now[it]?.icon }.forEach(store::invalidate)
            }
        }
    }

    /** Bumps whenever icons are invalidated; include it in UI keys to refresh visible icons. */
    val version: StateFlow<Int> get() = store.version

    /** The cached icon, if any, without loading. Lets tiles render their first frame with an icon. */
    fun peek(key: AppKey): ImageBitmap? = store.peek(key)

    /** The app's icon, or null if the app can't be resolved right now (never cached). */
    suspend fun get(key: AppKey): ImageBitmap? = store.get(key)

    fun invalidate(packageName: String) = store.invalidate(packageName)

    fun clear() = store.clear()

    /** A package changed: if it is an icon pack in use, every icon may change; else only its own. */
    fun onPackageChanged(packageName: String) {
        val usedPack = settings.value?.pack == packageName ||
            overrides.value?.values?.any { (it.icon as? IconOverride.Pack)?.packageName == packageName } == true
        // Any pack read earlier (selected before, browsed in Edit) must be read again; unread ones cost nothing.
        packs.invalidate(packageName)
        if (usedPack) {
            store.clear()
        } else {
            store.invalidate(packageName)
            // Folder icons may come from any pack: they are few, so they all reload.
            store.invalidate(FOLDER_PACKAGE)
        }
    }

    private suspend fun load(key: AppKey): Bitmap? {
        if (key.packageName == FOLDER_PACKAGE) return loadFolder(key)
        val s = settings.filterNotNull().first()
        val custom = overrides.filterNotNull().first()[key]
        val size = (density * ICON_SIZE_DP * maxOf(100, s.sizePercent) / 100).toInt().coerceAtLeast(1)
        val filter = s.pack?.let { runCatching { packs.filter(it) }.getOrNull() }
        for (source in iconSources(key, custom?.icon, s.pack, filter)) {
            val bitmap = runCatching { render(source, key, size, s, filter) }.getOrNull() ?: continue
            return system.badge(bitmap, key)
        }
        return null
    }

    /** A folder's custom icon (an image or a pack drawable), shaped like app icons; null if it can't be loaded. */
    private suspend fun loadFolder(key: AppKey): Bitmap? {
        val s = settings.filterNotNull().first()
        val size = (density * ICON_SIZE_DP * maxOf(100, s.sizePercent) / 100).toInt().coerceAtLeast(1)
        val source = when (val icon = folderOverride(key) ?: return null) {
            is IconOverride.Image -> IconSource.File(icon.file)
            is IconOverride.Pack -> IconSource.PackDrawable(icon.packageName, icon.drawable)
        }
        return runCatching { render(source, key, size, s, null) }.getOrNull()
    }

    private fun render(source: IconSource, key: AppKey, size: Int, s: IconSettings, filter: AppFilter?): Bitmap? = when (source) {
        is IconSource.File -> files?.file(source.name)?.let { BitmapFactory.decodeFile(it.path) }
            ?.let { IconRenderer.render(BitmapDrawable(null, it), size, s.shape) }
        is IconSource.PackDrawable -> packs.drawable(source.packageName, source.drawable)?.let { IconRenderer.render(it, size, s.shape) }
        is IconSource.System -> system.icon(key)?.let { icon ->
            val pack = source.wrapWith
            if (pack == null || filter == null || filter.backs.isEmpty()) {
                IconRenderer.render(icon, size, s.shape)
            } else {
                val back = filter.backs[abs(key.component.hashCode() % filter.backs.size)]
                IconRenderer.wrap(
                    icon = icon,
                    back = packs.drawable(pack, back),
                    mask = filter.mask?.let { packs.drawable(pack, it) },
                    upon = filter.upon?.let { packs.drawable(pack, it) },
                    scale = filter.scale,
                    sizePx = size,
                )
            }
        }
    }

    companion object {
        /** The made-up package of folder icon keys (never a real package name: it starts with a NUL). */
        private const val FOLDER_PACKAGE = "\u0000folder"

        /**
         * The cache key of a folder's custom [icon]. It is the icon itself, so a new icon is a new key and
         * nothing needs invalidating (old ones age out), and folders with the same icon share it.
         */
        fun folderKey(icon: IconOverride): AppKey = AppKey(
            FOLDER_PACKAGE,
            when (icon) {
                is IconOverride.Pack -> "P\t${icon.packageName}\t${icon.drawable}"
                is IconOverride.Image -> "F\t${icon.file}"
            },
            -1,
        )

        private fun folderOverride(key: AppKey): IconOverride? {
            val parts = key.className.split('\t')
            return when {
                parts.size == 3 && parts[0] == "P" -> IconOverride.Pack(parts[1], parts[2])
                parts.size == 2 && parts[0] == "F" -> IconOverride.Image(parts[1])
                else -> null
            }
        }

        /** Rendered a bit larger than displayed so icons stay crisp; scaled up with the size setting. */
        const val ICON_SIZE_DP = 64
    }
}

/** System icons through [LauncherApps], badged with the work-profile badge where it applies. */
class AndroidSystemIcons(
    private val context: Context,
    private val launcherApps: LauncherApps,
    private val pins: PinnedShortcuts,
) : SystemIcons {
    private val userManager = context.getSystemService(UserManager::class.java)

    override fun icon(key: AppKey): Drawable? {
        if (key.isShortcut) return pins.icon(key, context.resources.displayMetrics.densityDpi)
        val user = userManager.userFor(key) ?: return null
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(key.component)
        val info = runCatching { launcherApps.resolveActivity(intent, user) }.getOrNull() ?: return null
        return info.getIcon(0)
    }

    override fun badge(bitmap: Bitmap, key: AppKey): Bitmap {
        val user = userManager.userFor(key) ?: return bitmap
        if (user == Process.myUserHandle()) return bitmap
        val badged = context.packageManager.getUserBadgedIcon(BitmapDrawable(context.resources, bitmap), user)
        return badged.toBitmap(bitmap.width, bitmap.height)
    }
}
