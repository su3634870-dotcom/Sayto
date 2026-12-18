package com.sayto.gtastudio.features.modmanager

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sayto.gtastudio.domain.models.ActivityStatus
import com.sayto.gtastudio.domain.models.ConflictResolution
import com.sayto.gtastudio.domain.models.ModAnalysisReport
import com.sayto.gtastudio.domain.models.ModCategory
import com.sayto.gtastudio.domain.models.ModConflictItem
import com.sayto.gtastudio.domain.models.ModImportBatch
import com.sayto.gtastudio.domain.models.ModInstallExecutionResult
import com.sayto.gtastudio.domain.models.ModInstallHistoryRecord
import com.sayto.gtastudio.domain.models.ModInstallMethod
import com.sayto.gtastudio.domain.models.ModInstallOverallStatus
import com.sayto.gtastudio.domain.models.ModInstallPreviewItem
import com.sayto.gtastudio.domain.models.ModInstallProgress
import com.sayto.gtastudio.domain.models.ModLibraryEntry
import com.sayto.gtastudio.domain.models.ModTargetRoute
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.StudioModule
import com.sayto.gtastudio.domain.models.VehicleIdeEntry
import com.sayto.gtastudio.domain.models.VehicleSlotCandidate
import com.sayto.gtastudio.domain.models.WorkspaceInfo
import com.sayto.gtastudio.domain.models.WorkspaceStatus
import com.sayto.gtastudio.domain.repositories.ActivityHistoryRepository
import com.sayto.gtastudio.domain.repositories.ModLibraryRepository
import com.sayto.gtastudio.domain.repositories.WorkspaceRepository
import com.sayto.gtastudio.engine.mods.DestinationMapper
import com.sayto.gtastudio.engine.mods.ModAnalyzer
import com.sayto.gtastudio.engine.mods.ModInstaller
import com.sayto.gtastudio.engine.mods.ZipModImporter
import com.sayto.gtastudio.storage.documentpicker.SafDocumentHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ModManagerTab {
    IMPORT_ANALYZE,
    PREVIEW_INSTALL,
    VEHICLE_ASSISTANT,
    LIBRARY_HISTORY
}

data class ModManagerUiState(
    val activeTab: ModManagerTab = ModManagerTab.IMPORT_ANALYZE,
    val selectedMethod: ModInstallMethod = ModInstallMethod.MODLOADER_AUTO,
    val activeWorkspace: WorkspaceInfo? = null,
    val manualDestinationName: String? = null,
    val manualDestinationUri: String? = null,
    val analysisReport: ModAnalysisReport? = null,
    val vehicleCandidates: List<VehicleSlotCandidate> = emptyList(),
    val previewItems: List<ModInstallPreviewItem> = emptyList(),
    val conflicts: List<ModConflictItem> = emptyList(),
    val fileInclusionOverrides: Map<String, Boolean> = emptyMap(),
    val fileRouteOverrides: Map<String, ModTargetRoute> = emptyMap(),
    val conflictResolutions: Map<String, ConflictResolution> = emptyMap(),
    val operationState: OperationState<String> = OperationState.Idle,
    val installProgress: ModInstallProgress? = null,
    val executionResult: ModInstallExecutionResult? = null,
    val libraryEntries: List<ModLibraryEntry> = emptyList(),
    val installHistory: List<ModInstallHistoryRecord> = emptyList(),
    val librarySearchQuery: String = "",
    val libraryCategoryFilter: ModCategory? = null,
    val historyStatusFilter: ModInstallOverallStatus? = null,
    val sortNewestFirst: Boolean = true
) {
    val hasUnresolvedConflicts: Boolean
        get() = previewItems.any {
            it.included && it.hasConflict && it.conflictResolution == ConflictResolution.UNDECIDED
        }

    val canExecuteInstall: Boolean
        get() {
            val hasIncluded = previewItems.any { it.included && !it.file.isUnsupported }
            if (!hasIncluded || hasUnresolvedConflicts) return false
            if (operationState is OperationState.Loading) return false
            val needsWorkspace = previewItems.any {
                it.included && it.destinationRoute != ModTargetRoute.CUSTOM_SAF_DIR
            } || manualDestinationUri == null
            return !needsWorkspace || activeWorkspace?.status == WorkspaceStatus.FOLDER_SELECTED
        }

    val filteredLibraryEntries: List<ModLibraryEntry>
        get() {
            val q = librarySearchQuery.trim().lowercase()
            val base = libraryEntries.filter { entry ->
                val matchesSearch = q.isEmpty() ||
                    entry.modName.lowercase().contains(q) ||
                    entry.destinationSummary.lowercase().contains(q)
                val matchesCat = libraryCategoryFilter == null || entry.category == libraryCategoryFilter
                matchesSearch && matchesCat
            }
            return if (sortNewestFirst) {
                base.sortedByDescending { it.updatedAtMillis }
            } else {
                base.sortedBy { it.modName.lowercase() }
            }
        }

    val filteredHistory: List<ModInstallHistoryRecord>
        get() {
            val q = librarySearchQuery.trim().lowercase()
            val base = installHistory.filter { rec ->
                val matchesSearch = q.isEmpty() ||
                    rec.modName.lowercase().contains(q) ||
                    rec.destinationSummary.lowercase().contains(q)
                val matchesCat = libraryCategoryFilter == null || rec.category == libraryCategoryFilter
                val matchesStatus = historyStatusFilter == null || rec.overallStatus == historyStatusFilter
                matchesSearch && matchesCat && matchesStatus
            }
            return if (sortNewestFirst) {
                base.sortedByDescending { it.timestampMillis }
            } else {
                base.sortedBy { it.modName.lowercase() }
            }
        }
}

class ModManagerViewModel(
    private val workspaceRepository: WorkspaceRepository,
    private val safDocumentHelper: SafDocumentHelper,
    private val activityHistoryRepository: ActivityHistoryRepository,
    private val modLibraryRepository: ModLibraryRepository,
    private val zipModImporter: ZipModImporter,
    private val modAnalyzer: ModAnalyzer,
    private val destinationMapper: DestinationMapper,
    private val modInstaller: ModInstaller
) : ViewModel() {

    private val _uiState = MutableStateFlow(ModManagerUiState())
    val uiState: StateFlow<ModManagerUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null

    init {
        refreshWorkspace()
        observeLibraryAndHistory()
    }

    private fun observeLibraryAndHistory() {
        viewModelScope.launch {
            combine(
                modLibraryRepository.libraryEntriesFlow,
                modLibraryRepository.installHistoryFlow
            ) { libs, history -> libs to history }.collect { (libs, history) ->
                _uiState.value = _uiState.value.copy(
                    libraryEntries = libs,
                    installHistory = history
                )
            }
        }
    }

    fun refreshWorkspace() {
        viewModelScope.launch {
            val ws = workspaceRepository.loadCurrentWorkspace()
            _uiState.value = _uiState.value.copy(activeWorkspace = ws)
            rebuildPreview()
        }
    }

    fun selectTab(tab: ModManagerTab) {
        _uiState.value = _uiState.value.copy(activeTab = tab)
    }

    fun setInstallMethod(method: ModInstallMethod) {
        _uiState.value = _uiState.value.copy(selectedMethod = method)
        rebuildPreview()
    }

    fun importZipUri(uri: Uri) {
        launchTrackedImport("ZIP") {
            zipModImporter.importZipUri(uri) { bytes, entry ->
                _uiState.value = _uiState.value.copy(
                    installProgress = ModInstallProgress(0, 1, entry, bytes, bytes, "Extracting $entry")
                )
            }
        }
    }

    fun importDocumentUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        launchTrackedImport("FILES") {
            zipModImporter.importDocumentUris(uris)
        }
    }

    fun onModSourceFolderSelected(treeUri: Uri) {
        launchTrackedImport("SAF_FOLDER") {
            zipModImporter.importSafFolderTree(treeUri)
        }
    }

    fun importPendingStudioFile(uri: Uri, fileName: String) {
        launchTrackedImport("STUDIO") {
            zipModImporter.importDocumentUris(
                uris = listOf(uri),
                modNameHint = fileName.substringBeforeLast('.').ifBlank { "StudioMod" }
            )
        }
        _uiState.value = _uiState.value.copy(activeTab = ModManagerTab.PREVIEW_INSTALL)
    }

    private fun launchTrackedImport(
        sourceTag: String,
        loader: suspend () -> OperationState<ModImportBatch>
    ) {
        activeJob?.cancel()
        val oldStaging = _uiState.value.analysisReport?.batch?.stagingDirPath
        if (!oldStaging.isNullOrBlank()) {
            zipModImporter.cleanupStagingDir(oldStaging)
        }
        activeJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                operationState = OperationState.Loading(message = "Importing mod ($sourceTag)..."),
                executionResult = null,
                installProgress = null
            )
            when (val importRes = loader()) {
                is OperationState.Success -> {
                    val ws = workspaceRepository.loadCurrentWorkspace()
                    val report = modAnalyzer.analyzeBatch(importRes.data, ws)
                    val defaultMethod = if (report.modLoaderInspection.detected) {
                        ModInstallMethod.MODLOADER_AUTO
                    } else {
                        _uiState.value.selectedMethod
                    }
                    _uiState.value = _uiState.value.copy(
                        activeWorkspace = ws,
                        selectedMethod = defaultMethod,
                        analysisReport = report,
                        vehicleCandidates = report.vehicleCandidates,
                        fileInclusionOverrides = emptyMap(),
                        fileRouteOverrides = emptyMap(),
                        conflictResolutions = emptyMap(),
                        installProgress = null,
                        operationState = OperationState.Success(report.batch.modName)
                    )
                    rebuildPreview()
                    activityHistoryRepository.recordActivity(
                        actionKey = "mod_analyzed",
                        targetName = report.batch.modName,
                        module = StudioModule.MOD_MANAGER,
                        status = ActivityStatus.INFO,
                        details = "${report.batch.files.size} files (${report.category.name})"
                    )
                }
                is OperationState.Error -> {
                    _uiState.value = _uiState.value.copy(
                        operationState = importRes,
                        installProgress = null
                    )
                }
                is OperationState.PermissionRequired -> {
                    _uiState.value = _uiState.value.copy(
                        operationState = importRes,
                        installProgress = null
                    )
                }
                else -> {
                    _uiState.value = _uiState.value.copy(
                        operationState = OperationState.Idle,
                        installProgress = null
                    )
                }
            }
        }
    }

    fun onManualDestinationSelected(treeUri: Uri) {
        viewModelScope.launch {
            val rootNode = withContext(Dispatchers.IO) { safDocumentHelper.getTreeRootNode(treeUri) }
            val folderName = rootNode?.name ?: treeUri.lastPathSegment ?: "Destination"
            _uiState.value = _uiState.value.copy(
                selectedMethod = ModInstallMethod.MANUAL_DESTINATION,
                manualDestinationName = folderName,
                manualDestinationUri = treeUri.toString()
            )
            rebuildPreview()
        }
    }

    fun toggleFileIncluded(fileId: String) {
        val currentMap = _uiState.value.fileInclusionOverrides.toMutableMap()
        val file = _uiState.value.analysisReport?.batch?.files?.firstOrNull { it.id == fileId } ?: return
        val currentVal = currentMap[fileId] ?: file.included
        currentMap[fileId] = !currentVal
        _uiState.value = _uiState.value.copy(fileInclusionOverrides = currentMap)
        rebuildPreview()
    }

    fun setFileRoute(fileId: String, route: ModTargetRoute) {
        val updated = _uiState.value.fileRouteOverrides.toMutableMap()
        updated[fileId] = route
        _uiState.value = _uiState.value.copy(
            selectedMethod = ModInstallMethod.MANUAL_DESTINATION,
            fileRouteOverrides = updated
        )
        rebuildPreview()
    }

    fun setConflictResolution(fileId: String, resolution: ConflictResolution) {
        val updated = _uiState.value.conflictResolutions.toMutableMap()
        updated[fileId] = resolution
        _uiState.value = _uiState.value.copy(conflictResolutions = updated)
        rebuildPreview()
    }

    fun resolveAllConflicts(resolution: ConflictResolution) {
        val updated = _uiState.value.conflictResolutions.toMutableMap()
        _uiState.value.conflicts.forEach { conflict ->
            updated[conflict.fileId] = resolution
        }
        _uiState.value = _uiState.value.copy(conflictResolutions = updated)
        rebuildPreview()
    }

    fun confirmVehicleSlot(candidateIndex: Int, targetSlot: VehicleIdeEntry) {
        val current = _uiState.value.vehicleCandidates.toMutableList()
        if (candidateIndex !in current.indices) return
        current[candidateIndex] = current[candidateIndex].copy(confirmedTargetSlot = targetSlot)
        _uiState.value = _uiState.value.copy(vehicleCandidates = current)
        rebuildPreview()
    }

    private fun rebuildPreview() {
        val state = _uiState.value
        val report = state.analysisReport ?: return
        val manualUri = state.manualDestinationUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
        val (items, conflicts) = destinationMapper.buildPreviewPlan(
            report = report,
            method = state.selectedMethod,
            workspace = state.activeWorkspace,
            manualDestinationUri = manualUri,
            manualDestinationName = state.manualDestinationName,
            fileInclusionOverrides = state.fileInclusionOverrides,
            fileRouteOverrides = state.fileRouteOverrides,
            conflictResolutions = state.conflictResolutions,
            confirmedVehicleSlots = state.vehicleCandidates
        )
        _uiState.value = _uiState.value.copy(
            previewItems = items,
            conflicts = conflicts
        )
    }

    fun executeInstallation() {
        val state = _uiState.value
        val report = state.analysisReport ?: return
        val manualUri = state.manualDestinationUri?.let { runCatching { Uri.parse(it) }.getOrNull() }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                operationState = OperationState.Loading(message = "Installing ${report.batch.modName}..."),
                executionResult = null
            )
            val result = modInstaller.installMod(
                report = report,
                method = state.selectedMethod,
                previewItems = state.previewItems,
                workspace = state.activeWorkspace,
                manualDestinationUri = manualUri,
                cleanupStagingAfterInstall = true,
                onProgress = { prog ->
                    _uiState.value = _uiState.value.copy(installProgress = prog)
                }
            )

            when (result) {
                is OperationState.Success -> {
                    val exec = result.data
                    modLibraryRepository.recordInstallationResult(report, exec)
                    activityHistoryRepository.recordActivity(
                        actionKey = "mod_installed_${exec.overallStatus.name.lowercase()}",
                        targetName = exec.modName,
                        module = StudioModule.MOD_MANAGER,
                        status = when (exec.overallStatus) {
                            ModInstallOverallStatus.SUCCESS -> ActivityStatus.SUCCESS
                            ModInstallOverallStatus.PARTIAL -> ActivityStatus.WARNING
                            ModInstallOverallStatus.CANCELLED -> ActivityStatus.INFO
                            ModInstallOverallStatus.FAILED -> ActivityStatus.ERROR
                        },
                        details = "${exec.installedCount} installed, ${exec.failedCount} failed, ${exec.skippedCount} skipped"
                    )
                    _uiState.value = _uiState.value.copy(
                        operationState = OperationState.Success(exec.modName),
                        installProgress = null,
                        executionResult = exec
                    )
                }
                is OperationState.Error -> {
                    _uiState.value = _uiState.value.copy(
                        operationState = result,
                        installProgress = null
                    )
                }
                is OperationState.PermissionRequired -> {
                    _uiState.value = _uiState.value.copy(
                        operationState = result,
                        installProgress = null
                    )
                }
                else -> {
                    _uiState.value = _uiState.value.copy(
                        operationState = OperationState.Idle,
                        installProgress = null
                    )
                }
            }
        }
    }

    fun cancelActiveOperation() {
        activeJob?.cancel()
        activeJob = null
        _uiState.value = _uiState.value.copy(
            operationState = OperationState.Idle,
            installProgress = null
        )
    }

    fun clearActiveBatch() {
        val staging = _uiState.value.analysisReport?.batch?.stagingDirPath
        if (!staging.isNullOrBlank()) {
            zipModImporter.cleanupStagingDir(staging)
        }
        _uiState.value = _uiState.value.copy(
            analysisReport = null,
            vehicleCandidates = emptyList(),
            previewItems = emptyList(),
            conflicts = emptyList(),
            fileInclusionOverrides = emptyMap(),
            fileRouteOverrides = emptyMap(),
            conflictResolutions = emptyMap(),
            executionResult = null,
            installProgress = null,
            operationState = OperationState.Idle
        )
    }

    fun updateLibrarySearch(query: String) {
        _uiState.value = _uiState.value.copy(librarySearchQuery = query)
    }

    fun updateCategoryFilter(category: ModCategory?) {
        _uiState.value = _uiState.value.copy(libraryCategoryFilter = category)
    }

    fun updateHistoryStatusFilter(status: ModInstallOverallStatus?) {
        _uiState.value = _uiState.value.copy(historyStatusFilter = status)
    }

    fun toggleSortOrder() {
        _uiState.value = _uiState.value.copy(sortNewestFirst = !_uiState.value.sortNewestFirst)
    }

    fun deleteLibraryEntry(id: String) {
        viewModelScope.launch { modLibraryRepository.deleteLibraryEntry(id) }
    }

    fun clearInstallHistory() {
        viewModelScope.launch { modLibraryRepository.clearInstallHistory() }
    }

    override fun onCleared() {
        super.onCleared()
        activeJob?.cancel()
        _uiState.value.analysisReport?.batch?.stagingDirPath?.let {
            zipModImporter.cleanupStagingDir(it)
        }
    }

    class Factory(
        private val workspaceRepository: WorkspaceRepository,
        private val safDocumentHelper: SafDocumentHelper,
        private val activityHistoryRepository: ActivityHistoryRepository,
        private val modLibraryRepository: ModLibraryRepository,
        private val zipModImporter: ZipModImporter,
        private val modAnalyzer: ModAnalyzer,
        private val destinationMapper: DestinationMapper,
        private val modInstaller: ModInstaller
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ModManagerViewModel(
                workspaceRepository = workspaceRepository,
                safDocumentHelper = safDocumentHelper,
                activityHistoryRepository = activityHistoryRepository,
                modLibraryRepository = modLibraryRepository,
                zipModImporter = zipModImporter,
                modAnalyzer = modAnalyzer,
                destinationMapper = destinationMapper,
                modInstaller = modInstaller
            ) as T
        }
    }
}
