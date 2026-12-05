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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeViewModel(private val layout: LayoutRepository, apps: StateFlow<List<AppInfo>>) : ViewModel() {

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

    fun remove(id: Long) {
        viewModelScope.launch { layout.remove(id) }
    }

    suspend fun applyDrop(subject: DragSubject, result: DropResult, onRejected: () -> Unit) {
        if (subject.source == DragSource.PICKER) {
            // Nothing is stored yet: the widget still has to be bound (and maybe configured).
            if (result is DropResult.OnCell) onPickerDrop?.invoke(result.target)
            return
        }
        when (result) {
            DropResult.Nothing -> Unit
            DropResult.Remove -> subject.itemId?.let { layout.remove(it) }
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
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val c = (this[APPLICATION_KEY] as LauncherApplication).container
                HomeViewModel(c.layoutRepository, c.appRepository.apps)
            }
        }
    }
}
