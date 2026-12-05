package io.github.simplelauncher.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.simplelauncher.R

/** The Home section: grid size (applied through the layout writer, which moves what no longer fits) and the default page. */
@Composable
fun HomeSettingsScreen(
    grid: GridSize,
    defaultPage: Int,
    pageCount: Int,
    onGrid: (columns: Int, rows: Int) -> Unit,
    onDefaultPage: (Int) -> Unit,
    onBack: () -> Unit,
) {
    SettingsScaffold(stringResource(R.string.settings_home), onBack) {
        item {
            SliderRow(
                title = stringResource(R.string.settings_grid_columns),
                value = grid.columns,
                range = GridSize.MIN_COLUMNS..GridSize.MAX_COLUMNS,
                step = 1,
                format = R.string.settings_number,
                onChange = { onGrid(it, grid.rows) },
            )
        }
        item {
            SliderRow(
                title = stringResource(R.string.settings_grid_rows),
                value = grid.rows,
                range = GridSize.MIN_ROWS..GridSize.MAX_ROWS,
                step = 1,
                format = R.string.settings_number,
                onChange = { onGrid(grid.columns, it) },
            )
        }
        item {
            val pages = maxOf(1, pageCount)
            ChoiceRow(
                stringResource(R.string.settings_default_page),
                (0 until pages).map { it to stringResource(R.string.settings_page_n, it + 1) },
                defaultPage.coerceIn(0, pages - 1),
                onPick = onDefaultPage,
            )
        }
    }
}
