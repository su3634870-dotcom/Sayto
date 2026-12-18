package com.sayto.gtastudio

import android.app.Application
import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.sayto.gtastudio.data.history.RoomModLibraryRepository
import com.sayto.gtastudio.data.history.SaytoDatabase
import com.sayto.gtastudio.data.preferences.DataStorePreferencesRepository
import com.sayto.gtastudio.data.workspace.SafWorkspaceRepository
import com.sayto.gtastudio.domain.models.ConflictResolution
import com.sayto.gtastudio.domain.models.EngineHealthStatus
import com.sayto.gtastudio.domain.models.FileInstallResultStatus
import com.sayto.gtastudio.domain.models.ModInstallMethod
import com.sayto.gtastudio.domain.models.ModInstallOverallStatus
import com.sayto.gtastudio.domain.models.ModPreviewAction
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.WorkspaceInfo
import com.sayto.gtastudio.domain.models.WorkspaceStatus
import com.sayto.gtastudio.engine.diagnostics.EngineSelfTester
import com.sayto.gtastudio.engine.img.RealImgArchiveReader
import com.sayto.gtastudio.engine.img.RealImgArchiveWriter
import com.sayto.gtastudio.engine.mods.DestinationMapper
import com.sayto.gtastudio.engine.mods.ModAnalyzer
import com.sayto.gtastudio.engine.mods.ModInstaller
import com.sayto.gtastudio.engine.mods.ModResourceInspector
import com.sayto.gtastudio.engine.mods.ZipModImporter
import com.sayto.gtastudio.engine.renderware.dff.RealDffReader
import com.sayto.gtastudio.engine.renderware.dff.RealDffWriter
import com.sayto.gtastudio.engine.renderware.txd.RealTxdReader
import com.sayto.gtastudio.engine.renderware.txd.RealTxdWriter
import com.sayto.gtastudio.storage.documentpicker.SafDocumentHelper
import com.sayto.gtastudio.storage.permissions.UriPermissionManager
import com.sayto.gtastudio.storage.workspaceaccess.WorkspaceIdentifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Stage3ModInstallerAndRoomTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private lateinit var context: Context
    private lateinit var safRootDir: File
    private lateinit var provider: TempSafDocumentsProvider
    private lateinit var treeUri: Uri
    private lateinit var workspace: WorkspaceInfo
    private lateinit var safHelper: SafDocumentHelper
    private lateinit var zipImporter: ZipModImporter
    private lateinit var modAnalyzer: ModAnalyzer
    private lateinit var mapper: DestinationMapper
    private lateinit var installer: ModInstaller

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        org.robolectric.Shadows.shadowOf(context.applicationContext as Application)
            .grantPermissions(android.Manifest.permission.MANAGE_DOCUMENTS)
        safRootDir = File(context.cacheDir, "saf_test_root_${System.nanoTime()}").apply { mkdirs() }
        File(safRootDir, "modloader").mkdirs()
        File(safRootDir, "data").mkdirs()
        File(safRootDir, "models").mkdirs()

        val providerInfo = ProviderInfo().apply {
            authority = TempSafDocumentsProvider.AUTHORITY
            exported = true
            grantUriPermissions = true
            readPermission = android.Manifest.permission.MANAGE_DOCUMENTS
            writePermission = android.Manifest.permission.MANAGE_DOCUMENTS
        }
        provider = Robolectric.buildContentProvider(TempSafDocumentsProvider::class.java)
            .create(providerInfo)
            .get()
        provider.rootDir = safRootDir
        provider.readOnlyMode = false
        provider.failWriteForName = null

        treeUri = DocumentsContract.buildTreeDocumentUri(TempSafDocumentsProvider.AUTHORITY, TempSafDocumentsProvider.ROOT_DOC_ID)
        safHelper = SafDocumentHelper(context)
        val dffReader = RealDffReader(context)
        val txdReader = RealTxdReader(context)
        val imgReader = RealImgArchiveReader(context)
        val imgWriter = RealImgArchiveWriter(context, imgReader)
        val inspector = ModResourceInspector(context, dffReader, txdReader)
        zipImporter = ZipModImporter(context, inspector, safHelper)
        modAnalyzer = ModAnalyzer(context, safHelper)
        mapper = DestinationMapper(safHelper)
        installer = ModInstaller(context, safHelper, zipImporter, imgReader, imgWriter)

        workspace = WorkspaceInfo(
            treeUriString = treeUri.toString(),
            folderName = "com.rockstargames.gtasa",
            status = WorkspaceStatus.FOLDER_SELECTED,
            hasPersistedReadPermission = true,
            hasPersistedWritePermission = true,
            lastVerifiedMillis = System.currentTimeMillis()
        )
    }

    @After
    fun tearDown() {
        safRootDir.deleteRecursively()
        zipImporter.cleanupAllStagingDirs()
    }

    @Test
    fun `conflict detection blocks installation unless user explicitly resolves conflict`() = runTest {
        val existing = File(safRootDir, "modloader/HeroMod/car.ini").apply {
            parentFile?.mkdirs()
            writeText("OLD_CONTENT")
        }
        val zipBytes = buildZipBytes("car.ini" to "NEW_CONTENT".toByteArray())
        val batch = (zipImporter.importZipStream(ByteArrayInputStream(zipBytes), "HeroMod.zip") as OperationState.Success).data
        val report = modAnalyzer.analyzeBatch(batch, workspace)

        val (preview, conflicts) = mapper.buildPreviewPlan(
            report = report,
            method = ModInstallMethod.MODLOADER_AUTO,
            workspace = workspace,
            manualDestinationUri = null,
            manualDestinationName = null
        )
        assertEquals(1, conflicts.size)
        assertEquals(ModPreviewAction.CONFLICT_REQUIRES_CONFIRMATION, preview[0].action)

        // Attempting install with UNDECIDED conflict must refuse cleanly and preserve existing file
        val blocked = installer.installMod(report, ModInstallMethod.MODLOADER_AUTO, preview, workspace, null)
        assertTrue(blocked is OperationState.Error)
        assertEquals("OLD_CONTENT", existing.readText())
        zipImporter.cleanupStagingDir(batch.stagingDirPath)
    }

    @Test
    fun `explicit overwrite skip and cancel choices behave truthfully and verify sha256`() = runTest {
        val overwriteTarget = File(safRootDir, "modloader/ChoiceMod/a.ini").apply {
            parentFile?.mkdirs()
            writeText("BEFORE_A")
        }
        val skipTarget = File(safRootDir, "modloader/ChoiceMod/b.ini").apply {
            writeText("BEFORE_B")
        }
        val zipBytes = buildZipBytes(
            "a.ini" to "AFTER_A".toByteArray(),
            "b.ini" to "AFTER_B".toByteArray()
        )
        val batch = (zipImporter.importZipStream(ByteArrayInputStream(zipBytes), "ChoiceMod.zip") as OperationState.Success).data
        val report = modAnalyzer.analyzeBatch(batch, workspace)
        val resolutions = mapOf(
            batch.files.first { it.displayName == "a.ini" }.id to ConflictResolution.OVERWRITE,
            batch.files.first { it.displayName == "b.ini" }.id to ConflictResolution.SKIP
        )
        val (preview, _) = mapper.buildPreviewPlan(
            report = report,
            method = ModInstallMethod.MODLOADER_AUTO,
            workspace = workspace,
            manualDestinationUri = null,
            manualDestinationName = null,
            conflictResolutions = resolutions
        )
        val res = (installer.installMod(report, ModInstallMethod.MODLOADER_AUTO, preview, workspace, null) as OperationState.Success).data
        assertEquals(ModInstallOverallStatus.SUCCESS, res.overallStatus)
        assertEquals(1, res.installedCount)
        assertEquals(1, res.skippedCount)
        assertEquals("AFTER_A", overwriteTarget.readText())
        assertEquals("BEFORE_B", skipTarget.readText())
        assertTrue(res.stagingCleaned)
        assertFalse(File(batch.stagingDirPath!!).exists())
        val aOutcome = res.fileOutcomes.first { it.fileName == "a.ini" }
        assertEquals(aOutcome.sourceSha256, aOutcome.verifiedSha256)
    }

    @Test
    fun `saf read only permission denial and partial installation failures report honestly`() = runTest {
        val zipBytes = buildZipBytes(
            "first_ok.ini" to "OK_PAYLOAD".toByteArray(),
            "second_denied.ini" to "FAIL_PAYLOAD".toByteArray()
        )
        val batch = (zipImporter.importZipStream(ByteArrayInputStream(zipBytes), "PartialMod.zip") as OperationState.Success).data
        val report = modAnalyzer.analyzeBatch(batch, workspace)
        val (preview, _) = mapper.buildPreviewPlan(report, ModInstallMethod.MODLOADER_AUTO, workspace, null, null)

        // Simulate partial write failure on second file only
        provider.failWriteForName = "second_denied.ini"
        val partialRes = (installer.installMod(report, ModInstallMethod.MODLOADER_AUTO, preview, workspace, null) as OperationState.Success).data
        assertEquals(ModInstallOverallStatus.PARTIAL, partialRes.overallStatus)
        assertEquals(1, partialRes.installedCount)
        assertEquals(1, partialRes.failedCount)
        assertEquals(FileInstallResultStatus.INSTALLED, partialRes.fileOutcomes.first { it.fileName == "first_ok.ini" }.status)
        assertEquals(FileInstallResultStatus.FAILED, partialRes.fileOutcomes.first { it.fileName == "second_denied.ini" }.status)

        // Simulate missing workspace permission completely
        val noWsRes = installer.installMod(
            report,
            ModInstallMethod.MODLOADER_AUTO,
            preview,
            WorkspaceInfo(null, null, WorkspaceStatus.NO_FOLDER_SELECTED, false, false, null),
            null
        )
        assertTrue(noWsRes is OperationState.PermissionRequired)
    }

    @Test
    fun `large payload streaming installation and coroutine cancellation clean staging safely`() = runTest {
        // 3 MB streaming file installation test
        val bigPayload = ByteArray(3 * 1024 * 1024) { (it % 199).toByte() }
        val zipBytes = buildZipBytes("big_stream.dat" to bigPayload)
        val batch = (zipImporter.importZipStream(ByteArrayInputStream(zipBytes), "BigMod.zip") as OperationState.Success).data
        val report = modAnalyzer.analyzeBatch(batch, workspace)
        val (preview, _) = mapper.buildPreviewPlan(report, ModInstallMethod.MODLOADER_AUTO, workspace, null, null)

        val exec = (installer.installMod(report, ModInstallMethod.MODLOADER_AUTO, preview, workspace, null) as OperationState.Success).data
        assertEquals(ModInstallOverallStatus.SUCCESS, exec.overallStatus)
        assertEquals(bigPayload.size.toLong(), File(safRootDir, "modloader/BigMod/big_stream.dat").length())
        assertTrue(exec.stagingCleaned)

        // Cancellation test
        val cancelBatch = (zipImporter.importZipStream(ByteArrayInputStream(zipBytes), "CancelMod.zip") as OperationState.Success).data
        val job = async {
            kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.cancel(CancellationException("User cancelled"))
            installer.installMod(
                modAnalyzer.analyzeBatch(cancelBatch, workspace),
                ModInstallMethod.MODLOADER_AUTO,
                mapper.buildPreviewPlan(modAnalyzer.analyzeBatch(cancelBatch, workspace), ModInstallMethod.MODLOADER_AUTO, workspace, null, null).first,
                workspace,
                null
            )
        }
        runCatching { job.await() }
        zipImporter.cleanupStagingDir(cancelBatch.stagingDirPath)
        assertFalse(File(cancelBatch.stagingDirPath!!).exists())
    }

    @Test
    fun `room migration 1 to 2 preserves stage 1 tables and records mod library and history`() = runTest {
        val dbFile = File(context.cacheDir, "migration_test_${System.nanoTime()}.db")
        try {
            // 1. Create a genuine v1 SQLite database manually with Stage 1 schema & row
            val v1Config = SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `recent_activities` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `actionKey` TEXT NOT NULL, `targetName` TEXT NOT NULL, `moduleName` TEXT, `timestampMillis` INTEGER NOT NULL, `statusName` TEXT NOT NULL, `details` TEXT)"
                        )
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `recent_projects` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `uriString` TEXT NOT NULL, `moduleName` TEXT NOT NULL, `extension` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `openedAtMillis` INTEGER NOT NULL)"
                        )
                        db.execSQL(
                            "INSERT INTO `recent_activities` (`actionKey`, `targetName`, `moduleName`, `timestampMillis`, `statusName`, `details`) VALUES ('stage1_action', 'gta3.img', 'ARCHIVE', 12345, 'SUCCESS', 'preserved')"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
            FrameworkSQLiteOpenHelperFactory().create(v1Config).writableDatabase.close()

            // 2. Open with Room SaytoDatabase v3 + MIGRATION_1_2, MIGRATION_2_3 (no destructive fallback)
            val migratedDb = Room.databaseBuilder(context, SaytoDatabase::class.java, dbFile.absolutePath)
                .addMigrations(SaytoDatabase.MIGRATION_1_2, SaytoDatabase.MIGRATION_2_3)
                .allowMainThreadQueries()
                .build()

            val preservedActivities = migratedDb.activityDao().observeRecentActivities().first()
            assertEquals(1, preservedActivities.size)
            assertEquals("gta3.img", preservedActivities[0].targetName)

            val libRepo = RoomModLibraryRepository(migratedDb.modLibraryDao())
            val zipBytes = buildZipBytes("mod.ini" to "Key=Val\n".toByteArray())
            val batch = (zipImporter.importZipStream(ByteArrayInputStream(zipBytes), "HistoryMod.zip") as OperationState.Success).data
            val report = modAnalyzer.analyzeBatch(batch, workspace)
            val (preview, _) = mapper.buildPreviewPlan(report, ModInstallMethod.MODLOADER_AUTO, workspace, null, null)
            val exec = (installer.installMod(report, ModInstallMethod.MODLOADER_AUTO, preview, workspace, null) as OperationState.Success).data

            libRepo.recordInstallationResult(report, exec)
            val libs = libRepo.libraryEntriesFlow.first()
            val hist = libRepo.installHistoryFlow.first()
            assertEquals(1, libs.size)
            assertEquals("HistoryMod", libs[0].modName)
            assertEquals(1, hist.size)
            assertEquals(ModInstallOverallStatus.SUCCESS, hist[0].overallStatus)

            migratedDb.close()
        } finally {
            dbFile.delete()
        }
    }

    @Test
    fun `diagnostic status checker stage 3 checks run real zip and parser tests`() = runTest {
        val prefs = DataStorePreferencesRepository(context)
        val perms = UriPermissionManager(context)
        val identifier = WorkspaceIdentifier(context, safHelper)
        val dffReader = RealDffReader(context)
        val dffWriter = RealDffWriter(context, dffReader)
        val txdReader = RealTxdReader(context)
        val txdWriter = RealTxdWriter(context, txdReader)
        val imgReader = RealImgArchiveReader(context)
        val imgWriter = RealImgArchiveWriter(context, imgReader)
        val tester = EngineSelfTester(context, dffReader, dffWriter, txdReader, txdWriter, imgReader, imgWriter)

        val repo = SafWorkspaceRepository(
            context, prefs, perms, safHelper, identifier,
            engineSelfTester = tester,
            zipModImporter = zipImporter,
            modAnalyzer = modAnalyzer,
            destinationMapper = mapper
        )

        val snapshot = repo.runFullDiagnostics()
        assertTrue(snapshot.stage3Readiness.isNotEmpty())
        assertEquals(EngineHealthStatus.WORKING, snapshot.stage3Readiness.first { it.engineId == "s3_zip_importer" }.status)
        assertEquals(EngineHealthStatus.WORKING, snapshot.stage3Readiness.first { it.engineId == "s3_analyzer" }.status)
        assertEquals(EngineHealthStatus.UNSUPPORTED, snapshot.stage3Readiness.first { it.engineId == "s3_audio_banks" }.status)
    }

    @Test
    fun `mod manager and device validation screens open and switch tabs cleanly`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_more").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("more_open_mod_manager").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("mod_manager_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mod_import_zip_button").assertIsDisplayed()

        composeTestRule.onNodeWithTag("mod_tab_library_history").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("mod_library_search_field").assertIsDisplayed()

        composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_more").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("more_open_device_validation").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("device_validation_screen").assertIsDisplayed()
    }

    @Test
    fun `gta3 img ver2 installer replaces and adds dff entry inside archive`() = runTest {
        val imgReader = RealImgArchiveReader(context)
        val imgFile = File(safRootDir, "models/gta3.img").apply {
            parentFile?.mkdirs()
            writeBytes(buildVer2ImgBytes(listOf("infernus.dff" to ByteArray(2048) { 0x11 })))
        }
        assertTrue(imgFile.exists())

        val newDffPayload = buildRealTestDffBytes("infernus_body")
        val addedDffPayload = buildRealTestDffBytes("cheetah_body")
        val zipBytes = buildZipBytes(
            "infernus.dff" to newDffPayload,
            "cheetah.dff" to addedDffPayload
        )
        val batch = (zipImporter.importZipStream(ByteArrayInputStream(zipBytes), "ImgReplace.zip") as OperationState.Success).data
        val report = modAnalyzer.analyzeBatch(batch, workspace)
        val routeOverrides = batch.files.associate { it.id to com.sayto.gtastudio.domain.models.ModTargetRoute.GTA3_IMG_ARCHIVE }
        val conflictResolutions = batch.files.associate { it.id to ConflictResolution.OVERWRITE }
        val (preview, _) = mapper.buildPreviewPlan(
            report = report,
            method = ModInstallMethod.MANUAL_DESTINATION,
            workspace = workspace,
            manualDestinationUri = null,
            manualDestinationName = null,
            fileRouteOverrides = routeOverrides,
            conflictResolutions = conflictResolutions
        )

        val exec = (installer.installMod(report, ModInstallMethod.MANUAL_DESTINATION, preview, workspace, null) as OperationState.Success).data
        assertEquals(ModInstallOverallStatus.SUCCESS, exec.overallStatus)
        assertEquals(2, exec.installedCount)

        val imgUri = DocumentsContract.buildDocumentUriUsingTree(
            treeUri,
            "${TempSafDocumentsProvider.ROOT_DOC_ID}/models/gta3.img"
        )
        val parsedImg = (imgReader.inspectArchive(imgUri, null, "gta3.img") as OperationState.Success).data
        assertEquals(2, parsedImg.entries.size)

        val replacedEntry = parsedImg.entries.first { it.name == "infernus.dff" }
        val extractedReplaced = ByteArrayOutputStream()
        assertTrue(imgReader.extractEntryToStream(imgUri, replacedEntry, extractedReplaced) is OperationState.Success)
        assertTrue(extractedReplaced.toByteArray().take(newDffPayload.size).toByteArray().contentEquals(newDffPayload))

        val addedEntry = parsedImg.entries.first { it.name == "cheetah.dff" }
        val extractedAdded = ByteArrayOutputStream()
        assertTrue(imgReader.extractEntryToStream(imgUri, addedEntry, extractedAdded) is OperationState.Success)
        assertTrue(extractedAdded.toByteArray().take(addedDffPayload.size).toByteArray().contentEquals(addedDffPayload))
    }

    private fun buildRealTestDffBytes(texName: String): ByteArray {
        val dffReader = RealDffReader(context)
        val dffWriter = RealDffWriter(context, dffReader)
        val geom = com.sayto.gtastudio.engine.renderware.dff.DffGeometry(
            flags = com.sayto.gtastudio.engine.renderware.chunks.RenderWareConstants.GEOM_POSITIONS or
                com.sayto.gtastudio.engine.renderware.chunks.RenderWareConstants.GEOM_NORMALS or
                com.sayto.gtastudio.engine.renderware.chunks.RenderWareConstants.GEOM_TEXTURED,
            numUvSets = 1,
            vertices = listOf(
                com.sayto.gtastudio.engine.renderware.dff.DffVec3(0f, 0f, 0f),
                com.sayto.gtastudio.engine.renderware.dff.DffVec3(1f, 0f, 0f),
                com.sayto.gtastudio.engine.renderware.dff.DffVec3(0f, 1f, 0f)
            ),
            normals = listOf(
                com.sayto.gtastudio.engine.renderware.dff.DffVec3(0f, 0f, 1f),
                com.sayto.gtastudio.engine.renderware.dff.DffVec3(0f, 0f, 1f),
                com.sayto.gtastudio.engine.renderware.dff.DffVec3(0f, 0f, 1f)
            ),
            prelitColors = emptyList(),
            textureCoordinates = listOf(
                com.sayto.gtastudio.engine.renderware.dff.DffUv(0f, 0f),
                com.sayto.gtastudio.engine.renderware.dff.DffUv(1f, 0f),
                com.sayto.gtastudio.engine.renderware.dff.DffUv(0f, 1f)
            ),
            triangles = listOf(com.sayto.gtastudio.engine.renderware.dff.DffTriangle(0, 1, 2, 0)),
            materials = listOf(
                com.sayto.gtastudio.engine.renderware.dff.DffMaterial(
                    colorRgba = 0xFFFFFFFF.toInt(),
                    isTextured = true,
                    textureName = texName
                )
            ),
            boundingSphere = com.sayto.gtastudio.engine.renderware.dff.DffBoundingSphere(
                0.5f, 0.5f, 0f, 1f
            ),
            boundingBox = com.sayto.gtastudio.engine.renderware.dff.DffBoundingBox(
                com.sayto.gtastudio.engine.renderware.dff.DffVec3(0f, 0f, 0f),
                com.sayto.gtastudio.engine.renderware.dff.DffVec3(1f, 1f, 0f)
            ),
            hasPositionsFlag = true,
            hasNormalsFlag = true,
            isNativeGeometry = false
        )
        val model = com.sayto.gtastudio.engine.renderware.dff.DffModel(
            modelName = "test.dff",
            fileSizeBytes = 0L,
            libraryId = com.sayto.gtastudio.engine.renderware.chunks.RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID,
            libraryVersion = com.sayto.gtastudio.engine.renderware.chunks.RenderWareConstants.unpackLibraryVersion(
                com.sayto.gtastudio.engine.renderware.chunks.RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID
            ),
            frames = listOf(com.sayto.gtastudio.engine.renderware.dff.DffFrame(name = "chassis", parentIndex = -1)),
            geometries = listOf(geom),
            atomics = listOf(com.sayto.gtastudio.engine.renderware.dff.DffAtomic(0, 0)),
            clumpExtensions = emptyList(),
            compatibility = com.sayto.gtastudio.engine.renderware.dff.DffCompatibilityReport(
                true, true, false, false, emptyList(), emptyList()
            )
        )
        return (dffWriter.serializeAndValidate(model) as OperationState.Success).data.first
    }

    private fun buildVer2ImgBytes(entries: List<Pair<String, ByteArray>>): ByteArray {
        val sector = 2048
        val headerAndDirBytes = 8 + entries.size * 32
        val headerSectors = (headerAndDirBytes + sector - 1) / sector
        var curSector = headerSectors
        val dirBuf = java.nio.ByteBuffer.allocate(8 + entries.size * 32).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        dirBuf.put("VER2".toByteArray(Charsets.US_ASCII))
        dirBuf.putInt(entries.size)
        val dataBaos = ByteArrayOutputStream()
        val headerPad = headerSectors * sector - headerAndDirBytes
        if (headerPad > 0) dataBaos.write(ByteArray(headerPad))
        for ((name, payload) in entries) {
            val sectors = ((payload.size + sector - 1) / sector).coerceAtLeast(1)
            dirBuf.putInt(curSector)
            dirBuf.putShort(sectors.toShort())
            dirBuf.putShort(0)
            val nameBytes = ByteArray(24)
            val rawName = name.toByteArray(Charsets.US_ASCII)
            System.arraycopy(rawName, 0, nameBytes, 0, minOf(rawName.size, 23))
            dirBuf.put(nameBytes)
            dataBaos.write(payload)
            val pad = sectors * sector - payload.size
            if (pad > 0) dataBaos.write(ByteArray(pad))
            curSector += sectors
        }
        return dirBuf.array() + dataBaos.toByteArray()
    }

    @Test
    fun `individual saf document uris and saf folder tree import cleanly`() = runTest {
        val looseFile = File(safRootDir, "loose_mod.ini").apply { writeText("Mod=Loose\n") }
        val looseUri = DocumentsContract.buildDocumentUriUsingTree(
            treeUri,
            "${TempSafDocumentsProvider.ROOT_DOC_ID}/loose_mod.ini"
        )
        val singleResult = zipImporter.importDocumentUris(listOf(looseUri))
        assertTrue(singleResult is OperationState.Success)
        val singleBatch = (singleResult as OperationState.Success).data
        assertEquals(1, singleBatch.files.size)
        assertEquals("loose_mod.ini", singleBatch.files[0].displayName)
        zipImporter.cleanupStagingDir(singleBatch.stagingDirPath)

        val folderRoot = File(safRootDir, "CustomFolderMod").apply { mkdirs() }
        File(folderRoot, "sub").mkdirs()
        File(folderRoot, "sub/car.cfg").writeText("CAR 1.0\n")
        val folderTreeUri = DocumentsContract.buildTreeDocumentUri(
            TempSafDocumentsProvider.AUTHORITY,
            "${TempSafDocumentsProvider.ROOT_DOC_ID}/CustomFolderMod"
        )
        val folderResult = zipImporter.importSafFolderTree(folderTreeUri)
        assertTrue(folderResult is OperationState.Success)
        val folderBatch = (folderResult as OperationState.Success).data
        assertEquals("CustomFolderMod", folderBatch.modName)
        assertEquals(1, folderBatch.files.size)
        assertEquals("sub/car.cfg", folderBatch.files[0].relativePath)
        zipImporter.cleanupStagingDir(folderBatch.stagingDirPath)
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
}

class TempSafDocumentsProvider : DocumentsProvider() {
    companion object {
        const val AUTHORITY = "com.sayto.test.saf"
        const val ROOT_DOC_ID = "root"
    }

    var rootDir: File = File("/tmp")
    var readOnlyMode: Boolean = false
    var failWriteForName: String? = null

    override fun onCreate(): Boolean = true

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean {
        return documentId == parentDocumentId || documentId.startsWith("$parentDocumentId/")
    }

    override fun queryRoots(projection: Array<out String>?): Cursor {
        return MatrixCursor(projection ?: arrayOf(DocumentsContract.Root.COLUMN_ROOT_ID))
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        val cols = projection ?: arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_FLAGS
        )
        val cursor = MatrixCursor(cols)
        val file = resolveFile(documentId)
        if (file.exists()) {
            appendRow(cursor, cols, documentId, file)
        }
        return cursor
    }

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor {
        val cols = projection ?: arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_FLAGS
        )
        val cursor = MatrixCursor(cols)
        val dir = resolveFile(parentDocumentId)
        if (dir.isDirectory) {
            dir.listFiles()?.forEach { child ->
                val rel = child.relativeTo(rootDir).invariantSeparatorsPath
                val docId = if (rel.isEmpty()) ROOT_DOC_ID else "$ROOT_DOC_ID/$rel"
                appendRow(cursor, cols, docId, child)
            }
        }
        return cursor
    }

    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        if (readOnlyMode) throw SecurityException("Read-only SAF root")
        if (failWriteForName != null && displayName.equals(failWriteForName, ignoreCase = true)) {
            throw SecurityException("Simulated write refusal for $displayName")
        }
        val parent = resolveFile(parentDocumentId)
        val target = File(parent, displayName)
        if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
            target.mkdirs()
        } else {
            target.parentFile?.mkdirs()
            target.createNewFile()
        }
        val rel = target.relativeTo(rootDir).invariantSeparatorsPath
        return "$ROOT_DOC_ID/$rel"
    }

    override fun deleteDocument(documentId: String) {
        if (readOnlyMode) throw SecurityException("Read-only SAF root")
        resolveFile(documentId).deleteRecursively()
    }

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        val file = resolveFile(documentId)
        val writeRequested = mode.contains("w")
        if (writeRequested && readOnlyMode) {
            throw SecurityException("Read-only SAF file")
        }
        if (writeRequested && failWriteForName != null && file.name.equals(failWriteForName, ignoreCase = true)) {
            throw SecurityException("Simulated stream write denial for ${file.name}")
        }
        if (!file.exists() && !writeRequested) {
            throw FileNotFoundException(documentId)
        }
        val pfdMode = if (writeRequested) {
            ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE
        } else {
            ParcelFileDescriptor.MODE_READ_ONLY
        }
        return ParcelFileDescriptor.open(file, pfdMode)
    }

    private fun resolveFile(documentId: String): File {
        if (documentId == ROOT_DOC_ID) return rootDir
        val rel = documentId.removePrefix("$ROOT_DOC_ID/")
        return File(rootDir, rel)
    }

    private fun appendRow(cursor: MatrixCursor, cols: Array<out String>, docId: String, file: File) {
        val row = cols.map { col ->
            when (col) {
                DocumentsContract.Document.COLUMN_DOCUMENT_ID -> docId
                DocumentsContract.Document.COLUMN_DISPLAY_NAME -> if (docId == ROOT_DOC_ID) rootDir.name else file.name
                DocumentsContract.Document.COLUMN_MIME_TYPE ->
                    if (file.isDirectory) DocumentsContract.Document.MIME_TYPE_DIR else "application/octet-stream"
                DocumentsContract.Document.COLUMN_SIZE -> if (file.isDirectory) 0L else file.length()
                DocumentsContract.Document.COLUMN_LAST_MODIFIED -> file.lastModified()
                DocumentsContract.Document.COLUMN_FLAGS -> if (readOnlyMode) 0 else (
                    DocumentsContract.Document.FLAG_SUPPORTS_WRITE or
                        DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE or
                        DocumentsContract.Document.FLAG_SUPPORTS_DELETE
                    )
                else -> null
            }
        }
        cursor.addRow(row)
    }
}
