package io.github.simplelauncher.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.R
import io.github.simplelauncher.apps.AppInfo
import io.github.simplelauncher.gestures.LauncherAction
import io.github.simplelauncher.gestures.PICKABLE_ACTIONS

/**
 * Pick what a gesture does: one of [PICKABLE_ACTIONS] (minus [exclude]), or "Open an app…", which
 * opens [AppPickerDialog]. Picking closes the dialog through [onPick].
 */
@Composable
fun ActionPickerDialog(
    title: String,
    current: LauncherAction,
    apps: List<AppInfo>,
    onDismiss: () -> Unit,
    onPick: (LauncherAction) -> Unit,
    exclude: Set<LauncherAction> = emptySet(),
) {
    var pickingApp by rememberSaveable { mutableStateOf(false) }
    val labels = remember(apps) { apps.associateBy { it.key } }
    if (pickingApp) {
        AppPickerDialog(apps, onDismiss = { pickingApp = false }, onPick = { onPick(LauncherAction.LaunchApp(it)) })
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()).selectableGroup()) {
                PICKABLE_ACTIONS.filter { it !in exclude }.forEach { action ->
                    Choice(stringResource(actionName(action)), current == action) { onPick(action) }
                }
                val app = current as? LauncherAction.LaunchApp
                val appLabel = if (app != null) actionLabel(app, labels) else stringResource(R.string.action_launch_app)
                Choice(appLabel, app != null) { pickingApp = true }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}

@Composable
private fun Choice(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = 4.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
