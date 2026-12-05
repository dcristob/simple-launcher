package io.github.simplelauncher.icons

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.apps.AppCustomization
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.apps.IconOverride
import io.github.simplelauncher.settings.IconSettings
import io.github.simplelauncher.settings.IconShape
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IconCacheTest {

    private val k1 = AppKey("com.a", "com.a.Main", 0)
    private val k2 = AppKey("com.b", "com.b.Main", 0)

    private class FakePacks : IconPackSource {
        var filters = mutableMapOf<String, AppFilter>()
        var drawables = mutableMapOf<Pair<String, String>, Drawable?>()
        val invalidated = mutableListOf<String>()
        override fun filter(packageName: String) = filters[packageName]
        var drawableCalls = 0
        override fun drawable(packageName: String, name: String) = drawables[packageName to name].also { drawableCalls++ }
        override fun invalidate(packageName: String) {
            invalidated += packageName
        }
    }

    private class FakeSystem : SystemIcons {
        val loads = mutableMapOf<AppKey, Int>()
        override fun icon(key: AppKey): Drawable {
            loads[key] = (loads[key] ?: 0) + 1
            return ColorDrawable(Color.RED)
        }
        val badged = mutableListOf<AppKey>()
        override fun badge(bitmap: Bitmap, key: AppKey) = bitmap.also { badged += key }
    }

    private val packs = FakePacks()
    private val system = FakeSystem()
    private val settings = MutableStateFlow<IconSettings?>(IconSettings())
    private val overrides = MutableStateFlow<Map<AppKey, AppCustomization>?>(emptyMap())

    private fun TestScope.cache() = IconCache(1f, packs, null, settings, overrides, backgroundScope, system).also { runCurrent() }

    @Test fun sameSettingsDoNotClear() = runTest {
        val cache = cache()
        cache.get(k1)
        settings.value = IconSettings(null, IconShape.SYSTEM, 100)
        runCurrent()
        assertEquals(0, cache.version.value)
        cache.get(k1)
        assertEquals(1, system.loads[k1])
    }

    @Test fun shapeChangeClears() = runTest {
        val cache = cache()
        cache.get(k1)
        settings.value = IconSettings(shape = IconShape.CIRCLE)
        runCurrent()
        assertEquals(1, cache.version.value)
        cache.get(k1)
        assertEquals(2, system.loads[k1])
    }

    @Test fun labelChangeKeepsIcons() = runTest {
        val cache = cache()
        cache.get(k1)
        overrides.value = mapOf(k1 to AppCustomization(k1, label = "New"))
        runCurrent()
        assertEquals(0, cache.version.value)
        cache.get(k1)
        assertEquals(1, system.loads[k1])
    }

    @Test fun overrideChangeInvalidatesOneKey() = runTest {
        val cache = cache()
        cache.get(k1)
        cache.get(k2)
        overrides.value = mapOf(k1 to AppCustomization(k1, icon = IconOverride.Pack("p", "missing")))
        runCurrent()
        cache.get(k1)
        cache.get(k2)
        assertEquals(2, system.loads[k1])
        assertEquals(1, system.loads[k2])
    }

    @Test fun packRemovedClearsCache() = runTest {
        settings.value = IconSettings(pack = "g")
        val cache = cache()
        cache.get(k1)
        cache.onPackageChanged("g")
        assertEquals(listOf("g"), packs.invalidated)
        assertEquals(1, cache.version.value)
    }

    /** A pack read earlier (selected before, or browsed in Edit) is re-read after it updates. */
    @Test fun unusedPackChangeForgetsItsMappings() = runTest {
        val cache = cache()
        cache.get(k1)
        cache.onPackageChanged("other.pack")
        assertEquals(listOf("other.pack"), packs.invalidated)
        cache.get(k1)
        assertEquals(1, system.loads[k1])
    }

    /** A work-profile twin keeps its badge whether its icon comes from a pack, an image or the system. */
    @Test fun everySourceIsBadged() = runTest {
        val work = AppKey("com.a", "com.a.Main", 10)
        val image = AppKey("com.b", "com.b.Main", 10)
        val plain = AppKey("com.c", "com.c.Main", 10)
        packs.filters["g"] = AppFilter(mapOf("com.a/com.a.Main" to "a"), emptyList(), null, null, 1f)
        packs.drawables["g" to "a"] = ColorDrawable(Color.GREEN)
        settings.value = IconSettings(pack = "g")
        val dir = java.nio.file.Files.createTempDirectory("icons").toFile()
        val files = io.github.simplelauncher.apps.CustomIconFiles(dir)
        val bmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        val name = files.import(java.io.ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray().inputStream())!!
        overrides.value = mapOf(image to AppCustomization(image, icon = IconOverride.Image(name)))
        val cache = IconCache(1f, packs, files, settings, overrides, backgroundScope, system).also { runCurrent() }
        cache.get(work)
        cache.get(image)
        cache.get(plain)
        assertEquals(listOf(work, image, plain), system.badged)
        assertEquals(setOf(plain), system.loads.keys)
        dir.deleteRecursively()
    }

    @Test fun folderIconCachedOnce() = runTest {
        packs.drawables["g" to "f"] = ColorDrawable(Color.GREEN)
        packs.drawables["g" to "h"] = ColorDrawable(Color.BLUE)
        val cache = cache()
        assertNotNull(cache.get(IconCache.folderKey(IconOverride.Pack("g", "f"))))
        assertNotNull(cache.get(IconCache.folderKey(IconOverride.Pack("g", "f"))))
        assertEquals(1, packs.drawableCalls)
        assertNotNull(cache.get(IconCache.folderKey(IconOverride.Pack("g", "h"))))
        assertEquals(2, packs.drawableCalls)
        assertTrue(system.loads.isEmpty())
        assertTrue(system.badged.isEmpty())
    }

    @Test fun brokenFolderIconIsNull() = runTest {
        val cache = cache()
        assertEquals(null, cache.get(IconCache.folderKey(IconOverride.Pack("g", "missing"))))
        assertTrue(system.loads.isEmpty())
    }

    @Test fun missingDrawableFallsThrough() = runTest {
        packs.filters["g"] = AppFilter(mapOf("com.a/com.a.Main" to "a"), emptyList(), null, null, 1f)
        packs.drawables["g" to "a"] = null
        settings.value = IconSettings(pack = "g")
        val cache = cache()
        assertNotNull(cache.get(k1))
        assertEquals(1, system.loads[k1])
    }

    @Test fun waitsForSettingsBeforeLoading() = runTest {
        settings.value = null
        val cache = cache()
        val pending = backgroundScope.async { cache.get(k1) }
        runCurrent()
        assertTrue(system.loads.isEmpty())
        settings.value = IconSettings()
        assertNotNull(pending.await())
    }
}
