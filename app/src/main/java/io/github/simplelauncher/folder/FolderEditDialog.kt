package io.github.simplelauncher.folder

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.remember
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.layout.SwipeAction
import io.github.simplelauncher.gestures.LauncherAction
import io.github.simplelauncher.settings.ActionPickerDialog
import io.github.simplelauncher.settings.actionLabel

/** Edit a folder: its name, what swipe up does, and cover mode. */
@Composable
fun FolderEditDialog(
    folder: ItemContent.Folder,
    labels: Map<AppKey, AppInfo>,
    onDismiss: () -> Unit,
    onSave: (name: String, swipe: SwipeAction, coverMode: Boolean) -> Unit,
    /** The folder's custom icon choices; each applies at once, like the app Edit screen. */
    onPickIconPack: () -> Unit = {},
    onPickIconImage: () -> Unit = {},
    onResetIcon: () -> Unit = {},
) {
    // Saveable, so rotating with the dialog open keeps the edits.
    var name by rememberSaveable { mutableStateOf(folder.name) }
    var swipe by rememberSaveable(stateSaver = SwipeState.Saver) { mutableStateOf(folder.swipe) }
    var cover by rememberSaveable { mutableStateOf(folder.coverMode) }
    var pickingAction by rememberSaveable { mutableStateOf(false) }
    var iconMenu by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.folder_edit_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.folder_name)) },
                    placeholder = { Text(stringResource(R.string.folder_default_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Box {
                    TextButton(onClick = { iconMenu = true }) { Text(stringResource(R.string.folder_icon)) }
                    DropdownMenu(expanded = iconMenu, onDismissRequest = { iconMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.edit_icon_pack)) },
                            onClick = {
                                iconMenu = false
                                onPickIconPack()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.edit_icon_image)) },
                            onClick = {
                                iconMenu = false
                                onPickIconImage()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.edit_icon_reset)) },
                            onClick = {
                                iconMenu = false
                                onResetIcon()
                            },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.folder_swipe_up), style = MaterialTheme.typography.titleSmall)
                Column(
                    Modifier
                        .heightIn(max = 240.dp)
                        .verticalScroll(rememberScrollState())
                        .selectableGroup(),
                ) {
                    SwipeChoice(stringResource(R.string.folder_swipe_none), swipe == SwipeAction.None) { swipe = SwipeAction.None }
                    SwipeChoice(stringResource(R.string.folder_swipe_first), swipe == SwipeAction.FirstApp) { swipe = SwipeAction.FirstApp }
                    folder.entries.forEach { entry ->
                        val choice = SwipeAction.App(entry.id)
                        SwipeChoice(labels[entry.app]?.label ?: entry.app.packageName, swipe == choice) { swipe = choice }
                    }
                    val global = swipe as? SwipeAction.Global
                    SwipeChoice(
                        if (global != null) actionLabel(global.action, labels) else stringResource(R.string.folder_swipe_other),
                        global != null,
                    ) { pickingAction = true }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(value = cover, role = Role.Switch, onValueChange = { cover = it })
                        .padding(vertical = 8.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.folder_cover_mode), style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(R.string.folder_cover_mode_summary), style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = cover, onCheckedChange = null)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, swipe, cover) }) { Text(stringResource(R.string.dialog_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) }
        },
    )
    if (pickingAction) {
        ActionPickerDialog(
            title = stringResource(R.string.folder_swipe_up),
            current = (swipe as? SwipeAction.Global)?.action ?: LauncherAction.None,
            apps = labels.values.toList(),
            exclude = setOf(LauncherAction.None),
            onDismiss = { pickingAction = false },
            onPick = {
                swipe = SwipeAction.Global(it)
                pickingAction = false
            },
        )
    }
}

@Composable
private fun SwipeChoice(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = 4.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
