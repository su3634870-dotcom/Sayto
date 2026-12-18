package com.sayto.gtastudio.engine.renderware.txd

import com.sayto.gtastudio.engine.renderware.chunks.RwChunk

enum class TxdPixelFormat(val displayName: String) {
    RGBA8888("RGBA 32-bit"),
    BGRA8888("BGRA 32-bit"),
    RGB888("RGB 24-bit"),
    ARGB1555("ARGB 1555 (16-bit)"),
    RGB565("RGB 565 (16-bit)"),
    ARGB4444("ARGB 4444 (16-bit)"),
    PAL8("PAL8 (8-bit Palette)"),
    DXT1("DXT1 (BC1)"),
    DXT3("DXT3 (BC2)"),
    DXT5("DXT5 (BC3)"),
    UNSUPPORTED("Unsupported")
}

data class RawRgbaImage(
    val width: Int,
    val height: Int,
    /** Straight RGBA8888 bytes: width * height * 4 */
    val rgbaBytes: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RawRgbaImage) return false
        return width == other.width && height == other.height && rgbaBytes.contentEquals(other.rgbaBytes)
    }

    override fun hashCode(): Int {
        var result = width
        result = 31 * result + height
        result = 31 * result + rgbaBytes.contentHashCode()
        return result
    }
}

data class TxdTextureEntry(
    val name: String,
    val maskName: String = "",
    val width: Int,
    val height: Int,
    val depth: Int,
    val mipCount: Int,
    val hasAlpha: Boolean,
    val platformId: Int,
    val filterFlags: Int = 0x1106,
    val rasterFormatFlags: Int,
    val d3dFormat: Int,
    val rasterType: Int = 4,
    val compressionByte: Int = 0,
    val pixelFormat: TxdPixelFormat,
    val isSupported: Boolean,
    val unsupportedReason: String? = null,
    val decodedRgba: RawRgbaImage? = null,
    val rawMipPayloads: List<ByteArray> = emptyList(),
    val rawPalette: ByteArray? = null,
    val extensions: List<RwChunk> = emptyList()
)

data class TxdDictionary(
    val libraryId: Int,
    val libraryVersion: String,
    val deviceId: Int,
    val textures: List<TxdTextureEntry>,
    val extraExtensions: List<RwChunk> = emptyList()
)
