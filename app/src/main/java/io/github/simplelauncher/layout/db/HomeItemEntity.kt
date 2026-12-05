package io.github.simplelauncher.layout.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One layout row: an app or a folder on the home screen or dock, or an app inside a folder
 * (`container = "FOLDER"`, [folderId] = the folder row's id, [x] = position in the folder).
 */
@Entity(
    tableName = "home_items",
    indices = [Index("container", "page", "x", "y"), Index("packageName", "userSerial"), Index("folderId")],
)
data class HomeItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val container: String,
    val page: Int,
    val x: Int,
    val y: Int,
    val spanX: Int = 1,
    val spanY: Int = 1,
    /** "APP", "FOLDER" or "WIDGET". */
    val kind: String = KIND_APP,
    /** `AppKey.flatten()`; null exactly when [kind] is FOLDER or WIDGET. */
    val appKey: String?,
    /** Denormalized from [appKey] (a widget: its provider's package and user) for the uninstall query. */
    val packageName: String?,
    val userSerial: Long?,
    /** Set exactly when [container] is "FOLDER". */
    val folderId: Long? = null,
    /** A widget's host ID; null on a widget row means "needs setup". */
    val appWidgetId: Int? = null,
    /** A widget's provider, `ComponentName.flattenToString()` form ("pkg/cls"). */
    val widgetProvider: String? = null,
) {
    companion object {
        const val KIND_APP = "APP"
        const val KIND_FOLDER = "FOLDER"
        const val KIND_WIDGET = "WIDGET"
    }
}
