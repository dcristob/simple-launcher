package io.github.simplelauncher.nova

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Synthetic Nova backups for tests. The schema is Nova's (8.0.18 / 9.0.5) `favorites` table; the
 * content is always made up (`com.example.*`), never taken from a real backup.
 */
object NovaFixture {

    const val FAVORITES_SCHEMA =
        "CREATE TABLE favorites (_id INTEGER PRIMARY KEY,title TEXT,intent TEXT,container INTEGER,screen INTEGER," +
            "cellX REAL,cellY REAL,spanX REAL,spanY REAL,itemType INTEGER,appWidgetId INTEGER NOT NULL DEFAULT -1," +
            "iconPackage TEXT,iconResource TEXT,icon BLOB,appWidgetProvider TEXT,modified INTEGER NOT NULL DEFAULT 0," +
            "restored INTEGER NOT NULL DEFAULT 0,profileId INTEGER DEFAULT -1,rank INTEGER NOT NULL DEFAULT 0," +
            "options INTEGER NOT NULL DEFAULT 0, customIconSource TEXT, customIconLoadedState TEXT, flingUpIntent TEXT," +
            "flingDownIntent TEXT,zOrder INTEGER DEFAULT 0,novaFlags INTEGER NOT NULL DEFAULT 0, appWidgetSource INTEGER NOT NULL DEFAULT -1)"

    const val DRAWER_GROUPS_SCHEMA =
        "CREATE TABLE drawer_groups (_id INTEGER PRIMARY KEY, title TEXT, groupType TEXT, tabOrder INTEGER DEFAULT -1, hideApps BOOLEAN)"

    /** An app intent as Nova stores it. */
    fun appIntent(pkg: String, cls: String) =
        "#Intent;action=android.intent.action.MAIN;category=android.intent.category.LAUNCHER;launchFlags=0x10200000;" +
            "package=$pkg;component=$pkg/$cls;end"

    fun deepShortcutIntent(pkg: String) =
        "#Intent;action=android.intent.action.MAIN;category=com.android.launcher3.DEEP_SHORTCUT;launchFlags=0x10200000;" +
            "package=$pkg;component=$pkg/.Main;S.shortcut_id=s1;end"

    /** A Nova action as Nova stores it in a gesture or a folder swipe, with its label. */
    fun novaAction(token: String) =
        "Label$#Intent;action=com.teslacoilsw.launcher.ACTION;launchFlags=0x10000000;" +
            "component=com.teslacoilsw.launcher/.NovaShortcutHandler;S.LAUNCHER_ACTION=$token;end"

    fun app(id: Long, container: Long, screen: Int, x: Double, y: Double, pkg: String, rank: Int = 0, profileId: Long? = -1) =
        NovaRow(id, container, screen, x, y, 1.0, 1.0, 0, appIntent(pkg, ".Main"), null, profileId, rank, pkg, null)

    fun folder(id: Long, container: Long, screen: Int, x: Double, y: Double, title: String, flingUp: String? = null) =
        NovaRow(id, container, screen, x, y, 1.0, 1.0, 2, null, null, -1, 0, title, flingUp)

    fun widget(id: Long, screen: Int, x: Double, y: Double, spanX: Double, spanY: Double, provider: String) =
        NovaRow(id, -100, screen, x, y, spanX, spanY, 4, null, provider, -1, 0, null, null)

    /** Writes a `nova.db` with [rows] (and [drawerFolders] drawer category folders) to [file]. */
    fun db(file: File, rows: List<NovaRow>, drawerFolders: Int = 0, extraSql: List<String> = emptyList()): File {
        file.delete()
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            db.execSQL(FAVORITES_SCHEMA)
            db.execSQL(DRAWER_GROUPS_SCHEMA)
            db.execSQL("INSERT INTO drawer_groups (title, groupType, tabOrder) VALUES ('Apps', 'TAB_APPS', 0)")
            repeat(drawerFolders) { db.execSQL("INSERT INTO drawer_groups (title, groupType, hideApps) VALUES ('G$it', 'FOLDER_APP_GROUP', 1)") }
            db.beginTransaction()
            for (r in rows) {
                db.insertOrThrow(
                    "favorites", null,
                    ContentValues().apply {
                        put("_id", r.id)
                        if (r.container == null) putNull("container") else put("container", r.container)
                        put("screen", r.screen)
                        put("cellX", r.cellX)
                        put("cellY", r.cellY)
                        put("spanX", r.spanX)
                        put("spanY", r.spanY)
                        put("itemType", r.itemType)
                        put("intent", r.intent)
                        put("appWidgetProvider", r.provider)
                        if (r.profileId == null) putNull("profileId") else put("profileId", r.profileId)
                        put("rank", r.rank)
                        put("title", r.title)
                        put("flingUpIntent", r.flingUp)
                    },
                )
            }
            db.setTransactionSuccessful()
            db.endTransaction()
            extraSql.forEach(db::execSQL)
        } finally {
            db.close()
        }
        File(file.path + "-journal").delete()
        return file
    }

    /** `nova.xml` with the given values (Int, Boolean or String). */
    fun prefs(values: Map<String, Any>): String = buildString {
        append("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n")
        for ((k, v) in values) {
            when (v) {
                is Int -> append("    <int name=\"$k\" value=\"$v\" />\n")
                is Boolean -> append("    <boolean name=\"$k\" value=\"$v\" />\n")
                else -> append("    <string name=\"$k\">${v.toString().replace("&", "&amp;").replace("<", "&lt;")}</string>\n")
            }
        }
        append("</map>\n")
    }

    /**
     * A zip of the given entries, in order. [ZipOutputStream] refuses duplicate names, so a repeated
     * name is written with a same-length placeholder and patched back in the finished bytes.
     */
    fun zip(entries: List<Pair<String, ByteArray>>): ByteArray {
        val bytes = ByteArrayOutputStream()
        val seen = HashSet<String>()
        val patches = mutableListOf<Pair<String, String>>()
        ZipOutputStream(bytes).use { z ->
            for ((name, data) in entries) {
                val written = if (seen.add(name)) name else ("~" + patches.size).padEnd(name.length, '~').takeLast(name.length).also {
                    patches += it to name
                }
                z.putNextEntry(ZipEntry(written))
                z.write(data)
                z.closeEntry()
            }
        }
        var out = bytes.toByteArray()
        for ((from, to) in patches) out = replaceAll(out, from.toByteArray(), to.toByteArray())
        return out
    }

    private fun replaceAll(data: ByteArray, from: ByteArray, to: ByteArray): ByteArray {
        val out = data.copyOf()
        var i = 0
        while (i <= out.size - from.size) {
            if ((from.indices).all { out[i + it] == from[it] }) {
                to.copyInto(out, i)
                i += from.size
            } else {
                i++
            }
        }
        return out
    }

    /** A whole `.novabackup`: `nova.db` built from [rows] in [dir], `nova.xml` from [prefs] (if any), plus [extra] entries. */
    fun backup(
        dir: File,
        rows: List<NovaRow>,
        prefs: Map<String, Any>? = mapOf("desktop_grid_cols" to 5, "desktop_grid_rows" to 5, "dock_grid_cols" to 5, "workspace_screen_count" to 1),
        drawerFolders: Int = 0,
        extra: List<Pair<String, ByteArray>> = listOf("supportDetails.txt" to "Nova Launcher: test".toByteArray()),
    ): ByteArray {
        val db = db(File(dir, "fixture-${System.nanoTime()}.db"), rows, drawerFolders)
        val entries = mutableListOf("nova.db" to db.readBytes())
        db.delete()
        if (prefs != null) entries += "nova.xml" to prefs(prefs).toByteArray()
        entries += extra
        return zip(entries)
    }
}
