package com.sayto.gtastudio

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.renderware.dff.DffCompatibilityReport
import com.sayto.gtastudio.engine.renderware.dff.DffGeometry
import com.sayto.gtastudio.engine.renderware.dff.DffMaterial
import com.sayto.gtastudio.engine.renderware.dff.DffModel
import com.sayto.gtastudio.engine.renderware.dff.DffTriangle
import com.sayto.gtastudio.engine.renderware.dff.DffVec3
import com.sayto.gtastudio.engine.renderware.dff.RealDffReader
import com.sayto.gtastudio.engine.renderware.txd.RawRgbaImage
import com.sayto.gtastudio.engine.scene3d.CameraState
import com.sayto.gtastudio.engine.scene3d.DffGlRenderer
import com.sayto.gtastudio.engine.scene3d.SceneMeshBuilder
import com.sayto.gtastudio.engine.scene3d.ViewportOptions
import com.sayto.gtastudio.engine.textures.TextureCodecImpl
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
class Stage1ViewportAndPerformanceTest {

    @Test
    fun `SceneMeshBuilder decimates oversized geometry and handles hidden parts and NaN safely`() = runBlocking {
        val verts = listOf(
            DffVec3(0f, 0f, 0f),
            DffVec3(1f, 0f, 0f),
            DffVec3(0f, 1f, 0f),
            DffVec3(Float.NaN, 0f, 0f)
        )
        // Over 90,000 triangles to trigger bounded preview decimation
        val largeTris = List(92_000) { idx ->
            if (idx % 2 == 0) DffTriangle(0, 1, 2, 0) else DffTriangle(0, 1, 3, 0)
        }
        val redMaterial = DffMaterial(colorRgba = 0xFFFF1020.toInt())

        val geom0 = DffGeometry(
            flags = 0,
            numUvSets = 0,
            vertices = verts,
            normals = emptyList(),
            prelitColors = emptyList(),
            textureCoordinates = emptyList(),
            triangles = largeTris,
            materials = listOf(redMaterial),
            boundingSphere = com.sayto.gtastudio.engine.renderware.dff.DffBoundingSphere(0f, 0f, 0f, 1f),
            boundingBox = com.sayto.gtastudio.engine.renderware.dff.DffBoundingBox(DffVec3(0f, 0f, 0f), DffVec3(1f, 1f, 0f)),
            hasPositionsFlag = true,
            hasNormalsFlag = false,
            isNativeGeometry = false
        )
        val geom1Hidden = geom0.copy(
            triangles = listOf(DffTriangle(0, 1, 2, 0))
        )

        val model = DffModel(
            modelName = "bullet.dff",
            fileSizeBytes = 1024L,
            libraryId = 0x1803FFFF,
            libraryVersion = "3.6.0.3",
            frames = emptyList(),
            geometries = listOf(geom0, geom1Hidden),
            atomics = emptyList(),
            clumpExtensions = emptyList(),
            compatibility = DffCompatibilityReport(
                isSupportedForRendering = true,
                isSupportedForEditing = true,
                hasNativeGeometry = false,
                hasSkinning = false,
                unsupportedChunkTypes = emptyList(),
                warnings = emptyList()
            ),
            hiddenGeometryIndices = setOf(1)
        )

        val scene = SceneMeshBuilder.buildSceneAsync(
            model = model,
            showMaterials = true,
            selectedGeometryIndex = 0,
            highlightSelectedGeometry = false
        )

        assertTrue("Expected decimated flag for >80k tris", scene.isDecimatedForPreview)
        assertTrue("Expected bounded rendered triangles <= 80000", scene.totalTriangleCount <= SceneMeshBuilder.MAX_RENDER_TRIANGLES_TOTAL)
        // Hidden geometry 1 must be excluded
        assertEquals(1, scene.parts.size)
        assertEquals(0, scene.parts.first().geometryIndex)

        // Check ARGB unpacking fix: alpha=1.0, red=1.0, green~0.06, blue~0.125
        val triData = scene.parts.first().triangleVertices
        assertTrue(triData.size >= 10)
        assertTrue("Red channel should be high (~1.0), got ${triData[6]}", triData[6] > 0.9f)
        assertTrue("Green channel should be low (<0.1), got ${triData[7]}", triData[7] < 0.12f)
        assertTrue("Alpha channel should be 1.0, got ${triData[9]}", triData[9] > 0.95f)
    }

    @Test
    fun `RealDffReader safely handles empty truncated and invalid DFF payloads`() {
        val reader = RealDffReader()
        assertTrue(reader.parseDffBytes(byteArrayOf()).let { it is OperationState.Error })
        assertTrue(reader.parseDffBytes(byteArrayOf(1, 2, 3, 4)).let { it is OperationState.Error })
        // Truncated header claiming 1MB
        val corruptHeader = byteArrayOf(0x10, 0x00, 0x00, 0x00, 0x00, 0x00, 0x10, 0x00, 0xFF.toByte(), 0xFF.toByte(), 0x03, 0x18)
        val res = reader.parseDffBytes(corruptHeader, "corrupt.dff")
        assertFalse("Corrupt header must never produce success", res is OperationState.Success)
    }

    @Test
    fun `DffGlRenderer handles state updates and disposal safely without GL context`() {
        val renderer = DffGlRenderer()
        renderer.updateCamera(CameraState(yawDeg = 90f, distance = 8f))
        renderer.updateOptions(ViewportOptions(showWireframe = true, enableLighting = false))
        renderer.updateScene(null)
        renderer.resetStateWithoutGlContext()
        assertEquals(90f, renderer.cameraState.yawDeg)
        assertTrue(renderer.viewportOptions.showWireframe)
    }

    @Test
    fun `TextureCodecImpl downsamples oversized RGBA previews cleanly`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val codec = TextureCodecImpl(ctx)
        val raw = RawRgbaImage(width = 1024, height = 512, rgbaBytes = ByteArray(1024 * 512 * 4))
        val preview = codec.rawRgbaToPreviewBitmap(raw, cacheKey = "test_large", maxDimension = 256)
        assertEquals(256, preview.width)
        assertEquals(128, preview.height)
        val cached = codec.rawRgbaToPreviewBitmap(raw, cacheKey = "test_large", maxDimension = 256)
        assertTrue("Expected cached preview instance", cached === preview)
        codec.clearPreviewCache()
    }
}
