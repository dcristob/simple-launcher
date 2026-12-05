package io.github.simplelauncher.drag

import androidx.compose.foundation.background
import io.github.simplelauncher.ui.safeTop
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.R

/** "Remove" drop bar shown at the top while dragging a home or dock item. */
@Composable
fun RemoveTarget(modifier: Modifier = Modifier) {
    val drag = LocalDragController.current
    val subject = drag.subject
    val visible = subject != null && subject.source != DragSource.DRAWER
    DisposableEffect(visible) {
        if (!visible) drag.unregister("remove")
        onDispose { drag.unregister("remove") }
    }
    if (!visible) return
    val hovering = drag.resolve() == DropResult.Remove
    Row(
        modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = if (hovering) 0.6f else 0.35f))
            .onGloballyPositioned { drag.register("remove", RemoveZone(it.boundsInWindow())) }
            .windowInsetsPadding(WindowInsets.safeTop)
            .height(56.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Close, contentDescription = null, tint = if (hovering) Color(0xFFFF6B6B) else Color.White)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.drag_remove), color = Color.White, style = MaterialTheme.typography.titleMedium)
    }
}
