package io.github.simplelauncher.system

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.R

/** Explains why the accessibility service is needed, with a button to the system setting. */
@Composable
fun AccessibilityHelpDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.accessibility_help_title)) },
        text = {
            Column {
                Text(stringResource(R.string.accessibility_help_body))
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.accessibility_help_restricted), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                openAccessibilitySettings(context)
                onDismiss()
            }) { Text(stringResource(R.string.accessibility_open_settings)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) }
        },
    )
}

/** Settings.ACTION_ACCESSIBILITY_DETAILS_SETTINGS: hidden from the SDK, but Settings handles it for the service's own app. */
private const val ACTION_ACCESSIBILITY_DETAILS = "android.settings.ACCESSIBILITY_DETAILS_SETTINGS"

/** Opens our service's own accessibility page where Android supports it, else the accessibility list. */
fun openAccessibilitySettings(context: Context) {
    val flags = Intent.FLAG_ACTIVITY_NEW_TASK
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val service = ComponentName(context, LauncherAccessibilityService::class.java).flattenToString()
        val details = Intent(ACTION_ACCESSIBILITY_DETAILS)
            .putExtra(Intent.EXTRA_COMPONENT_NAME, service)
            .addFlags(flags)
        try {
            context.startActivity(details)
            return
        } catch (_: ActivityNotFoundException) {
            // Fall through to the list.
        } catch (_: SecurityException) {
            // Fall through to the list.
        }
    }
    try {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(flags))
    } catch (_: ActivityNotFoundException) {
        // No accessibility settings on this device: nothing more we can do.
    }
}
