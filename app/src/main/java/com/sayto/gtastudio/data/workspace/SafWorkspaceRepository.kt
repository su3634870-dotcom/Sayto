package com.sayto.gtastudio.data.workspace

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.StatFs
import com.sayto.gtastudio.core.constants.AppConstants
import com.sayto.gtastudio.domain.models.DiagnosticReportSnapshot
import com.sayto.gtastudio.domain.models.DiagnosticStatus
import com.sayto.gtastudio.domain.models.ExplorerNodeItem
import com.sayto.gtastudio.domain.models.FileInspectionDetails
import com.sayto.gtastudio.domain.models.FolderPermissionDiagnostics
import com.sayto.gtastudio.domain.models.GtaFileCategory
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.RequiredFileStatus
import com.sayto.gtastudio.domain.models.SelectedFileMetadata
import com.sayto.gtastudio.domain.models.StorageDiagnostics
import com.sayto.gtastudio.domain.models.TextureItem
import com.sayto.gtastudio.domain.models.WorkspaceFileEntry
import com.sayto.gtastudio.domain.models.WorkspaceInfo
import com.sayto.gtastudio.domain.models.WorkspaceStatus
import com.sayto.gtastudio.domain.repositories.PreferencesRepository
import com.sayto.gtastudio.domain.repositories.WorkspaceRepository
import com.sayto.gtastudio.engine.diagnostics.EngineSelfTester
import com.sayto.gtastudio.storage.documentpicker.SafDocumentHelper
import com.sayto.gtastudio.storage.permissions.UriPermissionManager
import com.sayto.gtastudio.storage.workspaceaccess.WorkspaceIdentifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class SafWorkspaceRepository(
    private val context: Context,
    private val preferencesRepository: PreferencesRepository,
    private val permissionManager: UriPermissionManager,
    private val safHelper: SafDocumentHelper,
    private val workspaceIdentifier: WorkspaceIdentifier,
    private val engineSelfTester: EngineSelfTester? = null,
    private val zipModImporter: com.sayto.gtastudio.engine.mods.ZipModImporter? = null,
    private val modAnalyzer: com.sayto.gtastudio.engine.mods.ModAnalyzer? = null,
    private val destinationMapper: com.sayto.gtastudio.engine.mods.DestinationMapper? = null
) : WorkspaceRepository {

    override suspend fun loadCurrentWorkspace(): WorkspaceInfo = withContext(Dispatchers.IO) {
        val uriStr = preferencesRepository.savedWorkspaceUriFlow.first()
        val savedName = preferencesRepository.savedWorkspaceNameFlow.first()

        if (uriStr.isNullOrBlank()) {
            return@withContext WorkspaceInfo(
                treeUriString = null,
                folderName = null,
                status = WorkspaceStatus.NO_FOLDER_SELECTED,
                hasPersistedReadPermission = false,
                hasPersistedWritePermission = false,
                lastVerifiedMillis = null
            )
        }

        val uri = runCatching { Uri.parse(uriStr) }.getOrNull()
        if (uri == null) {
            return@withContext WorkspaceInfo(
                treeUriString = uriStr,
                folderName = savedName,
                status = WorkspaceStatus.ACCESS_UNAVAILABLE,
                hasPersistedReadPermission = false,
                hasPersistedWritePermission = false,
                lastVerifiedMillis = System.currentTimeMillis(),
                errorReason = "Malformed workspace URI"
            )
        }

        val grants = permissionManager.checkPersistedGrants(uri)
        val rootNode = safHelper.getTreeRootNode(uri)
        if (!grants.hasReadGrant && rootNode == null) {
            return@withContext WorkspaceInfo(
                treeUriString = uriStr,
                folderName = savedName,
                status = WorkspaceStatus.ACCESS_UNAVAILABLE,
                hasPersistedReadPermission = false,
                hasPersistedWritePermission = false,
                lastVerifiedMillis = System.currentTimeMillis(),
                errorReason = "SAF permission revoked or folder unavailable"
            )
        }

        if (rootNode == null) {
            return@withContext WorkspaceInfo(
                treeUriString = uriStr,
                folderName = savedName,
                status = WorkspaceStatus.REQUIRES_VERIFICATION,
                hasPersistedReadPermission = grants.hasReadGrant,
                hasPersistedWritePermission = grants.hasWriteGrant,
                lastVerifiedMillis = System.currentTimeMillis(),
                errorReason = "Folder could not be opened for verification"
            )
        }

        val resolvedName = rootNode.name.ifBlank { savedName ?: "Selected Folder" }
        val analysis = workspaceIdentifier.analyzeWorkspaceTree(uri, resolvedName)

        WorkspaceInfo(
            treeUriString = uriStr,
            folderName = resolvedName,
            status = WorkspaceStatus.FOLDER_SELECTED,
            hasPersistedReadPermission = grants.hasReadGrant,
            hasPersistedWritePermission = grants.hasWriteGrant,
            lastVerifiedMillis = System.currentTimeMillis(),
            analysis = analysis
        )
    }

    override suspend fun setWorkspaceFromTreeUri(treeUri: Uri): OperationState<WorkspaceInfo> =
        withContext(Dispatchers.IO) {
            try {
                val previousUri = preferencesRepository.savedWorkspaceUriFlow.first()
                if (!previousUri.isNullOrBlank() && previousUri != treeUri.toString()) {
                    runCatching { Uri.parse(previousUri) }.getOrNull()?.let {
                        permissionManager.releaseTreePermissions(it)
                    }
                }

                val grants = permissionManager.persistTreePermissions(treeUri)
                val rootNode = safHelper.getTreeRootNode(treeUri)
                    ?: return@withContext OperationState.Error("Selected SAF directory could not be read.")

                val folderName = rootNode.name.ifBlank {
                    treeUri.lastPathSegment?.substringAfterLast(':') ?: "Workspace"
                }
                preferencesRepository.saveWorkspaceSelection(treeUri, folderName)
                val analysis = workspaceIdentifier.analyzeWorkspaceTree(treeUri, folderName)

                val info = WorkspaceInfo(
                    treeUriString = treeUri.toString(),
                    folderName = folderName,
                    status = WorkspaceStatus.FOLDER_SELECTED,
                    hasPersistedReadPermission = grants.hasReadGrant,
                    hasPersistedWritePermission = grants.hasWriteGrant,
                    lastVerifiedMillis = System.currentTimeMillis(),
                    analysis = analysis
                )
                OperationState.Success(info)
            } catch (sec: SecurityException) {
                OperationState.PermissionRequired(sec.message ?: "Access denied by Android Storage Access Framework.")
            } catch (e: Exception) {
                OperationState.Error(e.message ?: "Failed to attach selected folder.", e)
            }
        }

    override suspend fun verifyAndRefreshWorkspace(): WorkspaceInfo = loadCurrentWorkspace()

    override suspend fun clearWorkspace() = withContext(Dispatchers.IO) {
        val uriStr = preferencesRepository.savedWorkspaceUriFlow.first()
        if (!uriStr.isNullOrBlank()) {
            runCatching { Uri.parse(uriStr) }.getOrNull()?.let {
                permissionManager.releaseTreePermissions(it)
            }
        }
        preferencesRepository.clearWorkspaceSelection()
    }

    override suspend fun listDirectoryEntries(directoryUri: Uri): OperationState<List<WorkspaceFileEntry>> =
        withContext(Dispatchers.IO) {
            try {
                val nodes = safHelper.listChildren(directoryUri)
                val entries = nodes.map { with(safHelper) { it.toWorkspaceFileEntry() } }
                OperationState.Success(entries)
            } catch (sec: SecurityException) {
                OperationState.PermissionRequired(sec.message ?: "Directory read permission unavailable.")
            } catch (e: Exception) {
                OperationState.Error(e.message ?: "Failed to list directory entries.", e)
            }
        }

    override suspend fun readFileMetadata(fileUri: Uri): OperationState<SelectedFileMetadata> =
        withContext(Dispatchers.IO) {
            val meta = safHelper.querySingleFileMetadata(fileUri)
            if (meta != null) {
                OperationState.Success(meta)
            } else {
                OperationState.Error("Unable to read file metadata from selected URI.")
            }
        }

    override suspend fun readImageTextureItem(fileUri: Uri): OperationState<TextureItem> =
        withContext(Dispatchers.IO) {
            val item = safHelper.readImageTextureItem(fileUri)
            if (item != null) {
                OperationState.Success(item)
            } else {
                OperationState.Error("Unable to inspect selected image or texture file.")
            }
        }

    override suspend fun readFileHeaderHex(fileUri: Uri, byteCount: Int): OperationState<String> =
        withContext(Dispatchers.IO) {
            val hex = safHelper.readFileHeaderHex(fileUri, byteCount)
            if (hex != null) {
                OperationState.Success(hex)
            } else {
                OperationState.Error("Unable to read file header bytes.")
            }
        }

    override suspend fun inspectExplorerFile(
        entry: WorkspaceFileEntry,
        relativePath: String
    ): OperationState<FileInspectionDetails> = withContext(Dispatchers.IO) {
        try {
            val uri = Uri.parse(entry.uriString)
            val category = classifyEntry(entry)
            val headerHex = if (!entry.isDirectory) safHelper.readFileHeaderHex(uri, 16) else null
            val isTextConfig = entry.extension in setOf("ide", "ipl", "dat", "cfg", "ini", "txt")
            val textPair = if (isTextConfig && !entry.isDirectory) {
                safHelper.readTextPreviewBounded(uri)
            } else {
                null
            }
            val isImgV2 = if (entry.extension == "img" && headerHex != null) {
                headerHex.startsWith("56 45 52 32") // ASCII "VER2"
            } else {
                null
            }
            OperationState.Success(
                FileInspectionDetails(
                    entry = entry,
                    category = category,
                    relativePath = relativePath,
                    headerHex = headerHex,
                    textPreview = textPair?.first,
                    textTruncated = textPair?.second ?: false,
                    isImgArchiveV2 = isImgV2
                )
            )
        } catch (sec: SecurityException) {
            OperationState.PermissionRequired(sec.message ?: "Read access unavailable.")
        } catch (e: Exception) {
            OperationState.Error(e.message ?: "Unable to inspect selected file.", e)
        }
    }

    override suspend fun searchExplorerEntries(
        startUri: Uri,
        startFolderName: String,
        query: String,
        includeSubdirectories: Boolean
    ): OperationState<List<ExplorerNodeItem>> = withContext(Dispatchers.IO) {
        try {
            val raw = safHelper.searchTreeBounded(
                startUri = startUri,
                startFolderName = startFolderName,
                query = query,
                includeSubdirectories = includeSubdirectories
            )
            val items = raw.map { (node, path, parentPair) ->
                val entry = with(safHelper) { node.toWorkspaceFileEntry() }
                ExplorerNodeItem(
                    entry = entry,
                    category = classifyEntry(entry),
                    relativePath = path,
                    parentUriString = parentPair.first,
                    parentName = parentPair.second
                )
            }
            OperationState.Success(items)
        } catch (sec: SecurityException) {
            OperationState.PermissionRequired(sec.message ?: "Search read permission unavailable.")
        } catch (e: Exception) {
            OperationState.Error(e.message ?: "Search failed.", e)
        }
    }

    companion object {
        fun classifyEntry(entry: WorkspaceFileEntry): GtaFileCategory {
            if (entry.isDirectory) return GtaFileCategory.FOLDER
            return when (entry.extension.lowercase()) {
                "dff" -> GtaFileCategory.MODEL_3D
                "txd" -> GtaFileCategory.TEXTURE_DICTIONARY
                "png", "jpg", "jpeg", "bmp", "tga", "dds", "webp" -> GtaFileCategory.IMAGE_TEXTURE
                "col" -> GtaFileCategory.COLLISION
                "img", "obb" -> GtaFileCategory.ARCHIVE
                "ifp" -> GtaFileCategory.ANIMATION
                "ide" -> GtaFileCategory.ITEM_DEFINITION
                "ipl" -> GtaFileCategory.MAP_PLACEMENT
                "dat" -> GtaFileCategory.GAME_DATA
                "cfg", "ini" -> GtaFileCategory.CONFIG
                "wav", "mp3", "ogg", "m4a" -> GtaFileCategory.AUDIO
                else -> GtaFileCategory.OTHER
            }
        }
    }

    override suspend fun checkStorageAvailabilityOnly(): StorageDiagnostics =
        withContext(Dispatchers.IO) {
            try {
                val statFs = StatFs(context.filesDir.absolutePath)
                val totalBytes = statFs.totalBytes
                val availableBytes = statFs.availableBytes
                val minRecommendedBytes = 2L * 1024L * 1024L * 1024L // 2 GB recommended for large GTA archives
                val criticalBytes = 512L * 1024L * 1024L

                val status = when {
                    availableBytes < criticalBytes -> DiagnosticStatus.FAILED
                    availableBytes < minRecommendedBytes -> DiagnosticStatus.WARNING
                    else -> DiagnosticStatus.PASSED
                }

                StorageDiagnostics(
                    totalBytes = totalBytes,
                    availableBytes = availableBytes,
                    status = status,
                    hasSufficientSpaceForLargeArchives = availableBytes >= minRecommendedBytes,
                    scopedAccessNote = "Internal app-accessible volume measured via StatFs; external game directories remain governed by Android SAF scoped grants."
                )
            } catch (e: Exception) {
                StorageDiagnostics(
                    totalBytes = 0L,
                    availableBytes = 0L,
                    status = DiagnosticStatus.UNKNOWN,
                    hasSufficientSpaceForLargeArchives = false,
                    scopedAccessNote = e.message ?: "Unable to query storage metrics."
                )
            }
        }

    override suspend fun checkFolderPermissionsOnly(): FolderPermissionDiagnostics =
        withContext(Dispatchers.IO) {
            val workspace = loadCurrentWorkspace()
            evaluateFolderPermissions(workspace, runSafeWriteProbe = true)
        }

    override suspend fun runFullDiagnostics(): DiagnosticReportSnapshot =
        withContext(Dispatchers.IO) {
            val workspace = loadCurrentWorkspace()
            val folderPerm = evaluateFolderPermissions(workspace, runSafeWriteProbe = true)
            val storage = checkStorageAvailabilityOnly()
            val compatibility = workspaceIdentifier.evaluateCompatibility(workspace)
            val requiredFiles = workspaceIdentifier.inspectRequiredGameFiles(workspace)

            val warnings = mutableListOf<String>()
            val errors = mutableListOf<String>()

            when (folderPerm.status) {
                DiagnosticStatus.FAILED -> errors += folderPerm.detailMessage
                DiagnosticStatus.WARNING -> warnings += folderPerm.detailMessage
                else -> Unit
            }

            when (storage.status) {
                DiagnosticStatus.FAILED -> errors += "Available internal storage is critically low (< 512 MB)."
                DiagnosticStatus.WARNING -> warnings += "Available storage is below 2 GB; large IMG/OBB operations may fail."
                DiagnosticStatus.UNKNOWN -> warnings += "Could not determine storage capacity."
                DiagnosticStatus.PASSED -> Unit
            }

            if (!compatibility.isArm64Device) {
                errors += "Device ABI does not report arm64-v8a support (${compatibility.deviceAbis.joinToString()})."
            }
            if (compatibility.isAndroid210TargetMatch == false) {
                warnings += "Detected GTA SA version (${compatibility.installedPackageVersion}) differs from target 2.10."
            }

            val missingFiles = requiredFiles.filter { it.status == RequiredFileStatus.MISSING }
            val inaccessibleFiles = requiredFiles.filter { it.status == RequiredFileStatus.NOT_ACCESSIBLE }
            if (missingFiles.isNotEmpty()) {
                warnings += "Missing expected game items: ${missingFiles.joinToString { it.fileName }}"
            }
            if (inaccessibleFiles.isNotEmpty() && folderPerm.hasSelectedFolder) {
                errors += "Inaccessible game items: ${inaccessibleFiles.joinToString { it.fileName }}"
            }

            val engineChecks = engineSelfTester?.runAllSelfTests().orEmpty()
            val stage3Checks = if (engineSelfTester != null && zipModImporter != null && modAnalyzer != null && destinationMapper != null) {
                engineSelfTester.runStage3ReadinessChecks(
                    workspace = workspace,
                    folderPermissions = folderPerm,
                    zipModImporter = zipModImporter,
                    modAnalyzer = modAnalyzer,
                    destinationMapper = destinationMapper
                )
            } else {
                emptyList()
            }

            DiagnosticReportSnapshot(
                scannedAtMillis = System.currentTimeMillis(),
                appVersion = AppConstants.DEV_VERSION,
                targetReleaseVersion = AppConstants.TARGET_RELEASE_VERSION,
                androidVersion = Build.VERSION.RELEASE ?: "Unknown",
                apiLevel = Build.VERSION.SDK_INT,
                deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
                deviceAbis = compatibility.deviceAbis,
                gameCompatibility = compatibility,
                folderPermissions = folderPerm,
                storage = storage,
                requiredFiles = requiredFiles,
                warnings = warnings,
                errors = errors,
                engineDiagnostics = engineChecks,
                stage3Readiness = stage3Checks
            )
        }

    private fun evaluateFolderPermissions(
        workspace: WorkspaceInfo,
        runSafeWriteProbe: Boolean
    ): FolderPermissionDiagnostics {
        val uriStr = workspace.treeUriString
        if (uriStr.isNullOrBlank() || workspace.status == WorkspaceStatus.NO_FOLDER_SELECTED) {
            return FolderPermissionDiagnostics(
                hasSelectedFolder = false,
                folderName = null,
                treeUriString = null,
                isUriAccessible = false,
                hasPersistedReadGrant = false,
                hasPersistedWriteGrant = false,
                verifiedReadAccess = false,
                verifiedWriteAccess = false,
                status = DiagnosticStatus.UNKNOWN,
                detailMessage = "No game workspace folder selected yet."
            )
        }

        val uri = runCatching { Uri.parse(uriStr) }.getOrNull()
        if (uri == null) {
            return FolderPermissionDiagnostics(
                hasSelectedFolder = true,
                folderName = workspace.folderName,
                treeUriString = uriStr,
                isUriAccessible = false,
                hasPersistedReadGrant = false,
                hasPersistedWriteGrant = false,
                verifiedReadAccess = false,
                verifiedWriteAccess = false,
                status = DiagnosticStatus.FAILED,
                detailMessage = "Stored workspace URI is invalid."
            )
        }

        val grants = permissionManager.checkPersistedGrants(uri)
        val rootNode = safHelper.getTreeRootNode(uri)
        val canReadChildren = if (rootNode != null) {
            runCatching { safHelper.listChildren(uri); true }.getOrDefault(false)
        } else {
            false
        }

        val verifiedWrite = if (runSafeWriteProbe && rootNode != null && grants.hasWriteGrant) {
            safHelper.probeWriteAccessSafely(uri)
        } else {
            false
        }

        val status: DiagnosticStatus
        val detail: String
        when {
            rootNode == null || !canReadChildren -> {
                status = DiagnosticStatus.FAILED
                detail = "Folder access revoked or unavailable via SAF. Please reselect the game folder."
            }
            !grants.hasReadGrant -> {
                status = DiagnosticStatus.WARNING
                detail = "Folder is readable in current session, but persisted SAF read grant was not retained."
            }
            !grants.hasWriteGrant || !verifiedWrite -> {
                status = DiagnosticStatus.WARNING
                detail = "Read access verified, but SAF write access is unavailable or restricted for this location."
            }
            else -> {
                status = DiagnosticStatus.PASSED
                detail = "Persisted SAF read and safe temporary write probe both succeeded without touching game files."
            }
        }

        return FolderPermissionDiagnostics(
            hasSelectedFolder = true,
            folderName = workspace.folderName ?: rootNode?.name,
            treeUriString = uriStr,
            isUriAccessible = rootNode != null && canReadChildren,
            hasPersistedReadGrant = grants.hasReadGrant,
            hasPersistedWriteGrant = grants.hasWriteGrant,
            verifiedReadAccess = canReadChildren,
            verifiedWriteAccess = verifiedWrite,
            status = status,
            detailMessage = detail
        )
    }
}
