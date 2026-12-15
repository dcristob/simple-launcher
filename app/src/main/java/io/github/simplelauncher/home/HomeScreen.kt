package io.github.simplelauncher.home

import androidx.compose.foundation.layout.Box
import io.github.simplelauncher.ui.safeTop
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import io.github.simplelauncher.widget.LocalWidgetBounds
import io.github.simplelauncher.widget.WidgetBounds
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.simplelauncher.R
import io.github.simplelauncher.settings.SearchBarPosition
import androidx.compose.ui.platform.testTag
import io.github.simplelauncher.drag.LocalDragController
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.layout.HomeItem
import io.github.simplelauncher.layout.LayoutConfig
import io.github.simplelauncher.ui.LocalAppearance
import io.github.simplelauncher.gestures.HomeTouch
import io.github.simplelauncher.ui.appContainer
import io.github.simplelauncher.ui.homeGestures
import kotlinx.coroutines.delay

const val DOCK_TAG = "dock"
private const val EDGE_POLL_MS = 100L
private val EDGE_ZONE = 32.dp
private const val KEEP_PAGES_COMPOSED = 16

/**
 * The home screen: swipeable pages of icons, page dots and the dock. While dragging, an extra empty
 * page on the right accepts drops onto a new page. Global gestures (swipes, double tap, pinch…) and a
 * long press on empty space go to [onHomeTouch] while [gesturesEnabled].
 */
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    pagerState: PagerState,
    onHomeTouch: (HomeTouch) -> Unit,
    modifier: Modifier = Modifier,
    onOpenFolder: (HomeItem, Rect) -> Unit = { _, _ -> },
    onEditFolder: (HomeItem) -> Unit = {},
    config: LayoutConfig,
    gesturesEnabled: Boolean = true,
    onWidgetSetUp: (HomeItem) -> Unit = {},
    onWidgetLongPress: (HomeItem) -> Unit = {},
    widgetTouchEnabled: Boolean = true,
    widgetFrame: io.github.simplelauncher.widget.WidgetFrameState? = null,
    searchBar: SearchBarPosition = SearchBarPosition.OFF,
    micAvailable: Boolean = false,
    onSearchTap: () -> Unit = {},
    onSearchMic: () -> Unit = {},
    onSearchLongPress: (Offset) -> Unit = {},
) {
    val drag = LocalDragController.current
    val items by viewModel.items.collectAsStateWithLifecycle()
    val apps by appContainer().appRepository.apps.collectAsStateWithLifecycle()
    val labels = remember(apps) { apps.associateBy { it.key } }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { drag.currentPage = it }
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val screenWidth = with(density) { maxWidth.toPx() }
        val edgePx = with(density) { EDGE_ZONE.toPx() }

        // Flip pages while an icon is held at a screen edge.
        LaunchedEffect(drag.isDragging) {
            // When a drag ends mid-flip the flip is cancelled: settle on the nearest page.
            if (!drag.isDragging && pagerState.currentPageOffsetFraction != 0f) {
                pagerState.animateScrollToPage(pagerState.currentPage)
            }
            while (drag.isDragging) {
                delay(EDGE_POLL_MS)
                val dir = drag.edgeHover(screenWidth, edgePx)
                val target = (pagerState.currentPage + dir).coerceIn(0, pagerState.pageCount - 1)
                if (dir != 0 && target != pagerState.currentPage) pagerState.animateScrollToPage(target)
            }
        }

        // Global gestures never start on a widget: the widget gets the touch.
        val widgetBounds = remember { WidgetBounds() }
        val columnOrigin = remember { arrayOf(Offset.Zero) }
        CompositionLocalProvider(LocalWidgetBounds provides widgetBounds) {
        Column(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { columnOrigin[0] = it.positionInWindow() }
                .homeGestures(
                    enabled = gesturesEnabled && !drag.isDragging,
                    onTouch = onHomeTouch,
                    blocked = { local -> widgetBounds.contains(local + columnOrigin[0]) },
                )
                .windowInsetsPadding(WindowInsets.safeTop)
                .navigationBarsPadding(),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                key = { it },
                // Keep every page composed: the page an icon was picked up from must stay alive while
                // the pager flips, or its gesture (and the drag) would be cancelled.
                beyondViewportPageCount = KEEP_PAGES_COMPOSED,
            ) { page ->
                HomeGrid(
                    page = page,
                    items = items.filter { it.container == Container.DESKTOP && it.page == page },
                    labels = labels,
                    config = config,
                    onRemove = viewModel::remove,
                    onOpenFolder = onOpenFolder,
                    onEditFolder = onEditFolder,
                    modifier = Modifier.padding(horizontal = 8.dp),
                    onWidgetSetUp = onWidgetSetUp,
                    onWidgetLongPress = onWidgetLongPress,
                    widgetTouchEnabled = widgetTouchEnabled,
                    resize = widgetFrame,
                )
            }
            PageIndicator(pageCount = pagerState.pageCount, current = pagerState.currentPage)
            HomeBottom(
                position = searchBar,
                searchBar = {
                    SearchBar(
                        micAvailable = micAvailable,
                        onTap = onSearchTap,
                        onMic = onSearchMic,
                        onLongPress = onSearchLongPress,
                        enabled = !drag.isDragging,
                    )
                },
                dock = {
                    Dock(
                        items = items.filter { it.container == Container.DOCK },
                        labels = labels,
                        style = LocalAppearance.current.dock,
                        onRemove = viewModel::remove,
                        onOpenFolder = onOpenFolder,
                        onEditFolder = onEditFolder,
                        modifier = Modifier.testTag(DOCK_TAG),
                    )
                },
            )
        }
        }

        if (items.isEmpty() && !drag.isDragging) {
            Text(
                text = stringResource(R.string.home_swipe_hint),
                color = Color.White.copy(alpha = 0.8f),
                style = MaterialTheme.typography.labelLarge.copy(
                    shadow = Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 6f),
                ),
                modifier = Modifier
                    .align(Alignment.Center),
            )
        }

    }
}

/** The dock and, when on, the search bar above or below it. [SearchBarPosition.OFF] composes only the dock. */
@Composable
fun HomeBottom(
    position: SearchBarPosition,
    searchBar: @Composable () -> Unit,
    dock: @Composable () -> Unit,
) {
    if (position == SearchBarPosition.ABOVE_DOCK) searchBar()
    dock()
    if (position == SearchBarPosition.BELOW_DOCK) searchBar()
}
