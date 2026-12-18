package com.sayto.gtastudio.domain.repositories

import com.sayto.gtastudio.domain.models.ModAnalysisReport
import com.sayto.gtastudio.domain.models.ModInstallExecutionResult
import com.sayto.gtastudio.domain.models.ModInstallHistoryRecord
import com.sayto.gtastudio.domain.models.ModLibraryEntry
import kotlinx.coroutines.flow.Flow

interface ModLibraryRepository {
    val libraryEntriesFlow: Flow<List<ModLibraryEntry>>
    val installHistoryFlow: Flow<List<ModInstallHistoryRecord>>

    suspend fun recordInstallationResult(
        report: ModAnalysisReport,
        result: ModInstallExecutionResult
    )

    suspend fun deleteLibraryEntry(id: String)
    suspend fun clearInstallHistory()
}
