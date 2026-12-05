package io.github.simplelauncher.layout.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Per-app customization, keyed by `AppKey.flatten()`. A row with nothing set is deleted rather than
 * kept. [iconPack] and [iconDrawable] are set together (an icon-pack override); [iconFile] is a bare
 * file name in the app-private icons folder.
 */
@Entity(tableName = "app_customizations", indices = [Index("packageName", "userSerial")])
data class AppCustomizationEntity(
    @PrimaryKey val appKey: String,
    /** Denormalized from [appKey] for the uninstall query. */
    val packageName: String,
    val userSerial: Long,
    val label: String? = null,
    val iconPack: String? = null,
    val iconDrawable: String? = null,
    val iconFile: String? = null,
    val hidden: Boolean = false,
)
