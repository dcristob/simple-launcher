package io.github.simplelauncher.home

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.content.ActivityNotFoundException
import io.github.simplelauncher.settings.SearchBarPosition
import android.widget.Toast
import io.github.simplelauncher.launch.openWallpaperPicker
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.saveable.Saver
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.simplelauncher.R
import io.github.simplelauncher.edit.FolderIconActivity
import io.github.simplelauncher.ui.LocalAppearance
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
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.apps.isShortcut
import io.github.simplelauncher.gestures.Gesture
import io.github.simplelauncher.gestures.HomeTouch
import io.github.simplelauncher.gestures.LauncherAction
import io.github.simplelauncher.settings.SettingsActivity
import io.github.simplelauncher.system.AccessibilityHelpDialog
import io.github.simplelauncher.ui.LauncherTheme
import io.github.simplelauncher.ui.applyStatusBar
import io.github.simplelauncher.ui.darkTheme
import io.github.simplelauncher.ui.statusBarIcons
import io.github.simplelauncher.ui.LocalActionRunner
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import io.github.simplelauncher.ui.appContainer
import io.github.simplelauncher.drag.DragController
import io.github.simplelauncher.drag.DropResult
import io.github.simplelauncher.drag.LocalDragController
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.drawer.DrawerScreen
import io.github.simplelauncher.drawer.DrawerViewModel
import androidx.lifecycle.lifecycleScope
import io.github.simplelauncher.LauncherApplication
import io.github.simplelauncher.widget.LocalWidgetViews
import io.github.simplelauncher.widget.WidgetJanitor
import io.github.simplelauncher.widget.WidgetViewCache
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import io.github.simplelauncher.layout.GridLogic
import io.github.simplelauncher.layout.HomeItem
import kotlinx.coroutines.flow.first
import io.github.simplelauncher.layout.DropPlan
import io.github.simplelauncher.layout.Span
import io.github.simplelauncher.layout.span
import io.github.simplelauncher.widget.AddStep
import io.github.simplelauncher.widget.AddTarget
import io.github.simplelauncher.widget.PickerWidget
import io.github.simplelauncher.widget.WidgetCatalog
import io.github.simplelauncher.widget.WidgetGroup
import io.github.simplelauncher.widget.WidgetPicker
import io.github.simplelauncher.widget.WidgetSpec
import io.github.simplelauncher.widget.WidgetFrameState
import io.github.simplelauncher.ui.LocalHomePresses
import androidx.compose.runtime.mutableIntStateOf
import io.github.simplelauncher.widget.CellSize
import androidx.compose.runtime.produceState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

class HomeActivity : ComponentActivity() {

    private val drawerViewModel: DrawerViewModel by viewModels { DrawerViewModel.Factory }
    private val homeViewModel: HomeViewModel by viewModels { HomeViewModel.Factory }

    private val container get() = (application as LauncherApplication).container

    /** Whether a speech recogniser exists; looked up on every resume, as one can be installed or removed. */
    private var micAvailable by mutableStateOf(false)

    override fun onResume() {
        super.onResume()
        micAvailable = packageManager.resolveActivity(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH), 0) != null
    }

    override fun onStart() {
        super.onStart()
        // Widgets update only while their host listens: from start to stop, as Launcher3 does.
        runCatching { container.widgetHost.startListening() }
    }

    override fun onStop() {
        super.onStop()
        runCatching { container.widgetHost.stopListening() }
    }

    /** The host ID of the widget being added, which the janitor must not free. */
    private fun pendingWidgetId(): Int? = homeViewModel.pendingWidgetId.value

    /** The system's "allow this app to create widgets?" dialog. */
    private val bindWidget = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        runWidgetStep(homeViewModel.onBindResult(result.resultCode == RESULT_OK))
    }

    /** Starts adding [spec] at [target]: bind, maybe configure, then place. */
    private fun addWidget(spec: WidgetSpec, span: Span, target: AddTarget) {
        val step = runCatching { homeViewModel.startWidget(spec, span, target) }.getOrElse {
            Toast.makeText(this, R.string.widget_add_failed, Toast.LENGTH_SHORT).show()
            return
        }
        runWidgetStep(step)
    }

    private fun runWidgetStep(step: AddStep) {
        when (step) {
            is AddStep.LaunchBind -> runCatching { bindWidget.launch(container.widgets.bindIntent(step.appWidgetId, step.provider)) }
                .onFailure { runWidgetStep(homeViewModel.onBindResult(false)) }
            is AddStep.LaunchConfigure ->
                if (!container.widgets.startConfigure(this, step.appWidgetId, REQUEST_CONFIGURE_WIDGET)) {
                    runWidgetStep(homeViewModel.onConfigureResult(false))
                }
            is AddStep.Place -> lifecycleScope.launch {
                if (!homeViewModel.place(step.pending)) {
                    val message = if (step.pending.target is AddTarget.Existing) R.string.widget_add_failed else R.string.drop_no_room
                    Toast.makeText(this@HomeActivity, message, Toast.LENGTH_SHORT).show()
                }
            }
            AddStep.Done -> Unit
        }
    }

    /** The widget configuration screen's result (started by the widget host, so not an ActivityResult API). */
    @Deprecated("Only for the widget configuration request")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQUEST_CONFIGURE_WIDGET) {
            val id = data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)?.takeIf { it != -1 }
            runWidgetStep(homeViewModel.onConfigureResult(resultCode == RESULT_OK, id))
        } else {
            super.onActivityResult(requestCode, resultCode, data)
        }
    }

    /** "Tap to set up": bind (and configure) a placeholder again, keeping its place and size. */
    private fun setUpWidget(item: HomeItem) {
        val widget = item.content as? ItemContent.Widget ?: return
        lifecycleScope.launch {
            val spec = withContext(Dispatchers.IO) {
                container.widgets.providerInfo(widget.provider)?.let { container.widgets.toSpec(it, widget.provider.userSerial) }
            }
            if (spec == null) {
                Toast.makeText(this@HomeActivity, R.string.widget_add_failed, Toast.LENGTH_SHORT).show()
            } else {
                addWidget(spec, item.span, AddTarget.Existing(item.id))
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Frees widget IDs that nothing uses any more, whenever the stored layout's IDs change.
        val janitor = WidgetJanitor(
            hostIds = container.widgets::hostIds,
            binder = container.widgets,
            pendingId = ::pendingWidgetId,
            layoutIds = container.layoutRepository::currentWidgetIds,
        )
        lifecycleScope.launch {
            container.layoutRepository.widgetIds.collect { runCatching { janitor.sweep() } }
        }
        setContent {
            val themeSettings by container.appearance.collectAsStateWithLifecycle()
            LauncherTheme(themeSettings.general, systemBars = false) {
                // Nothing until the settings are read, so the first frame never shows the default grid.
                val settingsLoaded by container.settingsLoaded.collectAsStateWithLifecycle()
                SettingsGate(settingsLoaded) {
                    val dragController = remember { DragController() }
                    val widgetViews = remember { WidgetViewCache(this@HomeActivity, container.widgetHost) }
                    DisposableEffect(widgetViews) { onDispose { widgetViews.clear() } }

                    // DRAGGING_OUT is never restored: a drag can't survive recreation.
                    var drawerState by rememberSaveable(stateSaver = DrawerStateSaver) { mutableStateOf(DrawerState.CLOSED) }
                    val drawerOpen = drawerState == DrawerState.OPEN
                    val container = appContainer()
                    val appearance by container.appearance.collectAsStateWithLifecycle()
                    val homeLayout = appearance.layout
                    val items by homeViewModel.items.collectAsStateWithLifecycle()
                    val apps by container.appRepository.apps.collectAsStateWithLifecycle()
                    val labels = remember(apps) { apps.associateBy { it.key } }
                    // The open folder (not saved: rotation closes it), and the folder being edited.
                    var openFolder by remember { mutableStateOf<OpenFolder?>(null) }
                    var editingFolder by rememberSaveable { mutableStateOf<Long?>(null) }
                    // The empty-space long-press menu (where it was pressed), and the accessibility explanation.
                    var homeMenu by remember { mutableStateOf<Offset?>(null) }
                    // The widget picker; hidden (still composed) while a widget dragged out of it is held.
                    var pickerOpen by rememberSaveable { mutableStateOf(false) }
                    // The widget whose resize frame is showing, and how many resizes were rejected (snaps it back).
                    var resizingWidget by remember { mutableStateOf<Long?>(null) }
                    var resizeRejections by remember { mutableIntStateOf(0) }
                    var homePresses by remember { mutableIntStateOf(0) }
                    var pickerHiddenByDrag by remember { mutableStateOf(false) }
                    var pickerDragged by remember { mutableStateOf<PickerWidget?>(null) }
                    val cellSize by container.cellSize.collectAsStateWithLifecycle()
                    val pickerGroups by produceState<List<WidgetGroup>?>(null, pickerOpen, cellSize) {
                        val cell = cellSize
                        if (!pickerOpen || cell == null) {
                            value = null
                            return@produceState
                        }
                        val appList = container.appRepository.apps.value
                        value = withContext(Dispatchers.IO) {
                            runCatching {
                                WidgetCatalog.groups(
                                    specs = container.widgets.specs(),
                                    appLabel = { pkg, user -> appList.firstOrNull { it.key.packageName == pkg && it.key.userSerial == user && !it.key.isShortcut }?.label },
                                    cell = cell,
                                    columns = homeLayout.columns,
                                    rows = homeLayout.rows,
                                )
                            }.getOrDefault(emptyList())
                        }
                    }
                    SideEffect {
                        homeViewModel.onPickerDrop = { target ->
                            val w = pickerDragged
                            val span = w?.spans?.default
                            when {
                                w == null || span == null -> Unit
                                GridLogic.planDrop(items, null, target, homeLayout, span = span) == DropPlan.Reject ->
                                    Toast.makeText(this@HomeActivity, R.string.drop_no_room, Toast.LENGTH_SHORT).show()
                                else -> addWidget(w.spec, span, AddTarget.Drop(target))
                            }
                        }
                    }
                    var showAccessibilityHelp by rememberSaveable { mutableStateOf(false) }
                    var drawerFocusSearch by remember { mutableStateOf(false) }
                    val bindings by container.gestureBindings.collectAsStateWithLifecycle()
                    val haptics = LocalHapticFeedback.current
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
                    val currentDefaultPage by rememberUpdatedState(appearance.general.defaultPage)
                    // A cold start opens on the default page (Nova), once the stored page count is known.
                    if (savedInstanceState == null) {
                        LaunchedEffect(Unit) {
                            val pages = container.layoutRepository.pageCount.first()
                            pagerState.scrollToPage(defaultPage(appearance.general.defaultPage, pages))
                        }
                    }
                    LaunchedEffect(pagerState) { snapshotFlow { pagerState.currentPage }.collect { resizingWidget = null } }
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
                    val openDrawer = { focusSearch: Boolean ->
                        drawerHiddenByDrag = false
                        drawerFocusSearch = focusSearch
                        drawerState = DrawerState.OPEN
                    }
                    val searchSettings by container.search.collectAsStateWithLifecycle()
                    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                        val text = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
                        if (result.resultCode == RESULT_OK && !text.isNullOrBlank()) {
                            drawerViewModel.onQueryChange(text)
                            openDrawer(true)
                        }
                    }
                    val dispatcher = remember {
                        ActionDispatcher(
                            container.systemActions,
                            object : HomeUi {
                                override fun openDrawer(focusSearch: Boolean) = openDrawer(focusSearch)
                                override fun goToDefaultPage() {
                                    scope.launch { pagerState.animateScrollToPage(defaultPage(currentDefaultPage, pagerState.pageCount)) }
                                }
                                override fun openSettings() {
                                    startActivity(Intent(this@HomeActivity, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }
                                override fun launchApp(app: AppKey) = container.appActions.launch(app, null)
                                override fun showAccessibilityHelp() {
                                    showAccessibilityHelp = true
                                }
                            },
                        )
                    }
                    val onHomeTouch = { touch: HomeTouch ->
                        when (touch) {
                            is HomeTouch.Fired -> dispatcher.run(bindings[touch.gesture])
                            is HomeTouch.LongPress -> {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                homeMenu = touch.at
                            }
                        }
                    }
                    // A folder being edited counts only while it exists (it may vanish under the dialog).
                    val editing = editingFolder?.let { id -> items.any { it.id == id && it.content is ItemContent.Folder } } == true
                    val dialogOpen = editing || showAccessibilityHelp || homeMenu != null
                    val closeDrawer = {
                        drawerState = DrawerState.CLOSED
                        drawerViewModel.clearQuery()
                    }
                    // A drag out of the drawer keeps the drawer composed (invisible) until the drag ends.
                    LaunchedEffect(dragController.isDragging) {
                        if (!dragController.isDragging && drawerState == DrawerState.DRAGGING_OUT) closeDrawer()
                        // Likewise a folder that an app was dragged out of.
                        if (!dragController.isDragging && openFolder?.hiddenByDrag == true) openFolder = null
                        if (dragController.isDragging) resizingWidget = null
                        // And the widget picker a widget was dragged out of.
                        if (!dragController.isDragging && pickerHiddenByDrag) {
                            pickerOpen = false
                            pickerHiddenByDrag = false
                            pickerDragged = null
                        }
                    }

                    // Home: close the drawer, or (only when already on home) go back to the first page.
                    // Read state through rememberUpdatedState: the listener outlives this composition.
                    val currentDialogOpen by rememberUpdatedState(dialogOpen)
                    val currentHomeAction by rememberUpdatedState(bindings[Gesture.HOME_PRESSED])
                    val currentDrawerOpen by rememberUpdatedState(drawerOpen)
                    val currentFolderOpen by rememberUpdatedState(openFolder != null)
                    val currentPickerOpen by rememberUpdatedState(pickerOpen)
                    val currentFrameOpen by rememberUpdatedState(resizingWidget != null)
                    val currentCloseDrawer by rememberUpdatedState(closeDrawer)
                    DisposableEffect(Unit) {
                        val listener = Consumer<Intent> { intent ->
                            if (!intent.hasCategory(Intent.CATEGORY_HOME)) return@Consumer
                            val alreadyHome = isAlreadyHome(hasWindowFocus(), intent.flags)
                            dragController.cancel()
                            homePresses++
                            val action = homeIntentAction(
                                currentDialogOpen,
                                currentDrawerOpen,
                                currentFolderOpen,
                                alreadyHome,
                                pickerOpen = currentPickerOpen,
                                widgetFrameOpen = currentFrameOpen,
                            )
                            when (action) {
                                HomeAction.CLOSE_DIALOG -> {
                                    editingFolder = null
                                    showAccessibilityHelp = false
                                    homeMenu = null
                                }
                                HomeAction.CLOSE_PICKER -> pickerOpen = false
                                HomeAction.CLOSE_WIDGET_FRAME -> resizingWidget = null
                                HomeAction.CLOSE_DRAWER -> currentCloseDrawer()
                                HomeAction.CLOSE_FOLDER -> openFolder = null
                                HomeAction.HOME_GESTURE -> dispatcher.run(currentHomeAction)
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
                    BackHandler(enabled = resizingWidget != null) { resizingWidget = null }
                    BackHandler(enabled = pickerOpen) { pickerOpen = false }
                    BackHandler(enabled = homeMenu != null) { homeMenu = null }

                    // Bar icons: by default light over the wallpaper and following the theme over the drawer.
                    val general = appearance.general
                    val dark = darkTheme(general.theme, isSystemInDarkTheme())
                    LaunchedEffect(drawerOpen, dark, general.statusIcons) {
                        val lightBars = statusBarIcons(general.statusIcons, drawerOpen, dark)
                        WindowCompat.getInsetsController(window, window.decorView).apply {
                            isAppearanceLightStatusBars = lightBars
                            isAppearanceLightNavigationBars = lightBars
                        }
                    }
                    LaunchedEffect(general.statusBar) { applyStatusBar(window, general.statusBar) }
                    LaunchedEffect(general.rotateHome) { requestedOrientation = homeOrientation(general.rotateHome) }
                    // Locked layout: no drags anywhere, explained with a toast.
                    SideEffect {
                        dragController.locked = general.lockLayout
                        dragController.onLocked = {
                            Toast.makeText(this@HomeActivity, R.string.layout_locked, Toast.LENGTH_SHORT).show()
                        }
                    }

                    CompositionLocalProvider(
                        LocalDragController provides dragController,
                        LocalActionRunner provides dispatcher::run,
                        LocalWidgetViews provides widgetViews,
                        LocalHomePresses provides homePresses,
                        LocalAppearance provides appearance,
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            HomeScreen(
                                config = homeLayout,
                                viewModel = homeViewModel,
                                pagerState = pagerState,
                                onHomeTouch = onHomeTouch,
                                gesturesEnabled = drawerState == DrawerState.CLOSED && openFolder == null && !dialogOpen && !pickerOpen &&
                                    resizingWidget == null,
                                searchBar = searchSettings.bar,
                                micAvailable = micAvailable,
                                onSearchTap = { openDrawer(true) },
                                onSearchMic = {
                                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    try {
                                        speech.launch(intent)
                                    } catch (_: Exception) {
                                        Toast.makeText(this@HomeActivity, R.string.search_voice_missing, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onSearchLongPress = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    homeMenu = it
                                },
                                onWidgetSetUp = ::setUpWidget,
                                onWidgetLongPress = { if (!appearance.general.lockLayout) resizingWidget = it.id },
                                widgetFrame = resizingWidget?.let { id ->
                                    WidgetFrameState(
                                        id = id,
                                        rejections = resizeRejections,
                                        onResize = { wid, area ->
                                            homeViewModel.resizeWidget(wid, area) {
                                                resizeRejections++
                                                Toast.makeText(this@HomeActivity, R.string.drop_no_room, Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        onRemove = { wid ->
                                            resizingWidget = null
                                            homeViewModel.remove(wid)
                                        },
                                        onDismiss = { resizingWidget = null },
                                    )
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
                                    focusSearch = drawerFocusSearch,
                                    modifier = Modifier.graphicsLayer {
                                        alpha = if (drawerHiddenByDrag) 0f else 1f
                                    },
                                )
                            }
                            AnimatedVisibility(
                                visible = pickerOpen,
                                enter = slideInVertically { it } + fadeIn(),
                                exit = if (pickerHiddenByDrag) ExitTransition.None else slideOutVertically { it } + fadeOut(),
                            ) {
                                WidgetPicker(
                                    groups = pickerGroups,
                                    cell = cellSize ?: CellSize(80f, 115f),
                                    onClose = { pickerOpen = false },
                                    onAdd = { w ->
                                        pickerOpen = false
                                        addWidget(w.spec, w.spans.default, AddTarget.FirstFree(dragController.currentPage))
                                    },
                                    onDragOut = { w ->
                                        pickerDragged = w
                                        pickerHiddenByDrag = true
                                    },
                                    modifier = Modifier.graphicsLayer { alpha = if (pickerHiddenByDrag) 0f else 1f },
                                )
                            }
                            // Above the folder panel, so they show while dragging an app out of a folder.
                            homeMenu?.let { at ->
                                HomeMenu(
                                    at,
                                    onDismiss = { homeMenu = null },
                                    onWidgets = { pickerOpen = true },
                                    onWallpaper = {
                                        if (!openWallpaperPicker(this@HomeActivity)) {
                                            Toast.makeText(this@HomeActivity, R.string.wallpaper_unavailable, Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onSettings = { dispatcher.run(LauncherAction.OpenSettings) },
                                )
                            }
                            RemoveTarget(Modifier.align(Alignment.TopCenter))
                            DragOverlay()
                        }
                        if (showAccessibilityHelp) AccessibilityHelpDialog(onDismiss = { showAccessibilityHelp = false })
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
                                    onPickIconPack = { startActivity(FolderIconActivity.intent(this@HomeActivity, id, image = false)) },
                                    onPickIconImage = { startActivity(FolderIconActivity.intent(this@HomeActivity, id, image = true)) },
                                    onResetIcon = {
                                        container.appScope.launch {
                                            val replaced = container.layoutRepository.setFolderIcon(id, null) ?: return@launch
                                            withContext(Dispatchers.IO) { container.iconFiles.delete(replaced) }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

enum class DrawerState { CLOSED, OPEN, DRAGGING_OUT }

private const val FOLDER_ANIM_MS = 150

/** Request code of the widget configuration screen. */
private const val REQUEST_CONFIGURE_WIDGET = 11

/** The open folder: which one, the icon it opened from, and whether a drag-out has hidden it. */
data class OpenFolder(val folderId: Long, val anchor: Rect, val hiddenByDrag: Boolean = false)

private val DrawerStateSaver = Saver<DrawerState, String>(
    save = { (if (it == DrawerState.DRAGGING_OUT) DrawerState.CLOSED else it).name },
    restore = { DrawerState.valueOf(it) },
)
