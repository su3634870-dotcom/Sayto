package com.sayto.gtastudio

import com.sayto.gtastudio.engine.renderware.dff.DffBoundingBox
import com.sayto.gtastudio.engine.renderware.dff.DffBoundingSphere
import com.sayto.gtastudio.engine.renderware.dff.DffCompatibilityReport
import com.sayto.gtastudio.engine.renderware.dff.DffFrame
import com.sayto.gtastudio.engine.renderware.dff.DffGeometry
import com.sayto.gtastudio.engine.renderware.dff.DffModel
import com.sayto.gtastudio.engine.renderware.dff.DffTransformEditor
import com.sayto.gtastudio.engine.renderware.dff.DffVec3
import com.sayto.gtastudio.engine.renderware.txd.RawRgbaImage
import com.sayto.gtastudio.engine.vehicle.HandlingEditorEngine
import com.sayto.gtastudio.engine.vehicle.HandlingPreset
import com.sayto.gtastudio.engine.vehicle.VehicleLiveryCompositor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Stage3VehicleAndHandlingTest {

    @Test
    fun `HandlingEditorEngine parses validates applies presets and updates surgically`() {
        val sampleCfg = """
            ; GTA SA Handling Data
            INFERNUS   1400.0 3400.0 1.8 0.0 0.2 -0.15 70 0.80 0.90 0.50 5 240.0 32.0 8.0 R P 10.0 0.50 0 32.0 1.4 0.14 0.0 0.25 -0.10 0.5 0.4 0.35 0.5 95000 40002804 4000001 0 1 1
            ADMIRAL    1650.0 4000.0 2.2 0.0 0.1 -0.15 75 0.72 0.85 0.50 5 165.0 22.0 10.0 R P 8.5 0.52 0 35.0 1.2 0.15 0.0 0.28 -0.12 0.5 0.3 0.25 0.5 35000 2000 1 0 1 1
            % BOAT 2000.0 5000.0
        """.trimIndent()

        val doc = HandlingEditorEngine.parseHandlingDocument(sampleCfg)
        assertEquals(2, doc.entries.size)
        val infernus = doc.entries[0]
        assertEquals("INFERNUS", infernus.identifier)
        assertEquals(240f, infernus.maxVelocity, 0.01f)
        assertTrue(HandlingEditorEngine.validate(infernus).isEmpty())

        val broken = infernus.copy(mass = -10f, suspensionUpperLimit = -0.5f, suspensionLowerLimit = 0.2f)
        val warnings = HandlingEditorEngine.validate(broken)
        assertTrue(warnings.any { it.isCritical && it.field == "mass" })
        assertTrue(warnings.any { it.isCritical && it.field == "suspensionLimits" })

        val drift = HandlingEditorEngine.applyPreset(infernus, HandlingPreset.DRIFT_SPEC)
        assertEquals("R", drift.driveType)
        assertTrue(drift.steeringLock > 45f)

        val updatedCfg = HandlingEditorEngine.applyEntryToDocument(sampleCfg, drift)
        assertTrue(updatedCfg.contains("; GTA SA Handling Data"))
        assertTrue(updatedCfg.contains("% BOAT 2000.0 5000.0"))
        assertTrue(updatedCfg.contains("ADMIRAL    1650.0"))
        val reparsed = HandlingEditorEngine.parseHandlingDocument(updatedCfg)
        assertEquals(2, reparsed.entries.size)
        assertEquals(52f, reparsed.entries[0].steeringLock, 0.01f)
    }

    @Test
    fun `VehicleLiveryCompositor blends decal RGBA onto base texture correctly`(): Unit = runBlocking {
        // 16x16 dark base
        val baseBytes = ByteArray(16 * 16 * 4) { idx -> if (idx % 4 == 3) 255.toByte() else 20.toByte() }
        val base = RawRgbaImage(16, 16, baseBytes)

        // 4x4 solid bright red decal
        val decalBytes = ByteArray(4 * 4 * 4)
        for (i in 0 until 16) {
            decalBytes[i * 4] = 240.toByte()
            decalBytes[i * 4 + 1] = 10.toByte()
            decalBytes[i * 4 + 2] = 10.toByte()
            decalBytes[i * 4 + 3] = 255.toByte()
        }
        val decal = RawRgbaImage(4, 4, decalBytes)

        val out = VehicleLiveryCompositor.compositeDecal(
            base = base,
            decal = decal,
            placement = VehicleLiveryCompositor.DecalPlacement(0.5f, 0.5f, scale = 0.5f, opacity = 1.0f)
        )
        // Center pixel (8,8) should be stamped red, corner (0,0) untouched
        val cornerR = out.rgbaBytes[0].toInt() and 0xFF
        val centerIdx = (8 * 16 + 8) * 4
        val centerR = out.rgbaBytes[centerIdx].toInt() and 0xFF
        assertEquals(20, cornerR)
        assertEquals(240, centerR)
    }

    @Test
    fun `DffTransformEditor toggles geometry visibility and nudges wheel dummy frames`() {
        val dummyGeom = DffGeometry(
            flags = 0,
            numUvSets = 1,
            vertices = listOf(DffVec3(0f, 0f, 0f)),
            normals = emptyList(),
            prelitColors = emptyList(),
            textureCoordinates = emptyList(),
            triangles = emptyList(),
            materials = emptyList(),
            boundingSphere = DffBoundingSphere(0f, 0f, 0f, 1f),
            boundingBox = DffBoundingBox(DffVec3(-1f, -1f, -1f), DffVec3(1f, 1f, 1f)),
            hasPositionsFlag = true,
            hasNormalsFlag = false,
            isNativeGeometry = false
        )
        val model = DffModel(
            modelName = "infernus.dff",
            fileSizeBytes = 100L,
            libraryId = 0x1803FFFF,
            libraryVersion = "3.6.0.3",
            frames = listOf(DffFrame(name = "wheel_lf_dummy", parentIndex = 0, position = DffVec3(1f, 2f, 0f))),
            geometries = listOf(dummyGeom, dummyGeom),
            atomics = emptyList(),
            clumpExtensions = emptyList(),
            compatibility = DffCompatibilityReport(true, true, false, false, emptyList(), emptyList())
        )

        val hidden = DffTransformEditor.toggleGeometryVisibility(model, 1)
        assertTrue(1 in hidden.hiddenGeometryIndices)
        val restored = DffTransformEditor.showAllGeometries(hidden)
        assertFalse(1 in restored.hiddenGeometryIndices)

        val movedFrame = DffTransformEditor.translateFramePosition(restored, 0, 0f, 0f, 0.25f)
        assertEquals(0.25f, movedFrame.frames[0].position.z, 0.001f)
    }
}
