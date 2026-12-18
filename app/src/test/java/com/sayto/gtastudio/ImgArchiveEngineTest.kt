package com.sayto.gtastudio

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.img.ImgArchive
import com.sayto.gtastudio.engine.img.ImgConstants
import com.sayto.gtastudio.engine.img.ImgVersion
import com.sayto.gtastudio.engine.img.PendingImgEdit
import com.sayto.gtastudio.engine.img.RealImgArchiveReader
import com.sayto.gtastudio.engine.img.RealImgArchiveWriter
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ImgArchiveEngineTest {

    @Test
    fun `img reader and streaming writer support ver2 build extract replace add remove and bounds check`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val reader = RealImgArchiveReader(context)
        val writer = RealImgArchiveWriter(context, reader)

        val dummySrc = File.createTempFile("img_dummy_", ".bin", context.cacheDir)
        val imgV1File = File.createTempFile("img_test_v1_", ".img", context.cacheDir)
        val imgV2File = File.createTempFile("img_test_v2_", ".img", context.cacheDir)
        try {
            dummySrc.writeBytes(ByteArray(32))
            val alphaData = "ALPHA_DFF_PAYLOAD_12345".toByteArray()
            val betaData = ByteArray(2500) { (it % 251).toByte() }
            val gammaData = "GAMMA_COL_NEW_ENTRY".toByteArray()

            // 1. Build initial VER2 IMG with 2 entries via streaming writer
            val initialEmpty = ImgArchive(
                fileName = imgV1File.name,
                uriString = imgV1File.toURI().toString(),
                fileSizeBytes = 0L,
                version = ImgVersion.VER2,
                entryCount = 0,
                entries = emptyList(),
                invalidEntryCount = 0,
                warnings = emptyList()
            )

            FileInputStream(dummySrc).channel.use { srcCh ->
                FileOutputStream(imgV1File).use { out ->
                    val res = writer.streamRebuildVer2(
                        sourceChannel = srcCh,
                        sourceArchive = initialEmpty,
                        edits = listOf(
                            PendingImgEdit.ReplaceOrAdd("infernus.dff", null, alphaData, alphaData.size.toLong()),
                            PendingImgEdit.ReplaceOrAdd("infernus.txd", null, betaData, betaData.size.toLong())
                        ),
                        outputStream = out
                    )
                    assertTrue(res is OperationState.Success)
                }
            }

            // 2. Inspect built IMG via FileChannel
            val parsed1 = FileInputStream(imgV1File).channel.use { ch ->
                reader.parseFromChannel(ch, imgV1File.length(), imgV1File.name, imgV1File.toURI().toString())
            }
            assertTrue(parsed1 is OperationState.Success)
            val arch1 = (parsed1 as OperationState.Success).data
            assertEquals(ImgVersion.VER2, arch1.version)
            assertEquals(2, arch1.entryCount)
            assertEquals(0, arch1.invalidEntryCount)
            assertEquals("infernus.dff", arch1.entries[0].name)
            assertEquals("infernus.txd", arch1.entries[1].name)
            assertEquals(2048L, arch1.entries[0].byteSize) // 1 sector
            assertEquals(4096L, arch1.entries[1].byteSize) // 2 sectors

            // 3. Stream single-entry extraction and verify exact payload bytes
            val extractedBeta = ByteArrayOutputStream()
            FileInputStream(imgV1File).channel.use { ch ->
                val e1 = arch1.entries[1]
                reader.streamEntryRange(ch, e1.byteOffset, e1.byteSize, extractedBeta)
            }
            assertArrayEquals(betaData, extractedBeta.toByteArray().copyOf(betaData.size))

            // 4. Staged rebuild: remove infernus.dff, keep infernus.txd, add vehicles.col
            FileInputStream(imgV1File).channel.use { srcCh ->
                FileOutputStream(imgV2File).use { out ->
                    val rebuildRes = writer.streamRebuildVer2(
                        sourceChannel = srcCh,
                        sourceArchive = arch1,
                        edits = listOf(
                            PendingImgEdit.Remove("infernus.dff"),
                            PendingImgEdit.ReplaceOrAdd("vehicles.col", null, gammaData, gammaData.size.toLong())
                        ),
                        outputStream = out
                    )
                    assertTrue(rebuildRes is OperationState.Success)
                }
            }

            val parsed2 = FileInputStream(imgV2File).channel.use { ch ->
                reader.parseFromChannel(ch, imgV2File.length(), imgV2File.name, imgV2File.toURI().toString())
            }
            assertTrue(parsed2 is OperationState.Success)
            val arch2 = (parsed2 as OperationState.Success).data
            assertEquals(2, arch2.entryCount)
            assertEquals(0, arch2.invalidEntryCount)
            assertEquals("infernus.txd", arch2.entries[0].name)
            assertEquals("vehicles.col", arch2.entries[1].name)
        } finally {
            dummySrc.delete()
            imgV1File.delete()
            imgV2File.delete()
        }
    }

    @Test
    fun `img reader detects ver1 paired dir and flags out of bounds directory entries`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val reader = RealImgArchiveReader(context)

        val imgFile = File.createTempFile("ver1_test_", ".img", context.cacheDir)
        try {
            imgFile.writeBytes(ByteArray(4096)) // 2 sectors total

            val dirBytes = ByteBuffer.allocate(ImgConstants.ENTRY_SIZE_BYTES * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
                // Valid entry at sector 0, 1 sector
                putInt(0)
                putShort(1)
                putShort(0)
                val n1 = "valid.dff".toByteArray(Charsets.US_ASCII)
                put(n1)
                repeat(24 - n1.size) { put(0) }

                // Out-of-bounds entry at sector 5, 2 sectors
                putInt(5)
                putShort(2)
                putShort(0)
                val n2 = "broken.txd".toByteArray(Charsets.US_ASCII)
                put(n2)
                repeat(24 - n2.size) { put(0) }
            }.array()

            val res = FileInputStream(imgFile).channel.use { ch ->
                reader.parseFromChannel(ch, imgFile.length(), "gta_int.img", "file://gta_int.img", dirBytes)
            }
            assertTrue(res is OperationState.Success)
            val arch = (res as OperationState.Success).data
            assertEquals(ImgVersion.VER1, arch.version)
            assertEquals(2, arch.entryCount)
            assertEquals(1, arch.invalidEntryCount)
            assertTrue(arch.entries[0].isBoundsValid)
            assertFalse(arch.entries[1].isBoundsValid)
        } finally {
            imgFile.delete()
        }
    }
}
