package com.sayto.gtastudio.engine.mods

import android.content.Context
import android.net.Uri
import com.sayto.gtastudio.domain.models.ConflictResolution
import com.sayto.gtastudio.domain.models.FileInstallOutcome
import com.sayto.gtastudio.domain.models.FileInstallResultStatus
import com.sayto.gtastudio.domain.models.ImportedModFile
import com.sayto.gtastudio.domain.models.ModAnalysisReport
import com.sayto.gtastudio.domain.models.ModInstallExecutionResult
import com.sayto.gtastudio.domain.models.ModInstallMethod
import com.sayto.gtastudio.domain.models.ModInstallOverallStatus
import com.sayto.gtastudio.domain.models.ModInstallPreviewItem
import com.sayto.gtastudio.domain.models.ModInstallProgress
import com.sayto.gtastudio.domain.models.ModTargetRoute
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.WorkspaceInfo
import com.sayto.gtastudio.domain.models.WorkspaceStatus
import com.sayto.gtastudio.engine.img.PendingImgEdit
import com.sayto.gtastudio.engine.img.RealImgArchiveReader
import com.sayto.gtastudio.engine.img.RealImgArchiveWriter
import com.sayto.gtastudio.storage.documentpicker.SafDocumentHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

class ModInstaller(
    private val context: Context,
    private val safDocumentHelper: SafDocumentHelper,
    private val zipModImporter: ZipModImporter,
    private val imgReader: RealImgArchiveReader,
    private val imgWriter: RealImgArchiveWriter
) {

    suspend fun installMod(
        report: ModAnalysisReport,
        method: ModInstallMethod,
        previewItems: List<ModInstallPreviewItem>,
        workspace: WorkspaceInfo?,
        manualDestinationUri: Uri?,
        cleanupStagingAfterInstall: Boolean = true,
        onProgress: (ModInstallProgress) -> Unit = {}
    ): OperationState<ModInstallExecutionResult> = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        val installId = UUID.randomUUID().toString()

        // 1. Validate unresolved conflicts (NEVER silently overwrite)
        val unresolvedConflicts = previewItems.filter {
            it.included && it.hasConflict && it.conflictResolution == ConflictResolution.UNDECIDED
        }
        if (unresolvedConflicts.isNotEmpty()) {
            return@withContext OperationState.Error(
                "Explicit conflict resolution required before installation for: ${
                    unresolvedConflicts.joinToString { it.destinationFileName }
                }"
            )
        }

        if (previewItems.any { it.conflictResolution == ConflictResolution.CANCEL }) {
            if (cleanupStagingAfterInstall) {
                zipModImporter.cleanupStagingDir(report.batch.stagingDirPath)
            }
            return@withContext OperationState.Success(
                ModInstallExecutionResult(
                    installId = installId,
                    modName = report.batch.modName,
                    category = report.category,
                    method = method,
                    destinationSummary = "Cancelled by user",
                    overallStatus = ModInstallOverallStatus.CANCELLED,
                    startedAtMillis = startedAt,
                    completedAtMillis = System.currentTimeMillis(),
                    installedCount = 0,
                    skippedCount = previewItems.size,
                    failedCount = 0,
                    cancelledCount = previewItems.size,
                    fileOutcomes = emptyList(),
                    failureSummary = "Installation cancelled at conflict review.",
                    stagingCleaned = cleanupStagingAfterInstall
                )
            )
        }

        // 2. Validate destination availability
        val workspaceUri = workspace
            ?.takeIf { it.status == WorkspaceStatus.FOLDER_SELECTED && it.treeUriString != null }
            ?.treeUriString
            ?.let { runCatching { Uri.parse(it) }.getOrNull() }

        val needsWorkspace = previewItems.any {
            it.included && it.destinationRoute != ModTargetRoute.CUSTOM_SAF_DIR
        } || (manualDestinationUri == null && previewItems.any { it.included })

        if (needsWorkspace && workspaceUri == null) {
            return@withContext OperationState.PermissionRequired(
                "Active writable GTA San Andreas workspace folder is required."
            )
        }

        val activeItems = previewItems.filter { it.included && !it.file.isUnsupported }
        if (activeItems.isEmpty()) {
            return@withContext OperationState.Error("No valid files selected for installation.")
        }

        val totalBytes = activeItems.sumOf { it.file.sizeBytes }
        var cumulativeBytes = 0L
        val outcomes = mutableListOf<FileInstallOutcome>()

        // Separate skipped items for transparent reporting
        previewItems.filter { !it.included || it.file.isUnsupported }.forEach { skipped ->
            outcomes += FileInstallOutcome(
                fileName = skipped.destinationFileName,
                sourceRelativePath = skipped.file.relativePath,
                destinationPath = skipped.destinationDisplayPath,
                status = FileInstallResultStatus.SKIPPED,
                bytesWritten = 0L,
                sourceSha256 = skipped.file.sha256Hex,
                verifiedSha256 = null,
                detailMessage = if (skipped.file.isUnsupported) {
                    skipped.file.unsupportedReason ?: "Unsupported resource"
                } else {
                    "Skipped by user"
                }
            )
        }

        // Partition IMG archive target items vs direct SAF file items
        val imgItems = activeItems.filter { it.destinationRoute == ModTargetRoute.GTA3_IMG_ARCHIVE }
        val directItems = activeItems.filter { it.destinationRoute != ModTargetRoute.GTA3_IMG_ARCHIVE }

        try {
            // 3. Process Direct SAF File Items
            for ((index, item) in directItems.withIndex()) {
                currentCoroutineContext().ensureActive()
                onProgress(
                    ModInstallProgress(
                        currentFileIndex = index + 1,
                        totalFiles = activeItems.size,
                        currentFileName = item.destinationFileName,
                        bytesCopied = cumulativeBytes,
                        totalBytes = totalBytes,
                        stageLabel = "Copying ${item.destinationFileName}"
                    )
                )

                val outcome = installSingleDirectFile(
                    item = item,
                    workspaceUri = workspaceUri,
                    manualDestinationUri = manualDestinationUri
                )
                outcomes += outcome
                cumulativeBytes += item.file.sizeBytes
            }

            // 4. Process GTA3.IMG rebuild items transactionally if present
            if (imgItems.isNotEmpty() && workspaceUri != null) {
                currentCoroutineContext().ensureActive()
                onProgress(
                    ModInstallProgress(
                        currentFileIndex = directItems.size + 1,
                        totalFiles = activeItems.size,
                        currentFileName = "gta3.img",
                        bytesCopied = cumulativeBytes,
                        totalBytes = totalBytes,
                        stageLabel = "Rebuilding gta3.img VER2 safely"
                    )
                )
                val imgOutcomes = installIntoGta3ImgArchive(imgItems, workspaceUri)
                outcomes += imgOutcomes
                cumulativeBytes += imgItems.sumOf { it.file.sizeBytes }
            }
        } catch (cancel: CancellationException) {
            val handledNames = outcomes.map { it.sourceRelativePath }.toSet()
            activeItems.filter { it.file.relativePath !in handledNames }.forEach { remaining ->
                outcomes += FileInstallOutcome(
                    fileName = remaining.destinationFileName,
                    sourceRelativePath = remaining.file.relativePath,
                    destinationPath = remaining.destinationDisplayPath,
                    status = FileInstallResultStatus.CANCELLED,
                    bytesWritten = 0L,
                    sourceSha256 = remaining.file.sha256Hex,
                    verifiedSha256 = null,
                    detailMessage = "Installation cancelled before file copy."
                )
            }
            val cleaned = if (cleanupStagingAfterInstall) {
                zipModImporter.cleanupStagingDir(report.batch.stagingDirPath)
            } else false

            return@withContext OperationState.Success(
                summarizeExecution(
                    installId = installId,
                    report = report,
                    method = method,
                    startedAt = startedAt,
                    outcomes = outcomes,
                    forcedStatus = ModInstallOverallStatus.CANCELLED,
                    stagingCleaned = cleaned
                )
            )
        }

        val cleaned = if (cleanupStagingAfterInstall) {
            zipModImporter.cleanupStagingDir(report.batch.stagingDirPath)
        } else false

        OperationState.Success(
            summarizeExecution(
                installId = installId,
                report = report,
                method = method,
                startedAt = startedAt,
                outcomes = outcomes,
                forcedStatus = null,
                stagingCleaned = cleaned
            )
        )
    }

    private suspend fun installSingleDirectFile(
        item: ModInstallPreviewItem,
        workspaceUri: Uri?,
        manualDestinationUri: Uri?
    ): FileInstallOutcome {
        val file = item.file
        val (baseUri, relSegments) = resolveTargetRootAndSegments(item, workspaceUri, manualDestinationUri)
            ?: return FileInstallOutcome(
                fileName = item.destinationFileName,
                sourceRelativePath = file.relativePath,
                destinationPath = item.destinationDisplayPath,
                status = FileInstallResultStatus.FAILED,
                bytesWritten = 0L,
                sourceSha256 = file.sha256Hex,
                verifiedSha256 = null,
                detailMessage = "No accessible SAF destination directory."
            )

        // Ensure subdirectories exist safely
        val targetParentNode = safDocumentHelper.resolveOrCreateDirectoryPath(baseUri, relSegments)
            .getOrElse { err ->
                return FileInstallOutcome(
                    fileName = item.destinationFileName,
                    sourceRelativePath = file.relativePath,
                    destinationPath = item.destinationDisplayPath,
                    status = FileInstallResultStatus.FAILED,
                    bytesWritten = 0L,
                    sourceSha256 = file.sha256Hex,
                    verifiedSha256 = null,
                    detailMessage = "Failed to prepare target folder: ${err.message}"
                )
            }

        val allowOverwrite = item.conflictResolution == ConflictResolution.OVERWRITE
        val targetFileNode = safDocumentHelper.createOrOpenTargetFile(
            parentDirUri = targetParentNode.uri,
            fileName = item.destinationFileName,
            overwriteExisting = allowOverwrite
        ).getOrElse { err ->
            return FileInstallOutcome(
                fileName = item.destinationFileName,
                sourceRelativePath = file.relativePath,
                destinationPath = item.destinationDisplayPath,
                status = FileInstallResultStatus.FAILED,
                bytesWritten = 0L,
                sourceSha256 = file.sha256Hex,
                verifiedSha256 = null,
                detailMessage = "Failed to create/open target document: ${err.message}"
            )
        }

        // Compute source SHA-256 while streaming if not already computed
        val sourceDigest = MessageDigest.getInstance("SHA-256")
        var copiedBytes = 0L

        try {
            val input = openSourceInputStream(file)
                ?: return FileInstallOutcome(
                    fileName = item.destinationFileName,
                    sourceRelativePath = file.relativePath,
                    destinationPath = item.destinationDisplayPath,
                    status = FileInstallResultStatus.FAILED,
                    bytesWritten = 0L,
                    sourceSha256 = file.sha256Hex,
                    verifiedSha256 = null,
                    detailMessage = "Source stream is no longer readable."
                )

            input.use { srcStream ->
                val outStream = context.contentResolver.openOutputStream(targetFileNode.uri, "wt")
                    ?: context.contentResolver.openOutputStream(targetFileNode.uri, "w")
                    ?: return FileInstallOutcome(
                        fileName = item.destinationFileName,
                        sourceRelativePath = file.relativePath,
                        destinationPath = item.destinationDisplayPath,
                        status = FileInstallResultStatus.FAILED,
                        bytesWritten = 0L,
                        sourceSha256 = file.sha256Hex,
                        verifiedSha256 = null,
                        detailMessage = "SAF denied write stream for ${item.destinationFileName}."
                    )

                outStream.use { dst ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = srcStream.read(buffer)
                        if (read <= 0) break
                        sourceDigest.update(buffer, 0, read)
                        dst.write(buffer, 0, read)
                        copiedBytes += read
                    }
                    dst.flush()
                }
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (sec: SecurityException) {
            return FileInstallOutcome(
                fileName = item.destinationFileName,
                sourceRelativePath = file.relativePath,
                destinationPath = item.destinationDisplayPath,
                status = FileInstallResultStatus.FAILED,
                bytesWritten = copiedBytes,
                sourceSha256 = file.sha256Hex,
                verifiedSha256 = null,
                detailMessage = "SAF write permission error: ${sec.message}"
            )
        } catch (e: Exception) {
            return FileInstallOutcome(
                fileName = item.destinationFileName,
                sourceRelativePath = file.relativePath,
                destinationPath = item.destinationDisplayPath,
                status = FileInstallResultStatus.FAILED,
                bytesWritten = copiedBytes,
                sourceSha256 = file.sha256Hex,
                verifiedSha256 = null,
                detailMessage = "Stream copy failed: ${e.message}"
            )
        }

        val expectedSha = if (file.sha256Hex.isNotBlank()) {
            file.sha256Hex
        } else {
            sourceDigest.digest().joinToString("") { "%02x".format(it) }
        }

        // Post-write SAF verification (re-open target & verify byte count + SHA-256)
        val (verifiedBytes, verifiedSha) = verifyWrittenUri(targetFileNode.uri)
        val verifiedOk = verifiedSha != null &&
            verifiedSha.equals(expectedSha, ignoreCase = true) &&
            verifiedBytes == copiedBytes

        return if (verifiedOk) {
            FileInstallOutcome(
                fileName = item.destinationFileName,
                sourceRelativePath = file.relativePath,
                destinationPath = item.destinationDisplayPath,
                status = FileInstallResultStatus.INSTALLED,
                bytesWritten = copiedBytes,
                sourceSha256 = expectedSha,
                verifiedSha256 = verifiedSha,
                detailMessage = "Installed & SHA-256 verified ($copiedBytes bytes)."
            )
        } else {
            FileInstallOutcome(
                fileName = item.destinationFileName,
                sourceRelativePath = file.relativePath,
                destinationPath = item.destinationDisplayPath,
                status = FileInstallResultStatus.FAILED,
                bytesWritten = copiedBytes,
                sourceSha256 = expectedSha,
                verifiedSha256 = verifiedSha,
                detailMessage = "Post-write integrity check mismatch (written=$copiedBytes, verified=$verifiedBytes)."
            )
        }
    }

    private suspend fun installIntoGta3ImgArchive(
        imgItems: List<ModInstallPreviewItem>,
        workspaceUri: Uri
    ): List<FileInstallOutcome> {
        val gta3Node = safDocumentHelper.findNodeAtRelativePath(workspaceUri, "models/gta3.img")
            ?: safDocumentHelper.findNodeAtRelativePath(workspaceUri, "texdb/gta3.img")
            ?: safDocumentHelper.findNodeAtRelativePath(workspaceUri, "gta3.img")

        if (gta3Node == null) {
            return imgItems.map { item ->
                FileInstallOutcome(
                    fileName = item.destinationFileName,
                    sourceRelativePath = item.file.relativePath,
                    destinationPath = item.destinationDisplayPath,
                    status = FileInstallResultStatus.FAILED,
                    bytesWritten = 0L,
                    sourceSha256 = item.file.sha256Hex,
                    verifiedSha256 = null,
                    detailMessage = "gta3.img archive not found in workspace (models/ or texdb/). Select ModLoader or manual folder instead."
                )
            }
        }

        val inspectRes = imgReader.inspectArchive(gta3Node.uri, displayName = gta3Node.name)
        if (inspectRes !is OperationState.Success) {
            val msg = (inspectRes as? OperationState.Error)?.message ?: "Cannot inspect gta3.img."
            return imgItems.map { item ->
                FileInstallOutcome(
                    fileName = item.destinationFileName,
                    sourceRelativePath = item.file.relativePath,
                    destinationPath = item.destinationDisplayPath,
                    status = FileInstallResultStatus.FAILED,
                    bytesWritten = 0L,
                    sourceSha256 = item.file.sha256Hex,
                    verifiedSha256 = null,
                    detailMessage = msg
                )
            }
        }

        val edits = mutableListOf<PendingImgEdit>()
        for (item in imgItems) {
            val payloadBytes = readAllSourceBytes(item.file)
                ?: return imgItems.map {
                    FileInstallOutcome(
                        fileName = it.destinationFileName,
                        sourceRelativePath = it.file.relativePath,
                        destinationPath = it.destinationDisplayPath,
                        status = FileInstallResultStatus.FAILED,
                        bytesWritten = 0L,
                        sourceSha256 = it.file.sha256Hex,
                        verifiedSha256 = null,
                        detailMessage = "Failed reading source payload for ${item.destinationFileName}"
                    )
                }
            edits += PendingImgEdit.ReplaceOrAdd(
                entryName = item.destinationFileName.take(23),
                replacementUriString = null,
                inlineBytes = payloadBytes,
                knownByteSize = payloadBytes.size.toLong()
            )
        }

        // Build into temporary staged file first so gta3.img is only written after successful VER2 verification
        val stagedRebuild = File.createTempFile("sayto_img_rebuild_", ".img", context.cacheDir)
        return try {
            val rebuildRes = imgWriter.rebuildArchiveToUri(
                sourceImgUri = gta3Node.uri,
                sourceArchive = inspectRes.data,
                edits = edits,
                destinationUri = Uri.fromFile(stagedRebuild)
            )
            if (rebuildRes !is OperationState.Success) {
                val errMsg = (rebuildRes as? OperationState.Error)?.message ?: "IMG staged rebuild failed."
                return imgItems.map { item ->
                    FileInstallOutcome(
                        fileName = item.destinationFileName,
                        sourceRelativePath = item.file.relativePath,
                        destinationPath = item.destinationDisplayPath,
                        status = FileInstallResultStatus.FAILED,
                        bytesWritten = 0L,
                        sourceSha256 = item.file.sha256Hex,
                        verifiedSha256 = null,
                        detailMessage = errMsg
                    )
                }
            }

            val rebuiltSha = ModResourceInspector.sha256File(stagedRebuild)
            val rebuiltSize = stagedRebuild.length()
            val outStream = context.contentResolver.openOutputStream(gta3Node.uri, "wt")
                ?: context.contentResolver.openOutputStream(gta3Node.uri, "w")
                ?: throw IllegalStateException("SAF denied write access to gta3.img.")

            FileInputStream(stagedRebuild).use { src ->
                outStream.use { dst ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val r = src.read(buf)
                        if (r <= 0) break
                        dst.write(buf, 0, r)
                    }
                    dst.flush()
                }
            }

            val (writtenSize, writtenSha) = verifyWrittenUri(gta3Node.uri)
            val verifiedOk = writtenSha != null && writtenSha == rebuiltSha && writtenSize == rebuiltSize
            imgItems.map { item ->
                FileInstallOutcome(
                    fileName = item.destinationFileName,
                    sourceRelativePath = item.file.relativePath,
                    destinationPath = item.destinationDisplayPath,
                    status = if (verifiedOk) FileInstallResultStatus.INSTALLED else FileInstallResultStatus.FAILED,
                    bytesWritten = item.file.sizeBytes,
                    sourceSha256 = item.file.sha256Hex,
                    verifiedSha256 = writtenSha,
                    detailMessage = if (verifiedOk) {
                        "Injected into gta3.img VER2 & SHA-256 verified."
                    } else {
                        "gta3.img write verification failed."
                    }
                )
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (e: Exception) {
            imgItems.map { item ->
                FileInstallOutcome(
                    fileName = item.destinationFileName,
                    sourceRelativePath = item.file.relativePath,
                    destinationPath = item.destinationDisplayPath,
                    status = FileInstallResultStatus.FAILED,
                    bytesWritten = 0L,
                    sourceSha256 = item.file.sha256Hex,
                    verifiedSha256 = null,
                    detailMessage = e.message ?: "IMG installation failed."
                )
            }
        } finally {
            runCatching { stagedRebuild.delete() }
        }
    }

    private fun resolveTargetRootAndSegments(
        item: ModInstallPreviewItem,
        workspaceUri: Uri?,
        manualDestinationUri: Uri?
    ): Pair<Uri, List<String>>? {
        val rawSegments = item.destinationRelativeDir
            .split('/')
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "." }

        return if (item.destinationRoute == ModTargetRoute.CUSTOM_SAF_DIR && manualDestinationUri != null) {
            manualDestinationUri to rawSegments
        } else if (workspaceUri != null) {
            val baseNode = safDocumentHelper.resolveBaseGameNode(workspaceUri)
            val baseUri = baseNode?.uri ?: workspaceUri
            baseUri to rawSegments
        } else if (manualDestinationUri != null) {
            manualDestinationUri to rawSegments
        } else {
            null
        }
    }

    private fun openSourceInputStream(file: ImportedModFile): InputStream? {
        val local = file.localStagedPath?.let { File(it) }
        if (local != null && local.exists() && local.isFile) {
            return FileInputStream(local)
        }
        return runCatching {
            context.contentResolver.openInputStream(Uri.parse(file.sourceUriString))
        }.getOrNull()
    }

    private fun readAllSourceBytes(file: ImportedModFile): ByteArray? {
        return try {
            openSourceInputStream(file)?.use { it.readBytes() }
        } catch (_: Exception) {
            null
        }
    }

    private fun verifyWrittenUri(uri: Uri): Pair<Long, String?> {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    digest.update(buf, 0, read)
                    total += read
                }
            } ?: return 0L to null
            total to digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            0L to null
        }
    }

    private fun summarizeExecution(
        installId: String,
        report: ModAnalysisReport,
        method: ModInstallMethod,
        startedAt: Long,
        outcomes: List<FileInstallOutcome>,
        forcedStatus: ModInstallOverallStatus?,
        stagingCleaned: Boolean
    ): ModInstallExecutionResult {
        val installed = outcomes.count { it.status == FileInstallResultStatus.INSTALLED }
        val skipped = outcomes.count { it.status == FileInstallResultStatus.SKIPPED }
        val failed = outcomes.count { it.status == FileInstallResultStatus.FAILED }
        val cancelled = outcomes.count { it.status == FileInstallResultStatus.CANCELLED }

        val overall = forcedStatus ?: when {
            failed == 0 && cancelled == 0 && installed > 0 -> ModInstallOverallStatus.SUCCESS
            installed > 0 && (failed > 0 || cancelled > 0) -> ModInstallOverallStatus.PARTIAL
            cancelled > 0 && installed == 0 -> ModInstallOverallStatus.CANCELLED
            else -> ModInstallOverallStatus.FAILED
        }

        val firstDestination = outcomes.firstOrNull { it.status == FileInstallResultStatus.INSTALLED }?.destinationPath
            ?: outcomes.firstOrNull()?.destinationPath
            ?: "—"

        val failureText = outcomes
            .filter { it.status == FileInstallResultStatus.FAILED }
            .joinToString("\n") { "${it.fileName}: ${it.detailMessage}" }
            .takeIf { it.isNotBlank() }

        return ModInstallExecutionResult(
            installId = installId,
            modName = report.batch.modName,
            category = report.category,
            method = method,
            destinationSummary = firstDestination,
            overallStatus = overall,
            startedAtMillis = startedAt,
            completedAtMillis = System.currentTimeMillis(),
            installedCount = installed,
            skippedCount = skipped,
            failedCount = failed,
            cancelledCount = cancelled,
            fileOutcomes = outcomes,
            failureSummary = failureText,
            stagingCleaned = stagingCleaned
        )
    }
}
