package com.sayto.gtastudio.features.vehicle

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sayto.gtastudio.domain.models.ActivityStatus
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.RecentProjectEntry
import com.sayto.gtastudio.domain.models.SelectedFileMetadata
import com.sayto.gtastudio.domain.models.StudioModule
import com.sayto.gtastudio.domain.repositories.ActivityHistoryRepository
import com.sayto.gtastudio.domain.repositories.WorkspaceRepository
import com.sayto.gtastudio.engine.renderware.dff.DffModel
import com.sayto.gtastudio.engine.renderware.dff.DffTransformEditor
import com.sayto.gtastudio.engine.renderware.dff.ModelEditingSession
import com.sayto.gtastudio.engine.renderware.dff.RealDffReader
import com.sayto.gtastudio.engine.renderware.dff.RealDffWriter
import com.sayto.gtastudio.engine.renderware.txd.RawRgbaImage
import com.sayto.gtastudio.engine.renderware.txd.RealTxdReader
import com.sayto.gtastudio.engine.renderware.txd.RealTxdWriter
import com.sayto.gtastudio.engine.renderware.txd.TxdDictionary
import com.sayto.gtastudio.engine.renderware.txd.TxdPixelFormat
import com.sayto.gtastudio.engine.textures.TextureCodecImpl
import com.sayto.gtastudio.engine.vehicle.HandlingDocument
import com.sayto.gtastudio.engine.vehicle.HandlingEditorEngine
import com.sayto.gtastudio.engine.vehicle.HandlingPreset
import com.sayto.gtastudio.engine.vehicle.HandlingValidationWarning
import com.sayto.gtastudio.engine.vehicle.ParsedVehicleHandling
import com.sayto.gtastudio.engine.vehicle.VehicleLiveryCompositor
import com.sayto.gtastudio.storage.documentpicker.SafDocumentHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class VehicleStudioUiState(
    val activeTabIndex: Int = 0,
    val selectedFile: SelectedFileMetadata? = null,
    val companionTxd: SelectedFileMetadata? = null,
    val companionTxdDictionary: TxdDictionary? = null,
    val selectedTxdTextureIndex: Int = 0,
    val txdPreviewBitmap: Bitmap? = null,
    val loadedDecalRaw: RawRgbaImage? = null,
    val loadedDecalName: String? = null,
    val decalPlacement: VehicleLiveryCompositor.DecalPlacement = VehicleLiveryCompositor.DecalPlacement(),
    val txdHasUnsavedChanges: Boolean = false,
    val txdExportState: OperationState<String> = OperationState.Idle,
    val editingSession: ModelEditingSession? = null,
    val loadState: OperationState<DffModel> = OperationState.Idle,
    val exportState: OperationState<String> = OperationState.Idle,
    // Handling.cfg Editor State
    val handlingDocument: HandlingDocument? = null,
    val handlingFileName: String? = null,
    val handlingSearchQuery: String = "",
    val selectedHandling: ParsedVehicleHandling? = null,
    val handlingWarnings: List<HandlingValidationWarning> = emptyList(),
    val handlingHasChanges: Boolean = false,
    val handlingStatusState: OperationState<String> = OperationState.Idle
) {
    val activeModel: DffModel? get() = editingSession?.currentModel
    val selectedGeometryIndex: Int get() = editingSession?.selectedGeometryIndex ?: 0
    val selectedMaterialIndex: Int get() = editingSession?.selectedMaterialIndex ?: 0

    val filteredHandlingEntries: List<ParsedVehicleHandling>
        get() {
            val entries = handlingDocument?.entries.orEmpty()
            val q = handlingSearchQuery.trim().lowercase()
            if (q.isEmpty()) return entries
            return entries.filter { it.identifier.lowercase().contains(q) }
        }
}

class VehicleStudioViewModel(
    private val context: Context,
    private val workspaceRepository: WorkspaceRepository,
    private val activityHistoryRepository: ActivityHistoryRepository,
    private val safDocumentHelper: SafDocumentHelper,
    private val dffReader: RealDffReader,
    private val dffWriter: RealDffWriter,
    private val txdReader: RealTxdReader,
    private val txdWriter: RealTxdWriter,
    private val textureCodec: TextureCodecImpl
) : ViewModel() {

    private val _uiState = MutableStateFlow(VehicleStudioUiState())
    val uiState: StateFlow<VehicleStudioUiState> = _uiState.asStateFlow()

    private var loadModelJob: Job? = null
    private var loadTxdJob: Job? = null
    private var exportJob: Job? = null
    private var txdOperationJob: Job? = null
    private var handlingJob: Job? = null

    val recentVehicleModels: StateFlow<List<RecentProjectEntry>> =
        activityHistoryRepository.recentProjectsFlow
            .map { list -> list.filter { it.module == StudioModule.VEHICLE } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyList()
            )

    fun selectTab(index: Int) {
        _uiState.value = _uiState.value.copy(activeTabIndex = index.coerceIn(0, 2))
    }

    fun onVehicleFileSelected(uri: Uri) {
        loadModelJob?.cancel()
        loadModelJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                loadState = OperationState.Loading(),
                exportState = OperationState.Idle
            )
            when (val metaRes = workspaceRepository.readFileMetadata(uri)) {
                is OperationState.Success -> {
                    val meta = metaRes.data
                    val ext = meta.extension.lowercase()
                    if (ext != "dff") {
                        _uiState.value = _uiState.value.copy(
                            selectedFile = meta,
                            editingSession = null,
                            loadState = OperationState.Unsupported(".$ext (requires RenderWare .DFF)")
                        )
                        activityHistoryRepository.recordActivity(
                            actionKey = "vehicle_file_selected",
                            targetName = meta.fileName,
                            module = StudioModule.VEHICLE,
                            status = ActivityStatus.WARNING
                        )
                        return@launch
                    }

                    when (val parseRes = dffReader.loadDffModel(uri, meta.fileName, meta.sizeBytes)) {
                        is OperationState.Success -> {
                            val model = parseRes.data
                            val session = ModelEditingSession(
                                originalModel = model,
                                currentModel = model,
                                selectedGeometryIndex = 0,
                                selectedMaterialIndex = 0
                            )
                            _uiState.value = _uiState.value.copy(
                                selectedFile = meta,
                                editingSession = session,
                                loadState = OperationState.Success(model)
                            )
                            activityHistoryRepository.recordRecentProject(
                                RecentProjectEntry(
                                    name = meta.fileName,
                                    uriString = meta.uriString,
                                    module = StudioModule.VEHICLE,
                                    extension = meta.extension,
                                    sizeBytes = meta.sizeBytes,
                                    openedAtMillis = System.currentTimeMillis()
                                )
                            )
                            activityHistoryRepository.recordActivity(
                                actionKey = "vehicle_file_selected",
                                targetName = meta.fileName,
                                module = StudioModule.VEHICLE,
                                status = ActivityStatus.SUCCESS
                            )
                        }
                        is OperationState.Error -> {
                            _uiState.value = _uiState.value.copy(
                                selectedFile = meta,
                                editingSession = null,
                                loadState = parseRes
                            )
                        }
                        is OperationState.Unsupported -> {
                            _uiState.value = _uiState.value.copy(
                                selectedFile = meta,
                                editingSession = null,
                                loadState = parseRes
                            )
                        }
                        else -> Unit
                    }
                }
                is OperationState.Error -> {
                    _uiState.value = _uiState.value.copy(loadState = metaRes)
                }
                else -> Unit
            }
        }
    }

    fun onCompanionTxdSelected(uri: Uri) {
        loadTxdJob?.cancel()
        loadTxdJob = viewModelScope.launch {
            val meta = (workspaceRepository.readFileMetadata(uri) as? OperationState.Success)?.data
            val txd = (txdReader.loadTxdDictionary(uri) as? OperationState.Success)?.data
            val preview = withContext(Dispatchers.Default) {
                txd?.textures?.firstOrNull()?.decodedRgba?.let {
                    textureCodec.rawRgbaToPreviewBitmap(it, "veh_txd_${meta?.fileName}_0", 512)
                }
            }
            _uiState.value = _uiState.value.copy(
                companionTxd = meta,
                companionTxdDictionary = txd,
                selectedTxdTextureIndex = 0,
                txdPreviewBitmap = preview,
                txdHasUnsavedChanges = false,
                txdExportState = OperationState.Idle
            )
            if (meta != null) {
                activityHistoryRepository.recordActivity(
                    actionKey = "vehicle_file_selected",
                    targetName = meta.fileName,
                    module = StudioModule.VEHICLE,
                    status = if (txd != null) ActivityStatus.SUCCESS else ActivityStatus.INFO
                )
            }
        }
    }

    fun selectTxdTexture(index: Int) {
        val dict = _uiState.value.companionTxdDictionary ?: return
        if (index !in dict.textures.indices) return
        viewModelScope.launch {
            val entry = dict.textures[index]
            val bmp = withContext(Dispatchers.Default) {
                entry.decodedRgba?.let {
                    textureCodec.rawRgbaToPreviewBitmap(it, "veh_txd_sel_${entry.name}_${System.identityHashCode(it)}", 512)
                }
            }
            _uiState.value = _uiState.value.copy(
                selectedTxdTextureIndex = index,
                txdPreviewBitmap = bmp
            )
        }
    }

    fun replaceSelectedTxdTextureWithImage(uri: Uri) {
        val dict = _uiState.value.companionTxdDictionary ?: return
        val idx = _uiState.value.selectedTxdTextureIndex
        val existing = dict.textures.getOrNull(idx) ?: return
        txdOperationJob?.cancel()
        txdOperationJob = viewModelScope.launch {
            val ext = (workspaceRepository.readFileMetadata(uri) as? OperationState.Success)?.data?.extension
            when (val decodedRes = withContext(Dispatchers.IO) { textureCodec.decodeUriToRawRgba(uri, ext) }) {
                is OperationState.Success -> {
                    val raw = decodedRes.data
                    val updatedEntry = existing.copy(
                        width = raw.width,
                        height = raw.height,
                        decodedRgba = raw,
                        hasAlpha = true,
                        pixelFormat = if (existing.pixelFormat == TxdPixelFormat.DXT1) TxdPixelFormat.DXT5 else existing.pixelFormat,
                        isSupported = true
                    )
                    val list = dict.textures.toMutableList().apply { set(idx, updatedEntry) }
                    val newDict = dict.copy(textures = list)
                    val bmp = withContext(Dispatchers.Default) {
                        textureCodec.rawRgbaToPreviewBitmap(raw, "veh_txd_rep_${System.currentTimeMillis()}", 512)
                    }
                    _uiState.value = _uiState.value.copy(
                        companionTxdDictionary = newDict,
                        txdPreviewBitmap = bmp,
                        txdHasUnsavedChanges = true,
                        txdExportState = OperationState.Idle
                    )
                }
                is OperationState.Error -> _uiState.value = _uiState.value.copy(txdExportState = decodedRes)
                is OperationState.Unsupported -> _uiState.value = _uiState.value.copy(txdExportState = decodedRes)
                else -> Unit
            }
        }
    }

    fun loadDecalOverlayImage(uri: Uri) {
        txdOperationJob?.cancel()
        txdOperationJob = viewModelScope.launch {
            val meta = (workspaceRepository.readFileMetadata(uri) as? OperationState.Success)?.data
            when (val decodedRes = withContext(Dispatchers.IO) { textureCodec.decodeUriToRawRgba(uri, meta?.extension) }) {
                is OperationState.Success -> {
                    _uiState.value = _uiState.value.copy(
                        loadedDecalRaw = decodedRes.data,
                        loadedDecalName = meta?.fileName ?: "decal.png",
                        txdExportState = OperationState.Idle
                    )
                }
                is OperationState.Error -> _uiState.value = _uiState.value.copy(txdExportState = decodedRes)
                is OperationState.Unsupported -> _uiState.value = _uiState.value.copy(txdExportState = decodedRes)
                else -> Unit
            }
        }
    }

    fun updateDecalPlacement(placement: VehicleLiveryCompositor.DecalPlacement) {
        _uiState.value = _uiState.value.copy(decalPlacement = placement)
    }

    fun applyDecalOverlayToSelectedTxdTexture() {
        val dict = _uiState.value.companionTxdDictionary ?: return
        val idx = _uiState.value.selectedTxdTextureIndex
        val existing = dict.textures.getOrNull(idx) ?: return
        val baseRaw = existing.decodedRgba ?: return
        val decalRaw = _uiState.value.loadedDecalRaw ?: return
        val placement = _uiState.value.decalPlacement

        txdOperationJob?.cancel()
        txdOperationJob = viewModelScope.launch {
            val composited = VehicleLiveryCompositor.compositeDecal(baseRaw, decalRaw, placement)
            val updatedEntry = existing.copy(
                decodedRgba = composited,
                hasAlpha = true,
                pixelFormat = if (existing.pixelFormat == TxdPixelFormat.DXT1) TxdPixelFormat.DXT5 else existing.pixelFormat,
                isSupported = true
            )
            val list = dict.textures.toMutableList().apply { set(idx, updatedEntry) }
            val newDict = dict.copy(textures = list)
            val bmp = withContext(Dispatchers.Default) {
                textureCodec.rawRgbaToPreviewBitmap(composited, "veh_txd_decal_${System.currentTimeMillis()}", 512)
            }
            _uiState.value = _uiState.value.copy(
                companionTxdDictionary = newDict,
                txdPreviewBitmap = bmp,
                txdHasUnsavedChanges = true,
                txdExportState = OperationState.Idle
            )
        }
    }

    fun exportCompanionTxd(destinationUri: Uri) {
        val dict = _uiState.value.companionTxdDictionary ?: return
        txdOperationJob?.cancel()
        txdOperationJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(txdExportState = OperationState.Loading())
            when (val res = txdWriter.exportDictionary(dict, destinationUri)) {
                is OperationState.Success -> {
                    _uiState.value = _uiState.value.copy(
                        txdHasUnsavedChanges = false,
                        txdExportState = OperationState.Success(_uiState.value.companionTxd?.fileName ?: "vehicle.txd")
                    )
                }
                is OperationState.Error -> _uiState.value = _uiState.value.copy(txdExportState = res)
                is OperationState.Unsupported -> _uiState.value = _uiState.value.copy(txdExportState = res)
                else -> Unit
            }
        }
    }

    fun selectGeometry(index: Int) {
        val session = _uiState.value.editingSession ?: return
        if (index !in session.currentModel.geometries.indices) return
        _uiState.value = _uiState.value.copy(
            editingSession = session.copy(selectedGeometryIndex = index, selectedMaterialIndex = 0)
        )
    }

    fun toggleGeometryVisibility(index: Int) {
        val session = _uiState.value.editingSession ?: return
        val updated = DffTransformEditor.toggleGeometryVisibility(session.currentModel, index)
        _uiState.value = _uiState.value.copy(
            editingSession = session.copy(currentModel = updated)
        )
    }

    fun showAllGeometries() {
        val session = _uiState.value.editingSession ?: return
        val updated = DffTransformEditor.showAllGeometries(session.currentModel)
        _uiState.value = _uiState.value.copy(
            editingSession = session.copy(currentModel = updated)
        )
    }

    fun selectMaterial(index: Int) {
        val session = _uiState.value.editingSession ?: return
        _uiState.value = _uiState.value.copy(
            editingSession = session.copy(selectedMaterialIndex = index)
        )
    }

    fun translateSelectedGeometry(dx: Float, dy: Float, dz: Float) {
        val session = _uiState.value.editingSession ?: return
        val updated = DffTransformEditor.translateGeometry(
            session.currentModel,
            session.selectedGeometryIndex,
            dx, dy, dz
        )
        _uiState.value = _uiState.value.copy(
            editingSession = session.copy(
                currentModel = updated,
                changedProperties = session.changedProperties + "translate"
            ),
            exportState = OperationState.Idle
        )
    }

    fun rotateSelectedGeometry(rx: Float, ry: Float, rz: Float) {
        val session = _uiState.value.editingSession ?: return
        val updated = DffTransformEditor.rotateGeometryEuler(
            session.currentModel,
            session.selectedGeometryIndex,
            rx, ry, rz
        )
        _uiState.value = _uiState.value.copy(
            editingSession = session.copy(
                currentModel = updated,
                changedProperties = session.changedProperties + "rotate"
            ),
            exportState = OperationState.Idle
        )
    }

    fun scaleSelectedGeometry(sx: Float, sy: Float, sz: Float) {
        val session = _uiState.value.editingSession ?: return
        val updated = DffTransformEditor.scaleGeometry(
            session.currentModel,
            session.selectedGeometryIndex,
            sx, sy, sz
        )
        _uiState.value = _uiState.value.copy(
            editingSession = session.copy(
                currentModel = updated,
                changedProperties = session.changedProperties + "scale"
            ),
            exportState = OperationState.Idle
        )
    }

    fun nudgeFramePosition(frameIndex: Int, dx: Float, dy: Float, dz: Float) {
        val session = _uiState.value.editingSession ?: return
        val updated = DffTransformEditor.translateFramePosition(session.currentModel, frameIndex, dx, dy, dz)
        _uiState.value = _uiState.value.copy(
            editingSession = session.copy(
                currentModel = updated,
                changedProperties = session.changedProperties + "frame_pos"
            ),
            exportState = OperationState.Idle
        )
    }

    fun centerModel() {
        val session = _uiState.value.editingSession ?: return
        val updated = DffTransformEditor.centerEntireModel(session.currentModel)
        _uiState.value = _uiState.value.copy(
            editingSession = session.copy(
                currentModel = updated,
                changedProperties = session.changedProperties + "center"
            ),
            exportState = OperationState.Idle
        )
    }

    fun resetModelToOriginal() {
        val session = _uiState.value.editingSession ?: return
        _uiState.value = _uiState.value.copy(
            editingSession = session.copy(
                currentModel = session.originalModel,
                changedProperties = emptySet()
            ),
            exportState = OperationState.Idle
        )
    }

    fun assignMaterialColor(colorRgba: Int) {
        val session = _uiState.value.editingSession ?: return
        val updated = DffTransformEditor.assignMaterialColor(
            session.currentModel,
            session.selectedGeometryIndex,
            session.selectedMaterialIndex,
            colorRgba
        )
        _uiState.value = _uiState.value.copy(
            editingSession = session.copy(
                currentModel = updated,
                changedProperties = session.changedProperties + "material_color"
            ),
            exportState = OperationState.Idle
        )
    }

    fun assignTextureName(textureName: String) {
        val session = _uiState.value.editingSession ?: return
        val updated = DffTransformEditor.assignTextureReference(
            session.currentModel,
            session.selectedGeometryIndex,
            session.selectedMaterialIndex,
            textureName
        )
        _uiState.value = _uiState.value.copy(
            editingSession = session.copy(
                currentModel = updated,
                changedProperties = session.changedProperties + "texture_ref"
            ),
            exportState = OperationState.Idle
        )
    }

    fun exportModifiedDff(destinationUri: Uri) {
        val model = _uiState.value.activeModel ?: return
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(exportState = OperationState.Loading())
            when (val res = dffWriter.exportDffModel(model, destinationUri)) {
                is OperationState.Success -> {
                    val session = _uiState.value.editingSession
                    _uiState.value = _uiState.value.copy(
                        editingSession = session?.copy(changedProperties = emptySet()),
                        exportState = OperationState.Success(model.modelName ?: "model.dff")
                    )
                    activityHistoryRepository.recordActivity(
                        actionKey = "vehicle_file_selected",
                        targetName = "${model.modelName ?: "model.dff"} (exported)",
                        module = StudioModule.VEHICLE,
                        status = ActivityStatus.SUCCESS
                    )
                }
                is OperationState.Error -> _uiState.value = _uiState.value.copy(exportState = res)
                is OperationState.Unsupported -> _uiState.value = _uiState.value.copy(exportState = res)
                else -> Unit
            }
        }
    }

    // Handling.cfg Editor Actions

    fun loadHandlingFromWorkspace() {
        handlingJob?.cancel()
        handlingJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(handlingStatusState = OperationState.Loading())
            val ws = workspaceRepository.loadCurrentWorkspace()
            val treeStr = ws.treeUriString ?: run {
                _uiState.value = _uiState.value.copy(
                    handlingStatusState = OperationState.Error("No active GTA SA workspace folder selected.")
                )
                return@launch
            }
            val found = withContext(Dispatchers.IO) {
                safDocumentHelper.findNodeAtRelativePath(Uri.parse(treeStr), "data/handling.cfg")
                    ?: safDocumentHelper.findNodeAtRelativePath(Uri.parse(treeStr), "handling.cfg")
            }
            if (found == null) {
                _uiState.value = _uiState.value.copy(
                    handlingStatusState = OperationState.Error("handling.cfg was not found in the active GTA workspace.")
                )
                return@launch
            }
            loadHandlingFromUri(found.uri, found.name)
        }
    }

    fun loadHandlingFromUri(uri: Uri, fileNameHint: String? = null) {
        handlingJob?.cancel()
        handlingJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(handlingStatusState = OperationState.Loading())
            try {
                val metaName = fileNameHint
                    ?: (workspaceRepository.readFileMetadata(uri) as? OperationState.Success)?.data?.fileName
                    ?: "handling.cfg"
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
                } ?: throw IllegalStateException("Unable to read handling.cfg stream.")

                val doc = withContext(Dispatchers.Default) { HandlingEditorEngine.parseHandlingDocument(text) }
                if (doc.entries.isEmpty()) {
                    _uiState.value = _uiState.value.copy(
                        handlingStatusState = OperationState.Error("No valid vehicle rows found in $metaName.")
                    )
                    return@launch
                }
                val modelHint = _uiState.value.selectedFile?.fileName?.substringBeforeLast('.')?.uppercase()
                val firstMatch = doc.entries.firstOrNull {
                    modelHint != null && it.identifier.equals(modelHint, ignoreCase = true)
                } ?: doc.entries.first()

                _uiState.value = _uiState.value.copy(
                    handlingDocument = doc,
                    handlingFileName = metaName,
                    selectedHandling = firstMatch,
                    handlingWarnings = HandlingEditorEngine.validate(firstMatch),
                    handlingHasChanges = false,
                    handlingStatusState = OperationState.Success("Loaded ${doc.entries.size} vehicles")
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    handlingStatusState = OperationState.Error(e.message ?: "Failed to load handling.cfg", e)
                )
            }
        }
    }

    fun updateHandlingSearch(query: String) {
        _uiState.value = _uiState.value.copy(handlingSearchQuery = query)
    }

    fun selectHandlingEntry(entry: ParsedVehicleHandling) {
        _uiState.value = _uiState.value.copy(
            selectedHandling = entry,
            handlingWarnings = HandlingEditorEngine.validate(entry),
            handlingStatusState = OperationState.Idle
        )
    }

    fun updateSelectedHandling(transform: (ParsedVehicleHandling) -> ParsedVehicleHandling) {
        val current = _uiState.value.selectedHandling ?: return
        val doc = _uiState.value.handlingDocument ?: return
        val updated = transform(current)
        val updatedDocText = HandlingEditorEngine.applyEntryToDocument(doc.rawContent, updated)
        val updatedEntries = doc.entries.map { if (it.identifier == updated.identifier) updated else it }
        _uiState.value = _uiState.value.copy(
            handlingDocument = doc.copy(rawContent = updatedDocText, entries = updatedEntries),
            selectedHandling = updated,
            handlingWarnings = HandlingEditorEngine.validate(updated),
            handlingHasChanges = true,
            handlingStatusState = OperationState.Idle
        )
    }

    fun applyHandlingPreset(preset: HandlingPreset) {
        updateSelectedHandling { HandlingEditorEngine.applyPreset(it, preset) }
    }

    fun exportHandlingCfg(destinationUri: Uri) {
        val doc = _uiState.value.handlingDocument ?: return
        handlingJob?.cancel()
        handlingJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(handlingStatusState = OperationState.Loading())
            try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(destinationUri, "w")?.use { out ->
                        out.write(doc.rawContent.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: throw IllegalStateException("Cannot write handling.cfg destination.")
                }
                _uiState.value = _uiState.value.copy(
                    handlingHasChanges = false,
                    handlingStatusState = OperationState.Success("Exported handling.cfg (${doc.entries.size} entries)")
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    handlingStatusState = OperationState.Error(e.message ?: "Failed to export handling.cfg", e)
                )
            }
        }
    }

    class Factory(
        private val context: Context,
        private val workspaceRepository: WorkspaceRepository,
        private val activityHistoryRepository: ActivityHistoryRepository,
        private val safDocumentHelper: SafDocumentHelper,
        private val dffReader: RealDffReader,
        private val dffWriter: RealDffWriter,
        private val txdReader: RealTxdReader,
        private val txdWriter: RealTxdWriter,
        private val textureCodec: TextureCodecImpl
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return VehicleStudioViewModel(
                context = context.applicationContext,
                workspaceRepository = workspaceRepository,
                activityHistoryRepository = activityHistoryRepository,
                safDocumentHelper = safDocumentHelper,
                dffReader = dffReader,
                dffWriter = dffWriter,
                txdReader = txdReader,
                txdWriter = txdWriter,
                textureCodec = textureCodec
            ) as T
        }
    }
}
