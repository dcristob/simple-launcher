package io.github.simplelauncher.search

import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class EngineLauncherTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val launcher = AndroidEngineLauncher(context)

    @Test fun linkIntentHasExpandedDataAndPackage() {
        val e = SearchEngines.DUCKDUCKGO.copy(packageName = "com.vivaldi.browser")
        val i = launcher.intentFor(e, "a b")
        assertEquals(Intent.ACTION_VIEW, i.action)
        assertEquals("https://duckduckgo.com/?q=a%20b", i.dataString)
        assertEquals("com.vivaldi.browser", i.`package`)
    }

    @Test fun appSearchIntentCarriesQuery() {
        val e = SearchEngine("Maps", EngineKind.APP_SEARCH, packageName = "com.maps")
        val i = launcher.intentFor(e, "ñ & x")
        assertEquals(Intent.ACTION_SEARCH, i.action)
        assertEquals("ñ & x", i.getStringExtra(SearchManager.QUERY))
        assertEquals("com.maps", i.`package`)
    }

    @Test fun canOpenFollowsResolution() {
        val e = SearchEngines.DUCKDUCKGO
        assertFalse(launcher.canOpen(e))
        val pm = shadowOf(context.packageManager)
        val cn = ComponentName("com.browser", "com.browser.Main")
        pm.addActivityIfNotPresent(cn)
        pm.addIntentFilterForActivity(cn, IntentFilter(Intent.ACTION_VIEW).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addDataScheme("https")
        })
        assertTrue(launcher.canOpen(e))
        assertFalse(launcher.canOpen(e.copy(name = "")))
    }

    @Test fun openFailureReturnsFalse() {
        shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>()).checkActivities(true)
        assertFalse(launcher.open(SearchEngines.GOOGLE, "x"))
        assertEquals(context.getString(R.string.search_engine_failed, "Google"), ShadowToast.getTextOfLatestToast())
    }
}
