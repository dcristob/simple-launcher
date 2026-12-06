package io.github.simplelauncher.backup

import io.github.simplelauncher.layout.LayoutConfig
import io.github.simplelauncher.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
 * Written inside the layout transaction, deleted after the settings are; one left over from a crash
 * is finished at the next start, before the layout reads its grid, if its transaction committed.
 */
class PendingSettings(private val file: File) {

    /** Settings [values] for the import whose rows start at [firstId] ([rows] of them). */
    data class Pending(val firstId: Long, val rows: Int, val values: Map<String, Any>)

    /**
     * Writes [values] (Int, Long, Boolean or String) atomically (a temp file, synced, then renamed),
     * tagged with the import's first row id and row count, so a journal whose transaction never
     * committed can be told apart at the next start.
     */
    fun write(values: Map<String, Any>, firstId: Long, rows: Int) {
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
        val root = JSONObject().put("firstId", firstId).put("rows", rows).put("settings", json)
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        FileOutputStream(tmp).use { out ->
            out.write(root.toString().toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
        if (!tmp.renameTo(file)) {
            tmp.delete()
            throw java.io.IOException("rename failed")
        }
    }

    /** The pending settings, or null if there are none (or the file can't be read). */
    fun read(): Pending? {
        if (!file.isFile) return null
        return runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val json = root.getJSONObject("settings")
            val values = json.keys().asSequence().associateWith { k ->
                val o = json.getJSONObject(k)
                when {
                    o.has("int") -> o.getInt("int")
                    o.has("long") -> o.getLong("long")
                    o.has("bool") -> o.getBoolean("bool")
                    else -> o.getString("string")
                }
            }
            Pending(root.getLong("firstId"), root.getInt("rows"), values)
        }.getOrNull()
    }

    fun delete() {
        file.delete()
    }

    /**
     * Writes pending settings, if any, then forgets them. A journal whose import didn't commit
     * ([committed] false: the process died before the transaction ended) is discarded, so the old
     * layout never gets the backup's settings. False if the settings couldn't be written (kept for next time).
     */
    suspend fun finish(settings: SettingsRepository, committed: suspend (firstId: Long, rows: Int) -> Boolean): Boolean {
        val pending = withContext(Dispatchers.IO) { read() }
        if (pending == null || !committed(pending.firstId, pending.rows)) {
            withContext(Dispatchers.IO) { delete() }
            return true
        }
        if (!settings.replaceAll(pending.values)) return false
        withContext(Dispatchers.IO) { delete() }
        return true
    }
}

/**
 * The stored grid, read only after any interrupted import's settings are written. A failed write is
 * retried a few times before the stored grid is used anyway (the journal is then kept for the next start).
 */
fun layoutConfigFlow(
    pending: PendingSettings,
    settings: SettingsRepository,
    committed: suspend (firstId: Long, rows: Int) -> Boolean,
): Flow<LayoutConfig> = flow {
    for (attempt in 0 until FINISH_ATTEMPTS) {
        if (runCatching { pending.finish(settings, committed) }.getOrDefault(false)) break
        delay(FINISH_RETRY_MS)
    }
    emitAll(settings.storedAppearance.map { it.layout })
}

private const val FINISH_ATTEMPTS = 3
private const val FINISH_RETRY_MS = 1_000L
