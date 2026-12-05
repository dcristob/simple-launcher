package io.github.simplelauncher.widget

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.view.ViewGroup
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.drawToBitmap
import io.github.simplelauncher.R
import io.github.simplelauncher.drag.DragSource
import io.github.simplelauncher.drag.DragSubject
import io.github.simplelauncher.drag.LocalDragController
import io.github.simplelauncher.layout.Cell
import io.github.simplelauncher.layout.HomeItem
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.layout.span
import io.github.simplelauncher.ui.appContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.floor

/**
 * Host views by widget ID for the activity's lifetime: recomposition and pager paging reuse them
 * instead of inflating the widget again.
 */
class WidgetViewCache(private val context: Context, private val host: AppWidgetHost) {
    private val views = HashMap<Int, AppWidgetHostView>()

    fun view(id: Int, info: AppWidgetProviderInfo): AppWidgetHostView {
        val view = views[id]?.takeIf { it.appWidgetInfo?.provider == info.provider }
            ?: host.createView(context, id, info).also { views[id] = it }
        (view.parent as? ViewGroup)?.removeView(view)
        return view
    }

    fun clear() = views.clear()
}

val LocalWidgetViews = staticCompositionLocalOf<WidgetViewCache?> { null }

/** Where widgets are on screen (window coordinates), so global gestures never start on one. */
class WidgetBounds {
    private val bounds = HashMap<Long, Rect>()

    fun set(id: Long, rect: Rect?) {
        if (rect == null) bounds.remove(id) else bounds[id] = rect
    }

    fun contains(window: Offset): Boolean = bounds.values.any { it.contains(window) }
}

val LocalWidgetBounds = staticCompositionLocalOf { WidgetBounds() }

private sealed interface Binding {
    data object Loading : Binding
    data class Bound(val info: AppWidgetProviderInfo) : Binding
    data object Unbound : Binding
}

/**
 * A widget on the home grid: the live widget when its ID is bound to its provider, else a "Tap to
 * set up" card. Long press → [onLongPress] (the resize frame); long press and move drags it.
 */
@Composable
fun WidgetCell(
    item: HomeItem,
    widget: ItemContent.Widget,
    cell: CellSize,
    onSetUp: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    touchEnabled: Boolean = true,
) {
    val container = appContainer()
    val drag = LocalDragController.current
    val bounds = LocalWidgetBounds.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val hostView = remember { arrayOfNulls<AppWidgetHostView>(1) }
    val binding by produceState<Binding>(Binding.Loading, widget) {
        suspend fun load() {
            val id = widget.appWidgetId
            val info = id?.let { withContext(Dispatchers.IO) { container.widgets.boundInfo(it) } }
            value = if (info != null && info.provider.packageName == widget.provider.packageName &&
                info.provider.className == widget.provider.className
            ) {
                Binding.Bound(info)
            } else {
                Binding.Unbound
            }
        }
        load()
        container.widgetHost.providerChanges.collect { load() }
    }
    androidx.compose.runtime.DisposableEffect(item.id) { onDispose { bounds.set(item.id, null) } }

    val startDrag = { at: Offset ->
        val origin = coords[0]?.takeIf { it.isAttached }?.positionInWindow() ?: at
        val grabPx = at - origin
        val cw = with(density) { cell.widthDp.dp.toPx() }
        val ch = with(density) { cell.heightDp.dp.toPx() }
        val grab = Cell(
            floor(grabPx.x / cw).toInt().coerceIn(0, item.spanX - 1),
            floor(grabPx.y / ch).toInt().coerceIn(0, item.spanY - 1),
        )
        val image: ImageBitmap? = hostView[0]?.let { v -> runCatching { v.drawToBitmap().asImageBitmap() }.getOrNull() }
        drag.start(DragSubject(widget, item.id, DragSource.HOME, item.span, grab), at, image, grabPx)
    }
    val touch = Modifier.widgetTouch(
        enabled = touchEnabled,
        onLongPress = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onLongPress()
        },
        onDragStart = startDrag,
        onDrag = drag::move,
        onDragEnd = drag::finish,
        onDragCancel = drag::cancel,
    )
    val beingDragged = drag.subject?.itemId == item.id

    Box(
        modifier
            .alpha(if (beingDragged) 0.3f else 1f)
            .onGloballyPositioned {
                coords[0] = it
                bounds.set(item.id, it.boundsInWindow())
            },
    ) {
        when (val b = binding) {
            Binding.Loading -> Unit
            is Binding.Bound -> {
                val cache = LocalWidgetViews.current ?: return@Box
                val id = widget.appWidgetId ?: return@Box
                AndroidView(
                    factory = { cache.view(id, b.info).also { hostView[0] = it } },
                    modifier = Modifier.fillMaxSize().then(touch),
                    update = { hostView[0] = it },
                )
                LaunchedEffect(id, item.spanX, item.spanY, cell) { hostView[0]?.reportSize(item.span, cell) }
            }
            Binding.Unbound -> SetUpCard(widget.provider, Modifier.fillMaxSize().then(touch).clickable(onClick = onSetUp))
        }
    }
}

/** The "Tap to set up" card: the provider's icon and name. */
@Composable
private fun SetUpCard(provider: WidgetProvider, modifier: Modifier) {
    val container = appContainer()
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val info by produceState<Pair<ImageBitmap?, String?>>(null to null, provider) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val i = container.widgets.providerInfo(provider)
                val icon = i?.loadIcon(context, (density * 160).toInt())?.toBitmap()?.asImageBitmap()
                icon to i?.loadLabel(context.packageManager)
            }.getOrDefault(null to null)
        }
    }
    Column(
        modifier
            .padding(4.dp)
            .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        info.first?.let { Image(it, contentDescription = null, modifier = Modifier.size(32.dp)) }
        info.second?.let {
            Text(it, color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            stringResource(R.string.widget_tap_to_set_up),
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
        )
    }
}
