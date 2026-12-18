package com.sayto.gtastudio.features.assets

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sayto.gtastudio.core.navigation.Routes
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.repositories.WorkspaceRepository
import com.sayto.gtastudio.engine.validation.AdvancedModValidator
import com.sayto.gtastudio.engine.validation.ModValidationReport
import com.sayto.gtastudio.storage.documentpicker.SafDocumentHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class GtaAssetCategory(val enLabel: String, val arLabel: String) {
    ALL("All Assets", "جميع الأصول"),
    VEHICLES("Vehicles", "المركبات"),
    SKINS_CHARACTERS("Skins & Characters", "الشخصيات والجلود"),
    TEXTURES("Textures (.TXD/.PNG)", "الخامات والصور"),
    WEAPONS("Weapons", "الأسلحة"),
    MAP_OBJECTS("Map Objects", "كائنات الخرائط"),
    BUILDINGS("Buildings & Structures", "المباني"),
    WHEELS("Wheels & Parts", "الإطارات والقطع"),
    PROPS("Street Props", "عناصر الشوارع"),
    AUDIO("Audio & Banks", "الصوتيات"),
    WORLD_CONFIGS("World Configs & Archives", "ملفات العالم والأرشيف")
}

data class DiscoveredAssetItem(
    val id: String,
    val fileName: String,
    val baseName: String,
    val extension: String,
    val relativePath: String,
    val uriString: String,
    val sizeBytes: Long,
    val category: GtaAssetCategory,
    val targetStudioRoute: String,
    val hasDuplicateName: Boolean = false,
    val missingCompanionTxd: Boolean = false
)

data class AssetBrowserUiState(
    val assets: List<DiscoveredAssetItem> = emptyList(),
    val selectedCategory: GtaAssetCategory = GtaAssetCategory.ALL,
    val searchQuery: String = "",
    val extensionFilter: String = "ALL",
    val duplicateCount: Int = 0,
    val missingDependencyCount: Int = 0,
    val selectedValidationReport: ModValidationReport? = null,
    val scanState: OperationState<String> = OperationState.Idle
) {
    val filteredAssets: List<DiscoveredAssetItem>
        get() = assets.filter { item ->
            val catOk = selectedCategory == GtaAssetCategory.ALL || item.category == selectedCategory
            val extOk = extensionFilter == "ALL" || item.extension.equals(extensionFilter, ignoreCase = true)
            val q = searchQuery.trim().lowercase()
            val qOk = q.isEmpty() || item.fileName.lowercase().contains(q) || item.relativePath.lowercase().contains(q)
            catOk && extOk && qOk
        }
}

class AssetBrowserViewModel(
    private val workspaceRepository: WorkspaceRepository,
    private val safDocumentHelper: SafDocumentHelper,
    private val advancedModValidator: AdvancedModValidator
) : ViewModel() {

    private val _uiState = MutableStateFlow(AssetBrowserUiState())
    val uiState: StateFlow<AssetBrowserUiState> = _uiState.asStateFlow()

    fun scanActiveWorkspace() {
        viewModelScope.launch {
            val ws = workspaceRepository.loadCurrentWorkspace()
            val root = ws.treeUriString?.let { Uri.parse(it) }
            if (root == null) {
                _uiState.value = _uiState.value.copy(
                    scanState = OperationState.Error("No SAF GTA workspace configured. Pick a folder to scan.")
                )
                return@launch
            }
            scanTreeUri(root)
        }
    }

    fun scanTreeUri(treeUri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(scanState = OperationState.Loading(message = "Scanning assets..."))
            val discovered = withContext(Dispatchers.IO) {
                val raw = mutableListOf<DiscoveredAssetItem>()
                val queue = ArrayDeque<Pair<Uri, String>>()
                queue.addLast(treeUri to "")
                var visited = 0
                while (queue.isNotEmpty() && visited < 80 && raw.size < 400) {
                    val (dirUri, prefix) = queue.removeFirst()
                    visited++
                    for (child in safDocumentHelper.listChildren(dirUri)) {
                        val rel = if (prefix.isEmpty()) child.name else "$prefix/${child.name}"
                        if (child.isDirectory) {
                            queue.addLast(child.uri to rel)
                        } else {
                            val ext = child.name.substringAfterLast('.', "").lowercase()
                            val base = child.name.substringBeforeLast('.', child.name).lowercase()
                            raw += DiscoveredAssetItem(
                                id = child.uri.toString(),
                                fileName = child.name,
                                baseName = base,
                                extension = ext,
                                relativePath = rel,
                                uriString = child.uri.toString(),
                                sizeBytes = child.sizeBytes,
                                category = classifyAsset(child.name, rel, ext),
                                targetStudioRoute = resolveTargetRoute(ext, rel, child.name)
                            )
                        }
                    }
                }
                val nameFreq = raw.groupingBy { "${it.baseName}.${it.extension}" }.eachCount()
                val txdNames = raw.filter { it.extension == "txd" }.map { it.baseName }.toSet()
                raw.map { item ->
                    val dup = (nameFreq["${item.baseName}.${item.extension}"] ?: 0) > 1
                    val missingTxd = item.extension == "dff" && !txdNames.contains(item.baseName)
                    item.copy(hasDuplicateName = dup, missingCompanionTxd = missingTxd)
                }
            }
            _uiState.value = _uiState.value.copy(
                assets = discovered,
                duplicateCount = discovered.count { it.hasDuplicateName },
                missingDependencyCount = discovered.count { it.missingCompanionTxd },
                scanState = OperationState.Success("Discovered ${discovered.size} workspace assets")
            )
        }
    }

    fun selectCategory(category: GtaAssetCategory) {
        _uiState.value = _uiState.value.copy(selectedCategory = category)
    }

    fun updateSearch(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
    }

    fun selectExtensionFilter(ext: String) {
        _uiState.value = _uiState.value.copy(extensionFilter = ext)
    }

    fun validateAsset(item: DiscoveredAssetItem) {
        viewModelScope.launch {
            val report = advancedModValidator.validateUri(
                uri = Uri.parse(item.uriString),
                fileName = item.fileName,
                sizeBytes = item.sizeBytes
            )
            _uiState.value = _uiState.value.copy(selectedValidationReport = report)
        }
    }

    companion object {
        fun classifyAsset(fileName: String, relPath: String, ext: String): GtaAssetCategory {
            val lower = "${relPath.lowercase()}/${fileName.lowercase()}"
            return when {
                ext in setOf("wav", "ogg", "mp3", "idx", "osw") -> GtaAssetCategory.AUDIO
                ext in setOf("ipl", "ide", "col", "dat", "cfg", "img") -> GtaAssetCategory.WORLD_CONFIGS
                ext in setOf("txd", "png", "jpg", "jpeg", "bmp", "webp") -> GtaAssetCategory.TEXTURES
                lower.contains("wheel") || lower.contains("rim") || lower.contains("tire") -> GtaAssetCategory.WHEELS
                lower.contains("ak47") || lower.contains("m4") || lower.contains("colt") ||
                    lower.contains("gun") || lower.contains("rifle") || lower.contains("weapon") -> GtaAssetCategory.WEAPONS
                lower.contains("ped") || lower.contains("skin") || lower.contains("cj") ||
                    lower.contains("cop") || lower.contains("player") || ext == "ifp" -> GtaAssetCategory.SKINS_CHARACTERS
                lower.contains("building") || lower.contains("house") || lower.contains("tower") ||
                    lower.contains("lae") || lower.contains("sf") || lower.contains("lv") -> GtaAssetCategory.BUILDINGS
                lower.contains("lamp") || lower.contains("cone") || lower.contains("barrier") ||
                    lower.contains("fence") || lower.contains("tree") || lower.contains("veg") -> GtaAssetCategory.PROPS
                lower.contains("veh") || lower.contains("car") || lower.contains("infernus") ||
                    lower.contains("sultan") || lower.contains("elegy") || lower.contains("bike") -> GtaAssetCategory.VEHICLES
                ext == "dff" -> GtaAssetCategory.MAP_OBJECTS
                else -> GtaAssetCategory.WORLD_CONFIGS
            }
        }

        fun resolveTargetRoute(ext: String, relPath: String, fileName: String): String {
            return when (ext.lowercase()) {
                "dff" -> {
                    val lower = "${relPath.lowercase()}/${fileName.lowercase()}"
                    if (lower.contains("ped") || lower.contains("skin") || lower.contains("player") || lower.contains("cop")) {
                        Routes.ROUTE_CHARACTER_STUDIO
                    } else {
                        Routes.ROUTE_VEHICLE_STUDIO
                    }
                }
                "ifp" -> Routes.ROUTE_CHARACTER_STUDIO
                "txd", "png", "jpg", "jpeg", "bmp", "webp" -> Routes.ROUTE_TEXTURE_STUDIO
                "wav", "ogg", "mp3", "idx", "osw" -> Routes.ROUTE_AUDIO_STUDIO
                "ipl", "ide", "col", "dat" -> Routes.ROUTE_WORLD_STUDIO
                "img" -> Routes.ROUTE_ARCHIVE_MANAGER
                else -> Routes.ROUTE_FILE_EXPLORER
            }
        }
    }

    class Factory(
        private val workspaceRepository: WorkspaceRepository,
        private val safDocumentHelper: SafDocumentHelper,
        private val advancedModValidator: AdvancedModValidator
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AssetBrowserViewModel(workspaceRepository, safDocumentHelper, advancedModValidator) as T
        }
    }
}
