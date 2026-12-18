package com.sayto.gtastudio

import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.renderware.chunks.RenderWareConstants
import com.sayto.gtastudio.engine.renderware.chunks.RwChunk
import com.sayto.gtastudio.engine.renderware.chunks.RwChunkStreamParser
import com.sayto.gtastudio.engine.renderware.chunks.RwChunkStreamWriter
import com.sayto.gtastudio.engine.renderware.chunks.RwErrorType
import com.sayto.gtastudio.engine.renderware.chunks.RwParseResult
import com.sayto.gtastudio.engine.renderware.dff.DffAtomic
import com.sayto.gtastudio.engine.renderware.dff.DffBoundingBox
import com.sayto.gtastudio.engine.renderware.dff.DffBoundingSphere
import com.sayto.gtastudio.engine.renderware.dff.DffCompatibilityReport
import com.sayto.gtastudio.engine.renderware.dff.DffFrame
import com.sayto.gtastudio.engine.renderware.dff.DffGeometry
import com.sayto.gtastudio.engine.renderware.dff.DffMaterial
import com.sayto.gtastudio.engine.renderware.dff.DffModel
import com.sayto.gtastudio.engine.renderware.dff.DffTransformEditor
import com.sayto.gtastudio.engine.renderware.dff.DffTriangle
import com.sayto.gtastudio.engine.renderware.dff.DffUv
import com.sayto.gtastudio.engine.renderware.dff.DffVec3
import com.sayto.gtastudio.engine.renderware.dff.RealDffReader
import com.sayto.gtastudio.engine.renderware.dff.RealDffWriter
import com.sayto.gtastudio.engine.scene3d.CameraController
import com.sayto.gtastudio.engine.scene3d.SceneMeshBuilder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class DffEngineTest {

    private val chunkParser = RwChunkStreamParser()
    private val chunkWriter = RwChunkStreamWriter()
    private val dffReader = RealDffReader()
    private val dffWriter = RealDffWriter(context = null, readerForVerification = dffReader)

    @Test
    fun `renderware chunk parser reads nested containers and preserves unknown chunks`() {
        val unknownPayload = byteArrayOf(0x12, 0x34, 0x56, 0x78)
        val unknownChunk = RwChunk(0x0253F299, unknownPayload.size, RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID, unknownPayload)
        val structPayload = ByteArray(12)
        val root = RwChunk(
            type = RenderWareConstants.CHUNK_CLUMP,
            size = 0,
            libraryId = RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID,
            children = listOf(
                RwChunk(RenderWareConstants.CHUNK_STRUCT, structPayload.size, RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID, structPayload),
                RwChunk(RenderWareConstants.CHUNK_EXTENSION, 0, RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID, children = listOf(unknownChunk))
            )
        )

        val bytes = chunkWriter.writeChunk(root)
        val parsed = chunkParser.parseRoot(bytes)
        assertTrue(parsed is RwParseResult.Success)
        val rootOut = (parsed as RwParseResult.Success).value
        assertEquals(RenderWareConstants.CHUNK_CLUMP, rootOut.type)
        assertEquals(2, rootOut.children.size)
        val extOut = rootOut.children[1]
        assertEquals(1, extOut.children.size)
        assertEquals(0x0253F299, extOut.children[0].type)
        assertArrayEquals(unknownPayload, extOut.children[0].payload)
    }

    @Test
    fun `renderware chunk parser rejects truncated and negative length chunks`() {
        val tooSmall = byteArrayOf(1, 2, 3, 4)
        val truncated = chunkParser.parseRoot(tooSmall)
        assertTrue(truncated is RwParseResult.Failure)
        assertEquals(RwErrorType.TRUNCATED_FILE, (truncated as RwParseResult.Failure).errorType)

        val badLen = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(RenderWareConstants.CHUNK_STRUCT)
            putInt(-5)
            putInt(RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID)
            putInt(0)
        }.array()
        val badRes = chunkParser.parseRoot(badLen)
        assertTrue(badRes is RwParseResult.Failure)
        assertEquals(RwErrorType.INVALID_CHUNK_LENGTH, (badRes as RwParseResult.Failure).errorType)
    }

    @Test
    fun `dff reader and writer complete round trip serialization with materials frames and hanim skin flags`() {
        val hAnimPayload = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(0x100)
            putInt(7) // bone ID
            putInt(0)
        }.array()
        val skinPayload = byteArrayOf(4, 0, 0, 0)

        val model = sampleVehicleModel(
            frameExt = listOf(
                RwChunk(RenderWareConstants.CHUNK_HANIM_PLG, hAnimPayload.size, RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID, hAnimPayload)
            ),
            geomExt = listOf(
                RwChunk(RenderWareConstants.CHUNK_SKIN_PLG, skinPayload.size, RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID, skinPayload)
            )
        )

        val ser = dffWriter.serializeAndValidate(model)
        assertTrue("Expected valid round-trip DFF serialization", ser is OperationState.Success)
        val (bytes, verified) = (ser as OperationState.Success).data

        val reParsed = dffReader.parseDffBytes(bytes, "infernus.dff")
        assertTrue(reParsed is OperationState.Success)
        val loaded = (reParsed as OperationState.Success).data

        assertEquals("infernus.dff", loaded.modelName)
        assertEquals(1, loaded.frames.size)
        assertEquals("chassis_dummy", loaded.frames[0].name)
        assertEquals(7, loaded.frames[0].hAnimBoneId)
        assertEquals(1, loaded.geometries.size)
        assertEquals(3, loaded.totalVertexCount)
        assertEquals(1, loaded.totalTriangleCount)
        assertEquals(1, loaded.totalMaterialCount)
        assertEquals("vehiclegrunge256", loaded.geometries[0].materials[0].textureName)
        assertTrue(loaded.geometries[0].hasSkinPlg)
        assertEquals(4, loaded.geometries[0].skinBoneCount)
        assertTrue(verified.compatibility.isSupportedForRendering)
    }

    @Test
    fun `dff reader detects native geometry safely and disables mesh editing`() {
        val nativePayload = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(8).putInt(0x1234).array()
        val nativeGeom = DffGeometry(
            flags = RenderWareConstants.GEOM_NATIVE,
            numUvSets = 0,
            vertices = emptyList(),
            normals = emptyList(),
            prelitColors = emptyList(),
            textureCoordinates = emptyList(),
            triangles = emptyList(),
            materials = listOf(DffMaterial(colorRgba = 0xFFFFFFFF.toInt())),
            boundingSphere = DffBoundingSphere(0f, 0f, 0f, 1f),
            boundingBox = DffBoundingBox(DffVec3(-1f, -1f, -1f), DffVec3(1f, 1f, 1f)),
            hasPositionsFlag = false,
            hasNormalsFlag = false,
            isNativeGeometry = true,
            nativePlatformTag = "OpenGL / Mobile Native",
            rawStructFallback = ByteArray(16).also {
                ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putInt(RenderWareConstants.GEOM_NATIVE).putInt(0).putInt(0).putInt(1)
            },
            extraExtensionChunks = listOf(
                RwChunk(RenderWareConstants.CHUNK_NATIVE_DATA_PLG, nativePayload.size, RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID, nativePayload)
            )
        )
        val nativeModel = sampleVehicleModel().copy(geometries = listOf(nativeGeom))
        val ser = dffWriter.serializeAndValidate(nativeModel)
        assertTrue(ser is OperationState.Success)
        val parsed = (ser as OperationState.Success).data.second
        assertTrue(parsed.compatibility.hasNativeGeometry)
        assertFalse(parsed.compatibility.isSupportedForEditing)
        assertEquals("OpenGL / Mobile Native", parsed.geometries[0].nativePlatformTag)
    }

    @Test
    fun `dff writer rejects invalid atomic or triangle vertex indices`() {
        val badTriModel = sampleVehicleModel().let { m ->
            val g = m.geometries[0].copy(triangles = listOf(DffTriangle(0, 99, 2, 0)))
            m.copy(geometries = listOf(g))
        }
        assertTrue(dffWriter.serializeAndValidate(badTriModel) is OperationState.Error)

        val badAtomicModel = sampleVehicleModel().copy(atomics = listOf(DffAtomic(frameIndex = 0, geometryIndex = 4)))
        assertTrue(dffWriter.serializeAndValidate(badAtomicModel) is OperationState.Error)
    }

    @Test
    fun `dff transform editor updates positions bounding box material color and texture`() {
        val base = sampleVehicleModel()
        val translated = DffTransformEditor.translateGeometry(base, 0, 2.0f, -1.0f, 0.5f)
        assertEquals(2.0f, translated.geometries[0].vertices[0].x, 0.001f)
        assertEquals(-1.0f, translated.geometries[0].vertices[0].y, 0.001f)
        assertEquals(0.5f, translated.geometries[0].vertices[0].z, 0.001f)

        val scaled = DffTransformEditor.scaleGeometry(translated, 0, 2.0f, 2.0f, 2.0f)
        assertTrue(scaled.geometries[0].boundingBox.maxExtent > translated.geometries[0].boundingBox.maxExtent)

        val rotated = DffTransformEditor.rotateGeometryEuler(scaled, 0, 0f, 0f, 90f)
        assertEquals(3, rotated.geometries[0].vertices.size)

        val centered = DffTransformEditor.centerEntireModel(rotated)
        assertEquals(0f, centered.combinedBoundingBox.center.x, 0.01f)
        assertEquals(0f, centered.combinedBoundingBox.center.y, 0.01f)
        assertEquals(0f, centered.combinedBoundingBox.center.z, 0.01f)

        val recolored = DffTransformEditor.assignMaterialColor(centered, 0, 0, 0xFF00AAFF.toInt())
        assertEquals(0xFF00AAFF.toInt(), recolored.geometries[0].materials[0].colorRgba)

        val retextured = DffTransformEditor.assignTextureReference(recolored, 0, 0, "remap_infernus")
        assertEquals("remap_infernus", retextured.geometries[0].materials[0].textureName)
        assertTrue(retextured.geometries[0].materials[0].isTextured)
    }

    @Test
    fun `scene3d mesh builder and camera controller produce valid buffers and finite mvp matrix`() {
        val model = sampleVehicleModel()
        val scene = SceneMeshBuilder.buildScene(
            model = model,
            showMaterials = true,
            selectedGeometryIndex = 0,
            highlightSelectedGeometry = true
        )
        assertEquals(1, scene.parts.size)
        assertEquals(1, scene.totalTriangleCount)
        assertEquals(3 * SceneMeshBuilder.MESH_STRIDE_FLOATS, scene.parts[0].triangleVertices.size)
        assertEquals(6 * SceneMeshBuilder.LINE_STRIDE_FLOATS, scene.parts[0].wireframeVertices.size)
        assertTrue(scene.gridLines.isNotEmpty())
        assertEquals(6 * SceneMeshBuilder.LINE_STRIDE_FLOATS, scene.axisLines.size)

        val cam = CameraController()
        cam.fitToGtaBounds(scene.boundingBox)
        cam.orbit(15f, -5f)
        cam.pan(10f, 5f)
        cam.zoom(1.2f)
        val mvp = CameraController.multiplyMatrices(
            cam.buildProjectionMatrix(1.77f),
            cam.buildViewMatrix()
        )
        assertEquals(16, mvp.size)
        assertTrue(mvp.all { it.isFinite() })
        cam.reset()
        assertNotNull(cam.state)
    }

    private fun sampleVehicleModel(
        frameExt: List<RwChunk> = emptyList(),
        geomExt: List<RwChunk> = emptyList()
    ): DffModel {
        val verts = listOf(
            DffVec3(0f, 0f, 0f),
            DffVec3(2f, 0f, 0f),
            DffVec3(0f, 2f, 0f)
        )
        val norms = listOf(
            DffVec3(0f, 0f, 1f),
            DffVec3(0f, 0f, 1f),
            DffVec3(0f, 0f, 1f)
        )
        val geom = DffGeometry(
            flags = RenderWareConstants.GEOM_POSITIONS or
                RenderWareConstants.GEOM_NORMALS or
                RenderWareConstants.GEOM_TEXTURED,
            numUvSets = 1,
            vertices = verts,
            normals = norms,
            prelitColors = emptyList(),
            textureCoordinates = listOf(DffUv(0f, 0f), DffUv(1f, 0f), DffUv(0f, 1f)),
            triangles = listOf(DffTriangle(0, 1, 2, 0)),
            materials = listOf(
                DffMaterial(
                    colorRgba = 0x2979FFFF,
                    isTextured = true,
                    textureName = "vehiclegrunge256"
                )
            ),
            boundingSphere = DffBoundingSphere(1f, 1f, 0f, 1.5f),
            boundingBox = DffBoundingBox(DffVec3(0f, 0f, 0f), DffVec3(2f, 2f, 0f)),
            hasPositionsFlag = true,
            hasNormalsFlag = true,
            isNativeGeometry = false,
            hasSkinPlg = geomExt.any { it.type == RenderWareConstants.CHUNK_SKIN_PLG },
            extraExtensionChunks = geomExt
        )
        return DffModel(
            modelName = "infernus.dff",
            fileSizeBytes = 0L,
            libraryId = RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID,
            libraryVersion = RenderWareConstants.unpackLibraryVersion(RenderWareConstants.RW_GTASA_DEFAULT_LIB_ID),
            frames = listOf(
                DffFrame(
                    name = "chassis_dummy",
                    parentIndex = -1,
                    extraExtensionChunks = frameExt
                )
            ),
            geometries = listOf(geom),
            atomics = listOf(DffAtomic(frameIndex = 0, geometryIndex = 0)),
            clumpExtensions = emptyList(),
            compatibility = DffCompatibilityReport(
                isSupportedForRendering = true,
                isSupportedForEditing = true,
                hasNativeGeometry = false,
                hasSkinning = geomExt.any { it.type == RenderWareConstants.CHUNK_SKIN_PLG },
                unsupportedChunkTypes = emptyList(),
                warnings = emptyList()
            )
        )
    }
}
