package io.github.simplelauncher.nova

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.apps.IconOverride
import io.github.simplelauncher.backup.BackupError
import io.github.simplelauncher.backup.BackupException
import io.github.simplelauncher.backup.BackupFixture
import io.github.simplelauncher.backup.SnapshotStore
import io.github.simplelauncher.gestures.Gesture
import io.github.simplelauncher.gestures.LauncherAction
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.layout.LayoutRepository
import io.github.simplelauncher.layout.db.HomeItemEntity
import io.github.simplelauncher.layout.key
import io.github.simplelauncher.settings.GridSize
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NovaImportTest {

    @get:Rule val tmp = TemporaryFolder()
    private lateinit var f: BackupFixture
    private lateinit var fixtureDir: File

    @Before fun setUp() {
        f = BackupFixture(tmp.newFolder("launcher"))
        fixtureDir = tmp.newFolder("fixtures")
    }

    @After fun tearDown() = f.close()

    private val app = "com.example"

    /** The end-to-end backup: 2 pages, a dock with 2 folders, a half-cell widget, a deep shortcut, grid 6×6. */
    private fun sample(): ByteArray = NovaFixture.backup(
        fixtureDir,
        listOf(
            NovaFixture.app(1, -100, 0, 0.0, 0.0, "$app.a"),
            NovaFixture.folder(2, -101, 0, 0.0, 0.0, "First", NovaFixture.novaAction("FIRST_ITEM_IN_FOLDER")),
            NovaFixture.app(3, 2, 0, 0.0, 0.0, "$app.b", rank = 1),
            NovaFixture.app(4, 2, 0, -0.5, -0.5, "$app.c", rank = 0),
            NovaFixture.folder(5, -101, 0, 1.0, 0.0, "", "E$" + NovaFixture.appIntent("$app.e", ".Main")),
            NovaFixture.app(6, 5, 0, 0.0, 0.0, "$app.d", rank = 0),
            NovaFixture.app(7, 5, 0, 0.0, 0.0, "$app.e", rank = 1),
            NovaRow(8, -100, 0, 1.0, 0.0, 1.0, 1.0, 6, NovaFixture.deepShortcutIntent("$app.s"), null, -1, 0, null, null),
            NovaFixture.widget(9, 1, 0.5, 0.0, 4.5, 5.0, "$app.w/.Big"),
        ),
        prefs = mapOf(
            "desktop_grid_cols" to 6, "desktop_grid_rows" to 6, "dock_grid_cols" to 5, "workspace_screen_count" to 2,
            "gesture_double_tap" to NovaFixture.novaAction("SCREEN_OFF"),
            "gesture_pinch" to NovaFixture.novaAction("SHOW_PREVIEWS"),
        ),
    )

    private fun novaDir() = File(f.dir, "nova-import")

    private suspend fun readNova(bytes: ByteArray) = f.manager().readNova(ByteArrayInputStream(bytes))

    private suspend fun state() = Triple(SnapshotStore(f.db).read(), f.settings.storedValues(), f.iconNames())

    private suspend fun expectError(expected: BackupError, block: suspend () -> Unit) {
        try {
            block()
            fail("expected $expected")
        } catch (e: BackupException) {
            assertEquals(expected, e.error)
        }
    }

    @Test fun novaBackupEndToEnd() = runTest {
        f.layout.addApp(key("old.app"), 0)
        val m = f.manager()
        val ready = m.readNova(ByteArrayInputStream(sample()))
        with(ready.preview) {
            assertEquals(2, pages)
            assertEquals(5, apps)
            assertEquals(2, folders)
            assertEquals(1, widgets)
            assertEquals(6, columns)
            assertEquals(6, rows)
            assertEquals(1, nova!!.shortcuts)
            assertEquals(1, nova!!.skippedGestures)
            assertEquals(1, nova!!.gestures)
        }
        m.apply(ready)

        val db = SnapshotStore(f.db).read()
        fun appRow(pkg: String) = db.items.single { it.appKey == key(pkg).flatten() }
        assertTrue(db.items.none { it.appKey == key("old.app").flatten() })
        with(appRow("$app.a")) { assertEquals(listOf(Container.DESKTOP.name, 0, 0, 0), listOf(container, page, x, y)) }

        val folders = db.items.filter { it.kind == HomeItemEntity.KIND_FOLDER }.sortedBy { it.x }
        assertEquals(listOf(Container.DOCK.name, Container.DOCK.name), folders.map { it.container })
        val first = db.folders.single { it.id == folders[0].id }
        assertEquals("First", first.name)
        assertEquals(LayoutRepository.SWIPE_FIRST_APP, first.swipeAction)
        assertEquals(listOf("$app.c", "$app.b"), db.items.filter { it.folderId == first.id }.sortedBy { it.x }.map { it.packageName })
        val second = db.folders.single { it.id == folders[1].id }
        assertEquals(LayoutRepository.SWIPE_APP, second.swipeAction)
        assertEquals(appRow("$app.e").id, second.swipeEntryId)

        val widget = db.items.single { it.kind == HomeItemEntity.KIND_WIDGET }
        assertEquals(listOf(1, 0, 0, 5, 5), listOf(widget.page, widget.x, widget.y, widget.spanX, widget.spanY))
        assertNull(widget.appWidgetId)

        val look = f.settings.appearance.first()
        assertEquals(GridSize(6, 6), look.grid)
        assertEquals(5, look.dock.slots)
        val settings = f.settings.storedValues()
        // Lock screen is double-tap's default, so nothing is stored; the pinch had no match and is unchanged.
        assertNull(settings["gesture.DOUBLE_TAP"])
        assertNull(settings["gesture.PINCH_IN"])
        assertTrue(novaDir().list().isNullOrEmpty())
    }

    @Test fun novaSearchReplacesCurrentEnginesAndBar() = runTest {
        val youtube = io.github.simplelauncher.search.SearchEngine(
            "YouTube", io.github.simplelauncher.search.EngineKind.APP_SEARCH, packageName = "com.google.android.youtube",
        )
        f.settings.updateSearch {
            it.copy(
                bar = io.github.simplelauncher.settings.SearchBarPosition.ABOVE_DOCK,
                engines = listOf(io.github.simplelauncher.search.SearchEngines.GOOGLE, youtube, io.github.simplelauncher.search.SearchEngines.PLAY_STORE),
            )
        }
        val bytes = NovaFixture.backup(
            fixtureDir,
            listOf(NovaFixture.app(1, -100, 0, 0.0, 0.0, "$app.a")),
            prefs = mapOf(
                "desktop_grid_cols" to 6, "desktop_grid_rows" to 6, "dock_grid_cols" to 5, "workspace_screen_count" to 1,
                "searchbar_placement" to "DOCK_ABOVE_ICONS",
                "drawer_search_providers" to """[["GOOGLE"],["DDG"],["PLAY"]]""",
            ),
        )
        val m = f.manager()
        m.apply(m.readNova(ByteArrayInputStream(bytes)))
        val s = f.settings.search.first()
        assertEquals(
            listOf(
                io.github.simplelauncher.search.SearchEngines.GOOGLE,
                io.github.simplelauncher.search.SearchEngines.DUCKDUCKGO,
                io.github.simplelauncher.search.SearchEngines.PLAY_STORE,
            ),
            s.engines,
        )
        assertEquals(io.github.simplelauncher.settings.SearchBarPosition.OFF, s.bar)
    }

    @Test fun keepsCustomizationsAndOtherSettings() = runTest {
        f.customizations.setLabel(key("$app.a"), "Mail")
        val image = f.image(0xFF00FF00.toInt())
        f.customizations.setIcon(key("$app.b"), IconOverride.Image(image))
        f.customizations.setHidden(key("$app.x"), true)
        f.settings.update { it.copy(icons = it.icons.copy(pack = "$app.pack"), drawer = it.drawer.copy(columns = 3)) }
        f.settings.setGesture(Gesture.PINCH_IN, LauncherAction.OpenRecents)
        val oldPixel = BitmapFactory.decodeFile(f.iconFiles.file(image)!!.path).getPixel(10, 10)

        val m = f.manager()
        m.apply(m.readNova(ByteArrayInputStream(sample())))

        val custom = SnapshotStore(f.db).read().customizations.associateBy { it.appKey }
        assertEquals("Mail", custom.getValue(key("$app.a").flatten()).label)
        assertTrue(custom.getValue(key("$app.x").flatten()).hidden)
        val newImage = custom.getValue(key("$app.b").flatten()).iconFile!!
        assertEquals(oldPixel, BitmapFactory.decodeFile(f.iconFiles.file(newImage)!!.path).getPixel(10, 10))
        val settings = f.settings.storedValues()
        assertEquals("$app.pack", settings["icons.pack"])
        assertEquals(3, settings["drawer.columns"])
        assertEquals("RECENTS", settings["gesture.PINCH_IN"])
    }

    @Test fun missingAppsSkippedAndCounted() = runTest {
        f.missing = setOf("$app.a", "$app.d")
        val m = f.manager()
        val ready = m.readNova(ByteArrayInputStream(sample()))
        assertEquals(2, ready.preview.report.skippedApps)
        m.apply(ready)
        val db = SnapshotStore(f.db).read()
        assertTrue(db.items.none { it.packageName == "$app.a" || it.packageName == "$app.d" })
    }

    @Test fun gridClamped() = runTest {
        val rows = (0 until 20).map { NovaFixture.app(it + 1L, -100, 0, (it % 12).toDouble(), (it / 12).toDouble() * 13, "$app.p$it") } +
            (0 until 9).map { NovaFixture.app(100L + it, -101, 0, it.toDouble(), 0.0, "$app.d$it") }
        val bytes = NovaFixture.backup(
            fixtureDir, rows,
            prefs = mapOf("desktop_grid_cols" to 12, "desktop_grid_rows" to 14, "dock_grid_cols" to 9, "workspace_screen_count" to 1),
        )
        val m = f.manager()
        val ready = m.readNova(ByteArrayInputStream(bytes))
        assertEquals(8, ready.preview.columns)
        assertEquals(10, ready.preview.rows)
        m.apply(ready)
        val look = f.settings.appearance.first()
        assertEquals(GridSize(8, 10), look.grid)
        assertEquals(7, look.dock.slots)
        val items = SnapshotStore(f.db).read().items.filter { it.folderId == null }
        assertEquals(29, items.size)
        for (i in items) {
            if (i.container == Container.DOCK.name) assertTrue(i.x in 0 until 7) else assertTrue("$i", i.x in 0 until 8 && i.y in 0 until 10)
        }
        assertEquals(items.size, items.map { Triple(it.container, it.page, it.x to it.y) }.toSet().size)
    }

    @Test fun undoRestoresPreNovaSetup() = runTest {
        f.layout.addApp(key("old.app"), 0)
        val m = f.manager()
        m.apply(m.readNova(ByteArrayInputStream(sample())))
        m.apply(m.readBeforeImport())
        val items = SnapshotStore(f.db).read().items
        assertEquals(listOf(key("old.app").flatten()), items.mapNotNull { it.appKey })
    }

    @Test fun badNovaChangesNothing() = runTest {
        f.layout.addApp(key("old.app"), 0)
        f.customizations.setIcon(key("old.app"), IconOverride.Image(f.image(0xFFFF0000.toInt())))
        val before = state()
        val m = f.manager()
        val notSqlite = NovaFixture.zip(listOf("nova.db" to "not a database at all, just some text".toByteArray()))
        val slip = NovaFixture.zip(listOf("nova.db" to ByteArray(10), "../evil" to ByteArray(1)))
        val doctype = NovaFixture.zip(
            listOf(
                "nova.db" to NovaFixture.db(File(fixtureDir, "x.db"), emptyList()).readBytes(),
                "nova.xml" to "<!DOCTYPE map [<!ENTITY a \"a\">]><map/>".toByteArray(),
            ),
        )
        expectError(BackupError.NOT_A_BACKUP) { m.readNova(ByteArrayInputStream(notSqlite)) }
        expectError(BackupError.DAMAGED) { m.readNova(ByteArrayInputStream(slip)) }
        expectError(BackupError.DAMAGED) { m.readNova(ByteArrayInputStream(doctype)) }
        assertEquals(before, state())
        assertNull(m.lastBeforeImport())
        assertTrue(novaDir().list().isNullOrEmpty())
    }

    @Test fun oversizedNovaFailsCleanly() = runTest {
        val rows = (1L..10_001L).map { NovaFixture.app(it, -100, 0, 0.0, 0.0, "$app.p") }
        val before = state()
        expectError(BackupError.TOO_LARGE) { readNova(NovaFixture.backup(fixtureDir, rows)) }
        assertEquals(before, state())
        assertTrue(novaDir().list().isNullOrEmpty())
    }
}
