package com.sayto.gtastudio.domain.models

enum class CharacterFileStatus {
    NO_CHARACTER_LOADED,
    FILE_SELECTED,
    MODEL_PARSED,
    FORMAT_UNSUPPORTED,
    RENDERING_UNAVAILABLE
}

data class SelectedFileMetadata(
    val fileName: String,
    val uriString: String,
    val extension: String,
    val sizeBytes: Long,
    val mimeType: String,
    val lastModifiedMillis: Long
)

data class VehicleModelState(
    val selectedFile: SelectedFileMetadata? = null,
    val companionTxd: SelectedFileMetadata? = null,
    val loadState: OperationState<SelectedFileMetadata> = OperationState.Idle,
    val engineStatus: String = "RenderWare DFF/3D Engine awaiting Stage 2 implementation"
)

data class CharacterModelState(
    val selectedFile: SelectedFileMetadata? = null,
    val fileStatus: CharacterFileStatus = CharacterFileStatus.NO_CHARACTER_LOADED,
    val detectedFormatNote: String? = null
)

data class TextureItem(
    val id: String,
    val name: String,
    val uriString: String,
    val extension: String,
    val sizeBytes: Long,
    val widthPx: Int?,
    val heightPx: Int?,
    val isNativeBitmapSupported: Boolean,
    val isTxdArchive: Boolean
)

data class AudioTrackMetadata(
    val name: String,
    val uriString: String,
    val extension: String,
    val sizeBytes: Long,
    val durationMillis: Int,
    val isNativePlayable: Boolean
)

data class ArchiveInspectionInfo(
    val file: SelectedFileMetadata,
    val headerSignatureHex: String,
    val isImgHeaderCandidate: Boolean
)

enum class ModInstallMethod {
    MODLOADER_AUTO,
    MANUAL_DESTINATION
}

data class ModPreviewPlan(
    val method: ModInstallMethod,
    val sourceFolderName: String?,
    val sourceFolderUri: String?,
    val destinationFolderName: String?,
    val destinationFolderUri: String?,
    val sourceFiles: List<WorkspaceFileEntry>,
    val conflictingFileNames: List<String>,
    val compatibilityWarnings: List<String>
)
