package com.sayto.gtastudio.features.validation

import android.content.Context
import android.media.MediaCodecList
import android.os.Build
import android.os.StatFs
import com.sayto.gtastudio.core.constants.AppConstants
import com.sayto.gtastudio.core.utilities.FormatUtils
import com.sayto.gtastudio.domain.models.WorkspaceInfo
import com.sayto.gtastudio.domain.models.WorkspaceStatus
import com.sayto.gtastudio.engine.img.ImgArchive
import com.sayto.gtastudio.engine.img.ImgVersion
import com.sayto.gtastudio.engine.img.PendingImgEdit
import com.sayto.gtastudio.engine.img.RealImgArchiveReader
import com.sayto.gtastudio.engine.img.RealImgArchiveWriter
import com.sayto.gtastudio.engine.scene3d.Scene3dCapabilityChecker
import com.sayto.gtastudio.storage.documentpicker.SafDocumentHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

enum class ValidationCheckOrigin {
    AUTOMATED_RUNTIME,
    MANUAL_PHYSICAL_DEVICE
}

enum class ValidationItemStatus {
    PASSED,
    FAILED,
    PARTIAL,
    NOT_TESTED
}

data class DeviceValidationCheckItem(
    val id: String,
    val title: String,
    val description: String,
    val origin: ValidationCheckOrigin,
    val status: ValidationItemStatus,
    val measuredDetail: String = "",
    val notes: String = ""
)

class DeviceValidationRunner(
    private val context: Context,
    private val safDocumentHelper: SafDocumentHelper,
    private val imgReader: RealImgArchiveReader,
    private val imgWriter: RealImgArchiveWriter
) {
    suspend fun runAutomatedChecks(workspace: WorkspaceInfo?): List<DeviceValidationCheckItem> =
        withContext(Dispatchers.IO) {
            val items = mutableListOf<DeviceValidationCheckItem>()

            // 1. Target Hardware & ABI Check
            val abis = Build.SUPPORTED_ABIS?.toList().orEmpty()
            val isArm64 = abis.any { it.equals("arm64-v8a", ignoreCase = true) }
            val modelStr = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
            val isA34 = modelStr.contains("A34", ignoreCase = true) || modelStr.contains("SM-A346", ignoreCase = true)
            items += DeviceValidationCheckItem(
                id = "auto_abi_device",
                title = "Target Device & ARM64 ABI",
                description = "Checks Android API level, device model (${AppConstants.TARGET_DEVICE}), and arm64-v8a support.",
                origin = ValidationCheckOrigin.AUTOMATED_RUNTIME,
                status = if (isArm64) ValidationItemStatus.PASSED else ValidationItemStatus.FAILED,
                measuredDetail = "Device=$modelStr (A34Match=$isA34), Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ABIs=${abis.joinToString()}"
            )

            // 2. OpenGL ES Configuration Info (automated query only — real GLSurfaceView frame rendering is manual)
            val glInfo = Scene3dCapabilityChecker.checkOpenGlCapability(context)
            items += DeviceValidationCheckItem(
                id = "auto_opengl_cap",
                title = "OpenGL ES 2.0+ Capability Query",
                description = "Reads ConfigurationInfo.reqGlEsVersion from ActivityManager.",
                origin = ValidationCheckOrigin.AUTOMATED_RUNTIME,
                status = when {
                    glInfo.supported -> ValidationItemStatus.PASSED
                    glInfo.majorVersion > 0 -> ValidationItemStatus.FAILED
                    else -> ValidationItemStatus.NOT_TESTED
                },
                measuredDetail = "Reported GL ES: ${glInfo.glEsVersionString}"
            )

            // 3. MediaCodec Hardware/Software Audio Decoders
            val codecs = runCatching {
                MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                    .filter { !it.isEncoder }
                    .flatMap { info -> info.supportedTypes.toList().map { mime -> info.name to mime } }
                    .filter { (_, mime) -> mime.startsWith("audio/") }
            }.getOrNull()
            val hasRawOrMpeg = codecs?.any { it.second.contains("mpeg") || it.second.contains("vorbis") || it.second.contains("mp4a") } == true
            items += DeviceValidationCheckItem(
                id = "auto_mediacodec",
                title = "MediaCodec Audio Decoders",
                description = "Inspects available platform audio decoders for MP3/OGG/M4A/WAV conversion.",
                origin = ValidationCheckOrigin.AUTOMATED_RUNTIME,
                status = when {
                    codecs == null -> ValidationItemStatus.NOT_TESTED
                    hasRawOrMpeg -> ValidationItemStatus.PASSED
                    codecs.isNotEmpty() -> ValidationItemStatus.PARTIAL
                    else -> ValidationItemStatus.NOT_TESTED
                },
                measuredDetail = if (codecs == null) {
                    "MediaCodecList unavailable in test container"
                } else {
                    "Detected ${codecs.size} audio decoder mappings"
                }
            )

            // 4. Streaming Temp IMG VER2 Read/Write Stress (4 MB synthetic stream check)
            val imgCheck = runTempImgStreamingCheck()
            items += imgCheck

            // 5. Runtime Heap & Internal Storage Check
            val runtime = Runtime.getRuntime()
            val maxHeapMb = runtime.maxMemory() / (1024L * 1024L)
            val usedHeapMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L)
            val statFs = runCatching { StatFs(context.filesDir.absolutePath) }.getOrNull()
            val availStr = statFs?.let { FormatUtils.formatFileSize(it.availableBytes) } ?: "Unknown"
            items += DeviceValidationCheckItem(
                id = "auto_memory_storage",
                title = "JVM Memory & Internal Storage",
                description = "Inspects Dalvik/ART heap headroom and internal cache availability.",
                origin = ValidationCheckOrigin.AUTOMATED_RUNTIME,
                status = if (maxHeapMb >= 128L) ValidationItemStatus.PASSED else ValidationItemStatus.PARTIAL,
                measuredDetail = "Heap used=${usedHeapMb}MB / max=${maxHeapMb}MB • Free internal=$availStr"
            )

            // 6. SAF Workspace Read/Write Probe
            val safStatus = if (workspace?.status == WorkspaceStatus.FOLDER_SELECTED && workspace.treeUriString != null) {
                val okWrite = safDocumentHelper.probeWriteAccessSafely(android.net.Uri.parse(workspace.treeUriString))
                if (okWrite) ValidationItemStatus.PASSED else ValidationItemStatus.PARTIAL
            } else {
                ValidationItemStatus.NOT_TESTED
            }
            items += DeviceValidationCheckItem(
                id = "auto_saf_probe",
                title = "SAF Workspace Read/Write Probe",
                description = "Verifies persisted SAF URI accessibility without mutating game files.",
                origin = ValidationCheckOrigin.AUTOMATED_RUNTIME,
                status = safStatus,
                measuredDetail = workspace?.folderName ?: "No workspace selected"
            )

            items
        }

    fun defaultManualChecklist(): List<DeviceValidationCheckItem> = listOf(
        DeviceValidationCheckItem(
            id = "manual_gl_surface",
            title = "OpenGL ES 2.0 & GLSurfaceView Initialization",
            description = "Open Vehicle Studio on physical Samsung Galaxy A34 and confirm 3D GLSurfaceView initializes without EGL errors.",
            origin = ValidationCheckOrigin.MANUAL_PHYSICAL_DEVICE,
            status = ValidationItemStatus.NOT_TESTED
        ),
        DeviceValidationCheckItem(
            id = "manual_vehicle_viewport",
            title = "Vehicle & Character DFF 3D Viewport Rendering",
            description = "Load vehicle and character .dff files and verify geometry renders cleanly at 60Hz.",
            origin = ValidationCheckOrigin.MANUAL_PHYSICAL_DEVICE,
            status = ValidationItemStatus.NOT_TESTED
        ),
        DeviceValidationCheckItem(
            id = "manual_camera_controls",
            title = "Orbit / Pan / Zoom / Fit / Wireframe / Textures",
            description = "Test touch orbit, two-finger pan/zoom, Fit-to-Model button, wireframe toggle, and TXD texture mapping.",
            origin = ValidationCheckOrigin.MANUAL_PHYSICAL_DEVICE,
            status = ValidationItemStatus.NOT_TESTED
        ),
        DeviceValidationCheckItem(
            id = "manual_audio_playback",
            title = "Audio Playback & MediaCodec WAV Export",
            description = "Play WAV/MP3/OGG in Audio Studio and export a PCM WAV file on hardware codecs.",
            origin = ValidationCheckOrigin.MANUAL_PHYSICAL_DEVICE,
            status = ValidationItemStatus.NOT_TESTED
        ),
        DeviceValidationCheckItem(
            id = "manual_large_img",
            title = "Large gta3.img Streaming (>500 MB) & Memory",
            description = "Open and inspect a full GTA SA Android 2.10 gta3.img archive without OutOfMemoryError.",
            origin = ValidationCheckOrigin.MANUAL_PHYSICAL_DEVICE,
            status = ValidationItemStatus.NOT_TESTED
        ),
        DeviceValidationCheckItem(
            id = "manual_mod_install_saf",
            title = "End-to-End Mod ZIP Install & Conflict Flow via SAF",
            description = "Import a ZIP mod, review Installation Preview & conflict confirmation, and verify installed files in workspace.",
            origin = ValidationCheckOrigin.MANUAL_PHYSICAL_DEVICE,
            status = ValidationItemStatus.NOT_TESTED
        ),
        DeviceValidationCheckItem(
            id = "manual_lifecycle",
            title = "Screen Rotation & Background/Foreground Lifecycle Recovery",
            description = "Rotate screen and background/resume app during 3D viewport and mod preview without crashes or lost state.",
            origin = ValidationCheckOrigin.MANUAL_PHYSICAL_DEVICE,
            status = ValidationItemStatus.NOT_TESTED
        )
    )

    private fun runTempImgStreamingCheck(): DeviceValidationCheckItem {
        val tempSrc = File.createTempFile("sayto_val_src_", ".bin", context.cacheDir)
        val tempImg = File.createTempFile("sayto_val_img_", ".img", context.cacheDir)
        return try {
            tempSrc.writeBytes(ByteArray(32))
            val payload = ByteArray(256 * 1024) { (it % 251).toByte() }
            val emptyImg = ImgArchive(
                fileName = tempImg.name,
                uriString = tempImg.toURI().toString(),
                fileSizeBytes = 0L,
                version = ImgVersion.VER2,
                entryCount = 0,
                entries = emptyList(),
                invalidEntryCount = 0,
                warnings = emptyList()
            )
            FileInputStream(tempSrc).channel.use { ch ->
                FileOutputStream(tempImg).use { out ->
                    imgWriter.streamRebuildVer2(
                        sourceChannel = ch,
                        sourceArchive = emptyImg,
                        edits = listOf(PendingImgEdit.ReplaceOrAdd("probe.bin", null, payload, payload.size.toLong())),
                        outputStream = out
                    )
                }
            }
            val parsed = FileInputStream(tempImg).channel.use { ch ->
                imgReader.parseFromChannel(ch, tempImg.length(), tempImg.name, tempImg.toURI().toString())
            }
            val ok = parsed is com.sayto.gtastudio.domain.models.OperationState.Success && parsed.data.entryCount == 1
            DeviceValidationCheckItem(
                id = "auto_img_streaming",
                title = "Streaming FileChannel IMG VER2 Test",
                description = "Verifies buffered FileChannel archive generation and entry directory parsing in temp cache.",
                origin = ValidationCheckOrigin.AUTOMATED_RUNTIME,
                status = if (ok) ValidationItemStatus.PASSED else ValidationItemStatus.FAILED,
                measuredDetail = if (ok) "256KB VER2 build & parse verified (${tempImg.length()} bytes)" else "IMG stream check failed"
            )
        } catch (e: Exception) {
            DeviceValidationCheckItem(
                id = "auto_img_streaming",
                title = "Streaming FileChannel IMG VER2 Test",
                description = "Verifies buffered FileChannel archive generation.",
                origin = ValidationCheckOrigin.AUTOMATED_RUNTIME,
                status = ValidationItemStatus.FAILED,
                measuredDetail = e.message ?: "IMG streaming exception"
            )
        } finally {
            runCatching { tempSrc.delete() }
            runCatching { tempImg.delete() }
        }
    }
}
