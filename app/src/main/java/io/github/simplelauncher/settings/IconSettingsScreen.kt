package io.github.simplelauncher.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.R
import io.github.simplelauncher.icons.IconPackInfo
import io.github.simplelauncher.icons.shapePath

/** The Icons section: pack ("System icons" or an installed pack), adaptive-icon shape, and size. */
@Composable
fun IconSettingsScreen(icons: IconSettings, packs: List<IconPackInfo>?, onChange: (change: (IconSettings) -> IconSettings) -> Unit, onBack: () -> Unit) {
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    val systemIcons = stringResource(R.string.settings_icon_pack_system)
    val packName = icons.pack?.let { p -> packs?.firstOrNull { it.packageName == p }?.label ?: p } ?: systemIcons

    SettingsScaffold(stringResource(R.string.settings_icons), onBack) {
        item { SettingRow(stringResource(R.string.settings_icon_pack), packName, onClick = { dialog = DIALOG_PACK }) }
        item {
            SettingRow(
                stringResource(R.string.settings_icon_shape),
                stringResource(R.string.settings_summary_join, stringResource(shapeName(icons.shape)), stringResource(R.string.settings_icon_shape_summary)),
                onClick = { dialog = DIALOG_SHAPE },
            )
        }
        item {
            SliderRow(
                title = stringResource(R.string.settings_icon_size),
                value = icons.sizePercent,
                range = IconSettings.MIN_SIZE..IconSettings.MAX_SIZE,
                step = 5,
                format = R.string.settings_percent,
                onChange = { v -> onChange { it.copy(sizePercent = v) } },
            )
        }
    }

    when (dialog) {
        DIALOG_PACK -> ChoiceDialog(
            title = stringResource(R.string.settings_icon_pack),
            options = listOf<Pair<String?, String>>(null to systemIcons) + packs.orEmpty().map { it.packageName to it.label },
            selected = icons.pack,
            onPick = {
                dialog = null
                if (it != icons.pack) onChange { old -> old.copy(pack = it) }
            },
            onDismiss = { dialog = null },
        )
        DIALOG_SHAPE -> ChoiceDialog(
            title = stringResource(R.string.settings_icon_shape),
            options = IconShape.entries.map { it to stringResource(shapeName(it)) },
            selected = icons.shape,
            onPick = {
                dialog = null
                if (it != icons.shape) onChange { old -> old.copy(shape = it) }
            },
            onDismiss = { dialog = null },
            icon = { ShapePreview(it) },
        )
    }
}

@Composable
private fun ShapePreview(shape: IconShape) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(24.dp)) {
        // The device's own mask can't be drawn here: show it as a rounded square.
        val path = shapePath(if (shape == IconShape.SYSTEM) IconShape.ROUNDED_SQUARE else shape, size.minDimension.toInt())
        path?.let { drawPath(it.asComposePath(), color) }
    }
}

fun shapeName(shape: IconShape): Int = when (shape) {
    IconShape.SYSTEM -> R.string.shape_system
    IconShape.CIRCLE -> R.string.shape_circle
    IconShape.SQUIRCLE -> R.string.shape_squircle
    IconShape.ROUNDED_SQUARE -> R.string.shape_rounded_square
    IconShape.SQUARE -> R.string.shape_square
    IconShape.TEARDROP -> R.string.shape_teardrop
}

private const val DIALOG_PACK = "pack"
private const val DIALOG_SHAPE = "shape"
