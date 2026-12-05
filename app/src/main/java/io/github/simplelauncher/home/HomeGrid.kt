package io.github.simplelauncher.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import io.github.simplelauncher.apps.AppInfo
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.drag.DragSource
import io.github.simplelauncher.drag.GridZone
import io.github.simplelauncher.drag.LocalDragController
import io.github.simplelauncher.layout.HomeItem
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.folder.FolderIcon
import io.github.simplelauncher.layout.LayoutConfig
import io.github.simplelauncher.settings.LabelArea
import io.github.simplelauncher.ui.appContainer
import io.github.simplelauncher.widget.CellSize
import io.github.simplelauncher.widget.WidgetCell
import io.github.simplelauncher.widget.WidgetFrameState
import io.github.simplelauncher.widget.WidgetResizeFrame
import io.github.simplelauncher.widget.produceWidgetSpans
import io.github.simplelauncher.layout.area
import androidx.compose.runtime.getValue
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** One home page: a columns × rows grid of equal cells. Registers itself as a drop zone. */
@Composable
fun HomeGrid(
    page: Int,
    items: List<HomeItem>,
    labels: Map<AppKey, AppInfo>,
    config: LayoutConfig,
    onRemove: (Long) -> Unit,
    onOpenFolder: (HomeItem, Rect) -> Unit,
    onEditFolder: (HomeItem) -> Unit,
    modifier: Modifier = Modifier,
    onWidgetSetUp: (HomeItem) -> Unit = {},
    onWidgetLongPress: (HomeItem) -> Unit = {},
    widgetTouchEnabled: Boolean = true,
    resize: WidgetFrameState? = null,
) {
    val drag = LocalDragController.current
    val zoneKey = "page-$page"
    DisposableEffect(zoneKey) { onDispose { drag.unregister(zoneKey) } }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .onGloballyPositioned {
                // Unclipped bounds: while the pager animates, the clipped box would be narrower than the
                // grid and map the finger to the wrong column.
                val topLeft = it.positionInWindow()
                val bounds = Rect(topLeft, Size(it.size.width.toFloat(), it.size.height.toFloat()))
                drag.register(zoneKey, GridZone(bounds, page, config.columns, config.rows))
            },
    ) {
        val cellW = maxWidth / config.columns
        val cellH = maxHeight / config.rows
        val cell = CellSize(cellW.value, cellH.value)
        val cellSizes = appContainer().cellSize
        LaunchedEffect(cell) { cellSizes.value = cell }
        items.forEach { item ->
            key(item.id) {
                val itemModifier = Modifier
                    .offset(x = cellW * item.x, y = cellH * item.y)
                    .size(cellW * item.spanX, cellH * item.spanY)
                when (val content = item.content) {
                    is ItemContent.App -> HomeIcon(
                        item = item,
                        app = content.key,
                        info = labels[content.key],
                        source = DragSource.HOME,
                        labelArea = LabelArea.HOME,
                        onRemove = { onRemove(item.id) },
                        modifier = itemModifier,
                    )
                    is ItemContent.Folder -> FolderIcon(
                        item = item,
                        folder = content,
                        source = DragSource.HOME,
                        labelArea = LabelArea.HOME,
                        onOpen = { anchor -> onOpenFolder(item, anchor) },
                        onEdit = { onEditFolder(item) },
                        onRemove = { onRemove(item.id) },
                        modifier = itemModifier,
                    )
                    is ItemContent.Widget -> WidgetCell(
                        item = item,
                        widget = content,
                        cell = cell,
                        onSetUp = { onWidgetSetUp(item) },
                        onLongPress = { onWidgetLongPress(item) },
                        modifier = itemModifier,
                        touchEnabled = widgetTouchEnabled,
                    )
                }
            }
        }
        // The resize frame of the widget being resized, if it is on this page.
        resize?.let { r ->
            val widgetItem = items.firstOrNull { it.id == r.id && it.content is ItemContent.Widget }
            if (widgetItem != null) {
                val spans by produceWidgetSpans(widgetItem, cell, config)
                WidgetResizeFrame(
                    area = widgetItem.area,
                    spans = spans,
                    cellW = cellW,
                    cellH = cellH,
                    columns = config.columns,
                    rows = config.rows,
                    resetKey = r.rejections,
                    onResize = { r.onResize(widgetItem.id, it) },
                    onRemove = { r.onRemove(widgetItem.id) },
                    onDismiss = r.onDismiss,
                )
            }
        }
        // Where a dragged widget would land.
        drag.hoverArea?.takeIf { drag.currentPage == page }?.let { a ->
            Box(
                Modifier
                    .offset(x = cellW * a.x, y = cellH * a.y)
                    .size(cellW * a.spanX, cellH * a.spanY)
                    .padding(2.dp)
                    .border(2.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(12.dp)),
            )
        }
    }
}
