package io.github.simplelauncher.backup

import io.github.simplelauncher.layout.Container

/**
 * The portable form of the launcher's setup, as `backup.json` holds it. Nothing in it is specific to
 * one install: no row ids, no widget host IDs, no user serials (apps name their profile by kind).
 */
data class Backup(
    val createdAt: Long,
    val appVersion: String,
    val pageCount: Int,
    val items: List<BackupItem>,
    val customizations: List<BackupCustomization>,
    /** The stored settings, by DataStore key name. */
    val settings: Map<String, SettingValue>,
)

/** Which of the device's user profiles an app belongs to. Serials differ between installs; kinds don't. */
enum class ProfileKind { PERSONAL, WORK, PRIVATE }

data class AppRef(val packageName: String, val className: String, val profile: ProfileKind)

sealed interface BackupIcon {
    data class Pack(val packageName: String, val drawable: String) : BackupIcon

    /** An image in the archive's `icons/` folder. */
    data class Image(val file: String) : BackupIcon
}

/** A folder's swipe-up action. [App] points into the folder's own apps by position. */
sealed interface BackupSwipe {
    data object None : BackupSwipe
    data object FirstApp : BackupSwipe
    data class App(val index: Int) : BackupSwipe

    /** A global action, as an `ActionCodec` token (never an app token: see [LaunchApp]). */
    data class Action(val token: String) : BackupSwipe
    data class LaunchApp(val app: AppRef) : BackupSwipe
}

/** A home or dock item. [container] is DESKTOP or DOCK; folder contents are nested in [Folder]. */
sealed interface BackupItem {
    val container: Container
    val page: Int
    val x: Int
    val y: Int

    data class App(
        override val container: Container,
        override val page: Int,
        override val x: Int,
        override val y: Int,
        val app: AppRef,
    ) : BackupItem

    data class Folder(
        override val container: Container,
        override val page: Int,
        override val x: Int,
        override val y: Int,
        val name: String,
        val coverMode: Boolean,
        val swipe: BackupSwipe,
        val icon: BackupIcon?,
        val apps: List<AppRef>,
    ) : BackupItem

    data class Widget(
        override val container: Container,
        override val page: Int,
        override val x: Int,
        override val y: Int,
        val spanX: Int,
        val spanY: Int,
        val provider: AppRef,
    ) : BackupItem
}

data class BackupCustomization(val app: AppRef, val label: String?, val icon: BackupIcon?, val hidden: Boolean)

/** A stored setting's value, typed as DataStore stores it. [App] is a gesture bound to an app. */
sealed interface SettingValue {
    data class Int(val value: kotlin.Int) : SettingValue
    data class Long(val value: kotlin.Long) : SettingValue
    data class Bool(val value: Boolean) : SettingValue
    data class Str(val value: String) : SettingValue
    data class App(val value: AppRef) : SettingValue
}

enum class BackupError { NOT_A_BACKUP, DAMAGED, TOO_NEW, TOO_LARGE, READ_FAILED, SAVE_CURRENT_FAILED, WRITE_FAILED }

class BackupException(val error: BackupError, cause: Throwable? = null) : Exception(error.name, cause)
