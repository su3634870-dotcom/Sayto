package com.sayto.gtastudio.features.transfer

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sayto.gtastudio.core.components.EmptyStatePanel
import com.sayto.gtastudio.core.components.KeyValueRow
import com.sayto.gtastudio.core.components.NoticeBanner
import com.sayto.gtastudio.core.components.SectionHeader
import com.sayto.gtastudio.core.components.StatusPill
import com.sayto.gtastudio.core.components.StudioModuleTopBar
import com.sayto.gtastudio.core.components.WorkstationPanel
import com.sayto.gtastudio.core.localization.LocalAppStrings
import com.sayto.gtastudio.core.theme.SaytoColors
import com.sayto.gtastudio.domain.models.AppLanguage
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.transfer.TransferTargetDestination
import com.sayto.gtastudio.engine.transfer.VehicleTransferMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VehicleTransferScreen(
    viewModel: VehicleTransferViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)
    val strings = LocalAppStrings.current
    val isArabic = strings.language == AppLanguage.ARABIC
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val sourcePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) viewModel.selectSourceFolder(uri, "Source GTA")
    }

    val targetPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) viewModel.selectTargetFolder(uri, "Target GTA")
    }

    Scaffold(
        modifier = modifier.testTag("vehicle_transfer_screen"),
        containerColor = SaytoColors.DeepCharcoal,
        topBar = {
            StudioModuleTopBar(
                title = if (isArabic) "استوديو نقل المركبات" else "Vehicle Transfer Studio",
                subtitle = if (isArabic) "نقل وتحليل المركبات بين نسختي GTA SA" else "Compare & transfer vehicles between Source and Target GTA SA",
                onNavigateBack = onNavigateBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (uiState.isScanningSource || uiState.isScanningTarget || uiState.isExecuting) {
                item {
                    Column {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        if (uiState.progressMessage.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = uiState.progressMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = SaytoColors.CyanBlue
                            )
                        }
                    }
                }
            }

            uiState.scanError?.let { err ->
                item {
                    NoticeBanner(
                        icon = Icons.Default.WarningAmber,
                        message = err,
                        accentColor = SaytoColors.ErrorCrimson,
                        containerColor = SaytoColors.ErrorContainer
                    )
                }
            }

            // Source & Target Installation Selection
            item {
                WorkstationPanel {
                    SectionHeader(
                        title = if (isArabic) "تحديد نسختي GTA المصدر والهدف" else "Source & Target GTA Installations",
                        icon = Icons.AutoMirrored.Filled.CompareArrows
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { sourcePicker.launch(null) },
                            modifier = Modifier.testTag("transfer_pick_source_button")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isArabic) "اختيار GTA المصدر" else "Pick Source GTA")
                        }
                        Button(
                            onClick = { targetPicker.launch(null) },
                            modifier = Modifier.testTag("transfer_pick_target_button")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isArabic) "اختيار GTA الهدف" else "Pick Target GTA")
                        }
                        OutlinedButton(
                            onClick = viewModel::useActiveWorkspaceAsTarget,
                            modifier = Modifier.testTag("transfer_use_workspace_target_button")
                        ) {
                            Text(if (isArabic) "استخدام المجلد النشط كهدف" else "Use Active Workspace as Target")
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    uiState.sourceScan?.let { src ->
                        KeyValueRow(
                            if (isArabic) "المصدر" else "Source",
                            "${src.label} • ${src.vehicles.size} IDE • ${src.gta3ImgEntryCount} IMG",
                            monospaceValue = true
                        )
                    }
                    uiState.targetScan?.let { dst ->
                        KeyValueRow(
                            if (isArabic) "الهدف" else "Target",
                            "${dst.label} • ${dst.vehicles.size} IDE • ${dst.gta3ImgEntryCount} IMG",
                            monospaceValue = true
                        )
                    }
                }
            }

            // Searchable Vehicle Browser
            if (uiState.sourceScan != null) {
                item {
                    WorkstationPanel {
                        SectionHeader(
                            title = if (isArabic) "متصفح مركبات المصدر" else "Source Vehicle Browser",
                            icon = Icons.Default.DirectionsCar
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = uiState.searchQuery,
                            onValueChange = viewModel::updateSearchQuery,
                            label = { Text(if (isArabic) "بحث بالاسم أو ID" else "Search by model name, ID, or handling") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("transfer_search_input")
                        )
                    }
                }

                if (uiState.filteredSourceVehicles.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Default.DirectionsCar,
                            title = if (isArabic) "لا توجد مركبات مطابقة" else "No Matching Vehicles",
                            description = if (isArabic) "تحقق من ملف vehicles.ide أو عدّل البحث" else "Verify vehicles.ide exists in source or adjust filter."
                        )
                    }
                } else {
                    items(uiState.filteredSourceVehicles.take(30), key = { "${it.modelId}_${it.modelName}" }) { veh ->
                        val isSelected = uiState.selectedSourceVehicle?.modelName == veh.modelName &&
                            uiState.selectedSourceVehicle?.modelId == veh.modelId
                        Surface(
                            onClick = { viewModel.selectSourceVehicle(veh) },
                            shape = MaterialTheme.shapes.medium,
                            color = if (isSelected) SaytoColors.ElectricBlueMuted else SaytoColors.DarkNavyElevated,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) SaytoColors.ElectricBlueBright else SaytoColors.SubtleBlueGreyBorder
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "#${veh.modelId} • ${veh.modelName} (${veh.txdName})",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    StatusPill(
                                        label = buildString {
                                            append(if (veh.hasDff) "DFF " else "")
                                            append(if (veh.hasTxd) "TXD " else "")
                                            append(if (veh.hasCol) "COL" else "")
                                        }.trim().ifEmpty { "NO IMG" },
                                        foregroundColor = if (veh.hasDff && veh.hasTxd) SaytoColors.SuccessGreen else SaytoColors.WarningAmber,
                                        backgroundColor = if (veh.hasDff && veh.hasTxd) SaytoColors.SuccessContainer else SaytoColors.WarningContainer
                                    )
                                }
                                Text(
                                    text = "Handling: ${veh.ideEntry.handlingId} • carcols=${veh.carcolsLine != null} • carmods=${veh.carmodsLine != null}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Target Slot & Transfer Mode Selector
            val selectedSource = uiState.selectedSourceVehicle
            if (selectedSource != null && uiState.targetScan != null) {
                item {
                    WorkstationPanel {
                        SectionHeader(
                            title = if (isArabic) "أوضاع النقل ومطابقة الخانة" else "Transfer Mode & Target Slot",
                            icon = Icons.Default.SwapHoriz
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val targetSlot = uiState.selectedTargetSlot
                        KeyValueRow(
                            label = if (isArabic) "المركبة المصدر" else "Source Vehicle",
                            value = "#${selectedSource.modelId} ${selectedSource.modelName}",
                            monospaceValue = true
                        )
                        KeyValueRow(
                            label = if (isArabic) "خانة الهدف" else "Target Slot",
                            value = targetSlot?.let { "#${it.modelId} ${it.modelName}" }
                                ?: "Keep source #${selectedSource.modelId} (${selectedSource.modelName})",
                            monospaceValue = true
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                VehicleTransferMode.COMPLETE_TRANSFER to (if (isArabic) "نقل كامل" else "Complete"),
                                VehicleTransferMode.DFF_TXD_ONLY to "DFF + TXD",
                                VehicleTransferMode.MODEL_TEX_COLLISION to (if (isArabic) "نموذج + خامات + COL" else "Model + Tex + COL"),
                                VehicleTransferMode.ADVANCED_CUSTOM to (if (isArabic) "نقل مخصص" else "Custom")
                            ).forEach { (m, label) ->
                                FilterChip(
                                    selected = uiState.mode == m,
                                    onClick = { viewModel.selectTransferMode(m) },
                                    label = { Text(label) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = uiState.customOptions.destination == TransferTargetDestination.GTA3_IMG_AND_DATA,
                                onClick = { viewModel.setDestination(TransferTargetDestination.GTA3_IMG_AND_DATA) },
                                label = { Text("gta3.img + data/") }
                            )
                            FilterChip(
                                selected = uiState.customOptions.destination == TransferTargetDestination.MODLOADER_PACKAGE,
                                onClick = { viewModel.setDestination(TransferTargetDestination.MODLOADER_PACKAGE) },
                                label = { Text("ModLoader Folder") }
                            )
                        }

                        if (uiState.mode == VehicleTransferMode.ADVANCED_CUSTOM) {
                            Spacer(modifier = Modifier.height(8.dp))
                            CustomToggleRow("DFF", uiState.customOptions.includeDff) { v ->
                                viewModel.updateCustomOptions { it.copy(includeDff = v) }
                            }
                            CustomToggleRow("TXD", uiState.customOptions.includeTxd) { v ->
                                viewModel.updateCustomOptions { it.copy(includeTxd = v) }
                            }
                            CustomToggleRow("COL", uiState.customOptions.includeCol) { v ->
                                viewModel.updateCustomOptions { it.copy(includeCol = v) }
                            }
                            CustomToggleRow("vehicles.ide", uiState.customOptions.includeVehiclesIde) { v ->
                                viewModel.updateCustomOptions { it.copy(includeVehiclesIde = v) }
                            }
                            CustomToggleRow("handling.cfg", uiState.customOptions.includeHandlingCfg) { v ->
                                viewModel.updateCustomOptions { it.copy(includeHandlingCfg = v) }
                            }
                            CustomToggleRow("carcols.dat", uiState.customOptions.includeCarcolsDat) { v ->
                                viewModel.updateCustomOptions { it.copy(includeCarcolsDat = v) }
                            }
                            CustomToggleRow("carmods.dat", uiState.customOptions.includeCarmodsDat) { v ->
                                viewModel.updateCustomOptions { it.copy(includeCarmodsDat = v) }
                            }
                        }
                    }
                }
            }

            // Execution Plan Preview & Execute Action
            uiState.plan?.let { plan ->
                item {
                    WorkstationPanel {
                        SectionHeader(
                            title = if (isArabic) "خطة الاستبدال قبل التنفيذ" else "Pre-Execution Replacement Plan",
                            icon = Icons.Default.PlayArrow
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        plan.blockingErrors.forEach { err ->
                            NoticeBanner(
                                icon = Icons.Default.WarningAmber,
                                message = err,
                                accentColor = SaytoColors.ErrorCrimson,
                                containerColor = SaytoColors.ErrorContainer
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                        plan.warnings.forEach { warn ->
                            NoticeBanner(
                                icon = Icons.Default.WarningAmber,
                                message = warn,
                                accentColor = SaytoColors.WarningAmber,
                                containerColor = SaytoColors.WarningContainer
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                        plan.items.forEach { pItem ->
                            KeyValueRow(
                                label = "${pItem.label} [${pItem.action}]",
                                value = "${pItem.targetPath} • ${pItem.detail}",
                                monospaceValue = true
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = viewModel::executeTransfer,
                            enabled = plan.canExecute && !uiState.isExecuting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("transfer_execute_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (isArabic) "تنفيذ النقل مع التحقق والنسخ الاحتياطي" else "Execute Transfer & Save Rollback")
                        }
                    }
                }
            }

            when (val res = uiState.executionResult) {
                is OperationState.Success -> item {
                    NoticeBanner(
                        icon = Icons.Default.CheckCircle,
                        message = "${res.data.sourceModelName} -> ${res.data.targetModelName}: ${res.data.verificationSummary}",
                        accentColor = SaytoColors.SuccessGreen,
                        containerColor = SaytoColors.SuccessContainer
                    )
                }
                is OperationState.Error -> item {
                    NoticeBanner(
                        icon = Icons.Default.WarningAmber,
                        message = res.message,
                        accentColor = SaytoColors.ErrorCrimson,
                        containerColor = SaytoColors.ErrorContainer
                    )
                }
                else -> Unit
            }

            // History & Rollback
            if (uiState.history.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = if (isArabic) "سجل النقل والتراجع الآمن" else "Transfer History & Rollback",
                        icon = Icons.Default.History
                    )
                }
                items(uiState.history, key = { it.transferId }) { record ->
                    WorkstationPanel(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${record.sourceModelName} -> ${record.targetModelName}",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = record.verificationSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (record.canRollback && !record.rolledBack) {
                                OutlinedButton(onClick = { viewModel.rollbackRecord(record) }) {
                                    Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isArabic) "تراجع" else "Rollback")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
