package com.sayto.gtastudio.data.history

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "mod_library")
data class ModLibraryEntity(
    @PrimaryKey val id: String,
    val modName: String,
    val category: String,
    val sourceKind: String,
    val sourceLabel: String,
    val method: String,
    val destinationSummary: String,
    val fileCount: Int,
    val totalSizeBytes: Long,
    val latestStatus: String,
    val updatedAtMillis: Long,
    val latestHistoryId: Long?
)

@Entity(tableName = "mod_install_history")
data class ModInstallHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val modId: String,
    val modName: String,
    val category: String,
    val method: String,
    val destinationSummary: String,
    val overallStatus: String,
    val installedCount: Int,
    val skippedCount: Int,
    val failedCount: Int,
    val fileManifestSummary: String,
    val failureDetails: String?,
    val timestampMillis: Long
)

@Dao
interface ModLibraryDao {
    @Query("SELECT * FROM mod_library ORDER BY updatedAtMillis DESC")
    fun observeLibraryEntries(): Flow<List<ModLibraryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLibraryEntry(entry: ModLibraryEntity)

    @Query("DELETE FROM mod_library WHERE id = :id")
    suspend fun deleteLibraryEntry(id: String)

    @Query("SELECT * FROM mod_install_history ORDER BY timestampMillis DESC LIMIT 100")
    fun observeInstallHistory(): Flow<List<ModInstallHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistoryRecord(record: ModInstallHistoryEntity): Long

    @Query("DELETE FROM mod_install_history")
    suspend fun clearInstallHistory()
}
