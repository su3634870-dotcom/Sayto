package com.sayto.gtastudio.data.history

import com.sayto.gtastudio.domain.models.ActivityStatus
import com.sayto.gtastudio.domain.models.RecentActivityItem
import com.sayto.gtastudio.domain.models.RecentProjectEntry
import com.sayto.gtastudio.domain.models.StudioModule
import com.sayto.gtastudio.domain.repositories.ActivityHistoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomActivityHistoryRepository(
    private val dao: ActivityDao
) : ActivityHistoryRepository {

    override val recentActivitiesFlow: Flow<List<RecentActivityItem>> =
        dao.observeRecentActivities().map { rows ->
            rows.map { entity ->
                RecentActivityItem(
                    id = entity.id,
                    actionKey = entity.actionKey,
                    targetName = entity.targetName,
                    module = entity.moduleName?.let { runCatching { StudioModule.valueOf(it) }.getOrNull() },
                    timestampMillis = entity.timestampMillis,
                    status = runCatching { ActivityStatus.valueOf(entity.statusName) }
                        .getOrDefault(ActivityStatus.INFO),
                    details = entity.details
                )
            }
        }

    override val recentProjectsFlow: Flow<List<RecentProjectEntry>> =
        dao.observeRecentProjects().map { rows ->
            rows.mapNotNull { entity ->
                val module = runCatching { StudioModule.valueOf(entity.moduleName) }.getOrNull()
                    ?: return@mapNotNull null
                RecentProjectEntry(
                    id = entity.id,
                    name = entity.name,
                    uriString = entity.uriString,
                    module = module,
                    extension = entity.extension,
                    sizeBytes = entity.sizeBytes,
                    openedAtMillis = entity.openedAtMillis
                )
            }
        }

    override suspend fun recordActivity(
        actionKey: String,
        targetName: String,
        module: StudioModule?,
        status: ActivityStatus,
        details: String?
    ) {
        dao.insertActivity(
            RecentActivityEntity(
                actionKey = actionKey,
                targetName = targetName,
                moduleName = module?.name,
                timestampMillis = System.currentTimeMillis(),
                statusName = status.name,
                details = details
            )
        )
    }

    override suspend fun recordRecentProject(entry: RecentProjectEntry) {
        dao.deleteProjectByUriAndModule(entry.uriString, entry.module.name)
        dao.insertRecentProject(
            RecentProjectEntity(
                name = entry.name,
                uriString = entry.uriString,
                moduleName = entry.module.name,
                extension = entry.extension,
                sizeBytes = entry.sizeBytes,
                openedAtMillis = entry.openedAtMillis
            )
        )
    }

    override suspend fun clearAllActivities() {
        dao.clearActivities()
    }

    override suspend fun clearRecentProjects() {
        dao.clearProjects()
    }
}
