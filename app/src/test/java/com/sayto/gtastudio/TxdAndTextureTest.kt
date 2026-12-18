package com.sayto.gtastudio

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.renderware.chunks.RenderWareConstants
import com.sayto.gtastudio.engine.renderware.txd.RawRgbaImage
import com.sayto.gtastudio.engine.renderware.txd.RealTxdReader
import com.sayto.gtastudio.engine.renderware.txd.RealTxdWriter
import com.sayto.gtastudio.engine.renderware.txd.TxdDictionary
import com.sayto.gtastudio.engine.renderware.txd.TxdPixelFormat
import com.sayto.gtastudio.engine.renderware.txd.TxdTextureEntry
import com.sayto.gtastudio.engine.textures.TexturePixelCodecs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TxdAndTextureTest {

    private fun solidRgba4x4(r: Int, g: Int, b: Int, a: Int): RawRgbaImage {
        val bytes = ByteArray(4 * 4 * 4)
        for (i in 0 until 16) {
            bytes[i * 4] = r.toByte()
            bytes[i * 4 + 1] = g.toByte()
            bytes[i * 4 + 2] = b.toByte()
            bytes[i * 4 + 3] = a.toByte()
        }
        return RawRgbaImage(4, 4, bytes)
    }

    @Test
    fun `pixel codecs decode and encode dxt1 dxt3 dxt5 tga dds and uncompressed formats`() {
        val img = solidRgba4x4(248, 0, 0, 200)

        // DXT1 encode/decode
        val dxt1Bytes = TexturePixelCodecs.encodeDxt1(img)
        val dxt1Decoded = TexturePixelCodecs.decodeDxt1(4, 4, dxt1Bytes)
        assertNotNull(dxt1Decoded)
        assertTrue((dxt1Decoded!!.rgbaBytes[0].toInt() and 0xFF) >= 240)

        // DXT5 encode/decode
        val dxt5Bytes = TexturePixelCodecs.encodeDxt5(img)
        val dxt5Decoded = TexturePixelCodecs.decodeDxt5(4, 4, dxt5Bytes)
        assertNotNull(dxt5Decoded)
        val alphaOut = dxt5Decoded!!.rgbaBytes[3].toInt() and 0xFF
        assertTrue("Expected alpha near 200, got $alphaOut", kotlin.math.abs(alphaOut - 200) <= 5)

        // DXT3 decode sanity (16-byte block)
        val dxt3Block = ByteArray(16) { if (it < 8) 0xFF.toByte() else 0x00 }
        val dxt3Decoded = TexturePixelCodecs.decodeDxt3(4, 4, dxt3Block)
        assertNotNull(dxt3Decoded)
        assertEquals(255, dxt3Decoded!!.rgbaBytes[3].toInt() and 0xFF)

        // TGA encode/decode
        val tgaBytes = TexturePixelCodecs.encodeTga(img)
        val tgaDecoded = TexturePixelCodecs.decodeTga(tgaBytes)
        assertNotNull(tgaDecoded)
        assertEquals(4, tgaDecoded!!.width)
        assertEquals(4, tgaDecoded.height)
        assertEquals(248, tgaDecoded.rgbaBytes[0].toInt() and 0xFF)
        assertEquals(200, tgaDecoded.rgbaBytes[3].toInt() and 0xFF)

        // DDS encode/decode (DXT5 & RGBA32)
        val ddsDxt5 = TexturePixelCodecs.encodeDds(img, TxdPixelFormat.DXT5)
        val ddsDecoded = TexturePixelCodecs.decodeDds(ddsDxt5)
        assertNotNull(ddsDecoded)
        assertEquals(4, ddsDecoded!!.width)

        val ddsRgba = TexturePixelCodecs.encodeDds(img, TxdPixelFormat.RGBA8888)
        val ddsRgbaDec = TexturePixelCodecs.decodeDds(ddsRgba)
        assertNotNull(ddsRgbaDec)
        assertEquals(248, ddsRgbaDec!!.rgbaBytes[0].toInt() and 0xFF)

        // ARGB1555, RGB565, ARGB4444, PAL8
        val p1555 = byteArrayOf(0x00, 0xFC.toByte(), 0x00, 0xFC.toByte(), 0x00, 0xFC.toByte(), 0x00, 0xFC.toByte())
        assertEquals(2, TexturePixelCodecs.decodeArgb1555(2, 2, p1555)!!.width)
        assertEquals(2, TexturePixelCodecs.decodeRgb565(2, 2, p1555)!!.width)
        assertEquals(2, TexturePixelCodecs.decodeArgb4444(2, 2, p1555)!!.width)

        val palette = ByteArray(1024) { if (it == 4) 0x77 else 0x00 }
        val indices = ByteArray(4) { 1 }
        val palDecoded = TexturePixelCodecs.decodePal8(2, 2, indices, palette)
        assertNotNull(palDecoded)
        assertEquals(0x77, palDecoded!!.rgbaBytes[0].toInt() and 0xFF)
    }

    @Test
    fun `txd reader and writer support add rename replace remove and round trip validation`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val reader = RealTxdReader(context)
        val writer = RealTxdWriter(context, reader)

        val texA = TxdTextureEntry(
            name = "body_paint",
            width = 4,
            height = 4,
            depth = 32,
            mipCount = 1,
            hasAlpha = true,
            platformId = 9,
            rasterFormatFlags = 0x0500,
            d3dFormat = RealTxdReader.FOURCC_DXT5,
            pixelFormat = TxdPixelFormat.DXT5,
            isSupported = true,
            decodedRgba = solidRgba4x4(41, 121, 255, 255)
        )
        val texB = TxdTextureEntry(
            name = "wheel_rim",
            width = 4,
            height = 4,
            depth = 32,
            mipCount = 1,
            hasAlpha = false,
            platformId = 9,
            rasterFormatFlags = 0x0600,
            d3dFormat = RealTxdReader.FOURCC_DXT1,
            pixelFormat = TxdPixelFormat.DXT1,
            isSupported = true,
            decodedRgba = solidRgba4x4(210, 210, 210, 255)
        )

        val dict = TxdDictionary(
            libraryId = RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID,
            libraryVersion = RenderWareConstants.unpackLibraryVersion(RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID),
            deviceId = 2,
            textures = listOf(texA, texB)
        )

        val ser1 = writer.serializeAndValidate(dict)
        assertTrue(ser1 is OperationState.Success)
        val bytes1 = (ser1 as OperationState.Success).data

        val parsed1 = reader.parseTxdBytes(bytes1)
        assertTrue(parsed1 is OperationState.Success)
        val dict1 = (parsed1 as OperationState.Success).data
        assertEquals(2, dict1.textures.size)
        assertEquals("body_paint", dict1.textures[0].name)
        assertEquals("wheel_rim", dict1.textures[1].name)
        assertEquals(TxdPixelFormat.DXT5, dict1.textures[0].pixelFormat)
        assertEquals(TxdPixelFormat.DXT1, dict1.textures[1].pixelFormat)

        // Simulate rename & remove and re-validate
        val modified = dict1.copy(
            textures = listOf(dict1.textures[0].copy(name = "body_renamed"))
        )
        val ser2 = writer.serializeAndValidate(modified)
        assertTrue(ser2 is OperationState.Success)
        val parsed2 = reader.parseTxdBytes((ser2 as OperationState.Success).data)
        assertTrue(parsed2 is OperationState.Success)
        val dict2 = (parsed2 as OperationState.Success).data
        assertEquals(1, dict2.textures.size)
        assertEquals("body_renamed", dict2.textures[0].name)
    }

    @Test
    fun `txd reader rejects truncated or invalid chunks`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val reader = RealTxdReader(context)
        val res = reader.parseTxdBytes(byteArrayOf(0x01, 0x02, 0x03))
        assertTrue(res is OperationState.Error)
    }
}
