package io.github.simplelauncher

import android.content.Context
import android.content.pm.LauncherApps
import io.github.simplelauncher.apps.AppRepository
import io.github.simplelauncher.apps.CustomIconFiles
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
import io.github.simplelauncher.layout.LayoutRepository
import io.github.simplelauncher.layout.db.ALL_MIGRATIONS
import io.github.simplelauncher.layout.db.LauncherDatabase
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import io.github.simplelauncher.gestures.GestureBindings
import io.github.simplelauncher.settings.Appearance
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Manual dependency container, one per process. */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val launcherApps: LauncherApps = context.getSystemService(LauncherApps::class.java)
    val appSource = LauncherAppsSource(context)
    val appActions = AppActions(context, launcherApps)
    val database: LauncherDatabase =
        Room.databaseBuilder(context, LauncherDatabase::class.java, "launcher.db")
            .addMigrations(*ALL_MIGRATIONS)
            .build()
    val layoutRepository = LayoutRepository(database)
    val customizations = CustomizationRepository(database)
    val appRepository = AppRepository(appSource, appScope, Dispatchers.IO, customizations.all)
    val iconFiles = CustomIconFiles(File(context.filesDir, "icons"))

    /** The one settings DataStore of this process; both activities share it. */
    val settings = SettingsRepository(
        settingsDataStore(CoroutineScope(appScope.coroutineContext + Dispatchers.IO)) {
            context.preferencesDataStoreFile("settings")
        },
    )
    val gestureBindings: StateFlow<GestureBindings> =
        settings.gestures.stateIn(appScope, SharingStarted.Eagerly, GestureBindings.DEFAULT)

    /** Icon and label settings, applied live on home and in the drawer. */
    val appearance: StateFlow<Appearance> = settings.appearance.stateIn(appScope, SharingStarted.Eagerly, Appearance())
    val iconPacks = IconPacks(context)
    val iconCache = IconCache(
        density = context.resources.displayMetrics.density,
        packs = iconPacks,
        files = iconFiles,
        settings = settings.appearance.map { it.icons }.stateIn(appScope, SharingStarted.Eagerly, null),
        overrides = customizations.all.stateIn(appScope, SharingStarted.Eagerly, null),
        scope = appScope,
        system = AndroidSystemIcons(context, launcherApps),
    )
    val systemActions = SystemActions({ LauncherAccessibilityService.instance }, AndroidStatusBarPanels(context))

    /** The home grid's cell size in dp, set by the home screen once measured. */
    val cellSize = MutableStateFlow<CellSize?>(null)
    val widgetHost = LauncherWidgetHost(context)
    val widgets = AndroidWidgets(context, widgetHost) { cellSize.value }

    init {
        LayoutCleaner(
            appSource,
            layoutRepository,
            appScope,
            widgetPresence = widgets::presence,
            providerChanges = widgetHost.providerChanges,
        ).start()
        appScope.launch(Dispatchers.IO) {
            // Images left behind by a crash between saving one and storing its name.
            runCatching { iconFiles.sweep(customizations.imageFiles()) }
        }
        appScope.launch {
            appSource.removals().collect { removal ->
                runCatching {
                    customizations.removePackage(removal.packageName, removal.userSerial)
                        .forEach { withContext(Dispatchers.IO) { iconFiles.delete(it) } }
                }
            }
        }
        appScope.launch {
            appSource.changes().collect { pkg -> if (pkg != null) iconCache.onPackageChanged(pkg) else iconCache.clear() }
        }
    }
}
