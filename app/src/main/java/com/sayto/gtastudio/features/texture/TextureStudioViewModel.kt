package com.sayto.gtastudio.features.texture

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sayto.gtastudio.domain.models.ActivityStatus
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.RecentProjectEntry
import com.sayto.gtastudio.domain.models.StudioModule
import com.sayto.gtastudio.domain.models.TextureItem
import com.sayto.gtastudio.domain.repositories.ActivityHistoryRepository
import com.sayto.gtastudio.domain.repositories.WorkspaceRepository
import com.sayto.gtastudio.engine.renderware.chunks.RenderWareConstants
import com.sayto.gtastudio.engine.renderware.dff.DffBoundingBox
import com.sayto.gtastudio.engine.renderware.dff.DffBoundingSphere
import com.sayto.gtastudio.engine.renderware.dff.DffCompatibilityReport
import com.sayto.gtastudio.engine.renderware.dff.DffFrame
import com.sayto.gtastudio.engine.renderware.dff.DffGeometry
import com.sayto.gtastudio.engine.renderware.dff.DffMaterial
import com.sayto.gtastudio.engine.renderware.dff.DffModel
import com.sayto.gtastudio.engine.renderware.dff.DffTriangle
import com.sayto.gtastudio.engine.renderware.dff.DffVec3
import com.sayto.gtastudio.engine.renderware.txd.RawRgbaImage
import com.sayto.gtastudio.engine.renderware.txd.RealTxdReader
import com.sayto.gtastudio.engine.renderware.txd.RealTxdWriter
import com.sayto.gtastudio.engine.renderware.txd.TxdDictionary
import com.sayto.gtastudio.engine.renderware.txd.TxdPixelFormat
import com.sayto.gtastudio.engine.renderware.txd.TxdTextureEntry
import com.sayto.gtastudio.engine.textures.TextureAdjustmentParams
import com.sayto.gtastudio.engine.textures.TextureCodecImpl
import com.sayto.gtastudio.engine.textures.TextureManipulationEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class LoadedTextureRecord(
    val id: String,
    val name: String,
    val sourceUriString: String,
    val extension: String,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val formatLabel: String,
    val pixelFormat: TxdPixelFormat = TxdPixelFormat.DXT5,
    val mipCount: Int,
    val isSupported: Boolean,
    val unsupportedReason: String? = null,
    val rawRgba: RawRgbaImage? = null,
    val originalRawRgba: RawRgbaImage? = rawRgba,
    val previewBitmap: Bitmap? = null,
    val originalPreviewBitmap: Bitmap? = previewBitmap,
    val txdEntryIndex: Int? = null
) {
    fun toDomainItem() = TextureItem(
        id = id,
        name = name,
        uriString = sourceUriString,
        extension = extension,
        sizeBytes = sizeBytes,
        widthPx = width,
        heightPx = height,
        isNativeBitmapSupported = isSupported,
        isTxdArchive = extension.equals("txd", ignoreCase = true)
    )
}

data class TextureStudioUiState(
    val loadedDictionary: TxdDictionary? = null,
    val activeTxdFileName: String? = null,
    val textures: List<LoadedTextureRecord> = emptyList(),
    val selectedTextureId: String? = null,
    val pendingReplacementPreview: LoadedTextureRecord? = null,
    val adjustments: TextureAdjustmentParams = TextureAdjustmentParams(),
    val cropInsetPercent: Float = 0.10f,
    val show3dCubePreview: Boolean = false,
    val preview3dCubeModel: DffModel? = null,
    val searchQuery: String = "",
    val hasUnsavedTxdChanges: Boolean = false,
    val loadState: OperationState<String> = OperationState.Idle,
    val exportState: OperationState<String> = OperationState.Idle
) {
    val selectedTexture: LoadedTextureRecord?
        get() = textures.firstOrNull { it.id == selectedTextureId } ?: textures.firstOrNull()

    val filteredTextures: List<LoadedTextureRecord>
        get() = if (searchQuery.isBlank()) {
            textures
        } else {
            val q = searchQuery.trim().lowercase()
            textures.filter {
                it.name.lowercase().contains(q) ||
                    it.formatLabel.lowercase().contains(q) ||
                    it.extension.lowercase().contains(q)
            }
        }
}

class TextureStudioViewModel(
    private val context: Context,
    private val workspaceRepository: WorkspaceRepository,
    private val activityHistoryRepository: ActivityHistoryRepository,
    private val txdReader: RealTxdReader,
    private val txdWriter: RealTxdWriter,
    private val textureCodec: TextureCodecImpl
) : ViewModel() {

    private val _uiState = MutableStateFlow(TextureStudioUiState())
    val uiState: StateFlow<TextureStudioUiState> = _uiState.asStateFlow()

    private var editJob: Job? = null

    fun onFileImported(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                loadState = OperationState.Loading(),
                exportState = OperationState.Idle,
                pendingReplacementPreview = null
            )
            val meta = (workspaceRepository.readFileMetadata(uri) as? OperationState.Success)?.data
            val fileName = meta?.fileName ?: (uri.lastPathSegment ?: "texture")
            val ext = (meta?.extension ?: fileName.substringAfterLast('.', "")).lowercase()

            if (ext == "txd") {
                loadTxdFile(uri, fileName, meta?.sizeBytes ?: 0L)
            } else {
                loadSingleImageFile(uri, fileName, ext, meta?.sizeBytes ?: 0L)
            }
        }
    }

    private suspend fun loadTxdFile(uri: Uri, fileName: String, sizeBytes: Long) {
        when (val res = txdReader.loadTxdDictionary(uri)) {
            is OperationState.Success -> {
                val dict = res.data
                val records = withContext(Dispatchers.Default) {
                    dict.textures.mapIndexed { idx, entry ->
                        val bmp = entry.decodedRgba?.let {
                            textureCodec.rawRgbaToPreviewBitmap(it, cacheKey = "${uri}#${idx}_${entry.name}")
                        }
                        LoadedTextureRecord(
                            id = "${uri}#${idx}_${entry.name}",
                            name = entry.name,
                            sourceUriString = uri.toString(),
                            extension = "txd",
                            sizeBytes = entry.rawMipPayloads.firstOrNull()?.size?.toLong() ?: 0L,
                            width = entry.width,
                            height = entry.height,
                            formatLabel = entry.pixelFormat.displayName,
                            pixelFormat = entry.pixelFormat,
                            mipCount = entry.mipCount,
                            isSupported = entry.isSupported,
                            unsupportedReason = entry.unsupportedReason,
                            rawRgba = entry.decodedRgba,
                            originalRawRgba = entry.decodedRgba,
                            previewBitmap = bmp,
                            originalPreviewBitmap = bmp,
                            txdEntryIndex = idx
                        )
                    }
                }
                val first = records.firstOrNull()
                _uiState.value = TextureStudioUiState(
                    loadedDictionary = dict,
                    activeTxdFileName = fileName,
                    textures = records,
                    selectedTextureId = first?.id,
                    preview3dCubeModel = buildPreviewCubeModel(first?.rawRgba, first?.name),
                    loadState = OperationState.Success(fileName)
                )
                recordHistory("texture_imported", fileName, "txd", sizeBytes, ActivityStatus.SUCCESS)
            }
            is OperationState.Error -> _uiState.value = _uiState.value.copy(loadState = res)
            is OperationState.Unsupported -> _uiState.value = _uiState.value.copy(loadState = res)
            else -> Unit
        }
    }

    private suspend fun loadSingleImageFile(uri: Uri, fileName: String, ext: String, sizeBytes: Long) {
        val decodedRes = withContext(Dispatchers.IO) { textureCodec.decodeUriToRawRgba(uri, ext) }
        when (decodedRes) {
            is OperationState.Success -> {
                val rgba = decodedRes.data
                val bmp = withContext(Dispatchers.Default) {
                    textureCodec.rawRgbaToPreviewBitmap(rgba, cacheKey = uri.toString())
                }
                val rec = LoadedTextureRecord(
                    id = uri.toString(),
                    name = fileName.substringBeforeLast('.').ifBlank { fileName },
                    sourceUriString = uri.toString(),
                    extension = ext.ifBlank { "img" },
                    sizeBytes = sizeBytes,
                    width = rgba.width,
                    height = rgba.height,
                    formatLabel = "${ext.uppercase()} (${rgba.width}x${rgba.height})",
                    pixelFormat = TxdPixelFormat.DXT5,
                    mipCount = 1,
                    isSupported = true,
                    rawRgba = rgba,
                    originalRawRgba = rgba,
                    previewBitmap = bmp,
                    originalPreviewBitmap = bmp
                )
                val existing = _uiState.value.textures.filterNot { it.id == rec.id }
                _uiState.value = _uiState.value.copy(
                    textures = existing + rec,
                    selectedTextureId = rec.id,
                    preview3dCubeModel = buildPreviewCubeModel(rgba, rec.name),
                    loadState = OperationState.Success(fileName)
                )
                recordHistory("texture_imported", fileName, ext, sizeBytes, ActivityStatus.SUCCESS)
            }
            is OperationState.Unsupported -> _uiState.value = _uiState.value.copy(loadState = decodedRes)
            is OperationState.Error -> _uiState.value = _uiState.value.copy(loadState = decodedRes)
            else -> Unit
        }
    }

    fun selectTexture(item: LoadedTextureRecord) {
        _uiState.value = _uiState.value.copy(
            selectedTextureId = item.id,
            pendingReplacementPreview = null,
            adjustments = TextureAdjustmentParams(),
            preview3dCubeModel = buildPreviewCubeModel(item.rawRgba, item.name),
            exportState = OperationState.Idle
        )
    }

    fun updateSearchQuery(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
    }

    fun updateAdjustments(params: TextureAdjustmentParams) {
        _uiState.value = _uiState.value.copy(adjustments = params)
    }

    fun updateCropInset(percent: Float) {
        _uiState.value = _uiState.value.copy(cropInsetPercent = percent.coerceIn(0.05f, 0.4f))
    }

    fun toggle3dCubePreview() {
        val next = !_uiState.value.show3dCubePreview
        val sel = _uiState.value.selectedTexture
        _uiState.value = _uiState.value.copy(
            show3dCubePreview = next,
            preview3dCubeModel = if (next) buildPreviewCubeModel(sel?.rawRgba, sel?.name) else _uiState.value.preview3dCubeModel
        )
    }

    fun applyPaintAdjustments() {
        val current = _uiState.value.selectedTexture ?: return
        val base = current.originalRawRgba ?: current.rawRgba ?: return
        val params = _uiState.value.adjustments
        editJob?.cancel()
        editJob = viewModelScope.launch {
            val modified = TextureManipulationEngine.applyAdjustments(base, params)
            commitTextureEdit(current, modified, current.pixelFormat)
        }
    }

    fun resizeSelectedTexture(width: Int, height: Int) {
        val current = _uiState.value.selectedTexture ?: return
        val src = current.rawRgba ?: return
        editJob?.cancel()
        editJob = viewModelScope.launch {
            val resized = TextureManipulationEngine.resizeBilinear(src, width, height)
            commitTextureEdit(current, resized, current.pixelFormat)
        }
    }

    fun applyCenterCrop() {
        val current = _uiState.value.selectedTexture ?: return
        val src = current.rawRgba ?: return
        val m = _uiState.value.cropInsetPercent
        editJob?.cancel()
        editJob = viewModelScope.launch {
            val cropped = TextureManipulationEngine.cropNormalized(src, m, m, 1f - m, 1f - m)
            commitTextureEdit(current, cropped, current.pixelFormat)
        }
    }

    fun changeSelectedPixelFormat(format: TxdPixelFormat) {
        val current = _uiState.value.selectedTexture ?: return
        val src = current.rawRgba ?: return
        editJob?.cancel()
        editJob = viewModelScope.launch {
            commitTextureEdit(current, src, format)
        }
    }

    fun resetSelectedTextureEdits() {
        val current = _uiState.value.selectedTexture ?: return
        val orig = current.originalRawRgba ?: return
        _uiState.value = _uiState.value.copy(adjustments = TextureAdjustmentParams())
        editJob?.cancel()
        editJob = viewModelScope.launch {
            commitTextureEdit(current, orig, current.pixelFormat)
        }
    }

    private suspend fun commitTextureEdit(
        current: LoadedTextureRecord,
        newRaw: RawRgbaImage,
        targetFormat: TxdPixelFormat
    ) {
        val bmp = withContext(Dispatchers.Default) {
            textureCodec.rawRgbaToPreviewBitmap(newRaw, cacheKey = "edit_${current.id}_${System.nanoTime()}")
        }
        val dict = _uiState.value.loadedDictionary
        if (dict != null && current.txdEntryIndex != null && current.txdEntryIndex in dict.textures.indices) {
            val oldEntry = dict.textures[current.txdEntryIndex]
            val newEntry = oldEntry.copy(
                width = newRaw.width,
                height = newRaw.height,
                pixelFormat = targetFormat,
                hasAlpha = targetFormat != TxdPixelFormat.DXT1,
                isSupported = true,
                decodedRgba = newRaw
            )
            val newEntries = dict.textures.toMutableList().apply { set(current.txdEntryIndex, newEntry) }
            val updatedDict = dict.copy(textures = newEntries)
            val updatedRec = current.copy(
                width = newRaw.width,
                height = newRaw.height,
                formatLabel = targetFormat.displayName,
                pixelFormat = targetFormat,
                rawRgba = newRaw,
                previewBitmap = bmp,
                isSupported = true
            )
            val newRecords = _uiState.value.textures.map { if (it.id == current.id) updatedRec else it }
            _uiState.value = _uiState.value.copy(
                loadedDictionary = updatedDict,
                textures = newRecords,
                hasUnsavedTxdChanges = true,
                preview3dCubeModel = buildPreviewCubeModel(newRaw, updatedRec.name),
                exportState = OperationState.Idle
            )
        } else {
            val updatedRec = current.copy(
                width = newRaw.width,
                height = newRaw.height,
                formatLabel = "${targetFormat.displayName} (${newRaw.width}x${newRaw.height})",
                pixelFormat = targetFormat,
                rawRgba = newRaw,
                previewBitmap = bmp,
                isSupported = true
            )
            val newRecords = _uiState.value.textures.map { if (it.id == current.id) updatedRec else it }
            _uiState.value = _uiState.value.copy(
                textures = newRecords,
                preview3dCubeModel = buildPreviewCubeModel(newRaw, updatedRec.name),
                exportState = OperationState.Idle
            )
        }
    }

    fun stageReplacementFromUri(uri: Uri) {
        viewModelScope.launch {
            val meta = (workspaceRepository.readFileMetadata(uri) as? OperationState.Success)?.data
            val fileName = meta?.fileName ?: (uri.lastPathSegment ?: "replacement")
            val ext = (meta?.extension ?: fileName.substringAfterLast('.', "")).lowercase()
            val decoded = withContext(Dispatchers.IO) { textureCodec.decodeUriToRawRgba(uri, ext) }
            if (decoded is OperationState.Success) {
                val rgba = decoded.data
                val bmp = withContext(Dispatchers.Default) {
                    textureCodec.rawRgbaToPreviewBitmap(rgba, cacheKey = "pending_${uri}")
                }
                _uiState.value = _uiState.value.copy(
                    pendingReplacementPreview = LoadedTextureRecord(
                        id = "pending_${uri}",
                        name = fileName.substringBeforeLast('.'),
                        sourceUriString = uri.toString(),
                        extension = ext,
                        sizeBytes = meta?.sizeBytes ?: 0L,
                        width = rgba.width,
                        height = rgba.height,
                        formatLabel = ext.uppercase(),
                        mipCount = 1,
                        isSupported = true,
                        rawRgba = rgba,
                        previewBitmap = bmp
                    ),
                    exportState = OperationState.Idle
                )
            } else {
                _uiState.value = _uiState.value.copy(
                    exportState = OperationState.Error("Unable to decode replacement image ($ext).")
                )
            }
        }
    }

    fun applyPendingReplacement() {
        val current = _uiState.value.selectedTexture ?: return
        val replacement = _uiState.value.pendingReplacementPreview ?: return
        val rgba = replacement.rawRgba ?: return

        val dict = _uiState.value.loadedDictionary ?: TxdDictionary(
            libraryId = RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID,
            libraryVersion = RenderWareConstants.unpackLibraryVersion(RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID),
            deviceId = 2,
            textures = emptyList()
        )

        val currentIdx = current.txdEntryIndex
        val newEntry = TxdTextureEntry(
            name = current.name.take(31),
            width = rgba.width,
            height = rgba.height,
            depth = 32,
            mipCount = 1,
            hasAlpha = true,
            platformId = 9,
            rasterFormatFlags = 0x0500,
            d3dFormat = RealTxdReader.FOURCC_DXT5,
            pixelFormat = TxdPixelFormat.DXT5,
            isSupported = true,
            decodedRgba = rgba
        )

        val newEntries = dict.textures.toMutableList()
        if (currentIdx != null && currentIdx in newEntries.indices) {
            newEntries[currentIdx] = newEntry
        } else {
            newEntries += newEntry
        }

        val updatedDict = dict.copy(textures = newEntries)
        rebuildStateFromDictionary(updatedDict, _uiState.value.activeTxdFileName ?: "custom.txd", dirty = true)
    }

    fun addNewTextureFromUri(uri: Uri) {
        viewModelScope.launch {
            val meta = (workspaceRepository.readFileMetadata(uri) as? OperationState.Success)?.data
            val fileName = meta?.fileName ?: (uri.lastPathSegment ?: "new_tex")
            val ext = (meta?.extension ?: fileName.substringAfterLast('.', "")).lowercase()
            val decoded = withContext(Dispatchers.IO) { textureCodec.decodeUriToRawRgba(uri, ext) }
            if (decoded !is OperationState.Success) {
                _uiState.value = _uiState.value.copy(
                    exportState = OperationState.Error("Unsupported image format for TXD addition.")
                )
                return@launch
            }
            val rgba = decoded.data
            val dict = _uiState.value.loadedDictionary ?: TxdDictionary(
                libraryId = RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID,
                libraryVersion = RenderWareConstants.unpackLibraryVersion(RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID),
                deviceId = 2,
                textures = emptyList()
            )
            val entry = TxdTextureEntry(
                name = fileName.substringBeforeLast('.').take(31).ifBlank { "tex_${dict.textures.size}" },
                width = rgba.width,
                height = rgba.height,
                depth = 32,
                mipCount = 1,
                hasAlpha = true,
                platformId = 9,
                rasterFormatFlags = 0x0500,
                d3dFormat = RealTxdReader.FOURCC_DXT5,
                pixelFormat = TxdPixelFormat.DXT5,
                isSupported = true,
                decodedRgba = rgba
            )
            val updated = dict.copy(textures = dict.textures + entry)
            rebuildStateFromDictionary(updated, _uiState.value.activeTxdFileName ?: "custom.txd", dirty = true)
        }
    }

    fun renameSelectedTexture(newName: String) {
        val current = _uiState.value.selectedTexture ?: return
        val idx = current.txdEntryIndex ?: return
        val dict = _uiState.value.loadedDictionary ?: return
        if (idx !in dict.textures.indices) return
        val clean = newName.trim().take(31)
        if (clean.isEmpty()) return

        val entries = dict.textures.toMutableList()
        entries[idx] = entries[idx].copy(name = clean)
        rebuildStateFromDictionary(dict.copy(textures = entries), _uiState.value.activeTxdFileName ?: "custom.txd", dirty = true)
    }

    fun removeSelectedTexture() {
        val current = _uiState.value.selectedTexture ?: return
        val idx = current.txdEntryIndex ?: return
        val dict = _uiState.value.loadedDictionary ?: return
        if (idx !in dict.textures.indices) return
        val entries = dict.textures.toMutableList().apply { removeAt(idx) }
        rebuildStateFromDictionary(dict.copy(textures = entries), _uiState.value.activeTxdFileName ?: "custom.txd", dirty = true)
    }

    private fun rebuildStateFromDictionary(dict: TxdDictionary, txdName: String, dirty: Boolean) {
        val records = dict.textures.mapIndexed { idx, entry ->
            val bmp = entry.decodedRgba?.let {
                textureCodec.rawRgbaToPreviewBitmap(it, cacheKey = "dict#${idx}_${entry.name}_${it.width}x${it.height}")
            }
            LoadedTextureRecord(
                id = "dict#${idx}_${entry.name}",
                name = entry.name,
                sourceUriString = _uiState.value.selectedTexture?.sourceUriString ?: "",
                extension = "txd",
                sizeBytes = (entry.width.toLong() * entry.height * 4L),
                width = entry.width,
                height = entry.height,
                formatLabel = entry.pixelFormat.displayName,
                pixelFormat = entry.pixelFormat,
                mipCount = entry.mipCount,
                isSupported = entry.isSupported,
                unsupportedReason = entry.unsupportedReason,
                rawRgba = entry.decodedRgba,
                originalRawRgba = entry.decodedRgba,
                previewBitmap = bmp,
                originalPreviewBitmap = bmp,
                txdEntryIndex = idx
            )
        }
        val first = records.firstOrNull()
        _uiState.value = _uiState.value.copy(
            loadedDictionary = dict,
            activeTxdFileName = txdName,
            textures = records,
            selectedTextureId = first?.id,
            pendingReplacementPreview = null,
            preview3dCubeModel = buildPreviewCubeModel(first?.rawRgba, first?.name),
            hasUnsavedTxdChanges = dirty,
            exportState = OperationState.Idle
        )
    }

    fun exportSelectedImageToPng(destinationUri: Uri) {
        val current = _uiState.value.selectedTexture ?: return
        val rgba = current.rawRgba
        if (!current.isSupported || rgba == null) {
            _uiState.value = _uiState.value.copy(
                exportState = OperationState.Unsupported("Unsupported texture pixel format")
            )
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(exportState = OperationState.Loading())
            val res = withContext(Dispatchers.IO) {
                try {
                    val pngBytes = textureCodec.encodeRawRgbaToPngBytes(rgba)
                        ?: return@withContext OperationState.Error("Failed to compress PNG.")
                    context.contentResolver.openOutputStream(destinationUri, "w")?.use { out ->
                        out.write(pngBytes)
                        out.flush()
                    } ?: return@withContext OperationState.Error("Cannot open PNG destination.")
                    OperationState.Success(current.name)
                } catch (e: Exception) {
                    OperationState.Error(e.message ?: "PNG export failed.", e)
                }
            }
            _uiState.value = _uiState.value.copy(exportState = res)
            if (res is OperationState.Success) {
                recordHistory("texture_exported", "${current.name}.png", "png", 0L, ActivityStatus.SUCCESS)
            }
        }
    }

    fun exportModifiedTxd(destinationUri: Uri) {
        val dict = _uiState.value.loadedDictionary ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(exportState = OperationState.Loading())
            when (val res = txdWriter.exportDictionary(dict, destinationUri)) {
                is OperationState.Success -> {
                    _uiState.value = _uiState.value.copy(
                        hasUnsavedTxdChanges = false,
                        exportState = OperationState.Success("TXD_EXPORTED")
                    )
                    recordHistory(
                        "texture_exported",
                        _uiState.value.activeTxdFileName ?: "textures.txd",
                        "txd",
                        0L,
                        ActivityStatus.SUCCESS
                    )
                }
                is OperationState.Error -> _uiState.value = _uiState.value.copy(exportState = res)
                is OperationState.Unsupported -> _uiState.value = _uiState.value.copy(exportState = res)
                else -> Unit
            }
        }
    }

    fun stageValidatedTxdForModManager(onReady: (Uri) -> Unit) {
        val dict = _uiState.value.loadedDictionary ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(exportState = OperationState.Loading())
            val txdName = (_uiState.value.activeTxdFileName ?: "custom_textures.txd")
                .replace('/', '_').replace('\\', '_')
            val stagingDir = File(context.cacheDir, "mod_staging/studio_exports").apply { mkdirs() }
            val outFile = File(stagingDir, if (txdName.lowercase().endsWith(".txd")) txdName else "$txdName.txd")
            val outUri = Uri.fromFile(outFile)
            when (val res = txdWriter.exportDictionary(dict, outUri)) {
                is OperationState.Success -> {
                    _uiState.value = _uiState.value.copy(exportState = OperationState.Idle)
                    onReady(outUri)
                }
                is OperationState.Error -> _uiState.value = _uiState.value.copy(exportState = res)
                is OperationState.Unsupported -> _uiState.value = _uiState.value.copy(exportState = res)
                else -> Unit
            }
        }
    }

    private fun buildPreviewCubeModel(raw: RawRgbaImage?, texName: String?): DffModel {
        // Compute average color from the texture so the 3D surface preview reflects active texture tint/paint
        var argb = 0xFF9D4EDD.toInt()
        if (raw != null && raw.rgbaBytes.size >= 4) {
            var sumR = 0L; var sumG = 0L; var sumB = 0L; var cnt = 0L
            var i = 0
            val step = (raw.rgbaBytes.size / 4 / 64).coerceAtLeast(1) * 4
            while (i + 3 < raw.rgbaBytes.size) {
                sumR += raw.rgbaBytes[i].toInt() and 0xFF
                sumG += raw.rgbaBytes[i + 1].toInt() and 0xFF
                sumB += raw.rgbaBytes[i + 2].toInt() and 0xFF
                cnt++
                i += step
            }
            if (cnt > 0) {
                val r = (sumR / cnt).toInt().coerceIn(0, 255)
                val g = (sumG / cnt).toInt().coerceIn(0, 255)
                val b = (sumB / cnt).toInt().coerceIn(0, 255)
                argb = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        val verts = listOf(
            DffVec3(-1f, -1f, -1f), DffVec3(1f, -1f, -1f), DffVec3(1f, 1f, -1f), DffVec3(-1f, 1f, -1f),
            DffVec3(-1f, -1f, 1f), DffVec3(1f, -1f, 1f), DffVec3(1f, 1f, 1f), DffVec3(-1f, 1f, 1f)
        )
        val tris = listOf(
            DffTriangle(0, 1, 2, 0), DffTriangle(0, 2, 3, 0),
            DffTriangle(4, 5, 6, 0), DffTriangle(4, 6, 7, 0),
            DffTriangle(0, 1, 5, 0), DffTriangle(0, 5, 4, 0),
            DffTriangle(2, 3, 7, 0), DffTriangle(2, 7, 6, 0),
            DffTriangle(1, 2, 6, 0), DffTriangle(1, 6, 5, 0),
            DffTriangle(3, 0, 4, 0), DffTriangle(3, 4, 7, 0)
        )
        val geom = DffGeometry(
            flags = 0,
            numUvSets = 0,
            vertices = verts,
            normals = emptyList(),
            prelitColors = emptyList(),
            textureCoordinates = emptyList(),
            triangles = tris,
            materials = listOf(DffMaterial(colorRgba = argb, textureName = texName)),
            boundingSphere = DffBoundingSphere(0f, 0f, 0f, 1.75f),
            boundingBox = DffBoundingBox(DffVec3(-1f, -1f, -1f), DffVec3(1f, 1f, 1f)),
            hasPositionsFlag = true,
            hasNormalsFlag = false,
            isNativeGeometry = false
        )
        return DffModel(
            modelName = "${texName ?: "texture"}_cube",
            fileSizeBytes = 0L,
            libraryId = RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID,
            libraryVersion = "3.6.0.3",
            frames = listOf(DffFrame(name = "preview_cube")),
            geometries = listOf(geom),
            atomics = emptyList(),
            clumpExtensions = emptyList(),
            compatibility = DffCompatibilityReport(true, true, false, false, emptyList(), emptyList())
        )
    }

    private suspend fun recordHistory(
        actionKey: String,
        targetName: String,
        ext: String,
        sizeBytes: Long,
        status: ActivityStatus
    ) {
        activityHistoryRepository.recordRecentProject(
            RecentProjectEntry(
                name = targetName,
                uriString = targetName,
                module = StudioModule.TEXTURE,
                extension = ext,
                sizeBytes = sizeBytes,
                openedAtMillis = System.currentTimeMillis()
            )
        )
        activityHistoryRepository.recordActivity(
            actionKey = actionKey,
            targetName = targetName,
            module = StudioModule.TEXTURE,
            status = status
        )
    }

    class Factory(
        private val context: Context,
        private val workspaceRepository: WorkspaceRepository,
        private val activityHistoryRepository: ActivityHistoryRepository,
        private val txdReader: RealTxdReader,
        private val txdWriter: RealTxdWriter,
        private val textureCodec: TextureCodecImpl
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TextureStudioViewModel(
                context.applicationContext,
                workspaceRepository,
                activityHistoryRepository,
                txdReader,
                txdWriter,
                textureCodec
            ) as T
        }
    }
}
