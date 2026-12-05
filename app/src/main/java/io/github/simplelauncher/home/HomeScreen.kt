package io.github.simplelauncher.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import io.github.simplelauncher.drag.LocalDragController
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.layout.HomeItem
import io.github.simplelauncher.layout.LayoutConfig
import io.github.simplelauncher.gestures.HomeTouch
import io.github.simplelauncher.ui.appContainer
import io.github.simplelauncher.ui.homeGestures
import kotlinx.coroutines.delay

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
    config: LayoutConfig = LayoutConfig(),
    gesturesEnabled: Boolean = true,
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

        Column(
            Modifier
                .fillMaxSize()
                .homeGestures(enabled = gesturesEnabled && !drag.isDragging, onTouch = onHomeTouch)
                .statusBarsPadding()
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
                )
            }
            PageIndicator(pageCount = pagerState.pageCount, current = pagerState.currentPage)
            Dock(
                items = items.filter { it.container == Container.DOCK },
                labels = labels,
                slots = config.dockSlots,
                onRemove = viewModel::remove,
                onOpenFolder = onOpenFolder,
                onEditFolder = onEditFolder,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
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
