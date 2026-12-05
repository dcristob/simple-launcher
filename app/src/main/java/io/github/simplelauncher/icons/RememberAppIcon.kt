package io.github.simplelauncher.icons

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import io.github.simplelauncher.apps.AppKey

/** The app's icon: cached immediately if available, refreshed when the cache is invalidated. */
@Composable
fun rememberAppIcon(key: AppKey, cache: IconCache): State<ImageBitmap?> {
    val version by cache.version.collectAsState()
    return produceState(cache.peek(key), key, version) {
        cache.get(key)?.let { value = it }
    }
}
