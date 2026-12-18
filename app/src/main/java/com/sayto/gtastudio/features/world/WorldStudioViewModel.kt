package com.sayto.gtastudio.features.world

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sayto.gtastudio.engine.renderware.chunks.RenderWareConstants
import com.sayto.gtastudio.data.history.SavedWorldLocationEntity
import com.sayto.gtastudio.data.history.UltimateStudioRepository
import com.sayto.gtastudio.domain.models.ActivityStatus
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.RecentProjectEntry
import com.sayto.gtastudio.domain.models.StudioModule
import com.sayto.gtastudio.domain.repositories.ActivityHistoryRepository
import com.sayto.gtastudio.domain.repositories.WorkspaceRepository
import com.sayto.gtastudio.engine.renderware.dff.DffBoundingBox
import com.sayto.gtastudio.engine.renderware.dff.DffBoundingSphere
import com.sayto.gtastudio.engine.renderware.dff.DffCompatibilityReport
import com.sayto.gtastudio.engine.renderware.dff.DffFrame
import com.sayto.gtastudio.engine.renderware.dff.DffGeometry
import com.sayto.gtastudio.engine.renderware.dff.DffMaterial
import com.sayto.gtastudio.engine.renderware.dff.DffModel
import com.sayto.gtastudio.engine.renderware.dff.DffTriangle
import com.sayto.gtastudio.engine.renderware.dff.DffVec3
import com.sayto.gtastudio.engine.world.ColArchiveSummary
import com.sayto.gtastudio.engine.world.ColInspector
import com.sayto.gtastudio.engine.world.DatConfigReader
import com.sayto.gtastudio.engine.world.DatWorldConfig
import com.sayto.gtastudio.engine.world.IdePedDef
import com.sayto.gtastudio.engine.world.IdeWorldParser
import com.sayto.gtastudio.engine.world.IplDocument
import com.sayto.gtastudio.engine.world.IplInstance
import com.sayto.gtastudio.engine.world.IplParkedCar
import com.sayto.gtastudio.engine.world.IplParser
import com.sayto.gtastudio.engine.world.SavedWorldLocation
import com.sayto.gtastudio.engine.world.WorldObjectCatalog
import com.sayto.gtastudio.engine.world.WorldPaletteCategory
import com.sayto.gtastudio.engine.world.WorldPaletteItem
import com.sayto.gtastudio.storage.documentpicker.SafDocumentHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

data class WorldWorkspaceCandidate(
    val relativePath: String,
    val uriString: String,
    val extension: String
)

data class WorldStudioUiState(
    val cursorX: Float = 2495.2f,
    val cursorY: Float = -1686.8f,
    val cursorZ: Float = 13.5f,
    val detectedRegion: String = "Los Santos",
    val savedLocations: List<SavedWorldLocation> = listOf(
        SavedWorldLocation(1L, "Grove Street", "Los Santos", 2495.2f, -1686.8f, 13.5f),
        SavedWorldLocation(2L, "Pershing Square LSPD", "Los Santos", 1544.0f, -1675.5f, 13.6f)
    ),
    val activeIpl: IplDocument = IplParser.parse("# SAYTO World Studio IPL\ninst\nend\ncars\nend", "custom_world.ipl"),
    val selectedInstanceUid: String? = null,
    val selectedCarUid: String? = null,
    val selectedCategory: WorldPaletteCategory = WorldPaletteCategory.ALL,
    val paletteSearch: String = "",
    val workspaceIdeItems: List<WorldPaletteItem> = emptyList(),
    val loadedPedDefs: List<IdePedDef> = emptyList(),
    val colSummary: ColArchiveSummary? = null,
    val datConfig: DatWorldConfig? = null,
    val workspaceFiles: List<WorldWorkspaceCandidate> = emptyList(),
    val preview3dScene: DffModel? = null,
    val show3dPreview: Boolean = false,
    val undoCount: Int = 0,
    val redoCount: Int = 0,
    val scmNoteBanner: String? = null,
    val loadState: OperationState<String> = OperationState.Idle,
    val exportState: OperationState<String> = OperationState.Idle
) {
    val mergedPalette: List<WorldPaletteItem>
        get() = (workspaceIdeItems + WorldObjectCatalog.builtInPalette)
            .distinctBy { "${it.id}_${it.modelName}_${it.category}" }
            .filter { item ->
                val catOk = selectedCategory == WorldPaletteCategory.ALL || item.category == selectedCategory
                val q = paletteSearch.trim().lowercase()
                val searchOk = q.isEmpty() ||
                    item.modelName.lowercase().contains(q) ||
                    item.displayLabel.lowercase().contains(q) ||
                    item.id.toString().contains(q)
                catOk && searchOk
            }

    val selectedInstance: IplInstance?
        get() = activeIpl.instances.firstOrNull { it.uid == selectedInstanceUid }
}

class WorldStudioViewModel(
    private val context: Context,
    private val workspaceRepository: WorkspaceRepository,
    private val activityHistoryRepository: ActivityHistoryRepository,
    private val safDocumentHelper: SafDocumentHelper,
    private val ultimateStudioRepository: UltimateStudioRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(WorldStudioUiState())
    val uiState: StateFlow<WorldStudioUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<IplDocument>()
    private val redoStack = ArrayDeque<IplDocument>()

    init {
        refresh3dPreview()
        ultimateStudioRepository?.let { repo ->
            viewModelScope.launch {
                repo.ensureDefaultLocationsSeeded()
                repo.savedLocations.collect { rows ->
                    _uiState.value = _uiState.value.copy(
                        savedLocations = rows.map {
                            SavedWorldLocation(
                                id = it.id,
                                label = it.label,
                                regionName = it.regionName,
                                x = it.posX,
                                y = it.posY,
                                z = it.posZ,
                                createdAtMillis = it.createdAtMillis
                            )
                        }
                    )
                }
            }
        }
    }

    fun setCursorCoordinates(x: Float, y: Float, z: Float = _uiState.value.cursorZ) {
        val cx = x.coerceIn(-3000f, 3000f)
        val cy = y.coerceIn(-3000f, 3000f)
        val cz = z.coerceIn(-200f, 1500f)
        _uiState.value = _uiState.value.copy(
            cursorX = cx,
            cursorY = cy,
            cursorZ = cz,
            detectedRegion = WorldObjectCatalog.detectRegionName(cx, cy)
        )
        if (_uiState.value.show3dPreview) refresh3dPreview()
    }

    fun addSavedLocation(label: String) {
        val clean = label.trim().ifBlank { "Pin ${(_uiState.value.savedLocations.size + 1)}" }
        val st = _uiState.value
        val item = SavedWorldLocation(
            id = System.currentTimeMillis(),
            label = clean,
            regionName = st.detectedRegion,
            x = st.cursorX,
            y = st.cursorY,
            z = st.cursorZ
        )
        _uiState.value = st.copy(savedLocations = listOf(item) + st.savedLocations)
        ultimateStudioRepository?.let { repo ->
            viewModelScope.launch {
                repo.addLocation(
                    SavedWorldLocationEntity(
                        label = clean,
                        regionName = st.detectedRegion,
                        posX = st.cursorX,
                        posY = st.cursorY,
                        posZ = st.cursorZ
                    )
                )
            }
        }
    }

    fun removeSavedLocation(id: Long) {
        _uiState.value = _uiState.value.copy(
            savedLocations = _uiState.value.savedLocations.filterNot { it.id == id }
        )
        ultimateStudioRepository?.let { repo ->
            viewModelScope.launch {
                repo.removeLocation(id)
            }
        }
    }

    fun selectCategory(category: WorldPaletteCategory) {
        _uiState.value = _uiState.value.copy(selectedCategory = category)
    }

    fun updatePaletteSearch(query: String) {
        _uiState.value = _uiState.value.copy(paletteSearch = query)
    }

    fun toggle3dPreview() {
        val next = !_uiState.value.show3dPreview
        _uiState.value = _uiState.value.copy(show3dPreview = next)
        if (next) refresh3dPreview()
    }

    fun placePaletteItemAtCursor(item: WorldPaletteItem) {
        val st = _uiState.value
        if (item.category == WorldPaletteCategory.PED_DEFINITIONS) {
            val snippet = String.format(
                Locale.US,
                "Ped #%d (%s): IPL 'inst' places static map objects only. Dynamic NPC/police spawning requires SCM/CLEO script at %.2f, %.2f, %.2f.",
                item.id, item.modelName, st.cursorX, st.cursorY, st.cursorZ
            )
            _uiState.value = st.copy(scmNoteBanner = snippet)
            return
        }

        pushUndo(st.activeIpl)
        if (item.category == WorldPaletteCategory.PARKED_CARS) {
            val car = IplParkedCar(
                uid = "car_${System.currentTimeMillis()}_${st.activeIpl.parkedCars.size}",
                posX = st.cursorX,
                posY = st.cursorY,
                posZ = st.cursorZ,
                angleDeg = 0f,
                carId = item.id
            )
            val updated = st.activeIpl.copy(parkedCars = st.activeIpl.parkedCars + car)
            applyUpdatedIpl(updated, selectedCarUid = car.uid)
        } else {
            val (rz, rw) = IplParser.quaternionFromZHeadingDegrees(0f)
            val inst = IplInstance(
                uid = "inst_${System.currentTimeMillis()}_${st.activeIpl.instances.size}",
                modelId = item.id,
                modelName = item.modelName,
                interior = 0,
                posX = st.cursorX,
                posY = st.cursorY,
                posZ = st.cursorZ,
                rotX = 0f,
                rotY = 0f,
                rotZ = rz,
                rotW = rw,
                lodIndex = -1
            )
            val updated = st.activeIpl.copy(instances = st.activeIpl.instances + inst)
            applyUpdatedIpl(updated, selectedInstanceUid = inst.uid)
        }
    }

    fun selectInstance(uid: String?) {
        val inst = _uiState.value.activeIpl.instances.firstOrNull { it.uid == uid }
        _uiState.value = _uiState.value.copy(
            selectedInstanceUid = uid,
            cursorX = inst?.posX ?: _uiState.value.cursorX,
            cursorY = inst?.posY ?: _uiState.value.cursorY,
            cursorZ = inst?.posZ ?: _uiState.value.cursorZ,
            detectedRegion = inst?.let { WorldObjectCatalog.detectRegionName(it.posX, it.posY) }
                ?: _uiState.value.detectedRegion
        )
        if (_uiState.value.show3dPreview) refresh3dPreview()
    }

    fun updateSelectedInstanceTransform(
        dx: Float = 0f,
        dy: Float = 0f,
        dz: Float = 0f,
        newHeadingDeg: Float? = null
    ) {
        val st = _uiState.value
        val target = st.selectedInstance ?: return
        pushUndo(st.activeIpl)
        val (rz, rw) = if (newHeadingDeg != null) {
            IplParser.quaternionFromZHeadingDegrees(newHeadingDeg)
        } else {
            target.rotZ to target.rotW
        }
        val edited = target.copy(
            posX = (target.posX + dx).coerceIn(-3000f, 3000f),
            posY = (target.posY + dy).coerceIn(-3000f, 3000f),
            posZ = (target.posZ + dz).coerceIn(-200f, 1500f),
            rotZ = rz,
            rotW = rw
        )
        val updated = st.activeIpl.copy(
            instances = st.activeIpl.instances.map { if (it.uid == edited.uid) edited else it }
        )
        applyUpdatedIpl(updated, selectedInstanceUid = edited.uid)
    }

    fun duplicateSelectedInstance() {
        val st = _uiState.value
        val target = st.selectedInstance ?: return
        pushUndo(st.activeIpl)
        val copy = target.copy(
            uid = "inst_dup_${System.currentTimeMillis()}",
            posX = (target.posX + 2.5f).coerceIn(-3000f, 3000f)
        )
        val updated = st.activeIpl.copy(instances = st.activeIpl.instances + copy)
        applyUpdatedIpl(updated, selectedInstanceUid = copy.uid)
    }

    fun deleteSelectedInstance() {
        val st = _uiState.value
        val uid = st.selectedInstanceUid ?: return
        pushUndo(st.activeIpl)
        val updated = st.activeIpl.copy(instances = st.activeIpl.instances.filterNot { it.uid == uid })
        applyUpdatedIpl(updated, selectedInstanceUid = updated.instances.firstOrNull()?.uid)
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_uiState.value.activeIpl)
        _uiState.value = _uiState.value.copy(
            activeIpl = prev,
            selectedInstanceUid = prev.instances.firstOrNull()?.uid,
            undoCount = undoStack.size,
            redoCount = redoStack.size
        )
        if (_uiState.value.show3dPreview) refresh3dPreview()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_uiState.value.activeIpl)
        _uiState.value = _uiState.value.copy(
            activeIpl = next,
            selectedInstanceUid = next.instances.firstOrNull()?.uid,
            undoCount = undoStack.size,
            redoCount = redoStack.size
        )
        if (_uiState.value.show3dPreview) refresh3dPreview()
    }

    fun scanWorkspaceWorldFiles() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(loadState = OperationState.Loading(message = "Scanning workspace..."))
            val ws = workspaceRepository.loadCurrentWorkspace()
            val rootUri = ws?.treeUriString?.let { Uri.parse(it) }
            if (rootUri == null) {
                _uiState.value = _uiState.value.copy(loadState = OperationState.Error("No SAF GTA workspace configured."))
                return@launch
            }
            val found = withContext(Dispatchers.IO) {
                val list = mutableListOf<WorldWorkspaceCandidate>()
                val queue = ArrayDeque<Pair<Uri, String>>()
                queue.addLast(rootUri to "")
                var visitedDirs = 0
                while (queue.isNotEmpty() && visitedDirs < 60 && list.size < 120) {
                    val (dirUri, prefix) = queue.removeFirst()
                    visitedDirs++
                    for (child in safDocumentHelper.listChildren(dirUri)) {
                        val rel = if (prefix.isEmpty()) child.name else "$prefix/${child.name}"
                        if (child.isDirectory) {
                            val lower = child.name.lowercase()
                            if (lower in setOf("data", "maps", "audio", "models", "files", "la", "sf", "vg", "country", "generic", "interior")) {
                                queue.addLast(child.uri to rel)
                            }
                        } else {
                            val ext = child.name.substringAfterLast('.', "").lowercase()
                            if (ext in setOf("ipl", "ide", "col", "dat")) {
                                list += WorldWorkspaceCandidate(rel, child.uri.toString(), ext)
                            }
                        }
                    }
                }
                list.sortedBy { it.relativePath }
            }
            _uiState.value = _uiState.value.copy(
                workspaceFiles = found,
                loadState = OperationState.Success("Found ${found.size} world files")
            )
        }
    }

    fun loadWorldFileUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(loadState = OperationState.Loading(message = "Loading world file..."))
            val meta = withContext(Dispatchers.IO) { safDocumentHelper.querySingleFileMetadata(uri) }
            val fileName = meta?.fileName ?: uri.lastPathSegment ?: "world.ipl"
            val ext = fileName.substringAfterLast('.', "").lowercase()

            when (ext) {
                "ipl" -> {
                    val text = readTextSafely(uri)
                    if (text == null) {
                        _uiState.value = _uiState.value.copy(loadState = OperationState.Error("Cannot read $fileName"))
                        return@launch
                    }
                    val doc = IplParser.parse(text, fileName)
                    undoStack.clear()
                    redoStack.clear()
                    val first = doc.instances.firstOrNull()
                    _uiState.value = _uiState.value.copy(
                        activeIpl = doc,
                        selectedInstanceUid = first?.uid,
                        cursorX = first?.posX ?: _uiState.value.cursorX,
                        cursorY = first?.posY ?: _uiState.value.cursorY,
                        cursorZ = first?.posZ ?: _uiState.value.cursorZ,
                        detectedRegion = first?.let { WorldObjectCatalog.detectRegionName(it.posX, it.posY) }
                            ?: _uiState.value.detectedRegion,
                        undoCount = 0,
                        redoCount = 0,
                        loadState = OperationState.Success("$fileName (${doc.instances.size} inst, ${doc.parkedCars.size} cars)")
                    )
                    if (_uiState.value.show3dPreview) refresh3dPreview()
                }
                "ide" -> {
                    val text = readTextSafely(uri) ?: run {
                        _uiState.value = _uiState.value.copy(loadState = OperationState.Error("Cannot read $fileName"))
                        return@launch
                    }
                    val parsed = IdeWorldParser.parse(text)
                    val items = parsed.objects.map {
                        WorldPaletteItem(
                            id = it.id,
                            modelName = it.modelName,
                            displayLabel = "${it.modelName} (#${it.id})",
                            category = WorldPaletteCategory.BUILDINGS,
                            sourceTag = fileName
                        )
                    } + parsed.peds.map {
                        WorldPaletteItem(
                            id = it.id,
                            modelName = it.modelName,
                            displayLabel = "${it.modelName} [${it.defaultPedType}]",
                            category = WorldPaletteCategory.PED_DEFINITIONS,
                            sourceTag = fileName
                        )
                    }
                    _uiState.value = _uiState.value.copy(
                        workspaceIdeItems = (items + _uiState.value.workspaceIdeItems).distinctBy { "${it.id}_${it.modelName}" },
                        loadedPedDefs = parsed.peds,
                        loadState = OperationState.Success("$fileName (${parsed.objects.size} objs, ${parsed.peds.size} peds)")
                    )
                }
                "col" -> {
                    val bytes = readBytesSafely(uri) ?: run {
                        _uiState.value = _uiState.value.copy(loadState = OperationState.Error("Cannot read $fileName"))
                        return@launch
                    }
                    val summary = withContext(Dispatchers.Default) { ColInspector.inspectBytes(bytes, fileName) }
                    _uiState.value = _uiState.value.copy(
                        colSummary = summary,
                        loadState = if (summary.isValid) {
                            OperationState.Success(summary.notes)
                        } else {
                            OperationState.Unsupported(summary.notes)
                        }
                    )
                }
                "dat" -> {
                    val text = readTextSafely(uri) ?: run {
                        _uiState.value = _uiState.value.copy(loadState = OperationState.Error("Cannot read $fileName"))
                        return@launch
                    }
                    val cfg = DatConfigReader.parse(text, fileName)
                    _uiState.value = _uiState.value.copy(
                        datConfig = cfg,
                        loadState = OperationState.Success("$fileName (${cfg.iplPaths.size} IPL, ${cfg.idePaths.size} IDE)")
                    )
                }
                else -> {
                    _uiState.value = _uiState.value.copy(loadState = OperationState.Unsupported(".$ext"))
                }
            }
            recordHistory("world_loaded_$ext", fileName, ext, meta?.sizeBytes ?: 0L, ActivityStatus.SUCCESS)
        }
    }

    fun exportIplToUri(destUri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(exportState = OperationState.Loading(message = "Exporting IPL..."))
            val doc = _uiState.value.activeIpl
            val serialized = withContext(Dispatchers.Default) { IplParser.serialize(doc) }
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(destUri, "wt")?.use { out ->
                        out.write(serialized.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } != null
                }.getOrDefault(false)
            }
            if (ok) {
                _uiState.value = _uiState.value.copy(
                    exportState = OperationState.Success("${doc.fileName} exported (${doc.instances.size} inst)")
                )
                recordHistory("world_ipl_exported", doc.fileName, "ipl", serialized.length.toLong(), ActivityStatus.SUCCESS)
            } else {
                _uiState.value = _uiState.value.copy(
                    exportState = OperationState.Error("Failed writing IPL via SAF")
                )
            }
        }
    }

    private fun pushUndo(doc: IplDocument) {
        undoStack.addLast(doc)
        if (undoStack.size > 25) undoStack.removeFirst()
        redoStack.clear()
    }

    private fun applyUpdatedIpl(
        doc: IplDocument,
        selectedInstanceUid: String? = _uiState.value.selectedInstanceUid,
        selectedCarUid: String? = _uiState.value.selectedCarUid
    ) {
        _uiState.value = _uiState.value.copy(
            activeIpl = doc,
            selectedInstanceUid = selectedInstanceUid,
            selectedCarUid = selectedCarUid,
            undoCount = undoStack.size,
            redoCount = redoStack.size
        )
        if (_uiState.value.show3dPreview) refresh3dPreview()
    }

    private fun refresh3dPreview() {
        val st = _uiState.value
        val cx = st.cursorX
        val cy = st.cursorY
        val cz = st.cursorZ
        val nearby = st.activeIpl.instances
            .sortedBy {
                val dx = it.posX - cx
                val dy = it.posY - cy
                dx * dx + dy * dy
            }
            .take(16)

        val verts = mutableListOf<DffVec3>()
        val tris = mutableListOf<DffTriangle>()
        val mats = mutableListOf<DffMaterial>()

        fun addBox(bx: Float, by: Float, bz: Float, halfW: Float, height: Float, argb: Int) {
            val matIdx = mats.size
            mats += DffMaterial(colorRgba = argb)
            val base = verts.size
            verts += DffVec3(bx - halfW, by - halfW, bz)
            verts += DffVec3(bx + halfW, by - halfW, bz)
            verts += DffVec3(bx + halfW, by + halfW, bz)
            verts += DffVec3(bx - halfW, by + halfW, bz)
            verts += DffVec3(bx - halfW, by - halfW, bz + height)
            verts += DffVec3(bx + halfW, by - halfW, bz + height)
            verts += DffVec3(bx + halfW, by + halfW, bz + height)
            verts += DffVec3(bx - halfW, by + halfW, bz + height)
            val cubeTris = listOf(
                0 to 1 to 2, 0 to 2 to 3,
                4 to 5 to 6, 4 to 6 to 7,
                0 to 1 to 5, 0 to 5 to 4,
                2 to 3 to 7, 2 to 7 to 6,
                1 to 2 to 6, 1 to 6 to 5,
                3 to 0 to 4, 3 to 4 to 7
            )
            cubeTris.forEach { (ab, c) ->
                tris += DffTriangle(base + ab.first, base + ab.second, base + c, matIdx)
            }
        }

        // Cursor target marker (bright cyan pillar)
        addBox(0f, 0f, 0f, 0.7f, 2.8f, 0xFF00E5FF.toInt())

        // Ground reference pad
        addBox(0f, 0f, -0.25f, 12f, 0.2f, 0xFF24243A.toInt())

        nearby.forEach { inst ->
            val rx = (inst.posX - cx).coerceIn(-25f, 25f)
            val ry = (inst.posY - cy).coerceIn(-25f, 25f)
            val rz = (inst.posZ - cz).coerceIn(-5f, 15f)
            val color = if (inst.uid == st.selectedInstanceUid) 0xFFFFB300.toInt() else 0xFF8B5CF6.toInt()
            addBox(rx, ry, rz, 0.9f, 2.2f, color)
        }

        val geom = DffGeometry(
            flags = 0,
            numUvSets = 0,
            vertices = verts,
            normals = emptyList(),
            prelitColors = emptyList(),
            textureCoordinates = emptyList(),
            triangles = tris,
            materials = mats,
            boundingSphere = DffBoundingSphere(0f, 0f, 0f, 16f),
            boundingBox = DffBoundingBox(DffVec3(-14f, -14f, -1f), DffVec3(14f, 14f, 6f)),
            hasPositionsFlag = true,
            hasNormalsFlag = false,
            isNativeGeometry = false
        )
        _uiState.value = _uiState.value.copy(
            preview3dScene = DffModel(
                modelName = "world_sector_preview",
                fileSizeBytes = 0L,
                libraryId = RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID,
                libraryVersion = "3.6.0.3",
                frames = listOf(DffFrame(name = "world_root")),
                geometries = listOf(geom),
                atomics = emptyList(),
                clumpExtensions = emptyList(),
                compatibility = DffCompatibilityReport(true, true, false, false, emptyList(), emptyList())
            )
        )
    }

    private suspend fun readTextSafely(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrNull()
    }

    private suspend fun readBytesSafely(uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull()
    }

    private suspend fun recordHistory(actionKey: String, name: String, ext: String, sizeBytes: Long, status: ActivityStatus) {
        activityHistoryRepository.recordRecentProject(
            RecentProjectEntry(
                name = name,
                uriString = name,
                module = StudioModule.ARCHIVE,
                extension = ext,
                sizeBytes = sizeBytes,
                openedAtMillis = System.currentTimeMillis()
            )
        )
        activityHistoryRepository.recordActivity(actionKey, name, StudioModule.ARCHIVE, status)
    }

    class Factory(
        private val context: Context,
        private val workspaceRepository: WorkspaceRepository,
        private val activityHistoryRepository: ActivityHistoryRepository,
        private val safDocumentHelper: SafDocumentHelper,
        private val ultimateStudioRepository: UltimateStudioRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WorldStudioViewModel(
                context.applicationContext,
                workspaceRepository,
                activityHistoryRepository,
                safDocumentHelper,
                ultimateStudioRepository
            ) as T
        }
    }
}
