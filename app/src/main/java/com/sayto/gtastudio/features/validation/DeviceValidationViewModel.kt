package com.sayto.gtastudio.features.validation

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sayto.gtastudio.core.constants.AppConstants
import com.sayto.gtastudio.domain.repositories.WorkspaceRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DeviceValidationUiState(
    val automatedChecks: List<DeviceValidationCheckItem> = emptyList(),
    val manualChecklist: List<DeviceValidationCheckItem> = emptyList(),
    val isRunning: Boolean = false,
    val lastRunTimestampMillis: Long? = null,
    val reportCopiedNotice: Boolean = false
)

class DeviceValidationViewModel(
    private val workspaceRepository: WorkspaceRepository,
    private val validationRunner: DeviceValidationRunner
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        DeviceValidationUiState(
            manualChecklist = validationRunner.defaultManualChecklist()
        )
    )
    val uiState: StateFlow<DeviceValidationUiState> = _uiState.asStateFlow()

    init {
        runAutomatedChecks()
    }

    fun runAutomatedChecks() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRunning = true, reportCopiedNotice = false)
            val ws = workspaceRepository.loadCurrentWorkspace()
            val results = validationRunner.runAutomatedChecks(ws)
            _uiState.value = _uiState.value.copy(
                automatedChecks = results,
                isRunning = false,
                lastRunTimestampMillis = System.currentTimeMillis()
            )
        }
    }

    fun updateManualCheckStatus(id: String, newStatus: ValidationItemStatus) {
        val updated = _uiState.value.manualChecklist.map { item ->
            if (item.id == id) item.copy(status = newStatus) else item
        }
        _uiState.value = _uiState.value.copy(manualChecklist = updated, reportCopiedNotice = false)
    }

    fun updateManualCheckNotes(id: String, notes: String) {
        val updated = _uiState.value.manualChecklist.map { item ->
            if (item.id == id) item.copy(notes = notes) else item
        }
        _uiState.value = _uiState.value.copy(manualChecklist = updated)
    }

    fun markReportCopied() {
        _uiState.value = _uiState.value.copy(reportCopiedNotice = true)
    }

    fun buildValidationReport(): String = buildString {
        val s = _uiState.value
        appendLine("=== SAYTO GTA Studio — Device Validation Report ===")
        appendLine("Target Device: ${AppConstants.TARGET_DEVICE} (${AppConstants.TARGET_ANDROID}, ${AppConstants.TARGET_ABI})")
        appendLine("Running Device: ${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine()
        appendLine("[Automated Runtime Checks]")
        s.automatedChecks.forEach { item ->
            appendLine("- ${item.title}: ${item.status.name} | ${item.measuredDetail}")
        }
        appendLine()
        appendLine("[Physical Device Manual Verification Checklist]")
        s.manualChecklist.forEach { item ->
            val notePart = if (item.notes.isNotBlank()) " | Note: ${item.notes}" else ""
            appendLine("- ${item.title}: ${item.status.name}$notePart")
        }
    }

    class Factory(
        private val workspaceRepository: WorkspaceRepository,
        private val validationRunner: DeviceValidationRunner
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DeviceValidationViewModel(workspaceRepository, validationRunner) as T
        }
    }
}
