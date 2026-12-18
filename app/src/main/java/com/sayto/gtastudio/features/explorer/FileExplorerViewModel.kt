package com.sayto.gtastudio.features.explorer

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sayto.gtastudio.data.workspace.SafWorkspaceRepository
import com.sayto.gtastudio.domain.models.BreadcrumbSegment
import com.sayto.gtastudio.domain.models.ExplorerFilter
import com.sayto.gtastudio.domain.models.ExplorerNodeItem
import com.sayto.gtastudio.domain.models.FileInspectionDetails
import com.sayto.gtastudio.domain.models.GtaFileCategory
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.WorkspaceFileEntry
import com.sayto.gtastudio.domain.models.WorkspaceInfo
import com.sayto.gtastudio.domain.models.WorkspaceStatus
import com.sayto.gtastudio.domain.repositories.WorkspaceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class FileExplorerUiState(
    val workspace: WorkspaceInfo? = null,
    val breadcrumbs: List<BreadcrumbSegment> = emptyList(),
    val entries: List<ExplorerNodeItem> = emptyList(),
    val expandedFolderUris: Set<String> = emptySet(),
    val expandedChildrenByFolder: Map<String, List<ExplorerNodeItem>> = emptyMap(),
    val folderCountsByUri: Map<String, Pair<Int, Int>> = emptyMap(),
    val selectedFilter: ExplorerFilter = ExplorerFilter.ALL,
    val searchQuery: String = "",
    val includeSubdirectories: Boolean = false,
    val isSearchMode: Boolean = false,
    val searchResults: List<ExplorerNodeItem> = emptyList(),
    val loadState: OperationState<Unit> = OperationState.Idle,
    val inspectedFileState: OperationState<FileInspectionDetails>? = null
)

class FileExplorerViewModel(
    private val workspaceRepository: WorkspaceRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(FileExplorerUiState())
    val uiState: StateFlow<FileExplorerUiState> = _uiState.asStateFlow()

    // Remembers last visited directory URI & breadcrumb chain within the current session
    private var lastVisitedBreadcrumbs: List<BreadcrumbSegment>? = null
    private var searchJob: Job? = null

    init {
        initializeOrResumeSession()
    }

    fun initializeOrResumeSession() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(loadState = OperationState.Loading())
            val workspace = workspaceRepository.loadCurrentWorkspace()
            if (workspace.status != WorkspaceStatus.FOLDER_SELECTED || workspace.treeUriString == null) {
                lastVisitedBreadcrumbs = null
                _uiState.value = FileExplorerUiState(
                    workspace = workspace,
                    loadState = if (workspace.status == WorkspaceStatus.ACCESS_UNAVAILABLE) {
                        OperationState.PermissionRequired(workspace.errorReason ?: "SAF permission unavailable")
                    } else {
                        OperationState.Idle
                    }
                )
                return@launch
            }

            val rootSegment = BreadcrumbSegment(
                title = workspace.folderName ?: "Workspace",
                uriString = workspace.treeUriString
            )
            val savedCrumbs = lastVisitedBreadcrumbs?.takeIf {
                it.isNotEmpty() && it.first().uriString == rootSegment.uriString
            } ?: listOf(rootSegment)

            loadDirectoryWithBreadcrumbs(workspace, savedCrumbs)
        }
    }

    fun onWorkspaceFolderSelected(treeUri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(loadState = OperationState.Loading())
            when (val res = workspaceRepository.setWorkspaceFromTreeUri(treeUri)) {
                is OperationState.Success -> {
                    val ws = res.data
                    val root = BreadcrumbSegment(
                        title = ws.folderName ?: "Workspace",
                        uriString = ws.treeUriString ?: treeUri.toString()
                    )
                    loadDirectoryWithBreadcrumbs(ws, listOf(root))
                }
                is OperationState.PermissionRequired -> {
                    _uiState.value = _uiState.value.copy(loadState = res)
                }
                is OperationState.Error -> {
                    _uiState.value = _uiState.value.copy(loadState = res)
                }
                else -> Unit
            }
        }
    }

    fun refreshCurrentDirectory() {
        val ws = _uiState.value.workspace ?: return
        val crumbs = _uiState.value.breadcrumbs
        if (crumbs.isEmpty()) {
            initializeOrResumeSession()
            return
        }
        viewModelScope.launch {
            loadDirectoryWithBreadcrumbs(ws, crumbs)
        }
    }

    fun navigateIntoFolder(entry: WorkspaceFileEntry) {
        if (!entry.isDirectory) return
        val ws = _uiState.value.workspace ?: return
        val currentCrumbs = _uiState.value.breadcrumbs
        val newCrumbs = currentCrumbs + BreadcrumbSegment(entry.name, entry.uriString)
        viewModelScope.launch {
            clearSearchInternal()
            loadDirectoryWithBreadcrumbs(ws, newCrumbs)
        }
    }

    fun navigateToBreadcrumb(index: Int) {
        val ws = _uiState.value.workspace ?: return
        val currentCrumbs = _uiState.value.breadcrumbs
        if (index !in currentCrumbs.indices) return
        val newCrumbs = currentCrumbs.take(index + 1)
        viewModelScope.launch {
            clearSearchInternal()
            loadDirectoryWithBreadcrumbs(ws, newCrumbs)
        }
    }

    fun navigateUp(): Boolean {
        val currentCrumbs = _uiState.value.breadcrumbs
        if (currentCrumbs.size <= 1) return false
        navigateToBreadcrumb(currentCrumbs.size - 2)
        return true
    }

    fun toggleFolderExpanded(node: ExplorerNodeItem) {
        if (!node.entry.isDirectory) return
        val uriStr = node.entry.uriString
        val currentExpanded = _uiState.value.expandedFolderUris
        if (uriStr in currentExpanded) {
            _uiState.value = _uiState.value.copy(expandedFolderUris = currentExpanded - uriStr)
            return
        }

        viewModelScope.launch {
            when (val res = workspaceRepository.listDirectoryEntries(Uri.parse(uriStr))) {
                is OperationState.Success -> {
                    val children = res.data.map { child ->
                        ExplorerNodeItem(
                            entry = child,
                            category = SafWorkspaceRepository.classifyEntry(child),
                            relativePath = "${node.relativePath}/${child.name}",
                            parentUriString = uriStr,
                            parentName = node.entry.name,
                            depth = node.depth + 1
                        )
                    }
                    val dirCount = children.count { it.entry.isDirectory }
                    val fileCount = children.count { !it.entry.isDirectory }
                    _uiState.value = _uiState.value.copy(
                        expandedFolderUris = _uiState.value.expandedFolderUris + uriStr,
                        expandedChildrenByFolder = _uiState.value.expandedChildrenByFolder + (uriStr to children),
                        folderCountsByUri = _uiState.value.folderCountsByUri + (uriStr to (dirCount to fileCount))
                    )
                }
                is OperationState.PermissionRequired -> {
                    _uiState.value = _uiState.value.copy(loadState = res)
                }
                else -> Unit
            }
        }
    }

    fun setFilter(filter: ExplorerFilter) {
        _uiState.value = _uiState.value.copy(selectedFilter = filter)
    }

    fun updateSearchQuery(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
        triggerSearchIfNeeded()
    }

    fun setIncludeSubdirectories(include: Boolean) {
        _uiState.value = _uiState.value.copy(includeSubdirectories = include)
        triggerSearchIfNeeded()
    }

    fun openContainingFolder(node: ExplorerNodeItem) {
        val ws = _uiState.value.workspace ?: return
        val rootCrumb = _uiState.value.breadcrumbs.firstOrNull()
            ?: BreadcrumbSegment(ws.folderName ?: "Workspace", ws.treeUriString ?: return)

        val targetCrumb = BreadcrumbSegment(node.parentName, node.parentUriString)
        val newCrumbs = if (targetCrumb.uriString == rootCrumb.uriString) {
            listOf(rootCrumb)
        } else {
            listOf(rootCrumb, targetCrumb)
        }
        viewModelScope.launch {
            clearSearchInternal()
            loadDirectoryWithBreadcrumbs(ws, newCrumbs)
        }
    }

    fun inspectFile(node: ExplorerNodeItem) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(inspectedFileState = OperationState.Loading())
            val res = workspaceRepository.inspectExplorerFile(node.entry, node.relativePath)
            _uiState.value = _uiState.value.copy(inspectedFileState = res)
        }
    }

    fun dismissFileInspection() {
        _uiState.value = _uiState.value.copy(inspectedFileState = null)
    }

    private fun triggerSearchIfNeeded() {
        searchJob?.cancel()
        val state = _uiState.value
        val query = state.searchQuery.trim()
        if (query.isEmpty()) {
            _uiState.value = state.copy(isSearchMode = false, searchResults = emptyList())
            return
        }
        val activeCrumb = state.breadcrumbs.lastOrNull() ?: return
        searchJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isSearchMode = true,
                loadState = OperationState.Loading()
            )
            when (
                val res = workspaceRepository.searchExplorerEntries(
                    startUri = Uri.parse(activeCrumb.uriString),
                    startFolderName = activeCrumb.title,
                    query = query,
                    includeSubdirectories = _uiState.value.includeSubdirectories
                )
            ) {
                is OperationState.Success -> {
                    _uiState.value = _uiState.value.copy(
                        searchResults = res.data,
                        loadState = OperationState.Success(Unit)
                    )
                }
                is OperationState.PermissionRequired -> {
                    _uiState.value = _uiState.value.copy(loadState = res)
                }
                is OperationState.Error -> {
                    _uiState.value = _uiState.value.copy(loadState = res)
                }
                else -> Unit
            }
        }
    }

    private fun clearSearchInternal() {
        searchJob?.cancel()
        _uiState.value = _uiState.value.copy(
            searchQuery = "",
            isSearchMode = false,
            searchResults = emptyList()
        )
    }

    private suspend fun loadDirectoryWithBreadcrumbs(
        workspace: WorkspaceInfo,
        breadcrumbs: List<BreadcrumbSegment>
    ) {
        val target = breadcrumbs.lastOrNull() ?: return
        _uiState.value = _uiState.value.copy(
            workspace = workspace,
            breadcrumbs = breadcrumbs,
            loadState = OperationState.Loading()
        )

        when (val res = workspaceRepository.listDirectoryEntries(Uri.parse(target.uriString))) {
            is OperationState.Success -> {
                lastVisitedBreadcrumbs = breadcrumbs
                val prefix = breadcrumbs.joinToString("/") { it.title }
                val items = res.data.map { entry ->
                    ExplorerNodeItem(
                        entry = entry,
                        category = SafWorkspaceRepository.classifyEntry(entry),
                        relativePath = "$prefix/${entry.name}",
                        parentUriString = target.uriString,
                        parentName = target.title,
                        depth = 0
                    )
                }
                _uiState.value = _uiState.value.copy(
                    workspace = workspace,
                    breadcrumbs = breadcrumbs,
                    entries = items,
                    expandedFolderUris = emptySet(),
                    expandedChildrenByFolder = emptyMap(),
                    loadState = OperationState.Success(Unit)
                )
                // Lazily compute immediate child counts for visible directories on IO
                fetchImmediateFolderCounts(items.filter { it.entry.isDirectory })
            }
            is OperationState.PermissionRequired -> {
                _uiState.value = _uiState.value.copy(loadState = res)
            }
            is OperationState.Error -> {
                _uiState.value = _uiState.value.copy(loadState = res)
            }
            else -> Unit
        }
    }

    private fun fetchImmediateFolderCounts(folders: List<ExplorerNodeItem>) {
        if (folders.isEmpty()) return
        viewModelScope.launch {
            val countsMap = withContext(Dispatchers.IO) {
                val map = mutableMapOf<String, Pair<Int, Int>>()
                for (folder in folders.take(40)) {
                    val res = workspaceRepository.listDirectoryEntries(Uri.parse(folder.entry.uriString))
                    if (res is OperationState.Success) {
                        val dirs = res.data.count { it.isDirectory }
                        val files = res.data.count { !it.isDirectory }
                        map[folder.entry.uriString] = dirs to files
                    }
                }
                map
            }
            if (countsMap.isNotEmpty()) {
                _uiState.value = _uiState.value.copy(
                    folderCountsByUri = _uiState.value.folderCountsByUri + countsMap
                )
            }
        }
    }

    fun matchesFilter(item: ExplorerNodeItem, filter: ExplorerFilter): Boolean {
        return when (filter) {
            ExplorerFilter.ALL -> true
            ExplorerFilter.MODELS_3D -> item.category == GtaFileCategory.MODEL_3D
            ExplorerFilter.TEXTURES -> item.category == GtaFileCategory.TEXTURE_DICTIONARY ||
                item.category == GtaFileCategory.IMAGE_TEXTURE
            ExplorerFilter.ARCHIVES -> item.category == GtaFileCategory.ARCHIVE
            ExplorerFilter.COLLISION -> item.category == GtaFileCategory.COLLISION
            ExplorerFilter.ANIMATIONS -> item.category == GtaFileCategory.ANIMATION
            ExplorerFilter.CONFIGS -> item.category in setOf(
                GtaFileCategory.ITEM_DEFINITION,
                GtaFileCategory.MAP_PLACEMENT,
                GtaFileCategory.GAME_DATA,
                GtaFileCategory.CONFIG
            )
            ExplorerFilter.AUDIO -> item.category == GtaFileCategory.AUDIO
            ExplorerFilter.FOLDERS -> item.entry.isDirectory
        }
    }

    class Factory(
        private val workspaceRepository: WorkspaceRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FileExplorerViewModel(workspaceRepository) as T
        }
    }
}
