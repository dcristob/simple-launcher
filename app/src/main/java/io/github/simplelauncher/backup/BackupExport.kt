package io.github.simplelauncher.backup

import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.gestures.ActionCodec
import io.github.simplelauncher.gestures.LauncherAction
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.layout.LayoutRepository
import io.github.simplelauncher.layout.db.AppCustomizationEntity
import io.github.simplelauncher.layout.db.FolderEntity
import io.github.simplelauncher.layout.db.HomeItemEntity
import io.github.simplelauncher.widget.WidgetProvider

/** Everything the database holds, read in one transaction. */
data class DbSnapshot(
    val items: List<HomeItemEntity>,
    val folders: List<FolderEntity>,
    val pageCount: Int,
    val customizations: List<AppCustomizationEntity>,
)

/** Stored state → [Backup]. Pure. */
object BackupExport {

    private const val GESTURE_PREFIX = "gesture."
    private const val APP_TOKEN = "APP:"

    /**
     * Rows whose profile no longer exists here (no kind for their serial) are left out, and so is a
     * folder left with no apps; images that aren't on disk ([imageExists] false) lose their reference.
     */
    fun toBackup(
        db: DbSnapshot,
        settings: Map<String, Any>,
        profiles: ProfileMap,
        imageExists: (String) -> Boolean,
        now: Long,
        appVersion: String,
    ): Backup {
        fun ref(key: AppKey): AppRef? = profiles.kindOf(key.userSerial)?.let { AppRef(key.packageName, key.className, it) }
        fun ref(flat: String?): AppRef? = flat?.let(AppKey::unflatten)?.let(::ref)
        fun icon(pack: String?, drawable: String?, file: String?): BackupIcon? = when {
            file != null -> if (imageExists(file)) BackupIcon.Image(file) else null
            pack != null && drawable != null -> BackupIcon.Pack(pack, drawable)
            else -> null
        }

        val folders = db.folders.associateBy { it.id }
        val entries = db.items.filter { it.container == Container.FOLDER.name && it.folderId != null }
            .sortedWith(compareBy({ it.x }, { it.id }))
            .groupBy { it.folderId!! }

        val items = db.items.mapNotNull { row ->
            val container = when (row.container) {
                Container.DESKTOP.name -> Container.DESKTOP
                Container.DOCK.name -> Container.DOCK
                else -> return@mapNotNull null
            }
            when (row.kind) {
                HomeItemEntity.KIND_FOLDER -> {
                    val kept = entries[row.id].orEmpty().mapNotNull { e -> ref(e.appKey)?.let { e.id to it } }
                    if (kept.isEmpty()) return@mapNotNull null
                    val meta = folders[row.id]
                    BackupItem.Folder(
                        container, row.page, row.x, row.y,
                        name = meta?.name.orEmpty(),
                        coverMode = meta?.coverMode ?: false,
                        swipe = swipe(meta, kept.map { it.first }, ::ref),
                        icon = meta?.let { icon(it.iconPack, it.iconDrawable, it.iconFile) },
                        apps = kept.map { it.second },
                    )
                }
                HomeItemEntity.KIND_WIDGET -> {
                    val p = WidgetProvider.of(row.widgetProvider, row.userSerial) ?: return@mapNotNull null
                    val provider = ref(AppKey(p.packageName, p.className, p.userSerial)) ?: return@mapNotNull null
                    BackupItem.Widget(container, row.page, row.x, row.y, row.spanX, row.spanY, provider)
                }
                else -> ref(row.appKey)?.let { BackupItem.App(container, row.page, row.x, row.y, it) }
            }
        }

        val customizations = db.customizations.mapNotNull { c ->
            ref(c.appKey)?.let { BackupCustomization(it, c.label, icon(c.iconPack, c.iconDrawable, c.iconFile), c.hidden) }
        }

        val values = settings.mapNotNull { (k, v) ->
            val value = when (v) {
                is Int -> SettingValue.Int(v)
                is Long -> SettingValue.Long(v)
                is Boolean -> SettingValue.Bool(v)
                is String -> if (k.startsWith(GESTURE_PREFIX) && v.startsWith(APP_TOKEN)) {
                    ref(v.removePrefix(APP_TOKEN))?.let { SettingValue.App(it) }
                } else {
                    SettingValue.Str(v)
                }
                else -> null
            }
            value?.let { k to it }
        }.toMap()

        return Backup(now, appVersion, db.pageCount, items, customizations, values)
    }

    /** A folder's stored swipe as a [BackupSwipe]; anything unreadable is FirstApp, as the layout reads it. */
    private fun swipe(meta: FolderEntity?, entryIds: List<Long>, ref: (AppKey) -> AppRef?): BackupSwipe {
        val stored = meta?.swipeAction ?: return BackupSwipe.FirstApp
        return when {
            stored == LayoutRepository.SWIPE_NONE -> BackupSwipe.None
            stored == LayoutRepository.SWIPE_APP ->
                (meta.swipeEntryId?.let(entryIds::indexOf) ?: -1).takeIf { it >= 0 }?.let { BackupSwipe.App(it) } ?: BackupSwipe.FirstApp
            stored.startsWith(LayoutRepository.SWIPE_ACTION_PREFIX) -> {
                val token = stored.removePrefix(LayoutRepository.SWIPE_ACTION_PREFIX)
                when (val action = ActionCodec.decode(token)) {
                    null -> BackupSwipe.FirstApp
                    is LauncherAction.LaunchApp -> ref(action.app)?.let { BackupSwipe.LaunchApp(it) } ?: BackupSwipe.FirstApp
                    else -> BackupSwipe.Action(token)
                }
            }
            else -> BackupSwipe.FirstApp
        }
    }
}
