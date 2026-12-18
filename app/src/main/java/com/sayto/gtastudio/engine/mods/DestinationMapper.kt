package com.sayto.gtastudio.engine.mods

import android.net.Uri
import com.sayto.gtastudio.domain.models.ConflictResolution
import com.sayto.gtastudio.domain.models.ImportedModFile
import com.sayto.gtastudio.domain.models.ModAnalysisReport
import com.sayto.gtastudio.domain.models.ModConflictItem
import com.sayto.gtastudio.domain.models.ModInstallMethod
import com.sayto.gtastudio.domain.models.ModInstallPreviewItem
import com.sayto.gtastudio.domain.models.ModPreviewAction
import com.sayto.gtastudio.domain.models.ModResourceType
import com.sayto.gtastudio.domain.models.ModTargetRoute
import com.sayto.gtastudio.domain.models.VehicleSlotCandidate
import com.sayto.gtastudio.domain.models.WorkspaceInfo
import com.sayto.gtastudio.domain.models.WorkspaceStatus
import com.sayto.gtastudio.storage.documentpicker.SafDocumentHelper

class DestinationMapper(
    private val safDocumentHelper: SafDocumentHelper
) {

    fun buildPreviewPlan(
        report: ModAnalysisReport,
        method: ModInstallMethod,
        workspace: WorkspaceInfo?,
        manualDestinationUri: Uri?,
        manualDestinationName: String?,
        fileInclusionOverrides: Map<String, Boolean> = emptyMap(),
        fileRouteOverrides: Map<String, ModTargetRoute> = emptyMap(),
        conflictResolutions: Map<String, ConflictResolution> = emptyMap(),
        confirmedVehicleSlots: List<VehicleSlotCandidate> = report.vehicleCandidates
    ): Pair<List<ModInstallPreviewItem>, List<ModConflictItem>> {
        val batch = report.batch
        val cleanModFolderName = sanitizeFolderName(batch.modName)
        val workspaceTreeUri = workspace
            ?.takeIf { it.status == WorkspaceStatus.FOLDER_SELECTED && it.treeUriString != null }
            ?.treeUriString
            ?.let { runCatching { Uri.parse(it) }.getOrNull() }

        val previewItems = mutableListOf<ModInstallPreviewItem>()
        val conflicts = mutableListOf<ModConflictItem>()

        for (file in batch.files) {
            val included = fileInclusionOverrides[file.id] ?: file.included
            val resolvedFileName = resolveTargetFileName(file, confirmedVehicleSlots)

            if (file.isUnsupported) {
                previewItems += ModInstallPreviewItem(
                    file = file,
                    destinationRoute = file.suggestedRoute,
                    destinationDisplayPath = "—",
                    destinationRelativeDir = "",
                    destinationFileName = resolvedFileName,
                    action = ModPreviewAction.UNSUPPORTED,
                    hasConflict = false,
                    conflictResolution = ConflictResolution.SKIP,
                    included = false
                )
                continue
            }

            if (!included) {
                previewItems += ModInstallPreviewItem(
                    file = file,
                    destinationRoute = fileRouteOverrides[file.id] ?: file.suggestedRoute,
                    destinationDisplayPath = "Excluded by user",
                    destinationRelativeDir = "",
                    destinationFileName = resolvedFileName,
                    action = ModPreviewAction.SKIPPED,
                    hasConflict = false,
                    conflictResolution = ConflictResolution.SKIP,
                    included = false
                )
                continue
            }

            val route = when (method) {
                ModInstallMethod.MODLOADER_AUTO -> ModTargetRoute.MODLOADER_FOLDER
                ModInstallMethod.MANUAL_DESTINATION -> {
                    val override = fileRouteOverrides[file.id]
                    when {
                        override != null -> override
                        manualDestinationUri != null -> ModTargetRoute.CUSTOM_SAF_DIR
                        else -> file.suggestedRoute
                    }
                }
            }

            val parentRelFromBatch = file.relativePath.substringBeforeLast('/', "")
            val (relDirSegments, displayPath, existingCheck) = when (route) {
                ModTargetRoute.MODLOADER_FOLDER -> {
                    val subSegments = buildList {
                        add("modloader")
                        add(cleanModFolderName)
                        if (parentRelFromBatch.isNotEmpty() && !parentRelFromBatch.equals("modloader", ignoreCase = true)) {
                            parentRelFromBatch.split('/')
                                .filter { it.isNotBlank() && !it.equals("modloader", ignoreCase = true) }
                                .forEach { add(it) }
                        }
                    }
                    val relDir = subSegments.joinToString("/")
                    val fullRel = "$relDir/$resolvedFileName"
                    val existing = workspaceTreeUri?.let { safDocumentHelper.findNodeAtRelativePath(it, fullRel) }
                    Triple(subSegments, fullRel, existing?.let { it.uri.toString() to it.sizeBytes })
                }

                ModTargetRoute.GTA3_IMG_ARCHIVE -> {
                    val fullRel = "models/gta3.img/$resolvedFileName"
                    val gta3Node = workspaceTreeUri?.let {
                        safDocumentHelper.findNodeAtRelativePath(it, "models/gta3.img")
                            ?: safDocumentHelper.findNodeAtRelativePath(it, "texdb/gta3.img")
                            ?: safDocumentHelper.findNodeAtRelativePath(it, "gta3.img")
                    }
                    Triple(listOf("models", "gta3.img"), fullRel, gta3Node?.let { "models/gta3.img (archive)" to it.sizeBytes })
                }

                ModTargetRoute.MODELS_DIR -> {
                    val fullRel = "models/$resolvedFileName"
                    val existing = workspaceTreeUri?.let { safDocumentHelper.findNodeAtRelativePath(it, fullRel) }
                    Triple(listOf("models"), fullRel, existing?.let { it.uri.toString() to it.sizeBytes })
                }

                ModTargetRoute.DATA_DIR -> {
                    val fullRel = "data/$resolvedFileName"
                    val existing = workspaceTreeUri?.let { safDocumentHelper.findNodeAtRelativePath(it, fullRel) }
                    Triple(listOf("data"), fullRel, existing?.let { it.uri.toString() to it.sizeBytes })
                }

                ModTargetRoute.TEXDB_DIR -> {
                    val fullRel = "texdb/$resolvedFileName"
                    val existing = workspaceTreeUri?.let { safDocumentHelper.findNodeAtRelativePath(it, fullRel) }
                    Triple(listOf("texdb"), fullRel, existing?.let { it.uri.toString() to it.sizeBytes })
                }

                ModTargetRoute.AUDIO_DIR -> {
                    val fullRel = "audio/$resolvedFileName"
                    val existing = workspaceTreeUri?.let { safDocumentHelper.findNodeAtRelativePath(it, fullRel) }
                    Triple(listOf("audio"), fullRel, existing?.let { it.uri.toString() to it.sizeBytes })
                }

                ModTargetRoute.CUSTOM_SAF_DIR -> {
                    val baseLabel = manualDestinationName ?: workspace?.folderName ?: "Destination"
                    val subSegments = parentRelFromBatch.split('/').filter { it.isNotBlank() }
                    val relDir = subSegments.joinToString("/")
                    val fullDisplay = if (relDir.isEmpty()) "$baseLabel/$resolvedFileName" else "$baseLabel/$relDir/$resolvedFileName"
                    val existing = if (manualDestinationUri != null) {
                        val relPath = if (relDir.isEmpty()) resolvedFileName else "$relDir/$resolvedFileName"
                        safDocumentHelper.findNodeAtRelativePath(manualDestinationUri, relPath)
                    } else if (workspaceTreeUri != null) {
                        val relPath = if (relDir.isEmpty()) resolvedFileName else "$relDir/$resolvedFileName"
                        safDocumentHelper.findNodeAtRelativePath(workspaceTreeUri, relPath)
                    } else null
                    Triple(subSegments, fullDisplay, existing?.let { it.uri.toString() to it.sizeBytes })
                }
            }

            val hasConflict = existingCheck != null
            val resolution = if (hasConflict) {
                conflictResolutions[file.id] ?: ConflictResolution.UNDECIDED
            } else {
                ConflictResolution.OVERWRITE // Non-conflicting new file
            }

            if (hasConflict) {
                conflicts += ModConflictItem(
                    fileId = file.id,
                    fileName = resolvedFileName,
                    relativeDestinationPath = displayPath,
                    existingTargetPath = existingCheck.first,
                    existingSizeBytes = existingCheck.second,
                    resolution = resolution
                )
            }

            val action = when {
                !hasConflict -> ModPreviewAction.NEW_FILE
                resolution == ConflictResolution.OVERWRITE -> ModPreviewAction.REPLACE_EXISTING
                resolution == ConflictResolution.SKIP -> ModPreviewAction.SKIPPED
                else -> ModPreviewAction.CONFLICT_REQUIRES_CONFIRMATION
            }

            previewItems += ModInstallPreviewItem(
                file = file,
                destinationRoute = route,
                destinationDisplayPath = displayPath,
                destinationRelativeDir = relDirSegments.joinToString("/"),
                destinationFileName = resolvedFileName,
                action = action,
                hasConflict = hasConflict,
                conflictResolution = resolution,
                included = resolution != ConflictResolution.SKIP
            )
        }

        return previewItems to conflicts
    }

    private fun resolveTargetFileName(
        file: ImportedModFile,
        confirmedVehicleSlots: List<VehicleSlotCandidate>
    ): String {
        val candidate = confirmedVehicleSlots.firstOrNull { c ->
            c.sourceDffFile?.id == file.id || c.sourceTxdFile?.id == file.id || c.sourceColFile?.id == file.id
        } ?: return file.displayName

        val confirmedSlot = candidate.confirmedTargetSlot ?: return file.displayName
        return when (file.detectedType) {
            ModResourceType.DFF -> "${confirmedSlot.modelName}.dff"
            ModResourceType.TXD -> "${confirmedSlot.txdName}.txd"
            ModResourceType.COL -> "${confirmedSlot.modelName}.col"
            else -> file.displayName
        }
    }

    companion object {
        fun sanitizeFolderName(name: String): String {
            val cleaned = name.trim()
                .replace('/', '_')
                .replace('\\', '_')
                .replace("..", "_")
            return cleaned.ifBlank { "SaytoMod" }
        }
    }
}
