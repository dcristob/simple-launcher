package io.github.simplelauncher.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.simplelauncher.R

/** The General section: theme, Material You ([dynamicAvailable] on Android 12+), status bar, the layout lock and home rotation. */
@Composable
fun GeneralSettingsScreen(
    general: GeneralSettings,
    dynamicAvailable: Boolean,
    onChange: (change: (GeneralSettings) -> GeneralSettings) -> Unit,
    onBack: () -> Unit,
) {
    SettingsScaffold(stringResource(R.string.settings_general), onBack) {
        item {
            ChoiceRow(
                stringResource(R.string.settings_theme),
                listOf(
                    ThemeMode.SYSTEM to stringResource(R.string.settings_theme_system),
                    ThemeMode.LIGHT to stringResource(R.string.settings_theme_light),
                    ThemeMode.DARK to stringResource(R.string.settings_theme_dark),
                ),
                general.theme,
                onPick = { v -> onChange { it.copy(theme = v) } },
            )
        }
        if (dynamicAvailable) {
            item {
                SwitchRow(
                    stringResource(R.string.settings_dynamic_color),
                    general.dynamicColor,
                    { v -> onChange { it.copy(dynamicColor = v) } },
                    summary = stringResource(R.string.settings_dynamic_color_summary),
                )
            }
        }
        item {
            SwitchRow(
                stringResource(R.string.settings_status_bar),
                general.statusBar,
                { v -> onChange { it.copy(statusBar = v) } },
                summary = stringResource(R.string.settings_status_bar_summary),
            )
        }
        item {
            ChoiceRow(
                stringResource(R.string.settings_status_icons),
                listOf(
                    StatusIcons.AUTO to stringResource(R.string.settings_status_icons_auto),
                    StatusIcons.LIGHT to stringResource(R.string.settings_status_icons_light),
                    StatusIcons.DARK to stringResource(R.string.settings_status_icons_dark),
                ),
                general.statusIcons,
                onPick = { v -> onChange { it.copy(statusIcons = v) } },
                enabled = general.statusBar,
            )
        }
        item {
            SwitchRow(
                stringResource(R.string.settings_lock_layout),
                general.lockLayout,
                { v -> onChange { it.copy(lockLayout = v) } },
                summary = stringResource(R.string.settings_lock_layout_summary),
            )
        }
        item {
            SwitchRow(
                stringResource(R.string.settings_rotate_home),
                general.rotateHome,
                { v -> onChange { it.copy(rotateHome = v) } },
                summary = stringResource(R.string.settings_rotate_home_summary),
            )
        }
    }
}
