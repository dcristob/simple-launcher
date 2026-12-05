package io.github.simplelauncher.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.simplelauncher.R

/** The Dock section. Slots go through the layout writer (fewer slots move items); labels share Labels → Dock. */
@Composable
fun DockSettingsScreen(
    dock: DockStyle,
    labelsShown: Boolean,
    onSlots: (Int) -> Unit,
    onShowLabels: (Boolean) -> Unit,
    onChange: (change: (DockStyle) -> DockStyle) -> Unit,
    onBack: () -> Unit,
) {
    val hasBackground = dock.background != DockBackground.NONE
    SettingsScaffold(stringResource(R.string.settings_dock), onBack) {
        item {
            SliderRow(
                title = stringResource(R.string.settings_dock_slots),
                value = dock.slots,
                range = DockStyle.MIN_SLOTS..DockStyle.MAX_SLOTS,
                step = 1,
                format = R.string.settings_number,
                onChange = onSlots,
            )
        }
        item { SwitchRow(stringResource(R.string.settings_label_show), labelsShown, onShowLabels) }
        item {
            ChoiceRow(
                stringResource(R.string.settings_background),
                listOf(
                    DockBackground.NONE to stringResource(R.string.settings_dock_bg_none),
                    DockBackground.RECTANGLE to stringResource(R.string.settings_dock_bg_rectangle),
                    DockBackground.ROUNDED to stringResource(R.string.settings_dock_bg_rounded),
                    DockBackground.PILL to stringResource(R.string.settings_dock_bg_pill),
                ),
                dock.background,
                onPick = { v -> onChange { it.copy(background = v) } },
            )
        }
        item {
            ColorRow(
                stringResource(R.string.settings_label_color),
                dock.color,
                stringResource(R.string.settings_color_default),
                onPick = { v -> onChange { it.copy(color = v) } },
                enabled = hasBackground,
            )
        }
        item { OpacityRow(dock.opacity, { v -> onChange { it.copy(opacity = v) } }, enabled = hasBackground) }
        item {
            SliderRow(
                title = stringResource(R.string.settings_padding),
                value = dock.paddingDp,
                range = 0..DockStyle.MAX_PADDING,
                step = 2,
                format = R.string.settings_dp,
                onChange = { v -> onChange { it.copy(paddingDp = v) } },
            )
        }
    }
}
