package com.sayto.gtastudio.engine.world

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

enum class IplSectionKind(val sectionTag: String) {
    INST("inst"),
    CARS("cars"),
    CULL("cull"),
    ZONE("zone"),
    GRGE("grge"),
    ENEX("enex"),
    PICK("pick"),
    JUMP("jump"),
    TCYC("tcyc"),
    AUZO("auzo"),
    OCCL("occl"),
    OTHER("other");

    companion object {
        fun fromTag(tag: String): IplSectionKind {
            val clean = tag.trim().lowercase()
            return entries.firstOrNull { it.sectionTag == clean } ?: OTHER
        }
    }
}

data class IplInstance(
    val uid: String,
    val modelId: Int,
    val modelName: String,
    val interior: Int,
    val posX: Float,
    val posY: Float,
    val posZ: Float,
    val rotX: Float = 0f,
    val rotY: Float = 0f,
    val rotZ: Float = 0f,
    val rotW: Float = 1f,
    val lodIndex: Int = -1
) {
    val headingDegrees: Float
        get() = IplParser.zHeadingDegreesFromQuaternion(rotZ, rotW)

    fun toIplLine(): String = String.format(
        Locale.US,
        "%d, %s, %d, %.4f, %.4f, %.4f, %.5f, %.5f, %.5f, %.5f, %d",
        modelId, modelName, interior, posX, posY, posZ, rotX, rotY, rotZ, rotW, lodIndex
    )
}

data class IplParkedCar(
    val uid: String,
    val posX: Float,
    val posY: Float,
    val posZ: Float,
    val angleDeg: Float,
    val carId: Int,
    val color1: Int = -1,
    val color2: Int = -1,
    val forceSpawn: Int = 0,
    val alarmPct: Int = 0,
    val lockedPct: Int = 0,
    val minDelay: Int = -1,
    val maxDelay: Int = -1
) {
    fun toIplLine(): String = String.format(
        Locale.US,
        "%.4f, %.4f, %.4f, %.2f, %d, %d, %d, %d, %d, %d, %d, %d",
        posX, posY, posZ, angleDeg, carId, color1, color2, forceSpawn, alarmPct, lockedPct, minDelay, maxDelay
    )
}

data class IplDocument(
    val fileName: String,
    val rawLines: List<String>,
    val instances: List<IplInstance>,
    val parkedCars: List<IplParkedCar>,
    val sectionLineCounts: Map<String, Int>,
    val commentsCount: Int
)

object IplParser {

    fun parse(content: String, fileName: String = "custom.ipl"): IplDocument {
        val rawLines = content.lines()
        val instances = mutableListOf<IplInstance>()
        val parkedCars = mutableListOf<IplParkedCar>()
        val sectionCounts = linkedMapOf<String, Int>()
        var currentSection: String? = null
        var commentsCount = 0
        var instSeq = 0
        var carSeq = 0

        for (rawLine in rawLines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            if (trimmed.startsWith("#") || trimmed.startsWith(";")) {
                commentsCount++
                continue
            }
            if (currentSection == null) {
                val tag = trimmed.lowercase()
                if (!trimmed.contains(',') && tag.all { it.isLetterOrDigit() || it == '_' }) {
                    currentSection = tag
                    sectionCounts.putIfAbsent(tag, 0)
                }
                continue
            }
            if (trimmed.equals("end", ignoreCase = true)) {
                currentSection = null
                continue
            }

            sectionCounts[currentSection] = (sectionCounts[currentSection] ?: 0) + 1
            val parts = trimmed.substringBefore('#').split(',').map { it.trim() }
            when (currentSection) {
                "inst" -> {
                    if (parts.size >= 10) {
                        val id = parts[0].toIntOrNull() ?: continue
                        val name = parts[1].ifBlank { "obj_$id" }
                        val interior = parts[2].toIntOrNull() ?: 0
                        val x = parts[3].toFloatOrNull() ?: 0f
                        val y = parts[4].toFloatOrNull() ?: 0f
                        val z = parts[5].toFloatOrNull() ?: 0f
                        val rx = parts[6].toFloatOrNull() ?: 0f
                        val ry = parts[7].toFloatOrNull() ?: 0f
                        val rz = parts[8].toFloatOrNull() ?: 0f
                        val rw = parts[9].toFloatOrNull() ?: 1f
                        val lod = parts.getOrNull(10)?.toIntOrNull() ?: -1
                        instances += IplInstance(
                            uid = "inst_${instSeq++}",
                            modelId = id,
                            modelName = name,
                            interior = interior,
                            posX = x,
                            posY = y,
                            posZ = z,
                            rotX = rx,
                            rotY = ry,
                            rotZ = rz,
                            rotW = rw,
                            lodIndex = lod
                        )
                    }
                }
                "cars" -> {
                    if (parts.size >= 5) {
                        val x = parts[0].toFloatOrNull() ?: 0f
                        val y = parts[1].toFloatOrNull() ?: 0f
                        val z = parts[2].toFloatOrNull() ?: 0f
                        val angle = parts[3].toFloatOrNull() ?: 0f
                        val carId = parts[4].toIntOrNull() ?: -1
                        parkedCars += IplParkedCar(
                            uid = "car_${carSeq++}",
                            posX = x,
                            posY = y,
                            posZ = z,
                            angleDeg = angle,
                            carId = carId,
                            color1 = parts.getOrNull(5)?.toIntOrNull() ?: -1,
                            color2 = parts.getOrNull(6)?.toIntOrNull() ?: -1,
                            forceSpawn = parts.getOrNull(7)?.toIntOrNull() ?: 0,
                            alarmPct = parts.getOrNull(8)?.toIntOrNull() ?: 0,
                            lockedPct = parts.getOrNull(9)?.toIntOrNull() ?: 0,
                            minDelay = parts.getOrNull(10)?.toIntOrNull() ?: -1,
                            maxDelay = parts.getOrNull(11)?.toIntOrNull() ?: -1
                        )
                    }
                }
            }
        }

        return IplDocument(
            fileName = fileName,
            rawLines = rawLines,
            instances = instances,
            parkedCars = parkedCars,
            sectionLineCounts = sectionCounts,
            commentsCount = commentsCount
        )
    }

    /**
     * Preserves untouched comments, blank lines, and non-inst/cars sections verbatim,
     * while emitting the current instances and parkedCars inside their sections (or appending
     * missing sections cleanly).
     */
    fun serialize(doc: IplDocument): String {
        val out = mutableListOf<String>()
        var currentSection: String? = null
        var wroteInst = false
        var wroteCars = false

        for (line in doc.rawLines) {
            val trimmed = line.trim()
            if (currentSection == null) {
                val lower = trimmed.lowercase()
                if (!trimmed.startsWith("#") && !trimmed.startsWith(";") && !trimmed.contains(',') &&
                    lower.isNotEmpty() && lower.all { it.isLetterOrDigit() || it == '_' }
                ) {
                    currentSection = lower
                    out += line
                    if (currentSection == "inst") {
                        doc.instances.forEach { out += it.toIplLine() }
                        wroteInst = true
                    } else if (currentSection == "cars") {
                        doc.parkedCars.forEach { out += it.toIplLine() }
                        wroteCars = true
                    }
                } else {
                    out += line
                }
            } else {
                if (trimmed.equals("end", ignoreCase = true)) {
                    currentSection = null
                    out += line
                } else if (currentSection == "inst" || currentSection == "cars") {
                    if (trimmed.startsWith("#") || trimmed.startsWith(";") || trimmed.isEmpty()) {
                        out += line
                    }
                    // Skip old data lines since updated list was emitted cleanly.
                } else {
                    out += line
                }
            }
        }

        if (!wroteInst && (doc.instances.isNotEmpty() || doc.rawLines.isEmpty())) {
            if (out.isNotEmpty() && out.last().isNotBlank()) out += ""
            out += "inst"
            doc.instances.forEach { out += it.toIplLine() }
            out += "end"
        }
        if (!wroteCars && doc.parkedCars.isNotEmpty()) {
            if (out.isNotEmpty() && out.last().isNotBlank()) out += ""
            out += "cars"
            doc.parkedCars.forEach { out += it.toIplLine() }
            out += "end"
        }
        return out.joinToString("\n")
    }

    fun quaternionFromZHeadingDegrees(degrees: Float): Pair<Float, Float> {
        val halfRad = (degrees.toDouble() * PI / 180.0) * 0.5
        return sin(halfRad).toFloat() to cos(halfRad).toFloat()
    }

    fun zHeadingDegreesFromQuaternion(rotZ: Float, rotW: Float): Float {
        val rad = 2.0 * atan2(rotZ.toDouble(), rotW.toDouble())
        var deg = (rad * 180.0 / PI).toFloat()
        if (deg < 0f) deg += 360f
        return deg
    }
}

data class IdeObjectDef(
    val id: Int,
    val modelName: String,
    val txdName: String,
    val drawDistance: Float,
    val flags: Int,
    val section: String
)

data class IdePedDef(
    val id: Int,
    val modelName: String,
    val txdName: String,
    val defaultPedType: String,
    val behavior: String,
    val animGroup: String
)

data class IdeWorldDocument(
    val objects: List<IdeObjectDef>,
    val peds: List<IdePedDef>
)

object IdeWorldParser {

    fun parse(content: String): IdeWorldDocument {
        val objects = mutableListOf<IdeObjectDef>()
        val peds = mutableListOf<IdePedDef>()
        var currentSection: String? = null

        for (rawLine in content.lines()) {
            val clean = rawLine.substringBefore('#').trim()
            if (clean.isEmpty()) continue
            if (currentSection == null) {
                if (!clean.contains(',') && clean.all { it.isLetterOrDigit() || it == '_' }) {
                    currentSection = clean.lowercase()
                }
                continue
            }
            if (clean.equals("end", ignoreCase = true)) {
                currentSection = null
                continue
            }
            val parts = clean.split(',').map { it.trim() }
            when (currentSection) {
                "objs", "tobj", "anim" -> {
                    if (parts.size >= 3) {
                        val id = parts[0].toIntOrNull() ?: continue
                        val model = parts[1]
                        val txd = parts[2]
                        val drawDist = parts.getOrNull(4)?.toFloatOrNull()
                            ?: parts.getOrNull(3)?.toFloatOrNull() ?: 300f
                        val flags = parts.lastOrNull()?.toIntOrNull() ?: 0
                        objects += IdeObjectDef(
                            id = id,
                            modelName = model,
                            txdName = txd,
                            drawDistance = drawDist,
                            flags = flags,
                            section = currentSection.uppercase()
                        )
                    }
                }
                "peds" -> {
                    if (parts.size >= 6) {
                        val id = parts[0].toIntOrNull() ?: continue
                        peds += IdePedDef(
                            id = id,
                            modelName = parts[1],
                            txdName = parts[2],
                            defaultPedType = parts[3],
                            behavior = parts[4],
                            animGroup = parts[5]
                        )
                    }
                }
            }
        }
        return IdeWorldDocument(objects = objects, peds = peds)
    }
}

data class ColArchiveSummary(
    val fileName: String,
    val versionTags: List<String>,
    val modelNames: List<String>,
    val entryCount: Int,
    val totalSpheres: Int,
    val totalBoxes: Int,
    val totalFaces: Int,
    val isValid: Boolean,
    val notes: String
)

object ColInspector {

    fun inspectBytes(bytes: ByteArray, fileName: String = "world.col"): ColArchiveSummary {
        if (bytes.size < 32) {
            return ColArchiveSummary(fileName, emptyList(), emptyList(), 0, 0, 0, 0, false, "File smaller than 32B minimum COL header")
        }
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var offset = 0
        val tags = mutableListOf<String>()
        val names = mutableListOf<String>()
        var spheres = 0
        var boxes = 0
        var faces = 0

        while (offset + 32 <= bytes.size) {
            val magic = String(bytes, offset, 4, Charsets.US_ASCII)
            if (magic != "COLL" && magic != "COL2" && magic != "COL3" && magic != "COL4") {
                break
            }
            val blockSize = bb.getInt(offset + 4)
            if (blockSize <= 0 || offset + 8 + blockSize > bytes.size) {
                tags += "$magic (truncated)"
                break
            }
            tags += magic
            val nameBytes = bytes.copyOfRange(offset + 8, offset + 30)
            val modelName = String(nameBytes, Charsets.US_ASCII).substringBefore('\u0000').trim()
            if (modelName.isNotEmpty()) names += modelName

            // Bounding volume starts at offset + 32 (COL1: 40B; COL2/3/4: 40B bounds + header counts)
            val headerDataPos = offset + 32 + 40
            if (magic == "COLL" && offset + 8 + blockSize >= headerDataPos + 12) {
                val numSpheres = bb.getInt(headerDataPos).coerceIn(0, 10000)
                spheres += numSpheres
                val afterSpheres = headerDataPos + 4 + numSpheres * 20
                if (afterSpheres + 4 <= offset + 8 + blockSize) {
                    val numUnknown = bb.getInt(afterSpheres).coerceIn(0, 10000)
                    val afterUnknown = afterSpheres + 4 + numUnknown * 20
                    if (afterUnknown + 4 <= offset + 8 + blockSize) {
                        val numBoxes = bb.getInt(afterUnknown).coerceIn(0, 10000)
                        boxes += numBoxes
                        val afterBoxes = afterUnknown + 4 + numBoxes * 28
                        if (afterBoxes + 4 <= offset + 8 + blockSize) {
                            val numVerts = bb.getInt(afterBoxes).coerceIn(0, 50000)
                            val afterVerts = afterBoxes + 4 + numVerts * 12
                            if (afterVerts + 4 <= offset + 8 + blockSize) {
                                val numFaces = bb.getInt(afterVerts).coerceIn(0, 100000)
                                faces += numFaces
                            }
                        }
                    }
                }
            } else if ((magic == "COL2" || magic == "COL3" || magic == "COL4") && offset + 8 + blockSize >= headerDataPos + 16) {
                spheres += bb.getShort(headerDataPos).toInt() and 0xFFFF
                boxes += bb.getShort(headerDataPos + 2).toInt() and 0xFFFF
                faces += bb.getShort(headerDataPos + 4).toInt() and 0xFFFF
            }
            offset += 8 + blockSize
        }

        val valid = tags.isNotEmpty()
        return ColArchiveSummary(
            fileName = fileName,
            versionTags = tags.distinct(),
            modelNames = names,
            entryCount = tags.size,
            totalSpheres = spheres,
            totalBoxes = boxes,
            totalFaces = faces,
            isValid = valid,
            notes = if (valid) {
                "Read-only .COL archive inspection (${tags.size} collision models: $spheres spheres, $boxes boxes, $faces faces)."
            } else {
                "Unsupported or non-COL binary header."
            }
        )
    }
}

data class DatWorldConfig(
    val fileName: String,
    val iplPaths: List<String>,
    val idePaths: List<String>,
    val colPaths: List<String>,
    val imgPaths: List<String>
)

object DatConfigReader {

    fun parse(content: String, fileName: String = "gta.dat"): DatWorldConfig {
        val ipls = mutableListOf<String>()
        val ides = mutableListOf<String>()
        val cols = mutableListOf<String>()
        val imgs = mutableListOf<String>()

        for (rawLine in content.lines()) {
            val clean = rawLine.substringBefore('#').trim()
            if (clean.isEmpty()) continue
            val parts = clean.split(Regex("\\s+"), limit = 2)
            if (parts.size < 2) continue
            val directive = parts[0].uppercase()
            val path = parts[1].trim()
            when (directive) {
                "IPL" -> ipls += path
                "IDE" -> ides += path
                "COLFILE" -> cols += path.substringAfter(' ').trim()
                "IMG" -> imgs += path
            }
        }
        return DatWorldConfig(
            fileName = fileName,
            iplPaths = ipls.distinct(),
            idePaths = ides.distinct(),
            colPaths = cols.distinct(),
            imgPaths = imgs.distinct()
        )
    }
}
