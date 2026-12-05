package io.github.simplelauncher.layout.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v1 → v2: folders. `home_items` gains `kind` and `folderId`, and its app columns become nullable,
 * which SQLite can only do by rebuilding the table. Ids are copied as they are, so nothing that
 * refers to a row changes. The SQL is copied from schemas/…/2.json.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `home_items_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`container` TEXT NOT NULL, `page` INTEGER NOT NULL, `x` INTEGER NOT NULL, `y` INTEGER NOT NULL, " +
                "`spanX` INTEGER NOT NULL, `spanY` INTEGER NOT NULL, `kind` TEXT NOT NULL, `appKey` TEXT, " +
                "`packageName` TEXT, `userSerial` INTEGER, `folderId` INTEGER)",
        )
        db.execSQL(
            "INSERT INTO home_items_new (id, container, page, x, y, spanX, spanY, kind, appKey, packageName, userSerial, folderId) " +
                "SELECT id, container, page, x, y, spanX, spanY, 'APP', appKey, packageName, userSerial, NULL FROM home_items",
        )
        db.execSQL("DROP TABLE home_items")
        db.execSQL("ALTER TABLE home_items_new RENAME TO home_items")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_home_items_container_page_x_y` ON `home_items` (`container`, `page`, `x`, `y`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_home_items_packageName_userSerial` ON `home_items` (`packageName`, `userSerial`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_home_items_folderId` ON `home_items` (`folderId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `folders` (`id` INTEGER NOT NULL, `name` TEXT NOT NULL, " +
                "`swipeAction` TEXT NOT NULL, `swipeEntryId` INTEGER, `coverMode` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
    }
}

/** Every migration, in order. Production and tests use this same list. */
val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2)
