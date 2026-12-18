package com.sayto.gtastudio.engine.scene3d

import com.sayto.gtastudio.engine.renderware.dff.DffBoundingBox
import com.sayto.gtastudio.engine.renderware.dff.DffModel
import com.sayto.gtastudio.engine.renderware.dff.DffVec3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.sqrt

data class RenderMeshPart(
    val geometryIndex: Int,
    val triangleCount: Int,
    /** Interleaved [x, y, z, nx, ny, nz, r, g, b, a] = 10 floats per vertex */
    val triangleVertices: FloatArray,
    /** Interleaved [x, y, z, r, g, b, a] = 7 floats per vertex (pairs of endpoints for GL_LINES) */
    val wireframeVertices: FloatArray
)

data class SceneRenderData(
    val parts: List<RenderMeshPart>,
    val boundingBox: DffBoundingBox,
    /** Interleaved [x, y, z, r, g, b, a] = 7 floats per vertex */
    val gridLines: FloatArray,
    /** Interleaved [x, y, z, r, g, b, a] = 7 floats per vertex */
    val axisLines: FloatArray,
    val totalTriangleCount: Int,
    val totalVertexCount: Int,
    val isDecimatedForPreview: Boolean = false
)

object SceneMeshBuilder {

    const val MESH_STRIDE_FLOATS = 10
    const val LINE_STRIDE_FLOATS = 7
    const val MAX_RENDER_TRIANGLES_TOTAL = 80_000
    const val MAX_RENDER_TRIANGLES_PER_PART = 45_000
    private const val MAX_WIREFRAME_TRIANGLES_PER_PART = 10_000

    suspend fun buildSceneAsync(
        model: DffModel,
        showMaterials: Boolean,
        selectedGeometryIndex: Int?,
        highlightSelectedGeometry: Boolean,
        buildWireframe: Boolean = true
    ): SceneRenderData = withContext(Dispatchers.Default) {
        coroutineContext.ensureActive()
        buildSceneInternal(
            model = model,
            showMaterials = showMaterials,
            selectedGeometryIndex = selectedGeometryIndex,
            highlightSelectedGeometry = highlightSelectedGeometry,
            allowWireframe = buildWireframe,
            cancelContext = coroutineContext
        )
    }

    fun buildScene(
        model: DffModel,
        showMaterials: Boolean,
        selectedGeometryIndex: Int?,
        highlightSelectedGeometry: Boolean
    ): SceneRenderData = buildSceneInternal(
        model = model,
        showMaterials = showMaterials,
        selectedGeometryIndex = selectedGeometryIndex,
        highlightSelectedGeometry = highlightSelectedGeometry,
        allowWireframe = true,
        cancelContext = null
    )

    private fun buildSceneInternal(
        model: DffModel,
        showMaterials: Boolean,
        selectedGeometryIndex: Int?,
        highlightSelectedGeometry: Boolean,
        allowWireframe: Boolean,
        cancelContext: kotlin.coroutines.CoroutineContext?
    ): SceneRenderData {
        val parts = mutableListOf<RenderMeshPart>()
        var renderedTris = 0
        var decimated = false

        val visibleTotalTris = model.geometries.withIndex()
            .filter { it.index !in model.hiddenGeometryIndices }
            .sumOf { it.value.triangles.size }
        val globalStep = if (visibleTotalTris > MAX_RENDER_TRIANGLES_TOTAL) {
            ceil(visibleTotalTris.toDouble() / MAX_RENDER_TRIANGLES_TOTAL.toDouble()).toInt().coerceAtLeast(2)
        } else {
            1
        }
        if (globalStep > 1) decimated = true

        model.geometries.forEachIndexed { geomIndex, geom ->
            cancelContext?.ensureActive()
            if (geomIndex in model.hiddenGeometryIndices) return@forEachIndexed
            if (geom.vertices.isEmpty() || geom.triangles.isEmpty()) return@forEachIndexed

            val vertCount = geom.vertices.size
            val validIndices = ArrayList<Int>(minOf(geom.triangles.size, MAX_RENDER_TRIANGLES_PER_PART))
            val partStep = if (geom.triangles.size / globalStep > MAX_RENDER_TRIANGLES_PER_PART) {
                decimated = true
                ceil(geom.triangles.size.toDouble() / MAX_RENDER_TRIANGLES_PER_PART.toDouble()).toInt().coerceAtLeast(globalStep)
            } else {
                globalStep
            }

            var triCounter = 0
            for (idx in geom.triangles.indices) {
                if (idx % 2048 == 0) cancelContext?.ensureActive()
                val tri = geom.triangles[idx]
                if (tri.vertex1 in 0 until vertCount &&
                    tri.vertex2 in 0 until vertCount &&
                    tri.vertex3 in 0 until vertCount
                ) {
                    if (partStep == 1 || (triCounter % partStep == 0)) {
                        validIndices += idx
                    }
                    triCounter++
                }
            }
            if (validIndices.isEmpty()) return@forEachIndexed

            val triFloatCount = validIndices.size * 3 * MESH_STRIDE_FLOATS
            val triArray = FloatArray(triFloatCount)

            val buildPartWireframe = allowWireframe && validIndices.size <= MAX_WIREFRAME_TRIANGLES_PER_PART
            val wireArray = if (buildPartWireframe) {
                FloatArray(validIndices.size * 6 * LINE_STRIDE_FLOATS)
            } else {
                FloatArray(0)
            }

            val isSelected = highlightSelectedGeometry &&
                selectedGeometryIndex == geomIndex &&
                model.geometries.size > 1

            var tOut = 0
            var wOut = 0

            for (samplePos in validIndices.indices) {
                if (samplePos % 2048 == 0) cancelContext?.ensureActive()
                val tri = geom.triangles[validIndices[samplePos]]
                val p0 = toGlSpace(geom.vertices[tri.vertex1])
                val p1 = toGlSpace(geom.vertices[tri.vertex2])
                val p2 = toGlSpace(geom.vertices[tri.vertex3])
                if (!p0.x.isFinite() || !p0.y.isFinite() || !p0.z.isFinite() ||
                    !p1.x.isFinite() || !p1.y.isFinite() || !p1.z.isFinite() ||
                    !p2.x.isFinite() || !p2.y.isFinite() || !p2.z.isFinite()
                ) {
                    continue
                }

                val faceNormal = computeFaceNormal(p0, p1, p2)
                val n0 = geom.normals.getOrNull(tri.vertex1)?.let { normalizeSafe(toGlSpace(it), faceNormal) } ?: faceNormal
                val n1 = geom.normals.getOrNull(tri.vertex2)?.let { normalizeSafe(toGlSpace(it), faceNormal) } ?: faceNormal
                val n2 = geom.normals.getOrNull(tri.vertex3)?.let { normalizeSafe(toGlSpace(it), faceNormal) } ?: faceNormal

                val mat = geom.materials.getOrNull(tri.materialId)
                var r: Float
                var g: Float
                var b: Float
                var a: Float
                if (showMaterials && mat != null) {
                    val rgba = mat.colorRgba
                    // DffMaterial.colorRgba stores ARGB: (a shl 24) | (r shl 16) | (g shl 8) | b
                    a = (((rgba ushr 24) and 0xFF) / 255f).coerceIn(0.25f, 1f)
                    r = ((rgba ushr 16) and 0xFF) / 255f
                    g = ((rgba ushr 8) and 0xFF) / 255f
                    b = (rgba and 0xFF) / 255f
                    if (r < 0.08f && g < 0.08f && b < 0.08f) {
                        r = 0.24f
                        g = 0.22f
                        b = 0.30f
                    }
                } else {
                    r = 0.68f
                    g = 0.66f
                    b = 0.88f
                    a = 1f
                }

                if (isSelected) {
                    r = (r * 0.6f + 0.30f).coerceIn(0f, 1f)
                    g = (g * 0.6f + 0.22f).coerceIn(0f, 1f)
                    b = (b * 0.6f + 0.85f).coerceIn(0f, 1f)
                }

                tOut = writeMeshVertex(triArray, tOut, p0, n0, r, g, b, a)
                tOut = writeMeshVertex(triArray, tOut, p1, n1, r, g, b, a)
                tOut = writeMeshVertex(triArray, tOut, p2, n2, r, g, b, a)

                if (buildPartWireframe) {
                    val wr = if (isSelected) 0.72f else 0.45f
                    val wg = if (isSelected) 0.40f else 0.56f
                    val wb = 1.0f
                    val wa = 0.88f
                    wOut = writeLineVertex(wireArray, wOut, p0, wr, wg, wb, wa)
                    wOut = writeLineVertex(wireArray, wOut, p1, wr, wg, wb, wa)
                    wOut = writeLineVertex(wireArray, wOut, p1, wr, wg, wb, wa)
                    wOut = writeLineVertex(wireArray, wOut, p2, wr, wg, wb, wa)
                    wOut = writeLineVertex(wireArray, wOut, p2, wr, wg, wb, wa)
                    wOut = writeLineVertex(wireArray, wOut, p0, wr, wg, wb, wa)
                }
                renderedTris++
            }

            val finalTriArray = if (tOut == triArray.size) triArray else triArray.copyOf(tOut)
            val finalWireArray = if (wOut == wireArray.size) wireArray else wireArray.copyOf(wOut)
            if (tOut > 0) {
                parts += RenderMeshPart(
                    geometryIndex = geomIndex,
                    triangleCount = tOut / (3 * MESH_STRIDE_FLOATS),
                    triangleVertices = finalTriArray,
                    wireframeVertices = finalWireArray
                )
            }
        }

        val box = model.combinedBoundingBox
        val gridHalfSize = (box.maxExtent * 0.9f).coerceIn(4f, 40f).toInt()
        val gridLines = buildGridLines(halfExtent = gridHalfSize, step = if (gridHalfSize > 16) 2f else 1f)
        val axisLength = (box.maxExtent * 0.45f).coerceIn(1.2f, 10f)
        val axisLines = buildAxisLines(axisLength)

        return SceneRenderData(
            parts = parts,
            boundingBox = box,
            gridLines = gridLines,
            axisLines = axisLines,
            totalTriangleCount = renderedTris,
            totalVertexCount = model.totalVertexCount,
            isDecimatedForPreview = decimated
        )
    }

    fun buildGridLines(halfExtent: Int = 6, step: Float = 1f): FloatArray {
        val countPerAxis = ((halfExtent * 2) / step).toInt() + 1
        val lineCount = countPerAxis * 2
        val out = FloatArray(lineCount * 2 * LINE_STRIDE_FLOATS)
        var idx = 0
        val ext = halfExtent.toFloat()
        var coord = -ext
        while (coord <= ext + 0.001f && idx + 14 <= out.size) {
            val isMajor = kotlin.math.abs(coord) < 0.001f
            val r = if (isMajor) 0.25f else 0.14f
            val g = if (isMajor) 0.38f else 0.20f
            val b = if (isMajor) 0.58f else 0.32f
            val a = if (isMajor) 0.75f else 0.45f
            idx = writeLineVertex(out, idx, DffVec3(coord, 0f, -ext), r, g, b, a)
            idx = writeLineVertex(out, idx, DffVec3(coord, 0f, ext), r, g, b, a)
            idx = writeLineVertex(out, idx, DffVec3(-ext, 0f, coord), r, g, b, a)
            idx = writeLineVertex(out, idx, DffVec3(ext, 0f, coord), r, g, b, a)
            coord += step
        }
        return if (idx == out.size) out else out.copyOf(idx)
    }

    fun buildAxisLines(length: Float = 2.0f): FloatArray {
        val out = FloatArray(6 * LINE_STRIDE_FLOATS)
        var idx = 0
        // X axis (Red)
        idx = writeLineVertex(out, idx, DffVec3(0f, 0.005f, 0f), 1f, 0.28f, 0.32f, 1f)
        idx = writeLineVertex(out, idx, DffVec3(length, 0.005f, 0f), 1f, 0.28f, 0.32f, 1f)
        // GTA Z-Up axis mapped to GL Y (Green)
        idx = writeLineVertex(out, idx, DffVec3(0f, 0f, 0f), 0.20f, 0.90f, 0.46f, 1f)
        idx = writeLineVertex(out, idx, DffVec3(0f, length, 0f), 0.20f, 0.90f, 0.46f, 1f)
        // GTA Y-Forward axis mapped to GL -Z (Electric Blue)
        idx = writeLineVertex(out, idx, DffVec3(0f, 0.005f, 0f), 0.16f, 0.56f, 1f, 1f)
        writeLineVertex(out, idx, DffVec3(0f, 0.005f, -length), 0.16f, 0.56f, 1f, 1f)
        return out
    }

    private fun toGlSpace(v: DffVec3): DffVec3 = DffVec3(v.x, v.z, -v.y)

    private fun computeFaceNormal(p0: DffVec3, p1: DffVec3, p2: DffVec3): DffVec3 {
        val ux = p1.x - p0.x
        val uy = p1.y - p0.y
        val uz = p1.z - p0.z
        val vx = p2.x - p0.x
        val vy = p2.y - p0.y
        val vz = p2.z - p0.z
        val nx = uy * vz - uz * vy
        val ny = uz * vx - ux * vz
        val nz = ux * vy - uy * vx
        return normalizeSafe(DffVec3(nx, ny, nz), DffVec3(0f, 1f, 0f))
    }

    private fun normalizeSafe(v: DffVec3, fallback: DffVec3): DffVec3 {
        val len = sqrt(v.x * v.x + v.y * v.y + v.z * v.z)
        return if (len < 1e-5f) fallback else DffVec3(v.x / len, v.y / len, v.z / len)
    }

    private fun writeMeshVertex(
        out: FloatArray,
        offset: Int,
        pos: DffVec3,
        norm: DffVec3,
        r: Float,
        g: Float,
        b: Float,
        a: Float
    ): Int {
        out[offset] = pos.x
        out[offset + 1] = pos.y
        out[offset + 2] = pos.z
        out[offset + 3] = norm.x
        out[offset + 4] = norm.y
        out[offset + 5] = norm.z
        out[offset + 6] = r
        out[offset + 7] = g
        out[offset + 8] = b
        out[offset + 9] = a
        return offset + 10
    }

    private fun writeLineVertex(
        out: FloatArray,
        offset: Int,
        pos: DffVec3,
        r: Float,
        g: Float,
        b: Float,
        a: Float
    ): Int {
        out[offset] = pos.x
        out[offset + 1] = pos.y
        out[offset + 2] = pos.z
        out[offset + 3] = r
        out[offset + 4] = g
        out[offset + 5] = b
        out[offset + 6] = a
        return offset + 7
    }
}
