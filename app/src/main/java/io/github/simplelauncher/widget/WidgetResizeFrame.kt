package io.github.simplelauncher.widget

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.R
import io.github.simplelauncher.layout.Area

private val HANDLE = 20.dp

/**
 * Nova's widget resize frame, drawn over a home page whose cells are [cellW] × [cellH]: an outline
 * snapped to cells, a handle on each edge the widget may be resized along, and a Remove button.
 * Dragging a handle previews the new area; releasing it asks [onResize]. A tap anywhere else
 * calls [onDismiss]. [spans] null (a placeholder, or limits not known) allows no resizing.
 * [resetKey] changes when a resize was rejected, so the preview snaps back.
 */
@Composable
fun WidgetResizeFrame(
    area: Area,
    spans: WidgetSpans?,
    cellW: Dp,
    cellH: Dp,
    columns: Int,
    rows: Int,
    resetKey: Int,
    onResize: (Area) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    var preview by remember(area, resetKey) { mutableStateOf(area) }
    val currentArea by rememberUpdatedState(area)
    val density = LocalDensity.current
    val cellPx = with(density) { cellW.toPx() } to with(density) { cellH.toPx() }

    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onDismiss() } }) {
        Box(
            Modifier
                .offset(cellW * preview.x, cellH * preview.y)
                .size(cellW * preview.spanX, cellH * preview.spanY)
                .padding(2.dp)
                .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)),
        )
        if (spans != null) {
            for (edge in Edge.entries) {
                val horizontal = edge == Edge.LEFT || edge == Edge.RIGHT
                val resizable = if (horizontal) spans.min.x != spans.max.x else spans.min.y != spans.max.y
                if (!resizable) continue
                val (hx, hy) = when (edge) {
                    Edge.LEFT -> cellW * preview.x to cellH * (preview.y + preview.spanY / 2f)
                    Edge.RIGHT -> cellW * (preview.x + preview.spanX) to cellH * (preview.y + preview.spanY / 2f)
                    Edge.TOP -> cellW * (preview.x + preview.spanX / 2f) to cellH * preview.y
                    Edge.BOTTOM -> cellW * (preview.x + preview.spanX / 2f) to cellH * (preview.y + preview.spanY)
                }
                Box(
                    Modifier
                        .offset(hx - HANDLE / 2, hy - HANDLE / 2)
                        .size(HANDLE)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                        .border(2.dp, MaterialTheme.colorScheme.onPrimary, CircleShape)
                        .pointerInput(edge, spans, columns, rows) {
                            var total = 0f
                            detectDragGestures(
                                onDragStart = { total = 0f },
                                onDragEnd = { if (preview != currentArea) onResize(preview) },
                                onDragCancel = { preview = currentArea },
                            ) { change, amount ->
                                change.consume()
                                total += if (horizontal) amount.x else amount.y
                                val cell = if (horizontal) cellPx.first else cellPx.second
                                preview = resizeArea(currentArea, edge, deltaCells(total, cell), spans, columns, rows)
                            }
                        },
                )
            }
        }
        // Remove, centred above the frame (inside it when the frame touches the top).
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .offset(cellW * preview.x, (cellH * preview.y - 44.dp).coerceAtLeast(0.dp))
                .size(width = cellW * preview.spanX, height = 40.dp)
                .padding(horizontal = 8.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.pointerInput(Unit) { detectTapGestures { onRemove() } }.padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.menu_remove), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/** Which widget shows its resize frame, and what the frame's buttons do. */
class WidgetFrameState(
    val id: Long,
    val rejections: Int,
    val onResize: (Long, Area) -> Unit,
    val onRemove: (Long) -> Unit,
    val onDismiss: () -> Unit,
)

/**
 * The resize limits of a placed widget, from its provider (null while loading or when unknown). Its
 * current size always stays allowed, even if the provider's limits changed since.
 */
@Composable
fun produceWidgetSpans(
    item: io.github.simplelauncher.layout.HomeItem,
    cell: CellSize,
    config: io.github.simplelauncher.layout.LayoutConfig,
): androidx.compose.runtime.State<WidgetSpans?> {
    val widgets = io.github.simplelauncher.ui.appContainer().widgets
    val widget = item.content as? io.github.simplelauncher.layout.ItemContent.Widget
    return androidx.compose.runtime.produceState<WidgetSpans?>(null, item.id, widget, cell) {
        val id = widget?.appWidgetId ?: return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val info = widgets.boundInfo(id) ?: return@runCatching null
                val spans = WidgetSizing.spans(widgets.toSpec(info, widget.provider.userSerial), cell, config.columns, config.rows)
                    ?: return@runCatching null
                val cur = io.github.simplelauncher.layout.Span(item.spanX, item.spanY)
                spans.copy(
                    min = io.github.simplelauncher.layout.Span(minOf(spans.min.x, cur.x), minOf(spans.min.y, cur.y)),
                    max = io.github.simplelauncher.layout.Span(maxOf(spans.max.x, cur.x), maxOf(spans.max.y, cur.y)),
                )
            }.getOrNull()
        }
    }
}
