package io.github.simplelauncher.folder

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.R
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.drag.DragController
import io.github.simplelauncher.drag.DragSource
import io.github.simplelauncher.drag.DragSubject
import io.github.simplelauncher.drag.LocalDragController
import io.github.simplelauncher.home.ICON_SIZE
import io.github.simplelauncher.settings.LabelArea
import io.github.simplelauncher.ui.AppLabel
import io.github.simplelauncher.ui.LocalAppearance
import io.github.simplelauncher.ui.iconSize
import io.github.simplelauncher.icons.rememberAppIcon
import io.github.simplelauncher.layout.Cell
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.layout.DropTarget
import io.github.simplelauncher.layout.HomeItem
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.ui.appContainer
import io.github.simplelauncher.ui.longPressDrag
import io.github.simplelauncher.ui.LocalActionRunner
import io.github.simplelauncher.ui.swipeUp

private val FOLDER_BACKGROUND = Color.White.copy(alpha = 0.3f)
private val HOVER_RING = Color.White.copy(alpha = 0.35f)
private val HOVER_RING_SIZE = 64.dp
private const val PREVIEW_ICON_FRACTION = 0.4f

/**
 * A folder on the home grid or dock. Tap and swipe up follow [FolderGestures] (cover mode swaps
 * them); long press opens Edit/Remove; long press and move drags the folder.
 */
@Composable
fun FolderIcon(
    item: HomeItem,
    folder: ItemContent.Folder,
    source: DragSource,
    labelArea: LabelArea,
    onOpen: (anchor: Rect) -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val iconSize = iconSize(ICON_SIZE)
    val container = appContainer()
    val drag = LocalDragController.current
    val runAction = LocalActionRunner.current
    val haptics = LocalHapticFeedback.current
    var menuOpen by remember { mutableStateOf(false) }
    val homePresses = io.github.simplelauncher.ui.LocalHomePresses.current
    androidx.compose.runtime.LaunchedEffect(homePresses) { menuOpen = false }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val beingDragged = drag.subject?.itemId == item.id
    val hovered = rememberMergeHover(drag, item)

    fun run(action: FolderAction) = when (action) {
        FolderAction.Open -> onOpen(bounds)
        is FolderAction.Launch -> container.appActions.launch(action.app, null)
        FolderAction.Nothing -> Unit
        is FolderAction.Run -> runAction(action.action)
    }

    Box(modifier.alpha(if (beingDragged) 0.3f else 1f), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .longPressDrag(
                    onTap = { run(FolderGestures.onTap(folder)) },
                    onLongPress = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuOpen = true
                    },
                    onDragStart = { at ->
                        menuOpen = false
                        drag.start(DragSubject(folder, item.id, source), at)
                    },
                    onDrag = drag::move,
                    onDragEnd = drag::finish,
                    onDragCancel = drag::cancel,
                )
                .swipeUp { run(FolderGestures.onSwipeUp(folder)) },
        ) {
            Box(
                Modifier
                    .size(iconSize)
                    .onGloballyPositioned { bounds = it.boundsInWindow() },
                contentAlignment = Alignment.Center,
            ) {
                if (hovered) HoverRing()
                FolderPicture(folder, iconSize)
            }
            if (LocalAppearance.current.label(labelArea).show) {
                Spacer(Modifier.height(4.dp))
                AppLabel(folderTitle(folder), labelArea, Modifier.padding(horizontal = 2.dp))
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_edit_folder)) },
                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                onClick = {
                    menuOpen = false
                    onEdit()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_remove)) },
                leadingIcon = { Icon(Icons.Outlined.Close, contentDescription = null) },
                onClick = {
                    menuOpen = false
                    onRemove()
                },
            )
        }
    }
}

/** The folder's name, or the default name when it has none. */
@Composable
fun folderTitle(folder: ItemContent.Folder): String =
    folder.name.ifBlank { stringResource(R.string.folder_default_name) }

/** The folder's picture: a 2×2 preview of its first 4 apps, or the cover app's icon in cover mode. */
@Composable
fun FolderPicture(folder: ItemContent.Folder, size: Dp) {
    val cache = appContainer().iconCache
    val cover = FolderGestures.coverIcon(folder)
    if (cover != null) {
        AppIconImage(cover, size)
        return
    }
    val mini = size * PREVIEW_ICON_FRACTION
    val apps = folder.entries.take(4).map { it.app }
    Box(Modifier.size(size).background(FOLDER_BACKGROUND, CircleShape), contentAlignment = Alignment.Center) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            apps.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    row.forEach { AppIconImage(it, mini) }
                    if (row.size == 1) Spacer(Modifier.size(mini))
                }
            }
        }
    }
}

@Composable
private fun AppIconImage(app: AppKey, size: Dp) {
    val icon by rememberAppIcon(app, appContainer().iconCache)
    Box(Modifier.size(size)) { icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(size)) } }
}

/** The circle drawn behind an icon that a dragged app would merge with. */
@Composable
fun HoverRing() {
    Box(Modifier.size(HOVER_RING_SIZE).background(HOVER_RING, CircleShape))
}

/**
 * Whether the dragged app is over the center of [item], so dropping would make or join a folder.
 * A derived state, so only the icons whose answer changes recompose while the finger moves.
 */
@Composable
fun rememberMergeHover(drag: DragController, item: HomeItem): Boolean {
    val hovered by remember(drag, item) {
        derivedStateOf {
            val subject = drag.subject
            val page = if (item.container == Container.DOCK) 0 else item.page
            subject != null && subject.itemId != item.id && subject.content is ItemContent.App &&
                drag.hoverTarget == DropTarget(item.container, page, Cell(item.x, item.y))
        }
    }
    return hovered
}
