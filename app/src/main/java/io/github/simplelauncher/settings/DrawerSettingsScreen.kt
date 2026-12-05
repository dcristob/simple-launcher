package io.github.simplelauncher.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.R
import io.github.simplelauncher.apps.AppInfo
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.icons.rememberAppIcon
import io.github.simplelauncher.search.AppSearch
import io.github.simplelauncher.ui.appContainer

/** The Drawer section: layout, colours, search box, the recent/frequent row, then the hidden apps. */
@Composable
fun DrawerSettingsScreen(
    drawer: DrawerStyle,
    hiddenCount: Int,
    onChange: (change: (DrawerStyle) -> DrawerStyle) -> Unit,
    onHiddenApps: () -> Unit,
    onBack: () -> Unit,
) {
    SettingsScaffold(stringResource(R.string.settings_drawer), onBack) {
        item {
            ChoiceRow(
                stringResource(R.string.settings_drawer_layout),
                listOf(DrawerLayout.GRID to stringResource(R.string.settings_drawer_grid), DrawerLayout.LIST to stringResource(R.string.settings_drawer_list)),
                drawer.layout,
                onPick = { v -> onChange { it.copy(layout = v) } },
            )
        }
        item {
            SliderRow(
                title = stringResource(R.string.settings_grid_columns),
                value = drawer.columns,
                range = DrawerStyle.MIN_COLUMNS..DrawerStyle.MAX_COLUMNS,
                step = 1,
                format = R.string.settings_number,
                onChange = { v -> onChange { it.copy(columns = v) } },
                enabled = drawer.layout == DrawerLayout.GRID,
            )
        }
        item {
            ColorRow(
                stringResource(R.string.settings_background_color),
                drawer.color,
                stringResource(R.string.settings_color_default),
                onPick = { v -> onChange { it.copy(color = v) } },
            )
        }
        item { OpacityRow(drawer.opacity, { v -> onChange { it.copy(opacity = v) } }) }
        item {
            ChoiceRow(
                stringResource(R.string.settings_search_box),
                listOf(SearchPosition.TOP to stringResource(R.string.settings_search_top), SearchPosition.BOTTOM to stringResource(R.string.settings_search_bottom)),
                drawer.search,
                onPick = { v -> onChange { it.copy(search = v) } },
            )
        }
        item {
            ChoiceRow(
                stringResource(R.string.settings_drawer_row),
                listOf(
                    DrawerRow.OFF to stringResource(R.string.settings_drawer_row_off),
                    DrawerRow.RECENT to stringResource(R.string.settings_drawer_row_recent),
                    DrawerRow.FREQUENT to stringResource(R.string.settings_drawer_row_frequent),
                ),
                drawer.row,
                onPick = { v -> onChange { it.copy(row = v) } },
            )
        }
        item {
            SettingRow(
                stringResource(R.string.settings_hidden_apps),
                stringResource(R.string.settings_hidden_count, hiddenCount),
                onClick = onHiddenApps,
            )
        }
    }
}

/** Every app with a checkbox: checked apps are hidden from the drawer. Hidden ones first, then A–Z. */
@Composable
fun HiddenAppsScreen(apps: List<AppInfo>, onSetHidden: (AppKey, Boolean) -> Unit, onBack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    // The order is fixed once the apps are known, so a row doesn't jump away when it is ticked.
    val firstHidden = remember(apps.isNotEmpty()) { apps.filter { it.hidden }.mapTo(HashSet()) { it.key } }
    val shown = remember(apps, query) {
        AppSearch.search(apps, query).let { found ->
            if (query.isBlank()) found.sortedByDescending { it.key in firstHidden } else found
        }
    }
    SettingsScaffold(stringResource(R.string.settings_hidden_apps), onBack) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.settings_search_apps)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        shown.forEach { app ->
            item(key = app.key.flatten()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(value = app.hidden, role = Role.Checkbox, onValueChange = { onSetHidden(app.key, it) })
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                ) {
                    AppIcon(app.key)
                    Spacer(Modifier.width(16.dp))
                    Text(app.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Checkbox(checked = app.hidden, onCheckedChange = null)
                }
            }
        }
    }
}

@Composable
private fun AppIcon(key: AppKey) {
    val icon by rememberAppIcon(key, appContainer().iconCache)
    icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(36.dp)) } ?: Spacer(Modifier.size(36.dp))
}
