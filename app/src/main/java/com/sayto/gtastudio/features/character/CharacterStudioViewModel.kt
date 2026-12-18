package com.sayto.gtastudio.features.character

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sayto.gtastudio.domain.models.ActivityStatus
import com.sayto.gtastudio.domain.models.CharacterFileStatus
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
import com.sayto.gtastudio.engine.renderware.txd.RealTxdReader
import com.sayto.gtastudio.engine.renderware.txd.RealTxdWriter
import com.sayto.gtastudio.engine.renderware.txd.TxdDictionary
import com.sayto.gtastudio.engine.renderware.txd.TxdPixelFormat
import com.sayto.gtastudio.engine.textures.TextureCodecImpl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class IfpHeaderSummary(
    val signature: String,
    val animationCount: Int,
    val internalName: String?
)

data class CharacterStudioUiState(
    val selectedFile: SelectedFileMetadata? = null,
    val fileStatus: CharacterFileStatus = CharacterFileStatus.NO_CHARACTER_LOADED,
    val companionTxd: SelectedFileMetadata? = null,
    val companionTxdDictionary: TxdDictionary? = null,
    val selectedTxdTextureIndex: Int = 0,
    val txdPreviewBitmap: Bitmap? = null,
    val txdHasUnsavedChanges: Boolean = false,
    val txdExportState: OperationState<String> = OperationState.Idle,
    val ifpSummary: IfpHeaderSummary? = null,
    val editingSession: ModelEditingSession? = null,
    val statusDetail: String = "",
    val exportState: OperationState<String> = OperationState.Idle
) {
    val activeModel: DffModel? get() = editingSession?.currentModel
    val selectedGeometryIndex: Int get() = editingSession?.selectedGeometryIndex ?: 0
    val selectedMaterialIndex: Int get() = editingSession?.selectedMaterialIndex ?: 0
}

class CharacterStudioViewModel(
    private val context: Context,
    private val workspaceRepository: WorkspaceRepository,
    private val activityHistoryRepository: ActivityHistoryRepository,
    private val dffReader: RealDffReader,
    private val dffWriter: RealDffWriter,
    private val txdReader: RealTxdReader,
    private val txdWriter: RealTxdWriter,
    private val textureCodec: TextureCodecImpl
) : ViewModel() {

    private val _uiState = MutableStateFlow(CharacterStudioUiState())
    val uiState: StateFlow<CharacterStudioUiState> = _uiState.asStateFlow()

    private var loadCharacterJob: Job? = null
    private var loadTxdJob: Job? = null
    private var txdEditJob: Job? = null

    fun onCharacterFileSelected(uri: Uri) {
        loadCharacterJob?.cancel()
        loadCharacterJob = viewModelScope.launch {
            val metaRes = workspaceRepository.readFileMetadata(uri)
            if (metaRes !is OperationState.Success) return@launch
            val meta = metaRes.data
            val ext = meta.extension.lowercase()

            if (ext == "txd") {
                onCompanionTxdSelected(uri)
                return@launch
            }

            if (ext == "ifp") {
                val ifpSummary = withContext(Dispatchers.IO) { inspectIfpHeader(uri) }
                _uiState.value = _uiState.value.copy(
                    selectedFile = meta,
                    fileStatus = if (ifpSummary != null) CharacterFileStatus.RENDERING_UNAVAILABLE else CharacterFileStatus.FORMAT_UNSUPPORTED,
                    ifpSummary = ifpSummary,
                    editingSession = null,
                    statusDetail = if (ifpSummary != null) {
                        "IFP ${ifpSummary.signature} (${ifpSummary.animationCount} animations) inspected. Skeletal playback/editing is unsupported; ready for mod installation."
                    } else {
                        "Invalid IFP animation header (missing ANPK/ANP3)."
                    }
                )
                return@launch
            }

            if (ext != "dff") {
                _uiState.value = _uiState.value.copy(
                    selectedFile = meta,
                    fileStatus = CharacterFileStatus.FORMAT_UNSUPPORTED,
                    ifpSummary = null,
                    editingSession = null,
                    statusDetail = "Select a RenderWare .DFF skin or companion .TXD texture file."
                )
                return@launch
            }

            when (val parseRes = dffReader.loadDffModel(uri, meta.fileName, meta.sizeBytes)) {
                is OperationState.Success -> {
                    val model = parseRes.data
                    val canRender = model.compatibility.isSupportedForRendering
                    _uiState.value = _uiState.value.copy(
                        selectedFile = meta,
                        fileStatus = if (canRender) CharacterFileStatus.MODEL_PARSED else CharacterFileStatus.RENDERING_UNAVAILABLE,
                        ifpSummary = null,
                        editingSession = ModelEditingSession(model, model),
                        statusDetail = model.compatibility.warnings.firstOrNull() ?: "RenderWare ${model.libraryVersion}",
                        exportState = OperationState.Idle
                    )
                    activityHistoryRepository.recordRecentProject(
                        RecentProjectEntry(
                            name = meta.fileName,
                            uriString = meta.uriString,
                            module = StudioModule.CHARACTER,
                            extension = meta.extension,
                            sizeBytes = meta.sizeBytes,
                            openedAtMillis = System.currentTimeMillis()
                        )
                    )
                    activityHistoryRepository.recordActivity(
                        actionKey = "character_file_selected",
                        targetName = meta.fileName,
                        module = StudioModule.CHARACTER,
                        status = ActivityStatus.SUCCESS
                    )
                }
                is OperationState.Unsupported -> {
                    _uiState.value = _uiState.value.copy(
                        selectedFile = meta,
                        fileStatus = CharacterFileStatus.FORMAT_UNSUPPORTED,
                        ifpSummary = null,
                        editingSession = null,
                        statusDetail = parseRes.formatOrReason
                    )
                }
                is OperationState.Error -> {
                    _uiState.value = _uiState.value.copy(
                        selectedFile = meta,
                        fileStatus = CharacterFileStatus.RENDERING_UNAVAILABLE,
                        ifpSummary = null,
                        editingSession = null,
                        statusDetail = parseRes.message
                    )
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
                    textureCodec.rawRgbaToPreviewBitmap(it, "char_txd_${meta?.fileName}_0", 512)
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
                    actionKey = "character_file_selected",
                    targetName = meta.fileName,
                    module = StudioModule.CHARACTER,
                    status = if (txd != null) ActivityStatus.SUCCESS else ActivityStatus.WARNING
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
                    textureCodec.rawRgbaToPreviewBitmap(it, "char_txd_sel_${entry.name}_${System.identityHashCode(it)}", 512)
                }
            }
            _uiState.value = _uiState.value.copy(selectedTxdTextureIndex = index, txdPreviewBitmap = bmp)
        }
    }

    fun replaceSkinTextureWithImage(uri: Uri) {
        val dict = _uiState.value.companionTxdDictionary ?: return
        val idx = _uiState.value.selectedTxdTextureIndex
        val existing = dict.textures.getOrNull(idx) ?: return
        txdEditJob?.cancel()
        txdEditJob = viewModelScope.launch {
            val ext = (workspaceRepository.readFileMetadata(uri) as? OperationState.Success)?.data?.extension
            when (val res = withContext(Dispatchers.IO) { textureCodec.decodeUriToRawRgba(uri, ext) }) {
                is OperationState.Success -> {
                    val raw = res.data
                    val updated = existing.copy(
                        width = raw.width,
                        height = raw.height,
                        decodedRgba = raw,
                        hasAlpha = true,
                        pixelFormat = if (existing.pixelFormat == TxdPixelFormat.DXT1) TxdPixelFormat.DXT5 else existing.pixelFormat,
                        isSupported = true
                    )
                    val newList = dict.textures.toMutableList().apply { set(idx, updated) }
                    val newDict = dict.copy(textures = newList)
                    val bmp = withContext(Dispatchers.Default) {
                        textureCodec.rawRgbaToPreviewBitmap(raw, "char_txd_rep_${System.currentTimeMillis()}", 512)
                    }
                    _uiState.value = _uiState.value.copy(
                        companionTxdDictionary = newDict,
                        txdPreviewBitmap = bmp,
                        txdHasUnsavedChanges = true,
                        txdExportState = OperationState.Idle
                    )
                }
                is OperationState.Error -> _uiState.value = _uiState.value.copy(txdExportState = res)
                is OperationState.Unsupported -> _uiState.value = _uiState.value.copy(txdExportState = res)
                else -> Unit
            }
        }
    }

    fun exportCompanionTxd(destinationUri: Uri) {
        val dict = _uiState.value.companionTxdDictionary ?: return
        txdEditJob?.cancel()
        txdEditJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(txdExportState = OperationState.Loading())
            when (val res = txdWriter.exportDictionary(dict, destinationUri)) {
                is OperationState.Success -> _uiState.value = _uiState.value.copy(
                    txdHasUnsavedChanges = false,
                    txdExportState = OperationState.Success(_uiState.value.companionTxd?.fileName ?: "skin.txd")
                )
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
        _uiState.value = _uiState.value.copy(editingSession = session.copy(currentModel = updated))
    }

    fun showAllGeometries() {
        val session = _uiState.value.editingSession ?: return
        val updated = DffTransformEditor.showAllGeometries(session.currentModel)
        _uiState.value = _uiState.value.copy(editingSession = session.copy(currentModel = updated))
    }

    fun selectMaterial(index: Int) {
        val session = _uiState.value.editingSession ?: return
        _uiState.value = _uiState.value.copy(editingSession = session.copy(selectedMaterialIndex = index))
    }

    fun translateSelectedGeometry(dx: Float, dy: Float, dz: Float) {
        val session = _uiState.value.editingSession ?: return
        val updated = DffTransformEditor.translateGeometry(
            session.currentModel, session.selectedGeometryIndex, dx, dy, dz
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
            session.currentModel, session.selectedGeometryIndex, rx, ry, rz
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
            session.currentModel, session.selectedGeometryIndex, sx, sy, sz
        )
        _uiState.value = _uiState.value.copy(
            editingSession = session.copy(
                currentModel = updated,
                changedProperties = session.changedProperties + "scale"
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
            editingSession = session.copy(currentModel = session.originalModel, changedProperties = emptySet()),
            exportState = OperationState.Idle
        )
    }

    fun assignMaterialColor(rgba: Int) {
        val session = _uiState.value.editingSession ?: return
        val updated = DffTransformEditor.assignMaterialColor(
            session.currentModel, session.selectedGeometryIndex, session.selectedMaterialIndex, rgba
        )
        _uiState.value = _uiState.value.copy(
            editingSession = session.copy(
                currentModel = updated,
                changedProperties = session.changedProperties + "material_color"
            ),
            exportState = OperationState.Idle
        )
    }

    fun assignTextureName(name: String) {
        val session = _uiState.value.editingSession ?: return
        val updated = DffTransformEditor.assignTextureReference(
            session.currentModel, session.selectedGeometryIndex, session.selectedMaterialIndex, name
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
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(exportState = OperationState.Loading())
            when (val res = dffWriter.exportDffModel(model, destinationUri)) {
                is OperationState.Success -> {
                    _uiState.value = _uiState.value.copy(
                        editingSession = _uiState.value.editingSession?.copy(changedProperties = emptySet()),
                        exportState = OperationState.Success(model.modelName ?: "character.dff")
                    )
                }
                is OperationState.Error -> _uiState.value = _uiState.value.copy(exportState = res)
                is OperationState.Unsupported -> _uiState.value = _uiState.value.copy(exportState = res)
                else -> Unit
            }
        }
    }

    private fun inspectIfpHeader(uri: Uri): IfpHeaderSummary? {
        return try {
            val buf = ByteArray(64)
            val read = context.contentResolver.openInputStream(uri)?.use { it.read(buf) } ?: return null
            if (read < 12) return null
            val sig = String(buf, 0, 4, Charsets.US_ASCII)
            if (sig != "ANPK" && sig != "ANP3") return null
            val animCount = if (sig == "ANP3" && read >= 36) {
                ByteBuffer.wrap(buf, 32, 4).order(ByteOrder.LITTLE_ENDIAN).int
            } else if (read >= 16) {
                ByteBuffer.wrap(buf, 12, 4).order(ByteOrder.LITTLE_ENDIAN).int
            } else 0
            val internalName = if (sig == "ANP3" && read >= 32) {
                String(buf, 8, 24, Charsets.US_ASCII).substringBefore('\u0000').trim().ifBlank { null }
            } else null
            IfpHeaderSummary(sig, animCount.coerceAtLeast(0), internalName)
        } catch (_: Exception) {
            null
        }
    }

    class Factory(
        private val context: Context,
        private val workspaceRepository: WorkspaceRepository,
        private val activityHistoryRepository: ActivityHistoryRepository,
        private val dffReader: RealDffReader,
        private val dffWriter: RealDffWriter,
        private val txdReader: RealTxdReader,
        private val txdWriter: RealTxdWriter,
        private val textureCodec: TextureCodecImpl
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CharacterStudioViewModel(
                context = context.applicationContext,
                workspaceRepository = workspaceRepository,
                activityHistoryRepository = activityHistoryRepository,
                dffReader = dffReader,
                dffWriter = dffWriter,
                txdReader = txdReader,
                txdWriter = txdWriter,
                textureCodec = textureCodec
            ) as T
        }
    }
}
