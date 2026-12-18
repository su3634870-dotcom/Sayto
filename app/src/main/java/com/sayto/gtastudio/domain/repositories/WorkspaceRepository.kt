package com.sayto.gtastudio.domain.repositories

import android.net.Uri
import com.sayto.gtastudio.domain.models.DiagnosticReportSnapshot
import com.sayto.gtastudio.domain.models.FolderPermissionDiagnostics
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.SelectedFileMetadata
import com.sayto.gtastudio.domain.models.StorageDiagnostics
import com.sayto.gtastudio.domain.models.TextureItem
import com.sayto.gtastudio.domain.models.WorkspaceFileEntry
import com.sayto.gtastudio.domain.models.WorkspaceInfo

interface WorkspaceRepository {
    suspend fun loadCurrentWorkspace(): WorkspaceInfo
    suspend fun setWorkspaceFromTreeUri(treeUri: Uri): OperationState<WorkspaceInfo>
    suspend fun verifyAndRefreshWorkspace(): WorkspaceInfo
    suspend fun clearWorkspace()

    suspend fun listDirectoryEntries(directoryUri: Uri): OperationState<List<WorkspaceFileEntry>>
    suspend fun readFileMetadata(fileUri: Uri): OperationState<SelectedFileMetadata>
    suspend fun readImageTextureItem(fileUri: Uri): OperationState<TextureItem>
    suspend fun readFileHeaderHex(fileUri: Uri, byteCount: Int = 16): OperationState<String>
    suspend fun inspectExplorerFile(
        entry: WorkspaceFileEntry,
        relativePath: String
    ): OperationState<com.sayto.gtastudio.domain.models.FileInspectionDetails>
    suspend fun searchExplorerEntries(
        startUri: Uri,
        startFolderName: String,
        query: String,
        includeSubdirectories: Boolean
    ): OperationState<List<com.sayto.gtastudio.domain.models.ExplorerNodeItem>>

    suspend fun runFullDiagnostics(): DiagnosticReportSnapshot
    suspend fun checkFolderPermissionsOnly(): FolderPermissionDiagnostics
    suspend fun checkStorageAvailabilityOnly(): StorageDiagnostics
}
