package io.github.simplelauncher.apps

/** An app's own icon, chosen by the user instead of the global icon pack's or the system's. */
sealed interface IconOverride {
    /** A drawable from an installed icon pack. */
    data class Pack(val packageName: String, val drawable: String) : IconOverride

    /** An image the user picked, stored as [file] in the app-private icons folder. */
    data class Image(val file: String) : IconOverride
}

/** What the user changed about one app: its name, its icon, and whether the drawer hides it. */
data class AppCustomization(
    val key: AppKey,
    val label: String? = null,
    val icon: IconOverride? = null,
    val hidden: Boolean = false,
)
