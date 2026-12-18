package com.sayto.gtastudio.engine.img

import android.content.Context
import android.net.Uri
import com.sayto.gtastudio.domain.interfaces.ImgArchiveReader
import com.sayto.gtastudio.domain.models.ArchiveInspectionInfo
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.SelectedFileMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

class RealImgArchiveReader(private val context: Context) : ImgArchiveReader {

    override suspend fun inspectHeader(imgUri: Uri): OperationState<ArchiveInspectionInfo> {
        return when (val archiveRes = inspectArchive(imgUri, null, imgUri.lastPathSegment ?: "archive.img")) {
            is OperationState.Success -> {
                val archive = archiveRes.data
                val hex = if (archive.version == ImgVersion.VER2) "56 45 52 32" else "IMG"
                OperationState.Success(
                    ArchiveInspectionInfo(
                        file = SelectedFileMetadata(
                            fileName = archive.fileName,
                            uriString = imgUri.toString(),
                            extension = "img",
                            sizeBytes = archive.fileSizeBytes,
                            mimeType = "application/octet-stream",
                            lastModifiedMillis = 0L
                        ),
                        headerSignatureHex = hex,
                        isImgHeaderCandidate = true
                    )
                )
            }
            is OperationState.Error -> OperationState.Error(archiveRes.message, archiveRes.cause)
            is OperationState.Unsupported -> OperationState.Unsupported(archiveRes.formatOrReason)
            else -> OperationState.Error("Failed to inspect IMG archive.")
        }
    }

    override suspend fun listEntries(imgUri: Uri): OperationState<List<String>> {
        return when (val archiveRes = inspectArchive(imgUri, null, imgUri.lastPathSegment ?: "archive.img")) {
            is OperationState.Success -> OperationState.Success(archiveRes.data.entries.map { it.name })
            is OperationState.Error -> OperationState.Error(archiveRes.message, archiveRes.cause)
            is OperationState.Unsupported -> OperationState.Unsupported(archiveRes.formatOrReason)
            else -> OperationState.Error("Failed to list IMG entries.")
        }
    }

    suspend fun inspectArchive(
        imgUri: Uri,
        dirUri: Uri? = null,
        displayName: String = "archive.img"
    ): OperationState<ImgArchive> = withContext(Dispatchers.IO) {
        try {
            val fileObj = if (imgUri.scheme == "file") File(imgUri.path ?: "") else null
            if (fileObj != null && fileObj.exists()) {
                FileInputStream(fileObj).channel.use { ch ->
                    val dirBytes = dirUri?.let { readDirBytes(it) }
                    return@withContext parseFromChannel(ch, fileObj.length(), displayName, imgUri.toString(), dirBytes)
                }
            }

            context.contentResolver.openFileDescriptor(imgUri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).channel.use { ch ->
                    val totalSize = ch.size().coerceAtLeast(pfd.statSize)
                    val dirBytes = dirUri?.let { readDirBytes(it) }
                    return@withContext parseFromChannel(ch, totalSize, displayName, imgUri.toString(), dirBytes)
                }
            } ?: OperationState.Error("Unable to open IMG file descriptor.")
        } catch (e: Exception) {
            OperationState.Error(e.message ?: "Failed to read IMG archive.", e)
        }
    }

    fun parseFromChannel(
        channel: FileChannel,
        totalSizeBytes: Long,
        fileName: String,
        uriString: String,
        optionalVer1DirBytes: ByteArray? = null
    ): OperationState<ImgArchive> {
        if (totalSizeBytes < ImgConstants.VER2_HEADER_BYTES && optionalVer1DirBytes == null) {
            return OperationState.Error("IMG file is too small (${totalSizeBytes} bytes).")
        }

        channel.position(0L)
        val headerBuf = ByteBuffer.allocate(ImgConstants.VER2_HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        val readHeader = readFully(channel, headerBuf)
        if (readHeader < ImgConstants.VER2_HEADER_BYTES && optionalVer1DirBytes == null) {
            return OperationState.Error("Truncated IMG header.")
        }
        headerBuf.flip()
        val headerArr = ByteArray(ImgConstants.VER2_HEADER_BYTES)
        headerBuf.get(headerArr)

        val isVer2 = headerArr[0] == ImgConstants.VER2_MAGIC[0] &&
            headerArr[1] == ImgConstants.VER2_MAGIC[1] &&
            headerArr[2] == ImgConstants.VER2_MAGIC[2] &&
            headerArr[3] == ImgConstants.VER2_MAGIC[3]

        if (isVer2) {
            val count = ByteBuffer.wrap(headerArr, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (count < 0 || count > ImgConstants.MAX_ENTRY_COUNT) {
                return OperationState.Error("Invalid VER2 entry count: $count.")
            }
            val dirBytesNeeded = count.toLong() * ImgConstants.ENTRY_SIZE_BYTES
            val dataStartOffset = ImgConstants.VER2_HEADER_BYTES.toLong() + dirBytesNeeded
            if (dataStartOffset > totalSizeBytes) {
                return OperationState.Error(
                    "Corrupted VER2 directory: requires $dataStartOffset bytes, file has $totalSizeBytes bytes."
                )
            }

            val dirBuf = ByteBuffer.allocate(dirBytesNeeded.toInt()).order(ByteOrder.LITTLE_ENDIAN)
            channel.position(ImgConstants.VER2_HEADER_BYTES.toLong())
            val dirRead = readFully(channel, dirBuf)
            if (dirRead < dirBytesNeeded) {
                return OperationState.Error("Truncated VER2 directory table.")
            }
            val entries = parseDirectoryEntries(
                dirBytes = dirBuf.array(),
                totalFileSize = totalSizeBytes,
                minValidByteOffset = dataStartOffset
            )
            val invalidCount = entries.count { !it.isBoundsValid }
            val warnings = mutableListOf<String>()
            if (invalidCount > 0) {
                warnings += "$invalidCount entries have out-of-bounds sector offsets."
            }
            return OperationState.Success(
                ImgArchive(
                    fileName = fileName,
                    uriString = uriString,
                    fileSizeBytes = totalSizeBytes,
                    version = ImgVersion.VER2,
                    entryCount = entries.size,
                    entries = entries,
                    invalidEntryCount = invalidCount,
                    warnings = warnings
                )
            )
        }

        if (optionalVer1DirBytes != null) {
            if (optionalVer1DirBytes.size % ImgConstants.ENTRY_SIZE_BYTES != 0) {
                return OperationState.Error("Invalid VER1 .dir table length (${optionalVer1DirBytes.size} bytes).")
            }
            val entries = parseDirectoryEntries(
                dirBytes = optionalVer1DirBytes,
                totalFileSize = totalSizeBytes,
                minValidByteOffset = 0L
            )
            val invalidCount = entries.count { !it.isBoundsValid }
            val warnings = if (invalidCount > 0) {
                listOf("$invalidCount VER1 entries extend past EOF.")
            } else {
                emptyList()
            }
            return OperationState.Success(
                ImgArchive(
                    fileName = fileName,
                    uriString = uriString,
                    fileSizeBytes = totalSizeBytes,
                    version = ImgVersion.VER1,
                    entryCount = entries.size,
                    entries = entries,
                    invalidEntryCount = invalidCount,
                    warnings = warnings
                )
            )
        }

        return OperationState.Unsupported(
            "No VER2 header detected. IMG v1 archives require a paired .dir directory file."
        )
    }

    suspend fun extractEntryToStream(
        imgUri: Uri,
        entry: ImgEntry,
        outputStream: OutputStream
    ): OperationState<Long> = withContext(Dispatchers.IO) {
        if (!entry.isBoundsValid) {
            return@withContext OperationState.Error(
                "Entry '${entry.name}' has invalid sector bounds (offset=${entry.byteOffset}, size=${entry.byteSize})."
            )
        }
        try {
            val fileObj = if (imgUri.scheme == "file") File(imgUri.path ?: "") else null
            if (fileObj != null && fileObj.exists()) {
                FileInputStream(fileObj).channel.use { ch ->
                    val written = streamEntryRange(ch, entry.byteOffset, entry.byteSize, outputStream)
                    return@withContext OperationState.Success(written)
                }
            }

            context.contentResolver.openFileDescriptor(imgUri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).channel.use { ch ->
                    val written = streamEntryRange(ch, entry.byteOffset, entry.byteSize, outputStream)
                    return@withContext OperationState.Success(written)
                }
            } ?: OperationState.Error("Cannot open IMG file descriptor for extraction.")
        } catch (e: Exception) {
            OperationState.Error(e.message ?: "Failed to extract entry '${entry.name}'.", e)
        }
    }

    fun streamEntryRange(
        channel: FileChannel,
        byteOffset: Long,
        byteSize: Long,
        outputStream: OutputStream
    ): Long {
        if (byteOffset < 0L || byteSize < 0L || byteOffset + byteSize > channel.size()) {
            throw IllegalArgumentException("Entry range out of bounds: $byteOffset + $byteSize > ${channel.size()}")
        }
        val buf = ByteBuffer.allocate(64 * 1024)
        var remaining = byteSize
        var pos = byteOffset
        var totalWritten = 0L
        while (remaining > 0L) {
            buf.clear()
            val toRead = remaining.coerceAtMost(buf.capacity().toLong()).toInt()
            buf.limit(toRead)
            val read = channel.read(buf, pos)
            if (read <= 0) break
            outputStream.write(buf.array(), 0, read)
            pos += read
            remaining -= read
            totalWritten += read
        }
        outputStream.flush()
        return totalWritten
    }

    fun parseDirectoryEntries(
        dirBytes: ByteArray,
        totalFileSize: Long,
        minValidByteOffset: Long
    ): List<ImgEntry> {
        val count = dirBytes.size / ImgConstants.ENTRY_SIZE_BYTES
        val bb = ByteBuffer.wrap(dirBytes).order(ByteOrder.LITTLE_ENDIAN)
        val result = ArrayList<ImgEntry>(count)

        for (i in 0 until count) {
            val base = i * ImgConstants.ENTRY_SIZE_BYTES
            val offsetSectors = bb.getInt(base).toLong() and 0xFFFFFFFFL
            val streamingSectors = bb.getShort(base + 4).toInt() and 0xFFFF
            val archiveSectors = bb.getShort(base + 6).toInt() and 0xFFFF

            val nameLen = (0 until 24).firstOrNull { dirBytes[base + 8 + it] == 0.toByte() } ?: 24
            val name = String(dirBytes, base + 8, nameLen, Charsets.US_ASCII).trim()
            val ext = name.substringAfterLast('.', "").lowercase()

            val effectiveSectors = if (streamingSectors > 0) streamingSectors else archiveSectors
            val byteOffset = offsetSectors * ImgConstants.SECTOR_SIZE
            val byteSize = effectiveSectors.toLong() * ImgConstants.SECTOR_SIZE

            val valid = name.isNotEmpty() &&
                byteOffset >= minValidByteOffset &&
                byteSize >= 0L &&
                byteOffset <= totalFileSize &&
                byteSize <= (totalFileSize - byteOffset)

            result += ImgEntry(
                index = i,
                name = name.ifBlank { "entry_$i" },
                extension = ext,
                offsetSectors = offsetSectors,
                sizeSectors = effectiveSectors,
                streamingSizeSectors = streamingSectors,
                archiveSizeSectors = archiveSectors,
                byteOffset = byteOffset,
                byteSize = byteSize,
                isBoundsValid = valid
            )
        }
        return result
    }

    private fun readDirBytes(dirUri: Uri): ByteArray? {
        return context.contentResolver.openInputStream(dirUri)?.use { it.readBytes() }
    }

    private fun readFully(channel: FileChannel, buffer: ByteBuffer): Int {
        var total = 0
        while (buffer.hasRemaining()) {
            val n = channel.read(buffer)
            if (n <= 0) break
            total += n
        }
        return total
    }
}
