package io.github.simplelauncher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ManifestTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val pm = context.packageManager

    private fun activitiesFor(category: String) =
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category).setPackage(context.packageName), 0)
            .map { it.activityInfo.name }

    @Test fun launcherIconOpensSettings() =
        assertEquals(listOf("io.github.simplelauncher.settings.SettingsActivity"), activitiesFor(Intent.CATEGORY_LAUNCHER))

    @Test fun homeResolvesToHomeActivity() =
        assertEquals(listOf("io.github.simplelauncher.home.HomeActivity"), activitiesFor(Intent.CATEGORY_HOME))

    @Test fun accessibilityServiceDeclared() {
        val services = pm.queryIntentServices(
            Intent("android.accessibilityservice.AccessibilityService").setPackage(context.packageName),
            PackageManager.GET_META_DATA,
        )
        assertEquals(listOf("io.github.simplelauncher.system.LauncherAccessibilityService"), services.map { it.serviceInfo.name })
        assertEquals("android.permission.BIND_ACCESSIBILITY_SERVICE", services.single().serviceInfo.permission)
    }
}
