package com.sayto.gtastudio

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.audio.AudioEventsAndWaveformEngine
import com.sayto.gtastudio.engine.audio.GtaAudioBankInspector
import com.sayto.gtastudio.engine.renderware.txd.RawRgbaImage
import com.sayto.gtastudio.engine.textures.TextureAdjustmentParams
import com.sayto.gtastudio.engine.textures.TextureManipulationEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Stage5TextureAndAudioTest {

    @Test
    fun `TextureManipulationEngine adjusts colors, resizes bilinearly, and crops normalized bounds`(): Unit = runBlocking {
        // 8x8 mid-grey opaque texture (RGBA)
        val rgba = ByteArray(8 * 8 * 4)
        for (i in 0 until 8 * 8) {
            val base = i * 4
            rgba[base] = 100.toByte()
            rgba[base + 1] = 100.toByte()
            rgba[base + 2] = 100.toByte()
            rgba[base + 3] = 200.toByte()
        }
        val source = RawRgbaImage(8, 8, rgba)

        val tinted = TextureManipulationEngine.applyAdjustments(
            source = source,
            params = TextureAdjustmentParams(
                brightness = 0.1f,
                contrast = 1.2f,
                alphaScale = 0.5f,
                tintColorArgb = 0xFFFF0000.toInt(),
                tintStrength = 1.0f
            )
        )
        assertEquals(8, tinted.width)
        assertEquals(8, tinted.height)
        val r = tinted.rgbaBytes[0].toInt() and 0xFF
        val g = tinted.rgbaBytes[1].toInt() and 0xFF
        val a = tinted.rgbaBytes[3].toInt() and 0xFF
        assertTrue("Expected red channel boosted over green ($r vs $g)", r > g)
        assertEquals(100, a)

        val resized = TextureManipulationEngine.resizeBilinear(source, 16, 16)
        assertEquals(16, resized.width)
        assertEquals(16, resized.height)
        assertEquals(16 * 16 * 4, resized.rgbaBytes.size)

        val cropped = TextureManipulationEngine.cropNormalized(resized, 0.25f, 0.25f, 0.75f, 0.75f)
        assertEquals(8, cropped.width)
        assertEquals(8, cropped.height)
        Unit
    }

    @Test
    fun `AudioEventsAndWaveformEngine parses AudioEvents sections and analyzes 16-bit PCM WAV`(): Unit = runBlocking {
        val sampleEvents = """
            ; GTA SA comment
            SFX_VEHICLE
            12 CAR_HORN_LOW
            WEAPONS 45
            46 COLT45_SHOT # inline comment
        """.trimIndent()

        val events = AudioEventsAndWaveformEngine.parseAudioEventsText(sampleEvents)
        assertEquals(3, events.size)
        assertEquals("12", events[0].id)
        assertEquals("CAR_HORN_LOW", events[0].name)
        assertEquals("SFX_VEHICLE", events[0].category)
        assertEquals("45", events[1].id)
        assertEquals("WEAPONS", events[1].name)

        // Build valid 44-byte header + 128 PCM 16-bit samples WAV
        val numSamples = 128
        val dataSize = numSamples * 2
        val wav = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        wav.put("RIFF".toByteArray(Charsets.US_ASCII))
        wav.putInt(36 + dataSize)
        wav.put("WAVE".toByteArray(Charsets.US_ASCII))
        wav.put("fmt ".toByteArray(Charsets.US_ASCII))
        wav.putInt(16) // PCM fmt chunk size
        wav.putShort(1) // PCM format
        wav.putShort(1) // mono
        wav.putInt(44100) // sample rate
        wav.putInt(44100 * 2) // byte rate
        wav.putShort(2) // block align
        wav.putShort(16) // bits per sample
        wav.put("data".toByteArray(Charsets.US_ASCII))
        wav.putInt(dataSize)
        for (i in 0 until numSamples) {
            val val16 = if (i % 2 == 0) 16384 else -16384
            wav.putShort(val16.toShort())
        }

        val analysis = AudioEventsAndWaveformEngine.analyzeWavBytes(wav.array(), bucketCount = 16)
        assertNotNull(analysis)
        assertEquals(44100, analysis?.sampleRateHz)
        assertEquals(1, analysis?.channels)
        assertEquals(16, analysis?.bitsPerSample)
        assertEquals(16, analysis?.peaks64?.size)
        assertTrue((analysis?.peakNormalized ?: 0f) > 0.45f)
        assertTrue((analysis?.rmsNormalized ?: 0f) > 0.40f)

        assertNull(AudioEventsAndWaveformEngine.analyzeWavBytes(byteArrayOf(1, 2, 3, 4)))
        Unit
    }

    @Test
    fun `GtaAudioBankInspector reads IDX records and OSW headers honestly`(): Unit = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val idxFile = File(ctx.cacheDir, "test_audio.idx")
        val bb = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(0x100)
        bb.putInt(2048)
        bb.putInt(0)
        bb.putInt(0)
        bb.putInt(0x900)
        bb.putInt(4096)
        bb.putInt(0)
        bb.putInt(0)
        idxFile.writeBytes(bb.array())

        val idxResult = GtaAudioBankInspector.inspectBank(
            context = ctx,
            uri = Uri.fromFile(idxFile),
            fileName = idxFile.name,
            extension = "idx",
            sizeBytes = idxFile.length()
        )
        assertTrue(idxResult is OperationState.Success)
        val idxData = (idxResult as OperationState.Success).data
        assertEquals(2, idxData.detectedRecordsCount)
        assertFalse(idxData.isEditable)
        assertTrue(idxData.sampleRecordSummary.isNotEmpty())

        val oswFile = File(ctx.cacheDir, "test_stream.osw")
        oswFile.writeBytes("OSW1DATA12345678".toByteArray(Charsets.US_ASCII))
        val oswResult = GtaAudioBankInspector.inspectBank(
            context = ctx,
            uri = Uri.fromFile(oswFile),
            fileName = oswFile.name,
            extension = "osw",
            sizeBytes = oswFile.length()
        )
        assertTrue(oswResult is OperationState.Success)
        val oswData = (oswResult as OperationState.Success).data
        assertFalse(oswData.isEditable)

        idxFile.delete()
        oswFile.delete()
        Unit
    }
}
