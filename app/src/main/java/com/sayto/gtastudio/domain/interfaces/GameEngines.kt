package com.sayto.gtastudio.domain.interfaces

import android.net.Uri
import com.sayto.gtastudio.domain.models.ArchiveInspectionInfo
import com.sayto.gtastudio.domain.models.GameCompatibilityDiagnostics
import com.sayto.gtastudio.domain.models.ModPreviewPlan
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.SelectedFileMetadata
import com.sayto.gtastudio.domain.models.TextureItem
import com.sayto.gtastudio.domain.models.WorkspaceInfo

/**
 * Contract for Stage 2/3 RenderWare 3D scene rendering (vehicles, characters, materials, UV inspection).
 * Implementation is deferred to later development stages.
 */
interface RenderWareEngine {
    val engineId: String
    val isAvailable: Boolean
    suspend fun prepareScene(modelUri: Uri): OperationState<Unit>
    fun releaseScene()
}

/**
 * Contract for parsing GTA San Andreas RenderWare DFF binary geometry, frames, skeletons, and materials.
 */
interface DffReader {
    suspend fun readDffMetadata(uri: Uri): OperationState<SelectedFileMetadata>
}

/**
 * Contract for writing modified RenderWare DFF binary models back to storage.
 */
interface DffWriter {
    suspend fun writeDff(sourceUri: Uri, destinationUri: Uri): OperationState<Unit>
}

/**
 * Contract for decoding GTA San Andreas RenderWare TXD texture dictionaries.
 */
interface TxdReader {
    suspend fun listTextures(txdUri: Uri): OperationState<List<TextureItem>>
}

/**
 * Contract for encoding and rebuilding GTA San Andreas TXD texture dictionaries.
 */
interface TxdWriter {
    suspend fun writeTxd(destinationUri: Uri, textures: List<TextureItem>): OperationState<Unit>
}

/**
 * Contract for reading GTA IMG v1/v2 archive directory tables (e.g., gta3.img) without loading full archives into RAM.
 */
interface ImgArchiveReader {
    suspend fun inspectHeader(imgUri: Uri): OperationState<ArchiveInspectionInfo>
    suspend fun listEntries(imgUri: Uri): OperationState<List<String>>
}

/**
 * Contract for safely replacing, adding, and rebuilding IMG archive entries.
 */
interface ImgArchiveWriter {
    suspend fun replaceEntry(imgUri: Uri, entryName: String, replacementUri: Uri): OperationState<Unit>
    suspend fun extractEntry(imgUri: Uri, entryName: String, outputUri: Uri): OperationState<Unit>
}

/**
 * High-level archive engine boundary coordinating IMG/OBB inspection and safe transactional edits.
 */
interface GameArchiveEngine {
    val reader: ImgArchiveReader
    val writer: ImgArchiveWriter
}

/**
 * Contract for converting GTA textures (DXT1/DXT3/DXT5 DDS, TGA, RGBA8888, TXD rasters) to/from Android bitmaps.
 */
interface TextureCodec {
    fun supportsExtension(extension: String): Boolean
    suspend fun decodeDimensions(uri: Uri): OperationState<Pair<Int, Int>>
}

/**
 * Contract for GTA SA audio banks (OSW/IDX streams) as well as standard Android WAV/MP3/OGG playback metadata.
 */
interface AudioCodec {
    fun supportsNativePlayback(extension: String): Boolean
    fun supportsGtaBankFormat(extension: String): Boolean
}

/**
 * Contract for transactional ModLoader (Method A) and manual folder (Method B) installation with conflict checks.
 */
interface ModInstaller {
    suspend fun buildPreviewPlan(
        sourceFolderUri: Uri,
        destinationFolderUri: Uri?
    ): OperationState<ModPreviewPlan>

    suspend fun executeInstall(plan: ModPreviewPlan): OperationState<Unit>
}

/**
 * Contract for verifying GTA San Andreas Android 2.10, package identity, ARM64 ABI, and workspace compatibility.
 */
interface CompatibilityChecker {
    suspend fun evaluateCompatibility(workspace: WorkspaceInfo?): GameCompatibilityDiagnostics
}
