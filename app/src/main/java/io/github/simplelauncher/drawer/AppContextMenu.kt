package io.github.simplelauncher.drawer

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import io.github.simplelauncher.R
import io.github.simplelauncher.apps.AppInfo
import io.github.simplelauncher.launch.AppActions

/** Long-press menu: the app's own shortcuts, then App info and (when possible) Uninstall. */
@Composable
fun AppContextMenu(
    app: AppInfo,
    actions: AppActions,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onActionDone: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        if (!expanded) return@DropdownMenu
        val shortcuts = remember(app.key) { actions.shortcuts(app.key) }
        val canUninstall = remember(app.key) { actions.canUninstall(app.key) }

        shortcuts.forEach { shortcut ->
            val icon = remember(shortcut.id) { actions.shortcutIcon(shortcut)?.toBitmap()?.asImageBitmap() }
            DropdownMenuItem(
                text = { Text((shortcut.shortLabel ?: shortcut.longLabel ?: "").toString()) },
                leadingIcon = icon?.let { { Image(it, contentDescription = null, modifier = Modifier.size(24.dp)) } },
                onClick = {
                    onDismiss()
                    actions.startShortcut(shortcut)
                    onActionDone()
                },
            )
        }
        if (shortcuts.isNotEmpty()) HorizontalDivider()

        DropdownMenuItem(
            text = { Text(stringResource(R.string.menu_app_info)) },
            leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
            onClick = {
                onDismiss()
                actions.openAppInfo(app.key)
            },
        )
        if (canUninstall) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_uninstall)) },
                leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                onClick = {
                    onDismiss()
                    actions.uninstall(app.key)
                },
            )
        }
    }
}
