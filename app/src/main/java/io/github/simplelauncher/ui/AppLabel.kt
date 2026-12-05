package io.github.simplelauncher.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import io.github.simplelauncher.settings.Appearance
import io.github.simplelauncher.settings.LabelArea

/** The icon and label settings in effect, provided by the activities from AppContainer.appearance. */
val LocalAppearance = staticCompositionLocalOf { Appearance() }

/** An app or folder label styled for [area]; nothing at all when that area's labels are off. */
@Composable
fun AppLabel(text: String, area: LabelArea, modifier: Modifier = Modifier, textAlign: TextAlign = TextAlign.Center) {
    val style = LocalAppearance.current.label(area)
    if (!style.show) return
    val color = style.color?.let { Color(it) } ?: defaultLabelColor(area)
    Text(
        text = text,
        color = color,
        style = MaterialTheme.typography.bodySmall.copy(
            fontSize = style.sizeSp.sp,
            lineHeight = (style.sizeSp * 4 / 3f).sp,
            shadow = if (style.shadow) Shadow(Color.Black.copy(alpha = 0.7f), blurRadius = 6f) else null,
        ),
        maxLines = style.maxLines,
        overflow = TextOverflow.Ellipsis,
        textAlign = textAlign,
        modifier = modifier,
    )
}

/** Over the wallpaper labels are white; on the drawer and folder panels they follow the theme. */
@Composable
private fun defaultLabelColor(area: LabelArea): Color = when (area) {
    LabelArea.HOME, LabelArea.DOCK -> Color.White
    LabelArea.DRAWER, LabelArea.FOLDER -> MaterialTheme.colorScheme.onSurface
}

/** [base] scaled by the icon size setting. */
@Composable
fun iconSize(base: Dp): Dp = base * LocalAppearance.current.icons.sizePercent / 100f

/** The height [area]'s labels take (0 when they are off), for rows that grow with their labels. */
@Composable
fun labelHeight(area: LabelArea): Dp {
    val style = LocalAppearance.current.label(area)
    if (!style.show) return Dp(0f)
    return with(LocalDensity.current) { (style.sizeSp * 4 / 3f * style.maxLines).sp.toDp() }
}
