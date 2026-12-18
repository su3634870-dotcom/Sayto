package com.sayto.gtastudio.engine.renderware.dff

import android.content.Context
import android.net.Uri
import com.sayto.gtastudio.domain.interfaces.DffReader
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.SelectedFileMetadata
import com.sayto.gtastudio.engine.renderware.chunks.RenderWareConstants
import com.sayto.gtastudio.engine.renderware.chunks.RwChunk
import com.sayto.gtastudio.engine.renderware.chunks.RwChunkStreamParser
import com.sayto.gtastudio.engine.renderware.chunks.RwParseResult
import com.sayto.gtastudio.storage.documentpicker.SafDocumentHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext

class RealDffReader(
    private val context: Context? = null,
    private val safHelper: SafDocumentHelper? = null,
    private val chunkParser: RwChunkStreamParser = RwChunkStreamParser()
) : DffReader {

    override suspend fun readDffMetadata(uri: Uri): OperationState<SelectedFileMetadata> {
        val helper = safHelper ?: return OperationState.Error("SafDocumentHelper unavailable.")
        val meta = withContext(Dispatchers.IO) { helper.querySingleFileMetadata(uri) }
            ?: return OperationState.Error("Unable to query DFF metadata.")
        return OperationState.Success(meta)
    }

    suspend fun loadDffModel(
        uri: Uri,
        overrideFileName: String? = null,
        overrideSizeBytes: Long? = null
    ): OperationState<DffModel> = withContext(Dispatchers.IO) {
        val appContext = context ?: return@withContext OperationState.Error("Context unavailable.")
        val fileName = overrideFileName?.takeIf { it.isNotBlank() }
            ?: safHelper?.querySingleFileMetadata(uri)?.fileName
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "model.dff"

        val maxLimitBytes = 64 * 1024 * 1024
        if (overrideSizeBytes != null && overrideSizeBytes > maxLimitBytes) {
            return@withContext OperationState.Error("DFF file exceeds 64 MB safety limit.")
        }

        val bytes = try {
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                val baos = ByteArrayOutputStream(minOf(overrideSizeBytes?.toInt()?.coerceAtLeast(4096) ?: 65536, 1024 * 1024))
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    coroutineContext.ensureActive()
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > maxLimitBytes) {
                        return@withContext OperationState.Error("DFF file exceeds 64 MB safety limit.")
                    }
                    baos.write(buffer, 0, read)
                }
                baos.toByteArray()
            } ?: return@withContext OperationState.Error("Unable to open DFF input stream.")
        } catch (sec: SecurityException) {
            return@withContext OperationState.PermissionRequired(sec.message ?: "Read permission denied.")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            return@withContext OperationState.Error(e.message ?: "Failed to read DFF bytes.", e)
        }

        coroutineContext.ensureActive()
        val parsed = withContext(Dispatchers.Default) {
            parseDffBytes(bytes, fileName)
        }
        if (parsed is OperationState.Success && overrideSizeBytes != null && overrideSizeBytes > 0L) {
            OperationState.Success(parsed.data.copy(fileSizeBytes = overrideSizeBytes))
        } else {
            parsed
        }
    }

    fun parseDffBytes(bytes: ByteArray, modelName: String? = null): OperationState<DffModel> {
        if (bytes.size < 12) {
            return OperationState.Error("DFF file is empty or shorter than RenderWare header.")
        }
        val root = when (val parsed = chunkParser.parseRoot(bytes)) {
            is RwParseResult.Success -> parsed.value
            is RwParseResult.Failure -> return OperationState.Error(parsed.message)
        }

        if (root.type != RenderWareConstants.CHUNK_CLUMP) {
            return OperationState.Unsupported(
                "Root RenderWare chunk is ${RenderWareConstants.chunkName(root.type)} instead of Clump."
            )
        }

        val warnings = mutableListOf<String>()
        val unsupportedChunkTypes = mutableSetOf<String>()

        val frameListChunk = root.children.firstOrNull { it.type == RenderWareConstants.CHUNK_FRAME_LIST }
        val geometryListChunk = root.children.firstOrNull { it.type == RenderWareConstants.CHUNK_GEOMETRY_LIST }
        val atomicChunks = root.children.filter { it.type == RenderWareConstants.CHUNK_ATOMIC }
        val clumpExtChunk = root.children.firstOrNull { it.type == RenderWareConstants.CHUNK_EXTENSION }

        val frames = if (frameListChunk != null) {
            parseFrameList(frameListChunk, warnings)
        } else {
            warnings += "Missing FrameList chunk."
            emptyList()
        }

        val geometries = if (geometryListChunk != null) {
            parseGeometryList(geometryListChunk, warnings, unsupportedChunkTypes)
        } else {
            warnings += "Missing GeometryList chunk."
            emptyList()
        }

        val atomics = atomicChunks.mapNotNull { atomicChunk ->
            parseAtomic(atomicChunk, geometries.size, frames.size, warnings)
        }

        val clumpExtensions = clumpExtChunk?.children.orEmpty()
        for (ext in clumpExtensions) {
            if (ext.type !in KNOWN_SAFE_EXTENSIONS) {
                unsupportedChunkTypes += RenderWareConstants.chunkName(ext.type)
            }
        }

        val hasNative = geometries.any { it.isNativeGeometry }
        val hasSkin = geometries.any { it.hasSkinPlg }
        val hasRenderableTris = geometries.any { it.vertices.isNotEmpty() && it.triangles.isNotEmpty() }

        if (hasNative && !hasRenderableTris) {
            warnings += "Model uses platform-specific Native geometry; standard mesh editing is disabled to preserve native data."
        }

        val compatibility = DffCompatibilityReport(
            isSupportedForRendering = hasRenderableTris,
            isSupportedForEditing = geometries.any { !it.isNativeGeometry && it.vertices.isNotEmpty() },
            hasNativeGeometry = hasNative,
            hasSkinning = hasSkin,
            unsupportedChunkTypes = unsupportedChunkTypes.toList(),
            warnings = warnings
        )

        return OperationState.Success(
            DffModel(
                modelName = modelName,
                fileSizeBytes = bytes.size.toLong(),
                libraryId = root.libraryId,
                libraryVersion = root.versionString,
                frames = frames,
                geometries = geometries,
                atomics = atomics,
                clumpExtensions = clumpExtensions,
                compatibility = compatibility
            )
        )
    }

    private fun parseFrameList(
        frameListChunk: RwChunk,
        warnings: MutableList<String>
    ): List<DffFrame> {
        val struct = frameListChunk.children.firstOrNull { it.type == RenderWareConstants.CHUNK_STRUCT }
            ?: return emptyList()
        val payload = struct.payload ?: return emptyList()
        if (payload.size < 4) {
            warnings += "Truncated FrameList struct."
            return emptyList()
        }

        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val frameCount = buf.int
        if (frameCount < 0 || frameCount > 4096 || 4 + frameCount * 56 > payload.size) {
            warnings += "Invalid FrameList count ($frameCount) or truncated frame records."
            return emptyList()
        }

        val baseFrames = MutableList(frameCount) {
            val matrix = FloatArray(9) { buf.float }
            val pos = DffVec3(buf.float, buf.float, buf.float)
            val parentIdx = buf.int
            val creationFlags = buf.int
            DffFrame(
                name = null,
                parentIndex = parentIdx,
                rotationMatrix = matrix,
                position = pos,
                creationFlags = creationFlags
            )
        }

        val extensionChunks = frameListChunk.children.filter { it.type == RenderWareConstants.CHUNK_EXTENSION }
        for (idx in baseFrames.indices) {
            val ext = extensionChunks.getOrNull(idx) ?: continue
            var frameName: String? = null
            var hAnimBoneId: Int? = null
            val preserved = mutableListOf<RwChunk>()

            for (child in ext.children) {
                when (child.type) {
                    RenderWareConstants.CHUNK_FRAME_NAME_PLG -> {
                        val nameBytes = child.payload
                        if (nameBytes != null) {
                            frameName = String(nameBytes, Charsets.UTF_8).trimEnd('\u0000')
                        }
                    }
                    RenderWareConstants.CHUNK_HANIM_PLG -> {
                        val hBytes = child.payload
                        if (hBytes != null && hBytes.size >= 8) {
                            val hb = ByteBuffer.wrap(hBytes).order(ByteOrder.LITTLE_ENDIAN)
                            hb.int // hAnimVersion
                            hAnimBoneId = hb.int
                        }
                        preserved += child
                    }
                    else -> preserved += child
                }
            }
            baseFrames[idx] = baseFrames[idx].copy(
                name = frameName,
                hAnimBoneId = hAnimBoneId,
                extraExtensionChunks = preserved
            )
        }

        return baseFrames
    }

    private fun parseGeometryList(
        geometryListChunk: RwChunk,
        warnings: MutableList<String>,
        unsupportedChunkTypes: MutableSet<String>
    ): List<DffGeometry> {
        val geomChunks = geometryListChunk.children.filter { it.type == RenderWareConstants.CHUNK_GEOMETRY }
        return geomChunks.mapIndexedNotNull { idx, geomChunk ->
            parseGeometry(idx, geomChunk, warnings, unsupportedChunkTypes)
        }
    }

    private fun parseGeometry(
        geomIdx: Int,
        geomChunk: RwChunk,
        warnings: MutableList<String>,
        unsupportedChunkTypes: MutableSet<String>
    ): DffGeometry? {
        val struct = geomChunk.children.firstOrNull { it.type == RenderWareConstants.CHUNK_STRUCT }
            ?: run {
                warnings += "Geometry #$geomIdx missing Struct."
                return null
            }
        val payload = struct.payload ?: return null
        if (payload.size < 16) {
            warnings += "Geometry #$geomIdx Struct too short (${payload.size} bytes)."
            return null
        }

        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val flags = buf.int
        val numTriangles = buf.int
        val numVertices = buf.int
        val numMorphTargets = buf.int

        if (numTriangles < 0 || numVertices < 0 || numMorphTargets <= 0 || numVertices > 250_000 || numTriangles > 500_000) {
            warnings += "Geometry #$geomIdx has invalid counts (verts=$numVertices, tris=$numTriangles, morphs=$numMorphTargets)."
            return null
        }

        val hasNativeFlag = (flags and RenderWareConstants.GEOM_NATIVE) != 0
        val hasPrelit = (flags and RenderWareConstants.GEOM_PRELIT) != 0
        val hasTextured = (flags and RenderWareConstants.GEOM_TEXTURED) != 0
        val hasTextured2 = (flags and RenderWareConstants.GEOM_TEXTURED2) != 0
        val uvLayersFromFlags = (flags ushr 16) and 0xFF
        val numUvSets = when {
            uvLayersFromFlags > 0 -> uvLayersFromFlags
            hasTextured2 -> 2
            hasTextured -> 1
            else -> 0
        }

        // Legacy RW < 3.4 had surfaceProperties (12 bytes) inside Geometry Struct; RW 3.4+ (GTA SA) puts them in Material
        if ((geomChunk.libraryId and 0xFFFF0000.toInt()) != 0) {
            // Standard GTA SA RW 3.6+: no extra 12-byte surface block here
        } else if (buf.remaining() >= 12) {
            buf.position(buf.position() + 12)
        }

        val matListChunk = geomChunk.children.firstOrNull { it.type == RenderWareConstants.CHUNK_MATERIAL_LIST }
        val materials = if (matListChunk != null) {
            parseMaterialList(matListChunk, warnings)
        } else {
            emptyList()
        }

        val extChunk = geomChunk.children.firstOrNull { it.type == RenderWareConstants.CHUNK_EXTENSION }
        val extChildren = extChunk?.children.orEmpty()
        val nativeDataChunk = extChildren.firstOrNull { it.type == RenderWareConstants.CHUNK_NATIVE_DATA_PLG }
        val skinChunk = extChildren.firstOrNull { it.type == RenderWareConstants.CHUNK_SKIN_PLG }
        val binMeshChunk = extChildren.firstOrNull { it.type == RenderWareConstants.CHUNK_BIN_MESH_PLG }

        val skinBoneCount = skinChunk?.payload?.takeIf { it.isNotEmpty() }?.let { it[0].toInt() and 0xFF }

        val preservedExtensions = extChildren.filter {
            it.type != RenderWareConstants.CHUNK_BIN_MESH_PLG
        }
        for (ext in preservedExtensions) {
            if (ext.type !in KNOWN_SAFE_EXTENSIONS) {
                unsupportedChunkTypes += RenderWareConstants.chunkName(ext.type)
            }
        }

        if (hasNativeFlag || nativeDataChunk != null) {
            val platformTag = detectNativePlatform(nativeDataChunk)
            return DffGeometry(
                flags = flags,
                numUvSets = numUvSets,
                vertices = emptyList(),
                normals = emptyList(),
                prelitColors = emptyList(),
                textureCoordinates = emptyList(),
                triangles = emptyList(),
                materials = materials,
                boundingSphere = DffBoundingSphere(0f, 0f, 0f, 1f),
                boundingBox = DffBoundingBox(DffVec3(-1f, -1f, -1f), DffVec3(1f, 1f, 1f)),
                hasPositionsFlag = false,
                hasNormalsFlag = false,
                isNativeGeometry = true,
                nativePlatformTag = platformTag,
                hasSkinPlg = skinChunk != null,
                skinBoneCount = skinBoneCount,
                rawStructFallback = payload,
                extraExtensionChunks = preservedExtensions
            )
        }

        // Parse standard RenderWare geometry buffers safely
        val prelit = if (hasPrelit && buf.remaining() >= numVertices * 4) {
            List(numVertices) { buf.int }
        } else {
            emptyList()
        }

        val uvs = if (numUvSets > 0 && buf.remaining() >= numVertices * 8) {
            val firstLayer = List(numVertices) { DffUv(buf.float, buf.float) }
            val extraUvBytes = (numUvSets - 1) * numVertices * 8
            if (extraUvBytes > 0 && buf.remaining() >= extraUvBytes) {
                buf.position(buf.position() + extraUvBytes)
            }
            firstLayer
        } else {
            emptyList()
        }

        val triangles = if (numTriangles > 0 && buf.remaining() >= numTriangles * 8) {
            List(numTriangles) {
                val v2 = buf.short.toInt() and 0xFFFF
                val v1 = buf.short.toInt() and 0xFFFF
                val matId = buf.short.toInt() and 0xFFFF
                val v3 = buf.short.toInt() and 0xFFFF
                DffTriangle(
                    vertex1 = v1.coerceIn(0, (numVertices - 1).coerceAtLeast(0)),
                    vertex2 = v2.coerceIn(0, (numVertices - 1).coerceAtLeast(0)),
                    vertex3 = v3.coerceIn(0, (numVertices - 1).coerceAtLeast(0)),
                    materialId = matId
                )
            }
        } else {
            emptyList()
        }

        if (buf.remaining() < 24) {
            warnings += "Geometry #$geomIdx truncated before morph target bounding sphere."
            return null
        }

        val sphere = DffBoundingSphere(buf.float, buf.float, buf.float, buf.float)
        val hasPositions = buf.int != 0
        val hasNormals = buf.int != 0

        val vertices = if (hasPositions && numVertices > 0 && buf.remaining() >= numVertices * 12) {
            List(numVertices) {
                val vx = buf.float
                val vy = buf.float
                val vz = buf.float
                DffVec3(
                    if (vx.isFinite()) vx else 0f,
                    if (vy.isFinite()) vy else 0f,
                    if (vz.isFinite()) vz else 0f
                )
            }
        } else {
            emptyList()
        }

        val normals = if (hasNormals && numVertices > 0 && buf.remaining() >= numVertices * 12) {
            List(numVertices) {
                val nx = buf.float
                val ny = buf.float
                val nz = buf.float
                DffVec3(
                    if (nx.isFinite()) nx else 0f,
                    if (ny.isFinite()) ny else 0f,
                    if (nz.isFinite()) nz else 1f
                )
            }
        } else {
            emptyList()
        }

        // If triangle list was empty but BinMeshPLG carries indexed triangles, parse BinMeshPLG safely
        val resolvedTriangles = if (triangles.isEmpty() && binMeshChunk != null && vertices.isNotEmpty()) {
            parseBinMeshTriangles(binMeshChunk, vertices.size)
        } else {
            triangles
        }

        val box = computeBoundingBox(vertices)

        return DffGeometry(
            flags = flags,
            numUvSets = if (uvs.isNotEmpty()) 1 else 0,
            vertices = vertices,
            normals = normals,
            prelitColors = prelit,
            textureCoordinates = uvs,
            triangles = resolvedTriangles,
            materials = materials,
            boundingSphere = sphere,
            boundingBox = box,
            hasPositionsFlag = hasPositions,
            hasNormalsFlag = hasNormals,
            isNativeGeometry = false,
            hasSkinPlg = skinChunk != null,
            skinBoneCount = skinBoneCount,
            extraExtensionChunks = preservedExtensions
        )
    }

    private fun parseMaterialList(
        matListChunk: RwChunk,
        warnings: MutableList<String>
    ): List<DffMaterial> {
        val matChunks = matListChunk.children.filter { it.type == RenderWareConstants.CHUNK_MATERIAL }
        return matChunks.mapNotNull { matChunk ->
            val struct = matChunk.children.firstOrNull { it.type == RenderWareConstants.CHUNK_STRUCT }
            val payload = struct?.payload
            if (payload == null || payload.size < 28) {
                warnings += "Truncated Material Struct (${payload?.size ?: 0} bytes)."
                return@mapNotNull null
            }
            val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
            val flags = buf.int
            val r = buf.get().toInt() and 0xFF
            val g = buf.get().toInt() and 0xFF
            val b = buf.get().toInt() and 0xFF
            val a = buf.get().toInt() and 0xFF
            val colorRgba = (a shl 24) or (r shl 16) or (g shl 8) or b
            val unused = buf.int
            val isTextured = buf.int != 0
            val ambient = buf.float
            val specular = buf.float
            val diffuse = buf.float

            val texChunk = matChunk.children.firstOrNull { it.type == RenderWareConstants.CHUNK_TEXTURE }
            var filterFlags = 0x1106
            var texName: String? = null
            var maskName: String? = null
            var texExts: List<RwChunk> = emptyList()

            if (texChunk != null) {
                val texStruct = texChunk.children.firstOrNull { it.type == RenderWareConstants.CHUNK_STRUCT }
                if (texStruct?.payload != null && texStruct.payload.size >= 4) {
                    filterFlags = ByteBuffer.wrap(texStruct.payload).order(ByteOrder.LITTLE_ENDIAN).int
                }
                val strings = texChunk.children.filter { it.type == RenderWareConstants.CHUNK_STRING }
                texName = strings.getOrNull(0)?.payload?.let { String(it, Charsets.UTF_8).trimEnd('\u0000') }
                maskName = strings.getOrNull(1)?.payload?.let { String(it, Charsets.UTF_8).trimEnd('\u0000') }
                texExts = texChunk.children.firstOrNull { it.type == RenderWareConstants.CHUNK_EXTENSION }?.children.orEmpty()
            }

            val matExts = matChunk.children.firstOrNull { it.type == RenderWareConstants.CHUNK_EXTENSION }?.children.orEmpty()

            DffMaterial(
                flags = flags,
                colorRgba = colorRgba,
                unusedField = unused,
                isTextured = isTextured,
                surfaceAmbient = ambient,
                surfaceSpecular = specular,
                surfaceDiffuse = diffuse,
                textureFilterFlags = filterFlags,
                textureName = texName,
                maskName = maskName,
                textureExtensions = texExts,
                materialExtensions = matExts
            )
        }
    }

    private fun parseAtomic(
        atomicChunk: RwChunk,
        geometryCount: Int,
        frameCount: Int,
        warnings: MutableList<String>
    ): DffAtomic? {
        val struct = atomicChunk.children.firstOrNull { it.type == RenderWareConstants.CHUNK_STRUCT } ?: return null
        val payload = struct.payload ?: return null
        if (payload.size < 16) return null
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val frameIndex = buf.int
        val geometryIndex = buf.int
        val flags = buf.int
        val unused = buf.int

        if (geometryCount > 0 && (geometryIndex < 0 || geometryIndex >= geometryCount)) {
            warnings += "Atomic references out-of-range geometry index $geometryIndex."
        }
        if (frameCount > 0 && (frameIndex < 0 || frameIndex >= frameCount)) {
            warnings += "Atomic references out-of-range frame index $frameIndex."
        }

        val exts = atomicChunk.children.firstOrNull { it.type == RenderWareConstants.CHUNK_EXTENSION }?.children.orEmpty()
        return DffAtomic(frameIndex, geometryIndex, flags, unused, exts)
    }

    private fun parseBinMeshTriangles(binMeshChunk: RwChunk, vertexCount: Int): List<DffTriangle> {
        val payload = binMeshChunk.payload ?: return emptyList()
        if (payload.size < 12) return emptyList()
        val buf = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val faceType = buf.int // 0 = triangle list, 1 = triangle strip
        val numSplits = buf.int
        buf.int // totalIndexCount
        if (numSplits <= 0 || numSplits > 4096) return emptyList()

        val triangles = mutableListOf<DffTriangle>()
        for (s in 0 until numSplits) {
            if (buf.remaining() < 8) break
            val idxCount = buf.int
            val matIndex = buf.int
            if (idxCount <= 0 || idxCount > 500_000 || buf.remaining() < idxCount * 4) break
            val indices = IntArray(idxCount) { buf.int.coerceIn(0, vertexCount - 1) }
            if (faceType == 0) {
                var i = 0
                while (i + 2 < indices.size) {
                    triangles += DffTriangle(indices[i], indices[i + 1], indices[i + 2], matIndex)
                    i += 3
                }
            } else if (faceType == 1) {
                for (i in 0 until indices.size - 2) {
                    val a = indices[i]
                    val b = indices[i + 1]
                    val c = indices[i + 2]
                    if (a == b || b == c || a == c) continue
                    if (i % 2 == 0) {
                        triangles += DffTriangle(a, b, c, matIndex)
                    } else {
                        triangles += DffTriangle(a, c, b, matIndex)
                    }
                }
            }
        }
        return triangles
    }

    private fun detectNativePlatform(nativeChunk: RwChunk?): String {
        val p = nativeChunk?.payload ?: return "Unknown Native"
        if (p.size < 4) return "Native (${p.size}B)"
        val tag = ByteBuffer.wrap(p).order(ByteOrder.LITTLE_ENDIAN).int
        return when (tag) {
            1 -> "D3D8 Native"
            2 -> "D3D9 Native"
            4 -> "PS2 Native"
            6 -> "Xbox Native"
            8 -> "OpenGL / Mobile Native"
            else -> "Platform #$tag Native"
        }
    }

    private fun computeBoundingBox(vertices: List<DffVec3>): DffBoundingBox {
        if (vertices.isEmpty()) {
            return DffBoundingBox(DffVec3(-1f, -1f, -1f), DffVec3(1f, 1f, 1f))
        }
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY
        var hasFinite = false
        for (v in vertices) {
            if (!v.x.isFinite() || !v.y.isFinite() || !v.z.isFinite()) continue
            hasFinite = true
            if (v.x < minX) minX = v.x
            if (v.y < minY) minY = v.y
            if (v.z < minZ) minZ = v.z
            if (v.x > maxX) maxX = v.x
            if (v.y > maxY) maxY = v.y
            if (v.z > maxZ) maxZ = v.z
        }
        if (!hasFinite) {
            return DffBoundingBox(DffVec3(-1f, -1f, -1f), DffVec3(1f, 1f, 1f))
        }
        return DffBoundingBox(DffVec3(minX, minY, minZ), DffVec3(maxX, maxY, maxZ))
    }

    companion object {
        private val KNOWN_SAFE_EXTENSIONS = setOf(
            RenderWareConstants.CHUNK_FRAME_NAME_PLG,
            RenderWareConstants.CHUNK_BIN_MESH_PLG,
            RenderWareConstants.CHUNK_HANIM_PLG,
            RenderWareConstants.CHUNK_SKIN_PLG,
            RenderWareConstants.CHUNK_MATERIAL_EFFECTS_PLG
        )
    }
}
