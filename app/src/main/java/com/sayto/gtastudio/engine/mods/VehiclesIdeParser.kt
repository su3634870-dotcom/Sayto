package com.sayto.gtastudio.engine.mods

import com.sayto.gtastudio.domain.models.HandlingCfgEntry
import com.sayto.gtastudio.domain.models.ImportedModFile
import com.sayto.gtastudio.domain.models.ModResourceType
import com.sayto.gtastudio.domain.models.VehicleIdeEntry
import com.sayto.gtastudio.domain.models.VehicleSlotCandidate

object VehiclesIdeParser {

    fun parseVehiclesIde(content: String): List<VehicleIdeEntry> {
        val entries = mutableListOf<VehicleIdeEntry>()
        var inCarsSection = false
        for (rawLine in content.lineSequence()) {
            val noComment = rawLine.substringBefore('#').trim()
            if (noComment.isEmpty()) continue
            val lower = noComment.lowercase()
            if (lower == "cars") {
                inCarsSection = true
                continue
            }
            if (lower == "end") {
                inCarsSection = false
                continue
            }
            if (!inCarsSection && !noComment.first().isDigit()) continue

            val parts = noComment.split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (parts.size < 6) continue

            val id = parts[0].toIntOrNull() ?: continue
            val modelName = parts[1].lowercase()
            val txdName = parts[2].lowercase()
            val type = parts[3].lowercase()
            val handlingId = parts[4]
            val gameName = parts[5]
            val anims = parts.getOrElse(6) { "null" }
            val vehClass = parts.getOrElse(7) { "normal" }

            entries += VehicleIdeEntry(
                id = id,
                modelName = modelName,
                txdName = txdName,
                vehicleType = type,
                handlingId = handlingId,
                gameName = gameName,
                anims = anims,
                vehicleClass = vehClass,
                rawLine = noComment
            )
        }
        return entries
    }

    fun parseHandlingCfg(content: String): List<HandlingCfgEntry> {
        val entries = mutableListOf<HandlingCfgEntry>()
        for (rawLine in content.lineSequence()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || trimmed.startsWith(";") || trimmed.startsWith("#") || trimmed.startsWith("!")) {
                continue
            }
            if (trimmed.startsWith("%") || trimmed.startsWith("$") || trimmed.startsWith("^")) {
                continue
            }
            val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (tokens.size >= 4) {
                val id = tokens[0]
                if (id.any { it.isLetter() }) {
                    entries += HandlingCfgEntry(
                        identifier = id,
                        mass = tokens[1],
                        drag = tokens[2],
                        rawLine = trimmed
                    )
                }
            }
        }
        return entries
    }

    fun matchVehicleModCandidates(
        modDisplayName: String,
        files: List<ImportedModFile>,
        ideEntries: List<VehicleIdeEntry>,
        handlingEntries: List<HandlingCfgEntry>
    ): List<VehicleSlotCandidate> {
        val dffs = files.filter { it.detectedType == ModResourceType.DFF }
        val txds = files.filter { it.detectedType == ModResourceType.TXD }
        val cols = files.filter { it.detectedType == ModResourceType.COL }

        if (dffs.isEmpty() && txds.isEmpty()) return emptyList()

        val stems = (dffs.map { it.displayName.substringBeforeLast('.').lowercase() } +
            txds.map { it.displayName.substringBeforeLast('.').lowercase() })
            .distinct()

        return stems.map { stem ->
            val dff = dffs.firstOrNull { it.displayName.substringBeforeLast('.').equals(stem, ignoreCase = true) }
            val txd = txds.firstOrNull { it.displayName.substringBeforeLast('.').equals(stem, ignoreCase = true) }
                ?: if (txds.size == 1 && dffs.size == 1) txds.first() else null
            val col = cols.firstOrNull { it.displayName.substringBeforeLast('.').equals(stem, ignoreCase = true) }

            val missing = mutableListOf<String>()
            if (dff == null) missing += "$stem.dff"
            if (txd == null) missing += "$stem.txd"

            // Exact match against vehicles.ide modelName or txdName; never invent GTA slot from brand names!
            val exactMatches = ideEntries.filter {
                it.modelName.equals(stem, ignoreCase = true) ||
                    it.txdName.equals(stem, ignoreCase = true)
            }

            // Token/partial match only against known GTA slots (never from brand aliases) to flag ambiguity
            val partialMatches = if (exactMatches.isEmpty() && stem.length >= 3) {
                ideEntries.filter { entry ->
                    stem.contains(entry.modelName, ignoreCase = true) ||
                        entry.modelName.contains(stem, ignoreCase = true)
                }
            } else {
                emptyList()
            }

            val allMatches = if (exactMatches.isNotEmpty()) exactMatches else partialMatches
            val matchedSingle = if (exactMatches.size == 1) exactMatches.first() else null
            val matchedHandling = matchedSingle?.let { ide ->
                handlingEntries.firstOrNull { it.identifier.equals(ide.handlingId, ignoreCase = true) }
            }

            VehicleSlotCandidate(
                modDisplayName = modDisplayName,
                sourceDffFile = dff,
                sourceTxdFile = txd,
                sourceColFile = col,
                inferredModelName = matchedSingle?.modelName,
                matchedIdeEntry = matchedSingle,
                matchedHandlingEntry = matchedHandling,
                ambiguousMatches = if (allMatches.size > 1 || (exactMatches.isEmpty() && partialMatches.isNotEmpty())) {
                    allMatches
                } else {
                    emptyList()
                },
                missingAssets = missing,
                confirmedTargetSlot = null // Requires explicit user confirmation
            )
        }
    }
}
