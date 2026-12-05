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
}
