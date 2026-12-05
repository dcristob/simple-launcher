package io.github.simplelauncher.icons

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.os.UserManager
import androidx.collection.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.apps.component
import io.github.simplelauncher.apps.userFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Loads app icons (badged for work profile) once and keeps them in memory. */
class IconCache(context: Context, private val launcherApps: LauncherApps) {

    private val userManager = context.getSystemService(UserManager::class.java)
    private val iconSizePx = (context.resources.displayMetrics.density * ICON_SIZE_DP).toInt()

    private val cache = object : LruCache<AppKey, Bitmap>((Runtime.getRuntime().maxMemory() / 1024 / 8).toInt()) {
        override fun sizeOf(key: AppKey, value: Bitmap): Int = value.allocationByteCount / 1024
    }

    suspend fun get(key: AppKey): ImageBitmap {
        cache[key]?.let { return it.asImageBitmap() }
        val bitmap = withContext(Dispatchers.Default) { load(key) }
        cache.put(key, bitmap)
        return bitmap.asImageBitmap()
    }

    fun invalidate(packageName: String) {
        cache.snapshot().keys.filter { it.packageName == packageName }.forEach { cache.remove(it) }
    }

    fun clear() = cache.evictAll()

    private fun load(key: AppKey): Bitmap {
        val user = userManager.userFor(key) ?: return blank()
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(key.component)
        val info = runCatching { launcherApps.resolveActivity(intent, user) }.getOrNull() ?: return blank()
        return info.getBadgedIcon(0).toBitmap(iconSizePx, iconSizePx)
    }

    private fun blank(): Bitmap = createBitmap(iconSizePx, iconSizePx)

    private companion object {
        /** Rendered a bit larger than displayed so icons stay crisp when the size setting grows. */
        const val ICON_SIZE_DP = 64
    }
}
