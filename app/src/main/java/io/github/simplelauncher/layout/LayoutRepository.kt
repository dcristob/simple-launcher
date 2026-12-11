package io.github.simplelauncher.layout

import androidx.room.withTransaction as roomTransaction
import io.github.simplelauncher.apps.IconOverride
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.gestures.ActionCodec
import io.github.simplelauncher.gestures.LauncherAction
import io.github.simplelauncher.layout.db.FolderEntity
import io.github.simplelauncher.layout.db.HomeItemEntity
import io.github.simplelauncher.layout.db.LauncherDatabase
import io.github.simplelauncher.layout.db.LayoutMetaEntity
import io.github.simplelauncher.widget.NewWidget
import io.github.simplelauncher.widget.WidgetProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** The home layout. Every mutation is one transaction, so a crash never leaves a half-applied change. */
class LayoutRepository(private val db: LauncherDatabase, private val configs: Flow<LayoutConfig?>) {

    /** A layout with a fixed grid (tests, and code that never changes it). */
    constructor(db: LauncherDatabase, config: LayoutConfig = LayoutConfig()) : this(db, flowOf(config))

    private val pendingFiles = mutableListOf<String>()
    private val deletedFiles = MutableSharedFlow<String>(extraBufferCapacity = 64)

    /** Image files of custom folder icons whose folder was deleted, emitted after the change is committed. */
    val deletedFolderFiles: SharedFlow<String> = deletedFiles

    /**
     * Room's transaction, then the custom icon files of folders it deleted go to [deletedFolderFiles].
     * (Shadows Room's `withTransaction` so every operation here gets it, `return@withTransaction` included.)
     */
    private suspend fun <R> LauncherDatabase.withTransaction(block: suspend () -> R): R {
        val result = try {
            roomTransaction(block)
        } catch (e: Throwable) {
            synchronized(pendingFiles) { pendingFiles.clear() }
            throw e
        }
        val files = synchronized(pendingFiles) { pendingFiles.toList().also { pendingFiles.clear() } }
        files.forEach { deletedFiles.emit(it) }
        return result
    }

    /** Deletes a folder's own row (settings), remembering its custom image for [deletedFolderFiles]. */
    private suspend fun deleteFolderMeta(id: Long) {
        dao.allFolders().firstOrNull { it.id == id }?.iconFile?.let { synchronized(pendingFiles) { pendingFiles += it } }
        dao.deleteFolder(id)
    }

    /** The grid in force; operations wait for it (it is null until the settings are read). */
    private suspend fun config(): LayoutConfig = configs.filterNotNull().first()

    private val dao = db.layoutDao()

    /** Top-level items (home pages and dock); folders come with their apps in folder order. */
    val items: Flow<List<HomeItem>> = combine(dao.observeItems(), dao.observeFolders()) { rows, folders -> assemble(rows, folders) }

    val pageCount: Flow<Int> = dao.observePageCount().map { it ?: 1 }

    /** Every host ID the layout uses, read from the database (never a made-up empty set). */
    val widgetIds: Flow<Set<Int>> = dao.observeWidgetIds().map { it.toSet() }

    /** The host IDs stored right now. */
    suspend fun currentWidgetIds(): Set<Int> = dao.widgetIds().toSet()

    /**
     * Places [widget]: at [target] (items in the way reflow; false if they can't, or if the page no
     * longer exists), or with a null [target] in the first free area of [preferredPage], then later
     * pages, then earlier ones, else on a new page.
     */
    suspend fun addWidget(widget: NewWidget, target: DropTarget?, preferredPage: Int): Boolean {
        val config = config()
        return db.withTransaction {
            val items = currentItems()
            val pages = currentPageCount()
            if (target != null) {
                if (target.container != Container.DESKTOP || target.page !in 0..pages) return@withTransaction false
                when (val plan = GridLogic.planDrop(items, null, target, config, span = widget.span)) {
                    is DropPlan.Place -> Unit
                    is DropPlan.PlaceAndDisplace -> applyMoves(plan.moves, target)
                    else -> return@withTransaction false
                }
                if (target.page == pages) dao.putMeta(LayoutMetaEntity(pageCount = pages + 1))
                insertWidget(widget, target.page, target.cell)
            } else {
                val order = (preferredPage until pages) + (0 until minOf(preferredPage, pages))
                val spot = order.firstNotNullOfOrNull { page -> GridLogic.firstFreeArea(items, page, widget.span, config)?.let { page to it } }
                if (spot != null) {
                    insertWidget(widget, spot.first, spot.second)
                } else {
                    val cell = GridLogic.firstFreeArea(emptyList(), 0, widget.span, config) ?: return@withTransaction false
                    dao.putMeta(LayoutMetaEntity(pageCount = pages + 1))
                    insertWidget(widget, pages, cell)
                }
            }
            tidyInTx()
            true
        }
    }

    /** Resizes (and moves) widget [id] to [area]; items in the way reflow. False if they can't. */
    suspend fun resizeWidget(id: Long, area: Area): Boolean {
        val config = config()
        return db.withTransaction {
            val widget = currentItems().firstOrNull { it.id == id && it.content is ItemContent.Widget } ?: return@withTransaction false
            when (val plan = GridLogic.planResize(currentItems(), id, area, config)) {
                is DropPlan.Place -> Unit
                is DropPlan.PlaceAndDisplace -> applyMoves(plan.moves, DropTarget(Container.DESKTOP, widget.page, Cell(area.x, area.y)))
                else -> return@withTransaction false
            }
            dao.setArea(id, area.x, area.y, area.spanX, area.spanY)
            true
        }
    }

    /** Gives a widget row (a "Tap to set up" placeholder) a newly bound host ID. False if the row is gone. */
    suspend fun setWidgetId(id: Long, appWidgetId: Int): Boolean = db.withTransaction {
        if (dao.allItems().none { it.id == id && it.kind == HomeItemEntity.KIND_WIDGET }) return@withTransaction false
        dao.setWidgetId(id, appWidgetId)
        true
    }

    /** Puts [app] in the first free cell: [preferredPage], then later pages, then earlier ones, else a new page. */
    suspend fun addApp(app: AppKey, preferredPage: Int): Boolean {
        val config = config()
        return db.withTransaction { addAppInTx(app, preferredPage, config) }
    }

    /** Like [addApp], unless [app] is already anywhere in the layout (checked in the same transaction). True if added. */
    suspend fun addAppIfAbsent(app: AppKey, preferredPage: Int): Boolean {
        val config = config()
        return db.withTransaction {
            if (containsApp(app)) return@withTransaction false
            addAppInTx(app, preferredPage, config)
        }
    }

    private suspend fun addAppInTx(app: AppKey, preferredPage: Int, config: LayoutConfig): Boolean {
        val items = currentItems()
        val pages = currentPageCount()
        val order = (preferredPage until pages) + (0 until minOf(preferredPage, pages))
        for (page in order) {
            val cell = GridLogic.firstFree(items, Container.DESKTOP, page, config) ?: continue
            insert(app, DropTarget(Container.DESKTOP, page, cell))
            return true
        }
        dao.putMeta(LayoutMetaEntity(pageCount = pages + 1))
        insert(app, DropTarget(Container.DESKTOP, pages, Cell(0, 0)))
        return true
    }

    /**
     * Drops an existing item ([draggedId]) or a new [app] (when [draggedId] is null) on [target].
     * [center] means the finger is over the middle of the cell: an app dropped there makes a folder
     * with the app it lands on, or joins the folder it lands on. A target page equal to the page
     * count means "a new page to the right". Returns false if rejected.
     */
    suspend fun drop(draggedId: Long?, app: AppKey?, target: DropTarget, center: Boolean = false): Boolean {
        val config = config()
        return db.withTransaction {
                if (draggedId == null && app == null) return@withTransaction false
                val pages = currentPageCount()
                if (target.container == Container.DESKTOP && target.page !in 0..pages) return@withTransaction false
                val rows = dao.allItems()
                val dragged = draggedId?.let { id -> rows.firstOrNull { it.id == id } ?: return@withTransaction false }
                when (val plan = GridLogic.planDrop(currentItems(), draggedId, target, config, center)) {
                    DropPlan.Reject -> return@withTransaction false
                    is DropPlan.Place -> placeTopLevel(draggedId, app, target, pages)
                    is DropPlan.PlaceAndDisplace -> {
                        applyMoves(plan.moves, target)
                        placeTopLevel(draggedId, app, target, pages)
                    }
                    is DropPlan.CreateFolder -> {
                        val occupant = rows.first { it.id == plan.occupantId }
                        val folderId = dao.insert(
                            HomeItemEntity(
                                container = occupant.container,
                                page = occupant.page,
                                x = occupant.x,
                                y = occupant.y,
                                kind = HomeItemEntity.KIND_FOLDER,
                                appKey = null,
                                packageName = null,
                                userSerial = null,
                            ),
                        )
                        dao.insertFolder(FolderEntity(folderId, "", SWIPE_FIRST_APP, null, false))
                        putInFolder(occupant.id, folderId, 0)
                        putInFolder(draggedId ?: insert(app!!, target), folderId, 1)
                    }
                    is DropPlan.AddToFolder -> {
                        // Dropping an app back on its own folder changes nothing.
                        if (dragged?.folderId == plan.folderId) return@withTransaction true
                        val size = rows.count { it.container == Container.FOLDER.name && it.folderId == plan.folderId }
                        putInFolder(draggedId ?: insert(app!!, target), plan.folderId, size)
                    }
                }
                tidyInTx()
                true
            }
    }

    /**
     * Moves [entryId] right after [afterEntryId] in its folder, or to the front when it is null.
     * A neighbour rather than a position, so apps hidden from the panel (a paused work profile)
     * don't shift where it lands.
     */
    suspend fun moveInFolder(entryId: Long, afterEntryId: Long?) = db.withTransaction {
        val folder = currentItems().firstNotNullOfOrNull { item ->
            (item.content as? ItemContent.Folder)?.takeIf { f -> f.entries.any { it.id == entryId } }
        } ?: return@withTransaction
        val rest = folder.entries.filter { it.id != entryId }
        val toRank = rest.indexOfFirst { it.id == afterEntryId } + 1
        FolderOrder.move(folder.entries, entryId, toRank).forEachIndexed { rank, entry -> dao.setRank(entry.id, rank) }
        tidyInTx()
    }

    /** Saves a folder's name (trimmed), swipe-up action and cover mode. */
    suspend fun updateFolder(folderId: Long, name: String, swipe: SwipeAction, coverMode: Boolean) = db.withTransaction {
        if (dao.allItems().none { it.id == folderId && it.kind == HomeItemEntity.KIND_FOLDER }) return@withTransaction
        val (action, entryId) = when (swipe) {
            SwipeAction.None -> SWIPE_NONE to null
            SwipeAction.FirstApp -> SWIPE_FIRST_APP to null
            is SwipeAction.App -> SWIPE_APP to swipe.entryId
            is SwipeAction.Global -> SWIPE_ACTION_PREFIX + ActionCodec.encode(swipe.action) to null
        }
        val old = dao.allFolders().firstOrNull { it.id == folderId }
        val folder = FolderEntity(folderId, name.trim(), action, entryId, coverMode, old?.iconPack, old?.iconDrawable, old?.iconFile)
        if (old != null) dao.updateFolder(folder) else dao.insertFolder(folder)
        tidyInTx()
    }

    /** True if any row (desktop, dock or folder entry) holds [key]. */
    suspend fun containsApp(key: AppKey): Boolean {
        val flat = key.flatten()
        return dao.allItems().any { it.appKey == flat }
    }

    /** Removes an app or folder from the layout (a folder goes with all its apps); returns the app keys it deleted. */
    suspend fun remove(id: Long): List<AppKey> = db.withTransaction {
        val items = dao.allItems()
        val row = items.firstOrNull { it.id == id } ?: return@withTransaction emptyList()
        val removed = if (row.kind == HomeItemEntity.KIND_FOLDER) {
            items.filter { it.container == "FOLDER" && it.folderId == id }
        } else listOf(row)
        if (row.kind == HomeItemEntity.KIND_FOLDER) {
            dao.deleteFolderEntries(id)
            deleteFolderMeta(id)
        }
        dao.delete(id)
        tidyInTx()
        removed.mapNotNull { it.appKey?.let(AppKey::unflatten) }
    }

    suspend fun removePackage(packageName: String, userSerial: Long) = db.withTransaction {
        dao.deletePackage(packageName, userSerial)
        tidyInTx()
    }

    /**
     * Brings the layout in line with what is installed: deletes apps that are gone (inside folders
     * too) and widgets whose provider is gone, re-points apps whose launcher activity moved, and keeps
     * anything that can't be checked right now. [check] may do binder calls; it runs before the (single) write transaction.
     */
    suspend fun reconcile(
        widgetCheck: suspend (WidgetProvider) -> AppPresence = { AppPresence.Unknown },
        check: suspend (AppKey) -> AppPresence,
    ) {
        val verdicts = dao.allItems().mapNotNull { row ->
            if (row.kind == HomeItemEntity.KIND_WIDGET) {
                // A widget's provider is deleted only when it is really gone; Moved means nothing here.
                WidgetProvider.of(row.widgetProvider, row.userSerial)?.let { p ->
                    row.id to widgetCheck(p).let { if (it is AppPresence.Moved) AppPresence.Present else it }
                }
            } else {
                row.appKey?.let(AppKey::unflatten)?.let { row.id to check(it) }
            }
        }
        if (verdicts.all { (_, v) -> v == AppPresence.Present || v == AppPresence.Unknown }) return
        db.withTransaction {
            val stillThere = dao.allItems().mapTo(HashSet()) { it.id }
            for ((id, verdict) in verdicts) {
                if (id !in stillThere) continue
                when (verdict) {
                    AppPresence.Missing -> dao.delete(id)
                    is AppPresence.Moved -> dao.updateApp(id, verdict.to.flatten(), verdict.to.packageName, verdict.to.userSerial)
                    AppPresence.Present, AppPresence.Unknown -> Unit
                }
            }
            tidyInTx()
        }
    }

    /** Sets or clears a folder's custom icon; returns the image file it replaced (the caller deletes it). */
    suspend fun setFolderIcon(folderId: Long, icon: IconOverride?): String? = db.withTransaction {
        if (dao.allItems().none { it.id == folderId && it.kind == HomeItemEntity.KIND_FOLDER }) return@withTransaction null
        val old = dao.allFolders().firstOrNull { it.id == folderId } ?: FolderEntity(folderId, "", SWIPE_FIRST_APP, null, false)
        val pack = icon as? IconOverride.Pack
        val file = (icon as? IconOverride.Image)?.file
        val updated = old.copy(iconPack = pack?.packageName, iconDrawable = pack?.drawable, iconFile = file)
        if (dao.allFolders().any { it.id == folderId }) dao.updateFolder(updated) else dao.insertFolder(updated)
        old.iconFile?.takeIf { it != file }
    }

    /** Every custom folder icon image in use (kept by the start-up sweep). */
    suspend fun folderIconFiles(): Set<String> = dao.allFolders().mapNotNull { it.iconFile }.toSet()

    /**
     * Fits every home and dock item into [config] ([LayoutFit]): nothing is deleted; what doesn't fit
     * moves, spilling onto new pages, and dock overflow goes to [homePage]. One transaction.
     */
    suspend fun fitTo(config: LayoutConfig, homePage: Int = 0) = db.withTransaction {
        val pages = currentPageCount()
        val plan = LayoutFit.plan(currentItems(), pages, config, homePage)
        for (c in plan.changes) {
            dao.move(c.id, c.container.name, c.page, c.x, c.y)
            dao.setArea(c.id, c.x, c.y, c.spanX, c.spanY)
        }
        if (plan.pageCount != pages) dao.putMeta(LayoutMetaEntity(pageCount = plan.pageCount))
        tidyInTx()
    }

    suspend fun trimEmptyTrailingPages() = db.withTransaction { trimEmptyTrailingPagesInTx() }

    private suspend fun trimEmptyTrailingPagesInTx() {
        val used = currentItems().filter { it.container == Container.DESKTOP }.maxOfOrNull { it.page } ?: 0
        val pages = currentPageCount()
        val wanted = maxOf(1, used + 1)
        if (wanted < pages) dao.putMeta(LayoutMetaEntity(pageCount = wanted))
    }

    private suspend fun applyMoves(moves: List<Move>, target: DropTarget) {
        for (m in moves) dao.move(m.id, target.container.name, pageFor(target), m.to.x, m.to.y)
    }

    /** Puts an existing top-level item, or a new [app], on [target] (which the plan made free). */
    private suspend fun placeTopLevel(draggedId: Long?, app: AppKey?, target: DropTarget, pages: Int) {
        if (target.container == Container.DESKTOP && target.page == pages) {
            dao.putMeta(LayoutMetaEntity(pageCount = pages + 1))
        }
        if (draggedId == null) {
            insert(app!!, target)
        } else {
            dao.move(draggedId, target.container.name, pageFor(target), target.cell.x, target.cell.y)
            dao.setFolder(draggedId, null)
        }
    }

    private suspend fun putInFolder(id: Long, folderId: Long, rank: Int) {
        dao.move(id, Container.FOLDER.name, 0, rank, 0)
        dao.setFolder(id, folderId)
    }

    /** Runs after every change: folders first (deleting an empty one can free a page), then pages. */
    private suspend fun tidyInTx() {
        normalizeFoldersInTx()
        trimEmptyTrailingPagesInTx()
    }

    /**
     * Keeps folders consistent: positions 0..n-1 in order, no empty folders (Nova keeps one-app
     * folders), and a swipe target that is no longer in the folder falls back to the first app.
     */
    private suspend fun normalizeFoldersInTx() {
        val rows = dao.allItems()
        val metas = dao.allFolders().associateBy { it.id }
        for (folder in rows.filter { it.kind == HomeItemEntity.KIND_FOLDER }) {
            val entries = rows.filter { it.container == Container.FOLDER.name && it.folderId == folder.id }
                .sortedWith(compareBy({ it.x }, { it.id }))
            if (entries.isEmpty()) {
                dao.delete(folder.id)
                deleteFolderMeta(folder.id)
                continue
            }
            entries.forEachIndexed { rank, e -> if (e.x != rank) dao.setRank(e.id, rank) }
            val meta = metas[folder.id] ?: continue
            if (meta.swipeAction == SWIPE_APP && entries.none { it.id == meta.swipeEntryId }) {
                dao.updateFolder(meta.copy(swipeAction = SWIPE_FIRST_APP, swipeEntryId = null))
            }
        }
    }

    private suspend fun currentItems() = assemble(dao.allItems(), dao.allFolders())
    private suspend fun currentPageCount() = dao.pageCount() ?: 1

    private fun pageFor(target: DropTarget) = if (target.container == Container.DOCK) 0 else target.page

    private suspend fun insertWidget(widget: NewWidget, page: Int, cell: Cell): Long =
        dao.insert(
            HomeItemEntity(
                container = Container.DESKTOP.name,
                page = page,
                x = cell.x,
                y = cell.y,
                spanX = widget.span.x,
                spanY = widget.span.y,
                kind = HomeItemEntity.KIND_WIDGET,
                appKey = null,
                packageName = widget.provider.packageName,
                userSerial = widget.provider.userSerial,
                appWidgetId = widget.appWidgetId,
                widgetProvider = widget.provider.component(),
            ),
        )

    private suspend fun insert(app: AppKey, target: DropTarget): Long =
        dao.insert(
            HomeItemEntity(
                container = target.container.name,
                page = pageFor(target),
                x = target.cell.x,
                y = target.cell.y,
                appKey = app.flatten(),
                packageName = app.packageName,
                userSerial = app.userSerial,
            ),
        )

    private fun assemble(rows: List<HomeItemEntity>, folders: List<FolderEntity>): List<HomeItem> {
        val folderById = folders.associateBy { it.id }
        val entriesByFolder = rows.filter { it.container == Container.FOLDER.name && it.folderId != null }
            .sortedBy { it.x }
            .groupBy({ it.folderId!! }) { row -> row.appKey?.let(AppKey::unflatten)?.let { FolderEntry(row.id, it) } }
            .mapValues { (_, entries) -> entries.filterNotNull() }
        return rows.mapNotNull { row ->
            val c = runCatching { Container.valueOf(row.container) }.getOrNull() ?: return@mapNotNull null
            if (c == Container.FOLDER) return@mapNotNull null
            val content = when (row.kind) {
                HomeItemEntity.KIND_FOLDER -> folderContent(folderById[row.id], entriesByFolder[row.id].orEmpty())
                HomeItemEntity.KIND_WIDGET -> ItemContent.Widget(
                    WidgetProvider.of(row.widgetProvider, row.userSerial) ?: return@mapNotNull null,
                    row.appWidgetId,
                )
                else -> ItemContent.App(row.appKey?.let(AppKey::unflatten) ?: return@mapNotNull null)
            }
            HomeItem(row.id, c, row.page, row.x, row.y, content, row.spanX, row.spanY)
        }
    }

    private fun folderContent(meta: FolderEntity?, entries: List<FolderEntry>) = ItemContent.Folder(
        name = meta?.name.orEmpty(),
        entries = entries,
        swipe = when (meta?.swipeAction) {
            null -> SwipeAction.FirstApp
            SWIPE_NONE -> SwipeAction.None
            SWIPE_APP -> meta.swipeEntryId?.let { SwipeAction.App(it) } ?: SwipeAction.FirstApp
            else -> globalSwipe(meta.swipeAction)
        },
        coverMode = meta?.coverMode ?: false,
        icon = when {
            meta?.iconFile != null -> IconOverride.Image(meta.iconFile)
            meta?.iconPack != null && meta.iconDrawable != null -> IconOverride.Pack(meta.iconPack, meta.iconDrawable)
            else -> null
        },
    )

    /** How a folder's swipe action is stored in `folders.swipeAction` (persisted: never rename). */
    companion object {
        const val SWIPE_NONE = "NONE"
        const val SWIPE_FIRST_APP = "FIRST_APP"
        const val SWIPE_APP = "APP"

        /** A global action: "ACTION:" + its [ActionCodec] token. */
        const val SWIPE_ACTION_PREFIX = "ACTION:"

        /** "ACTION:NONE" is plain None; anything unreadable is the default, FirstApp. */
        private fun globalSwipe(stored: String): SwipeAction {
            if (!stored.startsWith(SWIPE_ACTION_PREFIX)) return SwipeAction.FirstApp
            return when (val action = ActionCodec.decode(stored.removePrefix(SWIPE_ACTION_PREFIX))) {
                null -> SwipeAction.FirstApp
                LauncherAction.None -> SwipeAction.None
                else -> SwipeAction.Global(action)
            }
        }
    }
}
