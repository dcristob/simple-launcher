package io.github.simplelauncher.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.layout.AppPresence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AndroidWidgetsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val widgets = AndroidWidgets(context, LauncherWidgetHost(context)) { null }

    // Robolectric's default density is 1, so px == dp here.
    private fun info(cls: String = "w.p.Clock", configure: Boolean = false) = AppWidgetProviderInfo().apply {
        provider = ComponentName("w.p", cls)
        // Robolectric derives the provider's profile from its app's uid.
        // (providerInfo is hidden from the SDK stubs, hence reflection.)
        AppWidgetProviderInfo::class.java.getField("providerInfo").set(
            this,
            android.content.pm.ActivityInfo().apply {
                applicationInfo = android.content.pm.ApplicationInfo().apply { uid = android.os.Process.myUid() }
            },
        )
        minWidth = 250
        minHeight = 110
        minResizeWidth = 110
        minResizeHeight = 40
        maxResizeWidth = 320
        maxResizeHeight = 230
        targetCellWidth = 4
        targetCellHeight = 2
        resizeMode = AppWidgetProviderInfo.RESIZE_BOTH
        widgetCategory = AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
        if (configure) this.configure = ComponentName("w.p", "w.p.Configure")
    }

    @Test fun mapsSizesAndResize() {
        val s = widgets.toSpec(info(), userSerial = 0)
        assertEquals(WidgetProvider("w.p", "w.p.Clock", 0), s.provider)
        assertEquals(listOf(250, 110, 110, 40, 320, 230, 4, 2), listOf(s.minWidthDp, s.minHeightDp, s.minResizeWidthDp, s.minResizeHeightDp, s.maxResizeWidthDp, s.maxResizeHeightDp, s.targetCellWidth, s.targetCellHeight))
        assertTrue(s.resizeHorizontal && s.resizeVertical)
        assertTrue(s.showInPicker)
    }

    @Test fun configureOptionalSkipsConfigure() {
        assertTrue(widgets.toSpec(info(configure = true), 0).needsConfigure)
        val optional = info(configure = true).apply { widgetFeatures = AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL }
        assertFalse(widgets.toSpec(optional, 0).needsConfigure)
        assertFalse(widgets.toSpec(info(), 0).needsConfigure)
    }

    @Test fun keyguardOnlyHiddenFromPicker() {
        assertFalse(widgets.toSpec(info().apply { widgetCategory = AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD }, 0).showInPicker)
        assertFalse(widgets.toSpec(info().apply { widgetFeatures = AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER }, 0).showInPicker)
    }

    @Test fun emptyProviderListIsUnknown() {
        shadowOf(context.getSystemService(android.os.UserManager::class.java)).setUserUnlocked(true)
        assertEquals(AppPresence.Unknown, widgets.presence(WidgetProvider("w.p", "w.p.Clock", 0)))
    }

    @Test fun lockedUserIsUnknown() {
        shadowOf(AppWidgetManager.getInstance(context)).addInstalledProvider(info())
        shadowOf(context.getSystemService(android.os.UserManager::class.java)).setUserUnlocked(false)
        assertEquals(AppPresence.Unknown, widgets.presence(WidgetProvider("w.p", "w.p.Gone", 0)))
    }
}
