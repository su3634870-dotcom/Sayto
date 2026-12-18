package com.sayto.gtastudio.domain.models

enum class WorkspaceStatus {
    NO_FOLDER_SELECTED,
    FOLDER_SELECTED,
    ACCESS_UNAVAILABLE,
    REQUIRES_VERIFICATION
}

enum class GamePackageType(val packageId: String?) {
    ROCKSTAR_OFFICIAL("com.rockstargames.gtasa"),
    SAYTO_CUSTOM("com.sayto.gtasa"),
    UNIDENTIFIED(null)
}

data class WorkspaceFileEntry(
    val name: String,
    val uriString: String,
    val mimeType: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val extension: String,
    val canRead: Boolean = true,
    val canWrite: Boolean = false
)

data class WorkspaceAnalysis(
    val scannedAtMillis: Long,
    val detectedPackage: GamePackageType,
    val detectedFolderCount: Int,
    val detectedFileCount: Int,
    val hasModLoaderDirectory: Boolean,
    val detectedConfigFiles: List<String>,
    val detectedArchiveFiles: List<String>,
    val sampleTopEntries: List<WorkspaceFileEntry>,
    val isAnalyzed: Boolean
)

data class WorkspaceInfo(
    val treeUriString: String?,
    val folderName: String?,
    val status: WorkspaceStatus,
    val hasPersistedReadPermission: Boolean,
    val hasPersistedWritePermission: Boolean,
    val lastVerifiedMillis: Long?,
    val errorReason: String? = null,
    val analysis: WorkspaceAnalysis? = null
)
