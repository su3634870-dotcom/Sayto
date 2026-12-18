package com.sayto.gtastudio.features.diagnostics

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sayto.gtastudio.core.utilities.FormatUtils
import com.sayto.gtastudio.domain.models.ActivityStatus
import com.sayto.gtastudio.domain.models.DiagnosticReportSnapshot
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.repositories.ActivityHistoryRepository
import com.sayto.gtastudio.domain.repositories.WorkspaceRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DiagnosticsUiState(
    val snapshot: DiagnosticReportSnapshot? = null,
    val scanState: OperationState<DiagnosticReportSnapshot> = OperationState.Idle,
    val reportCopiedNotice: Boolean = false
)

class DiagnosticsViewModel(
    private val workspaceRepository: WorkspaceRepository,
    private val activityHistoryRepository: ActivityHistoryRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DiagnosticsUiState())
    val uiState: StateFlow<DiagnosticsUiState> = _uiState.asStateFlow()

    init {
        runFullDiagnostics()
    }

    fun runFullDiagnostics() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                scanState = OperationState.Loading(),
                reportCopiedNotice = false
            )
            val snapshot = workspaceRepository.runFullDiagnostics()
            _uiState.value = _uiState.value.copy(
                snapshot = snapshot,
                scanState = OperationState.Success(snapshot)
            )
            activityHistoryRepository.recordActivity(
                actionKey = "diagnostics_run",
                targetName = snapshot.folderPermissions.folderName ?: "System",
                module = null,
                status = if (snapshot.errors.isEmpty()) ActivityStatus.SUCCESS else ActivityStatus.WARNING
            )
        }
    }

    fun recheckPermissions() {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            _uiState.value = _uiState.value.copy(scanState = OperationState.Loading(), reportCopiedNotice = false)
            val perms = workspaceRepository.checkFolderPermissionsOnly()
            if (current != null) {
                val updated = current.copy(
                    scannedAtMillis = System.currentTimeMillis(),
                    folderPermissions = perms
                )
                _uiState.value = _uiState.value.copy(
                    snapshot = updated,
                    scanState = OperationState.Success(updated)
                )
            } else {
                runFullDiagnostics()
            }
        }
    }

    fun refreshStorage() {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            _uiState.value = _uiState.value.copy(scanState = OperationState.Loading(), reportCopiedNotice = false)
            val storage = workspaceRepository.checkStorageAvailabilityOnly()
            if (current != null) {
                val updated = current.copy(
                    scannedAtMillis = System.currentTimeMillis(),
                    storage = storage
                )
                _uiState.value = _uiState.value.copy(
                    snapshot = updated,
                    scanState = OperationState.Success(updated)
                )
            } else {
                runFullDiagnostics()
            }
        }
    }

    fun onGameFolderSelected(treeUri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(scanState = OperationState.Loading(), reportCopiedNotice = false)
            workspaceRepository.setWorkspaceFromTreeUri(treeUri)
            runFullDiagnostics()
        }
    }

    fun markReportCopied() {
        _uiState.value = _uiState.value.copy(reportCopiedNotice = true)
    }

    fun buildPlainTextReport(snapshot: DiagnosticReportSnapshot, isArabic: Boolean): String {
        return buildString {
            appendLine("=== SAYTO GTA Studio — Diagnostic Report ===")
            appendLine("Scan Time: ${FormatUtils.formatTimestamp(snapshot.scannedAtMillis, isArabic)}")
            appendLine("App Version: ${snapshot.appVersion} (Target Release ${snapshot.targetReleaseVersion})")
            appendLine("Android Version: Android ${snapshot.androidVersion} (API ${snapshot.apiLevel})")
            appendLine("Device Model: ${snapshot.deviceModel}")
            appendLine("Device ABIs: ${snapshot.deviceAbis.joinToString().ifBlank { "Unknown" }}")
            appendLine("ARM64 Compatible: ${snapshot.gameCompatibility.isArm64Device}")
            appendLine()
            appendLine("[Game Compatibility]")
            appendLine("Verdict: ${snapshot.gameCompatibility.verdict.name}")
            appendLine("Detected Package: ${snapshot.gameCompatibility.detectedPackageId ?: "Unknown"}")
            appendLine("Installed Package Version: ${snapshot.gameCompatibility.installedPackageVersion ?: "Not visible / Unknown"}")
            appendLine("Android 2.10 Target Match: ${snapshot.gameCompatibility.isAndroid210TargetMatch?.toString() ?: "Unknown"}")
            appendLine("Structure Summary: ${snapshot.gameCompatibility.detectedStructureSummary}")
            appendLine()
            appendLine("[Folder Permissions (SAF)]")
            appendLine("Folder Selected: ${snapshot.folderPermissions.hasSelectedFolder}")
            appendLine("Folder Name: ${snapshot.folderPermissions.folderName ?: "None"}")
            appendLine("URI Accessible: ${snapshot.folderPermissions.isUriAccessible}")
            appendLine("Persisted Read Grant: ${snapshot.folderPermissions.hasPersistedReadGrant}")
            appendLine("Persisted Write Grant: ${snapshot.folderPermissions.hasPersistedWriteGrant}")
            appendLine("Verified Read Access: ${snapshot.folderPermissions.verifiedReadAccess}")
            appendLine("Verified Safe Write Probe: ${snapshot.folderPermissions.verifiedWriteAccess}")
            appendLine("Status: ${snapshot.folderPermissions.status.name} - ${snapshot.folderPermissions.detailMessage}")
            appendLine()
            appendLine("[Storage Availability]")
            appendLine("Total Storage: ${FormatUtils.formatFileSize(snapshot.storage.totalBytes)}")
            appendLine("Available Storage: ${FormatUtils.formatFileSize(snapshot.storage.availableBytes)}")
            appendLine("Sufficient for Large Archives (>= 2 GB): ${snapshot.storage.hasSufficientSpaceForLargeArchives}")
            appendLine("Note: ${snapshot.storage.scopedAccessNote}")
            appendLine()
            appendLine("[Required Game Files]")
            snapshot.requiredFiles.forEach { file ->
                val sizeStr = file.sizeBytes?.let { " (${FormatUtils.formatFileSize(it)})" } ?: ""
                appendLine("- ${file.fileName}: ${file.status.name}$sizeStr")
            }
            appendLine()
            appendLine("[Stage 2 Engines]")
            if (snapshot.engineDiagnostics.isEmpty()) {
                appendLine("Not Tested")
            } else {
                snapshot.engineDiagnostics.forEach { eng ->
                    appendLine("- ${eng.title}: ${eng.status.name} (${eng.durationMs}ms) - ${eng.detail}")
                }
            }
            appendLine()
            appendLine("[Stage 3 System Readiness]")
            if (snapshot.stage3Readiness.isEmpty()) {
                appendLine("Not Tested")
            } else {
                snapshot.stage3Readiness.forEach { chk ->
                    appendLine("- ${chk.title}: ${chk.status.name} | ${chk.detail}")
                    if (chk.testResultSummary.isNotBlank()) {
                        appendLine("  Result: ${chk.testResultSummary}")
                    }
                    if (chk.suggestedAction.isNotBlank() && chk.suggestedAction != "None") {
                        appendLine("  Action: ${chk.suggestedAction}")
                    }
                }
            }
            appendLine()
            appendLine("[Warnings (${snapshot.warnings.size})]")
            if (snapshot.warnings.isEmpty()) appendLine("None") else snapshot.warnings.forEach { appendLine("- $it") }
            appendLine()
            appendLine("[Errors (${snapshot.errors.size})]")
            if (snapshot.errors.isEmpty()) appendLine("None") else snapshot.errors.forEach { appendLine("- $it") }
        }
    }

    class Factory(
        private val workspaceRepository: WorkspaceRepository,
        private val activityHistoryRepository: ActivityHistoryRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DiagnosticsViewModel(workspaceRepository, activityHistoryRepository) as T
        }
    }
}
