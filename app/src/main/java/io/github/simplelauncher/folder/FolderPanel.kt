package io.github.simplelauncher.folder

import androidx.compose.foundation.Image
import io.github.simplelauncher.ui.safeTop
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import io.github.simplelauncher.ui.LayoutEditItem
import io.github.simplelauncher.settings.FolderStyle
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.simplelauncher.R
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.drag.DragSource
import io.github.simplelauncher.drag.DragSubject
import io.github.simplelauncher.drag.DropResult
import io.github.simplelauncher.drag.FolderZone
import io.github.simplelauncher.drag.LocalDragController
import io.github.simplelauncher.icons.rememberAppIcon
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.layout.FolderEntry
import io.github.simplelauncher.layout.FolderOrder
import io.github.simplelauncher.layout.HomeItem
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.ui.AppMenu
import io.github.simplelauncher.ui.appContainer
import io.github.simplelauncher.ui.longPressDrag
import io.github.simplelauncher.settings.LabelArea
import io.github.simplelauncher.ui.AppLabel
import io.github.simplelauncher.ui.LocalAppearance
import io.github.simplelauncher.ui.iconSize
import io.github.simplelauncher.ui.labelHeight
import kotlin.math.roundToInt

private const val COLUMNS = 4
/** A cell's height with 52 dp icons and one 12 sp label; it grows with the icon and label settings. */
private val CELL_HEIGHT = 96.dp
private val DEFAULT_LABEL_HEIGHT = 16.dp
private val ENTRY_ICON = 52.dp
private val SCRIM = Color.Black.copy(alpha = 0.3f)
private val EDGE_MARGIN = 16.dp

/** Height of the Remove bar shown while dragging; the panel stays below it so they never overlap. */
private val REMOVE_BAR_HEIGHT = 56.dp
private const val ZONE_KEY = "folder"

/**
 * An open folder: a scrim (tap closes) and a panel centered on the folder icon, with its title (tap
 * edits) and its apps. Apps launch on tap, open their menu on long press, and drag on long press and
 * move: inside the panel they reorder, and leaving the panel calls [onDragOut] — the panel then
 * stays composed but invisible ([hidden]) so the drag's gesture survives, like the drawer's.
 */
@Composable
fun FolderPanel(
    item: HomeItem,
    folder: ItemContent.Folder,
    anchor: Rect,
    hidden: Boolean,
    onClose: () -> Unit,
    onEdit: () -> Unit,
    onDragOut: () -> Unit,
    onLaunch: (AppKey) -> Unit,
    onRemoveEntry: (Long) -> Unit,
) {
    val drag = LocalDragController.current
    val density = LocalDensity.current
    val apps by appContainer().appRepository.apps.collectAsStateWithLifecycle()
    val labels = remember(apps) { apps.associate { it.key to it.label } }
    var panelBounds by remember { mutableStateOf(Rect.Zero) }
    var gridBounds by remember { mutableStateOf(Rect.Zero) }
    var panelHeight by remember { mutableIntStateOf(0) }
    val currentEntries by rememberUpdatedState(folder.entries)
    val currentDragOut by rememberUpdatedState(onDragOut)

    // The drop zone exists only while the panel is visible.
    DisposableEffect(hidden) {
        if (hidden) drag.unregister(ZONE_KEY)
        onDispose { drag.unregister(ZONE_KEY) }
    }
    LaunchedEffect(panelBounds, gridBounds, hidden, folder.entries.size) {
        if (!hidden && panelBounds != Rect.Zero) {
            drag.register(ZONE_KEY, FolderZone(panelBounds, gridBounds, item.id, COLUMNS, folder.entries.size))
        }
    }
    // Dragging an app out of the panel closes it (invisibly, until the drag ends).
    LaunchedEffect(hidden) {
        if (hidden) return@LaunchedEffect
        snapshotFlow {
            val s = drag.subject
            s != null && s.source == DragSource.FOLDER && panelBounds != Rect.Zero && !panelBounds.contains(drag.pointer)
        }.collect { out -> if (out) currentDragOut() }
    }

    // While one of this folder's apps is dragged over it, show the order it would land in.
    val shown by remember(item.id) {
        derivedStateOf {
            val s = drag.subject
            val r = drag.resolve() as? DropResult.InFolder
            if (s?.source == DragSource.FOLDER && s.itemId != null && r?.folderId == item.id) {
                FolderOrder.move(currentEntries, s.itemId, r.rank)
            } else {
                currentEntries
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = if (hidden) 0f else 1f }) {
        if (!hidden) {
            Box(Modifier.fillMaxSize().background(SCRIM).pointerInput(Unit) { detectTapGestures { onClose() } })
        }
        val margin = with(density) { EDGE_MARGIN.toPx() }
        val minTop = WindowInsets.safeTop.getTop(density) + with(density) { REMOVE_BAR_HEIGHT.toPx() } + margin
        val screenBottom = with(density) { maxHeight.toPx() } - WindowInsets.navigationBars.getBottom(density) - margin
        val inDock = item.container == Container.DOCK
        val maxBottom = panelBottomLimit(anchor.top - margin, screenBottom, aboveAnchor = inDock)
        val top = if (inDock) {
            panelTop(anchor.center.y, panelHeight.toFloat(), minTop, maxBottom)
        } else {
            panelTopBesideAnchor(anchor.top, anchor.bottom, panelHeight.toFloat(), minTop, maxBottom, margin)
        }
        val maxPanelHeight = with(density) { (maxBottom - minTop).coerceAtLeast(0f).toDp() }

        Column(
            Modifier
                .offset { IntOffset(0, top.roundToInt()) }
                .padding(horizontal = EDGE_MARGIN)
                .fillMaxWidth()
                .heightIn(max = maxPanelHeight)
                .onSizeChanged { panelHeight = it.height }
                .onGloballyPositioned { panelBounds = it.boundsInWindow() }
                .background(folderPanelColor(LocalAppearance.current.folders, MaterialTheme.colorScheme.surfaceContainerHigh), RoundedCornerShape(24.dp))
                // Taps on the panel itself must not reach the scrim.
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(vertical = 12.dp),
        ) {
            Text(
                text = folderTitle(folder),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onEdit).padding(vertical = 8.dp),
            )
            val rows = (folder.entries.size + COLUMNS - 1) / COLUMNS
            val cellHeight = CELL_HEIGHT + iconSize(ENTRY_ICON) - ENTRY_ICON + labelHeight(LabelArea.FOLDER) - DEFAULT_LABEL_HEIGHT
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .height(cellHeight * rows)
                    .onGloballyPositioned {
                        // Unclipped: the full grid, even the rows scrolled out of view.
                        gridBounds = Rect(it.positionInWindow(), Size(it.size.width.toFloat(), it.size.height.toFloat()))
                    },
            ) {
                val cellW = maxWidth / COLUMNS
                // One Box with offsets, keyed by id: an app moving to another row during a reorder
                // keeps its composable, so its drag gesture isn't cancelled.
                shown.forEachIndexed { index, entry ->
                    key(entry.id) {
                        FolderEntryIcon(
                            entry = entry,
                            label = labels[entry.app].orEmpty(),
                            onLaunch = { onLaunch(entry.app) },
                            onRemove = { onRemoveEntry(entry.id) },
                            modifier = Modifier
                                .offset(x = cellW * (index % COLUMNS), y = cellHeight * (index / COLUMNS))
                                .size(cellW, cellHeight),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderEntryIcon(
    entry: FolderEntry,
    label: String,
    onLaunch: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = appContainer()
    val drag = LocalDragController.current
    val haptics = LocalHapticFeedback.current
    val icon by rememberAppIcon(entry.app, container.iconCache)
    val iconSize = iconSize(ENTRY_ICON)
    var menuOpen by remember { mutableStateOf(false) }
    val homePresses = io.github.simplelauncher.ui.LocalHomePresses.current
    androidx.compose.runtime.LaunchedEffect(homePresses) { menuOpen = false }
    val beingDragged = drag.subject?.itemId == entry.id

    Box(modifier.alpha(if (beingDragged) 0.3f else 1f), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.longPressDrag(
                onTap = onLaunch,
                onLongPress = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    menuOpen = true
                },
                onDragStart = { at ->
                    menuOpen = false
                    drag.start(DragSubject(ItemContent.App(entry.app), entry.id, DragSource.FOLDER), at)
                },
                onDrag = drag::move,
                onDragEnd = drag::finish,
                onDragCancel = drag::cancel,
            ),
        ) {
            Box(Modifier.size(iconSize)) {
                icon?.let { Image(it, contentDescription = label, modifier = Modifier.size(iconSize)) }
            }
            if (LocalAppearance.current.label(LabelArea.FOLDER).show) {
                Spacer(Modifier.height(4.dp))
                AppLabel(label, LabelArea.FOLDER, Modifier.padding(horizontal = 2.dp))
            }
        }
        AppMenu(
            app = entry.app,
            actions = container.appActions,
            expanded = menuOpen,
            onDismiss = { menuOpen = false },
        ) { dismiss ->
            LayoutEditItem {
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
}

/** The open folder's background: the Folders setting's colour (or the theme's), at its opacity. */
fun folderPanelColor(style: FolderStyle, themeColor: Color): Color =
    (style.color?.let { Color(it or 0xFF000000) } ?: themeColor).let { it.copy(alpha = it.alpha * style.opacity / 100f) }
