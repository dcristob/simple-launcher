package io.github.simplelauncher.backup

import io.github.simplelauncher.layout.LayoutConfig
import io.github.simplelauncher.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * The settings of an import whose layout is committed but whose settings may not be written yet.
 * Written before the layout transaction, deleted after the settings are; one left over from a crash
 * is finished at the next start, before the layout reads its grid.
 */
class PendingSettings(private val file: File) {

    /** Writes [values] (Int, Long, Boolean or String) atomically: a temp file, synced, then renamed. */
    fun write(values: Map<String, Any>) {
        val json = JSONObject()
        for ((k, v) in values) {
            val typed = when (v) {
                is Int -> JSONObject().put("int", v)
                is Long -> JSONObject().put("long", v)
                is Boolean -> JSONObject().put("bool", v)
                is String -> JSONObject().put("string", v)
                else -> continue
            }
            json.put(k, typed)
        }
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        FileOutputStream(tmp).use { out ->
            out.write(json.toString().toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
        if (!tmp.renameTo(file)) {
            tmp.delete()
            throw java.io.IOException("rename failed")
        }
    }

    /** The pending values, or null if there are none (or the file can't be read). */
    fun read(): Map<String, Any>? {
        if (!file.isFile) return null
        return runCatching {
            val json = JSONObject(file.readText(Charsets.UTF_8))
            json.keys().asSequence().associateWith { k ->
                val o = json.getJSONObject(k)
                when {
                    o.has("int") -> o.getInt("int")
                    o.has("long") -> o.getLong("long")
                    o.has("bool") -> o.getBoolean("bool")
                    else -> o.getString("string")
                }
            }
        }.getOrNull()
    }

    fun delete() {
        file.delete()
    }

    /** Writes pending settings, if any, then forgets them. False if they couldn't be written (kept for next time). */
    suspend fun finish(settings: SettingsRepository): Boolean {
        val values = withContext(Dispatchers.IO) { read() } ?: return true.also { withContext(Dispatchers.IO) { delete() } }
        if (!settings.replaceAll(values)) return false
        withContext(Dispatchers.IO) { delete() }
        return true
    }
}

/** The stored grid, read only after any interrupted import's settings are written. */
fun layoutConfigFlow(pending: PendingSettings, settings: SettingsRepository): Flow<LayoutConfig> = flow {
    runCatching { pending.finish(settings) }
    emitAll(settings.storedAppearance.map { it.layout })
}
