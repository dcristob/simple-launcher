package io.github.simplelauncher.backup

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.apps.shortcutKey
import io.github.simplelauncher.layout.AppPresence
import io.github.simplelauncher.layout.Area
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.layout.LayoutConfig
import io.github.simplelauncher.layout.db.HomeItemEntity
import io.github.simplelauncher.widget.WidgetProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class BackupRestoreTest {

    private val both = ProfileMap(mapOf(0L to ProfileKind.PERSONAL, 13L to ProfileKind.WORK))
    private val personalOnly = ProfileMap(mapOf(0L to ProfileKind.PERSONAL))

    private fun ref(pkg: String, kind: ProfileKind = ProfileKind.PERSONAL) = AppRef(pkg, "$pkg.Main", kind)

    private fun backup(
        items: List<BackupItem> = emptyList(),
        customizations: List<BackupCustomization> = emptyList(),
        settings: Map<String, SettingValue> = emptyMap(),
        pageCount: Int = 1,
    ) = Backup(1L, "0.1.0", pageCount, items, customizations, settings)

    private suspend fun plan(
        b: Backup,
        profiles: ProfileMap = both,
        missing: Set<String> = emptySet(),
        presence: (AppKey) -> AppPresence = { if (it.packageName in missing) AppPresence.Missing else AppPresence.Present },
        widgetPresence: (WidgetProvider) -> AppPresence = { AppPresence.Present },
        packInstalled: (String) -> Boolean = { true },
    ) = BackupRestore.plan(b, profiles, { presence(it) }, { widgetPresence(it) }, packInstalled)

    private fun rows(plan: RestorePlan, config: LayoutConfig = LayoutConfig(), firstId: Long = 1, images: Map<String, String> = emptyMap()) =
        BackupRestore.toRows(plan, config, firstId, images)

    @Test fun workAppsMapToCurrentWorkSerial() = runTest {
        val w = ref("w", ProfileKind.WORK)
        val p = plan(
            backup(
                listOf(BackupItem.App(Container.DESKTOP, 0, 0, 0, w)),
                listOf(BackupCustomization(w, "Work mail", null, false)),
                mapOf("gesture.SWIPE_UP" to SettingValue.App(w)),
            ),
        )
        val r = rows(p)
        assertEquals("w/w.Main#13", r.items.single().appKey)
        assertEquals(13L, r.items.single().userSerial)
        assertEquals("w/w.Main#13", r.customizations.single().appKey)
        assertEquals("APP:w/w.Main#13", p.settings["gesture.SWIPE_UP"])
        assertEquals(0, p.report.skippedApps)
    }

    @Test fun noWorkProfileSkipsWorkApps() = runTest {
        val w = ref("w", ProfileKind.WORK)
        val v = ref("v", ProfileKind.WORK)
        val p = plan(
            backup(
                listOf(BackupItem.App(Container.DESKTOP, 0, 0, 0, w), BackupItem.App(Container.DESKTOP, 0, 1, 0, w), BackupItem.App(Container.DOCK, 0, 0, 0, v)),
                listOf(BackupCustomization(w, "x", null, false)),
                mapOf("gesture.SWIPE_UP" to SettingValue.App(w)),
            ),
            profiles = personalOnly,
        )
        assertEquals(2, p.report.skippedApps)
        assertTrue(rows(p).items.isEmpty())
        assertTrue(rows(p).customizations.isEmpty())
        assertFalse(p.settings.containsKey("gesture.SWIPE_UP"))
    }

    @Test fun missingAppLeavesCellEmpty() = runTest {
        val p = plan(
            backup(listOf(BackupItem.App(Container.DESKTOP, 0, 2, 1, ref("gone")), BackupItem.App(Container.DESKTOP, 0, 3, 1, ref("a")), BackupItem.App(Container.DOCK, 0, 4, 0, ref("b")))),
            missing = setOf("gone"),
        )
        val r = rows(p)
        assertEquals(2, r.items.size)
        assertEquals(listOf(3 to 1), r.items.filter { it.container == "DESKTOP" }.map { it.x to it.y })
        assertEquals(listOf(4), r.items.filter { it.container == "DOCK" }.map { it.x })
        assertEquals(1, p.report.skippedApps)
    }

    @Test fun missingPinnedShortcutIsSkipped() = runTest {
        val k = shortcutKey("com.vivaldi.browser", "a/b#c%", 0)
        val pin = AppRef(k.packageName, k.className, ProfileKind.PERSONAL)
        val b = backup(listOf(BackupItem.App(Container.DESKTOP, 0, 0, 0, pin), BackupItem.App(Container.DESKTOP, 0, 1, 0, ref("a"))))
        val present = plan(b)
        assertEquals(0, present.report.skippedApps)
        assertEquals(k.flatten(), rows(present).items.first().appKey)

        val gone = plan(b, missing = setOf("com.vivaldi.browser"))
        assertEquals(1, gone.report.skippedApps)
        assertEquals(listOf("a/a.Main"), rows(gone).items.map { it.appKey?.substringBefore('#') })
    }

    @Test fun folderAllMissingDropped() = runTest {
        val p = plan(
            backup(listOf(BackupItem.Folder(Container.DESKTOP, 0, 0, 0, "F", false, BackupSwipe.FirstApp, null, listOf(ref("x"), ref("y"))))),
            missing = setOf("x", "y"),
        )
        val r = rows(p)
        assertTrue(r.items.isEmpty())
        assertTrue(r.folders.isEmpty())
        assertEquals(1, p.report.droppedFolders)
        assertEquals(2, p.report.skippedApps)
    }

    @Test fun folderSwipeTargetMissingFallsBack() = runTest {
        val folder = BackupItem.Folder(Container.DESKTOP, 0, 0, 0, "F", true, BackupSwipe.App(1), null, listOf(ref("a"), ref("gone"), ref("c")))
        val r = rows(plan(backup(listOf(folder)), missing = setOf("gone")))
        val meta = r.folders.single()
        assertEquals("FIRST_APP", meta.swipeAction)
        assertNull(meta.swipeEntryId)
        assertTrue(meta.coverMode)
        val entries = r.items.filter { it.container == "FOLDER" }.sortedBy { it.x }
        assertEquals(listOf("a", "c"), entries.map { it.packageName })
        assertEquals(listOf(0, 1), entries.map { it.x })

        val kept = BackupItem.Folder(Container.DESKTOP, 0, 0, 0, "F", false, BackupSwipe.App(2), null, listOf(ref("a"), ref("gone"), ref("c")))
        val r2 = rows(plan(backup(listOf(kept)), missing = setOf("gone")))
        val c = r2.items.first { it.packageName == "c" }
        assertEquals("APP", r2.folders.single().swipeAction)
        assertEquals(c.id, r2.folders.single().swipeEntryId)

        val action = BackupItem.Folder(Container.DESKTOP, 0, 0, 0, "F", false, BackupSwipe.LaunchApp(ref("gone")), null, listOf(ref("a")))
        assertEquals("FIRST_APP", rows(plan(backup(listOf(action)), missing = setOf("gone"))).folders.single().swipeAction)
        val lock = BackupItem.Folder(Container.DESKTOP, 0, 0, 0, "F", false, BackupSwipe.Action("LOCK_SCREEN"), null, listOf(ref("a")))
        assertEquals("ACTION:LOCK_SCREEN", rows(plan(backup(listOf(lock)))).folders.single().swipeAction)
        val app = BackupItem.Folder(Container.DESKTOP, 0, 0, 0, "F", false, BackupSwipe.LaunchApp(ref("a")), null, listOf(ref("a")))
        assertEquals("ACTION:APP:a/a.Main#0", rows(plan(backup(listOf(app)))).folders.single().swipeAction)
    }

    @Test fun movedAppFollowsActivity() = runTest {
        val p = plan(
            backup(listOf(BackupItem.App(Container.DESKTOP, 0, 0, 0, ref("p")))),
            presence = { AppPresence.Moved(AppKey("p", "p.New", it.userSerial)) },
        )
        assertEquals("p/p.New#0", rows(p).items.single().appKey)
    }

    @Test fun unknownPresenceKept() = runTest {
        val p = plan(backup(listOf(BackupItem.App(Container.DESKTOP, 0, 0, 0, ref("w", ProfileKind.WORK)))), presence = { AppPresence.Unknown })
        assertEquals(1, rows(p).items.size)
        assertEquals(0, p.report.skippedApps)
    }

    @Test fun widgetsBecomePlaceholders() = runTest {
        val w = BackupItem.Widget(Container.DESKTOP, 0, 0, 0, 4, 2, ref("wp"))
        val g = BackupItem.Widget(Container.DESKTOP, 0, 0, 2, 2, 2, ref("gone"))
        val p = plan(backup(listOf(w, g)), widgetPresence = { if (it.packageName == "gone") AppPresence.Missing else AppPresence.Present })
        val row = rows(p).items.single()
        assertEquals(HomeItemEntity.KIND_WIDGET, row.kind)
        assertNull(row.appWidgetId)
        assertEquals("wp/wp.Main", row.widgetProvider)
        assertEquals(4 to 2, row.spanX to row.spanY)
        assertEquals(1, p.report.widgetsToSetUp)
        assertEquals(1, p.report.skippedWidgets)
    }

    @Test fun idsStartAboveFirstId() = runTest {
        val p = plan(
            backup(
                listOf(
                    BackupItem.App(Container.DESKTOP, 0, 0, 0, ref("a")),
                    BackupItem.Folder(Container.DOCK, 0, 0, 0, "F", false, BackupSwipe.FirstApp, BackupIcon.Image("old.png"), listOf(ref("b"), ref("c"))),
                ),
            ),
        )
        val r = rows(p, firstId = 500, images = mapOf("old.png" to "new.png"))
        assertTrue(r.items.all { it.id >= 500 })
        assertEquals(r.items.size, r.items.map { it.id }.toSet().size)
        val folder = r.items.single { it.kind == HomeItemEntity.KIND_FOLDER }
        assertEquals(folder.id, r.folders.single().id)
        assertTrue(r.items.filter { it.container == "FOLDER" }.all { it.folderId == folder.id })
        assertEquals("new.png", r.folders.single().iconFile)
    }

    @Test fun layoutFittedToBackupGrid() = runTest {
        val p = plan(
            backup(
                listOf(
                    BackupItem.App(Container.DESKTOP, 0, 6, 0, ref("a")),
                    BackupItem.App(Container.DESKTOP, 0, 1, 1, ref("b")),
                    BackupItem.App(Container.DESKTOP, 0, 1, 1, ref("c")),
                    BackupItem.Widget(Container.DESKTOP, 0, 0, 2, 6, 2, ref("w")),
                ),
                settings = mapOf("grid.columns" to SettingValue.Int(4), "grid.rows" to SettingValue.Int(4)),
            ),
        )
        val config = BackupRestore.layoutConfig(p)
        assertEquals(LayoutConfig(4, 4, 5), config)
        val r = rows(p, config)
        val top = r.items.filter { it.container == "DESKTOP" }
        assertEquals(4, top.size)
        val byPage = top.groupBy { it.page }
        for ((_, onPage) in byPage) {
            val areas = onPage.map { Area(it.x, it.y, it.spanX, it.spanY) }
            areas.forEach { a -> assertTrue(a.x + a.spanX <= 4 && a.y + a.spanY <= 4) }
            for (i in areas.indices) for (j in i + 1 until areas.size) assertFalse(areas[i].overlaps(areas[j]))
        }
        assertTrue(r.pageCount >= 1 + top.maxOf { it.page })
    }

    @Test fun trailingEmptyPagesTrimmed() = runTest {
        val p = plan(backup(listOf(BackupItem.App(Container.DESKTOP, 1, 0, 0, ref("a"))), pageCount = 5))
        assertEquals(2, rows(p).pageCount)
    }

    @Test fun missingIconPackReported() = runTest {
        val p = plan(backup(settings = mapOf("icons.pack" to SettingValue.Str("com.gone"))), packInstalled = { it != "com.gone" })
        assertEquals("com.gone", p.report.missingIconPack)
        assertEquals("com.gone", p.settings["icons.pack"])
        assertNull(plan(backup(settings = mapOf("icons.pack" to SettingValue.Str("com.here")))).report.missingIconPack)
    }

    @Test fun dockOverflowGoesToDefaultPage() = runTest {
        val dock = (0..4).map { BackupItem.App(Container.DOCK, 0, it, 0, ref("d$it")) }
        val p = plan(
            backup(dock, settings = mapOf("dock.slots" to SettingValue.Int(3), "home.defaultPage" to SettingValue.Int(1)), pageCount = 3),
        )
        val r = rows(p, LayoutConfig(columns = 5, rows = 6, dockSlots = 3))
        val moved = r.items.filter { it.container == Container.DESKTOP.name }
        assertEquals(setOf("d3", "d4"), moved.map { it.packageName }.toSet())
        assertTrue(moved.all { it.page == 1 })
    }
}
