package io.github.simplelauncher.layout.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A folder's own settings. [id] equals the folder row's `home_items.id`. */
@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey val id: Long,
    val name: String,
    /** "NONE", "FIRST_APP" or "APP" (then [swipeEntryId] names the app). Unknown values read as FIRST_APP. */
    val swipeAction: String,
    val swipeEntryId: Long?,
    val coverMode: Boolean,
    /** A custom icon: [iconPack] + [iconDrawable] (an icon pack drawable), or [iconFile] (an image in filesDir/icons). */
    val iconPack: String? = null,
    val iconDrawable: String? = null,
    val iconFile: String? = null,
)
