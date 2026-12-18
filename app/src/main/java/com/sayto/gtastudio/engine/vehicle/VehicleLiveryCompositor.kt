package com.sayto.gtastudio.engine.vehicle

import com.sayto.gtastudio.engine.renderware.txd.RawRgbaImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Composites PNG/JPG decal or livery overlays onto vehicle TXD textures using real RGBA blending.
 */
object VehicleLiveryCompositor {

    data class DecalPlacement(
        val offsetXNorm: Float = 0.5f,
        val offsetYNorm: Float = 0.5f,
        val scale: Float = 0.5f,
        val opacity: Float = 1.0f
    )

    suspend fun compositeDecal(
        base: RawRgbaImage,
        decal: RawRgbaImage,
        placement: DecalPlacement
    ): RawRgbaImage = withContext(Dispatchers.Default) {
        val out = base.rgbaBytes.copyOf()
        val targetW = (base.width * placement.scale.coerceIn(0.05f, 2.5f)).roundToInt().coerceAtLeast(4)
        val aspect = decal.height.toFloat() / decal.width.coerceAtLeast(1).toFloat()
        val targetH = (targetW * aspect).roundToInt().coerceAtLeast(4)

        val centerX = (placement.offsetXNorm.coerceIn(0f, 1f) * base.width).roundToInt()
        val centerY = (placement.offsetYNorm.coerceIn(0f, 1f) * base.height).roundToInt()
        val startX = centerX - targetW / 2
        val startY = centerY - targetH / 2
        val opacity = placement.opacity.coerceIn(0f, 1f)

        for (dy in 0 until targetH) {
            val destY = startY + dy
            if (destY !in 0 until base.height) continue
            val srcY = ((dy.toFloat() / targetH.toFloat()) * decal.height).toInt().coerceIn(0, decal.height - 1)

            for (dx in 0 until targetW) {
                val destX = startX + dx
                if (destX !in 0 until base.width) continue
                val srcX = ((dx.toFloat() / targetW.toFloat()) * decal.width).toInt().coerceIn(0, decal.width - 1)

                val sIdx = (srcY * decal.width + srcX) * 4
                val dIdx = (destY * base.width + destX) * 4

                val sr = decal.rgbaBytes[sIdx].toInt() and 0xFF
                val sg = decal.rgbaBytes[sIdx + 1].toInt() and 0xFF
                val sb = decal.rgbaBytes[sIdx + 2].toInt() and 0xFF
                val sa = ((decal.rgbaBytes[sIdx + 3].toInt() and 0xFF) / 255f) * opacity
                if (sa <= 0.002f) continue

                val dr = out[dIdx].toInt() and 0xFF
                val dg = out[dIdx + 1].toInt() and 0xFF
                val db = out[dIdx + 2].toInt() and 0xFF
                val da = (out[dIdx + 3].toInt() and 0xFF) / 255f

                val invA = 1f - sa
                val rr = (sr * sa + dr * invA).roundToInt().coerceIn(0, 255)
                val rg = (sg * sa + dg * invA).roundToInt().coerceIn(0, 255)
                val rb = (sb * sa + db * invA).roundToInt().coerceIn(0, 255)
                val ra = ((sa + da * invA) * 255f).roundToInt().coerceIn(0, 255)

                out[dIdx] = rr.toByte()
                out[dIdx + 1] = rg.toByte()
                out[dIdx + 2] = rb.toByte()
                out[dIdx + 3] = ra.toByte()
            }
        }
        RawRgbaImage(base.width, base.height, out)
    }

    fun applyTintColor(base: RawRgbaImage, colorArgb: Int, strength: Float): RawRgbaImage {
        val out = base.rgbaBytes.copyOf()
        val tr = (colorArgb ushr 16) and 0xFF
        val tg = (colorArgb ushr 8) and 0xFF
        val tb = colorArgb and 0xFF
        val alpha = strength.coerceIn(0f, 1f)
        val inv = 1f - alpha
        var i = 0
        while (i + 3 < out.size) {
            val r = out[i].toInt() and 0xFF
            val g = out[i + 1].toInt() and 0xFF
            val b = out[i + 2].toInt() and 0xFF
            out[i] = (r * inv + ((r * tr) / 255f) * alpha).roundToInt().coerceIn(0, 255).toByte()
            out[i + 1] = (g * inv + ((g * tg) / 255f) * alpha).roundToInt().coerceIn(0, 255).toByte()
            out[i + 2] = (b * inv + ((b * tb) / 255f) * alpha).roundToInt().coerceIn(0, 255).toByte()
            i += 4
        }
        return RawRgbaImage(base.width, base.height, out)
    }
}
