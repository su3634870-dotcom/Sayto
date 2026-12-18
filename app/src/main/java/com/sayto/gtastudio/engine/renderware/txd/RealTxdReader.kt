package com.sayto.gtastudio.engine.renderware.txd

import android.content.Context
import android.net.Uri
import com.sayto.gtastudio.domain.interfaces.TxdReader
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.TextureItem
import com.sayto.gtastudio.engine.renderware.chunks.RenderWareConstants
import com.sayto.gtastudio.engine.renderware.chunks.RwChunk
import com.sayto.gtastudio.engine.renderware.chunks.RwChunkStreamParser
import com.sayto.gtastudio.engine.renderware.chunks.RwErrorType
import com.sayto.gtastudio.engine.renderware.chunks.RwParseResult
import com.sayto.gtastudio.engine.textures.TexturePixelCodecs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder

class RealTxdReader(
    private val context: Context,
    private val chunkParser: RwChunkStreamParser = RwChunkStreamParser()
) : TxdReader {

    override suspend fun listTextures(txdUri: Uri): OperationState<List<TextureItem>> {
        return when (val parsed = loadTxdDictionary(txdUri)) {
            is OperationState.Success -> {
                val items = parsed.data.textures.mapIndexed { idx, entry ->
                    TextureItem(
                        id = "${txdUri}#${idx}_${entry.name}",
                        name = entry.name,
                        uriString = txdUri.toString(),
                        extension = "txd",
                        sizeBytes = entry.rawMipPayloads.firstOrNull()?.size?.toLong() ?: 0L,
                        widthPx = entry.width,
                        heightPx = entry.height,
                        isNativeBitmapSupported = entry.isSupported,
                        isTxdArchive = true
                    )
                }
                OperationState.Success(items)
            }
            is OperationState.Error -> OperationState.Error(parsed.message, parsed.cause)
            is OperationState.Unsupported -> OperationState.Unsupported(parsed.formatOrReason)
            else -> OperationState.Error("Failed to read TXD archive.")
        }
    }

    suspend fun loadTxdDictionary(txdUri: Uri): OperationState<TxdDictionary> = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(txdUri)?.use { it.readBytes() }
                ?: return@withContext OperationState.Error("Unable to open TXD file.")
            parseTxdBytes(bytes)
        } catch (e: Exception) {
            OperationState.Error(e.message ?: "Failed to read TXD file.", e)
        }
    }

    fun parseTxdBytes(bytes: ByteArray): OperationState<TxdDictionary> {
        val rootParse = chunkParser.parseRoot(bytes)
        if (rootParse is RwParseResult.Failure) {
            return when (rootParse.errorType) {
                RwErrorType.UNSUPPORTED_FORMAT -> OperationState.Unsupported(rootParse.message)
                else -> OperationState.Error(rootParse.message)
            }
        }
        val root = (rootParse as RwParseResult.Success<RwChunk>).value
        if (root.type != RenderWareConstants.CHUNK_TEXTURE_DICTIONARY) {
            return OperationState.Unsupported(
                "Root chunk is 0x${root.type.toString(16)}, expected TextureDictionary (0x0016)."
            )
        }

        val structChunk = root.children.firstOrNull { it.type == RenderWareConstants.CHUNK_STRUCT }
            ?: return OperationState.Error("Missing TextureDictionary STRUCT chunk.")
        val structPayload = structChunk.payload
        if (structPayload == null || structPayload.size < 4) {
            return OperationState.Error("Truncated TextureDictionary STRUCT chunk.")
        }

        val structBuf = ByteBuffer.wrap(structPayload).order(ByteOrder.LITTLE_ENDIAN)
        val textureCount = structBuf.getShort(0).toInt() and 0xFFFF
        val deviceId = structBuf.getShort(2).toInt() and 0xFFFF

        val rasterChunks = root.children.filter { it.type == RenderWareConstants.CHUNK_RASTER }
        val extraExtensions = root.children.filter {
            it.type != RenderWareConstants.CHUNK_STRUCT && it.type != RenderWareConstants.CHUNK_RASTER
        }

        val textures = rasterChunks.map { parseRasterChunk(it) }
        if (textures.isEmpty() && textureCount > 0) {
            return OperationState.Error("TXD reports $textureCount textures, but no Raster chunks were decoded.")
        }

        return OperationState.Success(
            TxdDictionary(
                libraryId = root.libraryId,
                libraryVersion = RenderWareConstants.unpackLibraryVersion(root.libraryId),
                deviceId = deviceId,
                textures = textures,
                extraExtensions = extraExtensions
            )
        )
    }

    private fun parseRasterChunk(raster: RwChunk): TxdTextureEntry {
        val structChunk = raster.children.firstOrNull { it.type == RenderWareConstants.CHUNK_STRUCT }
            ?: return TxdTextureEntry(
                name = "invalid_raster",
                width = 0,
                height = 0,
                depth = 0,
                mipCount = 0,
                hasAlpha = false,
                platformId = 0,
                rasterFormatFlags = 0,
                d3dFormat = 0,
                pixelFormat = TxdPixelFormat.UNSUPPORTED,
                isSupported = false,
                unsupportedReason = "Missing Raster STRUCT chunk"
            )

        val extensions = raster.children.filter { it.type != RenderWareConstants.CHUNK_STRUCT }
        val data = structChunk.payload
        if (data == null || data.size < 88) {
            return TxdTextureEntry(
                name = "truncated_raster",
                width = 0,
                height = 0,
                depth = 0,
                mipCount = 0,
                hasAlpha = false,
                platformId = 0,
                rasterFormatFlags = 0,
                d3dFormat = 0,
                pixelFormat = TxdPixelFormat.UNSUPPORTED,
                isSupported = false,
                unsupportedReason = "Raster STRUCT smaller than 88 bytes",
                extensions = extensions
            )
        }

        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        val platformId = buf.getInt(0)
        val filterFlags = buf.getInt(4)
        val name = readNullTermAscii(data, 8, 32)
        val maskName = readNullTermAscii(data, 40, 32)
        val rasterFormatFlags = buf.getInt(72)
        val field76 = buf.getInt(76)
        val width = buf.getShort(80).toInt() and 0xFFFF
        val height = buf.getShort(82).toInt() and 0xFFFF
        val depth = data[84].toInt() and 0xFF
        val mipCount = (data[85].toInt() and 0xFF).coerceAtLeast(1)
        val rasterType = data[86].toInt() and 0xFF
        val compressionByte = data[87].toInt() and 0xFF

        if (platformId != 8 && platformId != 9) {
            return TxdTextureEntry(
                name = name.ifBlank { "texture" },
                maskName = maskName,
                width = width,
                height = height,
                depth = depth,
                mipCount = mipCount,
                hasAlpha = false,
                platformId = platformId,
                filterFlags = filterFlags,
                rasterFormatFlags = rasterFormatFlags,
                d3dFormat = field76,
                rasterType = rasterType,
                compressionByte = compressionByte,
                pixelFormat = TxdPixelFormat.UNSUPPORTED,
                isSupported = false,
                unsupportedReason = "Unsupported platform ID: $platformId",
                extensions = extensions
            )
        }

        val isD3d9 = platformId == 9
        val hasAlpha = if (isD3d9) {
            (compressionByte and 0x01) != 0 ||
                field76 == FOURCC_DXT3 ||
                field76 == FOURCC_DXT5 ||
                (rasterFormatFlags and 0x0F00) in setOf(0x0100, 0x0300, 0x0500)
        } else {
            field76 != 0
        }

        val pixelFormat = resolvePixelFormat(
            isD3d9 = isD3d9,
            d3dFormatOrAlpha = field76,
            rasterFormatFlags = rasterFormatFlags,
            depth = depth,
            compressionByte = compressionByte
        )

        var cursor = 88
        var palette: ByteArray? = null
        if ((rasterFormatFlags and FLAG_PAL8) != 0) {
            if (cursor + 1024 <= data.size) {
                palette = data.copyOfRange(cursor, cursor + 1024)
                cursor += 1024
            } else {
                return unsupportedEntry(
                    name, maskName, width, height, depth, mipCount, hasAlpha, platformId,
                    filterFlags, rasterFormatFlags, field76, rasterType, compressionByte, extensions,
                    "Truncated PAL8 palette"
                )
            }
        } else if ((rasterFormatFlags and FLAG_PAL4) != 0) {
            return unsupportedEntry(
                name, maskName, width, height, depth, mipCount, hasAlpha, platformId,
                filterFlags, rasterFormatFlags, field76, rasterType, compressionByte, extensions,
                "PAL4 4-bit palette is not supported yet"
            )
        }

        val mipPayloads = mutableListOf<ByteArray>()
        for (m in 0 until mipCount) {
            if (cursor + 4 > data.size) break
            val mipSize = buf.getInt(cursor)
            cursor += 4
            if (mipSize < 0 || cursor + mipSize > data.size) break
            mipPayloads += data.copyOfRange(cursor, cursor + mipSize)
            cursor += mipSize
        }

        val topMip = mipPayloads.firstOrNull()
        val decoded = if (topMip != null && pixelFormat != TxdPixelFormat.UNSUPPORTED) {
            TexturePixelCodecs.decodePixelPayload(pixelFormat, width, height, topMip, palette)
        } else {
            null
        }

        return TxdTextureEntry(
            name = name.ifBlank { "unnamed" },
            maskName = maskName,
            width = width,
            height = height,
            depth = depth,
            mipCount = mipCount,
            hasAlpha = hasAlpha,
            platformId = platformId,
            filterFlags = filterFlags,
            rasterFormatFlags = rasterFormatFlags,
            d3dFormat = if (isD3d9) field76 else 0,
            rasterType = rasterType,
            compressionByte = compressionByte,
            pixelFormat = pixelFormat,
            isSupported = decoded != null,
            unsupportedReason = if (decoded == null) "Cannot decode ${pixelFormat.displayName} (${width}x$height)" else null,
            decodedRgba = decoded,
            rawMipPayloads = mipPayloads,
            rawPalette = palette,
            extensions = extensions
        )
    }

    private fun resolvePixelFormat(
        isD3d9: Boolean,
        d3dFormatOrAlpha: Int,
        rasterFormatFlags: Int,
        depth: Int,
        compressionByte: Int
    ): TxdPixelFormat {
        if (isD3d9) {
            when (d3dFormatOrAlpha) {
                FOURCC_DXT1 -> return TxdPixelFormat.DXT1
                FOURCC_DXT3 -> return TxdPixelFormat.DXT3
                FOURCC_DXT5 -> return TxdPixelFormat.DXT5
                21 -> return TxdPixelFormat.BGRA8888 // D3DFMT_A8R8G8B8
                22 -> return TxdPixelFormat.BGRA8888 // D3DFMT_X8R8G8B8
                20 -> return TxdPixelFormat.RGB888   // D3DFMT_R8G8B8
                23 -> return TxdPixelFormat.RGB565   // D3DFMT_R5G6B5
                25 -> return TxdPixelFormat.ARGB1555 // D3DFMT_A1R5G5B5
                26 -> return TxdPixelFormat.ARGB4444 // D3DFMT_A4R4G4B4
            }
        } else {
            when (compressionByte) {
                1 -> return TxdPixelFormat.DXT1
                3 -> return TxdPixelFormat.DXT3
                5 -> return TxdPixelFormat.DXT5
            }
        }

        if ((rasterFormatFlags and FLAG_PAL8) != 0) return TxdPixelFormat.PAL8
        return when (rasterFormatFlags and 0x0F00) {
            0x0100 -> TxdPixelFormat.ARGB1555
            0x0200 -> TxdPixelFormat.RGB565
            0x0300 -> TxdPixelFormat.ARGB4444
            0x0500 -> if (depth == 32) TxdPixelFormat.BGRA8888 else TxdPixelFormat.UNSUPPORTED
            0x0600 -> when (depth) {
                32 -> TxdPixelFormat.BGRA8888
                24 -> TxdPixelFormat.RGB888
                else -> TxdPixelFormat.UNSUPPORTED
            }
            else -> if (depth == 32) TxdPixelFormat.BGRA8888 else TxdPixelFormat.UNSUPPORTED
        }
    }

    private fun unsupportedEntry(
        name: String,
        maskName: String,
        width: Int,
        height: Int,
        depth: Int,
        mipCount: Int,
        hasAlpha: Boolean,
        platformId: Int,
        filterFlags: Int,
        rasterFormatFlags: Int,
        d3dFormat: Int,
        rasterType: Int,
        compressionByte: Int,
        extensions: List<RwChunk>,
        reason: String
    ) = TxdTextureEntry(
        name = name,
        maskName = maskName,
        width = width,
        height = height,
        depth = depth,
        mipCount = mipCount,
        hasAlpha = hasAlpha,
        platformId = platformId,
        filterFlags = filterFlags,
        rasterFormatFlags = rasterFormatFlags,
        d3dFormat = d3dFormat,
        rasterType = rasterType,
        compressionByte = compressionByte,
        pixelFormat = TxdPixelFormat.UNSUPPORTED,
        isSupported = false,
        unsupportedReason = reason,
        extensions = extensions
    )

    private fun readNullTermAscii(data: ByteArray, offset: Int, maxLen: Int): String {
        val end = (offset + maxLen).coerceAtMost(data.size)
        var len = 0
        while (offset + len < end && data[offset + len] != 0.toByte()) len++
        return String(data, offset, len, Charsets.US_ASCII).trim()
    }

    companion object {
        const val FOURCC_DXT1 = 0x31545844
        const val FOURCC_DXT3 = 0x33545844
        const val FOURCC_DXT5 = 0x35545844
        const val FLAG_PAL8 = 0x2000
        const val FLAG_PAL4 = 0x4000
    }
}
