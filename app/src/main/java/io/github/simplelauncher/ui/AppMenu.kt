package io.github.simplelauncher.ui

import android.content.pm.ShortcutInfo
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.ui.platform.LocalContext
import io.github.simplelauncher.edit.AppEditActivity
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import io.github.simplelauncher.R
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.launch.AppMenuActions
import io.github.simplelauncher.apps.isShortcut
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Long-press menu for an app: its own shortcuts, then [extraItems] (e.g. "Add to home screen",
 * "Remove"), then Edit, App info and Uninstall when possible.
 */
@Composable
fun AppMenu(
    app: AppKey,
    actions: AppMenuActions,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onShortcutLaunched: () -> Unit = {},
    extraItems: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit = {},
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        // Shortcut and package queries are binder calls: load them off the main thread.
        val details by produceState<MenuDetails?>(null, app) {
            value = withContext(Dispatchers.IO) {
                MenuDetails(
                    shortcuts = actions.shortcuts(app).map { s -> s to actions.shortcutIcon(s)?.toBitmap()?.asImageBitmap() },
                    canUninstall = actions.canUninstall(app),
                )
            }
        }
        val shortcuts = details?.shortcuts.orEmpty()

        shortcuts.forEach { (shortcut, icon) ->
            DropdownMenuItem(
                text = { Text((shortcut.shortLabel ?: shortcut.longLabel ?: "").toString()) },
                leadingIcon = icon?.let { { Image(it, contentDescription = null, modifier = Modifier.size(24.dp)) } },
                onClick = {
                    onDismiss()
                    actions.startShortcut(shortcut)
                    onShortcutLaunched()
                },
            )
        }
        if (shortcuts.isNotEmpty()) HorizontalDivider()

        extraItems(onDismiss)

        val context = LocalContext.current
        DropdownMenuItem(
            text = { Text(stringResource(R.string.menu_edit)) },
            leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
            onClick = {
                onDismiss()
                context.startActivity(AppEditActivity.intent(context, app))
            },
        )

        if (!app.isShortcut) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_app_info)) },
                leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                onClick = {
                    onDismiss()
                    actions.openAppInfo(app)
                },
            )
        }
        if (details?.canUninstall == true) {
            DropdownMenuItem(
                text = { Text(stringResource(if (app.isShortcut) R.string.menu_remove_app else R.string.menu_uninstall)) },
                leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                onClick = {
                    onDismiss()
                    actions.uninstall(app)
                },
            )
        }
    }
}

private class MenuDetails(
    val shortcuts: List<Pair<ShortcutInfo, ImageBitmap?>>,
    val canUninstall: Boolean,
)
