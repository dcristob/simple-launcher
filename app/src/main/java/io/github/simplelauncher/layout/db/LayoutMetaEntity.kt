package io.github.simplelauncher.layout.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Single-row table (id = 0) holding layout-wide values. */
@Entity(tableName = "layout_meta")
data class LayoutMetaEntity(
    @PrimaryKey val id: Int = 0,
    val pageCount: Int = 1,
)
