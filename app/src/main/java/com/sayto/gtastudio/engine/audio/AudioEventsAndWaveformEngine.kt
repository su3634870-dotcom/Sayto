package com.sayto.gtastudio.engine.audio

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

data class AudioEventReference(
    val id: String,
    val name: String,
    val category: String,
    val rawLine: String
)

data class WavWaveformAnalysis(
    val sampleRateHz: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val rmsNormalized: Float,
    val peakNormalized: Float,
    val peaks64: List<Float>
)

object AudioEventsAndWaveformEngine {

    fun parseAudioEventsText(content: String): List<AudioEventReference> {
        val results = mutableListOf<AudioEventReference>()
        var currentSection = "GENERAL"
        content.lineSequence().forEach { line ->
            val clean = line.substringBefore(';').substringBefore('#').trim()
            if (clean.isEmpty()) return@forEach
            val tokens = clean.split(Regex("\\s+"))
            if (tokens.size == 1 && !tokens[0].all { it.isDigit() }) {
                currentSection = tokens[0].uppercase()
                return@forEach
            }
            val firstNum = tokens[0].toIntOrNull()
            if (firstNum != null && tokens.size >= 2) {
                results += AudioEventReference(
                    id = firstNum.toString(),
                    name = tokens[1],
                    category = currentSection,
                    rawLine = clean
                )
            } else if (tokens.size >= 2) {
                val secondNum = tokens[1].toIntOrNull()
                if (secondNum != null) {
                    results += AudioEventReference(
                        id = secondNum.toString(),
                        name = tokens[0],
                        category = currentSection,
                        rawLine = clean
                    )
                }
            }
        }
        return results
    }

    suspend fun sampleWavWaveform(
        context: Context,
        uri: Uri,
        bucketCount: Int = 64
    ): WavWaveformAnalysis? = withContext(Dispatchers.IO) {
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val maxRead = 2 * 1024 * 1024
                val buf = ByteArray(maxRead)
                var total = 0
                while (total < maxRead) {
                    val r = stream.read(buf, total, maxRead - total)
                    if (r <= 0) break
                    total += r
                }
                buf.copyOf(total)
            }
        }.getOrNull() ?: return@withContext null

        analyzeWavBytes(bytes, bucketCount)
    }

    fun analyzeWavBytes(bytes: ByteArray, bucketCount: Int = 64): WavWaveformAnalysis? {
        if (bytes.size < 44) return null
        val riff = String(bytes, 0, 4, Charsets.US_ASCII)
        val wave = String(bytes, 8, 4, Charsets.US_ASCII)
        if (riff != "RIFF" || wave != "WAVE") return null

        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12
        var channels = 2
        var sampleRate = 44100
        var bitsPerSample = 16
        var dataOffset = -1
        var dataSize = 0

        while (pos + 8 <= bytes.size) {
            val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = bb.getInt(pos + 4).coerceAtLeast(0)
            val bodyStart = pos + 8
            if (chunkId == "fmt " && bodyStart + 16 <= bytes.size) {
                channels = bb.getShort(bodyStart + 2).toInt() and 0xFFFF
                sampleRate = bb.getInt(bodyStart + 4)
                bitsPerSample = bb.getShort(bodyStart + 14).toInt() and 0xFFFF
            } else if (chunkId == "data") {
                dataOffset = bodyStart
                dataSize = chunkSize.coerceAtMost(bytes.size - bodyStart)
                break
            }
            val padded = chunkSize + (chunkSize and 1)
            pos = bodyStart + padded
        }

        if (dataOffset < 0 || dataSize < 4 || bitsPerSample != 16) return null
        val sampleCount = dataSize / 2
        val safeBuckets = bucketCount.coerceIn(8, 128)
        val step = (sampleCount / safeBuckets).coerceAtLeast(1)
        val peaks = MutableList(safeBuckets) { 0f }
        var sumSq = 0.0
        var globalPeak = 0f

        for (b in 0 until safeBuckets) {
            val sStart = b * step
            val sEnd = ((b + 1) * step).coerceAtMost(sampleCount)
            var bucketPeak = 0f
            val stride = ((sEnd - sStart) / 64).coerceAtLeast(1)
            var s = sStart
            while (s < sEnd) {
                val sample = abs(bb.getShort(dataOffset + s * 2).toFloat() / 32768f)
                if (sample > bucketPeak) bucketPeak = sample
                if (sample > globalPeak) globalPeak = sample
                sumSq += (sample * sample).toDouble()
                s += stride
            }
            peaks[b] = bucketPeak.coerceIn(0f, 1f)
        }
        val rms = sqrt((sumSq / sampleCount.coerceAtLeast(1))).toFloat().coerceIn(0f, 1f)
        return WavWaveformAnalysis(
            sampleRateHz = sampleRate,
            channels = channels,
            bitsPerSample = bitsPerSample,
            rmsNormalized = rms,
            peakNormalized = globalPeak.coerceIn(0f, 1f),
            peaks64 = peaks
        )
    }
}
