package io.github.simplelauncher.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.R

/** The Labels section: one row per area, each opening that area's page (show, size, colour, shadow, lines). */
@Composable
fun LabelSettingsScreen(appearance: Appearance, onChange: (LabelArea, change: (LabelStyle) -> LabelStyle) -> Unit, onBack: () -> Unit) {
    var area by rememberSaveable { mutableStateOf<LabelArea?>(null) }
    val open = area
    if (open != null) {
        BackHandler { area = null }
        LabelAreaScreen(open, appearance.label(open), onChange = { onChange(open, it) }, onBack = { area = null })
        return
    }
    SettingsScaffold(stringResource(R.string.settings_labels), onBack) {
        LabelArea.entries.forEach { a ->
            item(key = a.name) {
                val style = appearance.label(a)
                SettingRow(
                    stringResource(areaName(a)),
                    if (style.show) stringResource(R.string.settings_label_shown, style.sizeSp) else stringResource(R.string.settings_label_hidden),
                    onClick = { area = a },
                )
            }
        }
    }
}

@Composable
private fun LabelAreaScreen(area: LabelArea, style: LabelStyle, onChange: (change: (LabelStyle) -> LabelStyle) -> Unit, onBack: () -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val on = style.show
    SettingsScaffold(stringResource(areaName(area)), onBack) {
        item { SwitchRow(stringResource(R.string.settings_label_show), style.show, { onChange { old -> old.copy(show = it) } }) }
        item {
            SliderRow(
                title = stringResource(R.string.settings_label_size),
                value = style.sizeSp,
                range = LabelStyle.MIN_SIZE..LabelStyle.MAX_SIZE,
                step = 1,
                format = R.string.settings_sp,
                onChange = { onChange { old -> old.copy(sizeSp = it) } },
                enabled = on,
            )
        }
        item {
            SettingRow(
                stringResource(R.string.settings_label_color),
                style.color?.let { "#%08X".format(it) } ?: stringResource(R.string.settings_color_default),
                onClick = { picking = true },
                enabled = on,
            )
        }
        item { SwitchRow(stringResource(R.string.settings_label_shadow), style.shadow, { onChange { old -> old.copy(shadow = it) } }, enabled = on) }
        item {
            SwitchRow(
                stringResource(R.string.settings_label_lines),
                style.maxLines == 2,
                { onChange { old -> old.copy(maxLines = if (it) 2 else 1) } },
                summary = stringResource(R.string.settings_label_lines_summary),
                enabled = on,
            )
        }
    }
    if (picking) {
        ColorDialog(
            title = stringResource(R.string.settings_label_color),
            color = style.color,
            defaultLabel = stringResource(R.string.settings_color_default),
            onPick = {
                picking = false
                onChange { old -> old.copy(color = it) }
            },
            onDismiss = { picking = false },
        )
    }
}

fun areaName(area: LabelArea): Int = when (area) {
    LabelArea.HOME -> R.string.label_area_home
    LabelArea.DOCK -> R.string.label_area_dock
    LabelArea.DRAWER -> R.string.label_area_drawer
    LabelArea.FOLDER -> R.string.label_area_folder
}
