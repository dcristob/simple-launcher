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
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.apps.AppInfo
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.drag.DockZone
import io.github.simplelauncher.drag.DragSource
import io.github.simplelauncher.drag.LocalDragController
import io.github.simplelauncher.layout.HomeItem
import io.github.simplelauncher.layout.appKey

private val DOCK_HEIGHT = 88.dp

/** The quick-launch row. Slot i holds the dock item with x == i. No labels (Nova default). */
@Composable
fun Dock(
    items: List<HomeItem>,
    labels: Map<AppKey, AppInfo>,
    slots: Int,
    onRemove: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val drag = LocalDragController.current
    DisposableEffect(Unit) { onDispose { drag.unregister("dock") } }

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(DOCK_HEIGHT)
            .onGloballyPositioned { drag.register("dock", DockZone(it.boundsInWindow(), slots)) },
    ) {
        val slotW = maxWidth / slots
        items.forEach { item ->
            val app = item.appKey ?: return@forEach
            key(item.id) {
                HomeIcon(
                    item = item,
                    app = app,
                    info = labels[app],
                    source = DragSource.DOCK,
                    showLabel = false,
                    onRemove = { onRemove(item.id) },
                    modifier = Modifier
                        .offset(x = slotW * item.x)
                        .size(slotW, DOCK_HEIGHT),
                )
            }
        }
    }
}
