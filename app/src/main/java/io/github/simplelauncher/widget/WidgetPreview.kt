package io.github.simplelauncher.widget

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.os.Build
import android.widget.RemoteViews
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import io.github.simplelauncher.layout.Span
import io.github.simplelauncher.ui.appContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private sealed interface PreviewSource {
    data object Loading : PreviewSource
    data class Layout(val info: AppWidgetProviderInfo, val layoutId: Int) : PreviewSource
    data class Picture(val image: ImageBitmap?) : PreviewSource
}

/**
 * A widget's preview: its preview layout (Android 12+, rendered as Launcher3 does, scaled down to
 * fit), else its preview image, else its icon.
 */
@Composable
fun WidgetPreview(spec: WidgetSpec, span: Span, cell: CellSize, modifier: Modifier) {
    val widgets = appContainer().widgets
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val source by produceState<PreviewSource>(PreviewSource.Loading, spec.provider) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val info = widgets.providerInfo(spec.provider) ?: return@runCatching PreviewSource.Picture(null)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.previewLayout != 0) return@runCatching PreviewSource.Layout(info, info.previewLayout)
                val dpi = (density * 160).toInt()
                val drawable = info.loadPreviewImage(context, dpi) ?: info.loadIcon(context, dpi)
                PreviewSource.Picture(drawable?.toBitmap()?.asImageBitmap())
            }.getOrDefault(PreviewSource.Picture(null))
        }
    }
    when (val s = source) {
        PreviewSource.Loading -> Box(modifier)
        is PreviewSource.Picture -> Box(modifier, contentAlignment = Alignment.Center) {
            s.image?.let { Image(it, contentDescription = null, contentScale = ContentScale.Fit) }
        }
        is PreviewSource.Layout -> BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
            val w = (span.x * cell.widthDp).dp
            val h = (span.y * cell.heightDp).dp
            val scale = minOf(1f, maxWidth / w, maxHeight / h)
            AndroidView(
                factory = { ctx ->
                    AppWidgetHostView(ctx).apply {
                        setAppWidget(AppWidgetManager.INVALID_APPWIDGET_ID, s.info)
                        runCatching { updateAppWidget(RemoteViews(s.info.provider.packageName, s.layoutId)) }
                    }
                },
                modifier = Modifier.requiredSize(w, h).graphicsLayer { scaleX = scale; scaleY = scale },
            )
        }
    }
}
