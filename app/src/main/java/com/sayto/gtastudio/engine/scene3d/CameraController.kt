package com.sayto.gtastudio.engine.scene3d

import com.sayto.gtastudio.engine.renderware.dff.DffBoundingBox
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class CameraState(
    val yawDeg: Float = 38f,
    val pitchDeg: Float = 22f,
    val distance: Float = 5.5f,
    val targetX: Float = 0f,
    val targetY: Float = 0f,
    val targetZ: Float = 0f,
    val fovDeg: Float = 45f
)

data class ViewportOptions(
    val showWireframe: Boolean = false,
    val showMaterials: Boolean = true,
    val enableLighting: Boolean = true,
    val showGrid: Boolean = true,
    val showAxes: Boolean = true,
    val highlightSelectedGeometry: Boolean = true
)

class CameraController(initialState: CameraState = CameraState()) {

    var state: CameraState = initialState
        private set

    fun setState(newState: CameraState) {
        state = newState.copy(
            pitchDeg = newState.pitchDeg.coerceIn(-85f, 85f),
            distance = newState.distance.coerceIn(0.25f, 250f)
        )
    }

    fun orbit(deltaYawDeg: Float, deltaPitchDeg: Float) {
        state = state.copy(
            yawDeg = (state.yawDeg + deltaYawDeg) % 360f,
            pitchDeg = (state.pitchDeg + deltaPitchDeg).coerceIn(-85f, 85f)
        )
    }

    fun zoom(factor: Float) {
        val safeFactor = factor.coerceIn(0.2f, 5f)
        state = state.copy(
            distance = (state.distance / safeFactor).coerceIn(0.25f, 250f)
        )
    }

    fun pan(deltaRightUnits: Float, deltaUpUnits: Float) {
        val yawRad = Math.toRadians(state.yawDeg.toDouble())
        val rightX = cos(yawRad).toFloat()
        val rightZ = -sin(yawRad).toFloat()
        val scale = (state.distance * 0.0022f).coerceAtLeast(0.001f)
        state = state.copy(
            targetX = state.targetX - rightX * deltaRightUnits * scale,
            targetY = state.targetY + deltaUpUnits * scale,
            targetZ = state.targetZ - rightZ * deltaRightUnits * scale
        )
    }

    fun reset() {
        state = CameraState()
    }

    fun centerOnGtaBounds(box: DffBoundingBox) {
        // GTA (x, y, z) maps to GL (x, z, -y)
        val c = box.center
        state = state.copy(
            targetX = c.x,
            targetY = c.z,
            targetZ = -c.y
        )
    }

    fun fitToGtaBounds(box: DffBoundingBox) {
        val c = box.center
        val extent = box.maxExtent.coerceAtLeast(0.4f)
        val idealDistance = (extent * 1.45f).coerceIn(0.8f, 200f)
        state = state.copy(
            targetX = c.x,
            targetY = c.z,
            targetZ = -c.y,
            distance = idealDistance,
            yawDeg = 38f,
            pitchDeg = 22f
        )
    }

    fun buildViewMatrix(): FloatArray {
        val yawRad = Math.toRadians(state.yawDeg.toDouble())
        val pitchRad = Math.toRadians(state.pitchDeg.toDouble())

        val cosPitch = cos(pitchRad)
        val eyeX = state.targetX + (state.distance * cosPitch * sin(yawRad)).toFloat()
        val eyeY = state.targetY + (state.distance * sin(pitchRad)).toFloat()
        val eyeZ = state.targetZ + (state.distance * cosPitch * cos(yawRad)).toFloat()

        return lookAtMatrix(
            eyeX = eyeX,
            eyeY = eyeY,
            eyeZ = eyeZ,
            centerX = state.targetX,
            centerY = state.targetY,
            centerZ = state.targetZ,
            upX = 0f,
            upY = 1f,
            upZ = 0f
        )
    }

    fun buildProjectionMatrix(aspect: Float): FloatArray {
        val safeAspect = if (aspect <= 0.01f) 1f else aspect
        val near = (state.distance * 0.02f).coerceIn(0.05f, 1.0f)
        val far = (state.distance * 35f).coerceAtLeast(180f)
        return perspectiveMatrix(state.fovDeg, safeAspect, near, far)
    }

    companion object {
        fun lookAtMatrix(
            eyeX: Float,
            eyeY: Float,
            eyeZ: Float,
            centerX: Float,
            centerY: Float,
            centerZ: Float,
            upX: Float,
            upY: Float,
            upZ: Float
        ): FloatArray {
            var fx = centerX - eyeX
            var fy = centerY - eyeY
            var fz = centerZ - eyeZ
            val rlf = 1f / sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-6f)
            fx *= rlf
            fy *= rlf
            fz *= rlf

            // s = f x up
            var sx = fy * upZ - fz * upY
            var sy = fz * upX - fx * upZ
            var sz = fx * upY - fy * upX
            val rls = 1f / sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(1e-6f)
            sx *= rls
            sy *= rls
            sz *= rls

            // u = s x f
            val ux = sy * fz - sz * fy
            val uy = sz * fx - sx * fz
            val uz = sx * fy - sy * fx

            val m = FloatArray(16)
            m[0] = sx
            m[1] = ux
            m[2] = -fx
            m[3] = 0f

            m[4] = sy
            m[5] = uy
            m[6] = -fy
            m[7] = 0f

            m[8] = sz
            m[9] = uz
            m[10] = -fz
            m[11] = 0f

            m[12] = -(sx * eyeX + sy * eyeY + sz * eyeZ)
            m[13] = -(ux * eyeX + uy * eyeY + uz * eyeZ)
            m[14] = (fx * eyeX + fy * eyeY + fz * eyeZ)
            m[15] = 1f
            return m
        }

        fun perspectiveMatrix(fovDeg: Float, aspect: Float, near: Float, far: Float): FloatArray {
            val f = 1f / tan(Math.toRadians((fovDeg / 2f).toDouble())).toFloat()
            val rangeReciprocal = 1f / (near - far)
            return floatArrayOf(
                f / aspect, 0f, 0f, 0f,
                0f, f, 0f, 0f,
                0f, 0f, (far + near) * rangeReciprocal, -1f,
                0f, 0f, 2f * far * near * rangeReciprocal, 0f
            )
        }

        fun multiplyMatrices(lhs: FloatArray, rhs: FloatArray): FloatArray {
            val out = FloatArray(16)
            for (col in 0 until 4) {
                for (row in 0 until 4) {
                    var sum = 0f
                    for (k in 0 until 4) {
                        sum += lhs[k * 4 + row] * rhs[col * 4 + k]
                    }
                    out[col * 4 + row] = sum
                }
            }
            return out
        }
    }
}
