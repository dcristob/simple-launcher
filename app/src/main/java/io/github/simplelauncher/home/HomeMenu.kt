package io.github.simplelauncher.home

import io.github.simplelauncher.ui.LayoutEditItem
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import io.github.simplelauncher.R
import kotlin.math.roundToInt

/** The long-press menu on empty home space (Nova): "Widgets" and "Launcher settings". */
@Composable
fun HomeMenu(at: Offset, onDismiss: () -> Unit, onSettings: () -> Unit, onWidgets: () -> Unit) {
    Box(Modifier.offset { IntOffset(at.x.roundToInt(), at.y.roundToInt()) }) {
        DropdownMenu(expanded = true, onDismissRequest = onDismiss) {
            LayoutEditItem {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_widgets)) },
                    leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                    onClick = {
                        onDismiss()
                        onWidgets()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_launcher_settings)) },
                leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                onClick = {
                    onDismiss()
                    onSettings()
                },
            )
        }
    }
}
