package io.github.simplelauncher.drawer

import android.graphics.Rect
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.apps.AppInfo
import io.github.simplelauncher.icons.IconCache
import io.github.simplelauncher.icons.rememberAppIcon
import io.github.simplelauncher.ui.AppMenu
import io.github.simplelauncher.ui.longPressDrag
import io.github.simplelauncher.R
import io.github.simplelauncher.drag.DragSource
import io.github.simplelauncher.drag.DragSubject
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.drag.LocalDragController
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.ui.res.stringResource
import io.github.simplelauncher.launch.AppActions

@Composable
fun AppGridItem(
    app: AppInfo,
    iconCache: IconCache,
    actions: AppActions,
    onLaunched: () -> Unit,
    onDragOut: () -> Unit,
    onAddToHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val drag = LocalDragController.current
    val icon by rememberAppIcon(app.key, iconCache)
    var bounds by remember { mutableStateOf<Rect?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current

    Box(modifier) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .longPressDrag(
                    onTap = {
                        actions.launch(app.key, bounds)
                        onLaunched()
                    },
                    onLongPress = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuOpen = true
                    },
                    onDragStart = { at ->
                        menuOpen = false
                        onDragOut()
                        drag.start(DragSubject(ItemContent.App(app.key), null, DragSource.DRAWER), at)
                    },
                    onDrag = drag::move,
                    onDragEnd = drag::finish,
                    onDragCancel = drag::cancel,
                )
                .padding(vertical = 8.dp),
        ) {
            Box(
                Modifier
                    .size(48.dp)
                    .onGloballyPositioned { coords ->
                        val r = coords.boundsInWindow()
                        bounds = Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt())
                    },
            ) {
                icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(48.dp)) }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = app.label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        AppMenu(
            app = app.key,
            actions = actions,
            expanded = menuOpen,
            onDismiss = { menuOpen = false },
            onShortcutLaunched = onLaunched,
        ) { dismiss ->
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_add_to_home)) },
                leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                onClick = {
                    dismiss()
                    onAddToHome()
                },
            )
        }
    }
}
