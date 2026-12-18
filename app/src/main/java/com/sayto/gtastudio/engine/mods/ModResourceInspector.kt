package com.sayto.gtastudio.engine.mods

import android.content.Context
import android.net.Uri
import com.sayto.gtastudio.core.constants.AppConstants
import com.sayto.gtastudio.core.utilities.FormatUtils
import com.sayto.gtastudio.domain.models.ImportedModFile
import com.sayto.gtastudio.domain.models.ModResourceType
import com.sayto.gtastudio.domain.models.ModTargetRoute
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.renderware.chunks.RenderWareConstants
import com.sayto.gtastudio.engine.renderware.dff.RealDffReader
import com.sayto.gtastudio.engine.renderware.txd.RealTxdReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

data class InspectedFileDetails(
    val detectedType: ModResourceType,
    val signatureValid: Boolean,
    val signatureNote: String,
    val sha256Hex: String,
    val isUnsupported: Boolean,
    val unsupportedReason: String?,
    val referencedTextures: List<String>,
    val containedTextureNames: List<String>,
    val modelNameHint: String?,
    val suggestedRoute: ModTargetRoute
)

class ModResourceInspector(
    private val context: Context,
    private val dffReader: RealDffReader,
    private val txdReader: RealTxdReader
) {

    fun inspectLocalFile(file: File, relativePath: String): InspectedFileDetails {
        val ext = FormatUtils.extractExtension(file.name)
        val header = readHeaderBytes(file, 64)
        val sha256 = sha256File(file)
        val deepDff = if (ext == "dff" && file.length() <= 32L * 1024L * 1024L) {
            runCatching { dffReader.parseDffBytes(file.readBytes(), file.name) }.getOrNull()
        } else null
        val deepTxd = if (ext == "txd" && file.length() <= 48L * 1024L * 1024L) {
            runCatching { txdReader.parseTxdBytes(file.readBytes()) }.getOrNull()
        } else null
        val textPreview = if (ext in TEXT_CONFIG_EXTENSIONS && file.length() <= 2L * 1024L * 1024L) {
            runCatching { file.readBytes() }.getOrNull()
        } else null

        return evaluateClassification(
            fileName = file.name,
            relativePath = relativePath,
            extension = ext,
            sizeBytes = file.length(),
            headerBytes = header,
            sha256Hex = sha256,
            dffResult = deepDff,
            txdResult = deepTxd,
            textProbeBytes = textPreview
        )
    }

    fun inspectUriFile(uri: Uri, fileName: String, relativePath: String, sizeBytes: Long): InspectedFileDetails {
        val ext = FormatUtils.extractExtension(fileName)
        val header = readHeaderBytes(uri, 64)
        val sha256 = sha256Uri(uri) ?: ""
        val deepDff = if (ext == "dff" && sizeBytes in 1L..(32L * 1024L * 1024L)) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()?.let { bytes ->
                runCatching { dffReader.parseDffBytes(bytes, fileName) }.getOrNull()
            }
        } else null
        val deepTxd = if (ext == "txd" && sizeBytes in 1L..(48L * 1024L * 1024L)) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()?.let { bytes ->
                runCatching { txdReader.parseTxdBytes(bytes) }.getOrNull()
            }
        } else null
        val textPreview = if (ext in TEXT_CONFIG_EXTENSIONS && sizeBytes in 1L..(2L * 1024L * 1024L)) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val buf = ByteArray(minOf(sizeBytes.toInt(), 8192))
                    val read = input.read(buf)
                    if (read > 0) buf.copyOf(read) else ByteArray(0)
                }
            }.getOrNull()
        } else null

        return evaluateClassification(
            fileName = fileName,
            relativePath = relativePath,
            extension = ext,
            sizeBytes = sizeBytes,
            headerBytes = header,
            sha256Hex = sha256,
            dffResult = deepDff,
            txdResult = deepTxd,
            textProbeBytes = textPreview
        )
    }

    fun evaluateClassification(
        fileName: String,
        relativePath: String,
        extension: String,
        sizeBytes: Long,
        headerBytes: ByteArray,
        sha256Hex: String,
        dffResult: OperationState<com.sayto.gtastudio.engine.renderware.dff.DffModel>? = null,
        txdResult: OperationState<com.sayto.gtastudio.engine.renderware.txd.TxdDictionary>? = null,
        textProbeBytes: ByteArray? = null
    ): InspectedFileDetails {
        val ext = extension.lowercase()
        val lowerPath = relativePath.lowercase()
        var refs = emptyList<String>()
        var texNames = emptyList<String>()
        var modelHint: String? = null

        val type = when (ext) {
            "dff" -> ModResourceType.DFF
            "txd" -> ModResourceType.TXD
            "img" -> ModResourceType.IMG
            "col" -> ModResourceType.COL
            "ifp" -> ModResourceType.IFP
            "ide" -> ModResourceType.IDE
            "ipl" -> ModResourceType.IPL
            "dat" -> ModResourceType.DAT
            "cfg" -> ModResourceType.CFG
            "ini" -> ModResourceType.INI
            "wav", "mp3", "ogg", "m4a" -> ModResourceType.AUDIO
            "osw", "idx" -> ModResourceType.GTA_AUDIO_BANK
            "zip" -> ModResourceType.ARCHIVE_ZIP
            "png", "jpg", "jpeg", "bmp", "webp" -> ModResourceType.IMAGE
            else -> ModResourceType.UNKNOWN
        }

        val suggestedRoute = suggestRoute(type, lowerPath, fileName)

        var valid = sizeBytes > 0L
        var unsupported = false
        var unsupportedReason: String? = null
        var note: String

        when (type) {
            ModResourceType.DFF -> {
                val rwChunkType = readLittleEndianInt(headerBytes, 0)
                val headerOk = headerBytes.size >= 12 && rwChunkType == RenderWareConstants.CHUNK_CLUMP
                when (dffResult) {
                    is OperationState.Success -> {
                        val m = dffResult.data
                        valid = true
                        refs = m.geometries
                            .flatMap { it.materials }
                            .mapNotNull { it.textureName?.takeIf { n -> n.isNotBlank() } }
                            .distinct()
                        modelHint = m.frames.firstOrNull { !it.name.isNullOrBlank() }?.name
                            ?: fileName.substringBeforeLast('.')
                        note = "RenderWare Clump DFF (${m.libraryVersion}, ${m.geometries.size} geom, ${refs.size} tex refs)"
                    }
                    is OperationState.Error -> {
                        valid = false
                        unsupported = true
                        unsupportedReason = dffResult.message
                        note = "Invalid DFF structure: ${dffResult.message}"
                    }
                    is OperationState.Unsupported -> {
                        valid = false
                        unsupported = true
                        unsupportedReason = dffResult.formatOrReason
                        note = dffResult.formatOrReason
                    }
                    else -> {
                        valid = headerOk
                        note = if (headerOk) "RenderWare Clump header verified" else "Missing RenderWare Clump signature (0x0010)"
                    }
                }
            }

            ModResourceType.TXD -> {
                val rwChunkType = readLittleEndianInt(headerBytes, 0)
                val headerOk = headerBytes.size >= 12 && rwChunkType == RenderWareConstants.CHUNK_TEXTURE_DICTIONARY
                when (txdResult) {
                    is OperationState.Success -> {
                        val d = txdResult.data
                        valid = true
                        texNames = d.textures.map { it.name }.distinct()
                        note = "RenderWare TXD (${d.libraryVersion}, ${d.textures.size} textures)"
                    }
                    is OperationState.Error -> {
                        valid = false
                        unsupported = true
                        unsupportedReason = txdResult.message
                        note = "Invalid TXD structure: ${txdResult.message}"
                    }
                    is OperationState.Unsupported -> {
                        valid = false
                        unsupported = true
                        unsupportedReason = txdResult.formatOrReason
                        note = txdResult.formatOrReason
                    }
                    else -> {
                        valid = headerOk
                        note = if (headerOk) "RenderWare TXD header verified" else "Missing RenderWare TexDictionary signature (0x0016)"
                    }
                }
            }

            ModResourceType.IMG -> {
                val ascii4 = if (headerBytes.size >= 4) String(headerBytes, 0, 4, Charsets.US_ASCII) else ""
                valid = ascii4 == "VER2"
                note = if (valid) "IMG VER2 Archive" else "Unrecognized IMG header (expected VER2)"
                if (!valid) {
                    unsupported = true
                    unsupportedReason = "Only GTA SA VER2 .img archives are supported."
                }
            }

            ModResourceType.COL -> {
                val sig = if (headerBytes.size >= 4) String(headerBytes, 0, 4, Charsets.US_ASCII) else ""
                valid = sig in setOf("COLL", "COL2", "COL3", "COL4")
                note = if (valid) "GTA Collision ($sig)" else "Missing COLL/COL2/COL3/COL4 signature"
            }

            ModResourceType.IFP -> {
                val sig = if (headerBytes.size >= 4) String(headerBytes, 0, 4, Charsets.US_ASCII) else ""
                valid = sig == "ANPK" || sig == "ANP3"
                note = if (valid) "GTA Animation Pack ($sig) — file-copy only (no skeleton editor)" else "Missing ANPK/ANP3 animation signature"
            }

            ModResourceType.IDE, ModResourceType.IPL, ModResourceType.DAT, ModResourceType.CFG, ModResourceType.INI -> {
                val probe = textProbeBytes ?: headerBytes
                val hasBinaryNull = probe.any { it == 0.toByte() }
                valid = probe.isNotEmpty() && !hasBinaryNull
                note = if (valid) "UTF-8/ASCII configuration text verified" else "Empty or binary-corrupted text config"
            }

            ModResourceType.AUDIO -> {
                valid = verifyAudioSignature(ext, headerBytes)
                note = if (valid) "${ext.uppercase()} audio signature verified" else "Unrecognized ${ext.uppercase()} audio header"
            }

            ModResourceType.GTA_AUDIO_BANK -> {
                valid = false
                unsupported = true
                val reason = "GTA SA .osw / .idx audio banks are read-only; standalone replacement is unsupported."
                unsupportedReason = reason
                note = reason
            }

            ModResourceType.ARCHIVE_ZIP -> {
                val isPk = headerBytes.size >= 4 && headerBytes[0] == 0x50.toByte() && headerBytes[1] == 0x4B.toByte()
                valid = isPk
                note = if (isPk) "Nested ZIP archive" else "Invalid ZIP signature"
            }

            ModResourceType.IMAGE -> {
                valid = headerBytes.isNotEmpty()
                note = "Bitmap image asset (${ext.uppercase()})"
            }

            ModResourceType.UNKNOWN -> {
                valid = false
                unsupported = true
                val reason = "File extension '.$ext' is not a recognized GTA SA mod resource."
                unsupportedReason = reason
                note = reason
            }
        }

        return InspectedFileDetails(
            detectedType = type,
            signatureValid = valid,
            signatureNote = note,
            sha256Hex = sha256Hex,
            isUnsupported = unsupported,
            unsupportedReason = unsupportedReason,
            referencedTextures = refs,
            containedTextureNames = texNames,
            modelNameHint = modelHint,
            suggestedRoute = suggestedRoute
        )
    }

    private fun suggestRoute(type: ModResourceType, lowerPath: String, fileName: String): ModTargetRoute {
        val lowerName = fileName.lowercase()
        return when {
            lowerPath.contains("modloader") -> ModTargetRoute.MODLOADER_FOLDER
            lowerPath.contains("texdb") -> ModTargetRoute.TEXDB_DIR
            lowerPath.contains("data/") || type in setOf(
                ModResourceType.IDE, ModResourceType.IPL, ModResourceType.DAT, ModResourceType.CFG
            ) -> ModTargetRoute.DATA_DIR
            lowerPath.contains("audio/") || type == ModResourceType.AUDIO -> ModTargetRoute.AUDIO_DIR
            lowerName == "gta3.img" || type == ModResourceType.IMG -> ModTargetRoute.MODELS_DIR
            type == ModResourceType.DFF || type == ModResourceType.TXD || type == ModResourceType.COL -> {
                ModTargetRoute.GTA3_IMG_ARCHIVE
            }
            type == ModResourceType.INI -> ModTargetRoute.MODLOADER_FOLDER
            else -> ModTargetRoute.CUSTOM_SAF_DIR
        }
    }

    private fun verifyAudioSignature(ext: String, header: ByteArray): Boolean {
        if (header.size < 4) return false
        return when (ext) {
            "wav" -> header.size >= 12 &&
                String(header, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                String(header, 8, 4, Charsets.US_ASCII) == "WAVE"
            "ogg" -> String(header, 0, 4, Charsets.US_ASCII) == "OggS"
            "mp3" -> String(header, 0, 3, Charsets.US_ASCII) == "ID3" ||
                ((header[0].toInt() and 0xFF) == 0xFF && (header[1].toInt() and 0xE0) == 0xE0)
            "m4a" -> header.size >= 8 && String(header, 4, 4, Charsets.US_ASCII) == "ftyp"
            else -> false
        }
    }

    private fun readHeaderBytes(file: File, maxBytes: Int): ByteArray {
        return try {
            FileInputStream(file).use { input ->
                val buf = ByteArray(maxBytes)
                val read = input.read(buf)
                if (read > 0) buf.copyOf(read) else ByteArray(0)
            }
        } catch (_: Exception) {
            ByteArray(0)
        }
    }

    private fun readHeaderBytes(uri: Uri, maxBytes: Int): ByteArray {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buf = ByteArray(maxBytes)
                val read = input.read(buf)
                if (read > 0) buf.copyOf(read) else ByteArray(0)
            } ?: ByteArray(0)
        } catch (_: Exception) {
            ByteArray(0)
        }
    }

    private fun readLittleEndianInt(bytes: ByteArray, offset: Int): Int {
        if (bytes.size < offset + 4) return -1
        return ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.LITTLE_ENDIAN).int
    }

    companion object {
        private val TEXT_CONFIG_EXTENSIONS = setOf("ide", "ipl", "dat", "cfg", "ini", "txt")

        fun sha256File(file: File): String {
            return try {
                FileInputStream(file).use { sha256Stream(it) }
            } catch (_: Exception) {
                ""
            }
        }

        fun sha256Stream(input: InputStream): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }

    fun sha256Uri(uri: Uri): String? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { sha256Stream(it) }
        } catch (_: Exception) {
            null
        }
    }
}

fun ImportedModFile.hasExtensionIn(exts: Set<String>): Boolean = extension.lowercase() in exts
