package com.sayto.gtastudio.engine.vehicle

import com.sayto.gtastudio.engine.transfer.GtaConfigParsers
import java.util.Locale
import kotlin.math.abs

enum class HandlingPreset(val label: String) {
    GRIP_TRACK("Track / High Grip"),
    DRIFT_SPEC("Drift Spec"),
    DRAG_SPEED("Drag / High Speed"),
    HEAVY_OFFROAD("Heavy / Offroad")
}

data class HandlingValidationWarning(
    val field: String,
    val message: String,
    val isCritical: Boolean = false
)

data class ParsedVehicleHandling(
    val identifier: String,
    val mass: Float,
    val turnMass: Float,
    val dragMult: Float,
    val centerOfMassX: Float,
    val centerOfMassY: Float,
    val centerOfMassZ: Float,
    val percentSubmerged: Int,
    val tractionMultiplier: Float,
    val tractionLoss: Float,
    val tractionBias: Float,
    val numGears: Int,
    val maxVelocity: Float,
    val engineAcceleration: Float,
    val engineInertia: Float,
    val driveType: String,
    val engineType: String,
    val brakeDeceleration: Float,
    val brakeBias: Float,
    val abs: Int,
    val steeringLock: Float,
    val suspensionForceLevel: Float,
    val suspensionDampingLevel: Float,
    val suspensionHighSpdComDamp: Float,
    val suspensionUpperLimit: Float,
    val suspensionLowerLimit: Float,
    val suspensionBias: Float,
    val suspensionAntiDive: Float,
    val seatOffsetDistance: Float,
    val collisionDamageMultiplier: Float,
    val monetaryValue: Int,
    val modelFlagsHex: String,
    val handlingFlagsHex: String,
    val headlightType: Int,
    val taillightType: Int,
    val animGroup: Int,
    val originalRawLine: String,
    val trailingTokens: List<String> = emptyList()
)

data class HandlingDocument(
    val rawContent: String,
    val entries: List<ParsedVehicleHandling>
)

object HandlingEditorEngine {

    private val whitespaceSplit = Regex("\\s+")

    fun parseHandlingDocument(content: String): HandlingDocument {
        val entries = mutableListOf<ParsedVehicleHandling>()
        content.lineSequence().forEach { line ->
            val parsed = parseLine(line)
            if (parsed != null) entries += parsed
        }
        return HandlingDocument(rawContent = content, entries = entries)
    }

    fun parseLine(line: String): ParsedVehicleHandling? {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return null
        val first = trimmed[0]
        if (first == ';' || first == '#' || first == '%' || first == '$' || first == '!') return null
        val tokens = trimmed.split(whitespaceSplit)
        // Standard GTA SA vehicle handling line has 36 columns (indices 0..35)
        if (tokens.size < 30) return null

        val mass = tokens[1].toFloatOrNull() ?: return null
        val turnMass = tokens[2].toFloatOrNull() ?: return null
        val dragMult = tokens[3].toFloatOrNull() ?: return null

        return ParsedVehicleHandling(
            identifier = tokens[0],
            mass = mass,
            turnMass = turnMass,
            dragMult = dragMult,
            centerOfMassX = tokens.getOrNull(4)?.toFloatOrNull() ?: 0f,
            centerOfMassY = tokens.getOrNull(5)?.toFloatOrNull() ?: 0f,
            centerOfMassZ = tokens.getOrNull(6)?.toFloatOrNull() ?: 0f,
            percentSubmerged = tokens.getOrNull(7)?.toIntOrNull() ?: 75,
            tractionMultiplier = tokens.getOrNull(8)?.toFloatOrNull() ?: 1.0f,
            tractionLoss = tokens.getOrNull(9)?.toFloatOrNull() ?: 0.85f,
            tractionBias = tokens.getOrNull(10)?.toFloatOrNull() ?: 0.5f,
            numGears = tokens.getOrNull(11)?.toIntOrNull() ?: 5,
            maxVelocity = tokens.getOrNull(12)?.toFloatOrNull() ?: 160f,
            engineAcceleration = tokens.getOrNull(13)?.toFloatOrNull() ?: 22f,
            engineInertia = tokens.getOrNull(14)?.toFloatOrNull() ?: 10f,
            driveType = tokens.getOrNull(15)?.uppercase(Locale.US)?.take(1)?.ifBlank { "R" } ?: "R",
            engineType = tokens.getOrNull(16)?.uppercase(Locale.US)?.take(1)?.ifBlank { "P" } ?: "P",
            brakeDeceleration = tokens.getOrNull(17)?.toFloatOrNull() ?: 10f,
            brakeBias = tokens.getOrNull(18)?.toFloatOrNull() ?: 0.5f,
            abs = tokens.getOrNull(19)?.toIntOrNull() ?: 0,
            steeringLock = tokens.getOrNull(20)?.toFloatOrNull() ?: 35f,
            suspensionForceLevel = tokens.getOrNull(21)?.toFloatOrNull() ?: 1.2f,
            suspensionDampingLevel = tokens.getOrNull(22)?.toFloatOrNull() ?: 0.15f,
            suspensionHighSpdComDamp = tokens.getOrNull(23)?.toFloatOrNull() ?: 0f,
            suspensionUpperLimit = tokens.getOrNull(24)?.toFloatOrNull() ?: 0.25f,
            suspensionLowerLimit = tokens.getOrNull(25)?.toFloatOrNull() ?: -0.15f,
            suspensionBias = tokens.getOrNull(26)?.toFloatOrNull() ?: 0.5f,
            suspensionAntiDive = tokens.getOrNull(27)?.toFloatOrNull() ?: 0.3f,
            seatOffsetDistance = tokens.getOrNull(28)?.toFloatOrNull() ?: 0.25f,
            collisionDamageMultiplier = tokens.getOrNull(29)?.toFloatOrNull() ?: 0.5f,
            monetaryValue = tokens.getOrNull(30)?.toIntOrNull() ?: 35000,
            modelFlagsHex = tokens.getOrNull(31) ?: "40000000",
            handlingFlagsHex = tokens.getOrNull(32) ?: "1000000",
            headlightType = tokens.getOrNull(33)?.toIntOrNull() ?: 0,
            taillightType = tokens.getOrNull(34)?.toIntOrNull() ?: 1,
            animGroup = tokens.getOrNull(35)?.toIntOrNull() ?: 1,
            originalRawLine = line,
            trailingTokens = if (tokens.size > 36) tokens.drop(36) else emptyList()
        )
    }

    fun formatLine(entry: ParsedVehicleHandling): String {
        val parts = mutableListOf(
            entry.identifier,
            fmt(entry.mass),
            fmt(entry.turnMass),
            fmt(entry.dragMult),
            fmt(entry.centerOfMassX),
            fmt(entry.centerOfMassY),
            fmt(entry.centerOfMassZ),
            entry.percentSubmerged.toString(),
            fmt(entry.tractionMultiplier),
            fmt(entry.tractionLoss),
            fmt(entry.tractionBias),
            entry.numGears.coerceIn(1, 5).toString(),
            fmt(entry.maxVelocity),
            fmt(entry.engineAcceleration),
            fmt(entry.engineInertia),
            entry.driveType.uppercase(Locale.US).take(1).let { if (it in setOf("F", "R", "4")) it else "R" },
            entry.engineType.uppercase(Locale.US).take(1).let { if (it in setOf("P", "D", "E")) it else "P" },
            fmt(entry.brakeDeceleration),
            fmt(entry.brakeBias),
            if (entry.abs != 0) "1" else "0",
            fmt(entry.steeringLock),
            fmt(entry.suspensionForceLevel),
            fmt(entry.suspensionDampingLevel),
            fmt(entry.suspensionHighSpdComDamp),
            fmt(entry.suspensionUpperLimit),
            fmt(entry.suspensionLowerLimit),
            fmt(entry.suspensionBias),
            fmt(entry.suspensionAntiDive),
            fmt(entry.seatOffsetDistance),
            fmt(entry.collisionDamageMultiplier),
            entry.monetaryValue.coerceAtLeast(0).toString(),
            entry.modelFlagsHex.ifBlank { "40000000" },
            entry.handlingFlagsHex.ifBlank { "1000000" },
            entry.headlightType.coerceIn(0, 3).toString(),
            entry.taillightType.coerceIn(0, 3).toString(),
            entry.animGroup.coerceAtLeast(0).toString()
        )
        parts.addAll(entry.trailingTokens)
        return parts.joinToString("\t")
    }

    fun applyEntryToDocument(documentContent: String, entry: ParsedVehicleHandling): String {
        val formatted = formatLine(entry)
        return GtaConfigParsers.replaceOrAppendHandlingLine(
            originalContent = documentContent,
            targetHandlingId = entry.identifier,
            newLine = formatted
        )
    }

    fun validate(entry: ParsedVehicleHandling): List<HandlingValidationWarning> {
        val warnings = mutableListOf<HandlingValidationWarning>()
        if (entry.mass <= 10f || entry.mass > 60000f) {
            warnings += HandlingValidationWarning("mass", "Mass (${entry.mass}) outside stable range 10..60000 kg.", isCritical = entry.mass <= 0f)
        }
        if (entry.turnMass <= 10f) {
            warnings += HandlingValidationWarning("turnMass", "TurnMass must be > 10 to prevent physics spin instability.", isCritical = true)
        }
        if (entry.maxVelocity <= 5f || entry.maxVelocity > 450f) {
            warnings += HandlingValidationWarning("maxVelocity", "MaxVelocity ${entry.maxVelocity} km/h may cause tunnel/streaming instability above 350.")
        }
        if (entry.tractionMultiplier < 0.2f || entry.tractionMultiplier > 3.5f) {
            warnings += HandlingValidationWarning("tractionMultiplier", "Extreme traction multiplier (${entry.tractionMultiplier}) can flip vehicle or lose grip.")
        }
        if (entry.tractionBias !in 0.1f..0.9f) {
            warnings += HandlingValidationWarning("tractionBias", "Traction bias should stay within 0.10..0.90.")
        }
        if (entry.suspensionUpperLimit <= entry.suspensionLowerLimit) {
            warnings += HandlingValidationWarning(
                "suspensionLimits",
                "Suspension upper limit (${entry.suspensionUpperLimit}) must be greater than lower limit (${entry.suspensionLowerLimit}).",
                isCritical = true
            )
        }
        if (abs(entry.centerOfMassZ) > 2.5f) {
            warnings += HandlingValidationWarning("centerOfMassZ", "Large CoM Z offset (${entry.centerOfMassZ}) can flip vehicle during sharp turns.")
        }
        if (entry.steeringLock < 10f || entry.steeringLock > 65f) {
            warnings += HandlingValidationWarning("steeringLock", "Steering lock outside typical 10°..65° range.")
        }
        return warnings
    }

    fun applyPreset(entry: ParsedVehicleHandling, preset: HandlingPreset): ParsedVehicleHandling {
        return when (preset) {
            HandlingPreset.GRIP_TRACK -> entry.copy(
                tractionMultiplier = 1.35f,
                tractionLoss = 0.95f,
                tractionBias = 0.50f,
                brakeDeceleration = 14.5f,
                suspensionForceLevel = 1.65f,
                suspensionDampingLevel = 0.22f,
                centerOfMassZ = -0.25f,
                driveType = "4"
            )
            HandlingPreset.DRIFT_SPEC -> entry.copy(
                tractionMultiplier = 0.88f,
                tractionLoss = 0.68f,
                tractionBias = 0.42f,
                engineAcceleration = (entry.engineAcceleration * 1.25f).coerceAtMost(65f),
                steeringLock = 52f,
                driveType = "R",
                suspensionForceLevel = 1.45f
            )
            HandlingPreset.DRAG_SPEED -> entry.copy(
                dragMult = 0.65f,
                maxVelocity = 310f,
                engineAcceleration = 48f,
                engineInertia = 5f,
                numGears = 5,
                driveType = "4",
                brakeDeceleration = 15f
            )
            HandlingPreset.HEAVY_OFFROAD -> entry.copy(
                mass = (entry.mass * 1.35f).coerceAtLeast(2200f),
                tractionMultiplier = 1.25f,
                tractionLoss = 0.90f,
                suspensionForceLevel = 1.15f,
                suspensionUpperLimit = 0.42f,
                suspensionLowerLimit = -0.32f,
                driveType = "4",
                collisionDamageMultiplier = 0.25f
            )
        }
    }

    private fun fmt(value: Float): String {
        val safe = if (value.isFinite()) value else 0f
        return String.format(Locale.US, "%.2f", safe)
    }
}
