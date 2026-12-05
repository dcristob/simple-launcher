package io.github.simplelauncher.layout

import androidx.room.withTransaction
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.gestures.ActionCodec
import io.github.simplelauncher.gestures.LauncherAction
import io.github.simplelauncher.layout.db.FolderEntity
import io.github.simplelauncher.layout.db.HomeItemEntity
import io.github.simplelauncher.layout.db.LauncherDatabase
import io.github.simplelauncher.layout.db.LayoutMetaEntity
import io.github.simplelauncher.widget.WidgetProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** The home layout. Every mutation is one transaction, so a crash never leaves a half-applied change. */
class LayoutRepository(private val db: LauncherDatabase, private val config: LayoutConfig = LayoutConfig()) {

    private val dao = db.layoutDao()

    /** Top-level items (home pages and dock); folders come with their apps in folder order. */
    val items: Flow<List<HomeItem>> = combine(dao.observeItems(), dao.observeFolders()) { rows, folders -> assemble(rows, folders) }

    val pageCount: Flow<Int> = dao.observePageCount().map { it ?: 1 }

    /** Puts [app] in the first free cell: [preferredPage], then later pages, then earlier ones, else a new page. */
    suspend fun addApp(app: AppKey, preferredPage: Int): Boolean = db.withTransaction {
        val items = currentItems()
        val pages = currentPageCount()
        val order = (preferredPage until pages) + (0 until minOf(preferredPage, pages))
        for (page in order) {
            val cell = GridLogic.firstFree(items, Container.DESKTOP, page, config) ?: continue
            insert(app, DropTarget(Container.DESKTOP, page, cell))
            return@withTransaction true
        }
        dao.putMeta(LayoutMetaEntity(pageCount = pages + 1))
        insert(app, DropTarget(Container.DESKTOP, pages, Cell(0, 0)))
        true
    }

    /**
     * Drops an existing item ([draggedId]) or a new [app] (when [draggedId] is null) on [target].
     * [center] means the finger is over the middle of the cell: an app dropped there makes a folder
     * with the app it lands on, or joins the folder it lands on. A target page equal to the page
     * count means "a new page to the right". Returns false if rejected.
     */
    suspend fun drop(draggedId: Long?, app: AppKey?, target: DropTarget, center: Boolean = false): Boolean =
        db.withTransaction {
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
        val folder = FolderEntity(folderId, name.trim(), action, entryId, coverMode)
        if (dao.allFolders().any { it.id == folderId }) dao.updateFolder(folder) else dao.insertFolder(folder)
        tidyInTx()
    }

    /** Removes an app or folder from the layout; a folder goes with all its apps. */
    suspend fun remove(id: Long) = db.withTransaction {
        val row = dao.allItems().firstOrNull { it.id == id } ?: return@withTransaction
        if (row.kind == HomeItemEntity.KIND_FOLDER) {
            dao.deleteFolderEntries(id)
            dao.deleteFolder(id)
        }
        dao.delete(id)
        tidyInTx()
    }

    suspend fun removePackage(packageName: String, userSerial: Long) = db.withTransaction {
        dao.deletePackage(packageName, userSerial)
        tidyInTx()
    }

    /**
     * Brings the layout in line with what is installed: deletes apps that are gone (inside folders
     * too), re-points apps whose launcher activity moved, and keeps anything that can't be checked
     * right now. [check] may do binder calls; it runs before the (single) write transaction.
     */
    suspend fun reconcile(check: suspend (AppKey) -> AppPresence) {
        val verdicts = dao.allItems().mapNotNull { row ->
            row.appKey?.let(AppKey::unflatten)?.let { row.id to check(it) }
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
                dao.deleteFolder(folder.id)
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
    )

    private companion object {
        const val SWIPE_NONE = "NONE"
        const val SWIPE_FIRST_APP = "FIRST_APP"
        const val SWIPE_APP = "APP"

        /** A global action: "ACTION:" + its [ActionCodec] token. */
        const val SWIPE_ACTION_PREFIX = "ACTION:"

        /** "ACTION:NONE" is plain None; anything unreadable is the default, FirstApp. */
        fun globalSwipe(stored: String): SwipeAction {
            if (!stored.startsWith(SWIPE_ACTION_PREFIX)) return SwipeAction.FirstApp
            return when (val action = ActionCodec.decode(stored.removePrefix(SWIPE_ACTION_PREFIX))) {
                null -> SwipeAction.FirstApp
                LauncherAction.None -> SwipeAction.None
                else -> SwipeAction.Global(action)
            }
        }
    }
}
