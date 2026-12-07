package io.github.simplelauncher.widget

import androidx.compose.foundation.Image
import io.github.simplelauncher.ui.safeTop
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.R
import io.github.simplelauncher.drag.DragSource
import io.github.simplelauncher.drag.DragSubject
import io.github.simplelauncher.drag.LocalDragController
import io.github.simplelauncher.layout.Cell
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.ui.longPressDrag

const val WIDGET_PICKER_LIST = "widgetPickerList"
private val PREVIEW_HEIGHT = 160.dp
private val CARD_WIDTH = 180.dp

/**
 * The widget picker: apps in alphabetical order, each with a row of its widgets (preview, name,
 * size in cells). Tap a widget to add it; long-press and move to drag it onto a home page.
 * [groups] null means still loading.
 */
@Composable
fun WidgetPicker(
    groups: List<WidgetGroup>?,
    cell: CellSize,
    onClose: () -> Unit,
    onAdd: (PickerWidget) -> Unit,
    onDragOut: (PickerWidget) -> Unit,
    modifier: Modifier = Modifier,
    preview: @Composable (PickerWidget, Modifier) -> Unit = { w, m -> WidgetPreview(w.spec, w.spans.default, cell, m) },
) {
    // Drawn with Modifier.background, not a Surface, so the text colour must be set here or it stays black in dark mode.
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(
            modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.97f))
                .windowInsetsPadding(WindowInsets.safeTop)
                .navigationBarsPadding(),
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.widget_picker_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.widget_picker_close)) }
            }
            when {
                groups == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                groups.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.widget_picker_empty), style = MaterialTheme.typography.bodyLarge)
                }
                else -> LazyColumn(Modifier.fillMaxSize().testTag(WIDGET_PICKER_LIST), contentPadding = PaddingValues(bottom = 16.dp)) {
                    items(groups, key = { "${it.packageName}#${it.userSerial}" }) { group ->
                        Column(Modifier.padding(vertical = 8.dp)) {
                            Text(
                                group.appLabel,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(group.widgets, key = { it.spec.provider.className }) { w ->
                                    WidgetCard(w, preview, onAdd, onDragOut)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetCard(
    widget: PickerWidget,
    preview: @Composable (PickerWidget, Modifier) -> Unit,
    onAdd: (PickerWidget) -> Unit,
    onDragOut: (PickerWidget) -> Unit,
) {
    val drag = LocalDragController.current
    val span = widget.spans.default
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
        Column(
            Modifier
                .width(CARD_WIDTH)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp))
                .longPressDrag(
                    onTap = { onAdd(widget) },
                    onLongPress = {},
                    onDragStart = { at ->
                        if (drag.refuseLocked()) return@longPressDrag
                        onDragOut(widget)
                        drag.start(DragSubject(ItemContent.Widget(widget.spec.provider, null), null, DragSource.PICKER, span, Cell(0, 0)), at)
                    },
                    onDrag = drag::move,
                    onDragEnd = drag::finish,
                    onDragCancel = drag::cancel,
                )
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            preview(widget, Modifier.fillMaxWidth().height(PREVIEW_HEIGHT))
            Spacer(Modifier.height(6.dp))
            Text(widget.spec.label, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Text(stringResource(R.string.widget_size, span.x, span.y), style = MaterialTheme.typography.labelSmall)
        }
    }
}
