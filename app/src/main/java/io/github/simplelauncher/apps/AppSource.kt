package io.github.simplelauncher.apps

import kotlinx.coroutines.flow.Flow

/** Where launchable apps come from. Abstracted so the app list logic is testable on the JVM. */
interface AppSource {
    /** Every launchable activity across all user profiles. Blocking; call off the main thread. */
    fun loadApps(): List<AppInfo>

    /**
     * Emits whenever the set of apps may have changed: the changed package name, or null for a bulk
     * change (for example a work profile being turned on or off).
     */
    fun changes(): Flow<String?>
}
