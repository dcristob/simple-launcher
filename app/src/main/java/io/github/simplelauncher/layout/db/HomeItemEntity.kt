package io.github.simplelauncher.layout.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "home_items",
    indices = [Index("container", "page", "x", "y"), Index("packageName", "userSerial")],
)
data class HomeItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val container: String,
    val page: Int,
    val x: Int,
    val y: Int,
    val spanX: Int = 1,
    val spanY: Int = 1,
    /** `AppKey.flatten()`. */
    val appKey: String,
    /** Denormalized from [appKey] for the uninstall query. */
    val packageName: String,
    val userSerial: Long,
)
