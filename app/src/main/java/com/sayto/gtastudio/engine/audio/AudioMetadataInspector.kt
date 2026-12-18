package com.sayto.gtastudio.engine.audio

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.sayto.gtastudio.core.constants.AppConstants
import com.sayto.gtastudio.domain.interfaces.AudioCodec
import com.sayto.gtastudio.domain.models.OperationState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class AudioTechnicalMetadata(
    val fileName: String,
    val extension: String,
    val mimeType: String,
    val sampleRateHz: Int,
    val channelCount: Int,
    val bitrateBps: Int,
    val durationMillis: Long,
    val isPlayableNative: Boolean,
    val isValidAudio: Boolean,
    val validationNote: String
)

class AudioMetadataInspector(private val context: Context) : AudioCodec {

    override fun supportsNativePlayback(extension: String): Boolean {
        return extension.lowercase() in AppConstants.SUPPORTED_AUDIO_EXTENSIONS
    }

    override fun supportsGtaBankFormat(extension: String): Boolean {
        return extension.lowercase() in AppConstants.PLANNED_AUDIO_EXTENSIONS
    }

    suspend fun inspectAudio(
        uri: Uri,
        fileName: String,
        extension: String
    ): OperationState<AudioTechnicalMetadata> = withContext(Dispatchers.IO) {
        val ext = extension.lowercase()

        // Try direct WAV RIFF header parsing first if extension is wav
        if (ext == "wav") {
            val wavMeta = parseWavHeader(uri, fileName)
            if (wavMeta != null) {
                return@withContext OperationState.Success(wavMeta)
            }
        }

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    val sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    } else 0
                    val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    } else 0
                    val bitrate = if (format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                        format.getInteger(MediaFormat.KEY_BIT_RATE)
                    } else 0
                    val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                        format.getLong(MediaFormat.KEY_DURATION)
                    } else 0L

                    return@withContext OperationState.Success(
                        AudioTechnicalMetadata(
                            fileName = fileName,
                            extension = ext,
                            mimeType = mime,
                            sampleRateHz = sampleRate,
                            channelCount = channels,
                            bitrateBps = bitrate,
                            durationMillis = (durationUs / 1000L).coerceAtLeast(0L),
                            isPlayableNative = true,
                            isValidAudio = sampleRate > 0 && channels > 0,
                            validationNote = if (sampleRate > 0) "Valid audio stream ($mime)" else "Missing sample rate"
                        )
                    )
                }
            }
            OperationState.Error("No audio track found in $fileName.")
        } catch (e: Exception) {
            OperationState.Error(e.message ?: "Failed to inspect audio metadata for $fileName.", e)
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun parseWavHeader(uri: Uri, fileName: String): AudioTechnicalMetadata? {
        return runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                val buf = ByteArray(64)
                val n = stream.read(buf)
                if (n < 44) return null
                buf.copyOf(n)
            } ?: return null

            parseWavHeaderBytes(bytes, fileName)
        }.getOrNull()
    }

    fun parseWavHeaderBytes(bytes: ByteArray, fileName: String): AudioTechnicalMetadata? {
        if (bytes.size < 44) return null
        val riff = String(bytes, 0, 4, Charsets.US_ASCII)
        val wave = String(bytes, 8, 4, Charsets.US_ASCII)
        if (riff != "RIFF" || wave != "WAVE") return null

        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val audioFormat = bb.getShort(20).toInt() and 0xFFFF
        val channels = bb.getShort(22).toInt() and 0xFFFF
        val sampleRate = bb.getInt(24)
        val byteRate = bb.getInt(28)
        val bitsPerSample = bb.getShort(34).toInt() and 0xFFFF
        val dataSize = bb.getInt(40).toLong() and 0xFFFFFFFFL
        val durationMs = if (byteRate > 0) (dataSize * 1000L) / byteRate else 0L

        return AudioTechnicalMetadata(
            fileName = fileName,
            extension = "wav",
            mimeType = "audio/wav (PCM fmt=$audioFormat, ${bitsPerSample}-bit)",
            sampleRateHz = sampleRate,
            channelCount = channels,
            bitrateBps = byteRate * 8,
            durationMillis = durationMs,
            isPlayableNative = audioFormat == 1 || audioFormat == 3,
            isValidAudio = channels > 0 && sampleRate > 0,
            validationNote = if (audioFormat == 1) "Valid RIFF PCM WAV" else "RIFF WAV (codec $audioFormat)"
        )
    }
}
