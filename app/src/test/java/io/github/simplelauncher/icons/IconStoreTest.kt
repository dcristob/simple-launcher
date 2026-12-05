package io.github.simplelauncher.icons

import io.github.simplelauncher.apps.AppKey
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IconStoreTest {

    private val key = AppKey("com.x", "com.x.Main", 0)

    @Test
    fun missingIconIsNotCached() = runTest {
        var calls = 0
        val store = IconStore<String> { calls++; if (calls == 1) null else "icon" }
        assertNull(store.get(key))
        assertEquals("icon", store.get(key))
        assertEquals(2, calls)
    }

    @Test
    fun loadedIconIsCached() = runTest {
        var calls = 0
        val store = IconStore<String> { calls++; "icon" }
        store.get(key)
        store.get(key)
        assertEquals(1, calls)
    }

    @Test
    fun invalidateDuringLoadDropsStaleResult() = runTest {
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val store = IconStore<String> { calls++; if (calls == 1) { gate.await(); "old" } else "new" }
        val inFlight = async { store.get(key) }
        testScheduler.runCurrent()
        store.invalidate("com.x")
        gate.complete(Unit)
        inFlight.await()
        assertEquals("new", store.get(key))
    }

    @Test
    fun invalidateBumpsVersion() = runTest {
        val store = IconStore<String> { "icon" }
        val before = store.version.value
        store.invalidate("com.x")
        assertEquals(before + 1, store.version.value)
        store.clear()
        assertEquals(before + 2, store.version.value)
    }

    @Test
    fun peekReturnsCachedWithoutLoading() = runTest {
        val store = IconStore<String> { "icon" }
        assertNull(store.peek(key))
        store.get(key)
        assertEquals("icon", store.peek(key))
    }

    @Test
    fun invalidateKeyOnlyThatKey() = runTest {
        val other = AppKey("com.x", "com.x.Other", 0)
        val calls = mutableMapOf<AppKey, Int>()
        val store = IconStore<String> { k -> calls[k] = (calls[k] ?: 0) + 1; "icon" }
        store.get(key)
        store.get(other)
        store.invalidate(key)
        store.get(key)
        store.get(other)
        assertEquals(2, calls[key])
        assertEquals(1, calls[other])
    }

    @Test
    fun loadsOncePerKey() = runTest {
        var calls = 0
        val store = IconStore<String> { calls++; "icon" }
        repeat(3) { store.get(key) }
        assertEquals(1, calls)
    }
}
