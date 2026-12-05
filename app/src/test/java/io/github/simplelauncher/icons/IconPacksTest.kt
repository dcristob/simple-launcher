package io.github.simplelauncher.icons

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.apps.AppKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class IconPacksTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun pack(action: String, pkg: String, label: String) {
        val ri = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = pkg
                name = "$pkg.Theme"
                applicationInfo = ApplicationInfo().apply { packageName = pkg }
            }
            nonLocalizedLabel = label
        }
        shadowOf(context.packageManager).addResolveInfoForIntent(Intent(action), ri)
    }

    @Test fun discoversBothStandards() {
        pack("org.adw.launcher.THEMES", "c.pack", "Cee")
        pack("com.novalauncher.THEME", "c.pack", "Cee")
        pack("com.novalauncher.THEME", "b.pack", "Bee")
        pack("org.adw.launcher.THEMES", "a.pack", "Ay")
        assertEquals(
            listOf(IconPackInfo("a.pack", "Ay"), IconPackInfo("b.pack", "Bee"), IconPackInfo("c.pack", "Cee")),
            IconPacks(context).installed(),
        )
    }

    @Test fun missingPackHasNoFilter() {
        val packs = IconPacks(context)
        assertNull(packs.filter("not.installed"))
        assertNull(packs.drawable("not.installed", "x"))
        assertEquals(emptyList<String>(), packs.drawableNames("not.installed"))
        assertNull(packs.matchFor("not.installed", AppKey("a", "a.Main", 0)))
    }

    /** A pack updated while it was being parsed: the old parse isn't kept, the next call reads it again. */
    @Test fun invalidateDuringParseDropsStaleResult() {
        val started = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        var loads = 0
        val packs = IconPacks(context) {
            loads++
            if (loads == 1) {
                started.countDown()
                release.await()
            }
            AppFilter(mapOf("a/a.Main" to "v$loads"), emptyList(), null, null, 1f)
        }
        val first = Thread { packs.filter("p") }.apply { start() }
        started.await()
        packs.invalidate("p")
        release.countDown()
        first.join()
        assertEquals("v2", packs.filter("p")?.drawableFor("a", "a.Main"))
        assertEquals(2, loads)
    }
}
