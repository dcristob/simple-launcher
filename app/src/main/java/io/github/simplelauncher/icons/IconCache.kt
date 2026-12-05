package io.github.simplelauncher.icons

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.os.UserManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.apps.component
import io.github.simplelauncher.apps.userFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/** Loads app icons (badged for work profile) once and keeps them in memory. */
class IconCache(context: Context, private val launcherApps: LauncherApps) {

    private val userManager = context.getSystemService(UserManager::class.java)
    private val iconSizePx = (context.resources.displayMetrics.density * ICON_SIZE_DP).toInt()

    private val store = IconStore<ImageBitmap>(
        maxSize = (Runtime.getRuntime().maxMemory() / 1024 / 8).toInt(),
        sizeOf = { it.width * it.height * 4 / 1024 },
        load = { key -> withContext(Dispatchers.Default) { load(key)?.asImageBitmap() } },
    )

    /** Bumps whenever icons are invalidated; include it in UI keys to refresh visible icons. */
    val version: StateFlow<Int> get() = store.version

    /** The cached icon, if any, without loading. Lets tiles render their first frame with an icon. */
    fun peek(key: AppKey): ImageBitmap? = store.peek(key)

    /** The app's icon, or null if the app can't be resolved right now (never cached). */
    suspend fun get(key: AppKey): ImageBitmap? = store.get(key)

    fun invalidate(packageName: String) = store.invalidate(packageName)

    fun clear() = store.clear()

    private fun load(key: AppKey): Bitmap? {
        val user = userManager.userFor(key) ?: return null
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(key.component)
        val info = runCatching { launcherApps.resolveActivity(intent, user) }.getOrNull() ?: return null
        return info.getBadgedIcon(0).toBitmap(iconSizePx, iconSizePx)
    }

    private companion object {
        /** Rendered a bit larger than displayed so icons stay crisp when the size setting grows. */
        const val ICON_SIZE_DP = 64
    }
}
