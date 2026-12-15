package io.github.simplelauncher.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.R
import io.github.simplelauncher.search.AndroidEngineLauncher
import io.github.simplelauncher.search.EngineKind
import io.github.simplelauncher.search.EngineListOps
import io.github.simplelauncher.search.SearchEngine
import io.github.simplelauncher.search.SearchEngines

/**
 * The Search section: where the bar sits, contacts in results, and the engine list.
 * [contactsPermitted] is the current READ_CONTACTS state; [contactsDenied] is true after the
 * user refused the request.
 */
@Composable
fun SearchSettingsScreen(
    search: SearchSettings,
    appLabels: Map<String, String>,
    launcher: AndroidEngineLauncher,
    contactsPermitted: Boolean,
    contactsDenied: Boolean,
    onChange: (change: (SearchSettings) -> SearchSettings) -> Unit,
    onRequestContacts: () -> Unit,
    onAppInfo: () -> Unit,
    onBack: () -> Unit,
) {
    // null: closed; otherwise the engine being edited, at its list index (null index: a new one).
    var editing by remember { mutableStateOf<Pair<Int?, SearchEngine>?>(null) }
    var addMenu by rememberSaveable { mutableStateOf(false) }
    val engines = search.engines
    val contactsOn = search.contacts && contactsPermitted

    // The op runs on the stored value, not the composed one, so quick successive edits both apply.
    fun edit(op: (List<SearchEngine>) -> List<SearchEngine>?) = onChange(engineEdit(op))

    SettingsScaffold(stringResource(R.string.settings_search), onBack) {
        item {
            ChoiceRow(
                stringResource(R.string.settings_search_bar),
                listOf(
                    SearchBarPosition.OFF to stringResource(R.string.settings_search_bar_off),
                    SearchBarPosition.BELOW_DOCK to stringResource(R.string.settings_search_bar_below),
                    SearchBarPosition.ABOVE_DOCK to stringResource(R.string.settings_search_bar_above),
                ),
                search.bar,
                onPick = { v -> onChange { it.copy(bar = v) } },
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.settings_search_contacts),
                checked = contactsOn,
                summary = if (search.contacts && !contactsPermitted) stringResource(R.string.search_contacts_needs_permission) else null,
                onChange = { on ->
                    when {
                        !on -> onChange { it.copy(contacts = false) }
                        contactsPermitted -> onChange { it.copy(contacts = true) }
                        else -> onRequestContacts()
                    }
                },
            )
        }
        if (contactsDenied && !contactsPermitted) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                ) {
                    Text(
                        stringResource(R.string.search_contacts_denied),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onAppInfo) { Text(stringResource(R.string.search_contacts_app_info)) }
                }
            }
        }
        item {
            Text(
                stringResource(R.string.search_engines_header),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 4.dp),
            )
        }
        // Duplicates are allowed, so the key is the position.
        items(engines.size, key = { it }) { i ->
            EngineRow(
                engine = engines[i],
                available = remember(engines[i]) { launcher.canOpen(engines[i]) },
                canMoveUp = i > 0,
                canMoveDown = i < engines.lastIndex,
                onEdit = { editing = i to engines[i] },
                onMoveUp = { edit { EngineListOps.moveUp(it, i) } },
                onMoveDown = { edit { EngineListOps.moveDown(it, i) } },
                onDelete = { edit { EngineListOps.remove(it, i) } },
            )
        }
        item {
            Box {
                SettingRow(
                    stringResource(R.string.search_engine_add),
                    null,
                    onClick = { addMenu = true },
                    enabled = engines.size < SearchEngines.MAX_ENGINES,
                )
                DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                    SearchEngines.DEFAULTS.forEach { builtIn ->
                        DropdownMenuItem(
                            text = { Text(builtIn.name) },
                            enabled = builtIn !in engines,
                            onClick = {
                                addMenu = false
                                edit { EngineListOps.upsert(it, null, builtIn) }
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.search_engine_add_custom)) },
                        onClick = {
                            addMenu = false
                            editing = null to SearchEngine("", EngineKind.LINK, "https://")
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.search_engine_add_app)) },
                        onClick = {
                            addMenu = false
                            editing = null to SearchEngine("", EngineKind.APP_SEARCH)
                        },
                    )
                }
            }
        }
        item {
            SettingRow(
                stringResource(R.string.search_engines_reset),
                null,
                onClick = { edit { SearchEngines.DEFAULTS } },
            )
        }
    }

    editing?.let { (index, engine) ->
        EngineEditDialog(
            initial = engine,
            launcher = launcher,
            appLabels = appLabels,
            onSave = { e ->
                editing = null
                // Null (invalid or full) never reaches the store.
                edit { EngineListOps.upsert(it, index, e) }
            },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun EngineRow(
    engine: SearchEngine,
    available: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onEdit).padding(start = 24.dp, end = 8.dp),
    ) {
        Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
            Text(engine.name, style = MaterialTheme.typography.bodyLarge)
            if (!available) {
                Text(
                    stringResource(R.string.search_engine_unavailable),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.search_engine_menu))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.search_engine_move_up)) },
                    enabled = canMoveUp,
                    onClick = { menu = false; onMoveUp() },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.search_engine_move_down)) },
                    enabled = canMoveDown,
                    onClick = { menu = false; onMoveDown() },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.search_engine_delete)) },
                    onClick = { menu = false; onDelete() },
                )
            }
        }
    }
}

/** A settings change applying [op] to the engine list; a null result leaves the settings as they are. */
fun engineEdit(op: (List<SearchEngine>) -> List<SearchEngine>?): (SearchSettings) -> SearchSettings =
    { s -> op(s.engines)?.let { s.copy(engines = it) } ?: s }
