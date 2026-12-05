package io.github.simplelauncher.layout

import androidx.room.withTransaction
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.layout.db.HomeItemEntity
import io.github.simplelauncher.layout.db.LauncherDatabase
import io.github.simplelauncher.layout.db.LayoutMetaEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The home layout. Every mutation is one transaction, so a crash never leaves a half-applied change. */
class LayoutRepository(private val db: LauncherDatabase, private val config: LayoutConfig = LayoutConfig()) {

    private val dao = db.layoutDao()

    val items: Flow<List<HomeItem>> = dao.observeItems().map { rows -> rows.mapNotNull { it.toItem() } }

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
     * A target page equal to the page count means "a new page to the right". Returns false if rejected.
     */
    suspend fun drop(draggedId: Long?, app: AppKey?, target: DropTarget): Boolean = db.withTransaction {
        if (draggedId == null && app == null) return@withTransaction false
        val pages = currentPageCount()
        if (target.container == Container.DESKTOP && target.page !in 0..pages) return@withTransaction false
        val plan = GridLogic.planDrop(currentItems(), draggedId, target, config)
        when (plan) {
            DropPlan.Reject, is DropPlan.CreateFolder, is DropPlan.AddToFolder -> return@withTransaction false
            is DropPlan.Place -> Unit
            is DropPlan.PlaceAndDisplace ->
                dao.move(plan.displacedId, target.container.name, pageFor(target), plan.displacedTo.x, plan.displacedTo.y)
        }
        if (target.container == Container.DESKTOP && target.page == pages) {
            dao.putMeta(LayoutMetaEntity(pageCount = pages + 1))
        }
        if (draggedId == null) {
            insert(app!!, target)
        } else {
            dao.move(draggedId, target.container.name, pageFor(target), target.cell.x, target.cell.y)
        }
        trimEmptyTrailingPagesInTx()
        true
    }

    suspend fun remove(id: Long) = db.withTransaction {
        dao.delete(id)
        trimEmptyTrailingPagesInTx()
    }

    suspend fun removePackage(packageName: String, userSerial: Long) = db.withTransaction {
        dao.deletePackage(packageName, userSerial)
        trimEmptyTrailingPagesInTx()
    }

    /**
     * Brings the layout in line with what is installed: deletes entries whose app is gone, re-points
     * entries whose launcher activity moved, and keeps anything that can't be checked right now.
     * [check] may do binder calls; it runs before the (single) write transaction.
     */
    suspend fun reconcile(check: suspend (AppKey) -> AppPresence) {
        val verdicts = currentItems().mapNotNull { item -> item.appKey?.let { item to check(it) } }
        if (verdicts.all { (_, v) -> v == AppPresence.Present || v == AppPresence.Unknown }) return
        db.withTransaction {
            val stillThere = currentItems().mapTo(HashSet()) { it.id }
            for ((item, verdict) in verdicts) {
                if (item.id !in stillThere) continue
                when (verdict) {
                    AppPresence.Missing -> dao.delete(item.id)
                    is AppPresence.Moved -> dao.updateApp(item.id, verdict.to.flatten(), verdict.to.packageName, verdict.to.userSerial)
                    AppPresence.Present, AppPresence.Unknown -> Unit
                }
            }
            trimEmptyTrailingPagesInTx()
        }
    }

    suspend fun trimEmptyTrailingPages() = db.withTransaction { trimEmptyTrailingPagesInTx() }

    private suspend fun trimEmptyTrailingPagesInTx() {
        val used = currentItems().filter { it.container == Container.DESKTOP }.maxOfOrNull { it.page } ?: 0
        val pages = currentPageCount()
        val wanted = maxOf(1, used + 1)
        if (wanted < pages) dao.putMeta(LayoutMetaEntity(pageCount = wanted))
    }

    private suspend fun currentItems() = dao.allItems().mapNotNull { it.toItem() }
    private suspend fun currentPageCount() = dao.pageCount() ?: 1

    private fun pageFor(target: DropTarget) = if (target.container == Container.DOCK) 0 else target.page

    private suspend fun insert(app: AppKey, target: DropTarget) {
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
    }

    private fun HomeItemEntity.toItem(): HomeItem? {
        val key = AppKey.unflatten(appKey) ?: return null
        val c = runCatching { Container.valueOf(container) }.getOrNull() ?: return null
        return HomeItem(id, c, page, x, y, ItemContent.App(key), spanX, spanY)
    }
}
