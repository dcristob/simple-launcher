package io.github.simplelauncher.icons

import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.apps.IconOverride

/** Where an app's icon can come from. */
sealed interface IconSource {
    /** A custom image in the app-private icons folder. */
    data class File(val name: String) : IconSource

    /** A drawable of an installed icon pack. */
    data class PackDrawable(val packageName: String, val drawable: String) : IconSource

    /** The app's own icon, dressed with [wrapWith]'s back/mask/upon/scale when not null. */
    data class System(val wrapWith: String?) : IconSource
}

/**
 * The sources to try for [key]'s icon, best first: its own override, the global pack's drawable
 * for it, then the system icon (always last, so there is always something to show). [globalFilter]
 * is null when the global pack can't be read (for example it was just uninstalled).
 */
fun iconSources(key: AppKey, override: IconOverride?, globalPack: String?, globalFilter: AppFilter?): List<IconSource> = buildList {
    when (override) {
        is IconOverride.Image -> add(IconSource.File(override.file))
        is IconOverride.Pack -> add(IconSource.PackDrawable(override.packageName, override.drawable))
        null -> Unit
    }
    if (globalPack != null && globalFilter != null) {
        globalFilter.drawableFor(key.packageName, key.className)?.let { add(IconSource.PackDrawable(globalPack, it)) }
    }
    val wrap = globalPack?.takeIf { globalFilter != null && globalFilter.backs.isNotEmpty() }
    add(IconSource.System(wrap))
}
