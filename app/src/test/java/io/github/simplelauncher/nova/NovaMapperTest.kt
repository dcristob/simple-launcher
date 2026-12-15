package io.github.simplelauncher.nova

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.backup.AppRef
import io.github.simplelauncher.backup.BackupItem
import io.github.simplelauncher.backup.BackupJson
import io.github.simplelauncher.backup.BackupSwipe
import io.github.simplelauncher.backup.ProfileKind
import io.github.simplelauncher.backup.SettingValue
import io.github.simplelauncher.layout.Container
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class NovaMapperTest {

    private fun app(id: Long, container: Long, screen: Int, x: Double, y: Double, pkg: String, rank: Int = 0, profileId: Long? = -1) =
        NovaFixture.app(id, container, screen, x, y, pkg, rank, profileId)
    private fun ref(pkg: String, profile: ProfileKind = ProfileKind.PERSONAL) = AppRef(pkg, "$pkg.Main", profile)
    private fun map(rows: List<NovaRow>, prefs: Map<String, Any> = emptyMap(), drawerFolders: Int = 0) =
        NovaMapper.toBackup(NovaTables(rows, drawerFolders), prefs, 1_700_000_000_000)

    private fun shortcut(id: Long, container: Long, type: Int = 6) =
        NovaRow(id, container, 0, 0.0, 0.0, 1.0, 1.0, type, NovaFixture.deepShortcutIntent("com.example.s"), null, -1, 0, null, null)

    @Test fun desktopAndDockPlaced() {
        val r = map(listOf(app(1, -100, 1, 2.0, 3.0, "com.example.a"), app(2, -101, 0, 4.0, 0.0, "com.example.b")), mapOf("workspace_screen_count" to 2))
        assertEquals(
            listOf(
                BackupItem.App(Container.DESKTOP, 1, 2, 3, ref("com.example.a")),
                BackupItem.App(Container.DOCK, 0, 4, 0, ref("com.example.b")),
            ),
            r.backup.items,
        )
        assertEquals(2, r.backup.pageCount)
        assertEquals(1_700_000_000_000, r.backup.createdAt)
        assertEquals("nova", r.backup.appVersion)
        assertTrue(r.backup.customizations.isEmpty())
    }

    @Test fun foldersOrderedByRank() {
        val r = map(
            listOf(
                NovaFixture.folder(10, -100, 0, 1.0, 1.0, "Tools"),
                app(11, 10, 0, -0.5, -0.5, "com.example.c", rank = 2),
                app(12, 10, 0, 3.0, 0.0, "com.example.a", rank = 0),
                app(13, 10, 0, 0.0, 1.0, "com.example.b", rank = 1),
                NovaFixture.folder(20, -101, 0, 0.0, 0.0, ""),
                app(21, 20, 0, 0.0, 0.0, "com.example.d"),
            ),
        )
        val tools = r.backup.items[0] as BackupItem.Folder
        assertEquals("Tools", tools.name)
        assertEquals(listOf(ref("com.example.a"), ref("com.example.b"), ref("com.example.c")), tools.apps)
        assertEquals(BackupSwipe.None, tools.swipe)
        assertFalse(tools.coverMode)
        assertEquals("", (r.backup.items[1] as BackupItem.Folder).name)
    }

    @Test fun folderSwipeMapping() {
        fun swipeOf(fling: String?): Pair<BackupSwipe, Int> {
            val r = map(
                listOf(
                    NovaFixture.folder(10, -100, 0, 0.0, 0.0, "F", fling),
                    app(11, 10, 0, 0.0, 0.0, "com.example.a", rank = 0),
                    app(12, 10, 0, 0.0, 0.0, "com.example.b", rank = 1),
                ),
            )
            return (r.backup.items.single() as BackupItem.Folder).swipe to r.summary.skippedGestures
        }
        assertEquals(BackupSwipe.FirstApp to 0, swipeOf(NovaFixture.novaAction("FIRST_ITEM_IN_FOLDER")))
        assertEquals(BackupSwipe.App(1) to 0, swipeOf("B$" + NovaFixture.appIntent("com.example.b", ".Main")))
        assertEquals(BackupSwipe.LaunchApp(ref("com.example.x")) to 0, swipeOf("X$" + NovaFixture.appIntent("com.example.x", ".Main")))
        assertEquals(BackupSwipe.Action("OPEN_DRAWER") to 0, swipeOf(NovaFixture.novaAction("APP_DRAWER")))
        assertEquals(BackupSwipe.None to 1, swipeOf(NovaFixture.novaAction("SHOW_PREVIEWS")))
        assertEquals(BackupSwipe.None to 1, swipeOf("garbage"))
        assertEquals(BackupSwipe.None to 0, swipeOf(null))
    }

    @Test fun widgetsWithHalfSpans() {
        val r = map(listOf(NovaFixture.widget(1, 0, 0.5, 0.0, 4.5, 5.0, "com.example.w/.Big")))
        assertEquals(
            BackupItem.Widget(Container.DESKTOP, 0, 0, 0, 5, 5, AppRef("com.example.w", "com.example.w.Big", ProfileKind.PERSONAL)),
            r.backup.items.single(),
        )
        assertEquals(1, map(listOf(NovaFixture.widget(1, 0, 0.0, 0.0, 1.0, 1.0, "nonsense"))).summary.otherItems)
    }

    @Test fun secondDockPageOverflows() {
        val r = map(listOf(app(1, -101, 1, 0.0, 0.0, "com.example.a")), mapOf("dock_grid_cols" to 5))
        assertEquals(BackupItem.App(Container.DOCK, 0, 5, 0, ref("com.example.a")), r.backup.items.single())
    }

    @Test fun profiles() {
        val r = map(
            listOf(
                app(1, -100, 0, 0.0, 0.0, "com.example.a", profileId = -1),
                app(2, -100, 0, 1.0, 0.0, "com.example.b", profileId = null),
                app(3, -100, 0, 2.0, 0.0, "com.example.c", profileId = 0),
                app(4, -100, 0, 3.0, 0.0, "com.example.d", profileId = 10),
            ),
        )
        assertEquals(
            listOf(ProfileKind.PERSONAL, ProfileKind.PERSONAL, ProfileKind.PERSONAL, ProfileKind.WORK),
            r.backup.items.map { (it as BackupItem.App).app.profile },
        )
    }

    @Test fun skipsAndCounts() {
        val r = map(
            listOf(
                shortcut(1, -100),
                NovaFixture.folder(10, -100, 0, 1.0, 0.0, "F"),
                app(11, 10, 0, 0.0, 0.0, "com.example.a"),
                shortcut(12, 10),
                shortcut(2, -100, type = 1),
                NovaRow(3, -100, 0, 2.0, 0.0, 1.0, 1.0, 9, null, null, -1, 0, null, null),
                app(4, -205, 0, 0.0, 0.0, "com.example.drawer"),
                app(5, 999, 0, 0.0, 0.0, "com.example.orphan"),
                NovaFixture.folder(13, 10, 0, 0.0, 0.0, "Nested"),
                NovaRow(-1, null, 0, 0.0, 0.0, 5.0, 5.0, -1, null, null, -1, 37, null, null),
                NovaFixture.folder(30, -100, 0, 3.0, 0.0, "Only shortcuts"),
                shortcut(31, 30),
            ),
        )
        assertEquals(listOf(ref("com.example.a")), (r.backup.items.single() as BackupItem.Folder).apps)
        assertEquals(4, r.summary.shortcuts)
        // Type 9, the orphan, the nested folder and the folder left empty; drawer folder contents aren't items.
        assertEquals(4, r.summary.otherItems)
    }

    @Test fun everyRowAccountedFor() {
        val rnd = Random(42)
        val rows = mutableListOf<NovaRow>()
        val folderIds = (1L..10L).toList()
        for (id in folderIds) rows += NovaFixture.folder(id, if (rnd.nextBoolean()) -100 else -101, rnd.nextInt(3), rnd.nextInt(5).toDouble(), 0.0, "F$id")
        for (id in 11L..200L) {
            val container = when (rnd.nextInt(4)) {
                0 -> -100L
                1 -> -101L
                2 -> folderIds.random(rnd)
                else -> 500L + rnd.nextInt(3)
            }
            rows += when (rnd.nextInt(4)) {
                0 -> shortcut(id, container)
                1 -> NovaRow(id, container, 0, 0.0, 0.0, 1.0, 1.0, 7, null, null, -1, 0, null, null)
                else -> app(id, container, rnd.nextInt(3), rnd.nextInt(5).toDouble(), rnd.nextInt(5).toDouble(), "com.example.p$id")
            }
        }
        val r = map(rows, mapOf("workspace_screen_count" to 3))
        val imported = r.backup.items.sumOf { if (it is BackupItem.Folder) 1 + it.apps.size else 1 }
        assertEquals(rows.size, imported + r.summary.shortcuts + r.summary.otherItems)
    }

    @Test fun gridFromPrefs() {
        fun settings(prefs: Map<String, Any>) = map(emptyList(), prefs).backup.settings
        assertEquals(
            mapOf(
                "grid.columns" to SettingValue.Int(6), "grid.rows" to SettingValue.Int(7),
                "dock.slots" to SettingValue.Int(4), "drawer.columns" to SettingValue.Int(5),
            ),
            settings(mapOf("desktop_grid_cols" to 6, "desktop_grid_rows" to 7, "dock_grid_cols" to 4, "drawer_app_grid_cols" to 5)),
        )
        assertEquals(
            mapOf("grid.columns" to SettingValue.Int(6), "grid.rows" to SettingValue.Int(7)),
            settings(mapOf("desktop_grid" to "6x7 subgrid")),
        )
        assertEquals(emptyMap<String, SettingValue>(), settings(mapOf("desktop_grid" to "weird")))
    }

    @Test fun gesturesMapped() {
        val r = map(
            emptyList(),
            mapOf(
                "gesture_double_tap" to NovaFixture.novaAction("SCREEN_OFF"),
                "gesture_swipe_up" to NovaFixture.novaAction("APP_DRAWER"),
                "gesture_swipe_down" to NovaFixture.novaAction("EXPAND_STATUS_BAR"),
                "gesture_two_finger_scroll_up" to "Settings$#Intent;action=android.intent.action.MAIN;component=com.teslacoilsw.launcher/.preferences.SettingsActivity;end",
                "gesture_two_finger_scroll_down" to NovaFixture.novaAction("APP_SEARCH"),
                "gesture_pinch" to NovaFixture.novaAction("SHOW_PREVIEWS"),
                "gesture_pinch_out" to NovaFixture.novaAction("SHOW_RECENT_APPS"),
                "home_button_intent" to "Mail$" + NovaFixture.appIntent("com.example.mail", ".Main"),
                "gesture_swipe_up_two" to "unparsable",
            ),
        )
        assertEquals(
            mapOf(
                "gesture.DOUBLE_TAP" to SettingValue.Str("LOCK_SCREEN"),
                "gesture.SWIPE_UP" to SettingValue.Str("OPEN_DRAWER"),
                "gesture.SWIPE_DOWN" to SettingValue.Str("NOTIFICATIONS"),
                "gesture.TWO_FINGER_SWIPE_UP" to SettingValue.Str("SETTINGS"),
                "gesture.TWO_FINGER_SWIPE_DOWN" to SettingValue.Str("DRAWER_SEARCH"),
                "gesture.HOME_PRESSED" to SettingValue.App(AppRef("com.example.mail", "com.example.mail.Main", ProfileKind.PERSONAL)),
            ),
            r.backup.settings,
        )
        assertEquals(6, r.summary.gestures)
        assertEquals(3, r.summary.skippedGestures)
    }

    @Test fun outOfRangeValues() {
        val long = "x".repeat(2_000)
        val r = map(
            listOf(
                NovaFixture.folder(1, -100, 0, 0.0, 0.0, long),
                app(2, 1, 0, 0.0, 0.0, "com.example.a"),
                app(3, -100, 120, 0.0, 0.0, "com.example.b"),
                app(4, -100, -1, 0.0, 0.0, "com.example.c"),
            ),
            mapOf("desktop_grid_cols" to 12, "desktop_grid_rows" to 14, "dock_grid_cols" to 9, "workspace_screen_count" to 150),
        )
        assertEquals(SettingValue.Int(12), r.backup.settings["grid.columns"])
        assertEquals(SettingValue.Int(9), r.backup.settings["dock.slots"])
        assertEquals(BackupJson.MAX_STRING, (r.backup.items.single() as BackupItem.Folder).name.length)
        assertEquals(BackupJson.MAX_PAGES, r.backup.pageCount)
        assertEquals(2, r.summary.otherItems)
    }

    @Test fun farCellsStayInBackupRange() {
        val r = map(listOf(app(1, -100, 0, 500.0, 0.0, "com.example.a"), app(2, -101, 40, 3.0, 0.0, "com.example.b")))
        assertEquals(listOf(BackupJson.MAX_SPAN - 1, BackupJson.MAX_SPAN - 1), r.backup.items.map { it.x })
    }

    @Test fun hugeDockPageClamped() {
        val r = map(listOf(app(1, -101, Int.MAX_VALUE, 3.0, 0.0, "com.example.a")), mapOf("dock_grid_cols" to 2))
        assertEquals(BackupJson.MAX_SPAN - 1, r.backup.items.single().x)
    }

    @Test fun nonBindingGesturePrefsNotCounted() {
        val r = map(emptyList(), mapOf("gesture_enabled" to true, "gesture_sensitivity" to 3, "gesture_pinch_out" to NovaFixture.novaAction("SHOW_PREVIEWS")))
        assertEquals(1, r.summary.skippedGestures)
    }

    @Test fun drawerFoldersPassedThrough() {
        assertEquals(7, map(emptyList(), drawerFolders = 7).summary.drawerFolders)
    }

    @Test fun searchKeysAndSummary() {
        val r = map(
            emptyList(),
            mapOf("searchbar_placement" to "DOCK_BELOW_ICONS", "drawer_search_providers" to """[["GOOGLE"],["BING"]]""", "branch_search_contacts" to true),
        )
        assertEquals(SettingValue.Str("BELOW_DOCK"), r.backup.settings["search.bar"])
        assertEquals(SettingValue.Int(1), r.backup.settings["search.engines.count"])
        assertEquals(1, r.summary.skippedSearchProviders)
        assertTrue(r.summary.searchContactsNotImported)
    }
}
