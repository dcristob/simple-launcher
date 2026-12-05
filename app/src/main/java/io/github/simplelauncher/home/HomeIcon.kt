package io.github.simplelauncher.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.R
import io.github.simplelauncher.apps.AppInfo
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.drag.DragSource
import io.github.simplelauncher.drag.DragSubject
import io.github.simplelauncher.drag.LocalDragController
import io.github.simplelauncher.folder.HoverRing
import io.github.simplelauncher.folder.rememberMergeHover
import io.github.simplelauncher.icons.rememberAppIcon
import io.github.simplelauncher.layout.HomeItem
import io.github.simplelauncher.ui.AppMenu
import io.github.simplelauncher.ui.appContainer
import io.github.simplelauncher.ui.longPressDrag

/** An app on the home grid or dock: tap launches, long press opens the menu, long press + move drags. */
@Composable
fun HomeIcon(
    item: HomeItem,
    app: AppKey,
    info: AppInfo?,
    source: DragSource,
    showLabel: Boolean,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 52.dp,
) {
    val container = appContainer()
    val drag = LocalDragController.current
    val icon by rememberAppIcon(app, container.iconCache)
    var menuOpen by remember { mutableStateOf(false) }
    val homePresses = io.github.simplelauncher.ui.LocalHomePresses.current
    androidx.compose.runtime.LaunchedEffect(homePresses) { menuOpen = false }
    val haptics = LocalHapticFeedback.current
    val beingDragged = drag.subject?.itemId == item.id
    val hovered = rememberMergeHover(drag, item)

    Box(modifier.alpha(if (beingDragged) 0.3f else 1f), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.longPressDrag(
                onTap = { container.appActions.launch(app, null) },
                onLongPress = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    menuOpen = true
                },
                onDragStart = { at ->
                    menuOpen = false
                    drag.start(DragSubject(ItemContent.App(app), item.id, source), at)
                },
                onDrag = drag::move,
                onDragEnd = drag::finish,
                onDragCancel = drag::cancel,
            ),
        ) {
            Box(Modifier.size(iconSize), contentAlignment = Alignment.Center) {
                if (hovered) HoverRing()
                icon?.let { Image(it, contentDescription = info?.label, modifier = Modifier.size(iconSize)) }
            }
            if (showLabel) {
                Spacer(Modifier.height(4.dp))
                IconLabel(info?.label.orEmpty())
            }
        }
        AppMenu(
            app = app,
            actions = container.appActions,
            expanded = menuOpen,
            onDismiss = { menuOpen = false },
        ) { dismiss ->
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_remove)) },
                leadingIcon = { Icon(Icons.Outlined.Close, contentDescription = null) },
                onClick = {
                    dismiss()
                    onRemove()
                },
            )
        }
    }
}

/** An icon's label over the wallpaper: one white line with a shadow. */
@Composable
fun IconLabel(text: String) {
    Text(
        text = text,
        color = Color.White,
        style = MaterialTheme.typography.bodySmall.copy(
            shadow = Shadow(Color.Black.copy(alpha = 0.7f), blurRadius = 6f),
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 2.dp),
    )
}
