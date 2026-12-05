package io.github.simplelauncher

import android.content.Context
import android.content.pm.LauncherApps
import io.github.simplelauncher.apps.AppRepository
import io.github.simplelauncher.apps.LauncherAppsSource
import io.github.simplelauncher.icons.IconCache
import io.github.simplelauncher.launch.AppActions
import io.github.simplelauncher.layout.LayoutCleaner
import io.github.simplelauncher.layout.LayoutRepository
import io.github.simplelauncher.layout.db.ALL_MIGRATIONS
import io.github.simplelauncher.layout.db.LauncherDatabase
import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Manual dependency container, one per process. */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val launcherApps: LauncherApps = context.getSystemService(LauncherApps::class.java)
    val appSource = LauncherAppsSource(context)
    val appRepository = AppRepository(appSource, appScope, Dispatchers.IO)
    val iconCache = IconCache(context, launcherApps)
    val appActions = AppActions(context, launcherApps)
    val database: LauncherDatabase =
        Room.databaseBuilder(context, LauncherDatabase::class.java, "launcher.db")
            .addMigrations(*ALL_MIGRATIONS)
            .build()
    val layoutRepository = LayoutRepository(database)

    init {
        LayoutCleaner(appSource, layoutRepository, appScope).start()
        appScope.launch {
            appSource.changes().collect { pkg -> if (pkg != null) iconCache.invalidate(pkg) else iconCache.clear() }
        }
    }
}
