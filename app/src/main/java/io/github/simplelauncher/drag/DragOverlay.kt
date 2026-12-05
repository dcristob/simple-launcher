package io.github.simplelauncher.drag

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.icons.rememberAppIcon
import io.github.simplelauncher.folder.FolderPicture
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.ui.appContainer
import kotlin.math.roundToInt

private val DRAG_ICON_SIZE = 57.dp // 52dp × 1.1

/** Draws the dragged app's icon, or folder picture, centered under the finger. Must sit at the window origin. */
@Composable
fun DragOverlay() {
    val drag = LocalDragController.current
    val content = drag.subject?.content ?: return
    val half = with(LocalDensity.current) { DRAG_ICON_SIZE.toPx() / 2 }
    Box(
        Modifier
            .offset { IntOffset((drag.pointer.x - half).roundToInt(), (drag.pointer.y - half).roundToInt()) }
            .size(DRAG_ICON_SIZE),
    ) {
        when (content) {
            is ItemContent.App -> {
                val icon by rememberAppIcon(content.key, appContainer().iconCache)
                icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(DRAG_ICON_SIZE)) }
            }
            is ItemContent.Folder -> FolderPicture(content, DRAG_ICON_SIZE)
            is ItemContent.Widget -> Unit // drawn from Task 7 on
        }
    }
}
