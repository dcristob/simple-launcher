package io.github.simplelauncher.backup

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.layout.db.AppCustomizationEntity
import io.github.simplelauncher.layout.db.FolderEntity
import io.github.simplelauncher.layout.db.HomeItemEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class BackupExportTest {

    private val profiles = ProfileMap(mapOf(0L to ProfileKind.PERSONAL, 10L to ProfileKind.WORK))

    private fun app(id: Long, pkg: String, user: Long = 0, container: String = "DESKTOP", page: Int = 0, x: Int = 0, y: Int = 0, folderId: Long? = null) =
        HomeItemEntity(id, container, page, x, y, appKey = "$pkg/$pkg.Main#$user", packageName = pkg, userSerial = user, folderId = folderId)

    private fun folderRow(id: Long, x: Int = 0) =
        HomeItemEntity(id, "DOCK", 0, x, 0, kind = HomeItemEntity.KIND_FOLDER, appKey = null, packageName = null, userSerial = null)

    private fun export(
        items: List<HomeItemEntity>,
        folders: List<FolderEntity> = emptyList(),
        customizations: List<AppCustomizationEntity> = emptyList(),
        settings: Map<String, Any> = emptyMap(),
        imageExists: (String) -> Boolean = { true },
    ) = BackupExport.toBackup(DbSnapshot(items, folders, 2, customizations), settings, profiles, imageExists, 5L, "0.1.0")

    @Test fun foldersNestTheirAppsInOrder() {
        val b = export(
            listOf(folderRow(1), app(2, "a", container = "FOLDER", x = 1, folderId = 1), app(3, "b", container = "FOLDER", x = 0, folderId = 1)),
            listOf(FolderEntity(1, "Tools", "APP", 2, true)),
        )
        val folder = b.items.single() as BackupItem.Folder
        assertEquals(listOf("b", "a"), folder.apps.map { it.packageName })
        assertEquals(BackupSwipe.App(1), folder.swipe)
        assertEquals("Tools", folder.name)
        assertEquals(true, folder.coverMode)
        assertEquals(Container.DOCK, folder.container)
        assertEquals(2, b.pageCount)
        assertEquals(5L, b.createdAt)
    }

    @Test fun serialsBecomeKinds() {
        val b = export(listOf(app(1, "w", user = 10), app(2, "gone", user = 77, x = 1)))
        val only = b.items.single() as BackupItem.App
        assertEquals(AppRef("w", "w.Main", ProfileKind.WORK), only.app)
    }

    @Test fun gestureAppTokenBecomesAppRef() {
        val b = export(emptyList(), settings = mapOf("gesture.SWIPE_UP" to "APP:p/p.Main#10", "gesture.DOUBLE_TAP" to "NONE", "grid.columns" to 4, "dock.color" to 7L, "general.lockLayout" to true))
        assertEquals(SettingValue.App(AppRef("p", "p.Main", ProfileKind.WORK)), b.settings["gesture.SWIPE_UP"])
        assertEquals(SettingValue.Str("NONE"), b.settings["gesture.DOUBLE_TAP"])
        assertEquals(SettingValue.Int(4), b.settings["grid.columns"])
        assertEquals(SettingValue.Long(7L), b.settings["dock.color"])
        assertEquals(SettingValue.Bool(true), b.settings["general.lockLayout"])
    }

    @Test fun widgetIdsNotExported() {
        val widget = HomeItemEntity(
            1, "DESKTOP", 1, 0, 0, 4, 2, HomeItemEntity.KIND_WIDGET, null, "wp", 0, appWidgetId = 4242, widgetProvider = "wp/wp.Provider",
        )
        val b = export(listOf(widget))
        assertEquals(BackupItem.Widget(Container.DESKTOP, 1, 0, 0, 4, 2, AppRef("wp", "wp.Provider", ProfileKind.PERSONAL)), b.items.single())
        assertFalse(BackupJson.encode(b).contains("4242"))
    }

    @Test fun missingImageDropsReference() {
        val b = export(
            listOf(folderRow(1), app(2, "a", container = "FOLDER", folderId = 1)),
            listOf(FolderEntity(1, "", "FIRST_APP", null, false, iconFile = "a.png")),
            listOf(AppCustomizationEntity("a/a.Main#0", "a", 0, label = "A", iconFile = "b.png")),
            imageExists = { false },
        )
        assertNull((b.items.single() as BackupItem.Folder).icon)
        assertEquals(BackupCustomization(AppRef("a", "a.Main", ProfileKind.PERSONAL), "A", null, false), b.customizations.single())
    }
}
