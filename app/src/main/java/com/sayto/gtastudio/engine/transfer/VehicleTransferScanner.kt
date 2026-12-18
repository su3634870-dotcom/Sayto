package com.sayto.gtastudio.engine.transfer

import android.content.Context
import android.net.Uri
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.img.ImgEntry
import com.sayto.gtastudio.engine.img.RealImgArchiveReader
import com.sayto.gtastudio.engine.mods.VehiclesIdeParser
import com.sayto.gtastudio.storage.documentpicker.SafDocumentHelper
import com.sayto.gtastudio.storage.documentpicker.SafNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

class VehicleTransferScanner(
    private val context: Context,
    private val safHelper: SafDocumentHelper,
    private val imgReader: RealImgArchiveReader
) {

    suspend fun scanInstallation(treeUri: Uri, labelHint: String? = null): OperationState<GtaInstallationScan> =
        withContext(Dispatchers.IO) {
            val root = safHelper.getTreeRootNode(treeUri)
                ?: return@withContext OperationState.PermissionRequired(
                    "Unable to access selected GTA folder via SAF."
                )

            val diagnostics = mutableListOf<String>()
            val writable = safHelper.probeWriteAccessSafely(treeUri)
            if (!writable) {
                diagnostics += "Selected folder is read-only or SAF write permission missing."
            }

            val vehiclesIdeNode = findFirstPath(
                treeUri,
                listOf("data/vehicles.ide", "vehicles.ide")
            )
            val handlingCfgNode = findFirstPath(
                treeUri,
                listOf("data/handling.cfg", "handling.cfg")
            )
            val carcolsDatNode = findFirstPath(
                treeUri,
                listOf("data/carcols.dat", "carcols.dat")
            )
            val carmodsDatNode = findFirstPath(
                treeUri,
                listOf("data/carmods.dat", "carmods.dat")
            )
            val gta3ImgNode = findFirstPath(
                treeUri,
                listOf("models/gta3.img", "texdb/gta3.img", "gta3.img")
            )

            coroutineContext.ensureActive()

            val vehiclesIdeList = vehiclesIdeNode?.let { readTextSafely(it.uri) }
                ?.let { VehiclesIdeParser.parseVehiclesIde(it) }
                ?: run {
                    diagnostics += "vehicles.ide not found; vehicle ID/slot definitions may be incomplete."
                    emptyList()
                }

            val handlingMap = handlingCfgNode?.let { readTextSafely(it.uri) }
                ?.let { VehiclesIdeParser.parseHandlingCfg(it) }
                ?.associateBy { it.identifier.lowercase() }
                ?: emptyMap()

            val carcolsMap = carcolsDatNode?.let { readTextSafely(it.uri) }
                ?.let { GtaConfigParsers.parseCarSectionMap(it) }
                ?: emptyMap()

            val carmodsMap = carmodsDatNode?.let { readTextSafely(it.uri) }
                ?.let { GtaConfigParsers.parseCarSectionMap(it) }
                ?: emptyMap()

            val imgEntryMap = mutableMapOf<String, ImgEntry>()
            if (gta3ImgNode != null) {
                when (val archiveRes = imgReader.inspectArchive(gta3ImgNode.uri, displayName = gta3ImgNode.name)) {
                    is OperationState.Success -> {
                        for (entry in archiveRes.data.entries) {
                            imgEntryMap[entry.name.lowercase()] = entry
                        }
                    }
                    is OperationState.Error -> {
                        diagnostics += "gta3.img inspect error: ${archiveRes.message}"
                    }
                    is OperationState.Unsupported -> {
                        diagnostics += "gta3.img format notice: ${archiveRes.formatOrReason}"
                    }
                    else -> Unit
                }
            } else {
                diagnostics += "gta3.img not detected under models/, texdb/, or root."
            }

            coroutineContext.ensureActive()

            // Also scan loose modloader/models/data/texdb files for .dff/.txd/.col
            val looseFileMap = mutableMapOf<String, SafNode>()
            for (relFolder in listOf("modloader", "models", "texdb", "data")) {
                val dirNode = safHelper.findNodeAtRelativePath(treeUri, relFolder) ?: continue
                val found = safHelper.searchTreeBounded(
                    startUri = dirNode.uri,
                    startFolderName = dirNode.name,
                    query = "",
                    includeSubdirectories = true,
                    maxVisitedDirs = 80,
                    maxResults = 400
                )
                for ((node, _, _) in found) {
                    if (!node.isDirectory) {
                        val lower = node.name.lowercase()
                        if (lower.endsWith(".dff") || lower.endsWith(".txd") || lower.endsWith(".col")) {
                            looseFileMap.putIfAbsent(lower, node)
                        }
                    }
                }
            }

            val scannedVehicles = vehiclesIdeList.map { ide ->
                val dffFile = "${ide.modelName}.dff".lowercase()
                val txdFile = "${ide.txdName}.txd".lowercase()
                val colFile = "${ide.modelName}.col".lowercase()

                val dffLoc = resolveAssetLocation(dffFile, imgEntryMap, looseFileMap)
                val txdLoc = resolveAssetLocation(txdFile, imgEntryMap, looseFileMap)
                val colLoc = resolveAssetLocation(colFile, imgEntryMap, looseFileMap)

                val handling = handlingMap[ide.handlingId.lowercase()]
                val carcols = carcolsMap[ide.modelName.lowercase()]
                val carmods = carmodsMap[ide.modelName.lowercase()]

                val warns = mutableListOf<String>()
                if (dffLoc == null) warns += "Missing $dffFile"
                if (txdLoc == null) warns += "Missing $txdFile"

                ScannedVehicleEntry(
                    ideEntry = ide,
                    handlingEntry = handling,
                    carcolsLine = carcols,
                    carmodsLine = carmods,
                    dffLocation = dffLoc,
                    txdLocation = txdLoc,
                    colLocation = colLoc,
                    warnings = warns
                )
            }

            OperationState.Success(
                GtaInstallationScan(
                    treeUriString = treeUri.toString(),
                    label = labelHint ?: root.name,
                    isWritable = writable,
                    gta3ImgUriString = gta3ImgNode?.uri?.toString(),
                    gta3ImgEntryCount = imgEntryMap.size,
                    vehiclesIdeUriString = vehiclesIdeNode?.uri?.toString(),
                    handlingCfgUriString = handlingCfgNode?.uri?.toString(),
                    carcolsDatUriString = carcolsDatNode?.uri?.toString(),
                    carmodsDatUriString = carmodsDatNode?.uri?.toString(),
                    vehicles = scannedVehicles,
                    diagnostics = diagnostics
                )
            )
        }

    fun buildTransferPlan(
        sourceScan: GtaInstallationScan,
        targetScan: GtaInstallationScan,
        sourceVehicle: ScannedVehicleEntry,
        targetSlotVehicle: ScannedVehicleEntry?,
        mode: VehicleTransferMode,
        customOptions: VehicleCustomTransferOptions
    ): VehicleTransferPlan {
        val effectiveOptions = when (mode) {
            VehicleTransferMode.COMPLETE_TRANSFER -> VehicleCustomTransferOptions(
                includeDff = true,
                includeTxd = true,
                includeCol = sourceVehicle.hasCol,
                includeVehiclesIde = true,
                includeHandlingCfg = sourceVehicle.handlingEntry != null,
                includeCarcolsDat = sourceVehicle.carcolsLine != null,
                includeCarmodsDat = sourceVehicle.carmodsLine != null,
                destination = customOptions.destination
            )
            VehicleTransferMode.DFF_TXD_ONLY -> VehicleCustomTransferOptions(
                includeDff = true,
                includeTxd = true,
                includeCol = false,
                includeVehiclesIde = false,
                includeHandlingCfg = false,
                includeCarcolsDat = false,
                includeCarmodsDat = false,
                destination = customOptions.destination
            )
            VehicleTransferMode.MODEL_TEX_COLLISION -> VehicleCustomTransferOptions(
                includeDff = true,
                includeTxd = true,
                includeCol = true,
                includeVehiclesIde = false,
                includeHandlingCfg = false,
                includeCarcolsDat = false,
                includeCarmodsDat = false,
                destination = customOptions.destination
            )
            VehicleTransferMode.ADVANCED_CUSTOM -> customOptions
        }

        val targetModel = (targetSlotVehicle?.modelName ?: sourceVehicle.modelName).lowercase()
        val targetTxd = (targetSlotVehicle?.txdName ?: sourceVehicle.txdName).lowercase()
        val targetId = targetSlotVehicle?.modelId ?: sourceVehicle.modelId

        val items = mutableListOf<TransferPlanItem>()
        val warnings = mutableListOf<String>()
        val blocking = mutableListOf<String>()

        if (sourceScan.treeUriString == targetScan.treeUriString && targetSlotVehicle == null) {
            warnings += "Source and target point to the same GTA installation."
        }
        if (!targetScan.isWritable) {
            blocking += "Target GTA folder does not have write permission."
        }
        if (effectiveOptions.destination == TransferTargetDestination.GTA3_IMG_AND_DATA &&
            (effectiveOptions.includeDff || effectiveOptions.includeTxd || effectiveOptions.includeCol) &&
            targetScan.gta3ImgUriString.isNullOrBlank()
        ) {
            blocking += "Target gta3.img not found. Select ModLoader destination or choose a target containing models/gta3.img."
        }

        val imgPrefix = if (effectiveOptions.destination == TransferTargetDestination.GTA3_IMG_AND_DATA) {
            "models/gta3.img -> "
        } else {
            "modloader/transfer_${targetModel}/"
        }

        if (effectiveOptions.includeDff) {
            val dffReady = sourceVehicle.hasDff
            if (!dffReady) blocking += "Missing source ${sourceVehicle.modelName}.dff"
            items += TransferPlanItem(
                label = "${targetModel}.dff",
                targetPath = "${imgPrefix}${targetModel}.dff",
                action = if (targetSlotVehicle?.hasDff == true) "REPLACE" else "ADD",
                detail = if (dffReady) {
                    "From ${sourceVehicle.dffLocation?.entryName} (${sourceVehicle.dffLocation?.byteSize ?: 0} B)"
                } else {
                    "Missing in source installation"
                },
                isReady = dffReady
            )
        }

        if (effectiveOptions.includeTxd) {
            val txdReady = sourceVehicle.hasTxd
            if (!txdReady) blocking += "Missing source ${sourceVehicle.txdName}.txd"
            items += TransferPlanItem(
                label = "${targetTxd}.txd",
                targetPath = "${imgPrefix}${targetTxd}.txd",
                action = if (targetSlotVehicle?.hasTxd == true) "REPLACE" else "ADD",
                detail = if (txdReady) {
                    "From ${sourceVehicle.txdLocation?.entryName} (${sourceVehicle.txdLocation?.byteSize ?: 0} B)"
                } else {
                    "Missing in source installation"
                },
                isReady = txdReady
            )
        }

        if (effectiveOptions.includeCol) {
            val colReady = sourceVehicle.hasCol
            if (!colReady) {
                if (mode == VehicleTransferMode.MODEL_TEX_COLLISION) {
                    warnings += "Source ${sourceVehicle.modelName}.col not found; transfer will skip collision file."
                }
            } else {
                items += TransferPlanItem(
                    label = "${targetModel}.col",
                    targetPath = "${imgPrefix}${targetModel}.col",
                    action = if (targetSlotVehicle?.hasCol == true) "REPLACE" else "ADD",
                    detail = "From ${sourceVehicle.colLocation?.entryName} (${sourceVehicle.colLocation?.byteSize ?: 0} B)",
                    isReady = true
                )
            }
        }

        if (effectiveOptions.includeVehiclesIde) {
            val hasTargetIde = !targetScan.vehiclesIdeUriString.isNullOrBlank() ||
                effectiveOptions.destination == TransferTargetDestination.MODLOADER_PACKAGE
            if (!hasTargetIde) warnings += "Target data/vehicles.ide missing; vehicles.ide update skipped."
            items += TransferPlanItem(
                label = "vehicles.ide",
                targetPath = if (effectiveOptions.destination == TransferTargetDestination.MODLOADER_PACKAGE) {
                    "modloader/transfer_${targetModel}/vehicles.ide"
                } else {
                    "data/vehicles.ide"
                },
                action = "UPDATE SLOT #$targetId",
                detail = "Model=$targetModel, TXD=$targetTxd",
                isReady = hasTargetIde
            )
        }

        if (effectiveOptions.includeHandlingCfg) {
            val hasSourceHandling = sourceVehicle.handlingEntry != null
            val hasTargetHandling = !targetScan.handlingCfgUriString.isNullOrBlank() ||
                effectiveOptions.destination == TransferTargetDestination.MODLOADER_PACKAGE
            if (!hasSourceHandling) warnings += "Source handling entry missing."
            items += TransferPlanItem(
                label = "handling.cfg",
                targetPath = if (effectiveOptions.destination == TransferTargetDestination.MODLOADER_PACKAGE) {
                    "modloader/transfer_${targetModel}/handling.cfg"
                } else {
                    "data/handling.cfg"
                },
                action = "UPDATE",
                detail = sourceVehicle.handlingEntry?.rawLine?.take(48) ?: "Not found in source",
                isReady = hasSourceHandling && hasTargetHandling
            )
        }

        if (effectiveOptions.includeCarcolsDat && sourceVehicle.carcolsLine != null) {
            val hasTargetCarcols = !targetScan.carcolsDatUriString.isNullOrBlank() ||
                effectiveOptions.destination == TransferTargetDestination.MODLOADER_PACKAGE
            items += TransferPlanItem(
                label = "carcols.dat",
                targetPath = if (effectiveOptions.destination == TransferTargetDestination.MODLOADER_PACKAGE) {
                    "modloader/transfer_${targetModel}/carcols.dat"
                } else {
                    "data/carcols.dat"
                },
                action = "UPDATE",
                detail = GtaConfigParsers.retargetModelCsvLine(sourceVehicle.carcolsLine, targetModel),
                isReady = hasTargetCarcols
            )
        }

        if (effectiveOptions.includeCarmodsDat && sourceVehicle.carmodsLine != null) {
            val hasTargetCarmods = !targetScan.carmodsDatUriString.isNullOrBlank() ||
                effectiveOptions.destination == TransferTargetDestination.MODLOADER_PACKAGE
            items += TransferPlanItem(
                label = "carmods.dat",
                targetPath = if (effectiveOptions.destination == TransferTargetDestination.MODLOADER_PACKAGE) {
                    "modloader/transfer_${targetModel}/carmods.dat"
                } else {
                    "data/carmods.dat"
                },
                action = "UPDATE",
                detail = GtaConfigParsers.retargetModelCsvLine(sourceVehicle.carmodsLine, targetModel),
                isReady = hasTargetCarmods
            )
        }

        return VehicleTransferPlan(
            sourceVehicle = sourceVehicle,
            targetSlotVehicle = targetSlotVehicle,
            effectiveTargetModelName = targetModel,
            effectiveTargetTxdName = targetTxd,
            effectiveTargetId = targetId,
            mode = mode,
            options = effectiveOptions,
            items = items,
            warnings = warnings,
            blockingErrors = blocking
        )
    }

    private fun resolveAssetLocation(
        lowerFileName: String,
        imgEntries: Map<String, ImgEntry>,
        looseFiles: Map<String, SafNode>
    ): VehicleAssetLocation? {
        val loose = looseFiles[lowerFileName]
        val img = imgEntries[lowerFileName]
        return when {
            loose != null -> VehicleAssetLocation(
                entryName = loose.name,
                inGta3Img = false,
                directUriString = loose.uri.toString(),
                byteSize = loose.sizeBytes
            )
            img != null && img.isBoundsValid -> VehicleAssetLocation(
                entryName = img.name,
                inGta3Img = true,
                directUriString = null,
                byteSize = img.byteSize
            )
            else -> null
        }
    }

    private fun findFirstPath(treeUri: Uri, candidates: List<String>): SafNode? {
        for (path in candidates) {
            safHelper.findNodeAtRelativePath(treeUri, path)?.let { return it }
        }
        return null
    }

    private fun readTextSafely(uri: Uri): String? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                String(bytes, Charsets.UTF_8)
            }
        } catch (_: Exception) {
            null
        }
    }
}
