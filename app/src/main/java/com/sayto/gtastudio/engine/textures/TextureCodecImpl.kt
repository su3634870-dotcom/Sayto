package com.sayto.gtastudio.engine.textures

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import com.sayto.gtastudio.domain.interfaces.TextureCodec
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.renderware.txd.RawRgbaImage
import com.sayto.gtastudio.engine.renderware.txd.TxdPixelFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

class TextureCodecImpl(private val context: Context) : TextureCodec {

    private val maxPreviewCacheKb = ((Runtime.getRuntime().maxMemory() / 1024L) / 8L)
        .toInt()
        .coerceIn(4 * 1024, 24 * 1024)

    private val previewBitmapCache = object : LruCache<String, Bitmap>(maxPreviewCacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

    fun clearPreviewCache() {
        previewBitmapCache.evictAll()
    }

    override fun supportsExtension(extension: String): Boolean {
        return extension.lowercase() in SUPPORTED_IMAGE_EXTENSIONS
    }

    override suspend fun decodeDimensions(uri: Uri): OperationState<Pair<Int, Int>> {
        return withContext(Dispatchers.IO) {
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: return@withContext OperationState.Error("Cannot open image stream.")
                val decoded = decodeImageBytes(bytes, null)
                if (decoded != null) {
                    OperationState.Success(decoded.width to decoded.height)
                } else {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    if (opts.outWidth > 0 && opts.outHeight > 0) {
                        OperationState.Success(opts.outWidth to opts.outHeight)
                    } else {
                        OperationState.Error("Unable to decode image dimensions.")
                    }
                }
            } catch (e: Exception) {
                OperationState.Error(e.message ?: "Failed to inspect image dimensions.", e)
            }
        }
    }

    fun decodeUriToRawRgba(uri: Uri, extensionHint: String?): OperationState<RawRgbaImage> {
        return try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return OperationState.Error("Unable to read image file.")
            val decoded = decodeImageBytes(bytes, extensionHint)
            if (decoded != null) {
                OperationState.Success(decoded)
            } else {
                OperationState.Unsupported(extensionHint?.uppercase() ?: "Image")
            }
        } catch (e: Exception) {
            OperationState.Error(e.message ?: "Failed to decode texture file.", e)
        }
    }

    fun decodeImageBytes(bytes: ByteArray, extensionHint: String?): RawRgbaImage? {
        if (bytes.size >= 4 && bytes[0] == 'D'.code.toByte() && bytes[1] == 'D'.code.toByte() &&
            bytes[2] == 'S'.code.toByte() && bytes[3] == ' '.code.toByte()
        ) {
            return TexturePixelCodecs.decodeDds(bytes)
        }
        val ext = extensionHint?.lowercase()
        if (ext == "tga") {
            return TexturePixelCodecs.decodeTga(bytes)
        }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        if (bitmap != null) {
            return try {
                bitmapToRawRgba(bitmap)
            } finally {
                bitmap.recycle()
            }
        }
        // Fallback attempt as TGA even if extension missing
        return TexturePixelCodecs.decodeTga(bytes)
    }

    fun rawRgbaToBitmap(image: RawRgbaImage): Bitmap {
        val pixels = IntArray(image.width * image.height)
        val rgba = image.rgbaBytes
        for (i in pixels.indices) {
            val bIdx = i * 4
            val r = rgba[bIdx].toInt() and 0xFF
            val g = rgba[bIdx + 1].toInt() and 0xFF
            val b = rgba[bIdx + 2].toInt() and 0xFF
            val a = rgba[bIdx + 3].toInt() and 0xFF
            pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        return Bitmap.createBitmap(pixels, image.width, image.height, Bitmap.Config.ARGB_8888)
    }

    fun rawRgbaToPreviewBitmap(
        image: RawRgbaImage,
        cacheKey: String? = null,
        maxDimension: Int = 512
    ): Bitmap {
        if (cacheKey != null) {
            previewBitmapCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return it }
        }
        val full = rawRgbaToBitmap(image)
        val result = if (image.width > maxDimension || image.height > maxDimension) {
            val scale = maxDimension.toFloat() / max(image.width, image.height).toFloat()
            val targetW = (image.width * scale).toInt().coerceAtLeast(1)
            val targetH = (image.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(full, targetW, targetH, true).also {
                if (it !== full) full.recycle()
            }
        } else {
            full
        }
        if (cacheKey != null) {
            previewBitmapCache.put(cacheKey, result)
        }
        return result
    }

    fun bitmapToRawRgba(bitmap: Bitmap): RawRgbaImage {
        val w = bitmap.width
        val h = bitmap.height
        val argb = IntArray(w * h)
        val safeBmp = if (bitmap.config == Bitmap.Config.ARGB_8888) {
            bitmap
        } else {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        }
        safeBmp.getPixels(argb, 0, w, 0, 0, w, h)
        if (safeBmp !== bitmap) safeBmp.recycle()

        val out = ByteArray(w * h * 4)
        for (i in argb.indices) {
            val px = argb[i]
            val o = i * 4
            out[o] = ((px ushr 16) and 0xFF).toByte()
            out[o + 1] = ((px ushr 8) and 0xFF).toByte()
            out[o + 2] = (px and 0xFF).toByte()
            out[o + 3] = ((px ushr 24) and 0xFF).toByte()
        }
        return RawRgbaImage(w, h, out)
    }

    fun encodeRawRgbaToPngBytes(image: RawRgbaImage): ByteArray? {
        val bmp = rawRgbaToBitmap(image)
        return try {
            val baos = ByteArrayOutputStream()
            if (bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)) {
                baos.toByteArray()
            } else {
                null
            }
        } finally {
            bmp.recycle()
        }
    }

    companion object {
        val SUPPORTED_IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "bmp", "webp", "tga", "dds", "txd")
    }
}

object TexturePixelCodecs {

    fun decodePixelPayload(
        format: TxdPixelFormat,
        width: Int,
        height: Int,
        payload: ByteArray,
        palette: ByteArray? = null
    ): RawRgbaImage? {
        if (width <= 0 || height <= 0 || width > 8192 || height > 8192) return null
        return when (format) {
            TxdPixelFormat.RGBA8888 -> decodeRgba8888(width, height, payload, swapRb = false)
            TxdPixelFormat.BGRA8888 -> decodeRgba8888(width, height, payload, swapRb = true)
            TxdPixelFormat.RGB888 -> decodeRgb888(width, height, payload)
            TxdPixelFormat.ARGB1555 -> decodeArgb1555(width, height, payload)
            TxdPixelFormat.RGB565 -> decodeRgb565(width, height, payload)
            TxdPixelFormat.ARGB4444 -> decodeArgb4444(width, height, payload)
            TxdPixelFormat.PAL8 -> if (palette != null && palette.size >= 1024) {
                decodePal8(width, height, payload, palette)
            } else null
            TxdPixelFormat.DXT1 -> decodeDxt1(width, height, payload)
            TxdPixelFormat.DXT3 -> decodeDxt3(width, height, payload)
            TxdPixelFormat.DXT5 -> decodeDxt5(width, height, payload)
            TxdPixelFormat.UNSUPPORTED -> null
        }
    }

    fun decodeRgba8888(width: Int, height: Int, data: ByteArray, swapRb: Boolean): RawRgbaImage? {
        val needed = width * height * 4
        if (data.size < needed) return null
        val out = ByteArray(needed)
        if (!swapRb) {
            System.arraycopy(data, 0, out, 0, needed)
        } else {
            var i = 0
            while (i < needed) {
                out[i] = data[i + 2]
                out[i + 1] = data[i + 1]
                out[i + 2] = data[i]
                out[i + 3] = data[i + 3]
                i += 4
            }
        }
        return RawRgbaImage(width, height, out)
    }

    fun decodeRgb888(width: Int, height: Int, data: ByteArray): RawRgbaImage? {
        val needed = width * height * 3
        if (data.size < needed) return null
        val out = ByteArray(width * height * 4)
        var s = 0
        var d = 0
        while (s < needed) {
            out[d] = data[s + 2]
            out[d + 1] = data[s + 1]
            out[d + 2] = data[s]
            out[d + 3] = 0xFF.toByte()
            s += 3
            d += 4
        }
        return RawRgbaImage(width, height, out)
    }

    fun decodeArgb1555(width: Int, height: Int, data: ByteArray): RawRgbaImage? {
        val needed = width * height * 2
        if (data.size < needed) return null
        val out = ByteArray(width * height * 4)
        for (i in 0 until width * height) {
            val lo = data[i * 2].toInt() and 0xFF
            val hi = data[i * 2 + 1].toInt() and 0xFF
            val px = (hi shl 8) or lo
            val a = if ((px and 0x8000) != 0) 255 else 0
            val r = (((px ushr 10) and 0x1F) * 255) / 31
            val g = (((px ushr 5) and 0x1F) * 255) / 31
            val b = ((px and 0x1F) * 255) / 31
            val o = i * 4
            out[o] = r.toByte()
            out[o + 1] = g.toByte()
            out[o + 2] = b.toByte()
            out[o + 3] = a.toByte()
        }
        return RawRgbaImage(width, height, out)
    }

    fun decodeRgb565(width: Int, height: Int, data: ByteArray): RawRgbaImage? {
        val needed = width * height * 2
        if (data.size < needed) return null
        val out = ByteArray(width * height * 4)
        for (i in 0 until width * height) {
            val lo = data[i * 2].toInt() and 0xFF
            val hi = data[i * 2 + 1].toInt() and 0xFF
            val px = (hi shl 8) or lo
            val r = (((px ushr 11) and 0x1F) * 255) / 31
            val g = (((px ushr 5) and 0x3F) * 255) / 63
            val b = ((px and 0x1F) * 255) / 31
            val o = i * 4
            out[o] = r.toByte()
            out[o + 1] = g.toByte()
            out[o + 2] = b.toByte()
            out[o + 3] = 0xFF.toByte()
        }
        return RawRgbaImage(width, height, out)
    }

    fun decodeArgb4444(width: Int, height: Int, data: ByteArray): RawRgbaImage? {
        val needed = width * height * 2
        if (data.size < needed) return null
        val out = ByteArray(width * height * 4)
        for (i in 0 until width * height) {
            val lo = data[i * 2].toInt() and 0xFF
            val hi = data[i * 2 + 1].toInt() and 0xFF
            val px = (hi shl 8) or lo
            val a = ((px ushr 12) and 0x0F) * 17
            val r = ((px ushr 8) and 0x0F) * 17
            val g = ((px ushr 4) and 0x0F) * 17
            val b = (px and 0x0F) * 17
            val o = i * 4
            out[o] = r.toByte()
            out[o + 1] = g.toByte()
            out[o + 2] = b.toByte()
            out[o + 3] = a.toByte()
        }
        return RawRgbaImage(width, height, out)
    }

    fun decodePal8(width: Int, height: Int, indices: ByteArray, palette: ByteArray): RawRgbaImage? {
        val needed = width * height
        if (indices.size < needed || palette.size < 1024) return null
        val out = ByteArray(needed * 4)
        for (i in 0 until needed) {
            val palIdx = (indices[i].toInt() and 0xFF) * 4
            val o = i * 4
            out[o] = palette[palIdx]
            out[o + 1] = palette[palIdx + 1]
            out[o + 2] = palette[palIdx + 2]
            out[o + 3] = palette[palIdx + 3]
        }
        return RawRgbaImage(width, height, out)
    }

    fun decodeDxt1(width: Int, height: Int, data: ByteArray): RawRgbaImage? {
        val blocksX = max(1, (width + 3) / 4)
        val blocksY = max(1, (height + 3) / 4)
        if (data.size < blocksX * blocksY * 8) return null
        val out = ByteArray(width * height * 4)
        var offset = 0
        val colors = IntArray(4 * 4)

        for (by in 0 until blocksY) {
            for (bx in 0 until blocksX) {
                val c0 = u16(data, offset)
                val c1 = u16(data, offset + 2)
                val lut = u32(data, offset + 4)
                offset += 8

                unpackRgb565(c0, colors, 0)
                colors[3] = 255
                unpackRgb565(c1, colors, 4)
                colors[7] = 255

                if (c0 > c1) {
                    colors[8] = (2 * colors[0] + colors[4]) / 3
                    colors[9] = (2 * colors[1] + colors[5]) / 3
                    colors[10] = (2 * colors[2] + colors[6]) / 3
                    colors[11] = 255
                    colors[12] = (colors[0] + 2 * colors[4]) / 3
                    colors[13] = (colors[1] + 2 * colors[5]) / 3
                    colors[14] = (colors[2] + 2 * colors[6]) / 3
                    colors[15] = 255
                } else {
                    colors[8] = (colors[0] + colors[4]) / 2
                    colors[9] = (colors[1] + colors[5]) / 2
                    colors[10] = (colors[2] + colors[6]) / 2
                    colors[11] = 255
                    colors[12] = 0
                    colors[13] = 0
                    colors[14] = 0
                    colors[15] = 0
                }

                for (py in 0 until 4) {
                    val y = by * 4 + py
                    if (y >= height) continue
                    for (px in 0 until 4) {
                        val x = bx * 4 + px
                        if (x >= width) continue
                        val idx = ((lut ushr (2 * (py * 4 + px))) and 0x03).toInt() * 4
                        val o = (y * width + x) * 4
                        out[o] = colors[idx].toByte()
                        out[o + 1] = colors[idx + 1].toByte()
                        out[o + 2] = colors[idx + 2].toByte()
                        out[o + 3] = colors[idx + 3].toByte()
                    }
                }
            }
        }
        return RawRgbaImage(width, height, out)
    }

    fun decodeDxt3(width: Int, height: Int, data: ByteArray): RawRgbaImage? {
        val blocksX = max(1, (width + 3) / 4)
        val blocksY = max(1, (height + 3) / 4)
        if (data.size < blocksX * blocksY * 16) return null
        val out = ByteArray(width * height * 4)
        var offset = 0
        val colors = IntArray(4 * 3)

        for (by in 0 until blocksY) {
            for (bx in 0 until blocksX) {
                val alphaOffset = offset
                val colorOffset = offset + 8
                offset += 16

                val c0 = u16(data, colorOffset)
                val c1 = u16(data, colorOffset + 2)
                val lut = u32(data, colorOffset + 4)

                unpackRgb565(c0, colors, 0)
                unpackRgb565(c1, colors, 3)
                colors[6] = (2 * colors[0] + colors[3]) / 3
                colors[7] = (2 * colors[1] + colors[4]) / 3
                colors[8] = (2 * colors[2] + colors[5]) / 3
                colors[9] = (colors[0] + 2 * colors[3]) / 3
                colors[10] = (colors[1] + 2 * colors[4]) / 3
                colors[11] = (colors[2] + 2 * colors[5]) / 3

                for (py in 0 until 4) {
                    val y = by * 4 + py
                    val rowAlphaLo = data[alphaOffset + py * 2].toInt() and 0xFF
                    val rowAlphaHi = data[alphaOffset + py * 2 + 1].toInt() and 0xFF
                    val rowAlpha = (rowAlphaHi shl 8) or rowAlphaLo
                    if (y >= height) continue
                    for (px in 0 until 4) {
                        val x = bx * 4 + px
                        if (x >= width) continue
                        val idx = ((lut ushr (2 * (py * 4 + px))) and 0x03).toInt() * 3
                        val a4 = (rowAlpha ushr (px * 4)) and 0x0F
                        val o = (y * width + x) * 4
                        out[o] = colors[idx].toByte()
                        out[o + 1] = colors[idx + 1].toByte()
                        out[o + 2] = colors[idx + 2].toByte()
                        out[o + 3] = (a4 * 17).toByte()
                    }
                }
            }
        }
        return RawRgbaImage(width, height, out)
    }

    fun decodeDxt5(width: Int, height: Int, data: ByteArray): RawRgbaImage? {
        val blocksX = max(1, (width + 3) / 4)
        val blocksY = max(1, (height + 3) / 4)
        if (data.size < blocksX * blocksY * 16) return null
        val out = ByteArray(width * height * 4)
        var offset = 0
        val colors = IntArray(4 * 3)
        val alphas = IntArray(8)

        for (by in 0 until blocksY) {
            for (bx in 0 until blocksX) {
                val a0 = data[offset].toInt() and 0xFF
                val a1 = data[offset + 1].toInt() and 0xFF
                var aBits = 0L
                for (k in 0 until 6) {
                    aBits = aBits or ((data[offset + 2 + k].toLong() and 0xFFL) shl (8 * k))
                }
                alphas[0] = a0
                alphas[1] = a1
                if (a0 > a1) {
                    for (i in 1..6) alphas[i + 1] = ((7 - i) * a0 + i * a1) / 7
                } else {
                    for (i in 1..4) alphas[i + 1] = ((5 - i) * a0 + i * a1) / 5
                    alphas[6] = 0
                    alphas[7] = 255
                }

                val colorOffset = offset + 8
                offset += 16
                val c0 = u16(data, colorOffset)
                val c1 = u16(data, colorOffset + 2)
                val lut = u32(data, colorOffset + 4)

                unpackRgb565(c0, colors, 0)
                unpackRgb565(c1, colors, 3)
                colors[6] = (2 * colors[0] + colors[3]) / 3
                colors[7] = (2 * colors[1] + colors[4]) / 3
                colors[8] = (2 * colors[2] + colors[5]) / 3
                colors[9] = (colors[0] + 2 * colors[3]) / 3
                colors[10] = (colors[1] + 2 * colors[4]) / 3
                colors[11] = (colors[2] + 2 * colors[5]) / 3

                for (py in 0 until 4) {
                    val y = by * 4 + py
                    if (y >= height) continue
                    for (px in 0 until 4) {
                        val x = bx * 4 + px
                        if (x >= width) continue
                        val pixelIdx = py * 4 + px
                        val cIdx = ((lut ushr (2 * pixelIdx)) and 0x03).toInt() * 3
                        val aIdx = ((aBits ushr (3 * pixelIdx)) and 0x07L).toInt()
                        val o = (y * width + x) * 4
                        out[o] = colors[cIdx].toByte()
                        out[o + 1] = colors[cIdx + 1].toByte()
                        out[o + 2] = colors[cIdx + 2].toByte()
                        out[o + 3] = alphas[aIdx].toByte()
                    }
                }
            }
        }
        return RawRgbaImage(width, height, out)
    }

    fun encodeDxt1(image: RawRgbaImage): ByteArray {
        val blocksX = max(1, (image.width + 3) / 4)
        val blocksY = max(1, (image.height + 3) / 4)
        val out = ByteArray(blocksX * blocksY * 8)
        var pos = 0

        for (by in 0 until blocksY) {
            for (bx in 0 until blocksX) {
                pos = writeColorBlock(image, bx, by, out, pos)
            }
        }
        return out
    }

    fun encodeDxt5(image: RawRgbaImage): ByteArray {
        val blocksX = max(1, (image.width + 3) / 4)
        val blocksY = max(1, (image.height + 3) / 4)
        val out = ByteArray(blocksX * blocksY * 16)
        var pos = 0

        for (by in 0 until blocksY) {
            for (bx in 0 until blocksX) {
                // Alpha block
                var minA = 255
                var maxA = 0
                val blockAlphas = IntArray(16)
                for (py in 0 until 4) {
                    val y = min(image.height - 1, by * 4 + py)
                    for (px in 0 until 4) {
                        val x = min(image.width - 1, bx * 4 + px)
                        val a = image.rgbaBytes[(y * image.width + x) * 4 + 3].toInt() and 0xFF
                        blockAlphas[py * 4 + px] = a
                        if (a < minA) minA = a
                        if (a > maxA) maxA = a
                    }
                }
                out[pos] = maxA.toByte()
                out[pos + 1] = minA.toByte()
                var aBits = 0L
                val range = (maxA - minA).coerceAtLeast(1)
                val palette = IntArray(8)
                palette[0] = maxA
                palette[1] = minA
                for (i in 1..6) palette[i + 1] = ((7 - i) * maxA + i * minA) / 7
                for (i in 0 until 16) {
                    val a = blockAlphas[i]
                    var bestIdx = 0
                    var bestDist = Int.MAX_VALUE
                    for (k in 0 until 8) {
                        val d = kotlin.math.abs(a - palette[k])
                        if (d < bestDist) {
                            bestDist = d
                            bestIdx = k
                        }
                    }
                    aBits = aBits or (bestIdx.toLong() shl (3 * i))
                }
                for (k in 0 until 6) {
                    out[pos + 2 + k] = ((aBits ushr (8 * k)) and 0xFFL).toByte()
                }
                pos += 8
                // Color block
                pos = writeColorBlock(image, bx, by, out, pos)
            }
        }
        return out
    }

    private fun writeColorBlock(image: RawRgbaImage, bx: Int, by: Int, out: ByteArray, offset: Int): Int {
        var minR = 255
        var minG = 255
        var minB = 255
        var maxR = 0
        var maxG = 0
        var maxB = 0
        val blockRgb = IntArray(16 * 3)

        for (py in 0 until 4) {
            val y = min(image.height - 1, by * 4 + py)
            for (px in 0 until 4) {
                val x = min(image.width - 1, bx * 4 + px)
                val src = (y * image.width + x) * 4
                val r = image.rgbaBytes[src].toInt() and 0xFF
                val g = image.rgbaBytes[src + 1].toInt() and 0xFF
                val b = image.rgbaBytes[src + 2].toInt() and 0xFF
                val i = (py * 4 + px) * 3
                blockRgb[i] = r
                blockRgb[i + 1] = g
                blockRgb[i + 2] = b
                if (r < minR) minR = r
                if (g < minG) minG = g
                if (b < minB) minB = b
                if (r > maxR) maxR = r
                if (g > maxG) maxG = g
                if (b > maxB) maxB = b
            }
        }

        var c0 = packRgb565(maxR, maxG, maxB)
        var c1 = packRgb565(minR, minG, minB)
        if (c0 < c1) {
            val tmp = c0
            c0 = c1
            c1 = tmp
        }
        if (c0 == c1) {
            out[offset] = (c0 and 0xFF).toByte()
            out[offset + 1] = ((c0 ushr 8) and 0xFF).toByte()
            out[offset + 2] = (c1 and 0xFF).toByte()
            out[offset + 3] = ((c1 ushr 8) and 0xFF).toByte()
            out[offset + 4] = 0
            out[offset + 5] = 0
            out[offset + 6] = 0
            out[offset + 7] = 0
            return offset + 8
        }

        val pal = IntArray(4 * 3)
        unpackRgb565(c0, pal, 0)
        unpackRgb565(c1, pal, 3)
        pal[6] = (2 * pal[0] + pal[3]) / 3
        pal[7] = (2 * pal[1] + pal[4]) / 3
        pal[8] = (2 * pal[2] + pal[5]) / 3
        pal[9] = (pal[0] + 2 * pal[3]) / 3
        pal[10] = (pal[1] + 2 * pal[4]) / 3
        pal[11] = (pal[2] + 2 * pal[5]) / 3

        var lut = 0
        for (i in 0 until 16) {
            val r = blockRgb[i * 3]
            val g = blockRgb[i * 3 + 1]
            val b = blockRgb[i * 3 + 2]
            var bestIdx = 0
            var bestDist = Int.MAX_VALUE
            for (k in 0 until 4) {
                val dr = r - pal[k * 3]
                val dg = g - pal[k * 3 + 1]
                val db = b - pal[k * 3 + 2]
                val dist = dr * dr + dg * dg + db * db
                if (dist < bestDist) {
                    bestDist = dist
                    bestIdx = k
                }
            }
            lut = lut or (bestIdx shl (2 * i))
        }

        out[offset] = (c0 and 0xFF).toByte()
        out[offset + 1] = ((c0 ushr 8) and 0xFF).toByte()
        out[offset + 2] = (c1 and 0xFF).toByte()
        out[offset + 3] = ((c1 ushr 8) and 0xFF).toByte()
        out[offset + 4] = (lut and 0xFF).toByte()
        out[offset + 5] = ((lut ushr 8) and 0xFF).toByte()
        out[offset + 6] = ((lut ushr 16) and 0xFF).toByte()
        out[offset + 7] = ((lut ushr 24) and 0xFF).toByte()
        return offset + 8
    }

    fun decodeTga(bytes: ByteArray): RawRgbaImage? {
        if (bytes.size < 18) return null
        val idLen = bytes[0].toInt() and 0xFF
        val colorMapType = bytes[1].toInt() and 0xFF
        val imageType = bytes[2].toInt() and 0xFF
        val colorMapLen = u16(bytes, 5)
        val colorMapEntryBits = bytes[7].toInt() and 0xFF
        val width = u16(bytes, 12)
        val height = u16(bytes, 14)
        val bpp = bytes[16].toInt() and 0xFF
        val descriptor = bytes[17].toInt() and 0xFF

        if (colorMapType != 0 || width <= 0 || height <= 0 || width > 8192 || height > 8192) return null
        if (imageType != 2 && imageType != 10) return null
        if (bpp != 24 && bpp != 32) return null

        val bytesPerPixel = bpp / 8
        val colorMapBytes = if (colorMapType == 1) colorMapLen * ((colorMapEntryBits + 7) / 8) else 0
        var src = 18 + idLen + colorMapBytes
        if (src >= bytes.size) return null

        val pixelCount = width * height
        val raw = ByteArray(pixelCount * 4)

        if (imageType == 2) {
            if (src + pixelCount * bytesPerPixel > bytes.size) return null
            for (i in 0 until pixelCount) {
                raw[i * 4] = bytes[src + 2]
                raw[i * 4 + 1] = bytes[src + 1]
                raw[i * 4 + 2] = bytes[src]
                raw[i * 4 + 3] = if (bytesPerPixel == 4) bytes[src + 3] else 0xFF.toByte()
                src += bytesPerPixel
            }
        } else {
            var px = 0
            while (px < pixelCount && src < bytes.size) {
                val hdr = bytes[src++].toInt() and 0xFF
                val count = (hdr and 0x7F) + 1
                if ((hdr and 0x80) != 0) {
                    if (src + bytesPerPixel > bytes.size) break
                    val b = bytes[src]
                    val g = bytes[src + 1]
                    val r = bytes[src + 2]
                    val a = if (bytesPerPixel == 4) bytes[src + 3] else 0xFF.toByte()
                    src += bytesPerPixel
                    for (k in 0 until count) {
                        if (px >= pixelCount) break
                        raw[px * 4] = r
                        raw[px * 4 + 1] = g
                        raw[px * 4 + 2] = b
                        raw[px * 4 + 3] = a
                        px++
                    }
                } else {
                    for (k in 0 until count) {
                        if (px >= pixelCount || src + bytesPerPixel > bytes.size) break
                        raw[px * 4] = bytes[src + 2]
                        raw[px * 4 + 1] = bytes[src + 1]
                        raw[px * 4 + 2] = bytes[src]
                        raw[px * 4 + 3] = if (bytesPerPixel == 4) bytes[src + 3] else 0xFF.toByte()
                        src += bytesPerPixel
                        px++
                    }
                }
            }
        }

        // Bottom-left origin by default unless bit 5 of descriptor is set
        val topOrigin = (descriptor and 0x20) != 0
        if (!topOrigin) {
            val flipped = ByteArray(raw.size)
            val rowBytes = width * 4
            for (y in 0 until height) {
                val srcRow = (height - 1 - y) * rowBytes
                val dstRow = y * rowBytes
                System.arraycopy(raw, srcRow, flipped, dstRow, rowBytes)
            }
            return RawRgbaImage(width, height, flipped)
        }
        return RawRgbaImage(width, height, raw)
    }

    fun encodeTga(image: RawRgbaImage): ByteArray {
        val out = ByteArray(18 + image.width * image.height * 4)
        out[2] = 2 // Uncompressed true-color
        out[12] = (image.width and 0xFF).toByte()
        out[13] = ((image.width ushr 8) and 0xFF).toByte()
        out[14] = (image.height and 0xFF).toByte()
        out[15] = ((image.height ushr 8) and 0xFF).toByte()
        out[16] = 32
        out[17] = 0x28 // Top-left origin + 8 alpha bits
        var dst = 18
        var src = 0
        while (src + 3 < image.rgbaBytes.size) {
            out[dst] = image.rgbaBytes[src + 2]
            out[dst + 1] = image.rgbaBytes[src + 1]
            out[dst + 2] = image.rgbaBytes[src]
            out[dst + 3] = image.rgbaBytes[src + 3]
            dst += 4
            src += 4
        }
        return out
    }

    fun decodeDds(bytes: ByteArray): RawRgbaImage? {
        if (bytes.size < 128) return null
        if (bytes[0] != 'D'.code.toByte() || bytes[1] != 'D'.code.toByte() ||
            bytes[2] != 'S'.code.toByte() || bytes[3] != ' '.code.toByte()
        ) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val headerSize = buf.getInt(4)
        if (headerSize != 124) return null
        val height = buf.getInt(12)
        val width = buf.getInt(16)
        if (width <= 0 || height <= 0 || width > 8192 || height > 8192) return null

        val pfFlags = buf.getInt(80)
        val fourCc = buf.getInt(84)
        val rgbBitCount = buf.getInt(88)
        val rMask = buf.getInt(92)
        val payload = bytes.copyOfRange(128, bytes.size)

        return if ((pfFlags and 0x04) != 0) {
            when (fourCc) {
                0x31545844 -> decodeDxt1(width, height, payload)
                0x33545844 -> decodeDxt3(width, height, payload)
                0x35545844 -> decodeDxt5(width, height, payload)
                else -> null
            }
        } else if (rgbBitCount == 32) {
            val isRgba = rMask == 0x000000FF
            decodeRgba8888(width, height, payload, swapRb = !isRgba)
        } else if (rgbBitCount == 24) {
            decodeRgb888(width, height, payload)
        } else {
            null
        }
    }

    fun encodeDds(image: RawRgbaImage, format: TxdPixelFormat = TxdPixelFormat.DXT5): ByteArray {
        val header = ByteBuffer.allocate(128).order(ByteOrder.LITTLE_ENDIAN)
        header.put('D'.code.toByte()).put('D'.code.toByte()).put('S'.code.toByte()).put(' '.code.toByte())
        header.putInt(124) // dwSize
        val useCompressed = format == TxdPixelFormat.DXT1 || format == TxdPixelFormat.DXT5
        header.putInt(0x1007 or if (useCompressed) 0x80000 else 0x8) // flags
        header.putInt(image.height)
        header.putInt(image.width)
        val payload = when (format) {
            TxdPixelFormat.DXT1 -> encodeDxt1(image)
            TxdPixelFormat.DXT5 -> encodeDxt5(image)
            else -> image.rgbaBytes
        }
        header.putInt(payload.size)
        header.putInt(0) // depth
        header.putInt(1) // mipMapCount
        repeat(11) { header.putInt(0) } // reserved1
        // DDPIXELFORMAT (32 bytes starting at 76)
        header.putInt(32)
        if (useCompressed) {
            header.putInt(0x04) // DDPF_FOURCC
            header.putInt(if (format == TxdPixelFormat.DXT1) 0x31545844 else 0x35545844)
            header.putInt(0); header.putInt(0); header.putInt(0); header.putInt(0); header.putInt(0)
        } else {
            header.putInt(0x41) // DDPF_RGB | DDPF_ALPHAPIXELS
            header.putInt(0)
            header.putInt(32)
            header.putInt(0x000000FF)
            header.putInt(0x0000FF00)
            header.putInt(0x00FF0000)
            header.putInt(0xFF000000.toInt())
        }
        header.putInt(0x1000) // DDSCAPS_TEXTURE
        repeat(4) { header.putInt(0) }
        return header.array() + payload
    }

    private fun unpackRgb565(c: Int, out: IntArray, idx: Int) {
        val r = ((c ushr 11) and 0x1F)
        val g = ((c ushr 5) and 0x3F)
        val b = (c and 0x1F)
        out[idx] = (r shl 3) or (r ushr 2)
        out[idx + 1] = (g shl 2) or (g ushr 4)
        out[idx + 2] = (b shl 3) or (b ushr 2)
    }

    private fun packRgb565(r: Int, g: Int, b: Int): Int {
        return ((r shr 3) shl 11) or ((g shr 2) shl 5) or (b shr 3)
    }

    private fun u16(b: ByteArray, offset: Int): Int =
        (b[offset].toInt() and 0xFF) or ((b[offset + 1].toInt() and 0xFF) shl 8)

    private fun u32(b: ByteArray, offset: Int): Long =
        (b[offset].toLong() and 0xFFL) or
            ((b[offset + 1].toLong() and 0xFFL) shl 8) or
            ((b[offset + 2].toLong() and 0xFFL) shl 16) or
            ((b[offset + 3].toLong() and 0xFFL) shl 24)
}
