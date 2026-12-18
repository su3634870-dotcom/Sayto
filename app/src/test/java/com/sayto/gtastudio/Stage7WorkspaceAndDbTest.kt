package com.sayto.gtastudio

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sayto.gtastudio.core.di.AppContainer
import com.sayto.gtastudio.core.navigation.Routes
import com.sayto.gtastudio.data.history.ModProfileProjectEntity
import com.sayto.gtastudio.data.history.OperationHistoryEntity
import com.sayto.gtastudio.data.history.SavedWorldLocationEntity
import com.sayto.gtastudio.data.history.SaytoDatabase
import com.sayto.gtastudio.data.history.UltimateStudioRepository
import com.sayto.gtastudio.engine.validation.ValidationTier
import com.sayto.gtastudio.features.assets.AssetBrowserViewModel
import com.sayto.gtastudio.features.assets.GtaAssetCategory
import com.sayto.gtastudio.features.batch.BatchEditorViewModel
import com.sayto.gtastudio.features.batch.BatchOperationKind
import com.sayto.gtastudio.features.projects.ProjectManagerViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Stage7WorkspaceAndDbTest {

    @Test
    fun `SaytoDatabase v3 DAO persists locations, profiles, and recovers interrupted operations`(): Unit = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, SaytoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = UltimateStudioRepository(db.ultimateStudioDao())

        repo.ensureDefaultLocationsSeeded()
        repo.addLocation(SavedWorldLocationEntity(label = "LVPD", regionName = "Las Venturas", posX = 2290f, posY = 2420f, posZ = 10.8f))
        val locs = repo.savedLocations.first()
        assertEquals(3, locs.size)

        val p1 = repo.createProfile(ModProfileProjectEntity(name = "Street Pack", description = "Clean", targetPackageId = "com.rockstargames.gtasa", workspaceTreeUri = null, manifestJson = "{}"))
        val p2 = repo.createProfile(ModProfileProjectEntity(name = "Police Pack", description = "LSPD", targetPackageId = "com.sayto.gtasa", workspaceTreeUri = null, manifestJson = "{}"))
        repo.setActiveProfile(p2)
        val profiles = repo.profiles.first()
        assertTrue(profiles.first { it.id == p2 }.isActive)
        assertTrue(!profiles.first { it.id == p1 }.isActive)

        db.ultimateStudioDao().insertOperation(
            OperationHistoryEntity(
                moduleName = "BATCH",
                actionLabel = "TXD_RESIZE",
                targetName = "infernus.txd",
                beforeSnapshotSummary = "512x512",
                afterSnapshotSummary = "Pending",
                status = "IN_PROGRESS"
            )
        )
        val recoveredCount = repo.recoverInterruptedOnStartup()
        assertEquals(1, recoveredCount)
        val ops = repo.operationHistory.first()
        assertEquals("INTERRUPTED", ops.first().status)

        db.close()
        Unit
    }

    @Test
    fun `AdvancedModValidator scores all 5 tiers accurately and exports JSON and Markdown`(): Unit = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val container = AppContainer(ctx)
        val validator = container.advancedModValidator

        // SAFE IPL
        val iplFile = File(ctx.cacheDir, "safe.ipl").apply {
            writeText("inst\n1226, lamppost3, 0, 100.0, 200.0, 13.0, 0.0, 0.0, 0.0, 1.0, -1\nend")
        }
        val safeRep = validator.validateUri(Uri.fromFile(iplFile), iplFile.name, iplFile.length())
        assertEquals(ValidationTier.SAFE, safeRep.tier)

        // REQUIRES_REVIEW IPL (out of SA bounds)
        val oobIpl = File(ctx.cacheDir, "oob.ipl").apply {
            writeText("inst\n1226, lamppost3, 0, 9999.0, 200.0, 13.0, 0.0, 0.0, 0.0, 1.0, -1\nend")
        }
        val reviewRep = validator.validateUri(Uri.fromFile(oobIpl), oobIpl.name, oobIpl.length())
        assertEquals(ValidationTier.REQUIRES_REVIEW, reviewRep.tier)

        // PARTIALLY_SUPPORTED IFP
        val ifpFile = File(ctx.cacheDir, "anim.ifp")
        val buf = ByteBuffer.allocate(36).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("ANP3".toByteArray(Charsets.US_ASCII))
        buf.putInt(28)
        ifpFile.writeBytes(buf.array())
        val partialRep = validator.validateUri(Uri.fromFile(ifpFile), ifpFile.name, ifpFile.length())
        assertEquals(ValidationTier.PARTIALLY_SUPPORTED, partialRep.tier)

        // UNSUPPORTED custom extension
        val xyzFile = File(ctx.cacheDir, "mod.xyz").apply { writeText("hello") }
        val unsupRep = validator.validateUri(Uri.fromFile(xyzFile), xyzFile.name, xyzFile.length())
        assertEquals(ValidationTier.UNSUPPORTED, unsupRep.tier)

        // INVALID_OR_CORRUPTED IMG
        val badImg = File(ctx.cacheDir, "bad.img").apply { writeBytes(byteArrayOf(0, 1, 2, 3, 4, 5, 6, 7)) }
        val invalidRep = validator.validateUri(Uri.fromFile(badImg), badImg.name, badImg.length())
        assertEquals(ValidationTier.INVALID_OR_CORRUPTED, invalidRep.tier)

        val reports = listOf(safeRep, reviewRep, partialRep, unsupRep, invalidRep)
        val json = validator.formatReportsAsJson(reports, "Stage7Test")
        val md = validator.formatReportsAsMarkdown(reports, "Stage7Test")
        assertTrue(json.contains("Stage7Test") && json.contains("SAFE"))
        assertTrue(md.contains("# SAYTO GTA Studio Validation Report"))

        iplFile.delete(); oobIpl.delete(); ifpFile.delete(); xyzFile.delete(); badImg.delete()
        Unit
    }

    @Test
    fun `AssetBrowser classifies categories and BatchEditor + ProjectManager run end-to-end`(): Unit = runBlocking {
        assertEquals(GtaAssetCategory.VEHICLES, AssetBrowserViewModel.classifyAsset("infernus.dff", "models/gta3", "dff"))
        assertEquals(GtaAssetCategory.SKINS_CHARACTERS, AssetBrowserViewModel.classifyAsset("lapd1.dff", "models/peds", "dff"))
        assertEquals(GtaAssetCategory.AUDIO, AssetBrowserViewModel.classifyAsset("horn.wav", "audio", "wav"))
        assertEquals(Routes.ROUTE_WORLD_STUDIO, AssetBrowserViewModel.resolveTargetRoute("ipl", "data/maps", "la.ipl"))

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val container = AppContainer(ctx)

        val iplFile = File(ctx.cacheDir, "batch_test.ipl").apply {
            writeText("inst\n1226, lamppost3, 0, 10.0, 20.0, 13.0, 0.0, 0.0, 0.0, 1.0, -1\nend")
        }
        val batchVm = BatchEditorViewModel(
            context = ctx,
            safDocumentHelper = container.safDocumentHelper,
            txdReader = container.txdReader,
            txdWriter = container.txdWriter,
            advancedModValidator = container.advancedModValidator,
            ultimateStudioRepository = container.ultimateStudioRepository
        )
        batchVm.addDocumentUris(listOf(Uri.fromFile(iplFile)))
        for (i in 0 until 20) {
            shadowOf(Looper.getMainLooper()).idle()
            if (batchVm.uiState.value.inputs.isNotEmpty()) break
            delay(20)
        }
        batchVm.selectOperation(BatchOperationKind.VALIDATE_5_TIER)
        batchVm.executeBatch()
        for (i in 0 until 30) {
            shadowOf(Looper.getMainLooper()).idle()
            if (batchVm.uiState.value.outcomes.isNotEmpty()) break
            delay(25)
        }
        assertEquals(1, batchVm.uiState.value.outcomes.size)
        assertEquals("SUCCESS", batchVm.uiState.value.outcomes[0].status)

        val projVm = ProjectManagerViewModel(ctx, container.workspaceRepository, container.ultimateStudioRepository)
        projVm.createProfile("Profile A", "Desc A", "com.rockstargames.gtasa")
        projVm.createProfile("Profile B", "Desc B", "com.sayto.gtasa")
        for (i in 0 until 30) {
            shadowOf(Looper.getMainLooper()).idle()
            if (projVm.uiState.value.profiles.size >= 2) break
            delay(25)
        }
        val profs = projVm.uiState.value.profiles
        assertTrue(profs.size >= 2)
        projVm.setCompareProfiles(profs[0].id, profs[1].id)
        assertNotNull(projVm.uiState.value.comparisonDiff)

        iplFile.delete()
        Unit
    }
}
