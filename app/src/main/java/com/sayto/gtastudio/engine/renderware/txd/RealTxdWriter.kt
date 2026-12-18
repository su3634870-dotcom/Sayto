package com.sayto.gtastudio.engine.renderware.txd

import android.content.Context
import android.net.Uri
import com.sayto.gtastudio.domain.interfaces.TxdWriter
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.TextureItem
import com.sayto.gtastudio.engine.renderware.chunks.RenderWareConstants
import com.sayto.gtastudio.engine.renderware.chunks.RwChunk
import com.sayto.gtastudio.engine.renderware.chunks.RwChunkStreamWriter
import com.sayto.gtastudio.engine.textures.TexturePixelCodecs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class RealTxdWriter(
    private val context: Context,
    private val reader: RealTxdReader = RealTxdReader(context),
    private val chunkWriter: RwChunkStreamWriter = RwChunkStreamWriter()
) : TxdWriter {

    override suspend fun writeTxd(destinationUri: Uri, textures: List<TextureItem>): OperationState<Unit> {
        val entries = textures.map { item ->
            val w = (item.widthPx ?: 4).coerceAtLeast(4)
            val h = (item.heightPx ?: 4).coerceAtLeast(4)
            TxdTextureEntry(
                name = item.name.substringBeforeLast('.').take(31),
                width = w,
                height = h,
                depth = 32,
                mipCount = 1,
                hasAlpha = true,
                platformId = 9,
                rasterFormatFlags = 0x0500,
                d3dFormat = 21,
                pixelFormat = TxdPixelFormat.BGRA8888,
                isSupported = true,
                decodedRgba = RawRgbaImage(
                    width = w,
                    height = h,
                    rgbaBytes = ByteArray(w * h * 4)
                )
            )
        }
        val dict = TxdDictionary(
            libraryId = RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID,
            libraryVersion = RenderWareConstants.unpackLibraryVersion(RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID),
            deviceId = 2,
            textures = entries
        )
        return exportDictionary(dict, destinationUri)
    }

    suspend fun exportDictionary(
        dictionary: TxdDictionary,
        destinationUri: Uri
    ): OperationState<Unit> = withContext(Dispatchers.IO) {
        try {
            val serialized = serializeAndValidate(dictionary)
            if (serialized !is OperationState.Success) {
                return@withContext (serialized as? OperationState.Error)
                    ?: OperationState.Error("TXD validation failed.")
            }
            val bytes = serialized.data
            context.contentResolver.openOutputStream(destinationUri, "w")?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: return@withContext OperationState.Error("Cannot open TXD destination stream.")

            // Post-write read-back verification
            val verify = reader.loadTxdDictionary(destinationUri)
            when (verify) {
                is OperationState.Success -> OperationState.Success(Unit)
                is OperationState.Error -> OperationState.Error("Post-write TXD verification failed: ${verify.message}")
                else -> OperationState.Error("Post-write TXD verification failed.")
            }
        } catch (e: Exception) {
            OperationState.Error(e.message ?: "Failed to export TXD file.", e)
        }
    }

    fun serializeAndValidate(dictionary: TxdDictionary): OperationState<ByteArray> {
        val libId = dictionary.libraryId.takeIf { it != 0 } ?: RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID
        val dictBytes = serializeDictionary(dictionary, libId)
        val roundTrip = reader.parseTxdBytes(dictBytes)
        return when (roundTrip) {
            is OperationState.Success -> {
                if (roundTrip.data.textures.size != dictionary.textures.size) {
                    OperationState.Error(
                        "TXD validation mismatch: expected ${dictionary.textures.size} textures, got ${roundTrip.data.textures.size}."
                    )
                } else {
                    OperationState.Success(dictBytes)
                }
            }
            is OperationState.Error -> OperationState.Error("TXD validation error: ${roundTrip.message}")
            is OperationState.Unsupported -> OperationState.Unsupported(roundTrip.formatOrReason)
            else -> OperationState.Error("Unexpected TXD validation failure.")
        }
    }

    fun serializeDictionary(dictionary: TxdDictionary, libId: Int): ByteArray {
        val structBuf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
        structBuf.putShort(dictionary.textures.size.toShort())
        structBuf.putShort(dictionary.deviceId.toShort())
        val structBytes = structBuf.array()

        val children = mutableListOf<RwChunk>()
        children += RwChunk(RenderWareConstants.CHUNK_STRUCT, structBytes.size, libId, payload = structBytes)
        for (tex in dictionary.textures) {
            children += buildRasterChunk(tex, libId)
        }
        if (dictionary.extraExtensions.isNotEmpty()) {
            children.addAll(dictionary.extraExtensions)
        } else {
            children += RwChunk(RenderWareConstants.CHUNK_EXTENSION, 0, libId, payload = ByteArray(0))
        }

        val root = RwChunk(RenderWareConstants.CHUNK_TEXTURE_DICTIONARY, 0, libId, children = children)
        return chunkWriter.writeChunk(root)
    }

    private fun buildRasterChunk(entry: TxdTextureEntry, libId: Int): RwChunk {
        val decoded = entry.decodedRgba
        val writeCompressedDxt5 = decoded != null &&
            (entry.pixelFormat == TxdPixelFormat.DXT1 ||
                entry.pixelFormat == TxdPixelFormat.DXT3 ||
                entry.pixelFormat == TxdPixelFormat.DXT5)

        val payloadBytes: ByteArray
        val d3dFormat: Int
        val rasterFormat: Int
        val depth: Int
        val compressionByte: Int

        if (decoded != null) {
            if (entry.pixelFormat == TxdPixelFormat.DXT1 && !entry.hasAlpha) {
                payloadBytes = TexturePixelCodecs.encodeDxt1(decoded)
                d3dFormat = RealTxdReader.FOURCC_DXT1
                rasterFormat = 0x0600
                depth = 16
                compressionByte = 0x08
            } else if (writeCompressedDxt5) {
                payloadBytes = TexturePixelCodecs.encodeDxt5(decoded)
                d3dFormat = RealTxdReader.FOURCC_DXT5
                rasterFormat = 0x0500
                depth = 32
                compressionByte = 0x09
            } else {
                // Standard D3DFMT_A8R8G8B8 (BGRA byte order) for lossless 32-bit compatibility
                val rgba = decoded.rgbaBytes
                val bgra = ByteArray(rgba.size)
                var i = 0
                while (i + 3 < rgba.size) {
                    bgra[i] = rgba[i + 2]
                    bgra[i + 1] = rgba[i + 1]
                    bgra[i + 2] = rgba[i]
                    bgra[i + 3] = rgba[i + 3]
                    i += 4
                }
                payloadBytes = bgra
                d3dFormat = 21 // D3DFMT_A8R8G8B8
                rasterFormat = 0x0500 // 8888
                depth = 32
                compressionByte = if (entry.hasAlpha) 0x01 else 0x00
            }
        } else if (entry.rawMipPayloads.isNotEmpty()) {
            // Preserve unmodified raw mipmaps if entry wasn't decoded
            val rawOut = ByteArrayOutputStream()
            val header = ByteBuffer.allocate(88).order(ByteOrder.LITTLE_ENDIAN)
            header.putInt(entry.platformId)
            header.putInt(entry.filterFlags)
            header.put(fixedAscii32(entry.name))
            header.put(fixedAscii32(entry.maskName))
            header.putInt(entry.rasterFormatFlags)
            header.putInt(entry.d3dFormat)
            header.putShort(entry.width.toShort())
            header.putShort(entry.height.toShort())
            header.put(entry.depth.toByte())
            header.put(entry.rawMipPayloads.size.toByte())
            header.put(entry.rasterType.toByte())
            header.put(entry.compressionByte.toByte())
            rawOut.write(header.array())
            if (entry.rawPalette != null) rawOut.write(entry.rawPalette)
            for (mip in entry.rawMipPayloads) {
                val sz = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(mip.size).array()
                rawOut.write(sz)
                rawOut.write(mip)
            }
            val structBytes = rawOut.toByteArray()
            val structChunk = RwChunk(RenderWareConstants.CHUNK_STRUCT, structBytes.size, libId, payload = structBytes)
            val exts = entry.extensions.ifEmpty {
                listOf(RwChunk(RenderWareConstants.CHUNK_EXTENSION, 0, libId, payload = ByteArray(0)))
            }
            return RwChunk(RenderWareConstants.CHUNK_RASTER, 0, libId, children = listOf(structChunk) + exts)
        } else {
            payloadBytes = ByteArray(entry.width.coerceAtLeast(1) * entry.height.coerceAtLeast(1) * 4)
            d3dFormat = 21
            rasterFormat = 0x0500
            depth = 32
            compressionByte = 1
        }

        val out = ByteArrayOutputStream(88 + 4 + payloadBytes.size)
        val header = ByteBuffer.allocate(88).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(9) // RW D3D9 standard
        header.putInt(entry.filterFlags)
        header.put(fixedAscii32(entry.name))
        header.put(fixedAscii32(entry.maskName))
        header.putInt(rasterFormat)
        header.putInt(d3dFormat)
        header.putShort(entry.width.toShort())
        header.putShort(entry.height.toShort())
        header.put(depth.toByte())
        header.put(1.toByte()) // 1 top-level mip
        header.put(entry.rasterType.toByte())
        header.put(compressionByte.toByte())
        out.write(header.array())

        val sizeBuf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(payloadBytes.size).array()
        out.write(sizeBuf)
        out.write(payloadBytes)

        val structBytes = out.toByteArray()
        val structChunk = RwChunk(RenderWareConstants.CHUNK_STRUCT, structBytes.size, libId, payload = structBytes)
        val exts = entry.extensions.ifEmpty {
            listOf(RwChunk(RenderWareConstants.CHUNK_EXTENSION, 0, libId, payload = ByteArray(0)))
        }
        return RwChunk(RenderWareConstants.CHUNK_RASTER, 0, libId, children = listOf(structChunk) + exts)
    }

    private fun fixedAscii32(text: String): ByteArray {
        val bytes = ByteArray(32)
        val src = text.toByteArray(Charsets.US_ASCII)
        val count = src.size.coerceAtMost(31)
        System.arraycopy(src, 0, bytes, 0, count)
        return bytes
    }
}
