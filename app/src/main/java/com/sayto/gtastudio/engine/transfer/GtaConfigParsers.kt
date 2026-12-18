package com.sayto.gtastudio.engine.transfer

import com.sayto.gtastudio.domain.models.HandlingCfgEntry
import com.sayto.gtastudio.domain.models.VehicleIdeEntry

object GtaConfigParsers {

    fun parseCarSectionMap(content: String): Map<String, String> {
        // Parses `carcols.dat` `car` / `car4` lines and `carmods.dat` `link`/`mods` lines keyed by lowercased vehicle model name
        val map = LinkedHashMap<String, String>()
        var currentSection = ""
        for (rawLine in content.lineSequence()) {
            val clean = rawLine.substringBefore('#').trim()
            if (clean.isEmpty()) continue
            val lower = clean.lowercase()
            if (lower in setOf("col", "car", "car4", "mods", "link", "wheel")) {
                currentSection = lower
                continue
            }
            if (lower == "end") {
                currentSection = ""
                continue
            }
            if (currentSection in setOf("car", "car4", "mods", "") && clean.contains(',')) {
                val modelToken = clean.substringBefore(',').trim().lowercase()
                if (modelToken.isNotEmpty() && modelToken.first().isLetter()) {
                    map[modelToken] = clean
                }
            }
        }
        return map
    }

    fun replaceOrInsertVehicleIdeLine(
        originalContent: String,
        targetId: Int,
        targetModelName: String,
        newLine: String
    ): String {
        val lines = originalContent.lines().toMutableList()
        var replaced = false
        var carsEndIndex = -1
        var inCars = false

        for (i in lines.indices) {
            val noComment = lines[i].substringBefore('#').trim()
            val lower = noComment.lowercase()
            if (lower == "cars") {
                inCars = true
                continue
            }
            if (lower == "end") {
                if (inCars && carsEndIndex < 0) carsEndIndex = i
                inCars = false
                continue
            }
            if (noComment.isEmpty()) continue
            val parts = noComment.split(',').map { it.trim() }
            val lineId = parts.getOrNull(0)?.toIntOrNull()
            val lineModel = parts.getOrNull(1)?.lowercase()
            if (lineId == targetId || (lineModel != null && lineModel == targetModelName.lowercase())) {
                lines[i] = newLine
                replaced = true
                break
            }
        }

        if (!replaced) {
            if (carsEndIndex >= 0) {
                lines.add(carsEndIndex, newLine)
            } else {
                if (lines.none { it.trim().equals("cars", ignoreCase = true) }) {
                    lines += "cars"
                    lines += newLine
                    lines += "end"
                } else {
                    lines += newLine
                }
            }
        }
        return lines.joinToString("\n")
    }

    fun replaceOrAppendHandlingLine(
        originalContent: String,
        targetHandlingId: String,
        newLine: String
    ): String {
        val lines = originalContent.lines().toMutableList()
        var replaced = false
        for (i in lines.indices) {
            val trimmed = lines[i].trim()
            if (trimmed.isEmpty() || trimmed.startsWith(";") || trimmed.startsWith("#") ||
                trimmed.startsWith("!") || trimmed.startsWith("%") || trimmed.startsWith("$") || trimmed.startsWith("^")
            ) {
                continue
            }
            val firstToken = trimmed.split(Regex("\\s+")).firstOrNull() ?: continue
            if (firstToken.equals(targetHandlingId, ignoreCase = true)) {
                lines[i] = newLine
                replaced = true
                break
            }
        }
        if (!replaced) {
            lines += newLine
        }
        return lines.joinToString("\n")
    }

    fun replaceOrInsertModelCsvLine(
        originalContent: String,
        targetModelName: String,
        newLine: String,
        preferredSection: String
    ): String {
        val lines = originalContent.lines().toMutableList()
        var replaced = false
        var sectionEndIdx = -1
        var inPreferred = false

        for (i in lines.indices) {
            val noComment = lines[i].substringBefore('#').trim()
            val lower = noComment.lowercase()
            if (lower == preferredSection.lowercase()) {
                inPreferred = true
                continue
            }
            if (lower == "end") {
                if (inPreferred && sectionEndIdx < 0) sectionEndIdx = i
                inPreferred = false
                continue
            }
            if (noComment.contains(',')) {
                val modelToken = noComment.substringBefore(',').trim()
                if (modelToken.equals(targetModelName, ignoreCase = true)) {
                    lines[i] = newLine
                    replaced = true
                    break
                }
            }
        }

        if (!replaced) {
            if (sectionEndIdx >= 0) {
                lines.add(sectionEndIdx, newLine)
            } else {
                lines += newLine
            }
        }
        return lines.joinToString("\n")
    }

    fun retargetVehiclesIdeLine(
        sourceEntry: VehicleIdeEntry,
        targetId: Int,
        targetModelName: String,
        targetTxdName: String,
        targetHandlingId: String
    ): String {
        val rawParts = sourceEntry.rawLine.split(',').map { it.trim() }.toMutableList()
        while (rawParts.size < 8) rawParts += ""
        rawParts[0] = targetId.toString()
        rawParts[1] = targetModelName
        rawParts[2] = targetTxdName
        rawParts[4] = targetHandlingId
        return rawParts.joinToString(", ")
    }

    fun retargetHandlingLine(
        sourceHandling: HandlingCfgEntry,
        targetHandlingId: String
    ): String {
        val tokens = sourceHandling.rawLine.trim().split(Regex("\\s+")).toMutableList()
        if (tokens.isNotEmpty()) {
            tokens[0] = targetHandlingId
        }
        return tokens.joinToString("\t")
    }

    fun retargetModelCsvLine(sourceLine: String, targetModelName: String): String {
        val commaIdx = sourceLine.indexOf(',')
        return if (commaIdx >= 0) {
            "$targetModelName${sourceLine.substring(commaIdx)}"
        } else {
            sourceLine
        }
    }
}
