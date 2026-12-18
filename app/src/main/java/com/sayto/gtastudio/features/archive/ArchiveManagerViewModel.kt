package com.sayto.gtastudio.features.archive

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sayto.gtastudio.domain.models.ActivityStatus
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.RecentProjectEntry
import com.sayto.gtastudio.domain.models.StudioModule
import com.sayto.gtastudio.domain.repositories.ActivityHistoryRepository
import com.sayto.gtastudio.domain.repositories.WorkspaceRepository
import com.sayto.gtastudio.engine.img.ImgArchive
import com.sayto.gtastudio.engine.img.ImgEntry
import com.sayto.gtastudio.engine.img.ImgRebuildResult
import com.sayto.gtastudio.engine.img.PendingImgEdit
import com.sayto.gtastudio.engine.img.RealImgArchiveReader
import com.sayto.gtastudio.engine.img.RealImgArchiveWriter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class ArchiveExtensionFilter {
    ALL, DFF, TXD, COL, IFP
}

data class ArchiveManagerUiState(
    val archive: ImgArchive? = null,
    val sourceUri: Uri? = null,
    val selectedDirUri: Uri? = null,
    val searchQuery: String = "",
    val selectedFilter: ArchiveExtensionFilter = ArchiveExtensionFilter.ALL,
    val selectedEntry: ImgEntry? = null,
    val pendingEdits: List<PendingImgEdit> = emptyList(),
    val loadState: OperationState<ImgArchive> = OperationState.Idle,
    val actionState: OperationState<String> = OperationState.Idle
) {
    val filteredEntries: List<ImgEntry>
        get() {
            val all = archive?.entries ?: return emptyList()
            val q = searchQuery.trim().lowercase()
            return all.filter { entry ->
                val matchesFilter = when (selectedFilter) {
                    ArchiveExtensionFilter.ALL -> true
                    ArchiveExtensionFilter.DFF -> entry.extension == "dff"
                    ArchiveExtensionFilter.TXD -> entry.extension == "txd"
                    ArchiveExtensionFilter.COL -> entry.extension == "col"
                    ArchiveExtensionFilter.IFP -> entry.extension == "ifp"
                }
                val matchesQuery = q.isEmpty() || entry.name.lowercase().contains(q)
                matchesFilter && matchesQuery
            }
        }
}

class ArchiveManagerViewModel(
    private val workspaceRepository: WorkspaceRepository,
    private val activityHistoryRepository: ActivityHistoryRepository,
    private val imgReader: RealImgArchiveReader,
    private val imgWriter: RealImgArchiveWriter
) : ViewModel() {

    private val _uiState = MutableStateFlow(ArchiveManagerUiState())
    val uiState: StateFlow<ArchiveManagerUiState> = _uiState.asStateFlow()

    fun onArchiveSelected(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                loadState = OperationState.Loading(),
                actionState = OperationState.Idle
            )
            val meta = (workspaceRepository.readFileMetadata(uri) as? OperationState.Success)?.data
            val name = meta?.fileName ?: (uri.lastPathSegment ?: "archive.img")

            when (val res = imgReader.inspectArchive(uri, _uiState.value.selectedDirUri, name)) {
                is OperationState.Success -> {
                    val archive = res.data
                    _uiState.value = _uiState.value.copy(
                        archive = archive,
                        sourceUri = uri,
                        selectedEntry = archive.entries.firstOrNull(),
                        pendingEdits = emptyList(),
                        loadState = OperationState.Success(archive)
                    )
                    activityHistoryRepository.recordRecentProject(
                        RecentProjectEntry(
                            name = name,
                            uriString = uri.toString(),
                            module = StudioModule.ARCHIVE,
                            extension = "img",
                            sizeBytes = archive.fileSizeBytes,
                            openedAtMillis = System.currentTimeMillis()
                        )
                    )
                    activityHistoryRepository.recordActivity(
                        actionKey = "archive_inspected",
                        targetName = "$name (${archive.entryCount} entries)",
                        module = StudioModule.ARCHIVE,
                        status = ActivityStatus.SUCCESS
                    )
                }
                is OperationState.Unsupported -> {
                    _uiState.value = _uiState.value.copy(
                        sourceUri = uri,
                        archive = null,
                        loadState = res
                    )
                }
                is OperationState.Error -> {
                    _uiState.value = _uiState.value.copy(
                        sourceUri = uri,
                        archive = null,
                        loadState = res
                    )
                }
                else -> Unit
            }
        }
    }

    fun onDirPairSelected(dirUri: Uri) {
        _uiState.value = _uiState.value.copy(selectedDirUri = dirUri)
        val existingImg = _uiState.value.sourceUri
        if (existingImg != null) {
            onArchiveSelected(existingImg)
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
    }

    fun setFilter(filter: ArchiveExtensionFilter) {
        _uiState.value = _uiState.value.copy(selectedFilter = filter)
    }

    fun selectEntry(entry: ImgEntry) {
        _uiState.value = _uiState.value.copy(selectedEntry = entry, actionState = OperationState.Idle)
    }

    fun extractSelectedEntryTo(destinationUri: Uri) {
        val imgUri = _uiState.value.sourceUri ?: return
        val entry = _uiState.value.selectedEntry ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(actionState = OperationState.Loading())
            when (val res = imgWriter.extractEntry(imgUri, entry.name, destinationUri)) {
                is OperationState.Success -> {
                    _uiState.value = _uiState.value.copy(actionState = OperationState.Success("EXTRACTED"))
                    activityHistoryRepository.recordActivity(
                        actionKey = "archive_inspected",
                        targetName = "Extracted ${entry.name}",
                        module = StudioModule.ARCHIVE,
                        status = ActivityStatus.SUCCESS
                    )
                }
                is OperationState.Error -> _uiState.value = _uiState.value.copy(actionState = res)
                else -> Unit
            }
        }
    }

    fun stageAddOrReplaceEntry(uri: Uri, targetEntryNameOverride: String? = null) {
        viewModelScope.launch {
            val meta = (workspaceRepository.readFileMetadata(uri) as? OperationState.Success)?.data
            val entryName = (targetEntryNameOverride ?: meta?.fileName ?: uri.lastPathSegment ?: "entry.bin")
                .take(23)
            val edit = PendingImgEdit.ReplaceOrAdd(
                entryName = entryName,
                replacementUriString = uri.toString(),
                knownByteSize = meta?.sizeBytes ?: 0L
            )
            val filtered = _uiState.value.pendingEdits.filterNot {
                it.entryName.equals(entryName, ignoreCase = true)
            }
            _uiState.value = _uiState.value.copy(
                pendingEdits = filtered + edit,
                actionState = OperationState.Idle
            )
        }
    }

    fun stageRemoveEntry(entry: ImgEntry) {
        val filtered = _uiState.value.pendingEdits.filterNot {
            it.entryName.equals(entry.name, ignoreCase = true)
        }
        _uiState.value = _uiState.value.copy(
            pendingEdits = filtered + PendingImgEdit.Remove(entry.name),
            actionState = OperationState.Idle
        )
    }

    fun clearPendingEdits() {
        _uiState.value = _uiState.value.copy(pendingEdits = emptyList(), actionState = OperationState.Idle)
    }

    fun rebuildAndExportArchiveTo(destinationUri: Uri) {
        val imgUri = _uiState.value.sourceUri ?: return
        val archive = _uiState.value.archive ?: return
        val edits = _uiState.value.pendingEdits

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(actionState = OperationState.Loading())
            when (val res = imgWriter.rebuildArchiveToUri(imgUri, archive, edits, destinationUri)) {
                is OperationState.Success -> {
                    val summary: ImgRebuildResult = res.data
                    _uiState.value = _uiState.value.copy(
                        pendingEdits = emptyList(),
                        actionState = OperationState.Success("REBUILT:${summary.verifiedEntries}")
                    )
                    activityHistoryRepository.recordActivity(
                        actionKey = "archive_inspected",
                        targetName = "Rebuilt IMG (${summary.verifiedEntries} verified)",
                        module = StudioModule.ARCHIVE,
                        status = ActivityStatus.SUCCESS
                    )
                }
                is OperationState.Error -> _uiState.value = _uiState.value.copy(actionState = res)
                is OperationState.Unsupported -> _uiState.value = _uiState.value.copy(actionState = res)
                else -> Unit
            }
        }
    }

    class Factory(
        private val workspaceRepository: WorkspaceRepository,
        private val activityHistoryRepository: ActivityHistoryRepository,
        private val imgReader: RealImgArchiveReader,
        private val imgWriter: RealImgArchiveWriter
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ArchiveManagerViewModel(
                workspaceRepository,
                activityHistoryRepository,
                imgReader,
                imgWriter
            ) as T
        }
    }
}
