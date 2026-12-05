package io.github.simplelauncher.apps

import androidx.room.withTransaction
import io.github.simplelauncher.layout.AppPresence
import io.github.simplelauncher.layout.db.AppCustomizationEntity
import io.github.simplelauncher.layout.db.LauncherDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Per-app names, icons and hidden flags. Each write is one transaction; empty rows are deleted. */
class CustomizationRepository(private val db: LauncherDatabase) {

    private val dao = db.customizationDao()

    val all: Flow<Map<AppKey, AppCustomization>> = dao.observeAll().map { rows ->
        rows.mapNotNull { row -> row.toModel()?.let { it.key to it } }.toMap()
    }

    /** Renames [key]; a blank [label] goes back to the app's own name. */
    suspend fun setLabel(key: AppKey, label: String?) {
        val clean = label?.trim()?.takeIf { it.isNotEmpty() }
        update(key) { it.copy(label = clean) }
    }

    /** Sets or clears [key]'s icon; returns the image file it replaced (the caller deletes it), if any. */
    suspend fun setIcon(key: AppKey, icon: IconOverride?): String? {
        var replaced: String? = null
        update(key) { row ->
            replaced = row.iconFile?.takeIf { (icon as? IconOverride.Image)?.file != it }
            val pack = icon as? IconOverride.Pack
            row.copy(iconPack = pack?.packageName, iconDrawable = pack?.drawable, iconFile = (icon as? IconOverride.Image)?.file)
        }
        return replaced
    }

    suspend fun setHidden(key: AppKey, hidden: Boolean) = update(key) { it.copy(hidden = hidden) }

    /** Forgets every app of an uninstalled package for that user; returns their image files. */
    suspend fun removePackage(packageName: String, userSerial: Long): List<String> = db.withTransaction {
        val files = dao.forPackage(packageName, userSerial).mapNotNull { it.iconFile }
        dao.deletePackage(packageName, userSerial)
        files
    }

    /**
     * Brings the rows in line with what is installed, as [check] reports it: rows of [AppPresence.Missing]
     * apps are deleted, [AppPresence.Moved] ones follow the app to its new activity (unless that one is
     * already customized, which wins), anything else is kept. Returns the image files no row uses any more.
     */
    suspend fun reconcile(check: suspend (AppKey) -> AppPresence): List<String> {
        val verdicts = dao.allRows().mapNotNull { row ->
            val key = AppKey.unflatten(row.appKey) ?: return@mapNotNull null
            row.appKey to check(key)
        }.filter { it.second is AppPresence.Missing || it.second is AppPresence.Moved }
        if (verdicts.isEmpty()) return emptyList()
        return db.withTransaction {
            val dropped = mutableListOf<String>()
            for ((flat, presence) in verdicts) {
                val row = dao.get(flat) ?: continue
                dao.delete(flat)
                val to = (presence as? AppPresence.Moved)?.to
                if (to != null && dao.get(to.flatten()) == null) {
                    dao.put(row.copy(appKey = to.flatten(), packageName = to.packageName, userSerial = to.userSerial))
                } else {
                    row.iconFile?.let { dropped += it }
                }
            }
            dropped
        }
    }

    suspend fun imageFiles(): Set<String> = dao.iconFiles().toSet()

    private suspend fun update(key: AppKey, change: (AppCustomizationEntity) -> AppCustomizationEntity) {
        db.withTransaction {
            val flat = key.flatten()
            val row = change(dao.get(flat) ?: AppCustomizationEntity(flat, key.packageName, key.userSerial))
            val empty = row.label == null && row.iconFile == null && (row.iconPack == null || row.iconDrawable == null) && !row.hidden
            if (empty) dao.delete(flat) else dao.put(row)
        }
    }

    private fun AppCustomizationEntity.toModel(): AppCustomization? {
        val key = AppKey.unflatten(appKey) ?: return null
        val icon = when {
            iconFile != null -> IconOverride.Image(iconFile)
            iconPack != null && iconDrawable != null -> IconOverride.Pack(iconPack, iconDrawable)
            else -> null
        }
        return AppCustomization(key, label, icon, hidden)
    }
}
