package com.sayto.gtastudio.engine.mods

import android.content.Context
import android.net.Uri
import com.sayto.gtastudio.core.utilities.FormatUtils
import com.sayto.gtastudio.domain.models.ImportedModFile
import com.sayto.gtastudio.domain.models.ModImportBatch
import com.sayto.gtastudio.domain.models.ModSourceKind
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.storage.documentpicker.SafDocumentHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

data class ZipImportConfig(
    val maxEntries: Int = 500,
    val maxSingleEntryBytes: Long = 256L * 1024L * 1024L,
    val maxTotalUncompressedBytes: Long = 768L * 1024L * 1024L
)

class ZipModImporter(
    private val context: Context,
    private val resourceInspector: ModResourceInspector,
    private val safDocumentHelper: SafDocumentHelper,
    private val config: ZipImportConfig = ZipImportConfig()
) {

    fun stagingRootDir(): File = File(context.cacheDir, "mod_staging")

    fun cleanupStagingDir(stagingDirPath: String?): Boolean {
        if (stagingDirPath.isNullOrBlank()) return true
        return try {
            val target = File(stagingDirPath)
            val rootCanonical = stagingRootDir().canonicalFile
            val targetCanonical = target.canonicalFile
            if (!targetCanonical.path.startsWith(rootCanonical.path)) {
                return false
            }
            targetCanonical.deleteRecursively()
        } catch (_: Exception) {
            false
        }
    }

    fun cleanupAllStagingDirs(): Int {
        val root = stagingRootDir()
        if (!root.exists()) return 0
        var cleaned = 0
        root.listFiles()?.forEach { child ->
            if (child.deleteRecursively()) cleaned++
        }
        return cleaned
    }

    suspend fun importZipUri(
        zipUri: Uri,
        onProgress: (processedBytes: Long, entryName: String) -> Unit = { _, _ -> }
    ): OperationState<ModImportBatch> = withContext(Dispatchers.IO) {
        val meta = safDocumentHelper.querySingleFileMetadata(zipUri)
        val zipDisplayName = meta?.fileName ?: zipUri.lastPathSegment?.substringAfterLast('/') ?: "mod.zip"
        val stream = try {
            context.contentResolver.openInputStream(zipUri)
                ?: return@withContext OperationState.Error("Unable to open selected ZIP archive.")
        } catch (sec: SecurityException) {
            return@withContext OperationState.PermissionRequired(sec.message ?: "ZIP read permission denied.")
        } catch (e: Exception) {
            return@withContext OperationState.Error(e.message ?: "Unable to read ZIP archive.", e)
        }
        stream.use { input ->
            importZipStream(
                inputStream = input,
                archiveDisplayName = zipDisplayName,
                sourceLabel = zipDisplayName,
                onProgress = onProgress
            )
        }
    }

    suspend fun importZipFile(
        zipFile: File,
        onProgress: (processedBytes: Long, entryName: String) -> Unit = { _, _ -> }
    ): OperationState<ModImportBatch> = withContext(Dispatchers.IO) {
        if (!zipFile.exists() || !zipFile.isFile) {
            return@withContext OperationState.Error("ZIP file does not exist.")
        }
        FileInputStream(zipFile).use { input ->
            importZipStream(
                inputStream = input,
                archiveDisplayName = zipFile.name,
                sourceLabel = zipFile.name,
                onProgress = onProgress
            )
        }
    }

    suspend fun importZipStream(
        inputStream: InputStream,
        archiveDisplayName: String,
        sourceLabel: String = archiveDisplayName,
        onProgress: (processedBytes: Long, entryName: String) -> Unit = { _, _ -> }
    ): OperationState<ModImportBatch> = withContext(Dispatchers.IO) {
        val batchId = UUID.randomUUID().toString()
        val stagingRoot = stagingRootDir().apply { mkdirs() }
        val sessionDir = File(stagingRoot, batchId).apply { mkdirs() }
        val sessionCanonical = sessionDir.canonicalFile

        val importedFiles = mutableListOf<ImportedModFile>()
        val rejectedEntries = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        var totalBytesExtracted = 0L
        var entryCount = 0

        try {
            ZipInputStream(BufferedInputStream(inputStream, 64 * 1024)).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                if (entry == null) {
                    cleanupStagingDir(sessionDir.absolutePath)
                    return@withContext OperationState.Error("Archive '$archiveDisplayName' is empty or not a valid ZIP stream.")
                }

                while (entry != null) {
                    currentCoroutineContext().ensureActive()
                    entryCount++
                    if (entryCount > config.maxEntries) {
                        cleanupStagingDir(sessionDir.absolutePath)
                        return@withContext OperationState.Error(
                            "Archive exceeds maximum entry limit (${config.maxEntries} entries)."
                        )
                    }

                    val rawEntryName = entry.name
                    val normalizedRelative = sanitizeZipEntryPath(rawEntryName)
                    if (normalizedRelative == null) {
                        rejectedEntries += rawEntryName
                        warnings += "Rejected unsafe path traversal entry: '$rawEntryName'"
                        zis.closeEntry()
                        entry = zis.nextEntry
                        continue
                    }

                    if (entry.isDirectory) {
                        val dirTarget = File(sessionCanonical, normalizedRelative)
                        if (!dirTarget.canonicalFile.path.startsWith(sessionCanonical.path + File.separator) &&
                            dirTarget.canonicalFile != sessionCanonical
                        ) {
                            rejectedEntries += rawEntryName
                        } else {
                            dirTarget.mkdirs()
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                        continue
                    }

                    val declaredSize = entry.size
                    if (declaredSize > config.maxSingleEntryBytes) {
                        cleanupStagingDir(sessionDir.absolutePath)
                        return@withContext OperationState.Error(
                            "ZIP entry '$normalizedRelative' exceeds per-file safety limit."
                        )
                    }

                    val outFile = File(sessionCanonical, normalizedRelative)
                    val outCanonical = outFile.canonicalFile
                    if (!outCanonical.path.startsWith(sessionCanonical.path + File.separator)) {
                        rejectedEntries += rawEntryName
                        warnings += "Blocked path escape outside staging: '$rawEntryName'"
                        zis.closeEntry()
                        entry = zis.nextEntry
                        continue
                    }

                    outCanonical.parentFile?.mkdirs()
                    var entryBytes = 0L
                    val buffer = ByteArray(64 * 1024)
                    FileOutputStream(outCanonical).use { fos ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = zis.read(buffer)
                            if (read <= 0) break
                            entryBytes += read
                            totalBytesExtracted += read
                            if (entryBytes > config.maxSingleEntryBytes ||
                                totalBytesExtracted > config.maxTotalUncompressedBytes
                            ) {
                                cleanupStagingDir(sessionDir.absolutePath)
                                return@withContext OperationState.Error(
                                    "Archive aborted: uncompressed payload exceeded safety threshold (possible ZIP bomb)."
                                )
                            }
                            fos.write(buffer, 0, read)
                        }
                        fos.flush()
                    }
                    onProgress(totalBytesExtracted, normalizedRelative)

                    val inspected = resourceInspector.inspectLocalFile(outCanonical, normalizedRelative)
                    importedFiles += ImportedModFile(
                        id = "${batchId}_$entryCount",
                        displayName = outCanonical.name,
                        relativePath = normalizedRelative,
                        sourceUriString = Uri.fromFile(outCanonical).toString(),
                        localStagedPath = outCanonical.absolutePath,
                        sizeBytes = outCanonical.length(),
                        extension = FormatUtils.extractExtension(outCanonical.name),
                        detectedType = inspected.detectedType,
                        signatureValid = inspected.signatureValid,
                        signatureNote = inspected.signatureNote,
                        sha256Hex = inspected.sha256Hex,
                        isUnsupported = inspected.isUnsupported,
                        unsupportedReason = inspected.unsupportedReason,
                        referencedTextures = inspected.referencedTextures,
                        containedTextureNames = inspected.containedTextureNames,
                        modelNameHint = inspected.modelNameHint,
                        suggestedRoute = inspected.suggestedRoute,
                        included = !inspected.isUnsupported
                    )

                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            if (importedFiles.isEmpty()) {
                cleanupStagingDir(sessionDir.absolutePath)
                return@withContext OperationState.Error(
                    if (rejectedEntries.isNotEmpty()) {
                        "All entries in '$archiveDisplayName' were rejected for security reasons."
                    } else {
                        "No readable files found inside '$archiveDisplayName'."
                    }
                )
            }

            val cleanModName = archiveDisplayName.substringBeforeLast('.').ifBlank { "ImportedMod" }
            OperationState.Success(
                ModImportBatch(
                    batchId = batchId,
                    modName = cleanModName,
                    sourceKind = ModSourceKind.ZIP_ARCHIVE,
                    sourceLabel = sourceLabel,
                    stagingDirPath = sessionCanonical.absolutePath,
                    files = importedFiles.sortedBy { it.relativePath.lowercase() },
                    rejectedZipEntries = rejectedEntries,
                    warnings = warnings,
                    totalBytes = totalBytesExtracted
                )
            )
        } catch (cancel: CancellationException) {
            cleanupStagingDir(sessionDir.absolutePath)
            throw cancel
        } catch (e: Exception) {
            cleanupStagingDir(sessionDir.absolutePath)
            OperationState.Error("Corrupted or unreadable ZIP archive '${archiveDisplayName}': ${e.message}", e)
        }
    }

    suspend fun importDocumentUris(
        uris: List<Uri>,
        modNameHint: String = "CustomMod"
    ): OperationState<ModImportBatch> = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) {
            return@withContext OperationState.Error("No files selected.")
        }
        val batchId = UUID.randomUUID().toString()
        val imported = mutableListOf<ImportedModFile>()

        for ((idx, uri) in uris.withIndex()) {
            currentCoroutineContext().ensureActive()
            val meta = safDocumentHelper.querySingleFileMetadata(uri)
            val fileName = meta?.fileName ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file_$idx"
            val ext = meta?.extension ?: FormatUtils.extractExtension(fileName)
            val size = meta?.sizeBytes ?: 0L
            val inspected = resourceInspector.inspectUriFile(uri, fileName, fileName, size)
            imported += ImportedModFile(
                id = "${batchId}_$idx",
                displayName = fileName,
                relativePath = fileName,
                sourceUriString = uri.toString(),
                localStagedPath = null,
                sizeBytes = size,
                extension = ext,
                detectedType = inspected.detectedType,
                signatureValid = inspected.signatureValid,
                signatureNote = inspected.signatureNote,
                sha256Hex = inspected.sha256Hex,
                isUnsupported = inspected.isUnsupported,
                unsupportedReason = inspected.unsupportedReason,
                referencedTextures = inspected.referencedTextures,
                containedTextureNames = inspected.containedTextureNames,
                modelNameHint = inspected.modelNameHint,
                suggestedRoute = inspected.suggestedRoute,
                included = !inspected.isUnsupported
            )
        }

        val resolvedModName = if (imported.size == 1) {
            imported.first().displayName.substringBeforeLast('.').ifBlank { modNameHint }
        } else {
            modNameHint
        }

        OperationState.Success(
            ModImportBatch(
                batchId = batchId,
                modName = resolvedModName,
                sourceKind = ModSourceKind.INDIVIDUAL_FILES,
                sourceLabel = "${imported.size} file(s)",
                stagingDirPath = null,
                files = imported,
                totalBytes = imported.sumOf { it.sizeBytes }
            )
        )
    }

    suspend fun importSafFolderTree(treeUri: Uri): OperationState<ModImportBatch> = withContext(Dispatchers.IO) {
        val rootNode = safDocumentHelper.getTreeRootNode(treeUri)
            ?: return@withContext OperationState.Error("Selected SAF folder is inaccessible.")
        val batchId = UUID.randomUUID().toString()
        val collected = mutableListOf<ImportedModFile>()
        val queue = ArrayDeque<Pair<Uri, String>>()
        queue.add(rootNode.uri to "")
        var visitedDirs = 0

        try {
            while (queue.isNotEmpty() && visitedDirs < 80 && collected.size < config.maxEntries) {
                currentCoroutineContext().ensureActive()
                val (dirUri, prefix) = queue.removeFirst()
                visitedDirs++
                val children = safDocumentHelper.listChildren(dirUri)
                for (child in children) {
                    val relPath = if (prefix.isEmpty()) child.name else "$prefix/${child.name}"
                    if (child.isDirectory) {
                        queue.add(child.uri to relPath)
                    } else {
                        val inspected = resourceInspector.inspectUriFile(child.uri, child.name, relPath, child.sizeBytes)
                        collected += ImportedModFile(
                            id = "${batchId}_${collected.size}",
                            displayName = child.name,
                            relativePath = relPath,
                            sourceUriString = child.uri.toString(),
                            localStagedPath = null,
                            sizeBytes = child.sizeBytes,
                            extension = FormatUtils.extractExtension(child.name),
                            detectedType = inspected.detectedType,
                            signatureValid = inspected.signatureValid,
                            signatureNote = inspected.signatureNote,
                            sha256Hex = inspected.sha256Hex,
                            isUnsupported = inspected.isUnsupported,
                            unsupportedReason = inspected.unsupportedReason,
                            referencedTextures = inspected.referencedTextures,
                            containedTextureNames = inspected.containedTextureNames,
                            modelNameHint = inspected.modelNameHint,
                            suggestedRoute = inspected.suggestedRoute,
                            included = !inspected.isUnsupported
                        )
                    }
                }
            }
        } catch (sec: SecurityException) {
            return@withContext OperationState.PermissionRequired(sec.message ?: "SAF read permission revoked.")
        }

        if (collected.isEmpty()) {
            return@withContext OperationState.Error("Selected folder '${rootNode.name}' contains no readable files.")
        }

        OperationState.Success(
            ModImportBatch(
                batchId = batchId,
                modName = rootNode.name,
                sourceKind = ModSourceKind.SAF_FOLDER,
                sourceLabel = rootNode.name,
                stagingDirPath = null,
                files = collected.sortedBy { it.relativePath.lowercase() },
                totalBytes = collected.sumOf { it.sizeBytes }
            )
        )
    }

    suspend fun importLocalDirectory(directory: File): OperationState<ModImportBatch> = withContext(Dispatchers.IO) {
        if (!directory.exists() || !directory.isDirectory) {
            return@withContext OperationState.Error("Directory does not exist.")
        }
        val batchId = UUID.randomUUID().toString()
        val files = mutableListOf<ImportedModFile>()
        val basePath = directory.canonicalFile
        directory.walkTopDown()
            .filter { it.isFile }
            .take(config.maxEntries)
            .forEach { f ->
                currentCoroutineContext().ensureActive()
                val rel = f.canonicalFile.relativeTo(basePath).invariantSeparatorsPath
                val inspected = resourceInspector.inspectLocalFile(f, rel)
                files += ImportedModFile(
                    id = "${batchId}_${files.size}",
                    displayName = f.name,
                    relativePath = rel,
                    sourceUriString = Uri.fromFile(f).toString(),
                    localStagedPath = f.absolutePath,
                    sizeBytes = f.length(),
                    extension = FormatUtils.extractExtension(f.name),
                    detectedType = inspected.detectedType,
                    signatureValid = inspected.signatureValid,
                    signatureNote = inspected.signatureNote,
                    sha256Hex = inspected.sha256Hex,
                    isUnsupported = inspected.isUnsupported,
                    unsupportedReason = inspected.unsupportedReason,
                    referencedTextures = inspected.referencedTextures,
                    containedTextureNames = inspected.containedTextureNames,
                    modelNameHint = inspected.modelNameHint,
                    suggestedRoute = inspected.suggestedRoute,
                    included = !inspected.isUnsupported
                )
            }

        if (files.isEmpty()) {
            return@withContext OperationState.Error("Directory '${directory.name}' contains no files.")
        }

        OperationState.Success(
            ModImportBatch(
                batchId = batchId,
                modName = directory.name,
                sourceKind = ModSourceKind.LOCAL_DIRECTORY,
                sourceLabel = directory.name,
                stagingDirPath = null,
                files = files.sortedBy { it.relativePath.lowercase() },
                totalBytes = files.sumOf { it.sizeBytes }
            )
        )
    }

    companion object {
        fun sanitizeZipEntryPath(rawName: String): String? {
            if (rawName.isBlank()) return null
            val unified = rawName.replace('\\', '/')
            if (unified.startsWith("/") || unified.contains('\u0000')) return null
            if (unified.length >= 2 && unified[1] == ':') return null
            val segments = unified.split('/')
                .filter { it.isNotEmpty() && it != "." }
            if (segments.isEmpty()) return null
            if (segments.any { it == ".." }) return null
            return segments.joinToString("/")
        }
    }
}
