package io.github.simplelauncher.backup

import org.json.JSONObject

/** Turns a `backup.json` of schema [from] into schema `from + 1`. */
data class JsonMigration(val from: Int, val migrate: (JSONObject) -> JSONObject)

object BackupMigrations {
    /** Every step, oldest first. Empty: schema 1 is the first. Add a step whenever the schema changes. */
    val ALL: List<JsonMigration> = emptyList()
}
