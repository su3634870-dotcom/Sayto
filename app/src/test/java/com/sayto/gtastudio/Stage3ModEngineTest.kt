package com.sayto.gtastudio

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.sayto.gtastudio.core.localization.ArabicStrings
import com.sayto.gtastudio.core.localization.EnglishStrings
import com.sayto.gtastudio.domain.models.ConflictResolution
import com.sayto.gtastudio.domain.models.ModCategory
import com.sayto.gtastudio.domain.models.ModInstallMethod
import com.sayto.gtastudio.domain.models.ModPreviewAction
import com.sayto.gtastudio.domain.models.ModResourceType
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.WorkspaceInfo
import com.sayto.gtastudio.domain.models.WorkspaceStatus
import com.sayto.gtastudio.engine.img.RealImgArchiveReader
import com.sayto.gtastudio.engine.img.RealImgArchiveWriter
import com.sayto.gtastudio.engine.mods.DestinationMapper
import com.sayto.gtastudio.engine.mods.ModAnalyzer
import com.sayto.gtastudio.engine.mods.ModResourceInspector
import com.sayto.gtastudio.engine.mods.VehiclesIdeParser
import com.sayto.gtastudio.engine.mods.ZipImportConfig
import com.sayto.gtastudio.engine.mods.ZipModImporter
import com.sayto.gtastudio.engine.renderware.chunks.RenderWareConstants
import com.sayto.gtastudio.engine.renderware.dff.DffAtomic
import com.sayto.gtastudio.engine.renderware.dff.DffBoundingBox
import com.sayto.gtastudio.engine.renderware.dff.DffBoundingSphere
import com.sayto.gtastudio.engine.renderware.dff.DffCompatibilityReport
import com.sayto.gtastudio.engine.renderware.dff.DffFrame
import com.sayto.gtastudio.engine.renderware.dff.DffGeometry
import com.sayto.gtastudio.engine.renderware.dff.DffMaterial
import com.sayto.gtastudio.engine.renderware.dff.DffModel
import com.sayto.gtastudio.engine.renderware.dff.DffTriangle
import com.sayto.gtastudio.engine.renderware.dff.DffUv
import com.sayto.gtastudio.engine.renderware.dff.DffVec3
import com.sayto.gtastudio.engine.renderware.dff.RealDffReader
import com.sayto.gtastudio.engine.renderware.dff.RealDffWriter
import com.sayto.gtastudio.engine.renderware.txd.RawRgbaImage
import com.sayto.gtastudio.engine.renderware.txd.RealTxdReader
import com.sayto.gtastudio.engine.renderware.txd.RealTxdWriter
import com.sayto.gtastudio.engine.renderware.txd.TxdDictionary
import com.sayto.gtastudio.engine.renderware.txd.TxdPixelFormat
import com.sayto.gtastudio.engine.renderware.txd.TxdTextureEntry
import com.sayto.gtastudio.features.validation.DeviceValidationRunner
import com.sayto.gtastudio.features.validation.ValidationItemStatus
import com.sayto.gtastudio.storage.documentpicker.SafDocumentHelper
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Stage3ModEngineTest {

    private lateinit var context: Context
    private lateinit var dffReader: RealDffReader
    private lateinit var dffWriter: RealDffWriter
    private lateinit var txdReader: RealTxdReader
    private lateinit var txdWriter: RealTxdWriter
    private lateinit var safHelper: SafDocumentHelper
    private lateinit var inspector: ModResourceInspector
    private lateinit var zipImporter: ZipModImporter
    private lateinit var modAnalyzer: ModAnalyzer
    private lateinit var mapper: DestinationMapper

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dffReader = RealDffReader(context)
        dffWriter = RealDffWriter(context, dffReader)
        txdReader = RealTxdReader(context)
        txdWriter = RealTxdWriter(context, txdReader)
        safHelper = SafDocumentHelper(context)
        inspector = ModResourceInspector(context, dffReader, txdReader)
        zipImporter = ZipModImporter(context, inspector, safHelper)
        modAnalyzer = ModAnalyzer(context, safHelper)
        mapper = DestinationMapper(safHelper)
    }

    @Test
    fun `zip import extracts valid mod files and computes sha256 manifest`() = runTest {
        val dffBytes = buildValidDffBytes("custom_body")
        val txdBytes = buildValidTxdBytes("custom_body")
        val zipBytes = buildZipBytes(
            "InfernusMod/infernus.dff" to dffBytes,
            "InfernusMod/infernus.txd" to txdBytes,
            "InfernusMod/readme.ini" to "[ModLoader]\nPriority=10\n".toByteArray()
        )

        val result = zipImporter.importZipStream(ByteArrayInputStream(zipBytes), "InfernusMod.zip")
        assertTrue(result is OperationState.Success)
        val batch = (result as OperationState.Success).data
        assertEquals("InfernusMod", batch.modName)
        assertEquals(3, batch.files.size)
        assertTrue(batch.files.all { it.sha256Hex.length == 64 })
        assertEquals(ModResourceType.DFF, batch.files.first { it.displayName == "infernus.dff" }.detectedType)
        assertEquals(ModResourceType.TXD, batch.files.first { it.displayName == "infernus.txd" }.detectedType)
        assertTrue(zipImporter.cleanupStagingDir(batch.stagingDirPath))
    }

    @Test
    fun `zip import rejects path traversal and drive escape entries`() = runTest {
        val zipBytes = buildZipBytes(
            "../../etc/passwd" to "evil".toByteArray(),
            "C:\\Windows\\System32\\bad.dll" to "evil2".toByteArray(),
            "/root/escape.dff" to "evil3".toByteArray(),
            "safe/car.ini" to "Name=Safe\n".toByteArray()
        )

        val result = zipImporter.importZipStream(ByteArrayInputStream(zipBytes), "TraversalTest.zip")
        assertTrue(result is OperationState.Success)
        val batch = (result as OperationState.Success).data
        assertEquals(1, batch.files.size)
        assertEquals("safe/car.ini", batch.files[0].relativePath)
        assertEquals(3, batch.rejectedZipEntries.size)
        assertTrue(zipImporter.cleanupStagingDir(batch.stagingDirPath))
    }

    @Test
    fun `zip import aborts safely on corrupted archive and oversized payload`() = runTest {
        val corrupt = zipImporter.importZipStream(ByteArrayInputStream("NOT_A_ZIP_12345".toByteArray()), "corrupt.zip")
        assertTrue(corrupt is OperationState.Error)

        val cappedImporter = ZipModImporter(
            context, inspector, safHelper,
            ZipImportConfig(maxEntries = 10, maxSingleEntryBytes = 512L, maxTotalUncompressedBytes = 1024L)
        )
        val bigZip = buildZipBytes("huge.dat" to ByteArray(2048) { 0x41 })
        val bombRes = cappedImporter.importZipStream(ByteArrayInputStream(bigZip), "bomb.zip")
        assertTrue(bombRes is OperationState.Error)
        assertTrue((bombRes as OperationState.Error).message.contains("limit", ignoreCase = true) ||
            bombRes.message.contains("threshold", ignoreCase = true))
    }

    @Test
    fun `mod analyzer detects dff texture dependencies and missing txd textures`() = runTest {
        val dffBytes = buildValidDffBytes("missing_paint_tex")
        val txdBytes = buildValidTxdBytes("other_tex_only")
        val zipBytes = buildZipBytes(
            "veh/infernus.dff" to dffBytes,
            "veh/infernus.txd" to txdBytes
        )
        val batch = (zipImporter.importZipStream(ByteArrayInputStream(zipBytes), "VehDeps.zip") as OperationState.Success).data
        val report = modAnalyzer.analyzeBatch(batch, workspace = null)

        assertEquals(ModCategory.VEHICLE, report.category)
        assertTrue(
            "Expected missing texture warning",
            report.dependencyIssues.any { it.description.contains("missing_paint_tex") }
        )
        zipImporter.cleanupStagingDir(batch.stagingDirPath)
    }

    @Test
    fun `mod analyzer classifies audio banks as unsupported and generates config diffs`() = runTest {
        val zipBytes = buildZipBytes(
            "SFX/FEET" + ".osw" to byteArrayOf(1, 2, 3, 4),
            "data/handling.cfg" to "; comment\nINFERNUS 1400.0 3000.0 2.0\n".toByteArray()
        )
        val batch = (zipImporter.importZipStream(ByteArrayInputStream(zipBytes), "Mixed.zip") as OperationState.Success).data
        val report = modAnalyzer.analyzeBatch(batch, workspace = null)

        assertEquals(1, report.unsupportedFilesCount)
        assertEquals(1, report.supportedFilesCount)
        assertEquals(1, report.configDiffs.size)

        val diff = ModAnalyzer.computeLineDiff(
            "handling.cfg",
            "data/handling.cfg",
            "INFERNUS 1400.0 3000.0 2.0",
            "INFERNUS 1650.0 3200.0 1.8"
        )
        assertTrue(diff.addedLines.any { it.contains("1650.0") })
        assertTrue(diff.removedLines.any { it.contains("1400.0") })
        zipImporter.cleanupStagingDir(batch.stagingDirPath)
    }

    @Test
    fun `vehicle replacement assistant matches exact vehicles ide slot and handling`() = runTest {
        val ideSample = """
            cars
            411, infernus, infernus, car, INFERNUS, INFERNUS, null, executive, 10, 0, 0, -1, 0.7, 0.7, 0
            415, cheetah, cheetah, car, CHEETAH, CHEETAH, null, executive, 10, 0, 0, -1, 0.7, 0.7, 0
            end
        """.trimIndent()
        val handlingSample = """
            ; name mass turn
            INFERNUS 1400.0 3000.0 2.0
            CHEETAH 1200.0 2800.0 2.1
        """.trimIndent()

        val ideEntries = VehiclesIdeParser.parseVehiclesIde(ideSample)
        val handlingEntries = VehiclesIdeParser.parseHandlingCfg(handlingSample)
        assertEquals(2, ideEntries.size)

        val zipBytes = buildZipBytes(
            "infernus.dff" to buildValidDffBytes("body"),
            "infernus.txd" to buildValidTxdBytes("body")
        )
        val batch = (zipImporter.importZipStream(ByteArrayInputStream(zipBytes), "InfernusV2.zip") as OperationState.Success).data
        val candidates = VehiclesIdeParser.matchVehicleModCandidates("Infernus HD", batch.files, ideEntries, handlingEntries)

        assertEquals(1, candidates.size)
        val c = candidates[0]
        assertEquals(411, c.matchedIdeEntry?.id)
        assertEquals("INFERNUS", c.matchedHandlingEntry?.identifier)
        assertTrue(c.missingAssets.isEmpty())
        assertFalse(c.isAmbiguous)
        assertNull("User must still explicitly confirm target slot", c.confirmedTargetSlot)
        zipImporter.cleanupStagingDir(batch.stagingDirPath)
    }

    @Test
    fun `vehicle replacement assistant flags brand names and missing txd without silent guessing`() = runTest {
        val ideEntries = VehiclesIdeParser.parseVehiclesIde(
            "cars\n411, infernus, infernus, car, INFERNUS, INFERNUS, null, executive, 10, 0, 0, -1, 0.7, 0.7, 0\n560, sultan, sultan, car, SULTAN, SULTAN, null, richfamily, 10, 0, 0, -1, 0.7, 0.7, 0\nend"
        )
        val zipBytes = buildZipBytes(
            "Lamborghini_Aventador.dff" to buildValidDffBytes("paint")
        )
        val batch = (zipImporter.importZipStream(ByteArrayInputStream(zipBytes), "Lambo.zip") as OperationState.Success).data
        val candidates = VehiclesIdeParser.matchVehicleModCandidates("Lamborghini Aventador", batch.files, ideEntries, emptyList())

        assertEquals(1, candidates.size)
        val c = candidates[0]
        assertNull("Real-world brand name must NEVER auto-guess infernus", c.matchedIdeEntry)
        assertTrue(c.requiresManualSlotChoice)
        assertTrue(c.missingAssets.any { it.endsWith(".txd") })
        zipImporter.cleanupStagingDir(batch.stagingDirPath)
    }

    @Test
    fun `destination mapper preserves modloader hierarchy and supports manual routes`() = runTest {
        val zipBytes = buildZipBytes(
            "SubPack/models/sultan.dff" to buildValidDffBytes("body"),
            "SubPack/data/handling.cfg" to "SULTAN 1400 2000 1.8\n".toByteArray()
        )
        val batch = (zipImporter.importZipStream(ByteArrayInputStream(zipBytes), "SultanPack.zip") as OperationState.Success).data
        val report = modAnalyzer.analyzeBatch(batch, workspace = null)

        val (mlItems, _) = mapper.buildPreviewPlan(
            report = report,
            method = ModInstallMethod.MODLOADER_AUTO,
            workspace = null,
            manualDestinationUri = null,
            manualDestinationName = null
        )
        assertTrue(mlItems.all { it.destinationDisplayPath.startsWith("modloader/SultanPack/") })
        assertTrue(mlItems.any { it.destinationDisplayPath.endsWith("SubPack/models/sultan.dff") })

        val (manualItems, _) = mapper.buildPreviewPlan(
            report = report,
            method = ModInstallMethod.MANUAL_DESTINATION,
            workspace = null,
            manualDestinationUri = Uri.parse("content://test/manual"),
            manualDestinationName = "CustomTarget"
        )
        assertTrue(manualItems.all { it.action == ModPreviewAction.NEW_FILE })
        assertTrue(manualItems.any { it.destinationDisplayPath.startsWith("CustomTarget/") })
        zipImporter.cleanupStagingDir(batch.stagingDirPath)
    }

    @Test
    fun `arabic and english stage 3 localizations provide non empty translations`() {
        val ar = ArabicStrings
        val en = EnglishStrings
        assertTrue(ar.modExecuteInstallButton.isNotBlank() && en.modExecuteInstallButton.isNotBlank())
        assertTrue(ar.modConflictPendingNotice.isNotBlank() && en.modConflictPendingNotice.isNotBlank())
        assertTrue(ar.modVehicleAssistantTitle.isNotBlank() && en.modVehicleAssistantTitle.isNotBlank())
        assertTrue(ar.deviceValidationTitle.isNotBlank() && en.deviceValidationTitle.isNotBlank())
        assertTrue(ar.diagStage3SectionTitle.isNotBlank() && en.diagStage3SectionTitle.isNotBlank())
        assertEquals("modloader/", en.modTargetRouteLabel(com.sayto.gtastudio.domain.models.ModTargetRoute.MODLOADER_FOLDER))
        assertEquals("نجح", ar.modInstallStatusLabel(com.sayto.gtastudio.domain.models.ModInstallOverallStatus.SUCCESS))
        assertEquals("Success", en.modInstallStatusLabel(com.sayto.gtastudio.domain.models.ModInstallOverallStatus.SUCCESS))
    }

    @Test
    fun `device validation distinguishes automated checks from unverified manual physical checks`() = runTest {
        val runner = DeviceValidationRunner(
            context,
            safHelper,
            RealImgArchiveReader(context),
            RealImgArchiveWriter(context)
        )
        val auto = runner.runAutomatedChecks(
            WorkspaceInfo(null, null, WorkspaceStatus.NO_FOLDER_SELECTED, false, false, null)
        )
        val manual = runner.defaultManualChecklist()

        assertTrue(auto.any { it.id == "auto_img_streaming" && it.status == ValidationItemStatus.PASSED })
        assertTrue("All manual Galaxy A34 checks must start NOT_TESTED", manual.all { it.status == ValidationItemStatus.NOT_TESTED })
        assertTrue(manual.size >= 7)
    }

    private fun buildZipBytes(vararg entries: Pair<String, ByteArray>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for ((name, bytes) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    private fun buildValidDffBytes(texName: String): ByteArray {
        val geom = DffGeometry(
            flags = RenderWareConstants.GEOM_POSITIONS or RenderWareConstants.GEOM_NORMALS or RenderWareConstants.GEOM_TEXTURED,
            numUvSets = 1,
            vertices = listOf(DffVec3(0f, 0f, 0f), DffVec3(1f, 0f, 0f), DffVec3(0f, 1f, 0f)),
            normals = listOf(DffVec3(0f, 0f, 1f), DffVec3(0f, 0f, 1f), DffVec3(0f, 0f, 1f)),
            prelitColors = emptyList(),
            textureCoordinates = listOf(DffUv(0f, 0f), DffUv(1f, 0f), DffUv(0f, 1f)),
            triangles = listOf(DffTriangle(0, 1, 2, 0)),
            materials = listOf(DffMaterial(colorRgba = 0xFFFFFFFF.toInt(), isTextured = true, textureName = texName)),
            boundingSphere = DffBoundingSphere(0.5f, 0.5f, 0f, 1f),
            boundingBox = DffBoundingBox(DffVec3(0f, 0f, 0f), DffVec3(1f, 1f, 0f)),
            hasPositionsFlag = true,
            hasNormalsFlag = true,
            isNativeGeometry = false
        )
        val model = DffModel(
            modelName = "test.dff",
            fileSizeBytes = 0L,
            libraryId = RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID,
            libraryVersion = RenderWareConstants.unpackLibraryVersion(RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID),
            frames = listOf(DffFrame(name = "chassis", parentIndex = -1)),
            geometries = listOf(geom),
            atomics = listOf(DffAtomic(0, 0)),
            clumpExtensions = emptyList(),
            compatibility = DffCompatibilityReport(true, true, false, false, emptyList(), emptyList())
        )
        return (dffWriter.serializeAndValidate(model) as OperationState.Success).data.first
    }

    private fun buildValidTxdBytes(texName: String): ByteArray {
        val pixels = ByteArray(4 * 4 * 4) { 255.toByte() }
        val dict = TxdDictionary(
            libraryId = RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID,
            libraryVersion = RenderWareConstants.unpackLibraryVersion(RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID),
            deviceId = 2,
            textures = listOf(
                TxdTextureEntry(
                    name = texName,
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
                    decodedRgba = RawRgbaImage(4, 4, pixels)
                )
            )
        )
        return (txdWriter.serializeAndValidate(dict) as OperationState.Success).data
    }
}
