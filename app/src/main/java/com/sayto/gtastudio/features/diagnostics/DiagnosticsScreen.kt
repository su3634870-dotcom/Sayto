package com.sayto.gtastudio.features.diagnostics

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sayto.gtastudio.core.components.KeyValueRow
import com.sayto.gtastudio.core.components.NoticeBanner
import com.sayto.gtastudio.core.components.SectionHeader
import com.sayto.gtastudio.core.components.StatusPill
import com.sayto.gtastudio.core.components.StudioModuleTopBar
import com.sayto.gtastudio.core.components.WorkstationPanel
import com.sayto.gtastudio.core.constants.AppConstants
import com.sayto.gtastudio.core.localization.LocalAppStrings
import com.sayto.gtastudio.core.theme.SaytoColors
import com.sayto.gtastudio.core.utilities.FormatUtils
import com.sayto.gtastudio.domain.models.AppLanguage
import com.sayto.gtastudio.domain.models.CompatibilityVerdict
import com.sayto.gtastudio.domain.models.DiagnosticStatus
import com.sayto.gtastudio.domain.models.EngineHealthStatus
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.RequiredFileStatus

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsScreen(
    viewModel: DiagnosticsViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)
    val strings = LocalAppStrings.current
    val isArabic = strings.language == AppLanguage.ARABIC
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) viewModel.onGameFolderSelected(uri)
    }

    Scaffold(
        modifier = modifier.testTag("diagnostics_screen"),
        containerColor = SaytoColors.DeepCharcoal,
        topBar = {
            StudioModuleTopBar(
                title = strings.diagnosticsTitle,
                subtitle = strings.appTitle,
                onNavigateBack = onNavigateBack
            )
        }
    ) { innerPadding ->
        val snapshot = uiState.snapshot

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (uiState.scanState is OperationState.Loading) {
                item {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (uiState.reportCopiedNotice) {
                item {
                    NoticeBanner(
                        icon = Icons.Default.CheckCircle,
                        message = strings.diagCopiedSuccess,
                        accentColor = SaytoColors.SuccessGreen,
                        containerColor = SaytoColors.SuccessContainer
                    )
                }
            }

            // Actions bar
            item {
                WorkstationPanel {
                    SectionHeader(
                        title = strings.diagOverviewTitle,
                        icon = Icons.Default.VerifiedUser
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    KeyValueRow(
                        label = strings.diagLastScanLabel,
                        value = snapshot?.let { FormatUtils.formatTimestamp(it.scannedAtMillis, isArabic) }
                            ?: strings.diagNeverScanned
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.runFullDiagnostics() },
                            modifier = Modifier.testTag("diag_run_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.diagRunButton)
                        }

                        FilledTonalButton(
                            onClick = { viewModel.recheckPermissions() },
                            modifier = Modifier.testTag("diag_recheck_perms_button")
                        ) {
                            Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.diagRecheckPermsButton)
                        }

                        FilledTonalButton(
                            onClick = { folderPicker.launch(null) },
                            modifier = Modifier.testTag("diag_select_folder_button")
                        ) {
                            Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.selectGameFolder)
                        }

                        OutlinedButton(
                            onClick = { viewModel.refreshStorage() },
                            modifier = Modifier.testTag("diag_refresh_storage_button")
                        ) {
                            Icon(Icons.Default.SdStorage, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.diagRefreshStorageButton)
                        }

                        OutlinedButton(
                            onClick = {
                                if (snapshot != null) {
                                    val report = viewModel.buildPlainTextReport(snapshot, isArabic)
                                    clipboard.setText(AnnotatedString(report))
                                    viewModel.markReportCopied()
                                }
                            },
                            enabled = snapshot != null,
                            modifier = Modifier.testTag("diag_copy_report_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.diagCopyReportButton)
                        }
                    }
                }
            }

            if (snapshot != null) {
                // A. Game Version Compatibility
                item {
                    val compat = snapshot.gameCompatibility
                    val (fg, bg) = statusColors(compat.status)
                    WorkstationPanel(borderColor = fg.copy(alpha = 0.45f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionHeader(
                                title = strings.diagGameCompatTitle,
                                icon = Icons.Default.SportsEsports,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPill(
                                label = strings.compatibilityVerdictLabel(compat.verdict),
                                foregroundColor = fg,
                                backgroundColor = bg
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        KeyValueRow(
                            strings.detectedPackageLabel,
                            compat.detectedPackageId ?: strings.packageUnknown,
                            monospaceValue = compat.detectedPackageId != null
                        )
                        KeyValueRow(
                            "GTA SA Version",
                            compat.installedPackageVersion ?: strings.diagStatusUnknown,
                            monospaceValue = true
                        )
                        KeyValueRow(
                            "ARM64 / arm64-v8a",
                            if (compat.isArm64Device) strings.diagYes else strings.diagNo,
                            valueColor = if (compat.isArm64Device) SaytoColors.SuccessGreen else SaytoColors.ErrorCrimson
                        )
                        KeyValueRow(
                            strings.diagAbiLabel,
                            compat.deviceAbis.joinToString().ifBlank { strings.diagStatusUnknown },
                            monospaceValue = true
                        )
                        KeyValueRow(
                            "Android 2.10",
                            when (compat.isAndroid210TargetMatch) {
                                true -> strings.diagCompatCompatible
                                false -> strings.diagCompatUnsupported
                                null -> strings.diagCompatUnknown
                            },
                            valueColor = when (compat.isAndroid210TargetMatch) {
                                true -> SaytoColors.SuccessGreen
                                false -> SaytoColors.WarningAmber
                                null -> SaytoColors.MutedGrey
                            }
                        )
                    }
                }

                // B. Folder Permissions
                item {
                    val perms = snapshot.folderPermissions
                    val (fg, bg) = statusColors(perms.status)
                    WorkstationPanel(borderColor = fg.copy(alpha = 0.45f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionHeader(
                                title = strings.diagFolderPermTitle,
                                icon = Icons.Default.FolderOpen,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPill(
                                label = strings.diagnosticStatusLabel(perms.status),
                                foregroundColor = fg,
                                backgroundColor = bg
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        KeyValueRow(strings.folderNameLabel, perms.folderName ?: "—", monospaceValue = true)
                        KeyValueRow(
                            strings.diagPersistedGrantLabel,
                            if (perms.hasPersistedReadGrant) strings.diagYes else strings.diagNo
                        )
                        KeyValueRow(
                            strings.diagReadPermLabel,
                            if (perms.verifiedReadAccess) strings.diagStatusPassed else strings.diagStatusFailed,
                            valueColor = if (perms.verifiedReadAccess) SaytoColors.SuccessGreen else SaytoColors.ErrorCrimson
                        )
                        KeyValueRow(
                            strings.diagWritePermLabel,
                            if (perms.verifiedWriteAccess) strings.diagStatusPassed else strings.diagStatusWarning,
                            valueColor = if (perms.verifiedWriteAccess) SaytoColors.SuccessGreen else SaytoColors.WarningAmber
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = perms.detailMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // C. Storage Availability
                item {
                    val storage = snapshot.storage
                    val (fg, bg) = statusColors(storage.status)
                    WorkstationPanel(borderColor = fg.copy(alpha = 0.45f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionHeader(
                                title = strings.diagStorageTitle,
                                icon = Icons.Default.SdStorage,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPill(
                                label = strings.diagnosticStatusLabel(storage.status),
                                foregroundColor = fg,
                                backgroundColor = bg
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        KeyValueRow(
                            strings.diagTotalStorageLabel,
                            FormatUtils.formatFileSize(storage.totalBytes),
                            monospaceValue = true
                        )
                        KeyValueRow(
                            strings.diagAvailableStorageLabel,
                            FormatUtils.formatFileSize(storage.availableBytes),
                            valueColor = fg,
                            monospaceValue = true
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = storage.scopedAccessNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // D. Required Game Files
                item {
                    WorkstationPanel {
                        SectionHeader(
                            title = strings.diagRequiredFilesTitle,
                            icon = Icons.Default.Info
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        snapshot.requiredFiles.forEach { file ->
                            val (fg, bg) = when (file.status) {
                                RequiredFileStatus.FOUND -> SaytoColors.SuccessGreen to SaytoColors.SuccessContainer
                                RequiredFileStatus.MISSING -> SaytoColors.WarningAmber to SaytoColors.WarningContainer
                                RequiredFileStatus.NOT_ACCESSIBLE -> SaytoColors.MutedGrey to SaytoColors.CharcoalElevated
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = file.fileName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val meta = buildString {
                                        if (file.resolvedPath != null) append(file.resolvedPath)
                                        if (file.sizeBytes != null) {
                                            if (isNotEmpty()) append(" • ")
                                            append(FormatUtils.formatFileSize(file.sizeBytes))
                                        }
                                    }
                                    if (meta.isNotBlank()) {
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                StatusPill(
                                    label = strings.requiredFileStatusLabel(file.status),
                                    foregroundColor = fg,
                                    backgroundColor = bg
                                )
                            }
                        }
                    }
                }

                // E. Stage 2 Engines Self-Test
                if (snapshot.engineDiagnostics.isNotEmpty()) {
                    item {
                        WorkstationPanel(modifier = Modifier.testTag("diag_engines_panel")) {
                            SectionHeader(
                                title = strings.diagEnginesSectionTitle,
                                icon = Icons.Default.VerifiedUser
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            snapshot.engineDiagnostics.forEach { engine ->
                                val (fg, bg) = engineHealthColors(engine.status)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = engine.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${engine.detail} (${engine.durationMs}ms)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    StatusPill(
                                        label = strings.engineHealthStatusLabel(engine.status),
                                        foregroundColor = fg,
                                        backgroundColor = bg
                                    )
                                }
                            }
                        }
                    }
                }

                // F. Stage 3 System Readiness
                if (snapshot.stage3Readiness.isNotEmpty()) {
                    item {
                        WorkstationPanel(modifier = Modifier.testTag("diag_stage3_panel")) {
                            SectionHeader(
                                title = strings.diagStage3SectionTitle,
                                icon = Icons.Default.VerifiedUser
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            snapshot.stage3Readiness.forEach { check ->
                                val (fg, bg) = engineHealthColors(check.status)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = check.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = check.detail,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (check.testResultSummary.isNotBlank()) {
                                            Text(
                                                text = "${strings.diagTestResultLabel}: ${check.testResultSummary}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SaytoColors.CyanBlue
                                            )
                                        }
                                        if (check.suggestedAction.isNotBlank() && check.suggestedAction != "None") {
                                            Text(
                                                text = "${strings.diagSuggestedActionLabel}: ${check.suggestedAction}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SaytoColors.WarningAmber
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    StatusPill(
                                        label = strings.engineHealthStatusLabel(check.status),
                                        foregroundColor = fg,
                                        backgroundColor = bg
                                    )
                                }
                            }
                        }
                    }
                }

                // Warnings & Errors
                if (snapshot.warnings.isNotEmpty() || snapshot.errors.isNotEmpty()) {
                    item {
                        WorkstationPanel {
                            SectionHeader(
                                title = strings.diagWarningsErrorsTitle,
                                icon = Icons.Default.WarningAmber
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            snapshot.errors.forEach { err ->
                                NoticeBanner(
                                    icon = Icons.Default.WarningAmber,
                                    message = err,
                                    accentColor = SaytoColors.ErrorCrimson,
                                    containerColor = SaytoColors.ErrorContainer
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                            snapshot.warnings.forEach { warn ->
                                NoticeBanner(
                                    icon = Icons.Default.WarningAmber,
                                    message = warn,
                                    accentColor = SaytoColors.WarningAmber,
                                    containerColor = SaytoColors.WarningContainer
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                        }
                    }
                }

                // About & Target Specs
                item {
                    WorkstationPanel {
                        SectionHeader(
                            title = strings.diagAboutTitle,
                            icon = Icons.Default.Info
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        KeyValueRow(strings.diagAppVersionLabel, "${snapshot.appVersion} / ${snapshot.targetReleaseVersion}", monospaceValue = true)
                        KeyValueRow(strings.diagTargetDeviceLabel, AppConstants.TARGET_DEVICE)
                        KeyValueRow(strings.diagAndroidVersionLabel, "Android ${snapshot.androidVersion} (API ${snapshot.apiLevel})", monospaceValue = true)
                        KeyValueRow(strings.diagTargetGameLabel, AppConstants.TARGET_GAME)
                    }
                }
            }
        }
    }
}

private fun statusColors(status: DiagnosticStatus): Pair<Color, Color> = when (status) {
    DiagnosticStatus.PASSED -> SaytoColors.SuccessGreen to SaytoColors.SuccessContainer
    DiagnosticStatus.WARNING -> SaytoColors.WarningAmber to SaytoColors.WarningContainer
    DiagnosticStatus.FAILED -> SaytoColors.ErrorCrimson to SaytoColors.ErrorContainer
    DiagnosticStatus.UNKNOWN -> SaytoColors.MutedGrey to SaytoColors.CharcoalElevated
}

private fun engineHealthColors(status: EngineHealthStatus): Pair<Color, Color> = when (status) {
    EngineHealthStatus.WORKING -> SaytoColors.SuccessGreen to SaytoColors.SuccessContainer
    EngineHealthStatus.PARTIALLY_WORKING -> SaytoColors.WarningAmber to SaytoColors.WarningContainer
    EngineHealthStatus.UNSUPPORTED -> SaytoColors.CyanBlue to SaytoColors.CyanBlueMuted
    EngineHealthStatus.ERROR -> SaytoColors.ErrorCrimson to SaytoColors.ErrorContainer
    EngineHealthStatus.NOT_TESTED -> SaytoColors.MutedGrey to SaytoColors.CharcoalElevated
}
