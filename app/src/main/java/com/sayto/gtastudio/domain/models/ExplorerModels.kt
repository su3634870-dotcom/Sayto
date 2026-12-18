package com.sayto.gtastudio.domain.models

enum class GtaFileCategory {
    FOLDER,
    MODEL_3D,
    TEXTURE_DICTIONARY,
    IMAGE_TEXTURE,
    COLLISION,
    ARCHIVE,
    ANIMATION,
    ITEM_DEFINITION,
    MAP_PLACEMENT,
    GAME_DATA,
    CONFIG,
    AUDIO,
    OTHER
}

enum class ExplorerFilter {
    ALL,
    MODELS_3D,
    TEXTURES,
    ARCHIVES,
    COLLISION,
    ANIMATIONS,
    CONFIGS,
    AUDIO,
    FOLDERS
}

data class BreadcrumbSegment(
    val title: String,
    val uriString: String
)

data class ExplorerNodeItem(
    val entry: WorkspaceFileEntry,
    val category: GtaFileCategory,
    val relativePath: String,
    val parentUriString: String,
    val parentName: String,
    val depth: Int = 0,
    val childDirCount: Int? = null,
    val childFileCount: Int? = null
)

data class FileInspectionDetails(
    val entry: WorkspaceFileEntry,
    val category: GtaFileCategory,
    val relativePath: String,
    val headerHex: String?,
    val textPreview: String?,
    val textTruncated: Boolean = false,
    val isImgArchiveV2: Boolean? = null
)
