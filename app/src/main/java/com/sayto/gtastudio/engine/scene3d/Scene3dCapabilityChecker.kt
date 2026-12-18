package com.sayto.gtastudio.engine.scene3d

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import com.sayto.gtastudio.domain.interfaces.RenderWareEngine
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.renderware.dff.DffModel
import com.sayto.gtastudio.engine.renderware.dff.RealDffReader

data class OpenGlCapabilityInfo(
    val supported: Boolean,
    val glEsVersionString: String,
    val majorVersion: Int
)

object Scene3dCapabilityChecker {

    fun checkOpenGlCapability(context: Context): OpenGlCapabilityInfo {
        return runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val reqVersion = am?.deviceConfigurationInfo?.reqGlEsVersion ?: 0
            val major = (reqVersion and 0xFFFF0000.toInt()) ushr 16
            val minor = reqVersion and 0xFFFF
            val versionString = if (major > 0) "OpenGL ES $major.$minor" else "Unknown"
            OpenGlCapabilityInfo(
                supported = reqVersion >= 0x20000,
                glEsVersionString = versionString,
                majorVersion = major
            )
        }.getOrElse {
            OpenGlCapabilityInfo(
                supported = false,
                glEsVersionString = "Unknown",
                majorVersion = 0
            )
        }
    }

    fun isOpenGlEsSupported(context: Context): Boolean =
        checkOpenGlCapability(context).supported
}

class RealRenderWareEngine(
    private val context: Context,
    private val dffReader: RealDffReader
) : RenderWareEngine {

    override val engineId: String = "sayto-rw-gles2-v1"
    override val isAvailable: Boolean
        get() = Scene3dCapabilityChecker.isOpenGlEsSupported(context)

    @Volatile
    var preparedScene: SceneRenderData? = null
        private set

    @Volatile
    var preparedModel: DffModel? = null
        private set

    override suspend fun prepareScene(modelUri: Uri): OperationState<Unit> {
        if (!isAvailable) {
            return OperationState.Unsupported("OpenGL ES 2.0+")
        }
        return when (val result = dffReader.loadDffModel(modelUri)) {
            is OperationState.Success -> {
                val model = result.data
                preparedModel = model
                preparedScene = SceneMeshBuilder.buildScene(
                    model = model,
                    showMaterials = true,
                    selectedGeometryIndex = 0,
                    highlightSelectedGeometry = true
                )
                OperationState.Success(Unit)
            }
            is OperationState.Error -> OperationState.Error(result.message, result.cause)
            is OperationState.Unsupported -> OperationState.Unsupported(result.formatOrReason)
            else -> OperationState.Error("Failed to prepare RenderWare scene")
        }
    }

    override fun releaseScene() {
        preparedModel = null
        preparedScene = null
    }
}
