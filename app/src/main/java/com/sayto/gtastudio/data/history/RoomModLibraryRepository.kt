package com.sayto.gtastudio.data.history

import com.sayto.gtastudio.domain.models.ModAnalysisReport
import com.sayto.gtastudio.domain.models.ModCategory
import com.sayto.gtastudio.domain.models.ModInstallExecutionResult
import com.sayto.gtastudio.domain.models.ModInstallHistoryRecord
import com.sayto.gtastudio.domain.models.ModInstallMethod
import com.sayto.gtastudio.domain.models.ModInstallOverallStatus
import com.sayto.gtastudio.domain.models.ModLibraryEntry
import com.sayto.gtastudio.domain.models.ModSourceKind
import com.sayto.gtastudio.domain.repositories.ModLibraryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomModLibraryRepository(
    private val dao: ModLibraryDao
) : ModLibraryRepository {

    override val libraryEntriesFlow: Flow<List<ModLibraryEntry>> =
        dao.observeLibraryEntries().map { rows ->
            rows.map { row ->
                ModLibraryEntry(
                    id = row.id,
                    modName = row.modName,
                    category = runCatching { ModCategory.valueOf(row.category) }.getOrDefault(ModCategory.UNKNOWN),
                    sourceKind = runCatching { ModSourceKind.valueOf(row.sourceKind) }.getOrDefault(ModSourceKind.SAF_FOLDER),
                    sourceLabel = row.sourceLabel,
                    method = runCatching { ModInstallMethod.valueOf(row.method) }.getOrDefault(ModInstallMethod.MODLOADER_AUTO),
                    destinationSummary = row.destinationSummary,
                    fileCount = row.fileCount,
                    totalSizeBytes = row.totalSizeBytes,
                    latestStatus = row.latestStatus,
                    updatedAtMillis = row.updatedAtMillis,
                    latestHistoryId = row.latestHistoryId
                )
            }
        }

    override val installHistoryFlow: Flow<List<ModInstallHistoryRecord>> =
        dao.observeInstallHistory().map { rows ->
            rows.map { row ->
                ModInstallHistoryRecord(
                    id = row.id,
                    modId = row.modId,
                    modName = row.modName,
                    category = runCatching { ModCategory.valueOf(row.category) }.getOrDefault(ModCategory.UNKNOWN),
                    method = runCatching { ModInstallMethod.valueOf(row.method) }.getOrDefault(ModInstallMethod.MODLOADER_AUTO),
                    destinationSummary = row.destinationSummary,
                    overallStatus = runCatching { ModInstallOverallStatus.valueOf(row.overallStatus) }
                        .getOrDefault(ModInstallOverallStatus.FAILED),
                    installedCount = row.installedCount,
                    skippedCount = row.skippedCount,
                    failedCount = row.failedCount,
                    fileManifestSummary = row.fileManifestSummary,
                    failureDetails = row.failureDetails,
                    timestampMillis = row.timestampMillis
                )
            }
        }

    override suspend fun recordInstallationResult(
        report: ModAnalysisReport,
        result: ModInstallExecutionResult
    ) {
        val modId = "${report.batch.modName.lowercase()}_${report.batch.sourceKind.name}"
        val manifestSummary = result.fileOutcomes.take(25).joinToString("\n") { outcome ->
            "${outcome.status.name}: ${outcome.fileName} -> ${outcome.destinationPath}"
        }
        val historyId = dao.insertHistoryRecord(
            ModInstallHistoryEntity(
                modId = modId,
                modName = result.modName,
                category = result.category.name,
                method = result.method.name,
                destinationSummary = result.destinationSummary,
                overallStatus = result.overallStatus.name,
                installedCount = result.installedCount,
                skippedCount = result.skippedCount,
                failedCount = result.failedCount,
                fileManifestSummary = manifestSummary,
                failureDetails = result.failureSummary,
                timestampMillis = result.completedAtMillis
            )
        )
        dao.upsertLibraryEntry(
            ModLibraryEntity(
                id = modId,
                modName = result.modName,
                category = result.category.name,
                sourceKind = report.batch.sourceKind.name,
                sourceLabel = report.batch.sourceLabel,
                method = result.method.name,
                destinationSummary = result.destinationSummary,
                fileCount = report.batch.files.size,
                totalSizeBytes = report.batch.totalBytes,
                latestStatus = result.overallStatus.name,
                updatedAtMillis = result.completedAtMillis,
                latestHistoryId = historyId
            )
        )
    }

    override suspend fun deleteLibraryEntry(id: String) {
        dao.deleteLibraryEntry(id)
    }

    override suspend fun clearInstallHistory() {
        dao.clearInstallHistory()
    }
}
