package com.sayto.gtastudio.data.history

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "recent_activities")
data class RecentActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val actionKey: String,
    val targetName: String,
    val moduleName: String?,
    val timestampMillis: Long,
    val statusName: String,
    val details: String?
)

@Entity(tableName = "recent_projects")
data class RecentProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val uriString: String,
    val moduleName: String,
    val extension: String,
    val sizeBytes: Long,
    val openedAtMillis: Long
)

@Dao
interface ActivityDao {
    @Query("SELECT * FROM recent_activities ORDER BY timestampMillis DESC LIMIT 40")
    fun observeRecentActivities(): Flow<List<RecentActivityEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActivity(item: RecentActivityEntity)

    @Query("DELETE FROM recent_activities")
    suspend fun clearActivities()

    @Query("SELECT * FROM recent_projects ORDER BY openedAtMillis DESC LIMIT 20")
    fun observeRecentProjects(): Flow<List<RecentProjectEntity>>

    @Query("DELETE FROM recent_projects WHERE uriString = :uriString AND moduleName = :moduleName")
    suspend fun deleteProjectByUriAndModule(uriString: String, moduleName: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecentProject(item: RecentProjectEntity)

    @Query("DELETE FROM recent_projects")
    suspend fun clearProjects()
}
