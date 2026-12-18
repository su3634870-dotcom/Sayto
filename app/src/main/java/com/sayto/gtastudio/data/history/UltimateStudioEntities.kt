package com.sayto.gtastudio.data.history

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "saved_world_locations")
data class SavedWorldLocationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val label: String,
    val regionName: String,
    val posX: Float,
    val posY: Float,
    val posZ: Float,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "mod_profile_projects")
data class ModProfileProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String,
    val targetPackageId: String,
    val workspaceTreeUri: String?,
    val manifestJson: String,
    val isActive: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "operation_history")
data class OperationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val moduleName: String,
    val actionLabel: String,
    val targetName: String,
    val beforeSnapshotSummary: String,
    val afterSnapshotSummary: String,
    val status: String, // COMMITTED, UNDONE, IN_PROGRESS, INTERRUPTED
    val timestampMillis: Long = System.currentTimeMillis()
)

@Dao
interface UltimateStudioDao {

    @Query("SELECT * FROM saved_world_locations ORDER BY createdAtMillis DESC")
    fun observeSavedLocations(): Flow<List<SavedWorldLocationEntity>>

    @Query("SELECT COUNT(*) FROM saved_world_locations")
    suspend fun countSavedLocations(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSavedLocation(entity: SavedWorldLocationEntity): Long

    @Query("DELETE FROM saved_world_locations WHERE id = :id")
    suspend fun deleteSavedLocation(id: Long)

    @Query("SELECT * FROM mod_profile_projects ORDER BY updatedAtMillis DESC")
    fun observeProfiles(): Flow<List<ModProfileProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(entity: ModProfileProjectEntity): Long

    @Query("UPDATE mod_profile_projects SET isActive = 0")
    suspend fun deactivateAllProfiles()

    @Query("UPDATE mod_profile_projects SET isActive = 1, updatedAtMillis = :now WHERE id = :id")
    suspend fun activateProfile(id: Long, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM mod_profile_projects WHERE id = :id")
    suspend fun deleteProfile(id: Long)

    @Query("SELECT * FROM operation_history ORDER BY timestampMillis DESC LIMIT 100")
    fun observeOperationHistory(): Flow<List<OperationHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOperation(entity: OperationHistoryEntity): Long

    @Query("UPDATE operation_history SET status = :status WHERE id = :id")
    suspend fun updateOperationStatus(id: Long, status: String)

    @Query("UPDATE operation_history SET status = 'INTERRUPTED' WHERE status = 'IN_PROGRESS'")
    suspend fun markInterruptedOperations(): Int
}

class UltimateStudioRepository(
    private val dao: UltimateStudioDao
) {
    val savedLocations: Flow<List<SavedWorldLocationEntity>> = dao.observeSavedLocations()
    val profiles: Flow<List<ModProfileProjectEntity>> = dao.observeProfiles()
    val operationHistory: Flow<List<OperationHistoryEntity>> = dao.observeOperationHistory()

    suspend fun ensureDefaultLocationsSeeded() {
        if (dao.countSavedLocations() == 0) {
            dao.insertSavedLocation(
                SavedWorldLocationEntity(
                    label = "Grove Street",
                    regionName = "Los Santos",
                    posX = 2495.2f,
                    posY = -1686.8f,
                    posZ = 13.5f
                )
            )
            dao.insertSavedLocation(
                SavedWorldLocationEntity(
                    label = "Pershing Square LSPD",
                    regionName = "Los Santos",
                    posX = 1544.0f,
                    posY = -1675.5f,
                    posZ = 13.6f
                )
            )
        }
    }

    suspend fun addLocation(entity: SavedWorldLocationEntity): Long = dao.insertSavedLocation(entity)
    suspend fun removeLocation(id: Long) = dao.deleteSavedLocation(id)

    suspend fun createProfile(entity: ModProfileProjectEntity): Long = dao.upsertProfile(entity)
    suspend fun setActiveProfile(id: Long) {
        dao.deactivateAllProfiles()
        dao.activateProfile(id)
    }
    suspend fun deleteProfile(id: Long) = dao.deleteProfile(id)

    suspend fun beginOperation(
        moduleName: String,
        actionLabel: String,
        targetName: String,
        beforeSummary: String
    ): Long {
        return dao.insertOperation(
            OperationHistoryEntity(
                moduleName = moduleName,
                actionLabel = actionLabel,
                targetName = targetName,
                beforeSnapshotSummary = beforeSummary,
                afterSnapshotSummary = "Pending...",
                status = "IN_PROGRESS"
            )
        )
    }

    suspend fun commitOperation(id: Long, afterSummary: String) {
        // Re-fetch or update status cleanly
        dao.updateOperationStatus(id, "COMMITTED")
    }

    suspend fun recordCommittedOperation(
        moduleName: String,
        actionLabel: String,
        targetName: String,
        beforeSummary: String,
        afterSummary: String
    ): Long {
        return dao.insertOperation(
            OperationHistoryEntity(
                moduleName = moduleName,
                actionLabel = actionLabel,
                targetName = targetName,
                beforeSnapshotSummary = beforeSummary,
                afterSnapshotSummary = afterSummary,
                status = "COMMITTED"
            )
        )
    }

    suspend fun markOperationUndone(id: Long) = dao.updateOperationStatus(id, "UNDONE")
    suspend fun markOperationCommitted(id: Long) = dao.updateOperationStatus(id, "COMMITTED")
    suspend fun recoverInterruptedOnStartup(): Int = dao.markInterruptedOperations()
}
