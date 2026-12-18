package com.sayto.gtastudio.domain.models

enum class ModResourceType {
    DFF,
    TXD,
    IMG,
    COL,
    IFP,
    IDE,
    IPL,
    DAT,
    CFG,
    INI,
    AUDIO,
    GTA_AUDIO_BANK,
    ARCHIVE_ZIP,
    IMAGE,
    UNKNOWN
}

enum class ModCategory {
    VEHICLE,
    CHARACTER,
    TEXTURE,
    AUDIO,
    CONFIG,
    ARCHIVE,
    MIXED,
    UNKNOWN
}

enum class ModSourceKind {
    ZIP_ARCHIVE,
    INDIVIDUAL_FILES,
    SAF_FOLDER,
    LOCAL_DIRECTORY,
    STUDIO_EXPORT
}

enum class ModTargetRoute {
    MODLOADER_FOLDER,
    GTA3_IMG_ARCHIVE,
    MODELS_DIR,
    DATA_DIR,
    TEXDB_DIR,
    AUDIO_DIR,
    CUSTOM_SAF_DIR
}

enum class ConflictResolution {
    UNDECIDED,
    OVERWRITE,
    SKIP,
    CANCEL
}

enum class DependencySeverity {
    WARNING,
    ERROR
}

enum class ModPreviewAction {
    NEW_FILE,
    REPLACE_EXISTING,
    SKIPPED,
    CONFLICT_REQUIRES_CONFIRMATION,
    UNSUPPORTED
}

enum class FileInstallResultStatus {
    INSTALLED,
    FAILED,
    SKIPPED,
    CANCELLED
}

enum class ModInstallOverallStatus {
    SUCCESS,
    PARTIAL,
    FAILED,
    CANCELLED
}

data class ImportedModFile(
    val id: String,
    val displayName: String,
    val relativePath: String,
    val sourceUriString: String,
    val localStagedPath: String? = null,
    val sizeBytes: Long,
    val extension: String,
    val detectedType: ModResourceType,
    val signatureValid: Boolean,
    val signatureNote: String,
    val sha256Hex: String,
    val isUnsupported: Boolean = false,
    val unsupportedReason: String? = null,
    val referencedTextures: List<String> = emptyList(),
    val containedTextureNames: List<String> = emptyList(),
    val modelNameHint: String? = null,
    val suggestedRoute: ModTargetRoute = ModTargetRoute.MODLOADER_FOLDER,
    val customDestinationSubdir: String? = null,
    val included: Boolean = !isUnsupported
)

data class ModImportBatch(
    val batchId: String,
    val modName: String,
    val sourceKind: ModSourceKind,
    val sourceLabel: String,
    val stagingDirPath: String? = null,
    val files: List<ImportedModFile>,
    val rejectedZipEntries: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val totalBytes: Long = files.sumOf { it.sizeBytes },
    val importedAtMillis: Long = System.currentTimeMillis()
)

data class ModDependencyIssue(
    val severity: DependencySeverity,
    val fileName: String,
    val description: String
)

data class ConfigFileDiff(
    val fileName: String,
    val relativePath: String,
    val targetExistsInWorkspace: Boolean,
    val addedLines: List<String>,
    val removedLines: List<String>,
    val previewText: String
)

data class ModConflictItem(
    val fileId: String,
    val fileName: String,
    val relativeDestinationPath: String,
    val existingTargetPath: String,
    val existingSizeBytes: Long?,
    val resolution: ConflictResolution = ConflictResolution.UNDECIDED
)

data class VehicleIdeEntry(
    val id: Int,
    val modelName: String,
    val txdName: String,
    val vehicleType: String,
    val handlingId: String,
    val gameName: String,
    val anims: String,
    val vehicleClass: String,
    val rawLine: String
)

data class HandlingCfgEntry(
    val identifier: String,
    val mass: String,
    val drag: String,
    val rawLine: String
)

data class VehicleSlotCandidate(
    val modDisplayName: String,
    val sourceDffFile: ImportedModFile?,
    val sourceTxdFile: ImportedModFile?,
    val sourceColFile: ImportedModFile?,
    val inferredModelName: String?,
    val matchedIdeEntry: VehicleIdeEntry?,
    val matchedHandlingEntry: HandlingCfgEntry?,
    val ambiguousMatches: List<VehicleIdeEntry> = emptyList(),
    val missingAssets: List<String> = emptyList(),
    val confirmedTargetSlot: VehicleIdeEntry? = null
) {
    val isAmbiguous: Boolean get() = ambiguousMatches.size > 1
    val requiresManualSlotChoice: Boolean
        get() = confirmedTargetSlot == null && (matchedIdeEntry == null || isAmbiguous)
}

data class ModLoaderInspection(
    val detected: Boolean,
    val modLoaderUriString: String? = null,
    val modLoaderPathLabel: String? = null,
    val existingModFolders: List<String> = emptyList(),
    val detectedIniFiles: List<String> = emptyList(),
    val duplicateModNames: List<String> = emptyList(),
    val configSummary: String = ""
)

data class ModAnalysisReport(
    val batch: ModImportBatch,
    val category: ModCategory,
    val supportedFilesCount: Int,
    val unsupportedFilesCount: Int,
    val estimatedRequiredBytes: Long,
    val dependencyIssues: List<ModDependencyIssue>,
    val configDiffs: List<ConfigFileDiff>,
    val vehicleCandidates: List<VehicleSlotCandidate>,
    val workspaceVehiclesIdeEntries: List<VehicleIdeEntry>,
    val modLoaderInspection: ModLoaderInspection,
    val summaryNotes: List<String>
)

data class ModInstallPreviewItem(
    val file: ImportedModFile,
    val destinationRoute: ModTargetRoute,
    val destinationDisplayPath: String,
    val destinationRelativeDir: String,
    val destinationFileName: String,
    val action: ModPreviewAction,
    val hasConflict: Boolean,
    val conflictResolution: ConflictResolution,
    val included: Boolean
)

data class FileInstallOutcome(
    val fileName: String,
    val sourceRelativePath: String,
    val destinationPath: String,
    val status: FileInstallResultStatus,
    val bytesWritten: Long,
    val sourceSha256: String,
    val verifiedSha256: String?,
    val detailMessage: String
)

data class ModInstallExecutionResult(
    val installId: String,
    val modName: String,
    val category: ModCategory,
    val method: ModInstallMethod,
    val destinationSummary: String,
    val overallStatus: ModInstallOverallStatus,
    val startedAtMillis: Long,
    val completedAtMillis: Long,
    val installedCount: Int,
    val skippedCount: Int,
    val failedCount: Int,
    val cancelledCount: Int = 0,
    val fileOutcomes: List<FileInstallOutcome>,
    val failureSummary: String? = null,
    val stagingCleaned: Boolean = false
)

data class ModInstallProgress(
    val currentFileIndex: Int,
    val totalFiles: Int,
    val currentFileName: String,
    val bytesCopied: Long,
    val totalBytes: Long,
    val stageLabel: String
)

data class ModLibraryEntry(
    val id: String,
    val modName: String,
    val category: ModCategory,
    val sourceKind: ModSourceKind,
    val sourceLabel: String,
    val method: ModInstallMethod,
    val destinationSummary: String,
    val fileCount: Int,
    val totalSizeBytes: Long,
    val latestStatus: String,
    val updatedAtMillis: Long,
    val latestHistoryId: Long? = null
)

data class ModInstallHistoryRecord(
    val id: Long = 0L,
    val modId: String,
    val modName: String,
    val category: ModCategory,
    val method: ModInstallMethod,
    val destinationSummary: String,
    val overallStatus: ModInstallOverallStatus,
    val installedCount: Int,
    val skippedCount: Int,
    val failedCount: Int,
    val fileManifestSummary: String,
    val failureDetails: String? = null,
    val timestampMillis: Long
)
