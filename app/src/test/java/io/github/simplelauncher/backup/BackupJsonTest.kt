package io.github.simplelauncher.backup

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.layout.Container
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class BackupJsonTest {

    private val personal = AppRef("p", "p.Main", ProfileKind.PERSONAL)
    private val work = AppRef("w", "w.Main", ProfileKind.WORK)
    private val priv = AppRef("s", "s.Main", ProfileKind.PRIVATE)

    private fun sample() = Backup(
        createdAt = 1_765_000_000_000,
        appVersion = "0.1.0",
        pageCount = 3,
        items = listOf(
            BackupItem.App(Container.DESKTOP, 0, 1, 2, personal),
            BackupItem.Folder(Container.DOCK, 0, 2, 0, "Tools", true, BackupSwipe.App(1), BackupIcon.Image("abc-1.png"), listOf(personal, work)),
            BackupItem.Folder(Container.DESKTOP, 1, 0, 0, "", false, BackupSwipe.None, BackupIcon.Pack("pk", "dr"), listOf(priv)),
            BackupItem.Folder(Container.DESKTOP, 1, 1, 0, "A", false, BackupSwipe.FirstApp, null, listOf(priv)),
            BackupItem.Folder(Container.DESKTOP, 1, 2, 0, "B", false, BackupSwipe.Action("LOCK_SCREEN"), null, listOf(priv)),
            BackupItem.Folder(Container.DESKTOP, 1, 3, 0, "C", false, BackupSwipe.LaunchApp(work), null, listOf(priv)),
            BackupItem.Widget(Container.DESKTOP, 2, 0, 0, 4, 2, AppRef("wp", "wp.Provider", ProfileKind.PERSONAL)),
        ),
        customizations = listOf(
            BackupCustomization(personal, "Mail", BackupIcon.Pack("pk", "mail"), false),
            BackupCustomization(work, null, BackupIcon.Image("abc-2.png"), true),
            BackupCustomization(priv, "S", null, false),
        ),
        settings = mapOf(
            "grid.columns" to SettingValue.Int(4),
            "dock.color" to SettingValue.Long(4_278_190_335),
            "icons.pack" to SettingValue.Str("com.pack"),
            "general.lockLayout" to SettingValue.Bool(true),
            "gesture.SWIPE_UP" to SettingValue.App(work),
        ),
    )

    private fun assertError(expected: BackupError, block: () -> Unit) {
        try {
            block()
            fail("expected $expected")
        } catch (e: BackupException) {
            assertEquals(expected, e.error)
        }
    }

    @Test fun encodeDecodeRoundTrip() {
        val b = sample()
        assertEquals(b, BackupJson.decode(BackupJson.encode(b)))
    }

    @Test fun schemaFieldsAsDocumented() {
        val o = JSONObject(BackupJson.encode(sample()))
        assertEquals("io.github.simplelauncher.backup", o.getString("format"))
        assertEquals(1, o.getInt("schemaVersion"))
        val first = o.getJSONObject("layout").getJSONArray("items").getJSONObject(0)
        assertEquals("app", first.getString("type"))
        assertEquals("DESKTOP", first.getString("container"))
        assertEquals("PERSONAL", first.getJSONObject("app").getString("profile"))
        assertEquals("p", first.getJSONObject("app").getString("package"))
        assertEquals(4, o.getJSONObject("settings").getJSONObject("grid.columns").getInt("int"))
        assertEquals("w", o.getJSONObject("settings").getJSONObject("gesture.SWIPE_UP").getJSONObject("app").getString("package"))
        assertEquals(3, o.getJSONObject("layout").getInt("pageCount"))
    }

    @Test fun newerVersionRefused() {
        val o = JSONObject(BackupJson.encode(sample())).put("schemaVersion", 2)
        assertError(BackupError.TOO_NEW) { BackupJson.decode(o.toString()) }
    }

    @Test fun olderVersionMigrated() {
        val o = JSONObject(BackupJson.encode(sample())).put("schemaVersion", 0)
        val layout = o.getJSONObject("layout")
        layout.put("pages", layout.remove("pageCount"))
        val step = JsonMigration(0) { json ->
            json.getJSONObject("layout").let { it.put("pageCount", it.remove("pages")) }
            json
        }
        assertEquals(3, BackupJson.decode(o.toString(), listOf(step)).pageCount)
    }

    @Test fun missingStepIsDamaged() {
        val o = JSONObject(BackupJson.encode(sample())).put("schemaVersion", 0)
        assertError(BackupError.DAMAGED) { BackupJson.decode(o.toString(), emptyList()) }
        val none = JSONObject(BackupJson.encode(sample())).apply { remove("schemaVersion") }
        assertError(BackupError.DAMAGED) { BackupJson.decode(none.toString()) }
    }

    @Test fun wrongFormatRefused() {
        assertError(BackupError.NOT_A_BACKUP) { BackupJson.decode("""{"format":"nova","schemaVersion":1}""") }
        assertError(BackupError.NOT_A_BACKUP) { BackupJson.decode("[]") }
        assertError(BackupError.DAMAGED) { BackupJson.decode("{") }
    }

    private fun withFirstItem(change: (JSONObject) -> Unit): String {
        val o = JSONObject(BackupJson.encode(sample()))
        change(o.getJSONObject("layout").getJSONArray("items").getJSONObject(0))
        return o.toString()
    }

    private fun withFolder(change: (JSONObject) -> Unit): String {
        val o = JSONObject(BackupJson.encode(sample()))
        change(o.getJSONObject("layout").getJSONArray("items").getJSONObject(1))
        return o.toString()
    }

    @Test fun badValuesAreDamaged() {
        assertError(BackupError.DAMAGED) { BackupJson.decode(withFirstItem { it.put("container", "FOLDER") }) }
        assertError(BackupError.DAMAGED) { BackupJson.decode(withFirstItem { it.put("page", -1) }) }
        assertError(BackupError.DAMAGED) { BackupJson.decode(withFirstItem { it.getJSONObject("app").put("profile", "GUEST") }) }
        assertError(BackupError.DAMAGED) { BackupJson.decode(withFirstItem { it.put("type", "shortcut") }) }
        assertError(BackupError.DAMAGED) { BackupJson.decode(withFolder { it.put("icon", JSONObject().put("image", "../x.png")) }) }
        assertError(BackupError.DAMAGED) { BackupJson.decode(withFolder { it.put("swipe", JSONObject().put("type", "APP").put("index", -1)) }) }
        assertError(BackupError.DAMAGED) { BackupJson.decode(withFolder { it.put("swipe", JSONObject().put("type", "APP").put("index", 2)) }) }
        val widgetSpan = JSONObject(BackupJson.encode(sample())).apply {
            getJSONObject("layout").getJSONArray("items").getJSONObject(6).put("spanX", 0)
        }
        assertError(BackupError.DAMAGED) { BackupJson.decode(widgetSpan.toString()) }
        val badSetting = JSONObject(BackupJson.encode(sample())).apply {
            getJSONObject("settings").put("grid.rows", JSONObject().put("float", 1.5))
        }
        assertError(BackupError.DAMAGED) { BackupJson.decode(badSetting.toString()) }
    }

    @Test fun limitsEnforced() {
        val many = JSONObject(BackupJson.encode(sample())).apply {
            val items = JSONArray()
            val one = getJSONObject("layout").getJSONArray("items").getJSONObject(0)
            repeat(10_001) { items.put(one) }
            getJSONObject("layout").put("items", items)
        }
        assertError(BackupError.TOO_LARGE) { BackupJson.decode(many.toString()) }
        val pages = JSONObject(BackupJson.encode(sample())).apply { getJSONObject("layout").put("pageCount", 101) }
        assertError(BackupError.TOO_LARGE) { BackupJson.decode(pages.toString()) }
        assertError(BackupError.TOO_LARGE) { BackupJson.decode(withFolder { it.put("name", "x".repeat(1_025)) }) }
    }

    @Test fun deepNestingIsDamaged() {
        val deep = "{\"a\":".repeat(100_000)
        assertError(BackupError.DAMAGED) { BackupJson.decode(deep) }
    }

    @Test fun folderAppsCountTowardMaxItems() {
        val app = JSONObject().put("package", "p").put("class", "p.Main").put("profile", "PERSONAL")
        val json = withFolder { folder -> folder.put("apps", JSONArray().apply { repeat(BackupJson.MAX_ITEMS) { put(app) } }) }
        assertError(BackupError.TOO_LARGE) { BackupJson.decode(json) }
    }
}
