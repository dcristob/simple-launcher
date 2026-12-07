package io.github.simplelauncher.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.R
import io.github.simplelauncher.ui.LayoutEditItem

const val HOME_MENU_CARD = "homeMenuCard"

private val GAP = 16.dp
private val EDGE_MARGIN = 8.dp
private val CORNER = 24.dp
private val POINTER_WIDTH = 16.dp
private val POINTER_HEIGHT = 8.dp
private val BUTTON_WIDTH = 88.dp

/**
 * The long-press menu on empty home space: a card of large buttons (Widgets, Wallpaper, Settings)
 * centred just above the finger, with a pointer to the pressed spot; below it when there's no room
 * above. [at] is the press, in px, in the coordinates of the full-screen box this is drawn in.
 * A tap anywhere outside the card dismisses it. Widgets is left out while the layout is locked.
 */
@Composable
fun HomeMenu(at: Offset, onDismiss: () -> Unit, onWidgets: () -> Unit, onWallpaper: () -> Unit, onSettings: () -> Unit) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val safe = WindowInsets.safeDrawing
    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onDismiss() } }) {
        var size by remember { mutableStateOf<IntSize?>(null) }
        val placement = size?.let { s ->
            with(density) {
                val m = EDGE_MARGIN.roundToPx()
                val area = IntRect(
                    left = safe.getLeft(this, direction) + m,
                    top = safe.getTop(this) + m,
                    right = constraints.maxWidth - safe.getRight(this, direction) - m,
                    bottom = constraints.maxHeight - safe.getBottom(this) - m,
                )
                homeMenuPlacement(at, s, area, GAP.roundToPx(), (CORNER + POINTER_WIDTH / 2).roundToPx())
            }
        }
        val appear = remember { Animatable(0f) }
        LaunchedEffect(placement != null) { if (placement != null) appear.animateTo(1f, tween(150)) }
        // IntrinsicSize.Max: as wide as the card, not the screen (the full-width pointer strip would stretch it).
        Column(
            Modifier
                .width(IntrinsicSize.Max)
                .offset { placement?.topLeft ?: IntOffset.Zero }
                .onSizeChanged { size = it }
                .graphicsLayer {
                    val p = placement
                    val s = size
                    alpha = if (p == null) 0f else appear.value
                    val scale = 0.8f + 0.2f * appear.value
                    scaleX = scale
                    scaleY = scale
                    if (p != null && s != null && s.width > 0) {
                        transformOrigin = TransformOrigin(p.pointerX / s.width.toFloat(), if (p.above) 1f else 0f)
                    }
                }
                .testTag(HOME_MENU_CARD),
        ) {
            val above = placement?.above ?: true
            val pointerX = placement?.pointerX
            if (!above) Pointer(pointerX, up = true)
            Surface(
                shape = RoundedCornerShape(CORNER),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 6.dp,
                // A tap in the card's padding or between buttons must not reach the dismissing layer behind.
                modifier = Modifier.pointerInput(Unit) { detectTapGestures { } },
            ) {
                Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    LayoutEditItem {
                        MenuButton(painterResource(R.drawable.ic_widgets), stringResource(R.string.menu_widgets)) {
                            onDismiss()
                            onWidgets()
                        }
                    }
                    MenuButton(painterResource(R.drawable.ic_wallpaper), stringResource(R.string.menu_wallpaper)) {
                        onDismiss()
                        onWallpaper()
                    }
                    MenuButton(rememberVectorPainter(Icons.Outlined.Settings), stringResource(R.string.menu_settings)) {
                        onDismiss()
                        onSettings()
                    }
                }
            }
            if (above) Pointer(pointerX, up = false)
        }
    }
}

@Composable
private fun MenuButton(icon: Painter, label: String, onClick: () -> Unit) {
    Column(
        Modifier
            .width(BUTTON_WIDTH)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 1)
    }
}

/** The small triangle joining the card to the pressed spot, [x] px from the card's left (null: not placed yet). */
@Composable
private fun Pointer(x: Int?, up: Boolean) {
    val color = MaterialTheme.colorScheme.surfaceContainerHigh
    Box(Modifier.fillMaxWidth().height(POINTER_HEIGHT)) {
        if (x == null) return@Box
        Canvas(Modifier.fillMaxSize()) {
            val half = POINTER_WIDTH.toPx() / 2
            val tipY = if (up) 0f else size.height
            val baseY = if (up) size.height else 0f
            drawPath(
                Path().apply {
                    moveTo(x - half, baseY)
                    lineTo(x.toFloat(), tipY)
                    lineTo(x + half, baseY)
                    close()
                },
                color,
            )
        }
    }
}
