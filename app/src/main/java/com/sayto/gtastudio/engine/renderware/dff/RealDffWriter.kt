package com.sayto.gtastudio.engine.renderware.dff

import android.content.Context
import android.net.Uri
import com.sayto.gtastudio.domain.interfaces.DffWriter
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.renderware.chunks.RenderWareConstants
import com.sayto.gtastudio.engine.renderware.chunks.RwChunk
import com.sayto.gtastudio.engine.renderware.chunks.RwChunkStreamWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

data class DffWriteValidationResult(
    val bytesWritten: Int,
    val verifiedRoundTrip: DffModel
)

class RealDffWriter(
    private val context: Context? = null,
    private val readerForVerification: RealDffReader = RealDffReader(context),
    private val chunkWriter: RwChunkStreamWriter = RwChunkStreamWriter()
) : DffWriter {

    override suspend fun writeDff(sourceUri: Uri, destinationUri: Uri): OperationState<Unit> {
        val loaded = readerForVerification.loadDffModel(sourceUri)
        if (loaded !is OperationState.Success) {
            return OperationState.Error("Failed to read source DFF before writing.")
        }
        return when (val written = exportDffModel(loaded.data, destinationUri)) {
            is OperationState.Success -> OperationState.Success(Unit)
            is OperationState.Error -> written
            is OperationState.PermissionRequired -> written
            is OperationState.Unsupported -> written
            else -> OperationState.Error("Unexpected DFF export state.")
        }
    }

    suspend fun exportDffModel(
        model: DffModel,
        destinationUri: Uri
    ): OperationState<DffWriteValidationResult> = withContext(Dispatchers.IO) {
        val appContext = context ?: return@withContext OperationState.Error("Context unavailable.")
        val bytes = when (val ser = serializeAndValidate(model)) {
            is OperationState.Success -> ser.data.first
            is OperationState.Error -> return@withContext ser
            else -> return@withContext OperationState.Error("Serialization error.")
        }

        try {
            appContext.contentResolver.openOutputStream(destinationUri, "wt")?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: return@withContext OperationState.Error("Unable to open destination DFF stream.")
        } catch (sec: SecurityException) {
            return@withContext OperationState.PermissionRequired(sec.message ?: "Write permission denied.")
        } catch (e: Exception) {
            return@withContext OperationState.Error(e.message ?: "Failed writing DFF file.", e)
        }

        // Re-read from destination URI for structural verification
        when (val reRead = readerForVerification.loadDffModel(destinationUri)) {
            is OperationState.Success -> OperationState.Success(
                DffWriteValidationResult(
                    bytesWritten = bytes.size,
                    verifiedRoundTrip = reRead.data
                )
            )
            is OperationState.Error -> OperationState.Error("Exported DFF failed verification re-read: ${reRead.message}")
            else -> OperationState.Error("Exported DFF verification did not complete.")
        }
    }

    fun serializeAndValidate(model: DffModel): OperationState<Pair<ByteArray, DffModel>> {
        // Validate structural indices before writing
        for ((gIdx, geom) in model.geometries.withIndex()) {
            if (!geom.isNativeGeometry) {
                val maxVert = geom.vertices.size
                val maxMat = geom.materials.size
                for (tri in geom.triangles) {
                    if (tri.vertex1 < 0 || tri.vertex1 >= maxVert ||
                        tri.vertex2 < 0 || tri.vertex2 >= maxVert ||
                        tri.vertex3 < 0 || tri.vertex3 >= maxVert
                    ) {
                        return OperationState.Error("Geometry #$gIdx contains out-of-range vertex index.")
                    }
                    if (maxMat > 0 && (tri.materialId < 0 || tri.materialId >= maxMat)) {
                        return OperationState.Error("Geometry #$gIdx contains out-of-range material reference ${tri.materialId}.")
                    }
                }
            }
        }
        for (atomic in model.atomics) {
            if (model.geometries.isNotEmpty() && (atomic.geometryIndex < 0 || atomic.geometryIndex >= model.geometries.size)) {
                return OperationState.Error("Atomic references invalid geometry index ${atomic.geometryIndex}.")
            }
            if (model.frames.isNotEmpty() && (atomic.frameIndex < 0 || atomic.frameIndex >= model.frames.size)) {
                return OperationState.Error("Atomic references invalid frame index ${atomic.frameIndex}.")
            }
        }

        val libId = model.libraryId
        val rootChunk = buildClumpChunk(model, libId)
        val bytes = chunkWriter.writeChunk(rootChunk)

        return when (val verify = readerForVerification.parseDffBytes(bytes, model.modelName)) {
            is OperationState.Success -> OperationState.Success(bytes to verify.data)
            is OperationState.Error -> OperationState.Error("Round-trip validation failed: ${verify.message}")
            is OperationState.Unsupported -> OperationState.Error("Round-trip validation unsupported: ${verify.formatOrReason}")
            else -> OperationState.Error("Round-trip validation failed.")
        }
    }

    private fun buildClumpChunk(model: DffModel, libId: Int): RwChunk {
        val clumpStructBytes = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(model.atomics.size)
            putInt(0) // numLights
            putInt(0) // numCameras
        }.array()

        val clumpChildren = mutableListOf<RwChunk>()
        clumpChildren += RwChunk(RenderWareConstants.CHUNK_STRUCT, clumpStructBytes.size, libId, clumpStructBytes)
        clumpChildren += buildFrameListChunk(model.frames, libId)
        clumpChildren += buildGeometryListChunk(model.geometries, libId)
        for (atomic in model.atomics) {
            clumpChildren += buildAtomicChunk(atomic, libId)
        }
        clumpChildren += RwChunk(
            type = RenderWareConstants.CHUNK_EXTENSION,
            size = 0,
            libraryId = libId,
            children = model.clumpExtensions
        )

        return RwChunk(
            type = RenderWareConstants.CHUNK_CLUMP,
            size = 0,
            libraryId = libId,
            children = clumpChildren
        )
    }

    private fun buildFrameListChunk(frames: List<DffFrame>, libId: Int): RwChunk {
        val structSize = 4 + frames.size * 56
        val buf = ByteBuffer.allocate(structSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(frames.size)
        for (frame in frames) {
            for (i in 0 until 9) {
                buf.putFloat(frame.rotationMatrix.getOrElse(i) { if (i % 4 == 0) 1f else 0f })
            }
            buf.putFloat(frame.position.x)
            buf.putFloat(frame.position.y)
            buf.putFloat(frame.position.z)
            buf.putInt(frame.parentIndex)
            buf.putInt(frame.creationFlags)
        }

        val children = mutableListOf<RwChunk>()
        children += RwChunk(RenderWareConstants.CHUNK_STRUCT, structSize, libId, buf.array())
        for (frame in frames) {
            val extChildren = mutableListOf<RwChunk>()
            if (!frame.name.isNullOrBlank()) {
                val nameBytes = frame.name.toByteArray(Charsets.UTF_8)
                extChildren += RwChunk(
                    type = RenderWareConstants.CHUNK_FRAME_NAME_PLG,
                    size = nameBytes.size,
                    libraryId = libId,
                    payload = nameBytes
                )
            }
            extChildren += frame.extraExtensionChunks
            children += RwChunk(
                type = RenderWareConstants.CHUNK_EXTENSION,
                size = 0,
                libraryId = libId,
                children = extChildren
            )
        }
        return RwChunk(RenderWareConstants.CHUNK_FRAME_LIST, 0, libId, children = children)
    }

    private fun buildGeometryListChunk(geometries: List<DffGeometry>, libId: Int): RwChunk {
        val structBytes = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(geometries.size).array()
        val children = mutableListOf<RwChunk>()
        children += RwChunk(RenderWareConstants.CHUNK_STRUCT, 4, libId, structBytes)
        for (geom in geometries) {
            children += buildGeometryChunk(geom, libId)
        }
        return RwChunk(RenderWareConstants.CHUNK_GEOMETRY_LIST, 0, libId, children = children)
    }

    private fun buildGeometryChunk(geom: DffGeometry, libId: Int): RwChunk {
        val structBytes = if (geom.isNativeGeometry && geom.rawStructFallback != null) {
            geom.rawStructFallback
        } else {
            val vCount = geom.vertices.size
            val tCount = geom.triangles.size
            val hasUv = geom.textureCoordinates.size == vCount && vCount > 0
            val hasPrelit = geom.prelitColors.size == vCount && vCount > 0
            val hasNormals = geom.normals.size == vCount && vCount > 0

            var flags = RenderWareConstants.GEOM_POSITIONS or RenderWareConstants.GEOM_LIGHT or
                RenderWareConstants.GEOM_MODULATE_MATERIAL_COLOR
            if (hasUv) flags = flags or RenderWareConstants.GEOM_TEXTURED or (1 shl 16)
            if (hasPrelit) flags = flags or RenderWareConstants.GEOM_PRELIT
            if (hasNormals) flags = flags or RenderWareConstants.GEOM_NORMALS

            val sizeBytes = 16 +
                (if (hasPrelit) vCount * 4 else 0) +
                (if (hasUv) vCount * 8 else 0) +
                (tCount * 8) +
                24 +
                (vCount * 12) +
                (if (hasNormals) vCount * 12 else 0)

            val buf = ByteBuffer.allocate(sizeBytes).order(ByteOrder.LITTLE_ENDIAN)
            buf.putInt(flags)
            buf.putInt(tCount)
            buf.putInt(vCount)
            buf.putInt(1) // numMorphTargets

            if (hasPrelit) {
                geom.prelitColors.forEach { buf.putInt(it) }
            }
            if (hasUv) {
                geom.textureCoordinates.forEach { uv ->
                    buf.putFloat(uv.u)
                    buf.putFloat(uv.v)
                }
            }
            geom.triangles.forEach { tri ->
                buf.putShort(tri.vertex2.toShort())
                buf.putShort(tri.vertex1.toShort())
                buf.putShort(tri.materialId.toShort())
                buf.putShort(tri.vertex3.toShort())
            }

            val sphere = recomputeSphere(geom.vertices)
            buf.putFloat(sphere.x)
            buf.putFloat(sphere.y)
            buf.putFloat(sphere.z)
            buf.putFloat(sphere.radius)
            buf.putInt(if (vCount > 0) 1 else 0)
            buf.putInt(if (hasNormals) 1 else 0)

            geom.vertices.forEach { v ->
                buf.putFloat(v.x)
                buf.putFloat(v.y)
                buf.putFloat(v.z)
            }
            if (hasNormals) {
                geom.normals.forEach { n ->
                    buf.putFloat(n.x)
                    buf.putFloat(n.y)
                    buf.putFloat(n.z)
                }
            }
            buf.array()
        }

        val matListChunk = buildMaterialListChunk(geom.materials, libId)
        val extChildren = mutableListOf<RwChunk>()
        if (!geom.isNativeGeometry && geom.triangles.isNotEmpty()) {
            extChildren += buildBinMeshPlg(geom.triangles, libId)
        }
        extChildren += geom.extraExtensionChunks

        val geomChildren = listOf(
            RwChunk(RenderWareConstants.CHUNK_STRUCT, structBytes.size, libId, structBytes),
            matListChunk,
            RwChunk(RenderWareConstants.CHUNK_EXTENSION, 0, libId, children = extChildren)
        )
        return RwChunk(RenderWareConstants.CHUNK_GEOMETRY, 0, libId, children = geomChildren)
    }

    private fun buildMaterialListChunk(materials: List<DffMaterial>, libId: Int): RwChunk {
        val structBuf = ByteBuffer.allocate(4 + materials.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        structBuf.putInt(materials.size)
        repeat(materials.size) { structBuf.putInt(-1) }

        val children = mutableListOf<RwChunk>()
        children += RwChunk(RenderWareConstants.CHUNK_STRUCT, structBuf.capacity(), libId, structBuf.array())
        for (mat in materials) {
            val matStruct = ByteBuffer.allocate(28).order(ByteOrder.LITTLE_ENDIAN).apply {
                putInt(mat.flags)
                put(((mat.colorRgba ushr 16) and 0xFF).toByte()) // R
                put(((mat.colorRgba ushr 8) and 0xFF).toByte())  // G
                put((mat.colorRgba and 0xFF).toByte())           // B
                put(((mat.colorRgba ushr 24) and 0xFF).toByte()) // A
                putInt(mat.unusedField)
                putInt(if (!mat.textureName.isNullOrBlank() || mat.isTextured) 1 else 0)
                putFloat(mat.surfaceAmbient)
                putFloat(mat.surfaceSpecular)
                putFloat(mat.surfaceDiffuse)
            }.array()

            val matChildren = mutableListOf<RwChunk>()
            matChildren += RwChunk(RenderWareConstants.CHUNK_STRUCT, matStruct.size, libId, matStruct)
            if (!mat.textureName.isNullOrBlank() || mat.isTextured) {
                val texStruct = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
                    .putInt(mat.textureFilterFlags)
                    .array()
                val texNameBytes = ((mat.textureName ?: "") + "\u0000").paddedTo4Bytes()
                val maskNameBytes = ((mat.maskName ?: "") + "\u0000").paddedTo4Bytes()
                matChildren += RwChunk(
                    type = RenderWareConstants.CHUNK_TEXTURE,
                    size = 0,
                    libraryId = libId,
                    children = listOf(
                        RwChunk(RenderWareConstants.CHUNK_STRUCT, texStruct.size, libId, texStruct),
                        RwChunk(RenderWareConstants.CHUNK_STRING, texNameBytes.size, libId, texNameBytes),
                        RwChunk(RenderWareConstants.CHUNK_STRING, maskNameBytes.size, libId, maskNameBytes),
                        RwChunk(RenderWareConstants.CHUNK_EXTENSION, 0, libId, children = mat.textureExtensions)
                    )
                )
            }
            matChildren += RwChunk(RenderWareConstants.CHUNK_EXTENSION, 0, libId, children = mat.materialExtensions)
            children += RwChunk(RenderWareConstants.CHUNK_MATERIAL, 0, libId, children = matChildren)
        }
        return RwChunk(RenderWareConstants.CHUNK_MATERIAL_LIST, 0, libId, children = children)
    }

    private fun buildBinMeshPlg(triangles: List<DffTriangle>, libId: Int): RwChunk {
        val grouped = triangles.groupBy { it.materialId }
        val totalIndices = grouped.values.sumOf { it.size * 3 }
        val byteLen = 12 + grouped.size * 8 + totalIndices * 4
        val buf = ByteBuffer.allocate(byteLen).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(0) // Triangle list
        buf.putInt(grouped.size)
        buf.putInt(totalIndices)
        for ((matId, tris) in grouped) {
            buf.putInt(tris.size * 3)
            buf.putInt(matId)
            for (t in tris) {
                buf.putInt(t.vertex1)
                buf.putInt(t.vertex2)
                buf.putInt(t.vertex3)
            }
        }
        return RwChunk(RenderWareConstants.CHUNK_BIN_MESH_PLG, byteLen, libId, buf.array())
    }

    private fun buildAtomicChunk(atomic: DffAtomic, libId: Int): RwChunk {
        val struct = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(atomic.frameIndex)
            putInt(atomic.geometryIndex)
            putInt(atomic.flags)
            putInt(atomic.unused)
        }.array()
        return RwChunk(
            type = RenderWareConstants.CHUNK_ATOMIC,
            size = 0,
            libraryId = libId,
            children = listOf(
                RwChunk(RenderWareConstants.CHUNK_STRUCT, struct.size, libId, struct),
                RwChunk(RenderWareConstants.CHUNK_EXTENSION, 0, libId, children = atomic.extraExtensionChunks)
            )
        )
    }

    private fun recomputeSphere(vertices: List<DffVec3>): DffBoundingSphere {
        if (vertices.isEmpty()) return DffBoundingSphere(0f, 0f, 0f, 1f)
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY
        for (v in vertices) {
            if (v.x < minX) minX = v.x
            if (v.y < minY) minY = v.y
            if (v.z < minZ) minZ = v.z
            if (v.x > maxX) maxX = v.x
            if (v.y > maxY) maxY = v.y
            if (v.z > maxZ) maxZ = v.z
        }
        val cx = (minX + maxX) * 0.5f
        val cy = (minY + maxY) * 0.5f
        val cz = (minZ + maxZ) * 0.5f
        var maxR2 = 0f
        for (v in vertices) {
            val dx = v.x - cx
            val dy = v.y - cy
            val dz = v.z - cz
            val r2 = dx * dx + dy * dy + dz * dz
            if (r2 > maxR2) maxR2 = r2
        }
        return DffBoundingSphere(cx, cy, cz, sqrt(maxR2).coerceAtLeast(0.01f))
    }

    private fun String.paddedTo4Bytes(): ByteArray {
        val raw = toByteArray(Charsets.UTF_8)
        val paddedLen = ((raw.size + 3) / 4) * 4
        return raw.copyOf(paddedLen.coerceAtLeast(4))
    }
}
