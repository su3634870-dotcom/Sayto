package com.sayto.gtastudio.engine.scene3d

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

private class GlMeshVbo(
    val triangleVboId: Int,
    val triangleVertexCount: Int,
    val wireframeVboId: Int,
    val wireframeVertexCount: Int
)

class DffGlRenderer : GLSurfaceView.Renderer {

    private val lock = Any()

    @Volatile
    private var pendingScene: SceneRenderData? = null
    @Volatile
    private var sceneDirty = false
    @Volatile
    private var released = false

    private var uploadedParts: List<GlMeshVbo> = emptyList()
    private var gridVboId: Int = 0
    private var gridVertexCount: Int = 0
    private var axisVboId: Int = 0
    private var axisVertexCount: Int = 0

    @Volatile
    var cameraState: CameraState = CameraState()
        private set

    @Volatile
    var viewportOptions: ViewportOptions = ViewportOptions()
        private set

    private var surfaceWidth = 1
    private var surfaceHeight = 1

    private var meshProgram = 0
    private var lineProgram = 0

    // Mesh program handles
    private var mPosHandle = -1
    private var mNormHandle = -1
    private var mColorHandle = -1
    private var mMvpHandle = -1
    private var mUseLightingHandle = -1

    // Line program handles
    private var lPosHandle = -1
    private var lColorHandle = -1
    private var lMvpHandle = -1

    fun updateScene(scene: SceneRenderData?) {
        synchronized(lock) {
            released = false
            pendingScene = scene
            sceneDirty = true
        }
    }

    fun updateCamera(state: CameraState) {
        cameraState = state
    }

    fun updateOptions(options: ViewportOptions) {
        viewportOptions = options
    }

    fun release() {
        synchronized(lock) {
            released = true
            pendingScene = null
            sceneDirty = false
        }
        deleteSceneVbos()
        if (meshProgram != 0) {
            GLES20.glDeleteProgram(meshProgram)
            meshProgram = 0
        }
        if (lineProgram != 0) {
            GLES20.glDeleteProgram(lineProgram)
            lineProgram = 0
        }
    }

    fun resetStateWithoutGlContext() {
        synchronized(lock) {
            released = true
            pendingScene = null
            sceneDirty = false
        }
        uploadedParts = emptyList()
        gridVboId = 0
        gridVertexCount = 0
        axisVboId = 0
        axisVertexCount = 0
        meshProgram = 0
        lineProgram = 0
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        released = false
        // EGL context recreation invalidates old VBO/program IDs on Android
        uploadedParts = emptyList()
        gridVboId = 0
        axisVboId = 0
        meshProgram = 0
        lineProgram = 0

        GLES20.glClearColor(0.039f, 0.035f, 0.071f, 1.0f) // Deep Obsidian
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        meshProgram = createProgram(MESH_VERTEX_SHADER, MESH_FRAGMENT_SHADER)
        if (meshProgram != 0) {
            mPosHandle = GLES20.glGetAttribLocation(meshProgram, "aPosition")
            mNormHandle = GLES20.glGetAttribLocation(meshProgram, "aNormal")
            mColorHandle = GLES20.glGetAttribLocation(meshProgram, "aColor")
            mMvpHandle = GLES20.glGetUniformLocation(meshProgram, "uMvpMatrix")
            mUseLightingHandle = GLES20.glGetUniformLocation(meshProgram, "uUseLighting")
        }

        lineProgram = createProgram(LINE_VERTEX_SHADER, LINE_FRAGMENT_SHADER)
        if (lineProgram != 0) {
            lPosHandle = GLES20.glGetAttribLocation(lineProgram, "aPosition")
            lColorHandle = GLES20.glGetAttribLocation(lineProgram, "aColor")
            lMvpHandle = GLES20.glGetUniformLocation(lineProgram, "uMvpMatrix")
        }

        synchronized(lock) {
            if (pendingScene != null) {
                sceneDirty = true
            }
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceWidth = width.coerceAtLeast(1)
        surfaceHeight = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (released) return
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        if (sceneDirty) {
            uploadPendingScene()
        }

        val aspect = surfaceWidth.toFloat() / surfaceHeight.toFloat().coerceAtLeast(1f)
        val controller = CameraController(cameraState)
        val view = controller.buildViewMatrix()
        val proj = controller.buildProjectionMatrix(aspect)
        val mvp = CameraController.multiplyMatrices(proj, view)

        val opts = viewportOptions

        if (opts.showGrid && gridVboId != 0 && gridVertexCount > 0) {
            drawVboLines(gridVboId, gridVertexCount, mvp, lineWidth = 1.2f)
        }

        if (opts.showAxes && axisVboId != 0 && axisVertexCount > 0) {
            drawVboLines(axisVboId, axisVertexCount, mvp, lineWidth = 2.6f)
        }

        if (uploadedParts.isNotEmpty() && meshProgram != 0) {
            drawSolidMeshParts(mvp, opts.enableLighting)
            if (opts.showWireframe) {
                GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL)
                GLES20.glPolygonOffset(1f, 1f)
                for (part in uploadedParts) {
                    if (part.wireframeVboId != 0 && part.wireframeVertexCount > 0) {
                        drawVboLines(part.wireframeVboId, part.wireframeVertexCount, mvp, lineWidth = 1.4f)
                    }
                }
                GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
            }
        }
    }

    private fun uploadPendingScene() {
        val scene: SceneRenderData?
        synchronized(lock) {
            scene = pendingScene
            sceneDirty = false
        }

        deleteSceneVbos()
        if (scene == null) {
            return
        }

        val builtParts = ArrayList<GlMeshVbo>(scene.parts.size)
        for (part in scene.parts) {
            if (part.triangleVertices.isEmpty()) continue
            val triVbo = createStaticVbo(part.triangleVertices)
            val triVerts = part.triangleVertices.size / SceneMeshBuilder.MESH_STRIDE_FLOATS
            val wireVbo = if (part.wireframeVertices.isNotEmpty()) {
                createStaticVbo(part.wireframeVertices)
            } else {
                0
            }
            val wireVerts = if (wireVbo != 0) {
                part.wireframeVertices.size / SceneMeshBuilder.LINE_STRIDE_FLOATS
            } else {
                0
            }
            if (triVbo != 0 && triVerts > 0) {
                builtParts += GlMeshVbo(
                    triangleVboId = triVbo,
                    triangleVertexCount = triVerts,
                    wireframeVboId = wireVbo,
                    wireframeVertexCount = wireVerts
                )
            }
        }
        uploadedParts = builtParts

        if (scene.gridLines.isNotEmpty()) {
            gridVboId = createStaticVbo(scene.gridLines)
            gridVertexCount = if (gridVboId != 0) scene.gridLines.size / SceneMeshBuilder.LINE_STRIDE_FLOATS else 0
        }
        if (scene.axisLines.isNotEmpty()) {
            axisVboId = createStaticVbo(scene.axisLines)
            axisVertexCount = if (axisVboId != 0) scene.axisLines.size / SceneMeshBuilder.LINE_STRIDE_FLOATS else 0
        }
    }

    private fun deleteSceneVbos() {
        val ids = mutableListOf<Int>()
        for (part in uploadedParts) {
            if (part.triangleVboId != 0) ids += part.triangleVboId
            if (part.wireframeVboId != 0) ids += part.wireframeVboId
        }
        if (gridVboId != 0) ids += gridVboId
        if (axisVboId != 0) ids += axisVboId

        if (ids.isNotEmpty()) {
            val arr = ids.toIntArray()
            GLES20.glDeleteBuffers(arr.size, arr, 0)
        }
        uploadedParts = emptyList()
        gridVboId = 0
        gridVertexCount = 0
        axisVboId = 0
        axisVertexCount = 0
    }

    private fun createStaticVbo(data: FloatArray): Int {
        if (data.isEmpty()) return 0
        val buffers = IntArray(1)
        GLES20.glGenBuffers(1, buffers, 0)
        val vboId = buffers[0]
        if (vboId == 0) return 0

        val byteCount = data.size * 4
        val nativeBuf = ByteBuffer.allocateDirect(byteCount)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(data)
                position(0)
            }

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, byteCount, nativeBuf, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        return vboId
    }

    private fun drawSolidMeshParts(mvp: FloatArray, useLighting: Boolean) {
        if (mPosHandle < 0 || mNormHandle < 0 || mColorHandle < 0) return
        GLES20.glUseProgram(meshProgram)
        GLES20.glUniformMatrix4fv(mMvpHandle, 1, false, mvp, 0)
        GLES20.glUniform1i(mUseLightingHandle, if (useLighting) 1 else 0)

        val strideBytes = SceneMeshBuilder.MESH_STRIDE_FLOATS * 4
        for (part in uploadedParts) {
            if (part.triangleVboId == 0 || part.triangleVertexCount <= 0) continue

            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, part.triangleVboId)
            GLES20.glEnableVertexAttribArray(mPosHandle)
            GLES20.glVertexAttribPointer(mPosHandle, 3, GLES20.GL_FLOAT, false, strideBytes, 0)

            GLES20.glEnableVertexAttribArray(mNormHandle)
            GLES20.glVertexAttribPointer(mNormHandle, 3, GLES20.GL_FLOAT, false, strideBytes, 3 * 4)

            GLES20.glEnableVertexAttribArray(mColorHandle)
            GLES20.glVertexAttribPointer(mColorHandle, 4, GLES20.GL_FLOAT, false, strideBytes, 6 * 4)

            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, part.triangleVertexCount)

            GLES20.glDisableVertexAttribArray(mPosHandle)
            GLES20.glDisableVertexAttribArray(mNormHandle)
            GLES20.glDisableVertexAttribArray(mColorHandle)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        }
    }

    private fun drawVboLines(vboId: Int, vertexCount: Int, mvp: FloatArray, lineWidth: Float) {
        if (lineProgram == 0 || vboId == 0 || vertexCount <= 0 || lPosHandle < 0 || lColorHandle < 0) return
        GLES20.glUseProgram(lineProgram)
        GLES20.glLineWidth(lineWidth)
        GLES20.glUniformMatrix4fv(lMvpHandle, 1, false, mvp, 0)

        val strideBytes = SceneMeshBuilder.LINE_STRIDE_FLOATS * 4
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
        GLES20.glEnableVertexAttribArray(lPosHandle)
        GLES20.glVertexAttribPointer(lPosHandle, 3, GLES20.GL_FLOAT, false, strideBytes, 0)

        GLES20.glEnableVertexAttribArray(lColorHandle)
        GLES20.glVertexAttribPointer(lColorHandle, 4, GLES20.GL_FLOAT, false, strideBytes, 3 * 4)

        GLES20.glDrawArrays(GLES20.GL_LINES, 0, vertexCount)

        GLES20.glDisableVertexAttribArray(lPosHandle)
        GLES20.glDisableVertexAttribArray(lColorHandle)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    private fun createProgram(vertexSource: String, fragmentSource: String): Int {
        val vShader = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        if (vShader == 0 || fShader == 0) {
            if (vShader != 0) GLES20.glDeleteShader(vShader)
            if (fShader != 0) GLES20.glDeleteShader(fShader)
            return 0
        }
        val prog = GLES20.glCreateProgram()
        if (prog == 0) {
            GLES20.glDeleteShader(vShader)
            GLES20.glDeleteShader(fShader)
            return 0
        }
        GLES20.glAttachShader(prog, vShader)
        GLES20.glAttachShader(prog, fShader)
        GLES20.glLinkProgram(prog)
        GLES20.glDeleteShader(vShader)
        GLES20.glDeleteShader(fShader)
        val status = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            GLES20.glDeleteProgram(prog)
            return 0
        }
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        if (shader == 0) return 0
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    companion object {
        private const val MESH_VERTEX_SHADER = """
            uniform mat4 uMvpMatrix;
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            attribute vec4 aColor;
            varying vec3 vNormal;
            varying vec4 vColor;
            void main() {
                vNormal = aNormal;
                vColor = aColor;
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
            }
        """

        private const val MESH_FRAGMENT_SHADER = """
            precision mediump float;
            uniform int uUseLighting;
            varying vec3 vNormal;
            varying vec4 vColor;
            void main() {
                if (uUseLighting == 1) {
                    vec3 n = normalize(vNormal);
                    vec3 keyLight = normalize(vec3(0.45, 0.85, 0.55));
                    vec3 rimLight = normalize(vec3(-0.6, 0.3, -0.7));
                    float diff1 = abs(dot(n, keyLight)) * 0.65;
                    float diff2 = max(dot(n, rimLight), 0.0) * 0.25;
                    float lighting = clamp(0.32 + diff1 + diff2, 0.25, 1.15);
                    gl_FragColor = vec4(vColor.rgb * lighting, vColor.a);
                } else {
                    gl_FragColor = vColor;
                }
            }
        """

        private const val LINE_VERTEX_SHADER = """
            uniform mat4 uMvpMatrix;
            attribute vec3 aPosition;
            attribute vec4 aColor;
            varying vec4 vColor;
            void main() {
                vColor = aColor;
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
            }
        """

        private const val LINE_FRAGMENT_SHADER = """
            precision mediump float;
            varying vec4 vColor;
            void main() {
                gl_FragColor = vColor;
            }
        """
    }
}
