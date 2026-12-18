package com.sayto.gtastudio.features.dashboard

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sayto.gtastudio.domain.models.ActivityStatus
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.RecentActivityItem
import com.sayto.gtastudio.domain.models.RecentProjectEntry
import com.sayto.gtastudio.domain.models.WorkspaceInfo
import com.sayto.gtastudio.domain.models.WorkspaceStatus
import com.sayto.gtastudio.domain.repositories.ActivityHistoryRepository
import com.sayto.gtastudio.domain.repositories.PreferencesRepository
import com.sayto.gtastudio.domain.repositories.WorkspaceRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardUiState(
    val workspace: WorkspaceInfo = WorkspaceInfo(
        treeUriString = null,
        folderName = null,
        status = WorkspaceStatus.NO_FOLDER_SELECTED,
        hasPersistedReadPermission = false,
        hasPersistedWritePermission = false,
        lastVerifiedMillis = null
    ),
    val workspaceOperationState: OperationState<WorkspaceInfo> = OperationState.Idle,
    val showRecentProjectsDialog: Boolean = false
)

class DashboardViewModel(
    private val workspaceRepository: WorkspaceRepository,
    private val activityHistoryRepository: ActivityHistoryRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    val recentActivities: StateFlow<List<RecentActivityItem>> =
        activityHistoryRepository.recentActivitiesFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val recentProjects: StateFlow<List<RecentProjectEntry>> =
        activityHistoryRepository.recentProjectsFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    init {
        viewModelScope.launch {
            val settings = preferencesRepository.settingsFlow.first()
            if (settings.autoVerifyWorkspaceOnLaunch) {
                refreshWorkspaceStatus()
            }
        }
    }

    fun refreshWorkspaceStatus() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                workspaceOperationState = OperationState.Loading()
            )
            val info = workspaceRepository.verifyAndRefreshWorkspace()
            _uiState.value = _uiState.value.copy(
                workspace = info,
                workspaceOperationState = OperationState.Success(info)
            )
        }
    }

    fun onWorkspaceFolderSelected(treeUri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                workspaceOperationState = OperationState.Loading()
            )
            when (val result = workspaceRepository.setWorkspaceFromTreeUri(treeUri)) {
                is OperationState.Success -> {
                    _uiState.value = _uiState.value.copy(
                        workspace = result.data,
                        workspaceOperationState = result
                    )
                    activityHistoryRepository.recordActivity(
                        actionKey = "workspace_selected",
                        targetName = result.data.folderName ?: treeUri.toString(),
                        module = null,
                        status = ActivityStatus.SUCCESS,
                        details = result.data.analysis?.detectedPackage?.packageId
                    )
                }
                is OperationState.PermissionRequired -> {
                    _uiState.value = _uiState.value.copy(workspaceOperationState = result)
                    activityHistoryRepository.recordActivity(
                        actionKey = "workspace_selected",
                        targetName = treeUri.lastPathSegment ?: "Folder",
                        module = null,
                        status = ActivityStatus.ERROR,
                        details = result.reason
                    )
                }
                is OperationState.Error -> {
                    _uiState.value = _uiState.value.copy(workspaceOperationState = result)
                    activityHistoryRepository.recordActivity(
                        actionKey = "workspace_selected",
                        targetName = treeUri.lastPathSegment ?: "Folder",
                        module = null,
                        status = ActivityStatus.ERROR,
                        details = result.message
                    )
                }
                else -> Unit
            }
        }
    }

    fun removeWorkspace() {
        viewModelScope.launch {
            val previousName = _uiState.value.workspace.folderName ?: "Workspace"
            workspaceRepository.clearWorkspace()
            val cleared = workspaceRepository.loadCurrentWorkspace()
            _uiState.value = _uiState.value.copy(
                workspace = cleared,
                workspaceOperationState = OperationState.Idle
            )
            activityHistoryRepository.recordActivity(
                actionKey = "workspace_removed",
                targetName = previousName,
                module = null,
                status = ActivityStatus.INFO
            )
        }
    }

    fun setRecentProjectsDialogVisible(visible: Boolean) {
        _uiState.value = _uiState.value.copy(showRecentProjectsDialog = visible)
    }

    class Factory(
        private val workspaceRepository: WorkspaceRepository,
        private val activityHistoryRepository: ActivityHistoryRepository,
        private val preferencesRepository: PreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DashboardViewModel(
                workspaceRepository = workspaceRepository,
                activityHistoryRepository = activityHistoryRepository,
                preferencesRepository = preferencesRepository
            ) as T
        }
    }
}
