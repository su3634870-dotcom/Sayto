package com.sayto.gtastudio

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.sayto.gtastudio.domain.models.HandlingCfgEntry
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.VehicleIdeEntry
import com.sayto.gtastudio.engine.img.ImgConstants
import com.sayto.gtastudio.engine.img.RealImgArchiveReader
import com.sayto.gtastudio.engine.img.RealImgArchiveWriter
import com.sayto.gtastudio.engine.transfer.GtaConfigParsers
import com.sayto.gtastudio.engine.transfer.GtaInstallationScan
import com.sayto.gtastudio.engine.transfer.ScannedVehicleEntry
import com.sayto.gtastudio.engine.transfer.TransferTargetDestination
import com.sayto.gtastudio.engine.transfer.VehicleAssetLocation
import com.sayto.gtastudio.engine.transfer.VehicleCustomTransferOptions
import com.sayto.gtastudio.engine.transfer.VehicleTransferExecutor
import com.sayto.gtastudio.engine.transfer.VehicleTransferMode
import com.sayto.gtastudio.engine.transfer.VehicleTransferScanner
import com.sayto.gtastudio.storage.documentpicker.SafDocumentHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class Stage2VehicleTransferTest {

    @Test
    fun `GtaConfigParsers replaces target line surgically while preserving unrelated entries`() {
        val originalIde = """
            # header comment
            cars
            411, infernus, infernus, car, INFERNUS, INFERNU, null, executive, 10, 0, 0, -1, 0.7, 0.7, 0
            415, cheetah, cheetah, car, CHEETAH, CHEETAH, null, executive, 10, 0, 0, -1, 0.7, 0.7, 0
            end
        """.trimIndent()

        val updatedIde = GtaConfigParsers.replaceOrInsertVehicleIdeLine(
            originalContent = originalIde,
            targetId = 415,
            targetModelName = "cheetah",
            newLine = "415, cheetah, cheetah, car, CHEETAH, CUSTOM1, null, executive"
        )
        assertTrue(updatedIde.contains("# header comment"))
        assertTrue(updatedIde.contains("411, infernus, infernus"))
        assertTrue(updatedIde.contains("415, cheetah, cheetah, car, CHEETAH, CUSTOM1"))
        assertFalse(updatedIde.contains("CHEETAH, CHEETAH,"))

        val carcols = """
            col
            0,0,0
            end
            car
            infernus, 1,1, 3,3
            cheetah, 0,0, 2,2
            end
        """.trimIndent()
        val parsedCols = GtaConfigParsers.parseCarSectionMap(carcols)
        assertEquals("infernus, 1,1, 3,3", parsedCols["infernus"])
        val updatedCols = GtaConfigParsers.replaceOrInsertModelCsvLine(
            originalContent = carcols,
            targetModelName = "cheetah",
            newLine = "cheetah, 9,9, 10,10",
            preferredSection = "car"
        )
        assertTrue(updatedCols.contains("0,0,0"))
        assertTrue(updatedCols.contains("infernus, 1,1, 3,3"))
        assertTrue(updatedCols.contains("cheetah, 9,9, 10,10"))
    }

    @Test
    fun `VehicleTransferScanner builds valid plans across all 4 modes and blocks missing DFF`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val safHelper = SafDocumentHelper(ctx)
        val scanner = VehicleTransferScanner(ctx, safHelper, RealImgArchiveReader(ctx))

        val ide = VehicleIdeEntry(411, "infernus", "infernus", "car", "INFERNUS", "INFERNU", "null", "executive", "411, infernus, infernus, car, INFERNUS, INFERNU, null, executive")
        val handling = HandlingCfgEntry("INFERNUS", "1400.0", "2.0", "INFERNUS 1400.0 2.0 85.0")
        val sourceVeh = ScannedVehicleEntry(
            ideEntry = ide,
            handlingEntry = handling,
            carcolsLine = "infernus, 1,1",
            carmodsLine = "infernus, nto_b_l",
            dffLocation = VehicleAssetLocation("infernus.dff", inGta3Img = true, byteSize = 2048),
            txdLocation = VehicleAssetLocation("infernus.txd", inGta3Img = true, byteSize = 4096),
            colLocation = VehicleAssetLocation("infernus.col", inGta3Img = true, byteSize = 1024)
        )
        val srcScan = GtaInstallationScan("content://src", "Src", true, "content://src/gta3.img", 1, "content://src/ide", "content://src/cfg", "content://src/col", "content://src/mod", listOf(sourceVeh))
        val dstScan = GtaInstallationScan("content://dst", "Dst", true, "content://dst/gta3.img", 1, "content://dst/ide", "content://dst/cfg", "content://dst/col", "content://dst/mod", listOf(sourceVeh))

        val completePlan = scanner.buildTransferPlan(srcScan, dstScan, sourceVeh, sourceVeh, VehicleTransferMode.COMPLETE_TRANSFER, VehicleCustomTransferOptions())
        assertTrue(completePlan.canExecute)
        assertEquals(7, completePlan.items.size)

        val dffTxdPlan = scanner.buildTransferPlan(srcScan, dstScan, sourceVeh, sourceVeh, VehicleTransferMode.DFF_TXD_ONLY, VehicleCustomTransferOptions())
        assertTrue(dffTxdPlan.canExecute)
        assertEquals(2, dffTxdPlan.items.size)

        val colPlan = scanner.buildTransferPlan(srcScan, dstScan, sourceVeh, sourceVeh, VehicleTransferMode.MODEL_TEX_COLLISION, VehicleCustomTransferOptions())
        assertEquals(3, colPlan.items.size)

        val missingDff = sourceVeh.copy(dffLocation = null)
        val blockedPlan = scanner.buildTransferPlan(srcScan, dstScan, missingDff, sourceVeh, VehicleTransferMode.COMPLETE_TRANSFER, VehicleCustomTransferOptions())
        assertFalse(blockedPlan.canExecute)
        assertTrue(blockedPlan.blockingErrors.any { it.contains("infernus.dff") })
    }

    @Test
    fun `VehicleTransferExecutor transfers IMG entries configs and rolls back cleanly`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val safHelper = SafDocumentHelper(ctx)
        val reader = RealImgArchiveReader(ctx)
        val writer = RealImgArchiveWriter(ctx, reader)
        val executor = VehicleTransferExecutor(ctx, safHelper, reader, writer)

        val tempRoot = File(ctx.cacheDir, "stage2_transfer_test").apply {
            deleteRecursively()
            mkdirs()
        }
        val srcDir = File(tempRoot, "src").apply { mkdirs() }
        val dstDir = File(tempRoot, "dst").apply { mkdirs() }

        val srcImg = File(srcDir, "gta3.img")
        val dstImg = File(dstDir, "gta3.img")
        val srcDffData = ByteArray(2048) { 0x11 }
        val srcTxdData = ByteArray(2048) { 0x22 }
        val dstDffData = ByteArray(2048) { 0x55 }
        val dstTxdData = ByteArray(2048) { 0x66 }
        writeMinimalVer2Img(srcImg, listOf("infernus.dff" to srcDffData, "infernus.txd" to srcTxdData))
        writeMinimalVer2Img(dstImg, listOf("infernus.dff" to dstDffData, "infernus.txd" to dstTxdData))

        val dstIde = File(dstDir, "vehicles.ide").apply {
            writeText("cars\n411, infernus, infernus, car, INFERNUS, OLDNAME, null, executive\nend\n")
        }

        val ide = VehicleIdeEntry(411, "infernus", "infernus", "car", "INFERNUS", "NEWNAME", "null", "executive", "411, infernus, infernus, car, INFERNUS, NEWNAME, null, executive")
        val sourceVeh = ScannedVehicleEntry(
            ideEntry = ide,
            handlingEntry = null,
            carcolsLine = null,
            carmodsLine = null,
            dffLocation = VehicleAssetLocation("infernus.dff", inGta3Img = true, byteSize = 2048),
            txdLocation = VehicleAssetLocation("infernus.txd", inGta3Img = true, byteSize = 2048),
            colLocation = null
        )

        val srcScan = GtaInstallationScan(Uri.fromFile(srcDir).toString(), "Src", true, Uri.fromFile(srcImg).toString(), 2, null, null, null, null, listOf(sourceVeh))
        val dstScan = GtaInstallationScan(Uri.fromFile(dstDir).toString(), "Dst", true, Uri.fromFile(dstImg).toString(), 2, Uri.fromFile(dstIde).toString(), null, null, null, listOf(sourceVeh))

        val scanner = VehicleTransferScanner(ctx, safHelper, reader)
        val plan = scanner.buildTransferPlan(srcScan, dstScan, sourceVeh, sourceVeh, VehicleTransferMode.COMPLETE_TRANSFER, VehicleCustomTransferOptions())
        val execRes = executor.executeTransfer(srcScan, dstScan, plan)
        assertTrue("Expected transfer success, got $execRes", execRes is OperationState.Success)
        assertTrue(dstIde.readText().contains("NEWNAME"))

        val record = (execRes as OperationState.Success).data
        assertTrue(record.canRollback)

        val rbRes = executor.rollbackTransfer(record)
        assertTrue(rbRes is OperationState.Success)
        assertTrue("Rollback should restore OLDNAME", dstIde.readText().contains("OLDNAME"))
        tempRoot.deleteRecursively()
        Unit
    }

    private fun writeMinimalVer2Img(dest: File, entries: List<Pair<String, ByteArray>>) {
        val sectorSize = ImgConstants.SECTOR_SIZE.toInt()
        val count = entries.size
        val dirBytes = count * ImgConstants.ENTRY_SIZE_BYTES
        val headerAndDir = ImgConstants.VER2_HEADER_BYTES + dirBytes
        val dataStartSector = (headerAndDir + sectorSize - 1) / sectorSize
        val padHeader = dataStartSector * sectorSize - headerAndDir

        dest.outputStream().use { out ->
            val hdr = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            hdr.put(ImgConstants.VER2_MAGIC)
            hdr.putInt(count)
            out.write(hdr.array())

            var curSector = dataStartSector
            val dir = ByteBuffer.allocate(dirBytes).order(ByteOrder.LITTLE_ENDIAN)
            for (i in entries.indices) {
                val (name, payload) = entries[i]
                val sectors = (payload.size + sectorSize - 1) / sectorSize
                val base = i * 32
                dir.putInt(base, curSector)
                dir.putShort(base + 4, sectors.toShort())
                dir.putShort(base + 6, 0)
                val nb = name.toByteArray(Charsets.US_ASCII)
                for (k in 0 until nb.size.coerceAtMost(23)) dir.put(base + 8 + k, nb[k])
                curSector += sectors
            }
            out.write(dir.array())
            if (padHeader > 0) out.write(ByteArray(padHeader))
            for ((_, payload) in entries) {
                out.write(payload)
                val rem = sectorSize - (payload.size % sectorSize)
                if (rem in 1 until sectorSize) out.write(ByteArray(rem))
            }
        }
    }
}
