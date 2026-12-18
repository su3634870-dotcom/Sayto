package com.sayto.gtastudio.engine.validation

import android.content.Context
import android.net.Uri
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.audio.AudioEventsAndWaveformEngine
import com.sayto.gtastudio.engine.renderware.dff.RealDffReader
import com.sayto.gtastudio.engine.renderware.txd.RealTxdReader
import com.sayto.gtastudio.engine.vehicle.HandlingEditorEngine
import com.sayto.gtastudio.engine.world.ColInspector
import com.sayto.gtastudio.engine.world.IdeWorldParser
import com.sayto.gtastudio.engine.world.IplParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class ValidationTier(val labelEn: String, val labelAr: String) {
    SAFE("SAFE", "آمن ومتوافق"),
    REQUIRES_REVIEW("REQUIRES_REVIEW", "يتطلب مراجعة"),
    PARTIALLY_SUPPORTED("PARTIALLY_SUPPORTED", "دعم جزئي"),
    UNSUPPORTED("UNSUPPORTED", "غير مدعوم"),
    INVALID_OR_CORRUPTED("INVALID_OR_CORRUPTED", "تالف أو غير صالح")
}

data class ValidationCheckItem(
    val title: String,
    val passed: Boolean,
    val detail: String
)

data class LiveComparisonDelta(
    val label: String,
    val beforeValue: String,
    val afterValue: String,
    val changed: Boolean
)

data class ModValidationReport(
    val fileName: String,
    val extension: String,
    val sizeBytes: Long,
    val tier: ValidationTier,
    val summary: String,
    val checks: List<ValidationCheckItem>,
    val metrics: Map<String, String> = emptyMap(),
    val timestampMillis: Long = System.currentTimeMillis()
)

class AdvancedModValidator(
    private val context: Context,
    private val dffReader: RealDffReader,
    private val txdReader: RealTxdReader
) {

    suspend fun validateUri(
        uri: Uri,
        fileName: String,
        sizeBytes: Long
    ): ModValidationReport = withContext(Dispatchers.IO) {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val checks = mutableListOf<ValidationCheckItem>()

        if (sizeBytes <= 0L) {
            val bytesCheck = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()
            if (bytesCheck == null || bytesCheck.isEmpty()) {
                return@withContext ModValidationReport(
                    fileName = fileName,
                    extension = ext,
                    sizeBytes = 0L,
                    tier = ValidationTier.INVALID_OR_CORRUPTED,
                    summary = "Empty or unreadable file ($fileName).",
                    checks = listOf(ValidationCheckItem("Stream Readability", false, "0 bytes read"))
                )
            }
        }

        when (ext) {
            "dff" -> {
                when (val res = dffReader.loadDffModel(uri)) {
                    is OperationState.Success -> {
                        val m = res.data
                        val highPoly = m.totalTriangleCount > 120_000
                        val hasNative = m.compatibility.hasNativeGeometry
                        checks += ValidationCheckItem("RenderWare Clump", true, "RW ${m.libraryVersion}")
                        checks += ValidationCheckItem("Geometry Poly Budget", !highPoly, "${m.totalVertexCount} verts, ${m.totalTriangleCount} tris")
                        checks += ValidationCheckItem("Rendering & Editability", m.compatibility.isSupportedForRendering, "Native=$hasNative, Skin=${m.compatibility.hasSkinning}")
                        val tier = when {
                            !m.compatibility.isSupportedForRendering -> ValidationTier.PARTIALLY_SUPPORTED
                            highPoly || m.compatibility.warnings.isNotEmpty() -> ValidationTier.REQUIRES_REVIEW
                            else -> ValidationTier.SAFE
                        }
                        ModValidationReport(
                            fileName = fileName,
                            extension = ext,
                            sizeBytes = m.fileSizeBytes,
                            tier = tier,
                            summary = "DFF RW ${m.libraryVersion} • ${m.geometries.size} geometries • ${m.totalTriangleCount} tris",
                            checks = checks,
                            metrics = mapOf(
                                "vertices" to m.totalVertexCount.toString(),
                                "triangles" to m.totalTriangleCount.toString(),
                                "textures" to m.textureReferences.size.toString()
                            )
                        )
                    }
                    is OperationState.Unsupported -> ModValidationReport(
                        fileName, ext, sizeBytes, ValidationTier.UNSUPPORTED,
                        "Unsupported DFF variant: ${res.formatOrReason}",
                        listOf(ValidationCheckItem("DFF Format", false, res.formatOrReason))
                    )
                    is OperationState.Error -> ModValidationReport(
                        fileName, ext, sizeBytes, ValidationTier.INVALID_OR_CORRUPTED,
                        res.message,
                        listOf(ValidationCheckItem("DFF Parse", false, res.message))
                    )
                    else -> ModValidationReport(fileName, ext, sizeBytes, ValidationTier.INVALID_OR_CORRUPTED, "Unknown DFF failure", checks)
                }
            }
            "txd" -> {
                when (val res = txdReader.loadTxdDictionary(uri)) {
                    is OperationState.Success -> {
                        val dict = res.data
                        val emptyDict = dict.textures.isEmpty()
                        val hasUnsupportedTex = dict.textures.any { !it.isSupported }
                        checks += ValidationCheckItem("TXD Dictionary Header", true, "RW ${dict.libraryVersion}")
                        checks += ValidationCheckItem("Texture Slots", !emptyDict, "${dict.textures.size} entries")
                        checks += ValidationCheckItem("Pixel Decoding Support", !hasUnsupportedTex, if (hasUnsupportedTex) "Contains unsupported raster" else "All rasters decodable")
                        val tier = when {
                            emptyDict -> ValidationTier.REQUIRES_REVIEW
                            hasUnsupportedTex -> ValidationTier.PARTIALLY_SUPPORTED
                            else -> ValidationTier.SAFE
                        }
                        ModValidationReport(
                            fileName, ext, sizeBytes, tier,
                            "TXD ${dict.textures.size} textures (RW ${dict.libraryVersion})",
                            checks,
                            mapOf("textureCount" to dict.textures.size.toString())
                        )
                    }
                    is OperationState.Unsupported -> ModValidationReport(fileName, ext, sizeBytes, ValidationTier.UNSUPPORTED, res.formatOrReason, checks)
                    is OperationState.Error -> ModValidationReport(fileName, ext, sizeBytes, ValidationTier.INVALID_OR_CORRUPTED, res.message, checks)
                    else -> ModValidationReport(fileName, ext, sizeBytes, ValidationTier.INVALID_OR_CORRUPTED, "TXD read failed", checks)
                }
            }
            "img" -> {
                val head = readHeadBytes(uri, 16)
                val magic = if (head.size >= 4) String(head, 0, 4, Charsets.US_ASCII) else ""
                if (magic == "VER2" && head.size >= 8) {
                    val count = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN).getInt(4)
                    val tier = if (count in 1..100_000) ValidationTier.SAFE else ValidationTier.REQUIRES_REVIEW
                    ModValidationReport(
                        fileName, ext, sizeBytes, tier,
                        "IMG VER2 archive with $count directory entries",
                        listOf(ValidationCheckItem("IMG VER2 Magic", true, "$count entries")),
                        mapOf("entries" to count.toString())
                    )
                } else {
                    ModValidationReport(
                        fileName, ext, sizeBytes, ValidationTier.INVALID_OR_CORRUPTED,
                        "Missing IMG VER2 magic header (got '$magic')",
                        listOf(ValidationCheckItem("IMG VER2 Magic", false, "Expected VER2"))
                    )
                }
            }
            "col" -> {
                val bytes = readAllBytes(uri, 2 * 1024 * 1024)
                val col = ColInspector.inspectBytes(bytes, fileName)
                ModValidationReport(
                    fileName, ext, sizeBytes,
                    if (col.isValid) ValidationTier.PARTIALLY_SUPPORTED else ValidationTier.INVALID_OR_CORRUPTED,
                    col.notes,
                    listOf(ValidationCheckItem("COL Structure (Read-Only)", col.isValid, "${col.entryCount} models, ${col.totalFaces} faces"))
                )
            }
            "ipl" -> {
                val text = readText(uri)
                val doc = IplParser.parse(text, fileName)
                val valid = doc.instances.isNotEmpty() || doc.parkedCars.isNotEmpty() || doc.sectionLineCounts.isNotEmpty()
                val hasOutOfBounds = doc.instances.any { it.posX !in -3200f..3200f || it.posY !in -3200f..3200f }
                val tier = when {
                    !valid -> ValidationTier.INVALID_OR_CORRUPTED
                    hasOutOfBounds -> ValidationTier.REQUIRES_REVIEW
                    else -> ValidationTier.SAFE
                }
                ModValidationReport(
                    fileName, ext, sizeBytes, tier,
                    "IPL: ${doc.instances.size} inst, ${doc.parkedCars.size} cars",
                    listOf(
                        ValidationCheckItem("IPL Sections", valid, doc.sectionLineCounts.keys.joinToString()),
                        ValidationCheckItem("SA Map Bounds (-3000..3000)", !hasOutOfBounds, if (hasOutOfBounds) "Out-of-bounds coords detected" else "All within SA bounds")
                    )
                )
            }
            "ide" -> {
                val text = readText(uri)
                val doc = IdeWorldParser.parse(text)
                val valid = doc.objects.isNotEmpty() || doc.peds.isNotEmpty()
                ModValidationReport(
                    fileName, ext, sizeBytes,
                    if (valid) ValidationTier.SAFE else ValidationTier.REQUIRES_REVIEW,
                    "IDE: ${doc.objects.size} objects, ${doc.peds.size} peds",
                    listOf(ValidationCheckItem("IDE Parse", valid, "${doc.objects.size} objs / ${doc.peds.size} peds"))
                )
            }
            "cfg" -> {
                val text = readText(uri)
                if (fileName.contains("handling", ignoreCase = true)) {
                    val doc = HandlingEditorEngine.parseHandlingDocument(text)
                    val entries = doc.entries
                    val warnings = entries.flatMap { HandlingEditorEngine.validate(it) }
                    val hasCritical = warnings.any { it.isCritical }
                    val tier = when {
                        entries.isEmpty() -> ValidationTier.REQUIRES_REVIEW
                        hasCritical -> ValidationTier.INVALID_OR_CORRUPTED
                        warnings.isNotEmpty() -> ValidationTier.REQUIRES_REVIEW
                        else -> ValidationTier.SAFE
                    }
                    ModValidationReport(
                        fileName, ext, sizeBytes, tier,
                        "handling.cfg: ${entries.size} vehicles, ${warnings.size} warnings",
                        listOf(ValidationCheckItem("Handling Physics Constraints", !hasCritical, "${warnings.size} issues"))
                    )
                } else {
                    ModValidationReport(fileName, ext, sizeBytes, ValidationTier.SAFE, "Text CFG (${text.lines().size} lines)", emptyList())
                }
            }
            "wav" -> {
                val wav = AudioEventsAndWaveformEngine.sampleWavWaveform(context, uri)
                if (wav != null) {
                    ModValidationReport(
                        fileName, ext, sizeBytes, ValidationTier.SAFE,
                        "PCM WAV ${wav.sampleRateHz}Hz ${wav.channels}ch",
                        listOf(ValidationCheckItem("RIFF/WAVE 16-bit PCM", true, "Peak=${(wav.peakNormalized * 100).toInt()}%"))
                    )
                } else {
                    ModValidationReport(fileName, ext, sizeBytes, ValidationTier.REQUIRES_REVIEW, "Non-16-bit PCM or compressed WAV container", emptyList())
                }
            }
            "idx", "osw" -> ModValidationReport(
                fileName, ext, sizeBytes, ValidationTier.PARTIALLY_SUPPORTED,
                "GTA Mobile Audio Bank (.$ext): Read-only inspection supported; repacking unsupported.",
                listOf(ValidationCheckItem("Audio Bank Repacking", false, "Read-only inspection only"))
            )
            "ifp" -> {
                val head = readHeadBytes(uri, 8)
                val sig = if (head.size >= 4) String(head, 0, 4, Charsets.US_ASCII) else ""
                val valid = sig == "ANPK" || sig == "ANP3"
                ModValidationReport(
                    fileName, ext, sizeBytes,
                    if (valid) ValidationTier.PARTIALLY_SUPPORTED else ValidationTier.INVALID_OR_CORRUPTED,
                    if (valid) "IFP ($sig) header-only inspection supported; skeletal playback/repack unsupported." else "Invalid IFP signature '$sig'",
                    listOf(ValidationCheckItem("IFP Header Signature", valid, sig))
                )
            }
            else -> ModValidationReport(
                fileName, ext, sizeBytes, ValidationTier.UNSUPPORTED,
                "Extension .$ext is not handled by native SAYTO mod validators.",
                listOf(ValidationCheckItem("Extension Support", false, ".$ext unsupported"))
            )
        }
    }

    fun buildLiveComparison(
        beforeLabel: String,
        afterLabel: String,
        beforeMetrics: Map<String, String>,
        afterMetrics: Map<String, String>
    ): List<LiveComparisonDelta> {
        val keys = (beforeMetrics.keys + afterMetrics.keys).distinct()
        return keys.map { key ->
            val b = beforeMetrics[key] ?: "—"
            val a = afterMetrics[key] ?: "—"
            LiveComparisonDelta(label = key, beforeValue = b, afterValue = a, changed = b != a)
        }
    }

    fun formatReportsAsJson(reports: List<ModValidationReport>, projectName: String): String {
        val root = JSONObject()
        root.put("projectName", projectName)
        root.put("generatedAtMillis", System.currentTimeMillis())
        root.put("totalFiles", reports.size)
        val arr = JSONArray()
        reports.forEach { r ->
            val obj = JSONObject()
            obj.put("fileName", r.fileName)
            obj.put("extension", r.extension)
            obj.put("sizeBytes", r.sizeBytes)
            obj.put("tier", r.tier.name)
            obj.put("summary", r.summary)
            val checksArr = JSONArray()
            r.checks.forEach { c ->
                checksArr.put(JSONObject().apply {
                    put("title", c.title)
                    put("passed", c.passed)
                    put("detail", c.detail)
                })
            }
            obj.put("checks", checksArr)
            arr.put(obj)
        }
        root.put("reports", arr)
        return root.toString(2)
    }

    fun formatReportsAsMarkdown(reports: List<ModValidationReport>, projectName: String): String {
        val sb = StringBuilder()
        sb.append("# SAYTO GTA Studio Validation Report — $projectName\n\n")
        reports.forEach { r ->
            sb.append("## ${r.fileName} (`${r.tier.name}`)\n")
            sb.append("- Summary: ${r.summary}\n")
            sb.append("- Size: ${r.sizeBytes} bytes\n")
            r.checks.forEach { c ->
                sb.append("  - [${if (c.passed) "PASS" else "WARN"}] ${c.title}: ${c.detail}\n")
            }
            sb.append("\n")
        }
        return sb.toString()
    }

    private fun readHeadBytes(uri: Uri, count: Int): ByteArray = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val buf = ByteArray(count)
            val n = stream.read(buf)
            if (n > 0) buf.copyOf(n) else ByteArray(0)
        } ?: ByteArray(0)
    }.getOrDefault(ByteArray(0))

    private fun readAllBytes(uri: Uri, maxBytes: Int): ByteArray = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val raw = stream.readBytes()
            if (raw.size > maxBytes) raw.copyOf(maxBytes) else raw
        } ?: ByteArray(0)
    }.getOrDefault(ByteArray(0))

    private fun readText(uri: Uri): String = runCatching {
        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
    }.getOrDefault("")
}
