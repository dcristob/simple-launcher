package io.github.simplelauncher.settings

import android.net.Uri
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.backup.BackupError
import io.github.simplelauncher.backup.BackupException
import io.github.simplelauncher.backup.ImportPreview
import io.github.simplelauncher.backup.ImportReport
import io.github.simplelauncher.backup.ReadyImport
import io.github.simplelauncher.backup.RestorePlan
import io.github.simplelauncher.nova.NovaSummary
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class BackupSettingsTest {

    @get:Rule val rule = createComposeRule()

    private val preview = ImportPreview(
        createdAt = 1_765_000_000_000,
        pages = 3,
        apps = 40,
        folders = 2,
        widgets = 1,
        columns = 5,
        rows = 6,
        report = ImportReport(skippedApps = 2, widgetsToSetUp = 1),
    )

    private fun ready(p: ImportPreview = preview) = ReadyImport(p, RestorePlan(emptyList(), 1, emptyList(), emptyMap(), p.report), emptyMap())

    private fun screen(
        state: BackupUiState,
        last: Long? = null,
        onExport: () -> Unit = {},
        onConfirm: () -> Unit = {},
        onCancel: () -> Unit = {},
        onImportNova: () -> Unit = {},
    ) = rule.setContent {
        BackupSettingsScreen(
            state = state,
            lastBeforeImport = last,
            onExport = onExport,
            onImport = {},
            onImportNova = onImportNova,
            onUndo = {},
            onConfirm = onConfirm,
            onCancel = onCancel,
            onDismiss = {},
            onBack = {},
        )
    }

    private fun shows(text: String) = rule.onNode(hasText(text, substring = true)).assertExists()

    @Test fun confirmShowsSummary() {
        screen(BackupUiState.Confirm(preview, undo = false))
        shows("3 pages")
        shows("40 apps")
        shows("2 apps aren't installed")
        shows("set up again")
        shows("saved first")
        shows("5 × 6")
    }

    @Test fun replaceCallsConfirm() {
        var confirmed = 0
        var cancelled = 0
        screen(BackupUiState.Confirm(preview, undo = false), onConfirm = { confirmed++ }, onCancel = { cancelled++ })
        rule.onNodeWithText("Replace").performClick()
        assertEquals(1, confirmed)
        rule.onNodeWithText("Cancel").performClick()
        assertEquals(1, cancelled)
    }

    @Test fun undoRowOnlyWithFile() {
        var last by mutableLast(null)
        rule.setContent {
            BackupSettingsScreen(BackupUiState.Idle, last, {}, {}, {}, {}, {}, {}, {}, {})
        }
        rule.onNode(hasText("before the last import", substring = true)).assertDoesNotExist()
        last = 1_765_000_000_000
        rule.waitForIdle()
        shows("before the last import")
        shows("Saved")
    }

    @Test fun failedShowsTooNewMessage() {
        screen(BackupUiState.Failed(BackupError.TOO_NEW))
        shows("newer version")
    }

    @Test fun importedShowsReport() {
        screen(BackupUiState.Imported(ImportReport(skippedApps = 1, droppedFolders = 1, widgetsToSetUp = 2, missingIconPack = "com.pack"), preview))
        shows("Backup restored")
        shows("1 app wasn't installed")
        shows("1 folder")
        shows("Tap each widget")
        shows("com.pack")
    }

    @Test fun workingDisablesRows() {
        var exports = 0
        screen(BackupUiState.Working, onExport = { exports++ })
        rule.onNode(hasText("Export backup") and hasClickAction()).assertIsNotEnabled()
    }

    @Test fun viewModelFlow() = runTest {
        var applied = 0
        var fail: BackupError? = null
        val vm = BackupViewModel(
            scope = this,
            exportTo = {},
            readFrom = { fail?.let { throw BackupException(it) } ?: ready() },
            readUndo = { ready() },
            readNova = { ready() },
            applyImport = { applied++; ImportReport(skippedApps = 2) },
            lastBeforeImport = { if (applied > 0) 5L else null },
        )
        val uri = Uri.parse("content://x/y")
        vm.pick(uri)
        assertEquals(BackupUiState.Working, vm.state.value)
        advanceUntilIdle()
        assertEquals(BackupUiState.Confirm(preview, undo = false), vm.state.value)
        vm.confirm()
        advanceUntilIdle()
        assertEquals(BackupUiState.Imported(ImportReport(skippedApps = 2), preview), vm.state.value)
        assertEquals(5L, vm.lastBeforeImport.value)
        vm.dismiss()
        assertEquals(BackupUiState.Idle, vm.state.value)

        fail = BackupError.DAMAGED
        vm.pick(uri)
        advanceUntilIdle()
        assertEquals(BackupUiState.Failed(BackupError.DAMAGED), vm.state.value)

        vm.undo()
        advanceUntilIdle()
        assertEquals(BackupUiState.Confirm(preview, undo = true), vm.state.value)
        vm.cancel()
        assertEquals(BackupUiState.Idle, vm.state.value)
        assertEquals(1, applied)
        assertTrue(true)
    }

    @Test fun exportFailureReported() = runTest {
        val vm = BackupViewModel(this, { throw java.io.IOException("x") }, { ready() }, { ready() }, { ready() }, { ImportReport() }, { null })
        vm.export(Uri.parse("content://x/y"))
        advanceUntilIdle()
        assertEquals(BackupUiState.ExportFailed, vm.state.value)
        val ok = BackupViewModel(this, {}, { ready() }, { ready() }, { ready() }, { ImportReport() }, { null })
        ok.export(Uri.parse("content://x/y"))
        advanceUntilIdle()
        assertEquals(BackupUiState.Exported, ok.state.value)
    }

    private fun mutableLast(v: Long?) = androidx.compose.runtime.mutableStateOf(v)

    private val novaPreview = preview.copy(nova = NovaSummary(gestures = 5, shortcuts = 2, skippedGestures = 1, otherItems = 0, drawerFolders = 7))

    @Test fun novaRowCallsPicker() {
        var picked = 0
        screen(BackupUiState.Idle, onImportNova = { picked++ })
        rule.onNodeWithText("Import Nova backup").performClick()
        assertEquals(1, picked)
    }

    @Test fun novaRowDisabledWhileWorking() {
        screen(BackupUiState.Working)
        rule.onNode(hasText("Import Nova backup") and hasClickAction()).assertIsNotEnabled()
    }

    @Test fun novaConfirmShowsSummary() {
        screen(BackupUiState.Confirm(novaPreview, undo = false))
        shows("Nova backup from")
        shows("5 gestures will be imported")
        shows("2 shortcuts aren't supported")
        shows("1 gesture or folder swipe uses")
        shows("isn't imported")
        shows("drawer folders")
        shows("Not in Nova backups")
        shows("saved first")
        rule.onNode(hasText("other Nova items", substring = true)).assertDoesNotExist()
    }

    @Test fun longConfirmScrolls() {
        screen(BackupUiState.Confirm(novaPreview.copy(report = ImportReport(skippedApps = 3, skippedWidgets = 1, droppedFolders = 1, widgetsToSetUp = 2, missingIconPack = "p")), undo = false))
        rule.onNode(hasText("saved first", substring = true)).performScrollTo().assertIsDisplayed()
    }

    @Test fun ownBackupConfirmUnchanged() {
        screen(BackupUiState.Confirm(preview, undo = false))
        shows("Backup from")
        rule.onNode(hasText("Nova backup from", substring = true)).assertDoesNotExist()
        rule.onNode(hasText("Not in Nova backups", substring = true)).assertDoesNotExist()
        rule.onNode(hasText("will be imported", substring = true)).assertDoesNotExist()
    }

    @Test fun novaImportedShowsCounts() {
        screen(BackupUiState.Imported(ImportReport(widgetsToSetUp = 1), novaPreview))
        shows("Nova layout imported")
        shows("3 pages")
        shows("5 gestures")
        shows("2 shortcuts")
        shows("Tap each widget")
    }

    @Test fun novaNotABackupMessage() {
        screen(BackupUiState.Failed(BackupError.NOT_A_BACKUP, nova = true))
        shows("isn't a Nova Launcher backup")
    }

    @Test fun viewModelNovaFlow() = runTest {
        var fail: BackupError? = null
        val vm = BackupViewModel(
            scope = this,
            exportTo = {},
            readFrom = { ready() },
            readUndo = { ready() },
            readNova = { fail?.let { throw BackupException(it) } ?: ready(novaPreview) },
            applyImport = { ImportReport(widgetsToSetUp = 1) },
            lastBeforeImport = { null },
        )
        val uri = Uri.parse("content://x/nova")
        vm.pickNova(uri)
        assertEquals(BackupUiState.Working, vm.state.value)
        advanceUntilIdle()
        assertEquals(BackupUiState.Confirm(novaPreview, undo = false), vm.state.value)
        vm.confirm()
        advanceUntilIdle()
        assertEquals(BackupUiState.Imported(ImportReport(widgetsToSetUp = 1), novaPreview), vm.state.value)
        vm.dismiss()

        fail = BackupError.NOT_A_BACKUP
        vm.pickNova(uri)
        advanceUntilIdle()
        assertEquals(BackupUiState.Failed(BackupError.NOT_A_BACKUP, nova = true), vm.state.value)
    }
}
