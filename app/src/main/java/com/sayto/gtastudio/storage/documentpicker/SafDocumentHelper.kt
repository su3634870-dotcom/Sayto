package com.sayto.gtastudio.storage.documentpicker

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.sayto.gtastudio.core.constants.AppConstants
import com.sayto.gtastudio.core.utilities.FormatUtils
import com.sayto.gtastudio.domain.models.SelectedFileMetadata
import com.sayto.gtastudio.domain.models.TextureItem
import com.sayto.gtastudio.domain.models.WorkspaceFileEntry

data class SafNode(
    val documentId: String,
    val uri: Uri,
    val name: String,
    val mimeType: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val flags: Int
)

class SafDocumentHelper(
    private val context: Context
) {
    fun getTreeRootNode(treeUri: Uri): SafNode? {
        return try {
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
            querySingleNode(rootDocUri, rootDocId)
        } catch (_: Exception) {
            null
        }
    }

    fun listChildren(treeOrDirUri: Uri): List<SafNode> {
        val parentDocId = try {
            if (DocumentsContract.isDocumentUri(context, treeOrDirUri) ||
                treeOrDirUri.pathSegments.contains("document")
            ) {
                DocumentsContract.getDocumentId(treeOrDirUri)
            } else {
                DocumentsContract.getTreeDocumentId(treeOrDirUri)
            }
        } catch (_: Exception) {
            return emptyList()
        }

        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeOrDirUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_FLAGS
        )

        val results = mutableListOf<SafNode>()
        try {
            querySafUri(childrenUri, projection)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val flagsCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)

                while (cursor.moveToNext()) {
                    val docId = if (idCol >= 0) cursor.getString(idCol) ?: continue else continue
                    val name = if (nameCol >= 0) cursor.getString(nameCol) ?: docId else docId
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "" else ""
                    val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                    val modified = if (modCol >= 0 && !cursor.isNull(modCol)) cursor.getLong(modCol) else 0L
                    val flags = if (flagsCol >= 0 && !cursor.isNull(flagsCol)) cursor.getInt(flagsCol) else 0
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeOrDirUri, docId)
                    results += SafNode(
                        documentId = docId,
                        uri = docUri,
                        name = name,
                        mimeType = mime,
                        isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                        sizeBytes = size,
                        lastModifiedMillis = modified,
                        flags = flags
                    )
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        } catch (_: Exception) {
            return emptyList()
        }

        return results.sortedWith(compareBy<SafNode> { !it.isDirectory }.thenBy { it.name.lowercase() })
    }

    fun SafNode.toWorkspaceFileEntry(): WorkspaceFileEntry {
        val ext = if (isDirectory) "" else FormatUtils.extractExtension(name)
        val canWrite = (flags and DocumentsContract.Document.FLAG_SUPPORTS_WRITE) != 0 ||
            (flags and DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE) != 0
        return WorkspaceFileEntry(
            name = name,
            uriString = uri.toString(),
            mimeType = mimeType,
            isDirectory = isDirectory,
            sizeBytes = sizeBytes,
            lastModifiedMillis = lastModifiedMillis,
            extension = ext,
            canRead = true,
            canWrite = canWrite
        )
    }

    fun probeWriteAccessSafely(treeUri: Uri): Boolean {
        val rootNode = getTreeRootNode(treeUri) ?: return false
        val rootSupportsCreate = (rootNode.flags and DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE) != 0
        if (!rootSupportsCreate) {
            // Still try creating a clearly isolated temporary file only if tree grant includes write;
            // if provider refuses, catch cleanly and return false.
        }
        val probeName = ".sayto_diag_write_probe_${System.currentTimeMillis()}.tmp"
        var createdUri: Uri? = null
        return try {
            createdUri = DocumentsContract.createDocument(
                context.contentResolver,
                rootNode.uri,
                "application/octet-stream",
                probeName
            )
            createdUri != null
        } catch (_: Exception) {
            false
        } finally {
            if (createdUri != null) {
                try {
                    DocumentsContract.deleteDocument(context.contentResolver, createdUri)
                } catch (_: Exception) {
                    // Best-effort cleanup of diagnostic temp probe.
                }
            }
        }
    }

    fun querySingleFileMetadata(fileUri: Uri): SelectedFileMetadata? {
        return try {
            var displayName = fileUri.lastPathSegment?.substringAfterLast('/') ?: "unknown"
            var sizeBytes = 0L
            var lastModified = 0L
            val mimeType = context.contentResolver.getType(fileUri) ?: "application/octet-stream"

            querySafUri(
                fileUri,
                arrayOf(
                    OpenableColumns.DISPLAY_NAME,
                    OpenableColumns.SIZE,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED
                )
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                    if (modIdx >= 0 && !cursor.isNull(modIdx)) {
                        lastModified = cursor.getLong(modIdx)
                    }
                }
            }

            SelectedFileMetadata(
                fileName = displayName,
                uriString = fileUri.toString(),
                extension = FormatUtils.extractExtension(displayName),
                sizeBytes = sizeBytes,
                mimeType = mimeType,
                lastModifiedMillis = lastModified
            )
        } catch (_: Exception) {
            null
        }
    }

    fun readImageTextureItem(fileUri: Uri): TextureItem? {
        val meta = querySingleFileMetadata(fileUri) ?: return null
        val isNative = meta.extension in AppConstants.SUPPORTED_IMAGE_EXTENSIONS
        val isTxd = meta.extension == "txd"
        var width: Int? = null
        var height: Int? = null

        if (isNative) {
            try {
                context.contentResolver.openInputStream(fileUri)?.use { stream ->
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeStream(stream, null, options)
                    if (options.outWidth > 0 && options.outHeight > 0) {
                        width = options.outWidth
                        height = options.outHeight
                    }
                }
            } catch (_: Exception) {
                width = null
                height = null
            }
        }

        return TextureItem(
            id = fileUri.toString(),
            name = meta.fileName,
            uriString = meta.uriString,
            extension = meta.extension,
            sizeBytes = meta.sizeBytes,
            widthPx = width,
            heightPx = height,
            isNativeBitmapSupported = isNative,
            isTxdArchive = isTxd
        )
    }

    fun readFileHeaderHex(fileUri: Uri, byteCount: Int): String? {
        return try {
            val buffer = ByteArray(byteCount.coerceIn(1, 64))
            val read = context.contentResolver.openInputStream(fileUri)?.use { input ->
                input.read(buffer)
            } ?: -1
            if (read <= 0) return ""
            buffer.take(read).joinToString(" ") { b -> "%02X".format(b) }
        } catch (_: Exception) {
            null
        }
    }

    fun readTextPreviewBounded(fileUri: Uri, maxBytes: Int = 24 * 1024): Pair<String, Boolean>? {
        return try {
            context.contentResolver.openInputStream(fileUri)?.use { input ->
                val buffer = ByteArray(maxBytes + 1)
                var totalRead = 0
                while (totalRead < buffer.size) {
                    val count = input.read(buffer, totalRead, buffer.size - totalRead)
                    if (count <= 0) break
                    totalRead += count
                }
                val truncated = totalRead > maxBytes
                val actualLen = minOf(totalRead, maxBytes)
                val text = String(buffer, 0, actualLen, Charsets.UTF_8)
                text to truncated
            }
        } catch (_: Exception) {
            null
        }
    }

    fun searchTreeBounded(
        startUri: Uri,
        startFolderName: String,
        query: String,
        includeSubdirectories: Boolean,
        maxVisitedDirs: Int = 120,
        maxResults: Int = 250
    ): List<Triple<SafNode, String, Pair<String, String>>> {
        val normalizedQuery = query.trim().lowercase()
        val results = mutableListOf<Triple<SafNode, String, Pair<String, String>>>()
        val queue = ArrayDeque<Triple<Uri, String, String>>()
        queue.add(Triple(startUri, startFolderName, startFolderName))
        var visitedDirs = 0

        while (queue.isNotEmpty() && visitedDirs < maxVisitedDirs && results.size < maxResults) {
            val (dirUri, dirName, relativeDirPath) = queue.removeFirst()
            visitedDirs++
            val children = listChildren(dirUri)
            for (child in children) {
                val childPath = "$relativeDirPath/${child.name}"
                if (normalizedQuery.isEmpty() || child.name.lowercase().contains(normalizedQuery)) {
                    results += Triple(child, childPath, dirUri.toString() to dirName)
                    if (results.size >= maxResults) break
                }
                if (includeSubdirectories && child.isDirectory && visitedDirs + queue.size < maxVisitedDirs) {
                    queue.add(Triple(child.uri, child.name, childPath))
                }
            }
        }
        return results
    }

    private fun querySingleNode(docUri: Uri, docId: String): SafNode? {
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_FLAGS
        )
        return try {
            querySafUri(docUri, projection)?.use { cursor ->
                if (!cursor.moveToFirst()) return null
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val flagsCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)

                val name = if (nameCol >= 0) cursor.getString(nameCol) ?: docId else docId
                val mime = if (mimeCol >= 0) cursor.getString(mimeCol) ?: DocumentsContract.Document.MIME_TYPE_DIR else DocumentsContract.Document.MIME_TYPE_DIR
                val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                val modified = if (modCol >= 0 && !cursor.isNull(modCol)) cursor.getLong(modCol) else 0L
                val flags = if (flagsCol >= 0 && !cursor.isNull(flagsCol)) cursor.getInt(flagsCol) else 0

                SafNode(
                    documentId = docId,
                    uri = docUri,
                    name = name,
                    mimeType = mime,
                    isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                    sizeBytes = size,
                    lastModifiedMillis = modified,
                    flags = flags
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    fun findChildByName(parentTreeOrDirUri: Uri, name: String): SafNode? {
        return listChildren(parentTreeOrDirUri).firstOrNull {
            it.name.equals(name, ignoreCase = true)
        }
    }

    fun resolveBaseGameNode(treeUri: Uri): SafNode? {
        val root = getTreeRootNode(treeUri) ?: return null
        val filesChild = findChildByName(root.uri, "files")?.takeIf { it.isDirectory }
        return filesChild ?: root
    }

    fun findNodeAtRelativePath(rootTreeUri: Uri, relativePath: String): SafNode? {
        val cleanSegments = relativePath.split('/')
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "." }
        if (cleanSegments.isEmpty()) return getTreeRootNode(rootTreeUri)

        // Try direct under root first, then under files/ if present
        traversePath(getTreeRootNode(rootTreeUri)?.uri ?: rootTreeUri, cleanSegments)?.let { return it }
        val filesDir = findChildByName(rootTreeUri, "files")?.takeIf { it.isDirectory }
        if (filesDir != null && !cleanSegments.first().equals("files", ignoreCase = true)) {
            traversePath(filesDir.uri, cleanSegments)?.let { return it }
        }
        return null
    }

    private fun traversePath(startUri: Uri, segments: List<String>): SafNode? {
        var currentUri = startUri
        var lastNode: SafNode? = null
        for (segment in segments) {
            val child = findChildByName(currentUri, segment) ?: return null
            lastNode = child
            currentUri = child.uri
        }
        return lastNode
    }

    fun findOrCreateDirectory(parentDirUri: Uri, dirName: String): Result<SafNode> {
        val cleanName = dirName.trim().replace('/', '_').replace('\\', '_')
        if (cleanName.isBlank() || cleanName == "." || cleanName == "..") {
            return Result.failure(IllegalArgumentException("Invalid directory name: '$dirName'"))
        }
        findChildByName(parentDirUri, cleanName)?.let { existing ->
            return if (existing.isDirectory) {
                Result.success(existing)
            } else {
                Result.failure(IllegalStateException("A file named '$cleanName' blocks directory creation."))
            }
        }
        return try {
            val createdUri = DocumentsContract.createDocument(
                context.contentResolver,
                parentDirUri,
                DocumentsContract.Document.MIME_TYPE_DIR,
                cleanName
            ) ?: return Result.failure(IllegalStateException("SAF provider refused to create folder '$cleanName'."))
            val docId = DocumentsContract.getDocumentId(createdUri)
            val node = querySingleNode(createdUri, docId)
                ?: SafNode(
                    documentId = docId,
                    uri = createdUri,
                    name = cleanName,
                    mimeType = DocumentsContract.Document.MIME_TYPE_DIR,
                    isDirectory = true,
                    sizeBytes = 0L,
                    lastModifiedMillis = System.currentTimeMillis(),
                    flags = 0
                )
            Result.success(node)
        } catch (sec: SecurityException) {
            Result.failure(sec)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun resolveOrCreateDirectoryPath(baseDirUri: Uri, relativeSegments: List<String>): Result<SafNode> {
        var currentNode = querySingleNodeFromUri(baseDirUri)
            ?: return Result.failure(IllegalStateException("Destination root directory is not accessible via SAF."))
        for (seg in relativeSegments) {
            val trimmed = seg.trim()
            if (trimmed.isEmpty() || trimmed == ".") continue
            if (trimmed == "..") {
                return Result.failure(SecurityException("Path traversal segment '..' rejected."))
            }
            val nextRes = findOrCreateDirectory(currentNode.uri, trimmed)
            currentNode = nextRes.getOrElse { return Result.failure(it) }
        }
        return Result.success(currentNode)
    }

    fun createOrOpenTargetFile(
        parentDirUri: Uri,
        fileName: String,
        mimeType: String = "application/octet-stream",
        overwriteExisting: Boolean
    ): Result<SafNode> {
        val cleanName = fileName.trim()
        if (cleanName.isBlank() || cleanName.contains('/') || cleanName.contains('\\')) {
            return Result.failure(IllegalArgumentException("Invalid target filename: '$fileName'"))
        }
        val existing = findChildByName(parentDirUri, cleanName)
        if (existing != null) {
            if (existing.isDirectory) {
                return Result.failure(IllegalStateException("A directory named '$cleanName' already exists at target."))
            }
            if (!overwriteExisting) {
                return Result.failure(IllegalStateException("File '$cleanName' already exists and overwrite was not confirmed."))
            }
            return Result.success(existing)
        }
        return try {
            val createdUri = DocumentsContract.createDocument(
                context.contentResolver,
                parentDirUri,
                mimeType,
                cleanName
            ) ?: return Result.failure(IllegalStateException("SAF provider refused to create '$cleanName'."))
            val docId = DocumentsContract.getDocumentId(createdUri)
            val node = querySingleNode(createdUri, docId)
                ?: SafNode(
                    documentId = docId,
                    uri = createdUri,
                    name = cleanName,
                    mimeType = mimeType,
                    isDirectory = false,
                    sizeBytes = 0L,
                    lastModifiedMillis = System.currentTimeMillis(),
                    flags = 0
                )
            Result.success(node)
        } catch (sec: SecurityException) {
            Result.failure(sec)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun querySingleNodeFromUri(uri: Uri): SafNode? {
        return try {
            val docId = if (DocumentsContract.isDocumentUri(context, uri) ||
                uri.pathSegments.contains("document")
            ) {
                DocumentsContract.getDocumentId(uri)
            } else {
                val treeDocId = DocumentsContract.getTreeDocumentId(uri)
                val docUri = DocumentsContract.buildDocumentUriUsingTree(uri, treeDocId)
                return querySingleNode(docUri, treeDocId)
            }
            querySingleNode(uri, docId)
        } catch (_: Exception) {
            null
        }
    }

    private fun querySafUri(uri: Uri, projection: Array<String>): android.database.Cursor? {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            context.contentResolver.query(uri, projection, android.os.Bundle(), null)
        } else {
            context.contentResolver.query(uri, projection, null, null, null)
        }
    }
}
