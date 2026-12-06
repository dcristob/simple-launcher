package io.github.simplelauncher.backup

import androidx.datastore.preferences.core.mutablePreferencesOf
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.gestures.ActionCodec
import io.github.simplelauncher.gestures.LauncherAction
import io.github.simplelauncher.layout.AppPresence
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.layout.FolderEntry
import io.github.simplelauncher.layout.HomeItem
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.layout.LayoutConfig
import io.github.simplelauncher.layout.LayoutFit
import io.github.simplelauncher.layout.LayoutRepository
import io.github.simplelauncher.layout.db.AppCustomizationEntity
import io.github.simplelauncher.layout.db.FolderEntity
import io.github.simplelauncher.layout.db.HomeItemEntity
import io.github.simplelauncher.settings.AppearanceCodec
import io.github.simplelauncher.settings.SettingsCodec
import io.github.simplelauncher.widget.WidgetProvider

/** What an import did not bring over, and what needs the user afterwards. */
data class ImportReport(
    /** Distinct apps (layout, customizations, gestures) not installed here, or in a profile this device lacks. */
    val skippedApps: Int = 0,
    val skippedWidgets: Int = 0,
    /** Folders none of whose apps are installed. */
    val droppedFolders: Int = 0,
    /** Widgets restored as "Tap to set up" placeholders. */
    val widgetsToSetUp: Int = 0,
    /** The restored icon pack, when it isn't installed. */
    val missingIconPack: String? = null,
    /** The layout is restored but the settings couldn't be written yet; they are written at the next start. */
    val settingsPending: Boolean = false,
)

/** A layout item with its apps resolved to this install's keys. */
sealed interface RestoredItem {
    val container: Container
    val page: Int
    val x: Int
    val y: Int

    data class App(override val container: Container, override val page: Int, override val x: Int, override val y: Int, val key: AppKey) : RestoredItem

    /** [swipeAction] as `folders.swipeAction` stores it; with SWIPE_APP, [swipeIndex] is a position in [apps]. */
    data class Folder(
        override val container: Container,
        override val page: Int,
        override val x: Int,
        override val y: Int,
        val name: String,
        val coverMode: Boolean,
        val swipeAction: String,
        val swipeIndex: Int?,
        val icon: BackupIcon?,
        val apps: List<AppKey>,
    ) : RestoredItem

    data class Widget(
        override val container: Container,
        override val page: Int,
        override val x: Int,
        override val y: Int,
        val spanX: Int,
        val spanY: Int,
        val provider: WidgetProvider,
    ) : RestoredItem
}

/** A backup resolved against this install, ready to be written. */
data class RestorePlan(
    val items: List<RestoredItem>,
    val pageCount: Int,
    val customizations: List<Pair<AppKey, BackupCustomization>>,
    /** Canonical settings values, by key name. */
    val settings: Map<String, Any>,
    val report: ImportReport,
)

/** [Backup] → rows for this install. [plan] checks what's installed; [toRows] is pure. */
object BackupRestore {

    private const val APP_TOKEN = "APP:"

    /**
     * Maps every app to this install (profile kind → serial, then [presence]: Missing is skipped, Moved
     * follows the app, Unknown is kept) and applies the missing-app rules: a missing app leaves its cell
     * empty, a folder loses it (and is dropped with no apps left), a swipe or gesture bound to it falls back.
     */
    suspend fun plan(
        b: Backup,
        profiles: ProfileMap,
        presence: suspend (AppKey) -> AppPresence,
        widgetPresence: suspend (WidgetProvider) -> AppPresence,
        packInstalled: (String) -> Boolean,
    ): RestorePlan {
        val resolved = HashMap<AppRef, AppKey?>()
        val skipped = HashSet<AppRef>()
        suspend fun resolve(r: AppRef): AppKey? {
            if (r in resolved) return resolved[r]
            val serial = profiles.serialFor(r.profile)
            val key = serial?.let { AppKey(r.packageName, r.className, it) }?.let { k ->
                when (val p = presence(k)) {
                    AppPresence.Present, AppPresence.Unknown -> k
                    is AppPresence.Moved -> p.to
                    AppPresence.Missing -> null
                }
            }
            resolved[r] = key
            if (key == null) skipped += r
            return key
        }

        var skippedWidgets = 0
        var droppedFolders = 0
        val items = b.items.mapNotNull { item ->
            when (item) {
                is BackupItem.App -> resolve(item.app)?.let { RestoredItem.App(item.container, item.page, item.x, item.y, it) }
                is BackupItem.Folder -> {
                    val apps = item.apps.map { resolve(it) }
                    val kept = apps.filterNotNull()
                    if (kept.isEmpty()) {
                        droppedFolders++
                        return@mapNotNull null
                    }
                    var index: Int? = null
                    val action = when (val s = item.swipe) {
                        BackupSwipe.None -> LayoutRepository.SWIPE_NONE
                        BackupSwipe.FirstApp -> LayoutRepository.SWIPE_FIRST_APP
                        is BackupSwipe.App -> if (apps.getOrNull(s.index) != null) {
                            index = apps.take(s.index).count { it != null }
                            LayoutRepository.SWIPE_APP
                        } else {
                            LayoutRepository.SWIPE_FIRST_APP
                        }
                        is BackupSwipe.Action -> if (ActionCodec.decode(s.token).let { it != null && it !is LauncherAction.LaunchApp }) {
                            LayoutRepository.SWIPE_ACTION_PREFIX + s.token
                        } else {
                            LayoutRepository.SWIPE_FIRST_APP
                        }
                        is BackupSwipe.LaunchApp -> resolve(s.app)
                            ?.let { LayoutRepository.SWIPE_ACTION_PREFIX + ActionCodec.encode(LauncherAction.LaunchApp(it)) }
                            ?: LayoutRepository.SWIPE_FIRST_APP
                    }
                    RestoredItem.Folder(item.container, item.page, item.x, item.y, item.name, item.coverMode, action, index, item.icon, kept)
                }
                is BackupItem.Widget -> {
                    val serial = profiles.serialFor(item.provider.profile)
                    val provider = serial?.let { WidgetProvider(item.provider.packageName, item.provider.className, it) }
                    if (provider == null || widgetPresence(provider) == AppPresence.Missing) {
                        skippedWidgets++
                        null
                    } else {
                        RestoredItem.Widget(item.container, item.page, item.x, item.y, item.spanX, item.spanY, provider)
                    }
                }
            }
        }

        val customizations = b.customizations.mapNotNull { c -> resolve(c.app)?.let { it to c } }

        val raw = b.settings.mapNotNull { (k, v) ->
            val value: Any? = when (v) {
                is SettingValue.Int -> v.value
                is SettingValue.Long -> v.value
                is SettingValue.Bool -> v.value
                is SettingValue.Str -> v.value
                is SettingValue.App -> resolve(v.value)?.let { APP_TOKEN + it.flatten() }
            }
            value?.let { k to it }
        }.toMap()
        val settings = SettingsCodec.canonical(raw)
        val pack = (settings["icons.pack"] as? String)?.takeUnless(packInstalled)

        return RestorePlan(
            items = items,
            pageCount = b.pageCount,
            customizations = customizations,
            settings = settings,
            report = ImportReport(
                skippedApps = skipped.size,
                skippedWidgets = skippedWidgets,
                droppedFolders = droppedFolders,
                widgetsToSetUp = items.count { it is RestoredItem.Widget },
                missingIconPack = pack,
            ),
        )
    }

    /** The grid and dock size the plan's settings ask for. */
    fun layoutConfig(plan: RestorePlan): LayoutConfig = appearance(plan).layout

    /** The default home page the plan's settings ask for: where dock overflow goes. */
    private fun defaultPage(plan: RestorePlan): Int = appearance(plan).general.defaultPage

    private fun appearance(plan: RestorePlan) =
        AppearanceCodec.read(mutablePreferencesOf().apply { with(SettingsCodec) { plan.settings.forEach { (k, v) -> putValue(k, v) } } })

    /**
     * The rows to store: ids from [firstId] up, top-level items fitted to [config] ([LayoutFit]: nothing
     * lost, overlaps and out-of-grid items moved), trailing empty pages trimmed. [images] maps backup
     * image names to the files they were saved as; an image missing from it drops that icon.
     */
    fun toRows(plan: RestorePlan, config: LayoutConfig, firstId: Long, images: Map<String, String>): DbSnapshot {
        var next = firstId
        val rows = mutableListOf<HomeItemEntity>()
        val folders = mutableListOf<FolderEntity>()
        val top = mutableListOf<HomeItem>()

        for (item in plan.items) {
            val id = next++
            val c = item.container.name
            when (item) {
                is RestoredItem.App -> {
                    rows += appRow(id, c, item.page, item.x, item.y, item.key, null)
                    top += HomeItem(id, item.container, item.page, item.x, item.y, ItemContent.App(item.key))
                }
                is RestoredItem.Widget -> {
                    rows += HomeItemEntity(
                        id, c, item.page, item.x, item.y, item.spanX, item.spanY, HomeItemEntity.KIND_WIDGET,
                        appKey = null,
                        packageName = item.provider.packageName,
                        userSerial = item.provider.userSerial,
                        appWidgetId = null,
                        widgetProvider = item.provider.component(),
                    )
                    top += HomeItem(id, item.container, item.page, item.x, item.y, ItemContent.Widget(item.provider, null), item.spanX, item.spanY)
                }
                is RestoredItem.Folder -> {
                    rows += HomeItemEntity(id, c, item.page, item.x, item.y, kind = HomeItemEntity.KIND_FOLDER, appKey = null, packageName = null, userSerial = null)
                    val entryIds = item.apps.mapIndexed { rank, key ->
                        val entryId = next++
                        rows += appRow(entryId, Container.FOLDER.name, 0, rank, 0, key, id)
                        entryId
                    }
                    val pack = item.icon as? BackupIcon.Pack
                    folders += FolderEntity(
                        id, item.name, item.swipeAction, item.swipeIndex?.let(entryIds::get), item.coverMode,
                        iconPack = pack?.packageName,
                        iconDrawable = pack?.drawable,
                        iconFile = (item.icon as? BackupIcon.Image)?.let { images[it.file] },
                    )
                    top += HomeItem(id, item.container, item.page, item.x, item.y, ItemContent.Folder(item.name, entryIds.zip(item.apps, ::FolderEntry)))
                }
            }
        }

        val fit = LayoutFit.plan(top, plan.pageCount, config, homePage = defaultPage(plan)).changes.associateBy { it.id }
        val placed = rows.map { r ->
            fit[r.id]?.let { f -> r.copy(container = f.container.name, page = f.page, x = f.x, y = f.y, spanX = f.spanX, spanY = f.spanY) } ?: r
        }
        val used = placed.filter { it.container == Container.DESKTOP.name }.maxOfOrNull { it.page } ?: 0

        val seen = HashSet<String>()
        val customizations = plan.customizations.mapNotNull { (key, c) ->
            val pack = c.icon as? BackupIcon.Pack
            val file = (c.icon as? BackupIcon.Image)?.let { images[it.file] }
            val row = AppCustomizationEntity(key.flatten(), key.packageName, key.userSerial, c.label, pack?.packageName, pack?.drawable, file, c.hidden)
            val empty = row.label == null && row.iconFile == null && row.iconPack == null && !row.hidden
            row.takeIf { !empty && seen.add(row.appKey) }
        }

        return DbSnapshot(placed, folders, maxOf(1, used + 1), customizations)
    }

    private fun appRow(id: Long, container: String, page: Int, x: Int, y: Int, key: AppKey, folderId: Long?) =
        HomeItemEntity(id, container, page, x, y, appKey = key.flatten(), packageName = key.packageName, userSerial = key.userSerial, folderId = folderId)
}
