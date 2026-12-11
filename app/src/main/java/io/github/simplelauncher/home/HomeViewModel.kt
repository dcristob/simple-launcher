package io.github.simplelauncher.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.simplelauncher.LauncherApplication
import io.github.simplelauncher.apps.AppInfo
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.apps.orphanedPins
import io.github.simplelauncher.drag.DragSource
import io.github.simplelauncher.drag.DragSubject
import io.github.simplelauncher.drag.DropResult
import io.github.simplelauncher.layout.HomeItem
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.layout.DropTarget
import io.github.simplelauncher.layout.FolderOrder
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.layout.LayoutRepository
import io.github.simplelauncher.layout.SwipeAction
import io.github.simplelauncher.layout.appKey
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import io.github.simplelauncher.layout.Area
import io.github.simplelauncher.layout.Span
import io.github.simplelauncher.widget.AddStep
import io.github.simplelauncher.widget.AddTarget
import io.github.simplelauncher.widget.NewWidget
import io.github.simplelauncher.widget.PendingWidget
import io.github.simplelauncher.widget.WidgetAddFlow
import io.github.simplelauncher.widget.WidgetBinder
import io.github.simplelauncher.widget.WidgetSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeViewModel(
    private val layout: LayoutRepository,
    apps: StateFlow<List<AppInfo>>,
    private val savedState: SavedStateHandle = SavedStateHandle(),
    binder: WidgetBinder = NoWidgets,
    private val unpin: (AppKey) -> Unit = {},
    private val isBrowser: (String) -> Boolean = { true },
) : ViewModel() {

    /** The widget being added; restored after process death (its configuration screen may be open). */
    private val addFlow = WidgetAddFlow(binder).apply { pending = PendingWidget.decode(savedState[PENDING_WIDGET]) }
    private val _pendingWidgetId = MutableStateFlow(addFlow.pending?.appWidgetId)

    /** The host ID of the widget being added: the janitor must not free it. */
    val pendingWidgetId: StateFlow<Int?> = _pendingWidgetId

    /** Starts adding [spec] at [target]; throws if the system can't allocate an ID. */
    fun startWidget(spec: WidgetSpec, span: Span, target: AddTarget): AddStep =
        track { addFlow.start(spec.provider, span, spec.needsConfigure, target) }

    fun onBindResult(ok: Boolean): AddStep = track { addFlow.onBindResult(ok) }

    fun onConfigureResult(ok: Boolean, appWidgetId: Int? = null): AddStep = track { addFlow.onConfigureResult(ok, appWidgetId) }

    /**
     * Puts the bound widget in the layout; false (its ID freed) if there is no room or its row is gone.
     * Not cancellable: storing the widget and clearing "pending" happen together, or a stored widget
     * would stay pending and the next add would free its ID.
     */
    suspend fun place(p: PendingWidget): Boolean = withContext(NonCancellable) {
        val widget = NewWidget(p.provider, p.appWidgetId, p.span)
        val ok = runCatching {
            when (val t = p.target) {
                is AddTarget.Drop -> layout.addWidget(widget, t.target, t.target.page)
                is AddTarget.FirstFree -> layout.addWidget(widget, null, t.page)
                is AddTarget.Existing -> layout.setWidgetId(t.rowId, p.appWidgetId)
            }
        }.getOrDefault(false)
        track { addFlow.onPlaced(ok) }
        ok
    }

    private fun <T> track(block: () -> T): T = try {
        block()
    } finally {
        savedState[PENDING_WIDGET] = addFlow.pending?.encode()
        _pendingWidgetId.value = addFlow.pending?.appWidgetId
    }

    /**
     * Layout items whose app currently resolves; folders show only their resolvable apps, and a
     * folder with none is left out. Unresolvable ones stay in the database, just hidden.
     */
    val items: StateFlow<List<HomeItem>> =
        combine(layout.items, apps) { items, appList ->
            val known = appList.mapTo(HashSet()) { it.key }
            items.mapNotNull { item ->
                when (val content = item.content) {
                    is ItemContent.App -> item.takeIf { content.key in known }
                    is ItemContent.Folder -> content.entries.filter { it.app in known }
                        .takeIf { it.isNotEmpty() }
                        ?.let { item.copy(content = content.copy(entries = it)) }
                    // A widget's state (bound, needs setup) is decided where it is drawn.
                    is ItemContent.Widget -> item
                }
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val pageCount: StateFlow<Int> = layout.pageCount.stateIn(viewModelScope, SharingStarted.Eagerly, 1)

    /** A widget dropped from the picker: the activity starts adding it at that cell. */
    var onPickerDrop: ((DropTarget) -> Unit)? = null

    fun onDrop(subject: DragSubject, result: DropResult, onRejected: () -> Unit) {
        viewModelScope.launch { applyDrop(subject, result, onRejected) }
    }

    fun addToHome(app: AppKey, page: Int) {
        viewModelScope.launch { applyAddToHome(app, page) }
    }

    fun updateFolder(folderId: Long, name: String, swipe: SwipeAction, coverMode: Boolean) {
        viewModelScope.launch { layout.updateFolder(folderId, name, swipe, coverMode) }
    }

    fun resizeWidget(id: Long, area: Area, onRejected: () -> Unit) {
        viewModelScope.launch { if (!layout.resizeWidget(id, area)) onRejected() }
    }

    fun remove(id: Long): Job = viewModelScope.launch { removeAndUnpin(id) }

    /** Removes [id]; a non-browser pin left with no layout entry is unpinned (it would linger invisibly). */
    private suspend fun removeAndUnpin(id: Long) {
        val removed = layout.remove(id)
        val placed = removed.filter { layout.containsApp(it) }.toSet()
        val orphans = withContext(Dispatchers.IO) { orphanedPins(removed, { it in placed }, isBrowser) }
        withContext(Dispatchers.IO) { orphans.forEach(unpin) }
    }

    suspend fun applyDrop(subject: DragSubject, result: DropResult, onRejected: () -> Unit) {
        if (subject.source == DragSource.PICKER) {
            // Nothing is stored yet: the widget still has to be bound (and maybe configured).
            if (result is DropResult.OnCell) onPickerDrop?.invoke(result.target)
            return
        }
        when (result) {
            DropResult.Nothing -> Unit
            DropResult.Remove -> subject.itemId?.let { removeAndUnpin(it) }
            is DropResult.OnCell -> {
                // Only a cell that visibly holds an icon makes or joins a folder: one holding only a
                // hidden app (paused work profile) behaves like an empty cell, as the hover ring shows.
                val center = result.center && items.value.any { it.occupies(result.target) }
                if (!layout.drop(subject.itemId, subject.content.appKey, result.target, center)) onRejected()
            }
            is DropResult.InFolder -> {
                val id = subject.itemId ?: return
                val visible = (items.value.firstOrNull { it.id == result.folderId }?.content as? ItemContent.Folder)?.entries ?: return
                // The panel's rank counts visible apps only: turn it into "after this visible app".
                val order = FolderOrder.move(visible, id, result.rank)
                val index = order.indexOfFirst { it.id == id }
                if (index >= 0) layout.moveInFolder(id, order.getOrNull(index - 1)?.id)
            }
        }
    }

    suspend fun applyAddToHome(app: AppKey, page: Int) {
        layout.addApp(app, page)
    }

    private fun HomeItem.occupies(target: DropTarget): Boolean {
        val page = if (target.container == Container.DOCK) 0 else target.page
        val itemPage = if (container == Container.DOCK) 0 else this.page
        return container == target.container && itemPage == page &&
            target.cell.x in x until x + spanX && target.cell.y in y until y + spanY
    }

    companion object {
        private const val PENDING_WIDGET = "pendingWidget"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val c = (this[APPLICATION_KEY] as LauncherApplication).container
                HomeViewModel(
                    c.layoutRepository, c.appRepository.apps, createSavedStateHandle(), c.widgets,
                    c.pins::unpin, c.browsers::isBrowser,
                )
            }
        }
    }
}

/** For tests and previews: no widget system, so adding one fails. */
private object NoWidgets : WidgetBinder {
    override fun allocateId(): Int = error("no widget host")
    override fun deleteId(id: Int) = Unit
    override fun bindIfAllowed(id: Int, provider: io.github.simplelauncher.widget.WidgetProvider, span: Span) = false
}
