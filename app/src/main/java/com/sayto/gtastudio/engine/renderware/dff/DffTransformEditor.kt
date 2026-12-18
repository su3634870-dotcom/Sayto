package com.sayto.gtastudio.engine.renderware.dff

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class ModelEditingSession(
    val originalModel: DffModel,
    val currentModel: DffModel,
    val selectedGeometryIndex: Int = 0,
    val selectedMaterialIndex: Int = 0,
    val changedProperties: Set<String> = emptySet(),
    val validationStatus: String = "Valid"
) {
    val hasUnsavedChanges: Boolean
        get() = changedProperties.isNotEmpty()
}

object DffTransformEditor {

    fun translateGeometry(
        model: DffModel,
        geometryIndex: Int,
        dx: Float,
        dy: Float,
        dz: Float
    ): DffModel {
        val geom = model.geometries.getOrNull(geometryIndex) ?: return model
        if (geom.isNativeGeometry || geom.vertices.isEmpty()) return model

        val updatedVerts = geom.vertices.map { DffVec3(it.x + dx, it.y + dy, it.z + dz) }
        return replaceGeometryVertices(model, geometryIndex, updatedVerts, geom.normals)
    }

    fun rotateGeometryEuler(
        model: DffModel,
        geometryIndex: Int,
        rxDeg: Float,
        ryDeg: Float,
        rzDeg: Float
    ): DffModel {
        val geom = model.geometries.getOrNull(geometryIndex) ?: return model
        if (geom.isNativeGeometry || geom.vertices.isEmpty()) return model

        val center = geom.boundingBox.center
        val rx = Math.toRadians(rxDeg.toDouble())
        val ry = Math.toRadians(ryDeg.toDouble())
        val rz = Math.toRadians(rzDeg.toDouble())

        val cx = cos(rx).toFloat()
        val sx = sin(rx).toFloat()
        val cy = cos(ry).toFloat()
        val sy = sin(ry).toFloat()
        val cz = cos(rz).toFloat()
        val sz = sin(rz).toFloat()

        fun rotatePoint(p: DffVec3, aroundCenter: Boolean): DffVec3 {
            val px = if (aroundCenter) p.x - center.x else p.x
            val py = if (aroundCenter) p.y - center.y else p.y
            val pz = if (aroundCenter) p.z - center.z else p.z

            // X rotation
            val y1 = py * cx - pz * sx
            val z1 = py * sx + pz * cx
            val x1 = px

            // Y rotation
            val x2 = x1 * cy + z1 * sy
            val z2 = -x1 * sy + z1 * cy
            val y2 = y1

            // Z rotation
            val x3 = x2 * cz - y2 * sz
            val y3 = x2 * sz + y2 * cz
            val z3 = z2

            return if (aroundCenter) {
                DffVec3(x3 + center.x, y3 + center.y, z3 + center.z)
            } else {
                val len = sqrt(x3 * x3 + y3 * y3 + z3 * z3).coerceAtLeast(1e-6f)
                DffVec3(x3 / len, y3 / len, z3 / len)
            }
        }

        val updatedVerts = geom.vertices.map { rotatePoint(it, aroundCenter = true) }
        val updatedNormals = geom.normals.map { rotatePoint(it, aroundCenter = false) }
        return replaceGeometryVertices(model, geometryIndex, updatedVerts, updatedNormals)
    }

    fun scaleGeometry(
        model: DffModel,
        geometryIndex: Int,
        sx: Float,
        sy: Float,
        sz: Float
    ): DffModel {
        val geom = model.geometries.getOrNull(geometryIndex) ?: return model
        if (geom.isNativeGeometry || geom.vertices.isEmpty()) return model
        val safeSx = if (sx == 0f) 1f else sx
        val safeSy = if (sy == 0f) 1f else sy
        val safeSz = if (sz == 0f) 1f else sz
        val center = geom.boundingBox.center

        val updatedVerts = geom.vertices.map { v ->
            DffVec3(
                center.x + (v.x - center.x) * safeSx,
                center.y + (v.y - center.y) * safeSy,
                center.z + (v.z - center.z) * safeSz
            )
        }
        return replaceGeometryVertices(model, geometryIndex, updatedVerts, geom.normals)
    }

    fun centerEntireModel(model: DffModel): DffModel {
        val box = model.combinedBoundingBox
        val c = box.center
        var updated = model
        for (i in model.geometries.indices) {
            updated = translateGeometry(updated, i, -c.x, -c.y, -c.z)
        }
        return updated
    }

    fun assignMaterialColor(
        model: DffModel,
        geometryIndex: Int,
        materialIndex: Int,
        colorRgba: Int
    ): DffModel {
        val geom = model.geometries.getOrNull(geometryIndex) ?: return model
        if (materialIndex !in geom.materials.indices) return model
        val newMats = geom.materials.toMutableList()
        newMats[materialIndex] = newMats[materialIndex].copy(colorRgba = colorRgba)
        val newGeoms = model.geometries.toMutableList()
        newGeoms[geometryIndex] = geom.copy(materials = newMats)
        return model.copy(geometries = newGeoms)
    }

    fun toggleGeometryVisibility(model: DffModel, geometryIndex: Int): DffModel {
        if (geometryIndex !in model.geometries.indices) return model
        val updatedHidden = model.hiddenGeometryIndices.toMutableSet()
        if (geometryIndex in updatedHidden) {
            updatedHidden.remove(geometryIndex)
        } else {
            updatedHidden.add(geometryIndex)
        }
        return model.copy(hiddenGeometryIndices = updatedHidden)
    }

    fun showAllGeometries(model: DffModel): DffModel {
        return if (model.hiddenGeometryIndices.isEmpty()) model else model.copy(hiddenGeometryIndices = emptySet())
    }

    fun translateFramePosition(
        model: DffModel,
        frameIndex: Int,
        dx: Float,
        dy: Float,
        dz: Float
    ): DffModel {
        val frame = model.frames.getOrNull(frameIndex) ?: return model
        val updatedFrames = model.frames.toMutableList()
        updatedFrames[frameIndex] = frame.copy(
            position = DffVec3(
                frame.position.x + dx,
                frame.position.y + dy,
                frame.position.z + dz
            )
        )
        return model.copy(frames = updatedFrames)
    }

    fun assignTextureReference(
        model: DffModel,
        geometryIndex: Int,
        materialIndex: Int,
        textureName: String
    ): DffModel {
        val geom = model.geometries.getOrNull(geometryIndex) ?: return model
        if (materialIndex !in geom.materials.indices) return model
        val trimmed = textureName.trim()
        val newMats = geom.materials.toMutableList()
        newMats[materialIndex] = newMats[materialIndex].copy(
            textureName = trimmed.ifBlank { null },
            isTextured = trimmed.isNotBlank()
        )
        val newGeoms = model.geometries.toMutableList()
        newGeoms[geometryIndex] = geom.copy(materials = newMats)
        return model.copy(geometries = newGeoms)
    }

    private fun replaceGeometryVertices(
        model: DffModel,
        geometryIndex: Int,
        vertices: List<DffVec3>,
        normals: List<DffVec3>
    ): DffModel {
        val geom = model.geometries[geometryIndex]
        val box = computeBox(vertices)
        val c = box.center
        var maxR2 = 0f
        for (v in vertices) {
            val dx = v.x - c.x
            val dy = v.y - c.y
            val dz = v.z - c.z
            val r2 = dx * dx + dy * dy + dz * dz
            if (r2 > maxR2) maxR2 = r2
        }
        val sphere = DffBoundingSphere(c.x, c.y, c.z, sqrt(maxR2).coerceAtLeast(0.01f))
        val newGeoms = model.geometries.toMutableList()
        newGeoms[geometryIndex] = geom.copy(
            vertices = vertices,
            normals = normals,
            boundingBox = box,
            boundingSphere = sphere
        )
        return model.copy(geometries = newGeoms)
    }

    private fun computeBox(vertices: List<DffVec3>): DffBoundingBox {
        if (vertices.isEmpty()) return DffBoundingBox(DffVec3(-1f, -1f, -1f), DffVec3(1f, 1f, 1f))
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
        return DffBoundingBox(DffVec3(minX, minY, minZ), DffVec3(maxX, maxY, maxZ))
    }
}
