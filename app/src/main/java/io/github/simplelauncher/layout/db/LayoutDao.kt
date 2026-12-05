package io.github.simplelauncher.layout.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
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
}
