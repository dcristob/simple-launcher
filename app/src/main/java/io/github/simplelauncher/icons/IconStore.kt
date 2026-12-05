package io.github.simplelauncher.icons

import androidx.collection.LruCache
import io.github.simplelauncher.apps.AppKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Platform-independent icon cache. Missing icons (null loads) are never cached, and a load that
 * was invalidated while in flight is discarded instead of re-caching a stale icon. [version] bumps
 * on every invalidation so the UI can re-request icons that are on screen.
 */
class IconStore<V : Any>(
    maxSize: Int = 256,
    private val sizeOf: (V) -> Int = { 1 },
    private val load: suspend (AppKey) -> V?,
) {
    private val lock = Any()
    private val generations = HashMap<String, Long>()
    private val keyGenerations = HashMap<AppKey, Long>()
    private val cache = object : LruCache<AppKey, V>(maxSize) {
        override fun sizeOf(key: AppKey, value: V): Int = this@IconStore.sizeOf(value)
    }

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    fun peek(key: AppKey): V? = cache[key]

    suspend fun get(key: AppKey): V? {
        cache[key]?.let { return it }
        val token = synchronized(lock) { tokenFor(key) }
        val value = load(key) ?: return null
        synchronized(lock) {
            if (tokenFor(key) == token) cache.put(key, value)
        }
        return value
    }

    fun invalidate(packageName: String) {
        synchronized(lock) {
            generations[packageName] = (generations[packageName] ?: 0L) + 1
            cache.snapshot().keys.filter { it.packageName == packageName }.forEach { cache.remove(it) }
        }
        _version.value++
    }

    /** Forgets one app's icon (its override changed). */
    fun invalidate(key: AppKey) {
        synchronized(lock) {
            keyGenerations[key] = (keyGenerations[key] ?: 0L) + 1
            cache.remove(key)
        }
        _version.value++
    }

    fun clear() {
        synchronized(lock) {
            globalGeneration++
            cache.evictAll()
        }
        _version.value++
    }

    private var globalGeneration = 0L

    private fun tokenFor(key: AppKey) =
        Triple(globalGeneration, generations[key.packageName] ?: 0L, keyGenerations[key] ?: 0L)
}
