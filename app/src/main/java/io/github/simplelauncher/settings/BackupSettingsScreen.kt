package io.github.simplelauncher.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.R
import io.github.simplelauncher.backup.BackupError
import io.github.simplelauncher.backup.ImportPreview
import io.github.simplelauncher.backup.ImportReport
import io.github.simplelauncher.nova.NovaSummary
import java.text.DateFormat
import java.util.Date

/** Settings → Backup: export, import, and restoring the setup from before the last import. */
@Composable
fun BackupSettingsScreen(
    state: BackupUiState,
    lastBeforeImport: Long?,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onImportNova: () -> Unit,
    onUndo: () -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
) {
    val idle = state !is BackupUiState.Working
    SettingsScaffold(stringResource(R.string.settings_backup), onBack) {
        item(key = "export") {
            SettingRow(stringResource(R.string.backup_export), stringResource(R.string.backup_export_summary), onExport, enabled = idle)
        }
        item(key = "import") {
            SettingRow(stringResource(R.string.backup_import), stringResource(R.string.backup_import_summary), onImport, enabled = idle)
        }
        item(key = "nova") {
            SettingRow(stringResource(R.string.backup_import_nova), stringResource(R.string.backup_import_nova_summary), onImportNova, enabled = idle)
        }
        if (lastBeforeImport != null) {
            item(key = "undo") {
                SettingRow(
                    stringResource(R.string.backup_undo),
                    stringResource(R.string.backup_undo_summary, formatDate(lastBeforeImport)),
                    onUndo,
                    enabled = idle,
                )
            }
        }
        if (!idle) item(key = "working") { LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)) }
    }

    when (state) {
        is BackupUiState.Confirm -> AlertDialog(
            onDismissRequest = onCancel,
            title = { Text(stringResource(if (state.undo) R.string.backup_undo_title else R.string.backup_confirm_title)) },
            text = {
                val p = state.preview
                val nova = p.nova
                Lines(
                    if (nova == null) {
                        stringResource(R.string.backup_confirm_from, formatDate(p.createdAt))
                    } else {
                        stringResource(R.string.backup_nova_from, if (p.createdAt > 0) formatDate(p.createdAt) else stringResource(R.string.backup_nova_unknown_date))
                    },
                    counts(p),
                    stringResource(R.string.backup_confirm_grid, p.columns, p.rows),
                    nova?.let { pluralStringResource(R.plurals.backup_nova_gestures, it.gestures, it.gestures) },
                    *novaSkips(nova).toTypedArray(),
                    stringResource(R.string.backup_nova_not_in_backup).takeIf { nova != null },
                    p.report.skippedApps.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.backup_will_skip_apps, it, it) },
                    p.report.skippedWidgets.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.backup_will_skip_widgets, it, it) },
                    p.report.droppedFolders.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.backup_will_drop_folders, it, it) },
                    stringResource(R.string.backup_widgets_again).takeIf { p.report.widgetsToSetUp > 0 },
                    p.report.missingIconPack?.let { stringResource(R.string.backup_missing_pack, it) },
                    stringResource(R.string.backup_confirm_saved_first),
                )
            },
            confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.backup_replace)) } },
            dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.backup_cancel)) } },
        )
        is BackupUiState.Imported -> {
            val nova = state.preview.nova
            Message(if (nova == null) R.string.backup_done_title else R.string.backup_nova_done_title, onDismiss) {
                DoneLines(
                    state.report,
                    nova?.let { counts(state.preview) + stringResource(R.string.backup_count_separator) + pluralStringResource(R.plurals.backup_nova_gestures_done, it.gestures, it.gestures) },
                    novaSkips(nova),
                )
            }
        }
        BackupUiState.Exported -> Message(R.string.backup_exported, onDismiss) {}
        BackupUiState.ExportFailed -> Message(R.string.backup_export_failed, onDismiss) {}
        is BackupUiState.Failed -> Message(R.string.backup_failed_title, onDismiss) {
            Text(stringResource(if (state.nova && state.error == BackupError.NOT_A_BACKUP) R.string.backup_error_not_nova else errorText(state.error)))
        }
        BackupUiState.Idle, BackupUiState.Working -> Unit
    }
}

/** "3 pages · 40 apps · 2 folders · 1 widget". */
@Composable
private fun counts(p: ImportPreview): String = listOf(
    pluralStringResource(R.plurals.backup_pages, p.pages, p.pages),
    pluralStringResource(R.plurals.backup_apps, p.apps, p.apps),
    pluralStringResource(R.plurals.backup_folders, p.folders, p.folders),
    pluralStringResource(R.plurals.backup_widgets, p.widgets, p.widgets),
).joinToString(stringResource(R.string.backup_count_separator))

/** What a Nova import skips, one line per kind that applies. */
@Composable
private fun novaSkips(n: NovaSummary?): List<String> = if (n == null) {
    emptyList()
} else {
    listOfNotNull(
        n.shortcuts.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.backup_nova_shortcuts, it, it) },
        n.skippedGestures.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.backup_nova_skipped_gestures, it, it) },
        n.otherItems.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.backup_nova_other_items, it, it) },
        stringResource(R.string.backup_nova_drawer_folders).takeIf { n.drawerFolders > 0 },
        n.skippedSearchProviders.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.backup_nova_search_providers, it, it) },
        stringResource(R.string.backup_nova_search_contacts).takeIf { n.searchContactsNotImported },
    )
}

@Composable
private fun DoneLines(r: ImportReport, imported: String? = null, skips: List<String> = emptyList()) = Lines(
    imported,
    *skips.toTypedArray(),
    r.skippedApps.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.backup_skipped_apps, it, it) },
    r.skippedWidgets.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.backup_skipped_widgets, it, it) },
    r.droppedFolders.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.backup_dropped_folders, it, it) },
    r.missingIconPack?.let { stringResource(R.string.backup_missing_pack, it) },
    stringResource(R.string.backup_tap_widgets).takeIf { r.widgetsToSetUp > 0 },
    stringResource(R.string.backup_settings_pending).takeIf { r.settingsPending },
)

@Composable
private fun Lines(vararg lines: String?) {
    // Scrolls: a Nova preview can be taller than the dialog at large font sizes.
    Column(Modifier.verticalScroll(rememberScrollState())) {
        lines.filterNotNull().forEachIndexed { i, line ->
            if (i > 0) Spacer(Modifier.height(8.dp))
            Text(line)
        }
    }
}

@Composable
private fun Message(title: Int, onDismiss: () -> Unit, body: @Composable () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(title)) },
    text = body,
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_ok)) } },
)

private fun errorText(e: BackupError): Int = when (e) {
    BackupError.NOT_A_BACKUP -> R.string.backup_error_not_backup
    BackupError.DAMAGED -> R.string.backup_error_damaged
    BackupError.TOO_NEW -> R.string.backup_error_too_new
    BackupError.TOO_LARGE -> R.string.backup_error_too_large
    BackupError.READ_FAILED -> R.string.backup_error_read
    BackupError.SAVE_CURRENT_FAILED -> R.string.backup_error_save_current
    BackupError.WRITE_FAILED -> R.string.backup_error_write
}

private fun formatDate(millis: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))
