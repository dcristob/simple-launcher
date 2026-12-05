package io.github.simplelauncher.layout

import io.github.simplelauncher.apps.AppKey

/** Whether a layout entry's app still exists, as far as the system can tell right now. */
sealed interface AppPresence {
    data object Present : AppPresence
    /** Uninstalled for that user, or the user profile is gone: the entry should be deleted. */
    data object Missing : AppPresence
    /** Still installed, but its launcher activity changed (e.g. renamed): point the entry at [to]. */
    data class Moved(val to: AppKey) : AppPresence
    /** Can't tell (paused work profile, unmounted storage, disabled): keep the entry as it is. */
    data object Unknown : AppPresence
}
