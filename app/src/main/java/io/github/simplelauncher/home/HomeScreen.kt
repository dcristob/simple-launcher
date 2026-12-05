package io.github.simplelauncher.home

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.R

/** Minimum upward fling velocity (px/s) that opens the drawer even on a short swipe. */
private const val FLING_VELOCITY = 1000f

/**
 * The home screen. In milestone 1 it is empty apart from a hint; the grid arrives in milestone 2.
 * A swipe up past 1/6 of the screen height, or an upward fling, opens the drawer.
 */
@Composable
fun HomeScreen(onOpenDrawer: () -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val threshold = with(LocalDensity.current) { maxHeight.toPx() } / 6f
        var dragged by remember { mutableFloatStateOf(0f) }
        Box(
            Modifier
                .fillMaxSize()
                .draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { delta -> dragged += delta },
                    onDragStarted = { dragged = 0f },
                    onDragStopped = { velocity ->
                        if (dragged < -threshold || velocity < -FLING_VELOCITY) onOpenDrawer()
                        dragged = 0f
                    },
                ),
        ) {
            Text(
                text = stringResource(R.string.home_swipe_hint),
                color = Color.White.copy(alpha = 0.8f),
                style = MaterialTheme.typography.labelLarge.copy(
                    shadow = Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 6f),
                ),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp),
            )
        }
    }
}
