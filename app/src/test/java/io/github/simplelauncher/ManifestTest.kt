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

    /** Widget-only packages must be visible (Android 11+ package visibility) for the picker to list them. */
    @Test fun widgetProvidersAreVisible() {
        val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(java.io.File("src/main/AndroidManifest.xml"))
        val queries = doc.getElementsByTagName("queries")
        val actions = (0 until queries.length).flatMap { i ->
            val nodes = (queries.item(i) as org.w3c.dom.Element).getElementsByTagName("action")
            (0 until nodes.length).map { (nodes.item(it) as org.w3c.dom.Element).getAttributeNS("http://schemas.android.com/apk/res/android", "name") }
        }
        assertEquals(true, "android.appwidget.action.APPWIDGET_UPDATE" in actions)
    }

    /** Icon packs declare these actions; Android 11+ only lists them if we query for them. */
    @Test fun iconPacksAreVisible() {
        val actions = queryActions()
        assertEquals(true, "org.adw.launcher.THEMES" in actions)
        assertEquals(true, "com.novalauncher.THEME" in actions)
    }

    private fun queryActions(): List<String> {
        val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(java.io.File("src/main/AndroidManifest.xml"))
        val queries = doc.getElementsByTagName("queries")
        return (0 until queries.length).flatMap { i ->
            val nodes = (queries.item(i) as org.w3c.dom.Element).getElementsByTagName("action")
            (0 until nodes.length).map { (nodes.item(it) as org.w3c.dom.Element).getAttributeNS("http://schemas.android.com/apk/res/android", "name") }
        }
    }
}
