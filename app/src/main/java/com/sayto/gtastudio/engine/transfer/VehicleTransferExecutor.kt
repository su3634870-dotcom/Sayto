package com.sayto.gtastudio.engine.transfer

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.img.PendingImgEdit
import com.sayto.gtastudio.engine.img.RealImgArchiveReader
import com.sayto.gtastudio.engine.img.RealImgArchiveWriter
import com.sayto.gtastudio.storage.documentpicker.SafDocumentHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.util.UUID
import kotlin.coroutines.coroutineContext

class VehicleTransferExecutor(
    private val context: Context,
    private val safHelper: SafDocumentHelper,
    private val imgReader: RealImgArchiveReader,
    private val imgWriter: RealImgArchiveWriter
) {

    private val rollbackBaseDir: File
        get() = File(context.filesDir, "transfer_rollbacks").apply { mkdirs() }

    suspend fun executeTransfer(
        sourceScan: GtaInstallationScan,
        targetScan: GtaInstallationScan,
        plan: VehicleTransferPlan,
        onProgress: (String) -> Unit = {}
    ): OperationState<TransferRollbackRecord> = withContext(Dispatchers.IO) {
        if (!plan.canExecute) {
            return@withContext OperationState.Error(
                plan.blockingErrors.firstOrNull() ?: "Transfer plan has unresolved blocking errors."
            )
        }

        val transferId = UUID.randomUUID().toString()
        val targetRootUri = Uri.parse(targetScan.treeUriString)
        val rollbackDir = File(rollbackBaseDir, transferId).apply { mkdirs() }
        val backupEntryFiles = mutableMapOf<String, String>()
        val backupConfigs = mutableMapOf<String, String?>() // targetUriString -> originalText (null if newly created)
        val createdUris = mutableListOf<String>()
        val modifiedSummary = mutableListOf<String>()

        try {
            val sourceAssets = mutableMapOf<String, ByteArray>()
            if (plan.options.includeDff && plan.sourceVehicle.dffLocation != null) {
                onProgress("Reading ${plan.effectiveTargetModelName}.dff from source")
                val bytes = readAssetBytes(sourceScan, plan.sourceVehicle.dffLocation)
                    ?: return@withContext OperationState.Error("Failed reading source DFF bytes.")
                sourceAssets["${plan.effectiveTargetModelName}.dff"] = bytes
            }
            if (plan.options.includeTxd && plan.sourceVehicle.txdLocation != null) {
                onProgress("Reading ${plan.effectiveTargetTxdName}.txd from source")
                val bytes = readAssetBytes(sourceScan, plan.sourceVehicle.txdLocation)
                    ?: return@withContext OperationState.Error("Failed reading source TXD bytes.")
                sourceAssets["${plan.effectiveTargetTxdName}.txd"] = bytes
            }
            if (plan.options.includeCol && plan.sourceVehicle.colLocation != null) {
                onProgress("Reading ${plan.effectiveTargetModelName}.col from source")
                val bytes = readAssetBytes(sourceScan, plan.sourceVehicle.colLocation)
                if (bytes != null) {
                    sourceAssets["${plan.effectiveTargetModelName}.col"] = bytes
                }
            }

            coroutineContext.ensureActive()

            if (plan.options.destination == TransferTargetDestination.GTA3_IMG_AND_DATA) {
                // 1. Update gta3.img VER2 transactionally + back up replaced entries
                val targetImgUriStr = targetScan.gta3ImgUriString
                if (sourceAssets.isNotEmpty() && !targetImgUriStr.isNullOrBlank()) {
                    onProgress("Backing up target gta3.img entries & rebuilding VER2")
                    val targetImgUri = Uri.parse(targetImgUriStr)
                    val targetInspect = imgReader.inspectArchive(targetImgUri, displayName = "gta3.img")
                    if (targetInspect !is OperationState.Success) {
                        return@withContext OperationState.Error("Cannot inspect target gta3.img.")
                    }
                    val archive = targetInspect.data
                    val edits = mutableListOf<PendingImgEdit>()

                    for ((entryName, payload) in sourceAssets) {
                        val existingEntry = archive.entries.firstOrNull { it.name.equals(entryName, ignoreCase = true) }
                        if (existingEntry != null && existingEntry.isBoundsValid) {
                            val baos = ByteArrayOutputStream()
                            val extRes = imgReader.extractEntryToStream(targetImgUri, existingEntry, baos)
                            if (extRes is OperationState.Success) {
                                val bakFile = File(rollbackDir, entryName)
                                bakFile.writeBytes(baos.toByteArray())
                                backupEntryFiles[entryName] = bakFile.absolutePath
                            }
                        } else {
                            // Entry did not exist previously -> mark rollback remove
                            backupEntryFiles[entryName] = "__ABSENT__"
                        }
                        edits += PendingImgEdit.ReplaceOrAdd(
                            entryName = entryName.take(23),
                            replacementUriString = null,
                            inlineBytes = payload,
                            knownByteSize = payload.size.toLong()
                        )
                    }

                    val stagedImg = File.createTempFile("sayto_transfer_img_", ".img", context.cacheDir)
                    try {
                        val rebuildRes = imgWriter.rebuildArchiveToUri(
                            sourceImgUri = targetImgUri,
                            sourceArchive = archive,
                            edits = edits,
                            destinationUri = Uri.fromFile(stagedImg)
                        )
                        if (rebuildRes !is OperationState.Success) {
                            return@withContext OperationState.Error(
                                (rebuildRes as? OperationState.Error)?.message ?: "Target gta3.img rebuild failed."
                            )
                        }
                        val outStream = context.contentResolver.openOutputStream(targetImgUri, "wt")
                            ?: context.contentResolver.openOutputStream(targetImgUri, "w")
                            ?: return@withContext OperationState.Error("Target gta3.img is not writable.")
                        FileInputStream(stagedImg).use { src ->
                            outStream.use { dst ->
                                src.copyTo(dst)
                                dst.flush()
                            }
                        }
                        val postVerify = imgReader.inspectArchive(targetImgUri, displayName = "gta3.img")
                        if (postVerify !is OperationState.Success || postVerify.data.invalidEntryCount > 0) {
                            return@withContext OperationState.Error("Post-transfer gta3.img verification failed.")
                        }
                        modifiedSummary += "gta3.img (${sourceAssets.keys.joinToString()})"
                    } finally {
                        runCatching { stagedImg.delete() }
                    }
                }

                // 2. Surgically update target config files preserving everything else
                if (plan.options.includeVehiclesIde && !targetScan.vehiclesIdeUriString.isNullOrBlank()) {
                    onProgress("Updating vehicles.ide slot #${plan.effectiveTargetId}")
                    val uriStr = targetScan.vehiclesIdeUriString
                    val original = readText(Uri.parse(uriStr)) ?: ""
                    backupConfigs[uriStr] = original
                    val targetHandlingId = plan.targetSlotVehicle?.ideEntry?.handlingId
                        ?: plan.sourceVehicle.ideEntry.handlingId
                    val newLine = GtaConfigParsers.retargetVehiclesIdeLine(
                        sourceEntry = plan.sourceVehicle.ideEntry,
                        targetId = plan.effectiveTargetId,
                        targetModelName = plan.effectiveTargetModelName,
                        targetTxdName = plan.effectiveTargetTxdName,
                        targetHandlingId = targetHandlingId
                    )
                    val updated = GtaConfigParsers.replaceOrInsertVehicleIdeLine(
                        original,
                        plan.effectiveTargetId,
                        plan.effectiveTargetModelName,
                        newLine
                    )
                    writeTextVerified(Uri.parse(uriStr), updated)
                    modifiedSummary += "data/vehicles.ide"
                }

                if (plan.options.includeHandlingCfg &&
                    plan.sourceVehicle.handlingEntry != null &&
                    !targetScan.handlingCfgUriString.isNullOrBlank()
                ) {
                    onProgress("Updating handling.cfg")
                    val uriStr = targetScan.handlingCfgUriString
                    val original = readText(Uri.parse(uriStr)) ?: ""
                    backupConfigs[uriStr] = original
                    val targetHandlingId = plan.targetSlotVehicle?.ideEntry?.handlingId
                        ?: plan.sourceVehicle.handlingEntry.identifier
                    val newLine = GtaConfigParsers.retargetHandlingLine(
                        plan.sourceVehicle.handlingEntry,
                        targetHandlingId
                    )
                    val updated = GtaConfigParsers.replaceOrAppendHandlingLine(
                        original,
                        targetHandlingId,
                        newLine
                    )
                    writeTextVerified(Uri.parse(uriStr), updated)
                    modifiedSummary += "data/handling.cfg"
                }

                if (plan.options.includeCarcolsDat &&
                    plan.sourceVehicle.carcolsLine != null &&
                    !targetScan.carcolsDatUriString.isNullOrBlank()
                ) {
                    onProgress("Updating carcols.dat")
                    val uriStr = targetScan.carcolsDatUriString
                    val original = readText(Uri.parse(uriStr)) ?: ""
                    backupConfigs[uriStr] = original
                    val newLine = GtaConfigParsers.retargetModelCsvLine(
                        plan.sourceVehicle.carcolsLine,
                        plan.effectiveTargetModelName
                    )
                    val updated = GtaConfigParsers.replaceOrInsertModelCsvLine(
                        original,
                        plan.effectiveTargetModelName,
                        newLine,
                        preferredSection = "car"
                    )
                    writeTextVerified(Uri.parse(uriStr), updated)
                    modifiedSummary += "data/carcols.dat"
                }

                if (plan.options.includeCarmodsDat &&
                    plan.sourceVehicle.carmodsLine != null &&
                    !targetScan.carmodsDatUriString.isNullOrBlank()
                ) {
                    onProgress("Updating carmods.dat")
                    val uriStr = targetScan.carmodsDatUriString
                    val original = readText(Uri.parse(uriStr)) ?: ""
                    backupConfigs[uriStr] = original
                    val newLine = GtaConfigParsers.retargetModelCsvLine(
                        plan.sourceVehicle.carmodsLine,
                        plan.effectiveTargetModelName
                    )
                    val updated = GtaConfigParsers.replaceOrInsertModelCsvLine(
                        original,
                        plan.effectiveTargetModelName,
                        newLine,
                        preferredSection = "mods"
                    )
                    writeTextVerified(Uri.parse(uriStr), updated)
                    modifiedSummary += "data/carmods.dat"
                }
            } else {
                // ModLoader subfolder package
                onProgress("Writing ModLoader vehicle package")
                val baseNode = safHelper.resolveBaseGameNode(targetRootUri) ?: safHelper.getTreeRootNode(targetRootUri)
                    ?: return@withContext OperationState.Error("Cannot access target folder.")
                val folderNode = safHelper.resolveOrCreateDirectoryPath(
                    baseNode.uri,
                    listOf("modloader", "transfer_${plan.effectiveTargetModelName}")
                ).getOrElse { return@withContext OperationState.Error(it.message ?: "Cannot create modloader folder.") }

                for ((fileName, bytes) in sourceAssets) {
                    val fileNode = safHelper.createOrOpenTargetFile(
                        parentDirUri = folderNode.uri,
                        fileName = fileName,
                        overwriteExisting = true
                    ).getOrElse { return@withContext OperationState.Error(it.message ?: "Cannot create $fileName") }
                    context.contentResolver.openOutputStream(fileNode.uri, "wt")?.use {
                        it.write(bytes)
                        it.flush()
                    }
                    createdUris += fileNode.uri.toString()
                    modifiedSummary += "modloader/transfer_${plan.effectiveTargetModelName}/$fileName"
                }

                if (plan.options.includeVehiclesIde) {
                    val ideLine = GtaConfigParsers.retargetVehiclesIdeLine(
                        plan.sourceVehicle.ideEntry,
                        plan.effectiveTargetId,
                        plan.effectiveTargetModelName,
                        plan.effectiveTargetTxdName,
                        plan.targetSlotVehicle?.ideEntry?.handlingId ?: plan.sourceVehicle.ideEntry.handlingId
                    )
                    writeNewModLoaderConfig(folderNode.uri, "vehicles.ide", "cars\n$ideLine\nend\n", createdUris, modifiedSummary)
                }
                if (plan.options.includeHandlingCfg && plan.sourceVehicle.handlingEntry != null) {
                    val hLine = GtaConfigParsers.retargetHandlingLine(
                        plan.sourceVehicle.handlingEntry,
                        plan.targetSlotVehicle?.ideEntry?.handlingId ?: plan.sourceVehicle.handlingEntry.identifier
                    )
                    writeNewModLoaderConfig(folderNode.uri, "handling.cfg", "$hLine\n", createdUris, modifiedSummary)
                }
                if (plan.options.includeCarcolsDat && plan.sourceVehicle.carcolsLine != null) {
                    val cLine = GtaConfigParsers.retargetModelCsvLine(plan.sourceVehicle.carcolsLine, plan.effectiveTargetModelName)
                    writeNewModLoaderConfig(folderNode.uri, "carcols.dat", "car\n$cLine\nend\n", createdUris, modifiedSummary)
                }
                if (plan.options.includeCarmodsDat && plan.sourceVehicle.carmodsLine != null) {
                    val mLine = GtaConfigParsers.retargetModelCsvLine(plan.sourceVehicle.carmodsLine, plan.effectiveTargetModelName)
                    writeNewModLoaderConfig(folderNode.uri, "carmods.dat", "mods\n$mLine\nend\n", createdUris, modifiedSummary)
                }
            }

            // Persist rollback manifest JSON
            val manifestFile = File(rollbackDir, "manifest.json")
            val json = JSONObject().apply {
                put("transferId", transferId)
                put("targetImgUri", targetScan.gta3ImgUriString ?: "")
                val entriesJson = JSONObject()
                backupEntryFiles.forEach { (k, v) -> entriesJson.put(k, v) }
                put("imgEntries", entriesJson)
                val cfgJson = JSONObject()
                backupConfigs.forEach { (k, v) -> cfgJson.put(k, v ?: JSONObject.NULL) }
                put("configs", cfgJson)
                put("createdUris", JSONArray(createdUris))
            }
            manifestFile.writeText(json.toString(2))

            OperationState.Success(
                TransferRollbackRecord(
                    transferId = transferId,
                    timestampMillis = System.currentTimeMillis(),
                    sourceModelName = plan.sourceVehicle.modelName,
                    targetModelName = plan.effectiveTargetModelName,
                    targetTreeUriString = targetScan.treeUriString,
                    mode = plan.mode,
                    destination = plan.options.destination,
                    modifiedFilesSummary = modifiedSummary,
                    verificationSummary = "Verified ${modifiedSummary.size} target update(s)",
                    rollbackManifestPath = manifestFile.absolutePath,
                    canRollback = backupEntryFiles.isNotEmpty() || backupConfigs.isNotEmpty() || createdUris.isNotEmpty(),
                    rolledBack = false
                )
            )
        } catch (e: Exception) {
            OperationState.Error(e.message ?: "Vehicle transfer execution failed.", e)
        }
    }

    suspend fun rollbackTransfer(record: TransferRollbackRecord): OperationState<TransferRollbackRecord> =
        withContext(Dispatchers.IO) {
            val manifestPath = record.rollbackManifestPath
                ?: return@withContext OperationState.Error("No rollback manifest available.")
            val manifestFile = File(manifestPath)
            if (!manifestFile.exists()) {
                return@withContext OperationState.Error("Rollback manifest file missing.")
            }

            try {
                val root = JSONObject(manifestFile.readText())
                val targetImgUriStr = root.optString("targetImgUri", "")
                val entriesJson = root.optJSONObject("imgEntries") ?: JSONObject()
                if (targetImgUriStr.isNotBlank() && entriesJson.length() > 0) {
                    val targetImgUri = Uri.parse(targetImgUriStr)
                    val inspectRes = imgReader.inspectArchive(targetImgUri, displayName = "gta3.img")
                    if (inspectRes is OperationState.Success) {
                        val edits = mutableListOf<PendingImgEdit>()
                        val keys = entriesJson.keys()
                        while (keys.hasNext()) {
                            val entryName = keys.next()
                            val bakPath = entriesJson.optString(entryName, "")
                            if (bakPath == "__ABSENT__") {
                                edits += PendingImgEdit.Remove(entryName)
                            } else if (bakPath.isNotBlank()) {
                                val bakFile = File(bakPath)
                                if (bakFile.exists()) {
                                    val bytes = bakFile.readBytes()
                                    edits += PendingImgEdit.ReplaceOrAdd(
                                        entryName = entryName.take(23),
                                        replacementUriString = null,
                                        inlineBytes = bytes,
                                        knownByteSize = bytes.size.toLong()
                                    )
                                }
                            }
                        }
                        if (edits.isNotEmpty()) {
                            val staged = File.createTempFile("sayto_rb_", ".img", context.cacheDir)
                            try {
                                val rebuild = imgWriter.rebuildArchiveToUri(
                                    sourceImgUri = targetImgUri,
                                    sourceArchive = inspectRes.data,
                                    edits = edits,
                                    destinationUri = Uri.fromFile(staged)
                                )
                                if (rebuild is OperationState.Success) {
                                    context.contentResolver.openOutputStream(targetImgUri, "wt")?.use { out ->
                                        FileInputStream(staged).use { src -> src.copyTo(out) }
                                        out.flush()
                                    }
                                }
                            } finally {
                                runCatching { staged.delete() }
                            }
                        }
                    }
                }

                val cfgJson = root.optJSONObject("configs") ?: JSONObject()
                val cfgKeys = cfgJson.keys()
                while (cfgKeys.hasNext()) {
                    val uriStr = cfgKeys.next()
                    val oldText = if (cfgJson.isNull(uriStr)) null else cfgJson.optString(uriStr)
                    if (oldText != null) {
                        writeTextVerified(Uri.parse(uriStr), oldText)
                    }
                }

                val createdArr = root.optJSONArray("createdUris") ?: JSONArray()
                for (i in 0 until createdArr.length()) {
                    val uriStr = createdArr.optString(i)
                    if (uriStr.isNotBlank()) {
                        runCatching { DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(uriStr)) }
                    }
                }

                OperationState.Success(
                    record.copy(
                        rolledBack = true,
                        canRollback = false,
                        verificationSummary = "Rolled back target entries & configs"
                    )
                )
            } catch (e: Exception) {
                OperationState.Error(e.message ?: "Rollback failed.", e)
            }
        }

    private suspend fun readAssetBytes(scan: GtaInstallationScan, location: VehicleAssetLocation): ByteArray? {
        if (!location.directUriString.isNullOrBlank()) {
            return context.contentResolver.openInputStream(Uri.parse(location.directUriString))?.use { it.readBytes() }
        }
        val imgUriStr = scan.gta3ImgUriString ?: return null
        val imgUri = Uri.parse(imgUriStr)
        val inspect = imgReader.inspectArchive(imgUri, displayName = "gta3.img")
        val entry = (inspect as? OperationState.Success)?.data?.entries?.firstOrNull {
            it.name.equals(location.entryName, ignoreCase = true)
        } ?: return null
        val baos = ByteArrayOutputStream()
        val res = imgReader.extractEntryToStream(imgUri, entry, baos)
        return if (res is OperationState.Success) baos.toByteArray() else null
    }

    private fun readText(uri: Uri): String? =
        context.contentResolver.openInputStream(uri)?.use { String(it.readBytes(), Charsets.UTF_8) }

    private fun writeTextVerified(uri: Uri, content: String) {
        val bytes = content.toByteArray(Charsets.UTF_8)
        val out = context.contentResolver.openOutputStream(uri, "wt")
            ?: context.contentResolver.openOutputStream(uri, "w")
            ?: throw IllegalStateException("Cannot write SAF config file: $uri")
        out.use {
            it.write(bytes)
            it.flush()
        }
        val check = readText(uri)
        if (check != content) {
            throw IllegalStateException("Post-write config verification mismatch for $uri")
        }
    }

    private fun writeNewModLoaderConfig(
        folderUri: Uri,
        fileName: String,
        content: String,
        createdUris: MutableList<String>,
        summary: MutableList<String>
    ) {
        val node = safHelper.createOrOpenTargetFile(folderUri, fileName, "text/plain", overwriteExisting = true)
            .getOrElse { return }
        writeTextVerified(node.uri, content)
        createdUris += node.uri.toString()
        summary += "modloader/$fileName"
    }
}
