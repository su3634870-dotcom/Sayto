package com.sayto.gtastudio.features.batch

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sayto.gtastudio.data.history.UltimateStudioRepository
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.renderware.txd.RealTxdReader
import com.sayto.gtastudio.engine.renderware.txd.RealTxdWriter
import com.sayto.gtastudio.engine.renderware.txd.TxdPixelFormat
import com.sayto.gtastudio.engine.textures.TextureAdjustmentParams
import com.sayto.gtastudio.engine.textures.TextureManipulationEngine
import com.sayto.gtastudio.engine.validation.AdvancedModValidator
import com.sayto.gtastudio.storage.documentpicker.SafDocumentHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class BatchOperationKind(val enLabel: String, val arLabel: String, val requiresOutputFolder: Boolean) {
    VALIDATE_5_TIER("5-Tier Validation Sweep", "فحص شامل 5 مستويات", false),
    TXD_RESIZE_256("Batch TXD Resize (max 256px)", "تعديل حجم TXD إلى 256", true),
    TXD_RESIZE_512("Batch TXD Resize (max 512px)", "تعديل حجم TXD إلى 512", true),
    TXD_NORMALIZE_DXT5("Normalize TXD Pixel Format (DXT5)", "توحيد صيغة TXD إلى DXT5", true),
    TXD_DARK_TINT("Apply Dark Luxury Tint Preset", "تطبيق فلتر لوني داكن", true)
}

data class BatchInputItem(
    val uriString: String,
    val fileName: String,
    val sizeBytes: Long
)

data class BatchItemOutcome(
    val fileName: String,
    val status: String, // SUCCESS, SKIPPED, FAILED, CANCELLED
    val detail: String
)

data class BatchEditorUiState(
    val inputs: List<BatchInputItem> = emptyList(),
    val selectedOperation: BatchOperationKind = BatchOperationKind.VALIDATE_5_TIER,
    val outputFolderUriString: String? = null,
    val outputFolderLabel: String? = null,
    val isRunning: Boolean = false,
    val progress: Float = 0f,
    val outcomes: List<BatchItemOutcome> = emptyList(),
    val statusMessage: String? = null
)

class BatchEditorViewModel(
    private val context: Context,
    private val safDocumentHelper: SafDocumentHelper,
    private val txdReader: RealTxdReader,
    private val txdWriter: RealTxdWriter,
    private val advancedModValidator: AdvancedModValidator,
    private val ultimateStudioRepository: UltimateStudioRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(BatchEditorUiState())
    val uiState: StateFlow<BatchEditorUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null

    fun addDocumentUris(uris: List<Uri>) {
        viewModelScope.launch {
            val added = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    val meta = safDocumentHelper.querySingleFileMetadata(uri)
                    val name = meta?.fileName ?: uri.lastPathSegment ?: return@mapNotNull null
                    BatchInputItem(uri.toString(), name, meta?.sizeBytes ?: 0L)
                }
            }
            val merged = (_uiState.value.inputs + added).distinctBy { it.uriString }
            _uiState.value = _uiState.value.copy(inputs = merged, outcomes = emptyList())
        }
    }

    fun clearInputs() {
        _uiState.value = _uiState.value.copy(inputs = emptyList(), outcomes = emptyList(), progress = 0f)
    }

    fun selectOperation(op: BatchOperationKind) {
        _uiState.value = _uiState.value.copy(selectedOperation = op)
    }

    fun setOutputFolder(treeUri: Uri) {
        val node = safDocumentHelper.getTreeRootNode(treeUri)
        _uiState.value = _uiState.value.copy(
            outputFolderUriString = treeUri.toString(),
            outputFolderLabel = node?.name ?: treeUri.lastPathSegment ?: "Output Folder"
        )
    }

    fun cancelBatch() {
        activeJob?.cancel()
        _uiState.value = _uiState.value.copy(isRunning = false, statusMessage = "Batch cancelled by user.")
    }

    fun executeBatch() {
        val st = _uiState.value
        if (st.inputs.isEmpty()) {
            _uiState.value = st.copy(statusMessage = "Add files first before running batch.")
            return
        }
        if (st.selectedOperation.requiresOutputFolder && st.outputFolderUriString == null) {
            _uiState.value = st.copy(statusMessage = "Select an export output folder first (originals are preserved).")
            return
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.value = st.copy(isRunning = true, progress = 0f, outcomes = emptyList(), statusMessage = null)
            val outcomes = mutableListOf<BatchItemOutcome>()
            val op = st.selectedOperation
            val opRecordId = ultimateStudioRepository?.beginOperation(
                moduleName = "BATCH_EDITOR",
                actionLabel = op.name,
                targetName = "${st.inputs.size} file(s)",
                beforeSummary = "${st.inputs.size} inputs queued"
            )

            try {
                st.inputs.forEachIndexed { idx, item ->
                    if (!isActive) throw CancellationException()
                    val res = processSingleItem(item, op, st.outputFolderUriString)
                    outcomes += res
                    _uiState.value = _uiState.value.copy(
                        outcomes = outcomes.toList(),
                        progress = (idx + 1).toFloat() / st.inputs.size.toFloat()
                    )
                }
                val okCount = outcomes.count { it.status == "SUCCESS" }
                if (opRecordId != null) {
                    ultimateStudioRepository.commitOperation(opRecordId, "$okCount/${outcomes.size} completed")
                }
                _uiState.value = _uiState.value.copy(
                    isRunning = false,
                    statusMessage = "Batch finished: $okCount/${outcomes.size} succeeded."
                )
            } catch (_: CancellationException) {
                if (opRecordId != null) {
                    ultimateStudioRepository.markOperationUndone(opRecordId)
                }
                _uiState.value = _uiState.value.copy(isRunning = false, statusMessage = "Batch cancelled.")
            }
        }
    }

    private suspend fun processSingleItem(
        item: BatchInputItem,
        op: BatchOperationKind,
        outputFolderUriStr: String?
    ): BatchItemOutcome {
        val uri = Uri.parse(item.uriString)
        val ext = item.fileName.substringAfterLast('.', "").lowercase()
        if (op == BatchOperationKind.VALIDATE_5_TIER) {
            val report = advancedModValidator.validateUri(uri, item.fileName, item.sizeBytes)
            val status = if (report.tier.name in setOf("SAFE", "REQUIRES_REVIEW", "PARTIALLY_SUPPORTED")) "SUCCESS" else "FAILED"
            return BatchItemOutcome(item.fileName, status, "[${report.tier.name}] ${report.summary}")
        }

        if (ext != "txd") {
            return BatchItemOutcome(item.fileName, "SKIPPED", "Operation applies to .txd archives only")
        }

        return when (val readRes = txdReader.loadTxdDictionary(uri)) {
            is OperationState.Success -> {
                val dict = readRes.data
                val updatedEntries = mutableListOf<com.sayto.gtastudio.engine.renderware.txd.TxdTextureEntry>()
                for (entry in dict.textures) {
                    val raw = entry.decodedRgba
                    if (raw == null) {
                        updatedEntries += entry
                        continue
                    }
                    updatedEntries += when (op) {
                        BatchOperationKind.TXD_RESIZE_256 -> {
                            val nw = entry.width.coerceAtMost(256).coerceAtLeast(4)
                            val nh = entry.height.coerceAtMost(256).coerceAtLeast(4)
                            val resized = TextureManipulationEngine.resizeBilinear(raw, nw, nh)
                            entry.copy(width = resized.width, height = resized.height, decodedRgba = resized)
                        }
                        BatchOperationKind.TXD_RESIZE_512 -> {
                            val nw = entry.width.coerceAtMost(512).coerceAtLeast(4)
                            val nh = entry.height.coerceAtMost(512).coerceAtLeast(4)
                            val resized = TextureManipulationEngine.resizeBilinear(raw, nw, nh)
                            entry.copy(width = resized.width, height = resized.height, decodedRgba = resized)
                        }
                        BatchOperationKind.TXD_NORMALIZE_DXT5 -> {
                            entry.copy(pixelFormat = TxdPixelFormat.DXT5)
                        }
                        BatchOperationKind.TXD_DARK_TINT -> {
                            val tinted = TextureManipulationEngine.applyAdjustments(
                                raw,
                                TextureAdjustmentParams(brightness = -0.08f, contrast = 1.15f, tintColorArgb = 0xFF9333EA.toInt(), tintStrength = 0.25f)
                            )
                            entry.copy(decodedRgba = tinted)
                        }
                        else -> entry
                    }
                }
                val outTree = outputFolderUriStr?.let { Uri.parse(it) }
                    ?: return BatchItemOutcome(item.fileName, "FAILED", "Missing output folder")
                val destUri = createSafOutputFile(outTree, item.fileName)
                    ?: return BatchItemOutcome(item.fileName, "FAILED", "Cannot create output file in SAF folder")
                when (val writeRes = txdWriter.exportDictionary(dict.copy(textures = updatedEntries), destUri)) {
                    is OperationState.Success -> BatchItemOutcome(item.fileName, "SUCCESS", "Exported ${updatedEntries.size} textures cleanly")
                    is OperationState.Error -> BatchItemOutcome(item.fileName, "FAILED", writeRes.message)
                    else -> BatchItemOutcome(item.fileName, "FAILED", "Export failed")
                }
            }
            is OperationState.Error -> BatchItemOutcome(item.fileName, "FAILED", readRes.message)
            is OperationState.Unsupported -> BatchItemOutcome(item.fileName, "SKIPPED", readRes.formatOrReason)
            else -> BatchItemOutcome(item.fileName, "FAILED", "Unable to read TXD")
        }
    }

    private suspend fun createSafOutputFile(treeUri: Uri, fileName: String): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val rootNode = safDocumentHelper.getTreeRootNode(treeUri) ?: return@withContext null
            DocumentsContract.createDocument(
                context.contentResolver,
                rootNode.uri,
                "application/octet-stream",
                fileName
            )
        }.getOrNull()
    }

    class Factory(
        private val context: Context,
        private val safDocumentHelper: SafDocumentHelper,
        private val txdReader: RealTxdReader,
        private val txdWriter: RealTxdWriter,
        private val advancedModValidator: AdvancedModValidator,
        private val ultimateStudioRepository: UltimateStudioRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BatchEditorViewModel(
                context.applicationContext,
                safDocumentHelper,
                txdReader,
                txdWriter,
                advancedModValidator,
                ultimateStudioRepository
            ) as T
        }
    }
}
