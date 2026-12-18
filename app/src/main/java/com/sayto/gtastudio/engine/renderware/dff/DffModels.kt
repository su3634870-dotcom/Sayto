package com.sayto.gtastudio.engine.renderware.dff

import com.sayto.gtastudio.engine.renderware.chunks.RwChunk
import kotlin.math.sqrt

data class DffVec3(
    val x: Float,
    val y: Float,
    val z: Float
)

data class DffUv(
    val u: Float,
    val v: Float
)

data class DffTriangle(
    val vertex1: Int,
    val vertex2: Int,
    val vertex3: Int,
    val materialId: Int
)

data class DffBoundingSphere(
    val x: Float,
    val y: Float,
    val z: Float,
    val radius: Float
)

data class DffBoundingBox(
    val min: DffVec3,
    val max: DffVec3
) {
    val center: DffVec3
        get() = DffVec3(
            (min.x + max.x) * 0.5f,
            (min.y + max.y) * 0.5f,
            (min.z + max.z) * 0.5f
        )

    val maxExtent: Float
        get() {
            val dx = max.x - min.x
            val dy = max.y - min.y
            val dz = max.z - min.z
            return sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.1f)
        }
}

data class DffMaterial(
    val flags: Int = 0,
    val colorRgba: Int = 0xFFFFFFFF.toInt(),
    val unusedField: Int = 0,
    val isTextured: Boolean = false,
    val surfaceAmbient: Float = 1.0f,
    val surfaceSpecular: Float = 0.0f,
    val surfaceDiffuse: Float = 1.0f,
    val textureFilterFlags: Int = 0x1106,
    val textureName: String? = null,
    val maskName: String? = null,
    val textureExtensions: List<RwChunk> = emptyList(),
    val materialExtensions: List<RwChunk> = emptyList()
)

data class DffFrame(
    val name: String? = null,
    val parentIndex: Int = -1,
    val rotationMatrix: FloatArray = floatArrayOf(
        1f, 0f, 0f,
        0f, 1f, 0f,
        0f, 0f, 1f
    ),
    val position: DffVec3 = DffVec3(0f, 0f, 0f),
    val creationFlags: Int = 0,
    val hAnimBoneId: Int? = null,
    val extraExtensionChunks: List<RwChunk> = emptyList()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DffFrame) return false
        return name == other.name &&
            parentIndex == other.parentIndex &&
            rotationMatrix.contentEquals(other.rotationMatrix) &&
            position == other.position &&
            creationFlags == other.creationFlags &&
            hAnimBoneId == other.hAnimBoneId &&
            extraExtensionChunks == other.extraExtensionChunks
    }

    override fun hashCode(): Int {
        var result = name?.hashCode() ?: 0
        result = 31 * result + parentIndex
        result = 31 * result + rotationMatrix.contentHashCode()
        result = 31 * result + position.hashCode()
        result = 31 * result + creationFlags
        result = 31 * result + (hAnimBoneId ?: 0)
        result = 31 * result + extraExtensionChunks.hashCode()
        return result
    }
}

data class DffGeometry(
    val flags: Int,
    val numUvSets: Int,
    val vertices: List<DffVec3>,
    val normals: List<DffVec3>,
    val prelitColors: List<Int>,
    val textureCoordinates: List<DffUv>,
    val triangles: List<DffTriangle>,
    val materials: List<DffMaterial>,
    val boundingSphere: DffBoundingSphere,
    val boundingBox: DffBoundingBox,
    val hasPositionsFlag: Boolean,
    val hasNormalsFlag: Boolean,
    val isNativeGeometry: Boolean,
    val nativePlatformTag: String? = null,
    val hasSkinPlg: Boolean = false,
    val skinBoneCount: Int? = null,
    val rawStructFallback: ByteArray? = null,
    val extraExtensionChunks: List<RwChunk> = emptyList()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DffGeometry) return false
        return flags == other.flags &&
            numUvSets == other.numUvSets &&
            vertices == other.vertices &&
            normals == other.normals &&
            prelitColors == other.prelitColors &&
            textureCoordinates == other.textureCoordinates &&
            triangles == other.triangles &&
            materials == other.materials &&
            boundingSphere == other.boundingSphere &&
            boundingBox == other.boundingBox &&
            isNativeGeometry == other.isNativeGeometry &&
            hasSkinPlg == other.hasSkinPlg &&
            skinBoneCount == other.skinBoneCount &&
            (rawStructFallback contentEquals other.rawStructFallback) &&
            extraExtensionChunks == other.extraExtensionChunks
    }

    override fun hashCode(): Int {
        var result = flags
        result = 31 * result + vertices.hashCode()
        result = 31 * result + triangles.hashCode()
        result = 31 * result + materials.hashCode()
        return result
    }
}

data class DffAtomic(
    val frameIndex: Int,
    val geometryIndex: Int,
    val flags: Int = 0x05,
    val unused: Int = 0,
    val extraExtensionChunks: List<RwChunk> = emptyList()
)

data class DffCompatibilityReport(
    val isSupportedForRendering: Boolean,
    val isSupportedForEditing: Boolean,
    val hasNativeGeometry: Boolean,
    val hasSkinning: Boolean,
    val unsupportedChunkTypes: List<String>,
    val warnings: List<String>
)

data class DffModel(
    val modelName: String?,
    val fileSizeBytes: Long,
    val libraryId: Int,
    val libraryVersion: String,
    val frames: List<DffFrame>,
    val geometries: List<DffGeometry>,
    val atomics: List<DffAtomic>,
    val clumpExtensions: List<RwChunk>,
    val compatibility: DffCompatibilityReport,
    val hiddenGeometryIndices: Set<Int> = emptySet()
) {
    val totalVertexCount: Int
        get() = geometries.sumOf { it.vertices.size }

    val totalTriangleCount: Int
        get() = geometries.sumOf { it.triangles.size }

    val totalMaterialCount: Int
        get() = geometries.sumOf { it.materials.size }

    val textureReferences: List<String>
        get() = geometries.flatMap { geom ->
            geom.materials.mapNotNull { mat -> mat.textureName?.takeIf { it.isNotBlank() } }
        }.distinct()

    val combinedBoundingBox: DffBoundingBox
        get() {
            var minX = Float.POSITIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var minZ = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            var maxZ = Float.NEGATIVE_INFINITY
            var hasFinite = false

            for (geom in geometries) {
                for (v in geom.vertices) {
                    if (!v.x.isFinite() || !v.y.isFinite() || !v.z.isFinite()) continue
                    hasFinite = true
                    if (v.x < minX) minX = v.x
                    if (v.y < minY) minY = v.y
                    if (v.z < minZ) minZ = v.z
                    if (v.x > maxX) maxX = v.x
                    if (v.y > maxY) maxY = v.y
                    if (v.z > maxZ) maxZ = v.z
                }
            }
            if (!hasFinite) {
                return DffBoundingBox(DffVec3(-1f, -1f, -1f), DffVec3(1f, 1f, 1f))
            }
            return DffBoundingBox(DffVec3(minX, minY, minZ), DffVec3(maxX, maxY, maxZ))
        }
}
