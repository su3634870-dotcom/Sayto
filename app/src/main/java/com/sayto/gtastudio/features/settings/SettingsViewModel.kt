package com.sayto.gtastudio.features.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sayto.gtastudio.domain.models.ActivityStatus
import com.sayto.gtastudio.domain.models.AppLanguage
import com.sayto.gtastudio.domain.models.AppSettingsState
import com.sayto.gtastudio.domain.models.FileAssociationPreferences
import com.sayto.gtastudio.domain.models.WorkspaceInfo
import com.sayto.gtastudio.domain.models.WorkspaceStatus
import com.sayto.gtastudio.domain.repositories.ActivityHistoryRepository
import com.sayto.gtastudio.domain.repositories.PreferencesRepository
import com.sayto.gtastudio.domain.repositories.WorkspaceRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val preferencesRepository: PreferencesRepository,
    private val workspaceRepository: WorkspaceRepository,
    private val activityHistoryRepository: ActivityHistoryRepository
) : ViewModel() {

    val settingsState: StateFlow<AppSettingsState> =
        preferencesRepository.settingsFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AppSettingsState()
        )

    private val _workspaceInfo = MutableStateFlow(
        WorkspaceInfo(
            treeUriString = null,
            folderName = null,
            status = WorkspaceStatus.NO_FOLDER_SELECTED,
            hasPersistedReadPermission = false,
            hasPersistedWritePermission = false,
            lastVerifiedMillis = null
        )
    )
    val workspaceInfo: StateFlow<WorkspaceInfo> = _workspaceInfo.asStateFlow()

    private val _historyClearedFlag = MutableStateFlow(false)
    val historyClearedFlag: StateFlow<Boolean> = _historyClearedFlag.asStateFlow()

    init {
        refreshWorkspace()
    }

    fun refreshWorkspace() {
        viewModelScope.launch {
            _workspaceInfo.value = workspaceRepository.loadCurrentWorkspace()
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            preferencesRepository.setLanguage(language)
            activityHistoryRepository.recordActivity(
                actionKey = "language_changed",
                targetName = language.code.uppercase(),
                module = null,
                status = ActivityStatus.INFO
            )
        }
    }

    fun setCompactDashboardCards(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setCompactDashboardCards(enabled)
        }
    }

    fun setAutoVerifyWorkspace(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAutoVerifyWorkspaceOnLaunch(enabled)
        }
    }

    fun setConfirmBeforeOverwrite(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setConfirmBeforeFileOverwrite(enabled)
        }
    }

    fun updateFileAssociations(updated: FileAssociationPreferences) {
        viewModelScope.launch {
            preferencesRepository.updateFileAssociations(updated)
        }
    }

    fun selectWorkspaceFolder(treeUri: Uri) {
        viewModelScope.launch {
            workspaceRepository.setWorkspaceFromTreeUri(treeUri)
            _workspaceInfo.value = workspaceRepository.loadCurrentWorkspace()
        }
    }

    fun clearWorkspace() {
        viewModelScope.launch {
            workspaceRepository.clearWorkspace()
            _workspaceInfo.value = workspaceRepository.loadCurrentWorkspace()
        }
    }

    fun clearRecentActivities() {
        viewModelScope.launch {
            activityHistoryRepository.clearAllActivities()
            _historyClearedFlag.value = true
        }
    }

    fun clearRecentProjects() {
        viewModelScope.launch {
            activityHistoryRepository.clearRecentProjects()
            _historyClearedFlag.value = true
        }
    }

    fun dismissClearedNotice() {
        _historyClearedFlag.value = false
    }

    class Factory(
        private val preferencesRepository: PreferencesRepository,
        private val workspaceRepository: WorkspaceRepository,
        private val activityHistoryRepository: ActivityHistoryRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(
                preferencesRepository,
                workspaceRepository,
                activityHistoryRepository
            ) as T
        }
    }
}
