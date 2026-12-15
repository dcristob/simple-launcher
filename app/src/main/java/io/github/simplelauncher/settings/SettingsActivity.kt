package io.github.simplelauncher.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import android.os.Bundle
import io.github.simplelauncher.R
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.simplelauncher.LauncherApplication
import io.github.simplelauncher.icons.IconPackInfo
import io.github.simplelauncher.system.LauncherAccessibilityService
import io.github.simplelauncher.ui.LauncherTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import android.widget.Toast
import kotlinx.coroutines.withContext

/** Launcher settings, in their own task (like Nova Settings). Changes apply to home immediately. */
class SettingsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as LauncherApplication).container
        // Writes use the app scope, so a change isn't lost if the activity closes right away. A write
        // that returns false or throws is reported, never a crash.
        fun save(block: suspend () -> Any?) {
            container.appScope.launch {
                guardedSave({ block() != false }) {
                    Toast.makeText(applicationContext, R.string.save_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
        setContent {
            val appearance by container.appearance.collectAsStateWithLifecycle()
            LauncherTheme(appearance.general) {
                var screen by rememberSaveable { mutableStateOf(Screen.MAIN) }
                BackHandler(enabled = screen != Screen.MAIN) { screen = screen.parent }
                val back = { screen = screen.parent }
                val apps by container.appRepository.apps.collectAsStateWithLifecycle()
                when (screen) {
                    Screen.MAIN -> SettingsScreen(
                        onOpen = { section ->
                            screen = when (section) {
                                SettingsSection.HOME -> Screen.HOME
                                SettingsSection.DOCK -> Screen.DOCK
                                SettingsSection.FOLDERS -> Screen.FOLDERS
                                SettingsSection.GENERAL -> Screen.GENERAL
                                SettingsSection.DRAWER -> Screen.DRAWER
                                SettingsSection.SEARCH -> Screen.SEARCH
                                SettingsSection.ICONS -> Screen.ICONS
                                SettingsSection.LABELS -> Screen.LABELS
                                SettingsSection.GESTURES -> Screen.GESTURES
                                SettingsSection.BACKUP -> Screen.BACKUP
                            }
                        },
                        onBack = ::finish,
                    )
                    Screen.GESTURES -> {
                        val bindings by container.gestureBindings.collectAsStateWithLifecycle()
                        val serviceOn by LauncherAccessibilityService.connected.collectAsStateWithLifecycle()
                        GestureSettingsScreen(
                            bindings = bindings,
                            apps = apps,
                            serviceOn = serviceOn,
                            onSet = { g, a -> save { container.settings.setGesture(g, a) } },
                            onBack = back,
                        )
                    }
                    Screen.ICONS -> {
                        val packs by produceState<List<IconPackInfo>?>(null) {
                            value = withContext(Dispatchers.IO) { runCatching { container.iconPacks.installed() }.getOrDefault(emptyList()) }
                        }
                        IconSettingsScreen(
                            icons = appearance.icons,
                            packs = packs,
                            onChange = { change -> save { container.settings.update { it.copy(icons = change(it.icons)) } } },
                            onBack = back,
                        )
                    }
                    Screen.LABELS -> LabelSettingsScreen(
                        appearance = appearance,
                        onChange = { area, change -> save { container.settings.update { it.copy(labels = it.labels + (area to change(it.label(area)))) } } },
                        onBack = back,
                    )
                    Screen.HOME -> {
                        val pageCount by container.layoutRepository.pageCount.collectAsStateWithLifecycle(1)
                        HomeSettingsScreen(
                            grid = appearance.grid,
                            defaultPage = appearance.general.defaultPage,
                            pageCount = pageCount,
                            onColumns = { columns -> save { container.layoutSettings.setColumns(columns) } },
                            onRows = { rows -> save { container.layoutSettings.setRows(rows) } },
                            onDefaultPage = { page -> save { container.settings.update { it.copy(general = it.general.copy(defaultPage = page)) } } },
                            onBack = back,
                        )
                    }
                    Screen.DOCK -> DockSettingsScreen(
                        dock = appearance.dock,
                        labelsShown = appearance.label(LabelArea.DOCK).show,
                        onSlots = { slots -> save { container.layoutSettings.setDockSlots(slots) } },
                        onShowLabels = { show ->
                            save { container.settings.update { it.copy(labels = it.labels + (LabelArea.DOCK to it.label(LabelArea.DOCK).copy(show = show))) } }
                        },
                        onChange = { change -> save { container.settings.update { it.copy(dock = change(it.dock)) } } },
                        onBack = back,
                    )
                    Screen.DRAWER -> DrawerSettingsScreen(
                        drawer = appearance.drawer,
                        hiddenCount = apps.count { it.inDrawer && it.hidden },
                        onChange = { change -> save { container.settings.update { it.copy(drawer = change(it.drawer)) } } },
                        onHiddenApps = { screen = Screen.HIDDEN_APPS },
                        onBack = back,
                    )
                    Screen.SEARCH -> {
                        val search by container.settings.search.collectAsStateWithLifecycle(SearchSettings())
                        var permitted by remember { mutableStateOf(container.contacts.permitted()) }
                        var denied by rememberSaveable { mutableStateOf(false) }
                        // The permission can change in the system settings while we are away.
                        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { permitted = container.contacts.permitted() }
                        val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                            permitted = container.contacts.permitted()
                            denied = !granted
                            if (granted) save { container.settings.updateSearch { it.copy(contacts = true) } }
                        }
                        val labels = remember(apps) { apps.associate { it.key.packageName to it.label } }
                        SearchSettingsScreen(
                            search = search,
                            appLabels = labels,
                            launcher = container.engineLauncher,
                            contactsPermitted = permitted,
                            contactsDenied = denied,
                            onChange = { change -> save { container.settings.updateSearch(change) } },
                            onRequestContacts = {
                                denied = false
                                request.launch(Manifest.permission.READ_CONTACTS)
                            },
                            onAppInfo = {
                                startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
                                )
                            },
                            onBack = back,
                        )
                    }
                    Screen.FOLDERS -> FolderSettingsScreen(
                        folders = appearance.folders,
                        onChange = { change -> save { container.settings.update { it.copy(folders = change(it.folders)) } } },
                        onBack = back,
                    )
                    Screen.GENERAL -> GeneralSettingsScreen(
                        general = appearance.general,
                        dynamicAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                        onChange = { change -> save { container.settings.update { it.copy(general = change(it.general)) } } },
                        onBack = back,
                    )
                    Screen.BACKUP -> {
                        val vm = viewModel { backupViewModel(container, applicationContext.contentResolver) }
                        val state by vm.state.collectAsStateWithLifecycle()
                        val last by vm.lastBeforeImport.collectAsStateWithLifecycle()
                        val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
                            uri?.let(vm::export)
                        }
                        val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::pick) }
                        val openNova = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::pickNova) }
                        BackupSettingsScreen(
                            state = state,
                            lastBeforeImport = last,
                            onExport = { create.launch(getString(R.string.backup_file_name, LocalDate.now().toString())) },
                            onImport = { open.launch(ZIP_TYPES) },
                            // A .novabackup has no MIME type of its own.
                            onImportNova = { openNova.launch(arrayOf("*/*")) },
                            onUndo = vm::undo,
                            onConfirm = vm::confirm,
                            onCancel = vm::cancel,
                            onDismiss = vm::dismiss,
                            onBack = back,
                        )
                    }
                    Screen.HIDDEN_APPS -> HiddenAppsScreen(
                        // Only what the drawer could show: a pin that lives on home alone can't be hidden.
                        apps = apps.filter { it.inDrawer },
                        onSetHidden = { key, hidden -> save { container.customizations.setHidden(key, hidden) } },
                        onBack = back,
                    )
                }
            }
        }
    }

    private enum class Screen {
        MAIN, HOME, DOCK, DRAWER, SEARCH, FOLDERS, GESTURES, ICONS, LABELS, GENERAL, BACKUP, HIDDEN_APPS;

        val parent: Screen get() = if (this == HIDDEN_APPS) DRAWER else MAIN
    }
}

/** Zip files as file pickers label them. */
private val ZIP_TYPES = arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")

/**
 * The Backup screen's ViewModel over the app's [BackupManager][io.github.simplelauncher.backup.BackupManager].
 * Files are opened with the application's resolver (the activity may be gone when an import finishes);
 * a failed export deletes the half-written document.
 */
private fun backupViewModel(container: io.github.simplelauncher.AppContainer, resolver: android.content.ContentResolver): BackupViewModel {
    return BackupViewModel(
        scope = container.appScope,
        exportTo = { uri ->
            try {
                withContext(Dispatchers.IO) {
                    openForExport { mode -> resolver.openOutputStream(uri, mode) }.use { container.backup.export(it) }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.IO) { runCatching { DocumentsContract.deleteDocument(resolver, uri) } }
                throw e
            }
        },
        readFrom = { uri -> readUri(resolver, uri) { container.backup.read(it) } },
        readNova = { uri -> readUri(resolver, uri) { container.backup.readNova(it) } },
        readUndo = { container.backup.readBeforeImport() },
        applyImport = { container.backup.apply(it) },
        lastBeforeImport = { container.backup.lastBeforeImport() },
    )
}

/** Opens [uri] and reads it with [read]; a file that can't be opened is READ_FAILED. */
private suspend fun <T> readUri(resolver: android.content.ContentResolver, uri: android.net.Uri, read: suspend (java.io.InputStream) -> T): T =
    withContext(Dispatchers.IO) {
        val input = try {
            resolver.openInputStream(uri) ?: throw java.io.IOException("no stream")
        } catch (e: Exception) {
            throw io.github.simplelauncher.backup.BackupException(io.github.simplelauncher.backup.BackupError.READ_FAILED, e)
        }
        input.use { read(it) }
    }
