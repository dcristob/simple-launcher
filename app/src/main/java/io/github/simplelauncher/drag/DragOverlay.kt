package io.github.simplelauncher.drag

import io.github.simplelauncher.ui.iconSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.simplelauncher.icons.rememberAppIcon
import io.github.simplelauncher.folder.FolderPicture
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.ui.appContainer
import kotlin.math.roundToInt

private val DRAG_ICON_SIZE = 57.dp // 52dp × 1.1
private const val WIDGET_DRAG_ALPHA = 0.85f

/**
 * Draws what is dragged under the finger: an app's icon or a folder's picture centred on it, or a
 * widget's picture held where it was grabbed (a translucent card of its size when there is no
 * picture). Must sit at the window origin.
 */
@Composable
fun DragOverlay() {
    val drag = LocalDragController.current
    val subject = drag.subject ?: return
    val content = subject.content
    if (content is ItemContent.Widget) {
        WidgetDragPicture(drag, subject)
        return
    }
    val dragIconSize = iconSize(DRAG_ICON_SIZE)
    val half = with(LocalDensity.current) { dragIconSize.toPx() / 2 }
    Box(
        Modifier
            .offset { IntOffset((drag.pointer.x - half).roundToInt(), (drag.pointer.y - half).roundToInt()) }
            .size(dragIconSize),
    ) {
        when (content) {
            is ItemContent.App -> {
                val icon by rememberAppIcon(content.key, appContainer().iconCache)
                icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(dragIconSize)) }
            }
            is ItemContent.Folder -> FolderPicture(content, dragIconSize)
            is ItemContent.Widget -> Unit
        }
    }
}

@Composable
private fun WidgetDragPicture(drag: DragController, subject: DragSubject) {
    val image = drag.image
    if (image != null) {
        Image(
            image,
            contentDescription = null,
            modifier = Modifier
                .offset {
                    IntOffset((drag.pointer.x - drag.imageGrab.x).roundToInt(), (drag.pointer.y - drag.imageGrab.y).roundToInt())
                }
                .alpha(WIDGET_DRAG_ALPHA),
        )
        return
    }
    val cell by appContainer().cellSize.collectAsStateWithLifecycle()
    val c = cell ?: return
    val density = LocalDensity.current
    val w = (c.widthDp * subject.span.x).dp
    val h = (c.heightDp * subject.span.y).dp
    // The grabbed cell's centre under the finger.
    val gx = with(density) { (c.widthDp * (subject.grab.x + 0.5f)).dp.toPx() }
    val gy = with(density) { (c.heightDp * (subject.grab.y + 0.5f)).dp.toPx() }
    Box(
        Modifier
            .offset { IntOffset((drag.pointer.x - gx).roundToInt(), (drag.pointer.y - gy).roundToInt()) }
            .size(w, h)
            .background(Color.White.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
    )
}
