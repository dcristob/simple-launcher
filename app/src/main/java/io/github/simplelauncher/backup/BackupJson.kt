package io.github.simplelauncher.backup

import io.github.simplelauncher.apps.CustomIconFiles
import io.github.simplelauncher.layout.Container
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * `backup.json`: field names are persisted, never rename one. [decode] accepts only what [encode]
 * could have written (after migrating an older schema); anything else is refused with a
 * [BackupException], never half-read.
 */
object BackupJson {
    const val FORMAT = "io.github.simplelauncher.backup"
    const val SCHEMA_VERSION = 1

    const val MAX_ITEMS = 10_000
    const val MAX_PAGES = 100
    const val MAX_CUSTOMIZATIONS = 10_000
    const val MAX_SETTINGS = 1_000
    const val MAX_STRING = 1_024
    const val MAX_SPAN = 100

    /** Deeper nesting than any backup has; checked before parsing, as org.json parses recursively. */
    private const val MAX_DEPTH = 32

    fun encode(b: Backup): String = JSONObject()
        .put("format", FORMAT)
        .put("schemaVersion", SCHEMA_VERSION)
        .put("createdAt", b.createdAt)
        .put("appVersion", b.appVersion)
        .put(
            "layout",
            JSONObject().put("pageCount", b.pageCount).put("items", JSONArray().apply { b.items.forEach { put(item(it)) } }),
        )
        .put("customizations", JSONArray().apply { b.customizations.forEach { put(customization(it)) } })
        .put("settings", JSONObject().apply { b.settings.forEach { (k, v) -> put(k, setting(v)) } })
        .toString()

    /** Reads a backup, migrating an older schema through [migrations]. Throws [BackupException]. */
    fun decode(text: String, migrations: List<JsonMigration> = BackupMigrations.ALL): Backup {
        if (tooDeep(text)) throw BackupException(BackupError.DAMAGED)
        val root = try {
            org.json.JSONTokener(text).nextValue()
        } catch (e: JSONException) {
            throw BackupException(BackupError.DAMAGED, e)
        } catch (e: StackOverflowError) {
            throw BackupException(BackupError.DAMAGED, e)
        }
        if (root !is JSONObject || root.opt("format") != FORMAT) throw BackupException(BackupError.NOT_A_BACKUP)
        return try {
            read(migrate(root, migrations))
        } catch (e: BackupException) {
            throw e
        } catch (e: JSONException) {
            throw BackupException(BackupError.DAMAGED, e)
        } catch (e: ClassCastException) {
            throw BackupException(BackupError.DAMAGED, e)
        } catch (e: IllegalArgumentException) {
            throw BackupException(BackupError.DAMAGED, e)
        } catch (e: StackOverflowError) {
            throw BackupException(BackupError.DAMAGED, e)
        }
    }

    private fun migrate(root: JSONObject, migrations: List<JsonMigration>): JSONObject {
        var version = root.opt("schemaVersion") as? Int ?: damaged()
        if (version > SCHEMA_VERSION) throw BackupException(BackupError.TOO_NEW)
        if (version < 0) damaged()
        var json = root
        while (version < SCHEMA_VERSION) {
            val step = migrations.firstOrNull { it.from == version } ?: damaged()
            json = step.migrate(json)
            version++
        }
        return json
    }

    // ---- encode ----

    private fun ref(a: AppRef) = JSONObject().put("package", a.packageName).put("class", a.className).put("profile", a.profile.name)

    private fun icon(i: BackupIcon) = when (i) {
        is BackupIcon.Pack -> JSONObject().put("pack", i.packageName).put("drawable", i.drawable)
        is BackupIcon.Image -> JSONObject().put("image", i.file)
    }

    private fun swipe(s: BackupSwipe) = when (s) {
        BackupSwipe.None -> JSONObject().put("type", "NONE")
        BackupSwipe.FirstApp -> JSONObject().put("type", "FIRST_APP")
        is BackupSwipe.App -> JSONObject().put("type", "APP").put("index", s.index)
        is BackupSwipe.Action -> JSONObject().put("type", "ACTION").put("action", s.token)
        is BackupSwipe.LaunchApp -> JSONObject().put("type", "ACTION").put("app", ref(s.app))
    }

    private fun item(i: BackupItem): JSONObject {
        val o = JSONObject().put("container", i.container.name).put("page", i.page).put("x", i.x).put("y", i.y)
        when (i) {
            is BackupItem.App -> o.put("type", "app").put("app", ref(i.app))
            is BackupItem.Folder -> {
                o.put("type", "folder").put("name", i.name).put("coverMode", i.coverMode).put("swipe", swipe(i.swipe))
                i.icon?.let { o.put("icon", icon(it)) }
                o.put("apps", JSONArray().apply { i.apps.forEach { put(ref(it)) } })
            }
            is BackupItem.Widget -> o.put("type", "widget").put("spanX", i.spanX).put("spanY", i.spanY).put("provider", ref(i.provider))
        }
        return o
    }

    private fun customization(c: BackupCustomization): JSONObject {
        val o = JSONObject().put("app", ref(c.app)).put("hidden", c.hidden)
        c.label?.let { o.put("label", it) }
        c.icon?.let { o.put("icon", icon(it)) }
        return o
    }

    private fun setting(v: SettingValue): JSONObject = when (v) {
        is SettingValue.Int -> JSONObject().put("int", v.value)
        is SettingValue.Long -> JSONObject().put("long", v.value)
        is SettingValue.Bool -> JSONObject().put("bool", v.value)
        is SettingValue.Str -> JSONObject().put("string", v.value)
        is SettingValue.App -> JSONObject().put("app", ref(v.value))
    }

    // ---- decode ----

    private fun damaged(): Nothing = throw BackupException(BackupError.DAMAGED)
    private fun tooLarge(): Nothing = throw BackupException(BackupError.TOO_LARGE)

    private fun read(o: JSONObject): Backup {
        val layout = o.obj("layout")
        val pageCount = layout.int("pageCount")
        if (pageCount < 1) damaged()
        if (pageCount > MAX_PAGES) tooLarge()
        val items = layout.array("items")
        if (items.length() > MAX_ITEMS) tooLarge()
        // Folder apps are rows too.
        if (items.length() + items.objects().sumOf { it.optJSONArray("apps")?.length() ?: 0 } > MAX_ITEMS) tooLarge()
        val customizations = o.array("customizations")
        if (customizations.length() > MAX_CUSTOMIZATIONS) tooLarge()
        val settings = o.obj("settings")
        if (settings.length() > MAX_SETTINGS) tooLarge()
        return Backup(
            createdAt = o.long("createdAt"),
            appVersion = o.str("appVersion"),
            pageCount = pageCount,
            items = items.objects().map(::readItem),
            customizations = customizations.objects().map(::readCustomization),
            settings = settings.keys().asSequence().associate { k -> string(k) to readSetting(settings.obj(k)) },
        )
    }

    private fun readItem(o: JSONObject): BackupItem {
        val container = when (o.str("container")) {
            "DESKTOP" -> Container.DESKTOP
            "DOCK" -> Container.DOCK
            else -> damaged()
        }
        val page = o.int("page")
        if (page < 0) damaged()
        if (page >= MAX_PAGES) tooLarge()
        val x = o.int("x").also { if (it !in 0 until MAX_SPAN) damaged() }
        val y = o.int("y").also { if (it !in 0 until MAX_SPAN) damaged() }
        return when (o.str("type")) {
            "app" -> BackupItem.App(container, page, x, y, readRef(o.obj("app")))
            "folder" -> {
                val apps = o.array("apps").objects().map(::readRef)
                val swipe = readSwipe(o.obj("swipe"))
                if (swipe is BackupSwipe.App && swipe.index !in apps.indices) damaged()
                BackupItem.Folder(
                    container, page, x, y,
                    name = o.str("name"),
                    coverMode = o.bool("coverMode"),
                    swipe = swipe,
                    icon = o.optObj("icon")?.let(::readIcon),
                    apps = apps,
                )
            }
            "widget" -> {
                val spanX = o.int("spanX").also { if (it !in 1..MAX_SPAN) damaged() }
                val spanY = o.int("spanY").also { if (it !in 1..MAX_SPAN) damaged() }
                BackupItem.Widget(container, page, x, y, spanX, spanY, readRef(o.obj("provider")))
            }
            else -> damaged()
        }
    }

    private fun readRef(o: JSONObject): AppRef {
        val profile = ProfileKind.entries.firstOrNull { it.name == o.str("profile") } ?: damaged()
        val pkg = o.str("package").also { if (it.isEmpty()) damaged() }
        val cls = o.str("class").also { if (it.isEmpty()) damaged() }
        return AppRef(pkg, cls, profile)
    }

    private fun readIcon(o: JSONObject): BackupIcon = when {
        o.has("image") -> BackupIcon.Image(o.str("image").also { if (!CustomIconFiles.isValidName(it)) damaged() })
        o.has("pack") -> BackupIcon.Pack(o.str("pack"), o.str("drawable"))
        else -> damaged()
    }

    private fun readSwipe(o: JSONObject): BackupSwipe = when (o.str("type")) {
        "NONE" -> BackupSwipe.None
        "FIRST_APP" -> BackupSwipe.FirstApp
        "APP" -> BackupSwipe.App(o.int("index").also { if (it < 0) damaged() })
        "ACTION" -> when {
            o.has("app") -> BackupSwipe.LaunchApp(readRef(o.obj("app")))
            else -> BackupSwipe.Action(o.str("action"))
        }
        else -> damaged()
    }

    private fun readCustomization(o: JSONObject) = BackupCustomization(
        app = readRef(o.obj("app")),
        label = if (o.has("label")) o.str("label") else null,
        icon = o.optObj("icon")?.let(::readIcon),
        hidden = o.bool("hidden"),
    )

    private fun readSetting(o: JSONObject): SettingValue {
        if (o.length() != 1) damaged()
        return when (o.keys().next()) {
            "int" -> SettingValue.Int(o.int("int"))
            "long" -> SettingValue.Long(o.long("long"))
            "bool" -> SettingValue.Bool(o.bool("bool"))
            "string" -> SettingValue.Str(o.str("string"))
            "app" -> SettingValue.App(readRef(o.obj("app")))
            else -> damaged()
        }
    }

    // ---- strict accessors: a wrong type is damage, never a coercion ----

    private fun string(s: String): String = if (s.length > MAX_STRING) tooLarge() else s
    private fun JSONObject.str(k: String): String = string(opt(k) as? String ?: damaged())
    private fun JSONObject.bool(k: String): Boolean = opt(k) as? Boolean ?: damaged()
    private fun JSONObject.obj(k: String): JSONObject = opt(k) as? JSONObject ?: damaged()
    private fun JSONObject.optObj(k: String): JSONObject? = if (has(k)) obj(k) else null
    private fun JSONObject.array(k: String): JSONArray = opt(k) as? JSONArray ?: damaged()
    private fun JSONObject.int(k: String): Int = opt(k) as? Int ?: damaged()
    private fun JSONObject.long(k: String): Long = when (val v = opt(k)) {
        is Int -> v.toLong()
        is Long -> v
        else -> damaged()
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { opt(it) as? JSONObject ?: damaged() }

    /** True if brackets nest deeper than [MAX_DEPTH] (outside strings). */
    private fun tooDeep(text: String): Boolean {
        var depth = 0
        var inString = false
        var escaped = false
        for (c in text) {
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{', '[' -> if (++depth > MAX_DEPTH) return true
                '}', ']' -> depth--
            }
        }
        return false
    }
}
