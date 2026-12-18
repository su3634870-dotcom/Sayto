package com.sayto.gtastudio.engine.transfer

import com.sayto.gtastudio.domain.models.HandlingCfgEntry
import com.sayto.gtastudio.domain.models.VehicleIdeEntry

enum class VehicleTransferMode {
    COMPLETE_TRANSFER,
    DFF_TXD_ONLY,
    MODEL_TEX_COLLISION,
    ADVANCED_CUSTOM
}

enum class TransferTargetDestination {
    GTA3_IMG_AND_DATA,
    MODLOADER_PACKAGE
}

data class VehicleCustomTransferOptions(
    val includeDff: Boolean = true,
    val includeTxd: Boolean = true,
    val includeCol: Boolean = true,
    val includeVehiclesIde: Boolean = true,
    val includeHandlingCfg: Boolean = true,
    val includeCarcolsDat: Boolean = true,
    val includeCarmodsDat: Boolean = true,
    val destination: TransferTargetDestination = TransferTargetDestination.GTA3_IMG_AND_DATA
)

data class VehicleConfigBundle(
    val vehiclesIdeEntry: VehicleIdeEntry? = null,
    val handlingEntry: HandlingCfgEntry? = null,
    val carcolsLine: String? = null,
    val carmodsLine: String? = null
)

data class VehicleAssetLocation(
    val entryName: String,
    val inGta3Img: Boolean = false,
    val directUriString: String? = null,
    val byteSize: Long = 0L
) {
    val isAvailable: Boolean get() = inGta3Img || !directUriString.isNullOrBlank()
}

data class ScannedVehicleEntry(
    val ideEntry: VehicleIdeEntry,
    val handlingEntry: HandlingCfgEntry?,
    val carcolsLine: String?,
    val carmodsLine: String?,
    val dffLocation: VehicleAssetLocation?,
    val txdLocation: VehicleAssetLocation?,
    val colLocation: VehicleAssetLocation?,
    val warnings: List<String> = emptyList()
) {
    val modelName: String get() = ideEntry.modelName
    val txdName: String get() = ideEntry.txdName
    val modelId: Int get() = ideEntry.id
    val hasDff: Boolean get() = dffLocation?.isAvailable == true
    val hasTxd: Boolean get() = txdLocation?.isAvailable == true
    val hasCol: Boolean get() = colLocation?.isAvailable == true
}

data class GtaInstallationScan(
    val treeUriString: String,
    val label: String,
    val isWritable: Boolean,
    val gta3ImgUriString: String?,
    val gta3ImgEntryCount: Int,
    val vehiclesIdeUriString: String?,
    val handlingCfgUriString: String?,
    val carcolsDatUriString: String?,
    val carmodsDatUriString: String?,
    val vehicles: List<ScannedVehicleEntry>,
    val diagnostics: List<String> = emptyList()
)

data class TransferPlanItem(
    val label: String,
    val targetPath: String,
    val action: String,
    val detail: String,
    val isReady: Boolean
)

data class VehicleTransferPlan(
    val sourceVehicle: ScannedVehicleEntry,
    val targetSlotVehicle: ScannedVehicleEntry?,
    val effectiveTargetModelName: String,
    val effectiveTargetTxdName: String,
    val effectiveTargetId: Int,
    val mode: VehicleTransferMode,
    val options: VehicleCustomTransferOptions,
    val items: List<TransferPlanItem>,
    val warnings: List<String>,
    val blockingErrors: List<String>
) {
    val canExecute: Boolean get() = blockingErrors.isEmpty() && items.any { it.isReady }
}

data class TransferRollbackRecord(
    val transferId: String,
    val timestampMillis: Long,
    val sourceModelName: String,
    val targetModelName: String,
    val targetTreeUriString: String,
    val mode: VehicleTransferMode,
    val destination: TransferTargetDestination,
    val modifiedFilesSummary: List<String>,
    val verificationSummary: String,
    val rollbackManifestPath: String?,
    val canRollback: Boolean,
    val rolledBack: Boolean = false
)
