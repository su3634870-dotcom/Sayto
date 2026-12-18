package com.sayto.gtastudio.features.transfer

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sayto.gtastudio.domain.models.ActivityStatus
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.StudioModule
import com.sayto.gtastudio.domain.repositories.ActivityHistoryRepository
import com.sayto.gtastudio.domain.repositories.WorkspaceRepository
import com.sayto.gtastudio.engine.transfer.GtaInstallationScan
import com.sayto.gtastudio.engine.transfer.ScannedVehicleEntry
import com.sayto.gtastudio.engine.transfer.TransferRollbackRecord
import com.sayto.gtastudio.engine.transfer.TransferTargetDestination
import com.sayto.gtastudio.engine.transfer.VehicleCustomTransferOptions
import com.sayto.gtastudio.engine.transfer.VehicleTransferExecutor
import com.sayto.gtastudio.engine.transfer.VehicleTransferMode
import com.sayto.gtastudio.engine.transfer.VehicleTransferPlan
import com.sayto.gtastudio.engine.transfer.VehicleTransferScanner
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class VehicleTransferUiState(
    val sourceScan: GtaInstallationScan? = null,
    val targetScan: GtaInstallationScan? = null,
    val isScanningSource: Boolean = false,
    val isScanningTarget: Boolean = false,
    val scanError: String? = null,
    val searchQuery: String = "",
    val selectedSourceVehicle: ScannedVehicleEntry? = null,
    val selectedTargetSlot: ScannedVehicleEntry? = null,
    val mode: VehicleTransferMode = VehicleTransferMode.COMPLETE_TRANSFER,
    val customOptions: VehicleCustomTransferOptions = VehicleCustomTransferOptions(),
    val plan: VehicleTransferPlan? = null,
    val isExecuting: Boolean = false,
    val progressMessage: String = "",
    val executionResult: OperationState<TransferRollbackRecord> = OperationState.Idle,
    val history: List<TransferRollbackRecord> = emptyList()
) {
    val filteredSourceVehicles: List<ScannedVehicleEntry>
        get() {
            val list = sourceScan?.vehicles.orEmpty()
            val q = searchQuery.trim().lowercase()
            if (q.isEmpty()) return list
            return list.filter {
                it.modelName.lowercase().contains(q) ||
                    it.txdName.lowercase().contains(q) ||
                    it.modelId.toString().contains(q) ||
                    it.ideEntry.gameName.lowercase().contains(q) ||
                    it.ideEntry.handlingId.lowercase().contains(q)
            }
        }
}

class VehicleTransferViewModel(
    private val workspaceRepository: WorkspaceRepository,
    private val activityHistoryRepository: ActivityHistoryRepository,
    private val scanner: VehicleTransferScanner,
    private val executor: VehicleTransferExecutor
) : ViewModel() {

    private val _uiState = MutableStateFlow(VehicleTransferUiState())
    val uiState: StateFlow<VehicleTransferUiState> = _uiState.asStateFlow()

    private var scanSourceJob: Job? = null
    private var scanTargetJob: Job? = null
    private var executeJob: Job? = null

    fun selectSourceFolder(uri: Uri, labelHint: String? = "Source GTA") {
        scanSourceJob?.cancel()
        scanSourceJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isScanningSource = true, scanError = null)
            when (val res = scanner.scanInstallation(uri, labelHint)) {
                is OperationState.Success -> {
                    val scan = res.data
                    _uiState.value = _uiState.value.copy(
                        sourceScan = scan,
                        isScanningSource = false,
                        selectedSourceVehicle = scan.vehicles.firstOrNull()
                    )
                    recomputePlan()
                }
                is OperationState.Error -> _uiState.value = _uiState.value.copy(isScanningSource = false, scanError = res.message)
                is OperationState.PermissionRequired -> _uiState.value = _uiState.value.copy(isScanningSource = false, scanError = res.reason)
                else -> _uiState.value = _uiState.value.copy(isScanningSource = false)
            }
        }
    }

    fun selectTargetFolder(uri: Uri, labelHint: String? = "Target GTA") {
        scanTargetJob?.cancel()
        scanTargetJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isScanningTarget = true, scanError = null)
            when (val res = scanner.scanInstallation(uri, labelHint)) {
                is OperationState.Success -> {
                    val scan = res.data
                    _uiState.value = _uiState.value.copy(
                        targetScan = scan,
                        isScanningTarget = false
                    )
                    autoMatchTargetSlot()
                    recomputePlan()
                }
                is OperationState.Error -> _uiState.value = _uiState.value.copy(isScanningTarget = false, scanError = res.message)
                is OperationState.PermissionRequired -> _uiState.value = _uiState.value.copy(isScanningTarget = false, scanError = res.reason)
                else -> _uiState.value = _uiState.value.copy(isScanningTarget = false)
            }
        }
    }

    fun useActiveWorkspaceAsTarget() {
        viewModelScope.launch {
            val current = workspaceRepository.loadCurrentWorkspace()
            val treeUri = current.treeUriString?.let { Uri.parse(it) } ?: run {
                _uiState.value = _uiState.value.copy(scanError = "No active workspace folder selected")
                return@launch
            }
            selectTargetFolder(treeUri, current.folderName ?: "Active GTA Workspace")
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
    }

    fun selectSourceVehicle(entry: ScannedVehicleEntry) {
        _uiState.value = _uiState.value.copy(
            selectedSourceVehicle = entry,
            executionResult = OperationState.Idle
        )
        autoMatchTargetSlot()
        recomputePlan()
    }

    fun selectTargetSlot(entry: ScannedVehicleEntry?) {
        _uiState.value = _uiState.value.copy(
            selectedTargetSlot = entry,
            executionResult = OperationState.Idle
        )
        recomputePlan()
    }

    fun selectTransferMode(mode: VehicleTransferMode) {
        _uiState.value = _uiState.value.copy(mode = mode, executionResult = OperationState.Idle)
        recomputePlan()
    }

    fun updateCustomOptions(transform: (VehicleCustomTransferOptions) -> VehicleCustomTransferOptions) {
        _uiState.value = _uiState.value.copy(
            customOptions = transform(_uiState.value.customOptions),
            executionResult = OperationState.Idle
        )
        recomputePlan()
    }

    fun setDestination(destination: TransferTargetDestination) {
        updateCustomOptions { it.copy(destination = destination) }
    }

    fun executeTransfer() {
        val state = _uiState.value
        val src = state.sourceScan ?: return
        val dst = state.targetScan ?: return
        val plan = state.plan ?: return
        executeJob?.cancel()
        executeJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isExecuting = true,
                progressMessage = "Preparing transfer...",
                executionResult = OperationState.Loading()
            )
            val res = executor.executeTransfer(src, dst, plan) { msg ->
                _uiState.value = _uiState.value.copy(progressMessage = msg)
            }
            val updatedHistory = if (res is OperationState.Success) {
                listOf(res.data) + _uiState.value.history
            } else {
                _uiState.value.history
            }
            _uiState.value = _uiState.value.copy(
                isExecuting = false,
                progressMessage = "",
                executionResult = res,
                history = updatedHistory
            )
            activityHistoryRepository.recordActivity(
                actionKey = "vehicle_transfer_executed",
                targetName = "${plan.sourceVehicle.modelName} -> ${plan.effectiveTargetModelName}",
                module = StudioModule.VEHICLE,
                status = if (res is OperationState.Success) ActivityStatus.SUCCESS else ActivityStatus.WARNING
            )
            if (res is OperationState.Success) {
                selectTargetFolder(Uri.parse(dst.treeUriString), dst.label)
            }
        }
    }

    fun rollbackRecord(record: TransferRollbackRecord) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isExecuting = true, progressMessage = "Rolling back ${record.targetModelName}...")
            val res = executor.rollbackTransfer(record)
            val newHistory = if (res is OperationState.Success) {
                _uiState.value.history.map { if (it.transferId == record.transferId) res.data else it }
            } else {
                _uiState.value.history
            }
            _uiState.value = _uiState.value.copy(
                isExecuting = false,
                progressMessage = "",
                history = newHistory,
                executionResult = res
            )
        }
    }

    private fun autoMatchTargetSlot() {
        val srcVehicle = _uiState.value.selectedSourceVehicle ?: return
        val targetVehicles = _uiState.value.targetScan?.vehicles.orEmpty()
        // Explicit exact ID or exact GTA modelName match only; never brand-to-ID guesses!
        val exact = targetVehicles.firstOrNull {
            it.modelId == srcVehicle.modelId || it.modelName.equals(srcVehicle.modelName, ignoreCase = true)
        }
        _uiState.value = _uiState.value.copy(selectedTargetSlot = exact)
    }

    private fun recomputePlan() {
        val srcScan = _uiState.value.sourceScan
        val dstScan = _uiState.value.targetScan
        val srcVehicle = _uiState.value.selectedSourceVehicle
        if (srcScan == null || dstScan == null || srcVehicle == null) {
            _uiState.value = _uiState.value.copy(plan = null)
            return
        }
        val plan = scanner.buildTransferPlan(
            sourceScan = srcScan,
            targetScan = dstScan,
            sourceVehicle = srcVehicle,
            targetSlotVehicle = _uiState.value.selectedTargetSlot,
            mode = _uiState.value.mode,
            customOptions = _uiState.value.customOptions
        )
        _uiState.value = _uiState.value.copy(plan = plan)
    }

    class Factory(
        private val workspaceRepository: WorkspaceRepository,
        private val activityHistoryRepository: ActivityHistoryRepository,
        private val scanner: VehicleTransferScanner,
        private val executor: VehicleTransferExecutor
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return VehicleTransferViewModel(
                workspaceRepository,
                activityHistoryRepository,
                scanner,
                executor
            ) as T
        }
    }
}
