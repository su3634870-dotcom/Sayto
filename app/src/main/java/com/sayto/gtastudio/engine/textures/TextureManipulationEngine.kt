package com.sayto.gtastudio.engine.textures

import com.sayto.gtastudio.engine.renderware.txd.RawRgbaImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

data class TextureAdjustmentParams(
    val brightness: Float = 0f,     // -0.5f..0.5f
    val contrast: Float = 1f,       // 0.5f..2.0f
    val alphaScale: Float = 1f,     // 0.1f..1.0f
    val tintColorArgb: Int = 0xFFFFFFFF.toInt(),
    val tintStrength: Float = 0f    // 0f..1.0f
)

object TextureManipulationEngine {

    suspend fun applyAdjustments(
        source: RawRgbaImage,
        params: TextureAdjustmentParams
    ): RawRgbaImage = withContext(Dispatchers.Default) {
        val out = source.rgbaBytes.copyOf()
        val brightOffset = params.brightness.coerceIn(-1f, 1f) * 255f
        val contrast = params.contrast.coerceIn(0.2f, 2.5f)
        val alphaScale = params.alphaScale.coerceIn(0f, 1f)
        val tintStr = params.tintStrength.coerceIn(0f, 1f)
        val tr = (params.tintColorArgb ushr 16) and 0xFF
        val tg = (params.tintColorArgb ushr 8) and 0xFF
        val tb = params.tintColorArgb and 0xFF

        var i = 0
        while (i + 3 < out.size) {
            var r = (out[i].toInt() and 0xFF).toFloat()
            var g = (out[i + 1].toInt() and 0xFF).toFloat()
            var b = (out[i + 2].toInt() and 0xFF).toFloat()
            val a = (out[i + 3].toInt() and 0xFF).toFloat()

            r = (r - 128f) * contrast + 128f + brightOffset
            g = (g - 128f) * contrast + 128f + brightOffset
            b = (b - 128f) * contrast + 128f + brightOffset

            if (tintStr > 0.001f) {
                val inv = 1f - tintStr
                r = r * inv + ((r * tr) / 255f) * tintStr
                g = g * inv + ((g * tg) / 255f) * tintStr
                b = b * inv + ((b * tb) / 255f) * tintStr
            }

            out[i] = r.roundToInt().coerceIn(0, 255).toByte()
            out[i + 1] = g.roundToInt().coerceIn(0, 255).toByte()
            out[i + 2] = b.roundToInt().coerceIn(0, 255).toByte()
            out[i + 3] = (a * alphaScale).roundToInt().coerceIn(0, 255).toByte()
            i += 4
        }
        RawRgbaImage(source.width, source.height, out)
    }

    suspend fun resizeBilinear(
        source: RawRgbaImage,
        targetWidth: Int,
        targetHeight: Int
    ): RawRgbaImage = withContext(Dispatchers.Default) {
        val dstW = targetWidth.coerceIn(4, 2048)
        val dstH = targetHeight.coerceIn(4, 2048)
        if (dstW == source.width && dstH == source.height) return@withContext source

        val out = ByteArray(dstW * dstH * 4)
        val src = source.rgbaBytes
        val xRatio = if (dstW > 1) (source.width - 1).toFloat() / (dstW - 1) else 0f
        val yRatio = if (dstH > 1) (source.height - 1).toFloat() / (dstH - 1) else 0f

        for (y in 0 until dstH) {
            val fy = y * yRatio
            val y0 = fy.toInt().coerceIn(0, source.height - 1)
            val y1 = (y0 + 1).coerceIn(0, source.height - 1)
            val wy = fy - y0

            for (x in 0 until dstW) {
                val fx = x * xRatio
                val x0 = fx.toInt().coerceIn(0, source.width - 1)
                val x1 = (x0 + 1).coerceIn(0, source.width - 1)
                val wx = fx - x0

                val i00 = (y0 * source.width + x0) * 4
                val i10 = (y0 * source.width + x1) * 4
                val i01 = (y1 * source.width + x0) * 4
                val i11 = (y1 * source.width + x1) * 4
                val dstIdx = (y * dstW + x) * 4

                for (c in 0 until 4) {
                    val v00 = src[i00 + c].toInt() and 0xFF
                    val v10 = src[i10 + c].toInt() and 0xFF
                    val v01 = src[i01 + c].toInt() and 0xFF
                    val v11 = src[i11 + c].toInt() and 0xFF
                    val top = v00 * (1f - wx) + v10 * wx
                    val bot = v01 * (1f - wx) + v11 * wx
                    out[dstIdx + c] = (top * (1f - wy) + bot * wy).roundToInt().coerceIn(0, 255).toByte()
                }
            }
        }
        RawRgbaImage(dstW, dstH, out)
    }

    suspend fun cropNormalized(
        source: RawRgbaImage,
        leftNorm: Float,
        topNorm: Float,
        rightNorm: Float,
        bottomNorm: Float
    ): RawRgbaImage = withContext(Dispatchers.Default) {
        val l = leftNorm.coerceIn(0f, 0.9f)
        val t = topNorm.coerceIn(0f, 0.9f)
        val r = rightNorm.coerceIn(l + 0.05f, 1f)
        val b = bottomNorm.coerceIn(t + 0.05f, 1f)

        val startX = (l * source.width).roundToInt().coerceIn(0, source.width - 4)
        val startY = (t * source.height).roundToInt().coerceIn(0, source.height - 4)
        val endX = (r * source.width).roundToInt().coerceIn(startX + 4, source.width)
        val endY = (b * source.height).roundToInt().coerceIn(startY + 4, source.height)
        val dstW = endX - startX
        val dstH = endY - startY

        val out = ByteArray(dstW * dstH * 4)
        for (row in 0 until dstH) {
            val srcOffset = ((startY + row) * source.width + startX) * 4
            val dstOffset = row * dstW * 4
            System.arraycopy(source.rgbaBytes, srcOffset, out, dstOffset, dstW * 4)
        }
        RawRgbaImage(dstW, dstH, out)
    }
}
