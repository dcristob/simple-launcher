package io.github.simplelauncher.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.R
import io.github.simplelauncher.apps.AppInfo
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.icons.rememberAppIcon
import io.github.simplelauncher.ui.appContainer

/** Pick any app the drawer could show (hidden ones included), sorted by label. */
@Composable
fun AppPickerDialog(apps: List<AppInfo>, onDismiss: () -> Unit, onPick: (AppKey) -> Unit) {
    val sorted = remember(apps) { apps.filter { it.inDrawer }.sortedBy { it.label.lowercase() } }
    val iconCache = appContainer().iconCache
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pick_app_title)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 480.dp)) {
                items(sorted, key = { it.key.flatten() }) { app ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(app.key) }
                            .padding(vertical = 8.dp),
                    ) {
                        val icon by rememberAppIcon(app.key, iconCache)
                        Box(Modifier.size(36.dp)) {
                            icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(36.dp)) }
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(app.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}
