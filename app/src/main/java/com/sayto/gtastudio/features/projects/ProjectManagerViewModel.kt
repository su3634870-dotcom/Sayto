package com.sayto.gtastudio.features.projects

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sayto.gtastudio.data.history.ModProfileProjectEntity
import com.sayto.gtastudio.data.history.OperationHistoryEntity
import com.sayto.gtastudio.data.history.UltimateStudioRepository
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.repositories.WorkspaceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class ProfileComparisonDiff(
    val leftName: String,
    val rightName: String,
    val deltas: List<String>
)

data class ProjectManagerUiState(
    val profiles: List<ModProfileProjectEntity> = emptyList(),
    val operationHistory: List<OperationHistoryEntity> = emptyList(),
    val recoveredInterruptedCount: Int = 0,
    val compareLeftId: Long? = null,
    val compareRightId: Long? = null,
    val comparisonDiff: ProfileComparisonDiff? = null,
    val actionState: OperationState<String> = OperationState.Idle
)

class ProjectManagerViewModel(
    private val context: Context,
    private val workspaceRepository: WorkspaceRepository,
    private val ultimateStudioRepository: UltimateStudioRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProjectManagerUiState())
    val uiState: StateFlow<ProjectManagerUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val recovered = ultimateStudioRepository.recoverInterruptedOnStartup()
            combine(
                ultimateStudioRepository.profiles,
                ultimateStudioRepository.operationHistory
            ) { profiles, history -> profiles to history }
                .collect { (profiles, history) ->
                    _uiState.value = _uiState.value.copy(
                        profiles = profiles,
                        operationHistory = history,
                        recoveredInterruptedCount = recovered
                    )
                }
        }
    }

    fun createProfile(name: String, description: String, targetPackageId: String) {
        viewModelScope.launch {
            val cleanName = name.trim().ifBlank { "GTA SA Project ${System.currentTimeMillis() % 1000}" }
            val ws = workspaceRepository.loadCurrentWorkspace()
            val manifest = JSONObject().apply {
                put("name", cleanName)
                put("description", description.trim())
                put("targetPackageId", targetPackageId)
                put("workspaceFolder", ws.folderName ?: "Unlinked")
                put("createdAt", System.currentTimeMillis())
            }.toString(2)

            val entity = ModProfileProjectEntity(
                name = cleanName,
                description = description.trim(),
                targetPackageId = targetPackageId,
                workspaceTreeUri = ws.treeUriString,
                manifestJson = manifest,
                isActive = _uiState.value.profiles.isEmpty()
            )
            val newId = ultimateStudioRepository.createProfile(entity)
            if (entity.isActive) ultimateStudioRepository.setActiveProfile(newId)
            ultimateStudioRepository.recordCommittedOperation(
                moduleName = "PROJECT_MANAGER",
                actionLabel = "CREATE_PROFILE",
                targetName = cleanName,
                beforeSummary = "No profile",
                afterSummary = "$cleanName ($targetPackageId)"
            )
            _uiState.value = _uiState.value.copy(
                actionState = OperationState.Success("Profile '$cleanName' created safely")
            )
        }
    }

    fun activateProfile(profile: ModProfileProjectEntity) {
        viewModelScope.launch {
            ultimateStudioRepository.setActiveProfile(profile.id)
            ultimateStudioRepository.recordCommittedOperation(
                moduleName = "PROJECT_MANAGER",
                actionLabel = "ACTIVATE_PROFILE",
                targetName = profile.name,
                beforeSummary = "Previous active profile",
                afterSummary = "Active: ${profile.name} (${profile.targetPackageId})"
            )
            _uiState.value = _uiState.value.copy(
                actionState = OperationState.Success("Switched active profile to '${profile.name}'")
            )
        }
    }

    fun deleteProfile(id: Long) {
        viewModelScope.launch {
            ultimateStudioRepository.deleteProfile(id)
        }
    }

    fun setCompareProfiles(leftId: Long?, rightId: Long?) {
        val profiles = _uiState.value.profiles
        val left = profiles.firstOrNull { it.id == leftId }
        val right = profiles.firstOrNull { it.id == rightId }
        val diff = if (left != null && right != null && left.id != right.id) {
            val deltas = mutableListOf<String>()
            if (left.targetPackageId != right.targetPackageId) {
                deltas += "Package: ${left.targetPackageId} vs ${right.targetPackageId}"
            }
            if (left.workspaceTreeUri != right.workspaceTreeUri) {
                deltas += "Workspace URI differs"
            }
            if (left.description != right.description) {
                deltas += "Description differs"
            }
            if (left.manifestJson.length != right.manifestJson.length) {
                deltas += "Manifest JSON size: ${left.manifestJson.length}B vs ${right.manifestJson.length}B"
            }
            if (deltas.isEmpty()) deltas += "Identical configuration metadata"
            ProfileComparisonDiff(left.name, right.name, deltas)
        } else {
            null
        }
        _uiState.value = _uiState.value.copy(
            compareLeftId = leftId,
            compareRightId = rightId,
            comparisonDiff = diff
        )
    }

    fun toggleOperationUndo(op: OperationHistoryEntity) {
        viewModelScope.launch {
            if (op.status == "COMMITTED") {
                ultimateStudioRepository.markOperationUndone(op.id)
            } else if (op.status == "UNDONE") {
                ultimateStudioRepository.markOperationCommitted(op.id)
            }
        }
    }

    fun exportProfileJson(profile: ModProfileProjectEntity, destUri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(destUri, "wt")?.use { out ->
                        out.write(profile.manifestJson.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } != null
                }.getOrDefault(false)
            }
            _uiState.value = _uiState.value.copy(
                actionState = if (ok) {
                    OperationState.Success("Exported ${profile.name}.json")
                } else {
                    OperationState.Error("Failed writing profile JSON")
                }
            )
        }
    }

    fun importProfileJson(uri: Uri) {
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }.getOrNull()
            }
            if (text.isNullOrBlank()) {
                _uiState.value = _uiState.value.copy(actionState = OperationState.Error("Unreadable profile JSON"))
                return@launch
            }
            runCatching {
                val obj = JSONObject(text)
                val name = obj.optString("name", "Imported Profile")
                val desc = obj.optString("description", "")
                val pkg = obj.optString("targetPackageId", "com.rockstargames.gtasa")
                ultimateStudioRepository.createProfile(
                    ModProfileProjectEntity(
                        name = name,
                        description = desc,
                        targetPackageId = pkg,
                        workspaceTreeUri = null,
                        manifestJson = text,
                        isActive = false
                    )
                )
                _uiState.value = _uiState.value.copy(actionState = OperationState.Success("Imported profile '$name'"))
            }.onFailure {
                _uiState.value = _uiState.value.copy(actionState = OperationState.Error("Invalid JSON format: ${it.message}"))
            }
        }
    }

    class Factory(
        private val context: Context,
        private val workspaceRepository: WorkspaceRepository,
        private val ultimateStudioRepository: UltimateStudioRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ProjectManagerViewModel(context.applicationContext, workspaceRepository, ultimateStudioRepository) as T
        }
    }
}
