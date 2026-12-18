package com.sayto.gtastudio.domain.repositories

import com.sayto.gtastudio.domain.models.ActivityStatus
import com.sayto.gtastudio.domain.models.RecentActivityItem
import com.sayto.gtastudio.domain.models.RecentProjectEntry
import com.sayto.gtastudio.domain.models.StudioModule
import kotlinx.coroutines.flow.Flow

interface ActivityHistoryRepository {
    val recentActivitiesFlow: Flow<List<RecentActivityItem>>
    val recentProjectsFlow: Flow<List<RecentProjectEntry>>

    suspend fun recordActivity(
        actionKey: String,
        targetName: String,
        module: StudioModule?,
        status: ActivityStatus,
        details: String? = null
    )

    suspend fun recordRecentProject(entry: RecentProjectEntry)
    suspend fun clearAllActivities()
    suspend fun clearRecentProjects()
}
