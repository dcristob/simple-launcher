package io.github.simplelauncher.home

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.platform.LocalContext
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.simplelauncher.R
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Rect
import io.github.simplelauncher.drag.DragOverlay
import io.github.simplelauncher.drag.RemoveTarget
import io.github.simplelauncher.folder.FolderEditDialog
import io.github.simplelauncher.folder.FolderPanel
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.ui.appContainer
import io.github.simplelauncher.drag.DragController
import io.github.simplelauncher.drag.DropResult
import io.github.simplelauncher.drag.LocalDragController
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.drawer.DrawerScreen
import io.github.simplelauncher.drawer.DrawerViewModel
import kotlinx.coroutines.launch

class HomeActivity : ComponentActivity() {

    private val drawerViewModel: DrawerViewModel by viewModels { DrawerViewModel.Factory }
    private val homeViewModel: HomeViewModel by viewModels { HomeViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            LauncherTheme {
                val dragController = remember { DragController() }

                // DRAGGING_OUT is never restored: a drag can't survive recreation.
                var drawerState by rememberSaveable(stateSaver = DrawerStateSaver) { mutableStateOf(DrawerState.CLOSED) }
                val drawerOpen = drawerState == DrawerState.OPEN
                val container = appContainer()
                val items by homeViewModel.items.collectAsStateWithLifecycle()
                val apps by container.appRepository.apps.collectAsStateWithLifecycle()
                val labels = remember(apps) { apps.associateBy { it.key } }
                // The open folder (not saved: rotation closes it), and the folder being edited.
                var openFolder by remember { mutableStateOf<OpenFolder?>(null) }
                var editingFolder by remember { mutableStateOf<Long?>(null) }
                // Keeps the panel's content while its exit animation runs.
                var lastFolder by remember { mutableStateOf<OpenFolder?>(null) }
                SideEffect { if (openFolder != null) lastFolder = openFolder }
                // A folder that vanished (uninstalled apps, removed) closes; not mid-drag, though.
                LaunchedEffect(items, openFolder) {
                    val open = openFolder ?: return@LaunchedEffect
                    if (!open.hiddenByDrag && items.none { it.id == open.folderId && it.content is ItemContent.Folder }) openFolder = null
                }
                val pageCount by homeViewModel.pageCount.collectAsStateWithLifecycle()
                val pageHold = remember { PageHold() }
                LaunchedEffect(pageCount) { pageHold.onStoredPagesChanged(pageCount) }
                val pagerState = rememberPagerState { pagerPageCount(pageCount, dragController.isDragging, pageHold.pages) }
                // Set when a drag leaves the drawer, so the drawer stays invisible while it closes.
                var drawerHiddenByDrag by remember { mutableStateOf(false) }
                SideEffect {
                    dragController.onDrop = { subject, result ->
                        if (result is DropResult.OnCell && result.target.container == Container.DESKTOP) {
                            pageHold.onDrop(result.target.page, pageCount)
                        }
                        homeViewModel.onDrop(subject, result) {
                            pageHold.onRejected()
                            Toast.makeText(this@HomeActivity, R.string.drop_no_room, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                val scope = rememberCoroutineScope()
                val closeDrawer = {
                    drawerState = DrawerState.CLOSED
                    drawerViewModel.clearQuery()
                }
                // A drag out of the drawer keeps the drawer composed (invisible) until the drag ends.
                LaunchedEffect(dragController.isDragging) {
                    if (!dragController.isDragging && drawerState == DrawerState.DRAGGING_OUT) closeDrawer()
                    // Likewise a folder that an app was dragged out of.
                    if (!dragController.isDragging && openFolder?.hiddenByDrag == true) openFolder = null
                }

                // Home: close the drawer, or (only when already on home) go back to the first page.
                // Read state through rememberUpdatedState: the listener outlives this composition.
                val currentDrawerOpen by rememberUpdatedState(drawerOpen)
                val currentFolderOpen by rememberUpdatedState(openFolder != null)
                val currentCloseDrawer by rememberUpdatedState(closeDrawer)
                DisposableEffect(Unit) {
                    val listener = Consumer<Intent> { intent ->
                        if (!intent.hasCategory(Intent.CATEGORY_HOME)) return@Consumer
                        // onNewIntent arrives before onResume when coming back from another app.
                        val alreadyHome = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                        dragController.cancel()
                        when (homeIntentAction(currentDrawerOpen, currentFolderOpen, alreadyHome)) {
                            HomeAction.CLOSE_DRAWER -> currentCloseDrawer()
                            HomeAction.CLOSE_FOLDER -> openFolder = null
                            HomeAction.FIRST_PAGE -> scope.launch { pagerState.animateScrollToPage(0) }
                            HomeAction.NONE -> Unit
                        }
                    }
                    addOnNewIntentListener(listener)
                    onDispose { removeOnNewIntentListener(listener) }
                }
                BackHandler(enabled = drawerOpen) { closeDrawer() }
                // Back on the home screen does nothing; otherwise Android 9-11 finishes and recreates us.
                BackHandler(enabled = !drawerOpen) { }
                // Registered last, so it wins: Back closes an open folder first.
                BackHandler(enabled = openFolder != null) { openFolder = null }

                // Over the wallpaper the bars need light icons; over the drawer they follow the theme.
                val dark = isSystemInDarkTheme()
                LaunchedEffect(drawerOpen, dark) {
                    val lightBars = drawerOpen && !dark
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = lightBars
                        isAppearanceLightNavigationBars = lightBars
                    }
                }

                CompositionLocalProvider(LocalDragController provides dragController) {
                    Box(Modifier.fillMaxSize()) {
                        HomeScreen(
                            viewModel = homeViewModel,
                            pagerState = pagerState,
                            onOpenDrawer = {
                                drawerHiddenByDrag = false
                                drawerState = DrawerState.OPEN
                            },
                            onOpenFolder = { item, anchor -> openFolder = OpenFolder(item.id, anchor) },
                            onEditFolder = { editingFolder = it.id },
                        )
                        AnimatedVisibility(
                            visible = openFolder != null,
                            enter = fadeIn(tween(FOLDER_ANIM_MS)) + scaleIn(tween(FOLDER_ANIM_MS), initialScale = 0.9f),
                            // A folder hidden by a drag-out is already invisible: no exit animation.
                            exit = if (lastFolder?.hiddenByDrag == true) {
                                ExitTransition.None
                            } else {
                                fadeOut(tween(FOLDER_ANIM_MS)) + scaleOut(tween(FOLDER_ANIM_MS), targetScale = 0.9f)
                            },
                        ) {
                            val open = openFolder ?: lastFolder ?: return@AnimatedVisibility
                            val folderItem = items.firstOrNull { it.id == open.folderId }
                            val folder = folderItem?.content as? ItemContent.Folder ?: return@AnimatedVisibility
                            FolderPanel(
                                item = folderItem,
                                folder = folder,
                                anchor = open.anchor,
                                hidden = open.hiddenByDrag,
                                onClose = { openFolder = null },
                                onEdit = { editingFolder = open.folderId },
                                onDragOut = { openFolder = openFolder?.copy(hiddenByDrag = true) },
                                onLaunch = { app ->
                                    container.appActions.launch(app, null)
                                    openFolder = null
                                },
                                onRemoveEntry = homeViewModel::remove,
                            )
                        }
                        AnimatedVisibility(
                            visible = drawerState != DrawerState.CLOSED,
                            enter = slideInVertically { it } + fadeIn(),
                            // A drawer hidden by a drag-out vanishes at once, so it never catches taps.
                            exit = if (drawerHiddenByDrag) ExitTransition.None else slideOutVertically { it } + fadeOut(),
                        ) {
                            DrawerScreen(
                                viewModel = drawerViewModel,
                                onClose = closeDrawer,
                                onDragOut = {
                                    drawerHiddenByDrag = true
                                    drawerState = DrawerState.DRAGGING_OUT
                                },
                                onAddToHome = { key ->
                                    homeViewModel.addToHome(key, dragController.currentPage)
                                    closeDrawer()
                                    Toast.makeText(this@HomeActivity, R.string.added_to_home, Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.graphicsLayer {
                                    alpha = if (drawerHiddenByDrag) 0f else 1f
                                },
                            )
                        }
                        // Above the folder panel, so they show while dragging an app out of a folder.
                        RemoveTarget(Modifier.align(Alignment.TopCenter))
                        DragOverlay()
                    }
                    editingFolder?.let { id ->
                        val folder = items.firstOrNull { it.id == id }?.content as? ItemContent.Folder
                        if (folder != null) {
                            FolderEditDialog(
                                folder = folder,
                                labels = labels,
                                onDismiss = { editingFolder = null },
                                onSave = { name, swipe, cover ->
                                    homeViewModel.updateFolder(id, name, swipe, cover)
                                    editingFolder = null
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

enum class DrawerState { CLOSED, OPEN, DRAGGING_OUT }

private const val FOLDER_ANIM_MS = 150

/** The open folder: which one, the icon it opened from, and whether a drag-out has hidden it. */
data class OpenFolder(val folderId: Long, val anchor: Rect, val hiddenByDrag: Boolean = false)

private val DrawerStateSaver = Saver<DrawerState, String>(
    save = { (if (it == DrawerState.DRAGGING_OUT) DrawerState.CLOSED else it).name },
    restore = { DrawerState.valueOf(it) },
)

@Composable
private fun LauncherTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
