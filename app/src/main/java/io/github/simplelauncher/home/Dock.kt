package io.github.simplelauncher.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.apps.AppInfo
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.drag.DockZone
import io.github.simplelauncher.drag.DragSource
import io.github.simplelauncher.drag.LocalDragController
import io.github.simplelauncher.layout.HomeItem
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.folder.FolderIcon
import io.github.simplelauncher.settings.LabelArea
import io.github.simplelauncher.ui.iconSize
import io.github.simplelauncher.ui.labelHeight

private val DOCK_HEIGHT = 88.dp

/** The quick-launch row. Slot i holds the dock item with x == i. No labels by default (Nova); it grows when they are on. */
@Composable
fun Dock(
    items: List<HomeItem>,
    labels: Map<AppKey, AppInfo>,
    slots: Int,
    onRemove: (Long) -> Unit,
    onOpenFolder: (HomeItem, Rect) -> Unit,
    onEditFolder: (HomeItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val drag = LocalDragController.current
    val height = DOCK_HEIGHT + iconSize(ICON_SIZE) - ICON_SIZE + labelHeight(LabelArea.DOCK)
    DisposableEffect(Unit) { onDispose { drag.unregister("dock") } }

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(height)
            .onGloballyPositioned { drag.register("dock", DockZone(it.boundsInWindow(), slots)) },
    ) {
        val slotW = maxWidth / slots
        items.forEach { item ->
            key(item.id) {
                val itemModifier = Modifier
                    .offset(x = slotW * item.x)
                    .size(slotW, height)
                when (val content = item.content) {
                    is ItemContent.App -> HomeIcon(
                        item = item,
                        app = content.key,
                        info = labels[content.key],
                        source = DragSource.DOCK,
                        labelArea = LabelArea.DOCK,
                        onRemove = { onRemove(item.id) },
                        modifier = itemModifier,
                    )
                    is ItemContent.Folder -> FolderIcon(
                        item = item,
                        folder = content,
                        source = DragSource.DOCK,
                        labelArea = LabelArea.DOCK,
                        onOpen = { anchor -> onOpenFolder(item, anchor) },
                        onEdit = { onEditFolder(item) },
                        onRemove = { onRemove(item.id) },
                        modifier = itemModifier,
                    )
                    // The dock never holds widgets.
                    is ItemContent.Widget -> Unit
                }
            }
        }
    }
}
