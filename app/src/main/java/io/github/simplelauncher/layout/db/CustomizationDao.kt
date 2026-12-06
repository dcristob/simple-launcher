package io.github.simplelauncher.layout.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomizationDao {
    @Query("SELECT * FROM app_customizations")
    fun observeAll(): Flow<List<AppCustomizationEntity>>

    @Query("SELECT * FROM app_customizations")
    suspend fun allRows(): List<AppCustomizationEntity>

    @Query("SELECT * FROM app_customizations WHERE appKey = :appKey")
    suspend fun get(appKey: String): AppCustomizationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(row: AppCustomizationEntity)

    @Query("DELETE FROM app_customizations WHERE appKey = :appKey")
    suspend fun delete(appKey: String)

    @Query("SELECT * FROM app_customizations WHERE packageName = :packageName AND userSerial = :userSerial")
    suspend fun forPackage(packageName: String, userSerial: Long): List<AppCustomizationEntity>

    @Query("DELETE FROM app_customizations WHERE packageName = :packageName AND userSerial = :userSerial")
    suspend fun deletePackage(packageName: String, userSerial: Long)

    @Query("SELECT iconFile FROM app_customizations WHERE iconFile IS NOT NULL")
    suspend fun iconFiles(): List<String>

    @Query("DELETE FROM app_customizations")
    suspend fun clear()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putAll(rows: List<AppCustomizationEntity>)
}
