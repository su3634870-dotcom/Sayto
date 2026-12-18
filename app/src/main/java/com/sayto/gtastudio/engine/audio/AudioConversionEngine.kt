package com.sayto.gtastudio.engine.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.sayto.gtastudio.domain.models.OperationState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

interface AudioConversionEngine {
    suspend fun convertToWav(sourceUri: Uri, destinationUri: Uri): OperationState<AudioConversionSummary>
}

data class AudioConversionSummary(
    val sampleRateHz: Int,
    val channelCount: Int,
    val pcmByteSize: Long,
    val outputByteSize: Long
)

class RealAudioConversionEngine(private val context: Context) : AudioConversionEngine {

    override suspend fun convertToWav(
        sourceUri: Uri,
        destinationUri: Uri
    ): OperationState<AudioConversionSummary> = withContext(Dispatchers.IO) {
        val tempPcm = File.createTempFile("sayto_pcm_", ".raw", context.cacheDir)
        var extractor: MediaExtractor? = null
        var codec: MediaCodec? = null

        try {
            extractor = MediaExtractor().apply {
                setDataSource(context, sourceUri, null)
            }
            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || trackFormat == null) {
                return@withContext OperationState.Error("No decodable audio track found.")
            }

            val mime = trackFormat.getString(MediaFormat.KEY_MIME)
                ?: return@withContext OperationState.Error("Missing audio MIME type.")
            var sampleRate = if (trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44100
            var channels = if (trackFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 2

            extractor.selectTrack(audioTrackIndex)
            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(trackFormat, null, null, 0)
                start()
            }

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var totalPcmBytes = 0L

            FileOutputStream(tempPcm).use { pcmOut ->
                while (!outputDone) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(10_000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)!!
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = codec.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && bufferInfo.size > 0) {
                                val chunk = ByteArray(bufferInfo.size)
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                outBuf.get(chunk)
                                pcmOut.write(chunk)
                                totalPcmBytes += chunk.size
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                    }
                }
            }

            if (totalPcmBytes <= 0L) {
                return@withContext OperationState.Error("Decoded audio produced 0 PCM bytes.")
            }

            val outStream = context.contentResolver.openOutputStream(destinationUri, "w")
                ?: return@withContext OperationState.Error("Cannot open WAV export destination.")
            outStream.use { dest ->
                writeWavHeader(dest, totalPcmBytes, sampleRate, channels, bitsPerSample = 16)
                tempPcm.inputStream().use { pcmIn ->
                    pcmIn.copyTo(dest)
                }
                dest.flush()
            }

            OperationState.Success(
                AudioConversionSummary(
                    sampleRateHz = sampleRate,
                    channelCount = channels,
                    pcmByteSize = totalPcmBytes,
                    outputByteSize = totalPcmBytes + 44L
                )
            )
        } catch (e: Exception) {
            OperationState.Error(e.message ?: "Failed to convert audio to WAV.", e)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor?.release() }
            runCatching { tempPcm.delete() }
        }
    }

    companion object {
        fun writeWavHeader(
            outputStream: OutputStream,
            pcmDataSize: Long,
            sampleRate: Int,
            channels: Int,
            bitsPerSample: Int = 16
        ) {
            val byteRate = sampleRate.toLong() * channels * (bitsPerSample / 8)
            val blockAlign = (channels * (bitsPerSample / 8)).toShort()
            val riffChunkSize = (36L + pcmDataSize).coerceAtMost(0xFFFFFFFFL).toInt()
            val subchunk2Size = pcmDataSize.coerceAtMost(0xFFFFFFFFL).toInt()

            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            header.put("RIFF".toByteArray(Charsets.US_ASCII))
            header.putInt(riffChunkSize)
            header.put("WAVE".toByteArray(Charsets.US_ASCII))
            header.put("fmt ".toByteArray(Charsets.US_ASCII))
            header.putInt(16) // PCM fmt chunk size
            header.putShort(1) // AudioFormat = 1 (PCM)
            header.putShort(channels.toShort())
            header.putInt(sampleRate)
            header.putInt(byteRate.toInt())
            header.putShort(blockAlign)
            header.putShort(bitsPerSample.toShort())
            header.put("data".toByteArray(Charsets.US_ASCII))
            header.putInt(subchunk2Size)
            outputStream.write(header.array())
        }
    }
}
