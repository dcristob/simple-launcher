package io.github.simplelauncher.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.simplelauncher.R

/** The Folders section: how folders without a custom icon look, and the open folder's background. */
@Composable
fun FolderSettingsScreen(folders: FolderStyle, onChange: (change: (FolderStyle) -> FolderStyle) -> Unit, onBack: () -> Unit) {
    SettingsScaffold(stringResource(R.string.settings_folders), onBack) {
        item {
            ChoiceRow(
                stringResource(R.string.settings_folder_style),
                listOf(FolderPreview.GRID to stringResource(R.string.settings_folder_grid), FolderPreview.STACKED to stringResource(R.string.settings_folder_stacked)),
                folders.preview,
                onPick = { v -> onChange { it.copy(preview = v) } },
            )
        }
        item {
            ColorRow(
                stringResource(R.string.settings_background_color),
                folders.color,
                stringResource(R.string.settings_color_default),
                onPick = { v -> onChange { it.copy(color = v) } },
            )
        }
        item { OpacityRow(folders.opacity, { v -> onChange { it.copy(opacity = v) } }) }
    }
}
