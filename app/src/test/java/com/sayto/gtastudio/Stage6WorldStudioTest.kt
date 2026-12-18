package com.sayto.gtastudio

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sayto.gtastudio.core.di.AppContainer
import com.sayto.gtastudio.engine.world.ColInspector
import com.sayto.gtastudio.engine.world.DatConfigReader
import com.sayto.gtastudio.engine.world.IdeWorldParser
import com.sayto.gtastudio.engine.world.IplInstance
import com.sayto.gtastudio.engine.world.IplParser
import com.sayto.gtastudio.engine.world.WorldObjectCatalog
import com.sayto.gtastudio.engine.world.WorldPaletteCategory
import com.sayto.gtastudio.features.world.WorldStudioViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Stage6WorldStudioTest {

    @Test
    fun `IplParser preserves comments and non-inst sections on round-trip serialization`(): Unit = runBlocking {
        val sampleIpl = """
            # Los Santos custom block
            inst
            1226, lamppost3, 0, 2495.0, -1686.0, 13.5, 0.0, 0.0, 0.0, 1.0, -1
            end
            cull
            2490.0, -1690.0, 10.0, -5.0, -5.0, -5.0, 5.0, 5.0, 5.0, 0, 0
            end
            cars
            2498.0, -1682.0, 13.4, 90.0, 596, -1, -1, 0, 0, 0, -1, -1
            end
        """.trimIndent()

        val parsed = IplParser.parse(sampleIpl, "grove_test.ipl")
        assertEquals(1, parsed.instances.size)
        assertEquals(1, parsed.parkedCars.size)
        assertEquals("lamppost3", parsed.instances[0].modelName)
        assertEquals(1, parsed.sectionLineCounts["cull"])

        val (qz, qw) = IplParser.quaternionFromZHeadingDegrees(90f)
        val extra = IplInstance("inst_new", 1238, "trafficcone", 0, 2496f, -1685f, 13.5f, 0f, 0f, qz, qw, -1)
        val modified = parsed.copy(instances = parsed.instances + extra)
        val out = IplParser.serialize(modified)

        assertTrue(out.contains("# Los Santos custom block"))
        assertTrue(out.contains("cull\n2490.0, -1690.0"))
        assertTrue(out.contains("trafficcone"))
        val reparsed = IplParser.parse(out, "grove_test.ipl")
        assertEquals(2, reparsed.instances.size)
        assertEquals(90f, reparsed.instances[1].headingDegrees, 0.5f)
        Unit
    }

    @Test
    fun `IdeWorldParser, DatConfigReader, and ColInspector parse real GTA world structures`(): Unit = runBlocking {
        val ide = """
            objs
            1226, lamppost3, streetlights, 1, 100.0, 0
            end
            peds
            280, lapd1, lapd1, COP, STAT_COP, man, 1fff, 0, 0, 0
            end
        """.trimIndent()
        val parsedIde = IdeWorldParser.parse(ide)
        assertEquals(1, parsedIde.objects.size)
        assertEquals(1, parsedIde.peds.size)
        assertEquals("COP", parsedIde.peds[0].defaultPedType)

        val dat = """
            IDE DATA\MAPS\LA\LAe.ide
            IPL DATA\MAPS\LA\LAe.ipl
            COLFILE 0 MODELS\COLL\VEHICLES.COL
            IMG DATA\PATHS\CARREC.IMG
        """.trimIndent()
        val parsedDat = DatConfigReader.parse(dat)
        assertEquals(1, parsedDat.idePaths.size)
        assertEquals(1, parsedDat.iplPaths.size)
        assertEquals(1, parsedDat.colPaths.size)

        // Minimal valid COL2 88-byte block
        val colBytes = ByteBuffer.allocate(96).order(ByteOrder.LITTLE_ENDIAN)
        colBytes.put("COL2".toByteArray(Charsets.US_ASCII))
        colBytes.putInt(88)
        val nameBuf = ByteArray(22)
        "infernus_col".toByteArray(Charsets.US_ASCII).copyInto(nameBuf)
        colBytes.put(nameBuf)
        colBytes.putShort(0) // modelId
        // 40B bounds
        colBytes.position(72)
        colBytes.putShort(2) // spheres
        colBytes.putShort(1) // boxes
        colBytes.putShort(12) // faces
        val colSummary = ColInspector.inspectBytes(colBytes.array(), "veh.col")
        assertTrue(colSummary.isValid)
        assertEquals(listOf("COL2"), colSummary.versionTags)
        assertEquals(2, colSummary.totalSpheres)
        assertEquals(1, colSummary.totalBoxes)
        assertEquals(12, colSummary.totalFaces)
        assertFalse(ColInspector.inspectBytes(byteArrayOf(0, 1, 2, 3)).isValid)
        Unit
    }

    @Test
    fun `WorldStudioViewModel manages placements, undo redo, bookmarks, and honest ped SCM note`(): Unit = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val container = AppContainer(ctx)
        val vm = WorldStudioViewModel(
            context = ctx,
            workspaceRepository = container.workspaceRepository,
            activityHistoryRepository = container.activityHistoryRepository,
            safDocumentHelper = container.safDocumentHelper
        )

        vm.setCursorCoordinates(-1605.5f, 712.0f, 13.9f)
        assertEquals("San Fierro", vm.uiState.value.detectedRegion)

        vm.addSavedLocation("SFPD Test Pin")
        assertEquals("SFPD Test Pin", vm.uiState.value.savedLocations.first().label)

        val lamp = WorldObjectCatalog.builtInPalette.first { it.modelName == "lamppost3" }
        vm.placePaletteItemAtCursor(lamp)
        assertEquals(1, vm.uiState.value.activeIpl.instances.size)

        vm.duplicateSelectedInstance()
        assertEquals(2, vm.uiState.value.activeIpl.instances.size)

        vm.undo()
        assertEquals(1, vm.uiState.value.activeIpl.instances.size)
        vm.redo()
        assertEquals(2, vm.uiState.value.activeIpl.instances.size)

        val cop = WorldObjectCatalog.builtInPalette.first { it.category == WorldPaletteCategory.PED_DEFINITIONS }
        vm.placePaletteItemAtCursor(cop)
        assertNotNull(vm.uiState.value.scmNoteBanner)
        assertTrue(vm.uiState.value.scmNoteBanner!!.contains("SCM"))
        Unit
    }
}
