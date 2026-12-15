package io.github.simplelauncher

import android.content.Context
import android.content.pm.LauncherApps
import io.github.simplelauncher.apps.AppRepository
import io.github.simplelauncher.apps.Browsers
import io.github.simplelauncher.search.AndroidEngineLauncher
import io.github.simplelauncher.search.AndroidContacts
import io.github.simplelauncher.search.ContactsSource
import io.github.simplelauncher.apps.PinnedShortcuts
import io.github.simplelauncher.apps.CustomIconFiles
import io.github.simplelauncher.apps.CustomizationCleaner
import io.github.simplelauncher.drawer.LaunchHistoryRepository
import io.github.simplelauncher.settings.DrawerRow
import io.github.simplelauncher.apps.CustomizationRepository
import java.io.File
import kotlinx.coroutines.withContext
import io.github.simplelauncher.apps.LauncherAppsSource
import io.github.simplelauncher.icons.AndroidSystemIcons
import io.github.simplelauncher.icons.IconCache
import io.github.simplelauncher.icons.IconPacks
import kotlinx.coroutines.flow.map
import io.github.simplelauncher.launch.AppActions
import io.github.simplelauncher.layout.LayoutCleaner
import io.github.simplelauncher.layout.LayoutConfig
import io.github.simplelauncher.layout.LayoutRepository
import io.github.simplelauncher.layout.LayoutSettingsWriter
import io.github.simplelauncher.layout.db.ALL_MIGRATIONS
import io.github.simplelauncher.layout.db.LauncherDatabase
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import io.github.simplelauncher.gestures.GestureBindings
import io.github.simplelauncher.settings.Appearance
import io.github.simplelauncher.settings.SearchSettings
import io.github.simplelauncher.settings.SettingsRepository
import io.github.simplelauncher.settings.settingsDataStore
import io.github.simplelauncher.system.AndroidStatusBarPanels
import io.github.simplelauncher.system.LauncherAccessibilityService
import io.github.simplelauncher.system.SystemActions
import io.github.simplelauncher.widget.AndroidWidgets
import io.github.simplelauncher.widget.CellSize
import io.github.simplelauncher.widget.LauncherWidgetHost
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import io.github.simplelauncher.backup.BackupManager
import io.github.simplelauncher.backup.PendingSettings
import io.github.simplelauncher.backup.SnapshotStore
import io.github.simplelauncher.backup.androidProfileMap
import io.github.simplelauncher.backup.layoutConfigFlow
import io.github.simplelauncher.nova.NovaBackupReader

/** Manual dependency container, one per process. */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val launcherApps: LauncherApps = context.getSystemService(LauncherApps::class.java)
    val pins = PinnedShortcuts(context, launcherApps)
    val browsers = Browsers(context)
    val engineLauncher = AndroidEngineLauncher(context)
    val contacts: ContactsSource = AndroidContacts(context)
    val appSource = LauncherAppsSource(context, pins, browsers)
    val appActions = AppActions(context, launcherApps, pins, browsers)
    val database: LauncherDatabase =
        Room.databaseBuilder(context, LauncherDatabase::class.java, "launcher.db")
            .addMigrations(*ALL_MIGRATIONS)
            .build()
    val customizations = CustomizationRepository(database)
    val appRepository = AppRepository(appSource, appScope, Dispatchers.IO, customizations.all)
    val iconFiles = CustomIconFiles(File(context.filesDir, "icons"))

    /** Held while an image is saved and until its row is stored, and by the sweep, so the sweep never takes it. */
    val iconFilesLock = Mutex()

    /** The one settings DataStore of this process; both activities share it. */
    val settings = SettingsRepository(
        settingsDataStore(CoroutineScope(appScope.coroutineContext + Dispatchers.IO)) {
            context.preferencesDataStoreFile("settings")
        },
    )

    /** Launches for the drawer's recent/frequent row, in their own file; recorded only while the row is on. */
    val launchHistory = LaunchHistoryRepository(
        settingsDataStore(CoroutineScope(appScope.coroutineContext + Dispatchers.IO)) {
            File(context.filesDir, "datastore/usage.preferences_pb")
        },
    )

    /** An interrupted import's settings, finished before the layout reads its grid. */
    private val pendingSettings = PendingSettings(File(context.filesDir, "backups/pending-settings.json"))

    /** The home grid and dock size; null until the settings have been read (layout writes wait for it). */
    val layoutConfig: StateFlow<LayoutConfig?> =
        layoutConfigFlow(pendingSettings, settings) { id, rows -> SnapshotStore(database).holdsImport(id, rows) }
            .stateIn(appScope, SharingStarted.Eagerly, null)
    val layoutRepository = LayoutRepository(database, layoutConfig)

    /** True once the settings have been read (home waits for it, so it never shows the default grid first). */
    val settingsLoaded: StateFlow<Boolean> = layoutConfig.map { it != null }.stateIn(appScope, SharingStarted.Eagerly, false)

    /** Grid and dock size changes: they move items, so they go through here, one at a time. */
    val layoutSettings = LayoutSettingsWriter(layoutRepository, settings) { appearance.value.general.defaultPage }
    val gestureBindings: StateFlow<GestureBindings> =
        settings.gestures.stateIn(appScope, SharingStarted.Eagerly, GestureBindings.DEFAULT)

    /** Icon and label settings, applied live on home and in the drawer. */
    val appearance: StateFlow<Appearance> = settings.appearance.stateIn(appScope, SharingStarted.Eagerly, Appearance())
    val search: StateFlow<SearchSettings> = settings.search.stateIn(appScope, SharingStarted.Eagerly, SearchSettings())
    val iconPacks = IconPacks(context)
    val iconCache = IconCache(
        density = context.resources.displayMetrics.density,
        packs = iconPacks,
        files = iconFiles,
        settings = settings.appearance.map { it.icons }.stateIn(appScope, SharingStarted.Eagerly, null),
        overrides = customizations.all.stateIn(appScope, SharingStarted.Eagerly, null),
        scope = appScope,
        system = AndroidSystemIcons(context, launcherApps, pins),
    )
    val systemActions = SystemActions({ LauncherAccessibilityService.instance }, AndroidStatusBarPanels(context))

    /** The home grid's cell size in dp, set by the home screen once measured. */
    val cellSize = MutableStateFlow<CellSize?>(null)
    val widgetHost = LauncherWidgetHost(context)
    val widgets = AndroidWidgets(context, widgetHost) { cellSize.value }

    /** Export and import of the whole setup (Settings → Backup). */
    val backup = BackupManager(
        store = SnapshotStore(database),
        settings = settings,
        iconFiles = iconFiles,
        backupsDir = File(context.filesDir, "backups"),
        pending = pendingSettings,
        iconFilesLock = iconFilesLock,
        writer = layoutSettings,
        profiles = { androidProfileMap(context) },
        presence = { key -> appSource.presence(key) },
        widgetPresence = { provider -> widgets.presence(provider) },
        packInstalled = { pkg -> runCatching { iconPacks.installed().any { it.packageName == pkg } }.getOrDefault(true) },
        appVersion = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty(),
        novaReader = NovaBackupReader(File(context.cacheDir, "nova-import")),
    )

    init {
        appActions.onLaunched = { key ->
            if (appearance.value.drawer.row != DrawerRow.OFF) appScope.launch { launchHistory.record(key) }
        }
        appScope.launch {
            // Repairs a layout that doesn't fit the stored grid (a crash between fitting and saving, a
            // restore), at start and whenever the stored grid changes; a no-op when everything fits.
            layoutConfig.filterNotNull().collect { config ->
                runCatching { layoutRepository.fitTo(config, appearance.value.general.defaultPage) }
            }
        }
        appScope.launch { launchHistory.clearWhenOff(settings.appearance.map { it.drawer.row }) }
        LayoutCleaner(
            appSource,
            layoutRepository,
            appScope,
            widgetPresence = widgets::presence,
            providerChanges = widgetHost.providerChanges,
        ).start()
        // Images left behind by a crash between saving one and storing its name.
        appScope.launch { backup.sweepUnusedIcons() }
        appScope.launch {
            layoutRepository.deletedFolderFiles.collect { name -> withContext(Dispatchers.IO) { runCatching { iconFiles.delete(name) } } }
        }
        CustomizationCleaner(appSource, customizations, appScope) { iconFiles.delete(it) }.start()
        appScope.launch {
            appSource.changes().collect { pkg -> if (pkg != null) iconCache.onPackageChanged(pkg) else iconCache.clear() }
        }
    }
}
