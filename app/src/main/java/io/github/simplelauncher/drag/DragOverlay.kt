package io.github.simplelauncher.drag

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.icons.rememberAppIcon
import io.github.simplelauncher.layout.appKey
import io.github.simplelauncher.ui.appContainer
import kotlin.math.roundToInt

private val DRAG_ICON_SIZE = 57.dp // 52dp × 1.1

/** Draws the dragged app's icon centered under the finger. Must sit at the window origin. */
@Composable
fun DragOverlay() {
    val drag = LocalDragController.current
    val app = drag.subject?.content?.appKey ?: return
    val icon by rememberAppIcon(app, appContainer().iconCache)
    val half = with(LocalDensity.current) { DRAG_ICON_SIZE.toPx() / 2 }
    icon?.let {
        Image(
            it,
            contentDescription = null,
            modifier = Modifier
                .offset { IntOffset((drag.pointer.x - half).roundToInt(), (drag.pointer.y - half).roundToInt()) }
                .size(DRAG_ICON_SIZE),
        )
    }
}
