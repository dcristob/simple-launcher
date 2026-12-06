package io.github.simplelauncher.layout.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LayoutDao {
    @Query("SELECT * FROM home_items ORDER BY container, page, y, x")
    fun observeItems(): Flow<List<HomeItemEntity>>

    @Query("SELECT * FROM home_items")
    suspend fun allItems(): List<HomeItemEntity>

    @Insert
    suspend fun insert(item: HomeItemEntity): Long

    @Query("UPDATE home_items SET container = :container, page = :page, x = :x, y = :y WHERE id = :id")
    suspend fun move(id: Long, container: String, page: Int, x: Int, y: Int)

    @Query("UPDATE home_items SET appKey = :appKey, packageName = :packageName, userSerial = :userSerial WHERE id = :id")
    suspend fun updateApp(id: Long, appKey: String, packageName: String, userSerial: Long)

    @Query("DELETE FROM home_items WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM home_items WHERE packageName = :packageName AND userSerial = :userSerial")
    suspend fun deletePackage(packageName: String, userSerial: Long)

    @Query("SELECT pageCount FROM layout_meta WHERE id = 0")
    fun observePageCount(): Flow<Int?>

    @Query("SELECT pageCount FROM layout_meta WHERE id = 0")
    suspend fun pageCount(): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putMeta(meta: LayoutMetaEntity)

    @Query("SELECT * FROM folders")
    fun observeFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders")
    suspend fun allFolders(): List<FolderEntity>

    @Insert
    suspend fun insertFolder(folder: FolderEntity)

    @Update
    suspend fun updateFolder(folder: FolderEntity)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deleteFolder(id: Long)

    @Query("UPDATE home_items SET folderId = :folderId WHERE id = :id")
    suspend fun setFolder(id: Long, folderId: Long?)

    @Query("DELETE FROM home_items WHERE container = 'FOLDER' AND folderId = :folderId")
    suspend fun deleteFolderEntries(folderId: Long)

    @Query("UPDATE home_items SET x = :x, y = :y, spanX = :spanX, spanY = :spanY WHERE id = :id")
    suspend fun setArea(id: Long, x: Int, y: Int, spanX: Int, spanY: Int)

    @Query("UPDATE home_items SET appWidgetId = :appWidgetId WHERE id = :id")
    suspend fun setWidgetId(id: Long, appWidgetId: Int)

    @Query("SELECT appWidgetId FROM home_items WHERE kind = 'WIDGET' AND appWidgetId IS NOT NULL")
    fun observeWidgetIds(): Flow<List<Int>>

    @Query("SELECT appWidgetId FROM home_items WHERE kind = 'WIDGET' AND appWidgetId IS NOT NULL")
    suspend fun widgetIds(): List<Int>

    @Query("UPDATE home_items SET x = :x WHERE id = :id")
    suspend fun setRank(id: Long, x: Int)

    @Query("DELETE FROM home_items")
    suspend fun clearItems()

    @Query("DELETE FROM folders")
    suspend fun clearFolders()

    @Query("DELETE FROM layout_meta")
    suspend fun clearMeta()

    @Insert
    suspend fun insertAll(items: List<HomeItemEntity>)

    @Insert
    suspend fun insertFolders(folders: List<FolderEntity>)

    @Query("SELECT COUNT(*) FROM home_items WHERE id < :id")
    suspend fun countBelow(id: Long): Int

    @Query("SELECT MAX(id) FROM home_items")
    suspend fun maxItemId(): Long?
}
