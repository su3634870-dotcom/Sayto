package com.sayto.gtastudio.features.exportcenter

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sayto.gtastudio.data.history.ModProfileProjectEntity
import com.sayto.gtastudio.data.history.UltimateStudioRepository
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.validation.AdvancedModValidator
import com.sayto.gtastudio.engine.validation.LiveComparisonDelta
import com.sayto.gtastudio.engine.validation.ModValidationReport
import com.sayto.gtastudio.storage.documentpicker.SafDocumentHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ExportCandidateFile(
    val uriString: String,
    val fileName: String,
    val sizeBytes: Long
)

data class ExportCenterUiState(
    val activeProfile: ModProfileProjectEntity? = null,
    val packageFiles: List<ExportCandidateFile> = emptyList(),
    val reports: List<ModValidationReport> = emptyList(),
    val liveComparison: List<LiveComparisonDelta> = emptyList(),
    val exportState: OperationState<String> = OperationState.Idle
)

class ExportCenterViewModel(
    private val context: Context,
    private val safDocumentHelper: SafDocumentHelper,
    private val advancedModValidator: AdvancedModValidator,
    private val ultimateStudioRepository: UltimateStudioRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExportCenterUiState())
    val uiState: StateFlow<ExportCenterUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            ultimateStudioRepository.profiles.collect { list ->
                _uiState.value = _uiState.value.copy(
                    activeProfile = list.firstOrNull { it.isActive } ?: list.firstOrNull()
                )
            }
        }
    }

    fun addFilesToBundle(uris: List<Uri>) {
        viewModelScope.launch {
            val candidates = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    val meta = safDocumentHelper.querySingleFileMetadata(uri)
                    val name = meta?.fileName ?: uri.lastPathSegment ?: return@mapNotNull null
                    ExportCandidateFile(uri.toString(), name, meta?.sizeBytes ?: 0L)
                }
            }
            val merged = (_uiState.value.packageFiles + candidates).distinctBy { it.uriString }
            _uiState.value = _uiState.value.copy(packageFiles = merged)
            runPreExportValidation()
        }
    }

    fun runPreExportValidation() {
        viewModelScope.launch {
            val files = _uiState.value.packageFiles
            if (files.isEmpty()) return@launch
            _uiState.value = _uiState.value.copy(exportState = OperationState.Loading(message = "Validating package..."))
            val reports = files.map { f ->
                advancedModValidator.validateUri(Uri.parse(f.uriString), f.fileName, f.sizeBytes)
            }
            val totalBytes = files.sumOf { it.sizeBytes }
            val safeCount = reports.count { it.tier.name == "SAFE" }
            val comparison = advancedModValidator.buildLiveComparison(
                beforeLabel = "Raw Source",
                afterLabel = "Validated Package",
                beforeMetrics = mapOf(
                    "files" to files.size.toString(),
                    "validatedSafe" to "0",
                    "totalSize" to "$totalBytes B"
                ),
                afterMetrics = mapOf(
                    "files" to reports.size.toString(),
                    "validatedSafe" to safeCount.toString(),
                    "totalSize" to "$totalBytes B"
                )
            )
            _uiState.value = _uiState.value.copy(
                reports = reports,
                liveComparison = comparison,
                exportState = OperationState.Success("Validated ${reports.size} file(s): $safeCount SAFE")
            )
        }
    }

    fun exportJsonReport(destUri: Uri) {
        viewModelScope.launch {
            val projName = _uiState.value.activeProfile?.name ?: "SAYTO_Mod_Package"
            val json = advancedModValidator.formatReportsAsJson(_uiState.value.reports, projName)
            val ok = writeUtf8(destUri, json)
            _uiState.value = _uiState.value.copy(
                exportState = if (ok) OperationState.Success("Exported JSON manifest report") else OperationState.Error("Failed writing JSON report")
            )
        }
    }

    fun exportMarkdownReport(destUri: Uri) {
        viewModelScope.launch {
            val projName = _uiState.value.activeProfile?.name ?: "SAYTO_Mod_Package"
            val md = advancedModValidator.formatReportsAsMarkdown(_uiState.value.reports, projName)
            val ok = writeUtf8(destUri, md)
            _uiState.value = _uiState.value.copy(
                exportState = if (ok) OperationState.Success("Exported Markdown validation report") else OperationState.Error("Failed writing Markdown report")
            )
        }
    }

    fun exportValidatedZipBundle(destUri: Uri) {
        viewModelScope.launch {
            val st = _uiState.value
            _uiState.value = st.copy(exportState = OperationState.Loading(message = "Building validated ZIP bundle..."))
            val projName = st.activeProfile?.name ?: "SAYTO_Mod_Package"
            val json = advancedModValidator.formatReportsAsJson(st.reports, projName)
            val md = advancedModValidator.formatReportsAsMarkdown(st.reports, projName)

            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(destUri, "w")?.use { rawOut ->
                        ZipOutputStream(rawOut).use { zip ->
                            zip.putNextEntry(ZipEntry("manifest_validation.json"))
                            zip.write(json.toByteArray(Charsets.UTF_8))
                            zip.closeEntry()

                            zip.putNextEntry(ZipEntry("VALIDATION_REPORT.md"))
                            zip.write(md.toByteArray(Charsets.UTF_8))
                            zip.closeEntry()

                            st.activeProfile?.let { prof ->
                                zip.putNextEntry(ZipEntry("profile.json"))
                                zip.write(prof.manifestJson.toByteArray(Charsets.UTF_8))
                                zip.closeEntry()
                            }

                            st.packageFiles.forEach { file ->
                                val bytes = context.contentResolver.openInputStream(Uri.parse(file.uriString))?.use { it.readBytes() }
                                if (bytes != null) {
                                    zip.putNextEntry(ZipEntry("files/${file.fileName}"))
                                    zip.write(bytes)
                                    zip.closeEntry()
                                }
                            }
                        }
                    } != null
                }.getOrDefault(false)
            }
            if (ok) {
                ultimateStudioRepository.recordCommittedOperation(
                    moduleName = "EXPORT_CENTER",
                    actionLabel = "EXPORT_ZIP_BUNDLE",
                    targetName = projName,
                    beforeSummary = "${st.packageFiles.size} source file(s)",
                    afterSummary = "Validated ZIP + manifest exported"
                )
            }
            _uiState.value = _uiState.value.copy(
                exportState = if (ok) OperationState.Success("Exported validated ZIP bundle") else OperationState.Error("Failed building ZIP bundle")
            )
        }
    }

    private suspend fun writeUtf8(destUri: Uri, text: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(destUri, "wt")?.use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.flush()
            } != null
        }.getOrDefault(false)
    }

    class Factory(
        private val context: Context,
        private val safDocumentHelper: SafDocumentHelper,
        private val advancedModValidator: AdvancedModValidator,
        private val ultimateStudioRepository: UltimateStudioRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ExportCenterViewModel(
                context.applicationContext,
                safDocumentHelper,
                advancedModValidator,
                ultimateStudioRepository
            ) as T
        }
    }
}
