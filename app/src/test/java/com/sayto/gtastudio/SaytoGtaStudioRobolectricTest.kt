package com.sayto.gtastudio

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.sayto.gtastudio.data.preferences.DataStorePreferencesRepository
import com.sayto.gtastudio.data.workspace.SafWorkspaceRepository
import com.sayto.gtastudio.domain.models.ActivityStatus
import com.sayto.gtastudio.domain.models.AppLanguage
import com.sayto.gtastudio.domain.models.DiagnosticReportSnapshot
import com.sayto.gtastudio.domain.models.DiagnosticStatus
import com.sayto.gtastudio.domain.models.ExplorerFilter
import com.sayto.gtastudio.domain.models.ExplorerNodeItem
import com.sayto.gtastudio.domain.models.FileInspectionDetails
import com.sayto.gtastudio.domain.models.FolderPermissionDiagnostics
import com.sayto.gtastudio.domain.models.GameCompatibilityDiagnostics
import com.sayto.gtastudio.domain.models.GamePackageType
import com.sayto.gtastudio.domain.models.GtaFileCategory
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.RecentActivityItem
import com.sayto.gtastudio.domain.models.RecentProjectEntry
import com.sayto.gtastudio.domain.models.RequiredFileStatus
import com.sayto.gtastudio.domain.models.RequiredGameFileCheck
import com.sayto.gtastudio.domain.models.SelectedFileMetadata
import com.sayto.gtastudio.domain.models.StorageDiagnostics
import com.sayto.gtastudio.domain.models.StudioModule
import com.sayto.gtastudio.domain.models.TextureItem
import com.sayto.gtastudio.domain.models.WorkspaceAnalysis
import com.sayto.gtastudio.domain.models.WorkspaceFileEntry
import com.sayto.gtastudio.domain.models.WorkspaceInfo
import com.sayto.gtastudio.domain.models.WorkspaceStatus
import com.sayto.gtastudio.domain.models.CompatibilityVerdict
import com.sayto.gtastudio.domain.repositories.ActivityHistoryRepository
import com.sayto.gtastudio.domain.repositories.WorkspaceRepository
import com.sayto.gtastudio.features.diagnostics.DiagnosticsViewModel
import com.sayto.gtastudio.features.explorer.FileExplorerViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SaytoGtaStudioRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `dashboard renders in arabic by default and navigates across modules`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dashboard_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("workspace_status_card").assertIsDisplayed()

        // Navigate to Vehicle Studio (scroll LazyColumn first)
        composeTestRule.onNodeWithTag("dashboard_screen")
            .performScrollToNode(hasTestTag("module_card_vehicle"))
        composeTestRule.onNodeWithTag("module_card_vehicle").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("vehicle_studio_screen").assertIsDisplayed()

        // Navigate to Texture Studio
        composeTestRule.onNodeWithTag("nav_textures").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("texture_studio_screen").assertIsDisplayed()

        // Navigate to Archive Manager
        composeTestRule.onNodeWithTag("nav_archives").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("archive_manager_screen").assertIsDisplayed()

        // Return to Dashboard and open Diagnostics
        composeTestRule.onNodeWithTag("nav_dashboard").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dashboard_screen")
            .performScrollToNode(hasTestTag("dashboard_diagnostics_shortcut"))
        composeTestRule.onNodeWithTag("dashboard_diagnostics_shortcut").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("diagnostics_screen").assertIsDisplayed()

        // Back and open File Explorer
        composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dashboard_screen")
            .performScrollToNode(hasTestTag("quick_action_browse_files"))
        composeTestRule.onNodeWithTag("quick_action_browse_files").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("file_explorer_screen").assertIsDisplayed()
    }

    @Test
    fun `settings switches between arabic and english without crash`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dashboard_settings_shortcut").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_screen").assertIsDisplayed()

        composeTestRule.onNodeWithTag("settings_lang_english").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_lang_arabic").performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun `preferences persist language and workspace uri across reads`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = DataStorePreferencesRepository(context)

        val initial = repo.settingsFlow.first()
        assertEquals(AppLanguage.ARABIC, initial.language)

        repo.setLanguage(AppLanguage.ENGLISH)
        val updated = repo.settingsFlow.first()
        assertEquals(AppLanguage.ENGLISH, updated.language)

        val testUri = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AGTA_SA")
        repo.saveWorkspaceSelection(testUri, "GTA_SA")
        assertEquals(testUri.toString(), repo.savedWorkspaceUriFlow.first())
        assertEquals("GTA_SA", repo.savedWorkspaceNameFlow.first())

        repo.clearWorkspaceSelection()
        assertEquals(null, repo.savedWorkspaceUriFlow.first())
    }

    @Test
    fun `gta file classification and explorer filter logic work accurately`() {
        val entries = listOf(
            WorkspaceFileEntry("models", "uri://models", "vnd.android.document/directory", true, 0, 0, ""),
            WorkspaceFileEntry("infernus.dff", "uri://infernus.dff", "application/octet-stream", false, 4096, 1000, "dff"),
            WorkspaceFileEntry("infernus.txd", "uri://infernus.txd", "application/octet-stream", false, 2048, 1000, "txd"),
            WorkspaceFileEntry("gta3.img", "uri://gta3.img", "application/octet-stream", false, 102400, 1000, "img"),
            WorkspaceFileEntry("vehicles.ide", "uri://vehicles.ide", "text/plain", false, 1200, 1000, "ide"),
            WorkspaceFileEntry("ped.ifp", "uri://ped.ifp", "application/octet-stream", false, 3000, 1000, "ifp"),
            WorkspaceFileEntry("vehicles.col", "uri://vehicles.col", "application/octet-stream", false, 1500, 1000, "col"),
            WorkspaceFileEntry("radio.ogg", "uri://radio.ogg", "audio/ogg", false, 5000, 1000, "ogg")
        )

        assertEquals(GtaFileCategory.FOLDER, SafWorkspaceRepository.classifyEntry(entries[0]))
        assertEquals(GtaFileCategory.MODEL_3D, SafWorkspaceRepository.classifyEntry(entries[1]))
        assertEquals(GtaFileCategory.TEXTURE_DICTIONARY, SafWorkspaceRepository.classifyEntry(entries[2]))
        assertEquals(GtaFileCategory.ARCHIVE, SafWorkspaceRepository.classifyEntry(entries[3]))
        assertEquals(GtaFileCategory.ITEM_DEFINITION, SafWorkspaceRepository.classifyEntry(entries[4]))
        assertEquals(GtaFileCategory.ANIMATION, SafWorkspaceRepository.classifyEntry(entries[5]))
        assertEquals(GtaFileCategory.COLLISION, SafWorkspaceRepository.classifyEntry(entries[6]))
        assertEquals(GtaFileCategory.AUDIO, SafWorkspaceRepository.classifyEntry(entries[7]))

        val fakeRepo = FakeWorkspaceRepository(entries)
        val explorerVm = FileExplorerViewModel(fakeRepo)

        val dffNode = ExplorerNodeItem(entries[1], GtaFileCategory.MODEL_3D, "GTA/infernus.dff", "uri://root", "GTA")
        val ideNode = ExplorerNodeItem(entries[4], GtaFileCategory.ITEM_DEFINITION, "GTA/vehicles.ide", "uri://root", "GTA")

        assertTrue(explorerVm.matchesFilter(dffNode, ExplorerFilter.MODELS_3D))
        assertFalse(explorerVm.matchesFilter(ideNode, ExplorerFilter.MODELS_3D))
        assertTrue(explorerVm.matchesFilter(ideNode, ExplorerFilter.CONFIGS))
    }

    @Test
    fun `diagnostics checks report real storage and never mutate files`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        org.robolectric.shadows.ShadowStatFs.registerStats(
            context.filesDir.absolutePath,
            1_000_000,
            600_000,
            500_000
        )
        val prefs = DataStorePreferencesRepository(context)
        val helper = com.sayto.gtastudio.storage.documentpicker.SafDocumentHelper(context)
        val perms = com.sayto.gtastudio.storage.permissions.UriPermissionManager(context)
        val identifier = com.sayto.gtastudio.storage.workspaceaccess.WorkspaceIdentifier(context, helper)
        val wsRepo = SafWorkspaceRepository(context, prefs, perms, helper, identifier)

        val storage = wsRepo.checkStorageAvailabilityOnly()
        assertTrue("Expected positive internal storage total", storage.totalBytes > 0L)
        assertTrue("Expected non-negative available storage", storage.availableBytes >= 0L)

        val report = wsRepo.runFullDiagnostics()
        assertFalse("No workspace selected initially", report.folderPermissions.hasSelectedFolder)
        assertEquals(6, report.requiredFiles.size)
        assertTrue(report.requiredFiles.all { it.status == RequiredFileStatus.NOT_ACCESSIBLE })

        val vm = DiagnosticsViewModel(wsRepo, NoOpHistoryRepository())
        val plainReport = vm.buildPlainTextReport(report, isArabic = false)
        assertTrue(plainReport.contains("SAYTO GTA Studio"))
        assertTrue(plainReport.contains("gta3.img"))
    }

    @Test
    fun `stage 2 launch coordinator routes and consumes pending studio files accurately`() {
        val coordinator = com.sayto.gtastudio.core.navigation.StudioLaunchCoordinator()
        coordinator.requestOpen(
            uriString = "content://test/infernus.dff",
            fileName = "infernus.dff",
            extension = "DFF",
            targetRoute = com.sayto.gtastudio.core.navigation.Routes.ROUTE_VEHICLE_STUDIO
        )
        assertEquals(null, coordinator.consumeForRoute(com.sayto.gtastudio.core.navigation.Routes.ROUTE_TEXTURE_STUDIO))
        val consumed = coordinator.consumeForRoute(com.sayto.gtastudio.core.navigation.Routes.ROUTE_VEHICLE_STUDIO)
        assertEquals("infernus.dff", consumed?.fileName)
        assertEquals("dff", consumed?.extension)
        assertEquals(null, coordinator.consumeForRoute(com.sayto.gtastudio.core.navigation.Routes.ROUTE_VEHICLE_STUDIO))
    }

    @Test
    fun `stage 2 engine self tester verifies dff txd img and diagnostics report`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dffReader = com.sayto.gtastudio.engine.renderware.dff.RealDffReader(context)
        val dffWriter = com.sayto.gtastudio.engine.renderware.dff.RealDffWriter(context, dffReader)
        val txdReader = com.sayto.gtastudio.engine.renderware.txd.RealTxdReader(context)
        val txdWriter = com.sayto.gtastudio.engine.renderware.txd.RealTxdWriter(context, txdReader)
        val imgReader = com.sayto.gtastudio.engine.img.RealImgArchiveReader(context)
        val imgWriter = com.sayto.gtastudio.engine.img.RealImgArchiveWriter(context, imgReader)

        val tester = com.sayto.gtastudio.engine.diagnostics.EngineSelfTester(
            context, dffReader, dffWriter, txdReader, txdWriter, imgReader, imgWriter
        )
        val results = tester.runAllSelfTests()
        assertEquals(4, results.size)
        assertEquals(com.sayto.gtastudio.domain.models.EngineHealthStatus.WORKING, results[0].status)
        assertEquals(com.sayto.gtastudio.domain.models.EngineHealthStatus.WORKING, results[1].status)
        assertEquals(com.sayto.gtastudio.domain.models.EngineHealthStatus.WORKING, results[2].status)
        assertTrue(
            results[3].status == com.sayto.gtastudio.domain.models.EngineHealthStatus.WORKING ||
                results[3].status == com.sayto.gtastudio.domain.models.EngineHealthStatus.PARTIALLY_WORKING
        )

        val fakeRepo = FakeWorkspaceRepository(emptyList())
        val baseSnap = fakeRepo.runFullDiagnostics().copy(engineDiagnostics = results)
        val vm = DiagnosticsViewModel(fakeRepo, NoOpHistoryRepository())
        val plainReport = vm.buildPlainTextReport(baseSnap, isArabic = false)
        assertTrue(plainReport.contains("[Stage 2 Engines]"))
        assertTrue(plainReport.contains("RenderWare DFF Engine"))
    }

    @Test
    fun `stage 2 wav header writer and parser round trip accurately`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val inspector = com.sayto.gtastudio.engine.audio.AudioMetadataInspector(context)
        val baos = java.io.ByteArrayOutputStream()
        com.sayto.gtastudio.engine.audio.RealAudioConversionEngine.writeWavHeader(
            outputStream = baos,
            pcmDataSize = 176_400L,
            sampleRate = 44100,
            channels = 2,
            bitsPerSample = 16
        )
        val meta = inspector.parseWavHeaderBytes(baos.toByteArray(), "siren.wav")
        assertTrue(meta != null)
        assertEquals(44100, meta!!.sampleRateHz)
        assertEquals(2, meta.channelCount)
        assertEquals(1000L, meta.durationMillis)
        assertTrue(meta.isValidAudio)
    }

    @Test
    fun `stage 2 character and audio studios open cleanly from more sheet`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_more").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("more_open_character").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("character_studio_screen").assertIsDisplayed()

        composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_more").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("more_open_audio").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("audio_studio_screen").assertIsDisplayed()
    }
}

private class NoOpHistoryRepository : ActivityHistoryRepository {
    override val recentActivitiesFlow: Flow<List<RecentActivityItem>> = MutableStateFlow(emptyList())
    override val recentProjectsFlow: Flow<List<RecentProjectEntry>> = MutableStateFlow(emptyList())
    override suspend fun recordActivity(actionKey: String, targetName: String, module: StudioModule?, status: ActivityStatus, details: String?) = Unit
    override suspend fun recordRecentProject(entry: RecentProjectEntry) = Unit
    override suspend fun clearAllActivities() = Unit
    override suspend fun clearRecentProjects() = Unit
}

private class FakeWorkspaceRepository(
    private val entries: List<WorkspaceFileEntry>
) : WorkspaceRepository {
    private val ws = WorkspaceInfo(
        treeUriString = "uri://root",
        folderName = "com.rockstargames.gtasa",
        status = WorkspaceStatus.FOLDER_SELECTED,
        hasPersistedReadPermission = true,
        hasPersistedWritePermission = false,
        lastVerifiedMillis = 1000L,
        analysis = WorkspaceAnalysis(1000L, GamePackageType.ROCKSTAR_OFFICIAL, 1, 7, false, emptyList(), emptyList(), entries, true)
    )

    override suspend fun loadCurrentWorkspace(): WorkspaceInfo = ws
    override suspend fun setWorkspaceFromTreeUri(treeUri: Uri): OperationState<WorkspaceInfo> = OperationState.Success(ws)
    override suspend fun verifyAndRefreshWorkspace(): WorkspaceInfo = ws
    override suspend fun clearWorkspace() = Unit
    override suspend fun listDirectoryEntries(directoryUri: Uri): OperationState<List<WorkspaceFileEntry>> = OperationState.Success(entries)
    override suspend fun readFileMetadata(fileUri: Uri): OperationState<SelectedFileMetadata> = OperationState.Error("unused")
    override suspend fun readImageTextureItem(fileUri: Uri): OperationState<TextureItem> = OperationState.Error("unused")
    override suspend fun readFileHeaderHex(fileUri: Uri, byteCount: Int): OperationState<String> = OperationState.Success("56 45 52 32")
    override suspend fun inspectExplorerFile(entry: WorkspaceFileEntry, relativePath: String): OperationState<FileInspectionDetails> =
        OperationState.Success(FileInspectionDetails(entry, SafWorkspaceRepository.classifyEntry(entry), relativePath, "56 45 52 32", null))
    override suspend fun searchExplorerEntries(startUri: Uri, startFolderName: String, query: String, includeSubdirectories: Boolean): OperationState<List<ExplorerNodeItem>> =
        OperationState.Success(emptyList())
    override suspend fun runFullDiagnostics(): DiagnosticReportSnapshot = DiagnosticReportSnapshot(
        0L, "0.1.0", "1.0.0", "16", 36, "Galaxy A34", listOf("arm64-v8a"),
        GameCompatibilityDiagnostics(CompatibilityVerdict.UNKNOWN, DiagnosticStatus.UNKNOWN, null, null, null, true, listOf("arm64-v8a"), ""),
        FolderPermissionDiagnostics(false, null, null, false, false, false, false, false, DiagnosticStatus.UNKNOWN, ""),
        StorageDiagnostics(100L, 50L, DiagnosticStatus.WARNING, false, ""),
        listOf(RequiredGameFileCheck("gta3.img", "file", RequiredFileStatus.NOT_ACCESSIBLE)),
        emptyList(), emptyList()
    )
    override suspend fun checkFolderPermissionsOnly(): FolderPermissionDiagnostics = runFullDiagnostics().folderPermissions
    override suspend fun checkStorageAvailabilityOnly(): StorageDiagnostics = runFullDiagnostics().storage
}
