package com.sayto.gtastudio.engine.mods

import android.content.Context
import android.net.Uri
import com.sayto.gtastudio.domain.models.ConfigFileDiff
import com.sayto.gtastudio.domain.models.DependencySeverity
import com.sayto.gtastudio.domain.models.HandlingCfgEntry
import com.sayto.gtastudio.domain.models.ImportedModFile
import com.sayto.gtastudio.domain.models.ModAnalysisReport
import com.sayto.gtastudio.domain.models.ModCategory
import com.sayto.gtastudio.domain.models.ModDependencyIssue
import com.sayto.gtastudio.domain.models.ModImportBatch
import com.sayto.gtastudio.domain.models.ModLoaderInspection
import com.sayto.gtastudio.domain.models.ModResourceType
import com.sayto.gtastudio.domain.models.VehicleIdeEntry
import com.sayto.gtastudio.domain.models.WorkspaceInfo
import com.sayto.gtastudio.domain.models.WorkspaceStatus
import com.sayto.gtastudio.storage.documentpicker.SafDocumentHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class ModAnalyzer(
    private val context: Context,
    private val safDocumentHelper: SafDocumentHelper
) {

    suspend fun analyzeBatch(
        batch: ModImportBatch,
        workspace: WorkspaceInfo?
    ): ModAnalysisReport = withContext(Dispatchers.IO) {
        val files = batch.files
        val category = inferModCategory(files)
        val issues = mutableListOf<ModDependencyIssue>()

        // 1. Validate DFF -> TXD pairing and texture name references
        val txdFiles = files.filter { it.detectedType == ModResourceType.TXD }
        val availableTextureNames = txdFiles.flatMap { it.containedTextureNames }
            .map { it.lowercase() }
            .toSet()

        val dffFiles = files.filter { it.detectedType == ModResourceType.DFF }
        for (dff in dffFiles) {
            if (!dff.signatureValid) {
                issues += ModDependencyIssue(
                    severity = DependencySeverity.ERROR,
                    fileName = dff.displayName,
                    description = dff.signatureNote
                )
            }
            val dffStem = dff.displayName.substringBeforeLast('.')
            val matchingTxd = txdFiles.firstOrNull {
                it.displayName.substringBeforeLast('.').equals(dffStem, ignoreCase = true)
            }
            if (matchingTxd == null && dff.referencedTextures.isNotEmpty() && txdFiles.isEmpty()) {
                issues += ModDependencyIssue(
                    severity = DependencySeverity.WARNING,
                    fileName = dff.displayName,
                    description = "DFF references ${dff.referencedTextures.size} texture(s) (${dff.referencedTextures.take(4).joinToString()}) but no TXD archive is included."
                )
            } else if (dff.referencedTextures.isNotEmpty() && availableTextureNames.isNotEmpty()) {
                val missingTextures = dff.referencedTextures.filter { it.lowercase() !in availableTextureNames }
                if (missingTextures.isNotEmpty()) {
                    issues += ModDependencyIssue(
                        severity = DependencySeverity.WARNING,
                        fileName = dff.displayName,
                        description = "Textures referenced by DFF not found in included TXD(s): ${missingTextures.take(6).joinToString()}"
                    )
                }
            }
        }

        // Check IFP / unsupported notes honestly
        files.filter { it.detectedType == ModResourceType.IFP }.forEach { ifp ->
            issues += ModDependencyIssue(
                severity = DependencySeverity.WARNING,
                fileName = ifp.displayName,
                description = "IFP animation file detected. Can be copied/installed as-is, but timeline animation editing is not implemented."
            )
        }
        files.filter { it.isUnsupported }.forEach { bad ->
            issues += ModDependencyIssue(
                severity = DependencySeverity.ERROR,
                fileName = bad.displayName,
                description = bad.unsupportedReason ?: "Unsupported resource."
            )
        }

        // 2. Load workspace vehicles.ide & handling.cfg + inspect ModLoader if workspace accessible
        val workspaceIdeEntries = mutableListOf<VehicleIdeEntry>()
        val workspaceHandlingEntries = mutableListOf<HandlingCfgEntry>()
        var modLoaderInfo = ModLoaderInspection(detected = false)

        if (workspace != null && workspace.status == WorkspaceStatus.FOLDER_SELECTED && workspace.treeUriString != null) {
            val treeUri = Uri.parse(workspace.treeUriString)
            modLoaderInfo = inspectModLoader(treeUri, batch.modName)

            val vehiclesIdeNode = safDocumentHelper.findNodeAtRelativePath(treeUri, "data/vehicles.ide")
                ?: safDocumentHelper.findNodeAtRelativePath(treeUri, "vehicles.ide")
            if (vehiclesIdeNode != null) {
                safDocumentHelper.readTextPreviewBounded(vehiclesIdeNode.uri, maxBytes = 1024 * 1024)?.let { (text, _) ->
                    workspaceIdeEntries += VehiclesIdeParser.parseVehiclesIde(text)
                }
            }

            val handlingNode = safDocumentHelper.findNodeAtRelativePath(treeUri, "data/handling.cfg")
                ?: safDocumentHelper.findNodeAtRelativePath(treeUri, "handling.cfg")
            if (handlingNode != null) {
                safDocumentHelper.readTextPreviewBounded(handlingNode.uri, maxBytes = 1024 * 1024)?.let { (text, _) ->
                    workspaceHandlingEntries += VehiclesIdeParser.parseHandlingCfg(text)
                }
            }
        }

        // 3. Config diffs for IDE/IPL/DAT/CFG/INI
        val configDiffs = buildConfigDiffs(files, workspace)

        // 4. Vehicle replacement candidates
        val vehicleCandidates = if (category == ModCategory.VEHICLE || (dffFiles.isNotEmpty() && txdsCount(files) >= 0)) {
            VehiclesIdeParser.matchVehicleModCandidates(
                modDisplayName = batch.modName,
                files = files,
                ideEntries = workspaceIdeEntries,
                handlingEntries = workspaceHandlingEntries
            )
        } else {
            emptyList()
        }

        val supportedCount = files.count { !it.isUnsupported }
        val unsupportedCount = files.count { it.isUnsupported }
        val estimatedBytes = files.filter { !it.isUnsupported }.sumOf { it.sizeBytes }

        val notes = mutableListOf<String>()
        if (batch.rejectedZipEntries.isNotEmpty()) {
            notes += "${batch.rejectedZipEntries.size} unsafe archive entries were blocked."
        }
        if (!modLoaderInfo.detected) {
            notes += "ModLoader directory was not found in active workspace; manual destination mapping is available."
        } else if (modLoaderInfo.duplicateModNames.isNotEmpty()) {
            notes += "Existing ModLoader folder conflict detected: ${modLoaderInfo.duplicateModNames.joinToString()}"
        }
        if (workspaceIdeEntries.isNotEmpty()) {
            notes += "Parsed ${workspaceIdeEntries.size} vehicle definitions from workspace vehicles.ide."
        }

        ModAnalysisReport(
            batch = batch,
            category = category,
            supportedFilesCount = supportedCount,
            unsupportedFilesCount = unsupportedCount,
            estimatedRequiredBytes = estimatedBytes,
            dependencyIssues = issues,
            configDiffs = configDiffs,
            vehicleCandidates = vehicleCandidates,
            workspaceVehiclesIdeEntries = workspaceIdeEntries,
            modLoaderInspection = modLoaderInfo,
            summaryNotes = notes
        )
    }

    fun inspectModLoader(workspaceTreeUri: Uri, candidateModName: String): ModLoaderInspection {
        val baseNode = safDocumentHelper.resolveBaseGameNode(workspaceTreeUri)
            ?: return ModLoaderInspection(detected = false)
        val modLoaderNode = safDocumentHelper.findChildByName(baseNode.uri, "modloader")
            ?.takeIf { it.isDirectory }
            ?: return ModLoaderInspection(
                detected = false,
                configSummary = "No 'modloader' folder found under ${baseNode.name}."
            )

        val children = safDocumentHelper.listChildren(modLoaderNode.uri)
        val existingFolders = children.filter { it.isDirectory }.map { it.name }
        val iniFiles = children.filter { !it.isDirectory && it.name.lowercase().endsWith(".ini") }.map { it.name }
        val duplicates = existingFolders.filter { it.equals(candidateModName, ignoreCase = true) }

        return ModLoaderInspection(
            detected = true,
            modLoaderUriString = modLoaderNode.uri.toString(),
            modLoaderPathLabel = "${baseNode.name}/${modLoaderNode.name}",
            existingModFolders = existingFolders,
            detectedIniFiles = iniFiles,
            duplicateModNames = duplicates,
            configSummary = "ModLoader ready (${existingFolders.size} mod folders, ${iniFiles.size} ini files)."
        )
    }

    private fun buildConfigDiffs(
        files: List<ImportedModFile>,
        workspace: WorkspaceInfo?
    ): List<ConfigFileDiff> {
        val configTypes = setOf(
            ModResourceType.IDE,
            ModResourceType.IPL,
            ModResourceType.DAT,
            ModResourceType.CFG,
            ModResourceType.INI
        )
        val treeUri = workspace?.takeIf { it.status == WorkspaceStatus.FOLDER_SELECTED }?.treeUriString?.let {
            runCatching { Uri.parse(it) }.getOrNull()
        }

        return files.filter { it.detectedType in configTypes }.map { cfg ->
            val newContent = readModFileText(cfg) ?: ""
            val existingNode = treeUri?.let { root ->
                safDocumentHelper.findNodeAtRelativePath(root, cfg.relativePath)
                    ?: safDocumentHelper.findNodeAtRelativePath(root, "data/${cfg.displayName}")
                    ?: safDocumentHelper.findNodeAtRelativePath(root, cfg.displayName)
            }
            val existingContent = existingNode?.let { node ->
                safDocumentHelper.readTextPreviewBounded(node.uri, maxBytes = 256 * 1024)?.first
            }

            if (existingContent == null) {
                val previewLines = newContent.lineSequence().take(12).toList()
                ConfigFileDiff(
                    fileName = cfg.displayName,
                    relativePath = cfg.relativePath,
                    targetExistsInWorkspace = false,
                    addedLines = previewLines,
                    removedLines = emptyList(),
                    previewText = previewLines.joinToString("\n") { "+ $it" }
                )
            } else {
                computeLineDiff(cfg.displayName, cfg.relativePath, existingContent, newContent)
            }
        }
    }

    private fun readModFileText(file: ImportedModFile): String? {
        return try {
            val local = file.localStagedPath?.let { File(it) }
            if (local != null && local.exists()) {
                local.inputStream().bufferedReader(Charsets.UTF_8).use { reader ->
                    val buf = CharArray(128 * 1024)
                    val len = reader.read(buf)
                    if (len > 0) String(buf, 0, len) else ""
                }
            } else {
                safDocumentHelper.readTextPreviewBounded(Uri.parse(file.sourceUriString), maxBytes = 128 * 1024)?.first
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        fun computeLineDiff(
            fileName: String,
            relativePath: String,
            existingText: String,
            incomingText: String
        ): ConfigFileDiff {
            val oldLines = existingText.lineSequence().map { it.trimEnd() }.filter { it.isNotEmpty() }.toList()
            val newLines = incomingText.lineSequence().map { it.trimEnd() }.filter { it.isNotEmpty() }.toList()
            val oldSet = oldLines.toSet()
            val newSet = newLines.toSet()

            val added = newLines.filter { it !in oldSet }.take(20)
            val removed = oldLines.filter { it !in newSet }.take(20)
            val preview = buildString {
                removed.forEach { appendLine("- $it") }
                added.forEach { appendLine("+ $it") }
                if (removed.isEmpty() && added.isEmpty()) {
                    append("No textual changes detected against workspace file.")
                }
            }.trimEnd()

            return ConfigFileDiff(
                fileName = fileName,
                relativePath = relativePath,
                targetExistsInWorkspace = true,
                addedLines = added,
                removedLines = removed,
                previewText = preview
            )
        }

        fun inferModCategory(files: List<ImportedModFile>): ModCategory {
            if (files.isEmpty()) return ModCategory.UNKNOWN
            val types = files.map { it.detectedType }.toSet()
            val hasDff = ModResourceType.DFF in types
            val hasTxd = ModResourceType.TXD in types
            val hasCol = ModResourceType.COL in types
            val hasIfp = ModResourceType.IFP in types
            val hasAudio = ModResourceType.AUDIO in types
            val hasConfig = types.any {
                it in setOf(ModResourceType.IDE, ModResourceType.IPL, ModResourceType.DAT, ModResourceType.CFG, ModResourceType.INI)
            }
            val hasImg = ModResourceType.IMG in types

            val characterHints = files.any { f ->
                val n = f.displayName.lowercase()
                n.contains("ped") || n.contains("cj") || n.contains("skin") ||
                    n.contains("player") || n.contains("torso") || n.contains("head") ||
                    f.referencedTextures.any { it.contains("skin", true) }
            }

            return when {
                (hasDff || hasTxd) && (characterHints || hasIfp) -> ModCategory.CHARACTER
                (hasDff || hasTxd || hasCol) && !hasAudio -> ModCategory.VEHICLE
                hasTxd && !hasDff && !hasAudio -> ModCategory.TEXTURE
                hasAudio && !hasDff && !hasTxd -> ModCategory.AUDIO
                hasImg && files.size == 1 -> ModCategory.ARCHIVE
                hasConfig && !hasDff && !hasTxd && !hasAudio -> ModCategory.CONFIG
                else -> ModCategory.MIXED
            }
        }
    }

    private fun txdsCount(files: List<ImportedModFile>): Int =
        files.count { it.detectedType == ModResourceType.TXD }
}
