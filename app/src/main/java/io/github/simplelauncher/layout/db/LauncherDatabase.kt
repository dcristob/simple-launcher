package io.github.simplelauncher.layout.db

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * The user's home layout and per-app customizations. Never use destructive migrations: losing the layout is an anti-goal.
 * Every schema change needs an explicit migration and a test.
 */
@Database(
    entities = [HomeItemEntity::class, LayoutMetaEntity::class, FolderEntity::class, AppCustomizationEntity::class],
    version = 5,
    exportSchema = true,
)
abstract class LauncherDatabase : RoomDatabase() {
    abstract fun layoutDao(): LayoutDao
    abstract fun customizationDao(): CustomizationDao
}
