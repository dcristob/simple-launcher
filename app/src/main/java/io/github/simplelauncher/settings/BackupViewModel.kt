package io.github.simplelauncher.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import io.github.simplelauncher.backup.BackupError
import io.github.simplelauncher.backup.BackupException
import io.github.simplelauncher.backup.ImportPreview
import io.github.simplelauncher.backup.ImportReport
import io.github.simplelauncher.backup.ReadyImport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Where the Backup screen is: idle, busy, asking to confirm an import, or reporting how one went. */
sealed interface BackupUiState {
    data object Idle : BackupUiState
    data object Working : BackupUiState

    /** An import is read and checked; nothing changes until the user confirms. [undo]: it's the pre-import copy. */
    data class Confirm(val preview: ImportPreview, val undo: Boolean) : BackupUiState
    data class Imported(val report: ImportReport) : BackupUiState
    data object Exported : BackupUiState
    data object ExportFailed : BackupUiState
    data class Failed(val error: BackupError) : BackupUiState
}

/**
 * Drives export and import for the Backup screen. Work runs on [scope] (the app scope), so leaving
 * Settings doesn't cancel an import halfway; the import waiting for confirmation lives here (after a
 * process death the user simply picks the file again).
 */
class BackupViewModel(
    private val scope: CoroutineScope,
    private val exportTo: suspend (Uri) -> Unit,
    private val readFrom: suspend (Uri) -> ReadyImport,
    private val readUndo: suspend () -> ReadyImport,
    private val applyImport: suspend (ReadyImport) -> ImportReport,
    lastBeforeImport: () -> Long?,
) : ViewModel() {

    private val readLast = lastBeforeImport

    private val _state = MutableStateFlow<BackupUiState>(BackupUiState.Idle)
    val state: StateFlow<BackupUiState> = _state

    private val _last = MutableStateFlow(lastBeforeImport())

    /** When the setup before the last import was saved; null if there's nothing to restore. */
    val lastBeforeImport: StateFlow<Long?> = _last

    private var waiting: ReadyImport? = null

    fun export(uri: Uri) = launchWork(onError = { BackupUiState.ExportFailed }) {
        exportTo(uri)
        BackupUiState.Exported
    }

    fun pick(uri: Uri) = read(undo = false) { readFrom(uri) }

    fun undo() = read(undo = true) { readUndo() }

    fun confirm() {
        val ready = waiting ?: return
        waiting = null
        launchWork(onError = { BackupUiState.Failed(it ?: BackupError.WRITE_FAILED) }) {
            val report = applyImport(ready)
            BackupUiState.Imported(report)
        }
    }

    fun cancel() {
        waiting = null
        _state.value = BackupUiState.Idle
    }

    fun dismiss() {
        if (_state.value !is BackupUiState.Working && _state.value !is BackupUiState.Confirm) _state.value = BackupUiState.Idle
    }

    private fun read(undo: Boolean, block: suspend () -> ReadyImport) =
        launchWork(onError = { BackupUiState.Failed(it ?: BackupError.READ_FAILED) }) {
            val ready = block()
            waiting = ready
            BackupUiState.Confirm(ready.preview, undo)
        }

    private fun launchWork(onError: (BackupError?) -> BackupUiState, block: suspend () -> BackupUiState) {
        if (_state.value is BackupUiState.Working) return
        _state.value = BackupUiState.Working
        scope.launch {
            _state.value = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupException) {
                onError(e.error)
            } catch (e: Exception) {
                onError(null)
            }
            _last.value = readLast()
        }
    }
}
