package io.github.simplelauncher.layout.db

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.simplelauncher.layout.Cell
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.layout.DropTarget
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.layout.LayoutRepository
import io.github.simplelauncher.layout.appKey
import io.github.simplelauncher.layout.key
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class MigrationTest {

    private val name = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), LauncherDatabase::class.java)

    private var room: LauncherDatabase? = null

    @After fun tearDown() {
        room?.close()
    }

    /** A v1 database with three items (ids 5, 9, 12) and two pages. */
    private fun createV1() {
        helper.createDatabase(name, 1).apply {
            execSQL(row(5, "DESKTOP", 0, 0, 0, "a"))
            execSQL(row(9, "DESKTOP", 1, 4, 5, "b"))
            execSQL(row(12, "DOCK", 0, 2, 0, "c"))
            execSQL("INSERT INTO layout_meta (id, pageCount) VALUES (0, 2)")
            close()
        }
    }

    private fun row(id: Long, container: String, page: Int, x: Int, y: Int, pkg: String) =
        "INSERT INTO home_items (id, container, page, x, y, spanX, spanY, appKey, packageName, userSerial) " +
            "VALUES ($id, '$container', $page, $x, $y, 1, 1, '${key(pkg).flatten()}', '$pkg', 0)"

    private fun openWithRoom(): LauncherDatabase =
        Room.databaseBuilder(ApplicationProvider.getApplicationContext(), LauncherDatabase::class.java, name)
            .addMigrations(*ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
            .also { room = it }

    @Test
    fun migrate1To2_keepsEveryItem() {
        createV1()
        val db = helper.runMigrationsAndValidate(name, 2, true, *ALL_MIGRATIONS)
        val rows = db.query("SELECT id, container, page, x, y, appKey, kind, folderId FROM home_items ORDER BY id").use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(listOf(c.getLong(0), c.getString(1), c.getInt(2), c.getInt(3), c.getInt(4), c.getString(5), c.getString(6), c.isNull(7)))
                }
            }
        }
        assertEquals(
            listOf(
                listOf(5L, "DESKTOP", 0, 0, 0, key("a").flatten(), "APP", true),
                listOf(9L, "DESKTOP", 1, 4, 5, key("b").flatten(), "APP", true),
                listOf(12L, "DOCK", 0, 2, 0, key("c").flatten(), "APP", true),
            ),
            rows,
        )
        db.query("SELECT pageCount FROM layout_meta WHERE id = 0").use { c -> c.moveToFirst(); assertEquals(2, c.getInt(0)) }
        db.query("SELECT COUNT(*) FROM folders").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        db.close()
    }

    @Test
    fun migrate1To2_newIdsDoNotReuseOldOnes() = runTest {
        createV1()
        helper.runMigrationsAndValidate(name, 2, true, *ALL_MIGRATIONS).close()
        val repo = LayoutRepository(openWithRoom())
        assertTrue(repo.drop(null, key("new"), DropTarget(Container.DESKTOP, 0, Cell(3, 3))))
        val id = repo.items.first().single { it.appKey == key("new") }.id
        assertTrue("new id $id must be > 12", id > 12)
    }

    @Test
    fun migrate1To2_productionMigrationsOpenWithRoom() = runTest {
        createV1()
        val repo = LayoutRepository(openWithRoom())
        val items = repo.items.first()
        assertEquals(listOf(5L, 9L, 12L), items.map { it.id }.sorted())
        assertTrue(items.all { it.content is ItemContent.App })
        assertEquals(2, repo.pageCount.first())
    }

    /** A v2 database: apps 5 and 9, folder 20 holding entries 21 and 22, its settings row, two pages. */
    private fun createV2() {
        helper.createDatabase(name, 2).apply {
            execSQL(row2(5, "DESKTOP", 0, 0, 0, "APP", "a", null))
            execSQL(row2(9, "DOCK", 0, 1, 0, "APP", "b", null))
            execSQL(row2(20, "DESKTOP", 1, 2, 3, "FOLDER", null, null))
            execSQL(row2(21, "FOLDER", 0, 0, 0, "APP", "c", 20))
            execSQL(row2(22, "FOLDER", 0, 1, 0, "APP", "d", 20))
            execSQL("INSERT INTO folders (id, name, swipeAction, swipeEntryId, coverMode) VALUES (20, 'Games', 'ACTION:LOCK_SCREEN', NULL, 1)")
            execSQL("INSERT INTO layout_meta (id, pageCount) VALUES (0, 2)")
            close()
        }
    }

    private fun row2(id: Long, container: String, page: Int, x: Int, y: Int, kind: String, pkg: String?, folderId: Long?): String {
        val app = pkg?.let { "'${key(it).flatten()}', '$it', 0" } ?: "NULL, NULL, NULL"
        return "INSERT INTO home_items (id, container, page, x, y, spanX, spanY, kind, appKey, packageName, userSerial, folderId) " +
            "VALUES ($id, '$container', $page, $x, $y, 1, 1, '$kind', $app, ${folderId ?: "NULL"})"
    }

    @Test
    fun migrate2To3_keepsEverything() {
        createV2()
        val db = helper.runMigrationsAndValidate(name, 3, true, *ALL_MIGRATIONS)
        val rows = db.query(
            "SELECT id, container, page, x, y, kind, appKey, folderId, appWidgetId, widgetProvider FROM home_items ORDER BY id",
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        listOf(
                            c.getLong(0), c.getString(1), c.getInt(2), c.getInt(3), c.getInt(4), c.getString(5),
                            c.getString(6), if (c.isNull(7)) null else c.getLong(7), c.isNull(8), c.isNull(9),
                        ),
                    )
                }
            }
        }
        assertEquals(
            listOf(
                listOf(5L, "DESKTOP", 0, 0, 0, "APP", key("a").flatten(), null, true, true),
                listOf(9L, "DOCK", 0, 1, 0, "APP", key("b").flatten(), null, true, true),
                listOf(20L, "DESKTOP", 1, 2, 3, "FOLDER", null, null, true, true),
                listOf(21L, "FOLDER", 0, 0, 0, "APP", key("c").flatten(), 20L, true, true),
                listOf(22L, "FOLDER", 0, 1, 0, "APP", key("d").flatten(), 20L, true, true),
            ),
            rows,
        )
        db.query("SELECT name, swipeAction, coverMode FROM folders WHERE id = 20").use { c ->
            c.moveToFirst()
            assertEquals(listOf("Games", "ACTION:LOCK_SCREEN", 1), listOf(c.getString(0), c.getString(1), c.getInt(2)))
        }
        db.query("SELECT pageCount FROM layout_meta WHERE id = 0").use { c -> c.moveToFirst(); assertEquals(2, c.getInt(0)) }
        db.close()
    }

    @Test
    fun migrate1To3_productionMigrationsOpenWithRoom() = runTest {
        createV1()
        val repo = LayoutRepository(openWithRoom())
        val items = repo.items.first()
        assertEquals(listOf(5L, 9L, 12L), items.map { it.id }.sorted())
        assertTrue(items.all { it.content is ItemContent.App })
        assertEquals(2, repo.pageCount.first())
    }

    @Test
    fun migrate2To3_newIdsDoNotReuseOldOnes() = runTest {
        createV2()
        helper.runMigrationsAndValidate(name, 3, true, *ALL_MIGRATIONS).close()
        val repo = LayoutRepository(openWithRoom())
        assertTrue(repo.drop(null, key("new"), DropTarget(Container.DESKTOP, 0, Cell(3, 3))))
        val id = repo.items.first().single { it.appKey == key("new") }.id
        assertTrue("new id $id must be > 22", id > 22)
    }

    /** A v3 database: the v2 rows plus widget 30 (host ID 7) on page 0. */
    private fun createV3() {
        helper.createDatabase(name, 3).apply {
            execSQL(row2(5, "DESKTOP", 0, 0, 0, "APP", "a", null))
            execSQL(row2(9, "DOCK", 0, 1, 0, "APP", "b", null))
            execSQL(row2(20, "DESKTOP", 1, 2, 3, "FOLDER", null, null))
            execSQL(row2(21, "FOLDER", 0, 0, 0, "APP", "c", 20))
            execSQL(row2(22, "FOLDER", 0, 1, 0, "APP", "d", 20))
            execSQL(
                "INSERT INTO home_items (id, container, page, x, y, spanX, spanY, kind, appKey, packageName, userSerial, folderId, appWidgetId, widgetProvider) " +
                    "VALUES (30, 'DESKTOP', 0, 1, 1, 2, 2, 'WIDGET', NULL, 'w.p', 0, NULL, 7, 'w.p/w.p.Clock')",
            )
            execSQL("INSERT INTO folders (id, name, swipeAction, swipeEntryId, coverMode) VALUES (20, 'Games', 'ACTION:LOCK_SCREEN', NULL, 1)")
            execSQL("INSERT INTO layout_meta (id, pageCount) VALUES (0, 2)")
            close()
        }
    }

    @Test
    fun migrate3To4_keepsEverything() {
        createV3()
        val db = helper.runMigrationsAndValidate(name, 4, true, *ALL_MIGRATIONS)
        val rows = db.query(
            "SELECT id, container, page, x, y, spanX, spanY, kind, appKey, folderId, appWidgetId, widgetProvider FROM home_items ORDER BY id",
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        listOf(
                            c.getLong(0), c.getString(1), c.getInt(2), c.getInt(3), c.getInt(4), c.getInt(5), c.getInt(6),
                            c.getString(7), c.getString(8), if (c.isNull(9)) null else c.getLong(9),
                            if (c.isNull(10)) null else c.getInt(10), c.getString(11),
                        ),
                    )
                }
            }
        }
        assertEquals(
            listOf(
                listOf(5L, "DESKTOP", 0, 0, 0, 1, 1, "APP", key("a").flatten(), null, null, null),
                listOf(9L, "DOCK", 0, 1, 0, 1, 1, "APP", key("b").flatten(), null, null, null),
                listOf(20L, "DESKTOP", 1, 2, 3, 1, 1, "FOLDER", null, null, null, null),
                listOf(21L, "FOLDER", 0, 0, 0, 1, 1, "APP", key("c").flatten(), 20L, null, null),
                listOf(22L, "FOLDER", 0, 1, 0, 1, 1, "APP", key("d").flatten(), 20L, null, null),
                listOf(30L, "DESKTOP", 0, 1, 1, 2, 2, "WIDGET", null, null, 7, "w.p/w.p.Clock"),
            ),
            rows,
        )
        db.query("SELECT name, swipeAction, coverMode FROM folders WHERE id = 20").use { c ->
            c.moveToFirst()
            assertEquals(listOf("Games", "ACTION:LOCK_SCREEN", 1), listOf(c.getString(0), c.getString(1), c.getInt(2)))
        }
        db.query("SELECT pageCount FROM layout_meta WHERE id = 0").use { c -> c.moveToFirst(); assertEquals(2, c.getInt(0)) }
        db.query("SELECT COUNT(*) FROM app_customizations").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        db.close()
    }

    @Test
    fun migrate1To4_productionMigrationsOpenWithRoom() = runTest {
        createV1()
        val database = openWithRoom()
        val items = LayoutRepository(database).items.first()
        assertEquals(listOf(5L, 9L, 12L), items.map { it.id }.sorted())
        assertTrue(io.github.simplelauncher.apps.CustomizationRepository(database).all.first().isEmpty())
    }

    private fun createV4() {
        createV3()
        helper.runMigrationsAndValidate(name, 4, true, *ALL_MIGRATIONS).apply {
            execSQL(
                "INSERT INTO app_customizations (appKey, packageName, userSerial, label, iconPack, iconDrawable, iconFile, hidden) " +
                    "VALUES ('${key("a").flatten()}', 'a', 0, 'Mail', NULL, NULL, NULL, 0)",
            )
            close()
        }
    }

    @Test
    fun migrate4To5_keepsEverything() {
        createV4()
        val db = helper.runMigrationsAndValidate(name, 5, true, *ALL_MIGRATIONS)
        db.query("SELECT name, swipeAction, coverMode, iconPack, iconDrawable, iconFile FROM folders WHERE id = 20").use { c ->
            c.moveToFirst()
            assertEquals(listOf("Games", "ACTION:LOCK_SCREEN", 1), listOf(c.getString(0), c.getString(1), c.getInt(2)))
            assertTrue(c.isNull(3) && c.isNull(4) && c.isNull(5))
        }
        db.query("SELECT COUNT(*) FROM home_items").use { c -> c.moveToFirst(); assertEquals(6, c.getInt(0)) }
        db.query("SELECT label FROM app_customizations").use { c -> c.moveToFirst(); assertEquals("Mail", c.getString(0)) }
        db.close()
    }

    @Test
    fun migrate1To5_productionMigrationsOpenWithRoom() = runTest {
        createV1()
        val database = openWithRoom()
        assertEquals(listOf(5L, 9L, 12L), LayoutRepository(database).items.first().map { it.id }.sorted())
    }
}
