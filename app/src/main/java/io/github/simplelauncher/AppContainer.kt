package io.github.simplelauncher

import android.content.Context
import android.content.pm.LauncherApps
import io.github.simplelauncher.apps.AppRepository
import io.github.simplelauncher.apps.LauncherAppsSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Manual dependency container, one per process. */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val launcherApps: LauncherApps = context.getSystemService(LauncherApps::class.java)
    val appSource = LauncherAppsSource(context)
    val appRepository = AppRepository(appSource, appScope, Dispatchers.IO)
}
