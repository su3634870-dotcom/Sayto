package com.sayto.gtastudio.engine.audio

import android.content.Context
import android.net.Uri
import com.sayto.gtastudio.domain.models.OperationState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class GtaAudioBankInspection(
    val fileName: String,
    val formatTag: String,
    val fileSizeBytes: Long,
    val detectedRecordsCount: Int,
    val summaryNote: String,
    val sampleRecordSummary: List<String> = emptyList(),
    val isEditable: Boolean = false
)

object GtaAudioBankInspector {

    suspend fun inspectBank(
        context: Context,
        uri: Uri,
        fileName: String,
        extension: String,
        sizeBytes: Long
    ): OperationState<GtaAudioBankInspection> = withContext(Dispatchers.IO) {
        try {
            val ext = extension.lowercase()
            val headerBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                val buf = ByteArray(4096)
                val read = stream.read(buf)
                if (read > 0) buf.copyOf(read) else ByteArray(0)
            } ?: ByteArray(0)

            when (ext) {
                "idx" -> {
                    val recordSize = if (sizeBytes % 16L == 0L && sizeBytes > 0L) 16L else 12L
                    val recordEstimate = if (sizeBytes >= recordSize) (sizeBytes / recordSize).toInt() else 0
                    val samples = mutableListOf<String>()
                    if (headerBytes.size >= recordSize.toInt()) {
                        val bb = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN)
                        val count = (headerBytes.size / recordSize.toInt()).coerceAtMost(6)
                        for (i in 0 until count) {
                            val base = i * recordSize.toInt()
                            val offset = bb.getInt(base).toUInt()
                            val size = bb.getInt(base + 4).toUInt()
                            samples += "#$i offset=0x${offset.toString(16)} size=${size}B"
                        }
                    }
                    OperationState.Success(
                        GtaAudioBankInspection(
                            fileName = fileName,
                            formatTag = "GTA SA Audio Index (.IDX, ${recordSize}B/rec)",
                            fileSizeBytes = sizeBytes,
                            detectedRecordsCount = recordEstimate,
                            summaryNote = "Read-only index inspection (~$recordEstimate stream records). Full .IDX/.OSW bank repacking is unsupported.",
                            sampleRecordSummary = samples,
                            isEditable = false
                        )
                    )
                }
                "osw" -> {
                    val magicHex = if (headerBytes.size >= 8) {
                        val bb = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN)
                        "Header 0x${bb.getInt(0).toUInt().toString(16)}, Word1 0x${bb.getInt(4).toUInt().toString(16)}"
                    } else {
                        "Empty/Short OSW stream"
                    }
                    val firstAscii = String(headerBytes.take(16).map { if (it in 32..126) it else '.'.code.toByte() }.toByteArray(), Charsets.US_ASCII)
                    OperationState.Success(
                        GtaAudioBankInspection(
                            fileName = fileName,
                            formatTag = "GTA SA Mobile Audio Stream (.OSW)",
                            fileSizeBytes = sizeBytes,
                            detectedRecordsCount = 1,
                            summaryNote = "Read-only OSW structure inspection ($magicHex). Native ADPCM repacking is unsupported; use WAV/OGG/MP3 comparison & AudioEvents lookup.",
                            sampleRecordSummary = listOf("ASCII prefix: $firstAscii"),
                            isEditable = false
                        )
                    )
                }
                else -> OperationState.Unsupported(".$ext")
            }
        } catch (e: Exception) {
            OperationState.Error(e.message ?: "Failed to inspect GTA audio bank.", e)
        }
    }
}
