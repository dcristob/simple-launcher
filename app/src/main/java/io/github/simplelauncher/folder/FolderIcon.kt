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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.collectAsState
import io.github.simplelauncher.ui.LayoutEditItem
import io.github.simplelauncher.settings.FolderPreview
import io.github.simplelauncher.icons.IconCache
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.offset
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
            LayoutEditItem {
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
}

/** The folder's name, or the default name when it has none. */
@Composable
fun folderTitle(folder: ItemContent.Folder): String =
    folder.name.ifBlank { stringResource(R.string.folder_default_name) }

/**
 * The folder's picture: its custom icon; else the cover app's icon in cover mode; else a preview of
 * its first apps, as a 2×2 grid or a diagonal stack (Folders settings). A custom icon that can't be
 * loaded draws the preview instead.
 */
@Composable
fun FolderPicture(folder: ItemContent.Folder, size: Dp) {
    val cache = appContainer().iconCache
    folder.icon?.let { custom ->
        // Loading: an empty space (never a flash of the preview). Failed: the preview below.
        when (val load = rememberFolderIcon(IconCache.folderKey(custom), cache).value) {
            CustomIcon.Loading -> {
                Box(Modifier.size(size))
                return
            }
            is CustomIcon.Ready -> {
                Image(load.image, contentDescription = null, modifier = Modifier.size(size).testTag(CUSTOM_ICON_TAG))
                return
            }
            CustomIcon.Failed -> Unit
        }
    }
    val cover = FolderGestures.coverIcon(folder)
    if (cover != null) {
        AppIconImage(cover, size)
        return
    }
    val apps = folder.entries.map { it.app }
    Box(Modifier.size(size).background(FOLDER_BACKGROUND, CircleShape), contentAlignment = Alignment.Center) {
        when (LocalAppearance.current.folders.preview) {
            FolderPreview.GRID -> {
                val mini = size * PREVIEW_ICON_FRACTION
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    apps.take(4).chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            row.forEach { AppIconImage(it, mini, Modifier.testTag(PREVIEW_ICON_TAG)) }
                            if (row.size == 1) Spacer(Modifier.size(mini))
                        }
                    }
                }
            }
            FolderPreview.STACKED -> {
                // The first app in front, the next two behind it, up and to the left (Nova's "Stack").
                val mini = size * STACK_ICON_FRACTION
                val shown = apps.take(3)
                shown.indices.reversed().forEach { i ->
                    val shift = size * STACK_STEP_FRACTION * (i - (shown.size - 1) / 2f)
                    AppIconImage(shown[i], mini, Modifier.offset(x = -shift, y = -shift).testTag(PREVIEW_ICON_TAG))
                }
            }
        }
    }
}

@Composable
private fun AppIconImage(app: AppKey, size: Dp, modifier: Modifier = Modifier) {
    val icon by rememberAppIcon(app, appContainer().iconCache)
    Box(modifier.size(size)) { icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(size)) } }
}

/** Test tags of a folder's preview icons and of its custom icon. */
const val PREVIEW_ICON_TAG = "folder_preview_icon"
const val CUSTOM_ICON_TAG = "folder_custom_icon"
private const val STACK_ICON_FRACTION = 0.55f
private const val STACK_STEP_FRACTION = 0.14f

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

/** A custom folder icon's state: loading, loaded, or unloadable (then the preview is drawn). */
private sealed interface CustomIcon {
    data object Loading : CustomIcon
    data class Ready(val image: androidx.compose.ui.graphics.ImageBitmap) : CustomIcon
    data object Failed : CustomIcon
}

/** As [rememberAppIcon], but telling "still loading" from "couldn't load"; a reload keeps the old image meanwhile. */
@Composable
private fun rememberFolderIcon(key: io.github.simplelauncher.apps.AppKey, cache: IconCache): androidx.compose.runtime.State<CustomIcon> {
    val version by cache.version.collectAsState()
    return produceState(cache.peek(key)?.let(CustomIcon::Ready) ?: CustomIcon.Loading, key, version) {
        value = cache.get(key)?.let(CustomIcon::Ready) ?: CustomIcon.Failed
    }
}
