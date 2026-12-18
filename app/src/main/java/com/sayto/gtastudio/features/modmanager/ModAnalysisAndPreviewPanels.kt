package com.sayto.gtastudio.features.modmanager

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.sayto.gtastudio.core.components.EmptyStatePanel
import com.sayto.gtastudio.core.components.KeyValueRow
import com.sayto.gtastudio.core.components.NoticeBanner
import com.sayto.gtastudio.core.components.SectionHeader
import com.sayto.gtastudio.core.components.StatusPill
import com.sayto.gtastudio.core.components.WorkstationPanel
import com.sayto.gtastudio.core.localization.AppStrings
import com.sayto.gtastudio.core.theme.SaytoColors
import com.sayto.gtastudio.core.utilities.FormatUtils
import com.sayto.gtastudio.domain.models.ConflictResolution
import com.sayto.gtastudio.domain.models.DependencySeverity
import com.sayto.gtastudio.domain.models.FileInstallResultStatus
import com.sayto.gtastudio.domain.models.ModInstallMethod
import com.sayto.gtastudio.domain.models.ModInstallOverallStatus
import com.sayto.gtastudio.domain.models.ModPreviewAction
import com.sayto.gtastudio.domain.models.ModTargetRoute

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportAndAnalysisContent(
    uiState: ModManagerUiState,
    strings: AppStrings,
    onImportZip: () -> Unit,
    onImportFiles: () -> Unit,
    onBrowseFolder: () -> Unit,
    onClearBatch: () -> Unit,
    onGoToPreview: () -> Unit,
    onGoToVehicles: () -> Unit
) {
    WorkstationPanel {
        SectionHeader(
            title = strings.modTabImportAnalyze,
            icon = Icons.Default.Extension
        )
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onImportZip,
                modifier = Modifier.testTag("mod_import_zip_button")
            ) {
                Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.importZipModButton)
            }

            FilledTonalButton(
                onClick = onImportFiles,
                modifier = Modifier.testTag("mod_import_files_button")
            ) {
                Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.importModFilesButton)
            }

            FilledTonalButton(
                onClick = onBrowseFolder,
                modifier = Modifier.testTag("mod_browse_folder_button")
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.browseModFolder)
            }

            if (uiState.analysisReport != null) {
                OutlinedButton(
                    onClick = onClearBatch,
                    modifier = Modifier.testTag("mod_clear_batch_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.modClearBatchButton)
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    val report = uiState.analysisReport
    if (report == null) {
        EmptyStatePanel(
            icon = Icons.Default.Extension,
            title = strings.modEmptyTitle,
            description = strings.modEmptyDesc
        )
        return
    }

    WorkstationPanel(borderColor = SaytoColors.AccentBlueBorder.copy(alpha = 0.5f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionHeader(
                title = strings.modAnalysisSummaryTitle,
                icon = Icons.Default.Info,
                modifier = Modifier.weight(1f)
            )
            StatusPill(
                label = strings.modCategoryLabel(report.category),
                foregroundColor = SaytoColors.CyanBlue,
                backgroundColor = SaytoColors.CyanBlueMuted
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        KeyValueRow(strings.modVehicleDisplayNameLabel, report.batch.modName, monospaceValue = true)
        KeyValueRow(strings.modSupportedCountLabel, report.supportedFilesCount.toString(), valueColor = SaytoColors.SuccessGreen)
        KeyValueRow(
            strings.modUnsupportedCountLabel,
            report.unsupportedFilesCount.toString(),
            valueColor = if (report.unsupportedFilesCount > 0) SaytoColors.WarningAmber else SaytoColors.SoftGrey
        )
        KeyValueRow(strings.modEstimatedSizeLabel, FormatUtils.formatFileSize(report.estimatedRequiredBytes), monospaceValue = true)
        KeyValueRow(
            "ModLoader",
            if (report.modLoaderInspection.detected) strings.modLoaderDetected else strings.modLoaderNotDetected,
            valueColor = if (report.modLoaderInspection.detected) SaytoColors.SuccessGreen else SaytoColors.WarningAmber
        )

        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onGoToPreview,
                modifier = Modifier.testTag("mod_goto_preview_button")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.modTabPreviewInstall)
            }
            if (report.vehicleCandidates.isNotEmpty()) {
                FilledTonalButton(
                    onClick = onGoToVehicles,
                    modifier = Modifier.testTag("mod_goto_vehicles_button")
                ) {
                    Text(strings.modTabVehicleAssistant)
                }
            }
        }
    }

    if (report.dependencyIssues.isNotEmpty() || report.summaryNotes.isNotEmpty()) {
        Spacer(modifier = Modifier.height(12.dp))
        WorkstationPanel {
            SectionHeader(title = strings.modDependenciesTitle, icon = Icons.Default.WarningAmber)
            Spacer(modifier = Modifier.height(8.dp))
            report.dependencyIssues.forEach { issue ->
                val isErr = issue.severity == DependencySeverity.ERROR
                NoticeBanner(
                    icon = Icons.Default.WarningAmber,
                    message = "${issue.fileName}: ${issue.description}",
                    accentColor = if (isErr) SaytoColors.ErrorCrimson else SaytoColors.WarningAmber,
                    containerColor = if (isErr) SaytoColors.ErrorContainer else SaytoColors.WarningContainer
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
            report.summaryNotes.forEach { note ->
                NoticeBanner(
                    icon = Icons.Default.Info,
                    message = note,
                    accentColor = SaytoColors.CyanBlue,
                    containerColor = SaytoColors.CyanBlueMuted
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }

    if (report.configDiffs.isNotEmpty()) {
        Spacer(modifier = Modifier.height(12.dp))
        WorkstationPanel {
            SectionHeader(title = strings.modConfigDiffsTitle, icon = Icons.Default.Description)
            Spacer(modifier = Modifier.height(8.dp))
            report.configDiffs.forEach { diff ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = SaytoColors.DeepCharcoal,
                    border = BorderStroke(1.dp, SaytoColors.SubtleBlueGreyBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "${diff.fileName} (${if (diff.targetExistsInWorkspace) "Diff vs Workspace" else "New Config"})",
                            style = MaterialTheme.typography.labelLarge,
                            color = SaytoColors.CyanBlue
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = diff.previewText.ifBlank { "No lines changed." },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(12.dp))
    WorkstationPanel {
        SectionHeader(title = "${strings.sourceFilesLabel} (${report.batch.files.size})", icon = Icons.Default.Description)
        Spacer(modifier = Modifier.height(8.dp))
        report.batch.files.forEach { file ->
            Surface(
                shape = MaterialTheme.shapes.small,
                color = SaytoColors.DarkNavyElevated,
                border = BorderStroke(1.dp, SaytoColors.SubtleBlueGreyBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = file.relativePath,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(
                            label = file.detectedType.name,
                            foregroundColor = if (file.isUnsupported) SaytoColors.WarningAmber else SaytoColors.CyanBlue,
                            backgroundColor = SaytoColors.CharcoalElevated
                        )
                    }
                    Text(
                        text = "${FormatUtils.formatFileSize(file.sizeBytes)} • ${file.signatureNote}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (file.sha256Hex.isNotBlank()) {
                        Text(
                            text = "SHA-256: ${file.sha256Hex.take(16)}...",
                            style = MaterialTheme.typography.labelSmall,
                            color = SaytoColors.SoftGrey
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PreviewAndInstallContent(
    uiState: ModManagerUiState,
    strings: AppStrings,
    onSetInstallMethod: (ModInstallMethod) -> Unit,
    onPickManualDestination: () -> Unit,
    onToggleIncludeFile: (String) -> Unit,
    onSetFileRoute: (String, ModTargetRoute) -> Unit,
    onSetConflictResolution: (String, ConflictResolution) -> Unit,
    onResolveAllConflicts: (ConflictResolution) -> Unit,
    onExecuteInstall: () -> Unit
) {
    val report = uiState.analysisReport
    if (report == null) {
        EmptyStatePanel(
            icon = Icons.Default.Extension,
            title = strings.modEmptyTitle,
            description = strings.modEmptyDesc
        )
        return
    }

    WorkstationPanel {
        SectionHeader(title = strings.installMethodTitle, icon = Icons.Default.Extension)
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = uiState.selectedMethod == ModInstallMethod.MODLOADER_AUTO,
                onClick = { onSetInstallMethod(ModInstallMethod.MODLOADER_AUTO) },
                label = { Text(strings.methodAutoModLoader) },
                modifier = Modifier.testTag("mod_method_modloader")
            )
            FilterChip(
                selected = uiState.selectedMethod == ModInstallMethod.MANUAL_DESTINATION,
                onClick = { onSetInstallMethod(ModInstallMethod.MANUAL_DESTINATION) },
                label = { Text(strings.methodManualDestination) },
                modifier = Modifier.testTag("mod_method_manual")
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (uiState.selectedMethod == ModInstallMethod.MANUAL_DESTINATION) {
            FilledTonalButton(
                onClick = onPickManualDestination,
                modifier = Modifier.testTag("mod_choose_destination_button")
            ) {
                Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.chooseDestinationFolder)
            }
            if (uiState.manualDestinationName != null) {
                Spacer(modifier = Modifier.height(6.dp))
                KeyValueRow(strings.destinationLabel, uiState.manualDestinationName, monospaceValue = true)
            }
        }
    }

    if (uiState.conflicts.isNotEmpty()) {
        Spacer(modifier = Modifier.height(12.dp))
        WorkstationPanel(borderColor = SaytoColors.WarningAmber.copy(alpha = 0.6f)) {
            SectionHeader(title = strings.modConflictTitle, icon = Icons.Default.WarningAmber)
            Spacer(modifier = Modifier.height(6.dp))
            NoticeBanner(
                icon = Icons.Default.WarningAmber,
                message = strings.modConflictPendingNotice,
                accentColor = SaytoColors.WarningAmber,
                containerColor = SaytoColors.WarningContainer
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilledTonalButton(
                    onClick = { onResolveAllConflicts(ConflictResolution.OVERWRITE) },
                    modifier = Modifier.testTag("mod_conflict_overwrite_all")
                ) { Text(strings.modConflictOverwriteAll) }
                OutlinedButton(
                    onClick = { onResolveAllConflicts(ConflictResolution.SKIP) },
                    modifier = Modifier.testTag("mod_conflict_skip_all")
                ) { Text(strings.modConflictSkipAll) }
            }
            Spacer(modifier = Modifier.height(8.dp))
            uiState.conflicts.forEach { conflict ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = SaytoColors.DeepCharcoal,
                    border = BorderStroke(1.dp, SaytoColors.WarningAmber.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "${conflict.fileName} -> ${conflict.relativeDestinationPath}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                ConflictResolution.OVERWRITE,
                                ConflictResolution.SKIP,
                                ConflictResolution.CANCEL
                            ).forEach { choice ->
                                FilterChip(
                                    selected = conflict.resolution == choice,
                                    onClick = { onSetConflictResolution(conflict.fileId, choice) },
                                    label = { Text(strings.conflictResolutionLabel(choice)) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(12.dp))
    WorkstationPanel(borderColor = SaytoColors.AccentBlueBorder.copy(alpha = 0.5f)) {
        SectionHeader(title = strings.modPreviewTitle, icon = Icons.Default.Info)
        Spacer(modifier = Modifier.height(8.dp))
        uiState.previewItems.forEach { item ->
            Surface(
                shape = MaterialTheme.shapes.small,
                color = SaytoColors.DarkNavyElevated,
                border = BorderStroke(1.dp, SaytoColors.SubtleBlueGreyBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = item.included,
                            onCheckedChange = { onToggleIncludeFile(item.file.id) },
                            enabled = !item.file.isUnsupported
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${item.file.relativePath} -> ${item.destinationDisplayPath}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = FormatUtils.formatFileSize(item.file.sizeBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = SaytoColors.SoftGrey
                            )
                        }
                        val (fg, bg) = when (item.action) {
                            ModPreviewAction.NEW_FILE -> SaytoColors.SuccessGreen to SaytoColors.SuccessContainer
                            ModPreviewAction.REPLACE_EXISTING -> SaytoColors.CyanBlue to SaytoColors.CyanBlueMuted
                            ModPreviewAction.SKIPPED -> SaytoColors.MutedGrey to SaytoColors.CharcoalElevated
                            ModPreviewAction.CONFLICT_REQUIRES_CONFIRMATION -> SaytoColors.WarningAmber to SaytoColors.WarningContainer
                            ModPreviewAction.UNSUPPORTED -> SaytoColors.ErrorCrimson to SaytoColors.ErrorContainer
                        }
                        StatusPill(label = item.action.name, foregroundColor = fg, backgroundColor = bg)
                    }
                    if (!item.file.isUnsupported && uiState.selectedMethod == ModInstallMethod.MANUAL_DESTINATION) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ModTargetRoute.entries.filter { it != ModTargetRoute.CUSTOM_SAF_DIR || uiState.manualDestinationUri != null }
                                .forEach { route ->
                                    FilterChip(
                                        selected = item.destinationRoute == route,
                                        onClick = { onSetFileRoute(item.file.id, route) },
                                        label = { Text(strings.modTargetRouteLabel(route)) }
                                    )
                                }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = onExecuteInstall,
            enabled = uiState.canExecuteInstall,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("mod_execute_install_button")
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(strings.modExecuteInstallButton)
        }
    }

    uiState.executionResult?.let { res ->
        Spacer(modifier = Modifier.height(12.dp))
        val (accent, container) = when (res.overallStatus) {
            ModInstallOverallStatus.SUCCESS -> SaytoColors.SuccessGreen to SaytoColors.SuccessContainer
            ModInstallOverallStatus.PARTIAL -> SaytoColors.WarningAmber to SaytoColors.WarningContainer
            ModInstallOverallStatus.CANCELLED -> SaytoColors.CyanBlue to SaytoColors.CyanBlueMuted
            ModInstallOverallStatus.FAILED -> SaytoColors.ErrorCrimson to SaytoColors.ErrorContainer
        }
        WorkstationPanel(borderColor = accent.copy(alpha = 0.6f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(title = strings.modInstallResultTitle, icon = Icons.Default.CheckCircle, modifier = Modifier.weight(1f))
                StatusPill(label = strings.modInstallStatusLabel(res.overallStatus), foregroundColor = accent, backgroundColor = container)
            }
            Spacer(modifier = Modifier.height(6.dp))
            KeyValueRow("Installed / Skipped / Failed", "${res.installedCount} / ${res.skippedCount} / ${res.failedCount}")
            if (res.stagingCleaned) {
                Text(
                    text = strings.modStagingCleanedNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = SaytoColors.SuccessGreen
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            res.fileOutcomes.forEach { out ->
                val color = when (out.status) {
                    FileInstallResultStatus.INSTALLED -> SaytoColors.SuccessGreen
                    FileInstallResultStatus.SKIPPED -> SaytoColors.MutedGrey
                    FileInstallResultStatus.FAILED -> SaytoColors.ErrorCrimson
                    FileInstallResultStatus.CANCELLED -> SaytoColors.WarningAmber
                }
                KeyValueRow(
                    label = "${out.fileName} (${out.status.name})",
                    value = out.detailMessage,
                    valueColor = color
                )
            }
        }
    }
}
