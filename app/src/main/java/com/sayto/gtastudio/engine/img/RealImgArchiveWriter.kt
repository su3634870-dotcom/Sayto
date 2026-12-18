package com.sayto.gtastudio.engine.img

import android.content.Context
import android.net.Uri
import com.sayto.gtastudio.domain.interfaces.GameArchiveEngine
import com.sayto.gtastudio.domain.interfaces.ImgArchiveReader
import com.sayto.gtastudio.domain.interfaces.ImgArchiveWriter
import com.sayto.gtastudio.domain.models.OperationState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

private sealed interface RebuildPlanSource {
    data class Existing(val entry: ImgEntry) : RebuildPlanSource
    data class Replaced(val name: String, val edit: PendingImgEdit.ReplaceOrAdd, val byteSize: Long) : RebuildPlanSource
}

class RealImgArchiveWriter(
    private val context: Context,
    private val reader: RealImgArchiveReader = RealImgArchiveReader(context)
) : ImgArchiveWriter {

    override suspend fun extractEntry(
        imgUri: Uri,
        entryName: String,
        outputUri: Uri
    ): OperationState<Unit> = withContext(Dispatchers.IO) {
        val archiveRes = reader.inspectArchive(imgUri)
        if (archiveRes !is OperationState.Success) {
            return@withContext (archiveRes as? OperationState.Error)
                ?: OperationState.Error("Unable to inspect IMG archive.")
        }
        val entry = archiveRes.data.entries.firstOrNull {
            it.name.equals(entryName, ignoreCase = true)
        } ?: return@withContext OperationState.Error("Entry '$entryName' not found in archive.")

        try {
            val out = context.contentResolver.openOutputStream(outputUri, "w")
                ?: return@withContext OperationState.Error("Cannot open output destination.")
            out.use { stream ->
                when (val extRes = reader.extractEntryToStream(imgUri, entry, stream)) {
                    is OperationState.Success -> OperationState.Success(Unit)
                    is OperationState.Error -> extRes
                    else -> OperationState.Error("Extraction failed.")
                }
            }
        } catch (e: Exception) {
            OperationState.Error(e.message ?: "Failed to extract '$entryName'.", e)
        }
    }

    override suspend fun replaceEntry(
        imgUri: Uri,
        entryName: String,
        replacementUri: Uri
    ): OperationState<Unit> {
        return OperationState.Unsupported(
            "In-place archive overwriting is disabled for safety. Export rebuilt archive to a chosen destination URI."
        )
    }

    suspend fun rebuildArchiveToUri(
        sourceImgUri: Uri,
        sourceArchive: ImgArchive,
        edits: List<PendingImgEdit>,
        destinationUri: Uri
    ): OperationState<ImgRebuildResult> = withContext(Dispatchers.IO) {
        if (sourceArchive.version != ImgVersion.VER2) {
            return@withContext OperationState.Unsupported("Rebuilding currently supports IMG VER2 archives only.")
        }

        try {
            val sourceFile = if (sourceImgUri.scheme == "file") File(sourceImgUri.path ?: "") else null
            val rebuildResult: OperationState<ImgRebuildResult> = if (sourceFile != null && sourceFile.exists()) {
                FileInputStream(sourceFile).channel.use { ch ->
                    val outStream = context.contentResolver.openOutputStream(destinationUri, "w")
                        ?: return@withContext OperationState.Error("Cannot open output IMG URI.")
                    outStream.use { out ->
                        streamRebuildVer2(ch, sourceArchive, edits, out)
                    }
                }
            } else {
                val pfd = context.contentResolver.openFileDescriptor(sourceImgUri, "r")
                    ?: return@withContext OperationState.Error("Cannot open source IMG file descriptor.")
                pfd.use {
                    FileInputStream(it.fileDescriptor).channel.use { ch ->
                        val outStream = context.contentResolver.openOutputStream(destinationUri, "w")
                            ?: return@withContext OperationState.Error("Cannot open output IMG URI.")
                        outStream.use { out ->
                            streamRebuildVer2(ch, sourceArchive, edits, out)
                        }
                    }
                }
            }

            if (rebuildResult !is OperationState.Success) {
                return@withContext rebuildResult
            }

            // Verify written archive by re-opening and inspecting headers/entries
            val verify = reader.inspectArchive(destinationUri, displayName = sourceArchive.fileName)
            when (verify) {
                is OperationState.Success -> {
                    if (verify.data.invalidEntryCount > 0) {
                        OperationState.Error("Verification failed: rebuilt IMG has ${verify.data.invalidEntryCount} invalid offsets.")
                    } else if (verify.data.entryCount != rebuildResult.data.entryCount) {
                        OperationState.Error("Verification failed: entry count mismatch.")
                    } else {
                        OperationState.Success(
                            rebuildResult.data.copy(verifiedEntries = verify.data.entryCount)
                        )
                    }
                }
                is OperationState.Error -> OperationState.Error("Post-write IMG verification failed: ${verify.message}")
                else -> OperationState.Error("Post-write IMG verification failed.")
            }
        } catch (e: Exception) {
            OperationState.Error(e.message ?: "Failed to rebuild IMG archive.", e)
        }
    }

    fun streamRebuildVer2(
        sourceChannel: FileChannel,
        sourceArchive: ImgArchive,
        edits: List<PendingImgEdit>,
        outputStream: OutputStream
    ): OperationState<ImgRebuildResult> {
        val removeNames = edits.filterIsInstance<PendingImgEdit.Remove>()
            .map { it.entryName.lowercase() }
            .toSet()

        val replaceMap = edits.filterIsInstance<PendingImgEdit.ReplaceOrAdd>()
            .associateBy { it.entryName.lowercase() }

        val plan = mutableListOf<RebuildPlanSource>()
        val seenNames = mutableSetOf<String>()

        for (existing in sourceArchive.entries) {
            val key = existing.name.lowercase()
            if (key in removeNames) continue
            seenNames += key
            val replacement = replaceMap[key]
            if (replacement != null) {
                val len = resolveReplacementLength(replacement)
                if (len < 0L) {
                    return OperationState.Error("Unable to determine byte size for replacement '${replacement.entryName}'.")
                }
                plan += RebuildPlanSource.Replaced(replacement.entryName, replacement, len)
            } else {
                if (!existing.isBoundsValid) {
                    return OperationState.Error("Source entry '${existing.name}' has invalid sector bounds.")
                }
                plan += RebuildPlanSource.Existing(existing)
            }
        }

        for ((key, added) in replaceMap) {
            if (key !in seenNames && key !in removeNames) {
                val len = resolveReplacementLength(added)
                if (len < 0L) {
                    return OperationState.Error("Unable to determine byte size for added entry '${added.entryName}'.")
                }
                plan += RebuildPlanSource.Replaced(added.entryName, added, len)
            }
        }

        val entryCount = plan.size
        val dirBytes = entryCount.toLong() * ImgConstants.ENTRY_SIZE_BYTES
        val headerAndDirBytes = ImgConstants.VER2_HEADER_BYTES.toLong() + dirBytes
        val dataStartSector = ((headerAndDirBytes + ImgConstants.SECTOR_SIZE - 1L) / ImgConstants.SECTOR_SIZE)
        val headerPadBytes = (dataStartSector * ImgConstants.SECTOR_SIZE) - headerAndDirBytes

        // Build directory table
        val dirBuffer = ByteBuffer.allocate(dirBytes.toInt()).order(ByteOrder.LITTLE_ENDIAN)
        var currentSector = dataStartSector
        val sectorCounts = IntArray(entryCount)

        for (i in plan.indices) {
            val rawName: String
            val byteLen: Long
            when (val p = plan[i]) {
                is RebuildPlanSource.Existing -> {
                    rawName = p.entry.name
                    byteLen = p.entry.byteSize
                }
                is RebuildPlanSource.Replaced -> {
                    rawName = p.name
                    byteLen = p.byteSize
                }
            }
            val sectors = ((byteLen + ImgConstants.SECTOR_SIZE - 1L) / ImgConstants.SECTOR_SIZE)
                .coerceAtLeast(1L)
                .toInt()
            sectorCounts[i] = sectors

            val base = i * ImgConstants.ENTRY_SIZE_BYTES
            dirBuffer.putInt(base, currentSector.toInt())
            dirBuffer.putShort(base + 4, sectors.toShort())
            dirBuffer.putShort(base + 6, 0)
            val nameBytes = rawName.toByteArray(Charsets.US_ASCII)
            val copyLen = nameBytes.size.coerceAtMost(23)
            for (k in 0 until copyLen) {
                dirBuffer.put(base + 8 + k, nameBytes[k])
            }
            currentSector += sectors
        }

        // Write VER2 Header + Directory + Sector Padding
        val header = ByteBuffer.allocate(ImgConstants.VER2_HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        header.put(ImgConstants.VER2_MAGIC)
        header.putInt(entryCount)
        outputStream.write(header.array())
        outputStream.write(dirBuffer.array())
        if (headerPadBytes > 0L) {
            outputStream.write(ByteArray(headerPadBytes.toInt()))
        }

        // Stream payloads sector-aligned
        val copyBuf = ByteArray(64 * 1024)
        for (i in plan.indices) {
            val paddedBytes = sectorCounts[i].toLong() * ImgConstants.SECTOR_SIZE
            val writtenBytes: Long = when (val p = plan[i]) {
                is RebuildPlanSource.Existing -> {
                    reader.streamEntryRange(sourceChannel, p.entry.byteOffset, p.entry.byteSize, outputStream)
                }
                is RebuildPlanSource.Replaced -> {
                    writeReplacementBytes(p.edit, outputStream, copyBuf)
                }
            }
            val remainder = (paddedBytes - writtenBytes).coerceAtLeast(0L)
            if (remainder > 0L) {
                var rem = remainder
                val zeroChunk = ByteArray(2048)
                while (rem > 0L) {
                    val step = rem.coerceAtMost(zeroChunk.size.toLong()).toInt()
                    outputStream.write(zeroChunk, 0, step)
                    rem -= step
                }
            }
        }
        outputStream.flush()

        val totalOutputBytes = currentSector * ImgConstants.SECTOR_SIZE
        return OperationState.Success(
            ImgRebuildResult(
                entryCount = entryCount,
                outputByteSize = totalOutputBytes,
                verifiedEntries = entryCount,
                warnings = emptyList()
            )
        )
    }

    private fun resolveReplacementLength(edit: PendingImgEdit.ReplaceOrAdd): Long {
        if (edit.inlineBytes != null) return edit.inlineBytes.size.toLong()
        if (edit.knownByteSize > 0L) return edit.knownByteSize
        val uriStr = edit.replacementUriString ?: return -1L
        val uri = Uri.parse(uriStr)
        if (uri.scheme == "file") {
            val f = File(uri.path ?: "")
            if (f.exists()) return f.length()
        }
        return context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
            afd.length
        } ?: -1L
    }

    private fun writeReplacementBytes(
        edit: PendingImgEdit.ReplaceOrAdd,
        outputStream: OutputStream,
        copyBuf: ByteArray
    ): Long {
        val inline = edit.inlineBytes
        if (inline != null) {
            outputStream.write(inline)
            return inline.size.toLong()
        }
        val uri = Uri.parse(edit.replacementUriString ?: "")
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Cannot read replacement entry '${edit.entryName}'.")
        var total = 0L
        input.use { stream ->
            while (true) {
                val n = stream.read(copyBuf)
                if (n <= 0) break
                outputStream.write(copyBuf, 0, n)
                total += n
            }
        }
        return total
    }
}

class RealGameArchiveEngine(
    override val reader: ImgArchiveReader,
    override val writer: ImgArchiveWriter
) : GameArchiveEngine
