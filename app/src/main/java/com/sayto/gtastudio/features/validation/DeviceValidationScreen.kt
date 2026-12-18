package com.sayto.gtastudio.features.validation

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sayto.gtastudio.core.components.NoticeBanner
import com.sayto.gtastudio.core.components.SectionHeader
import com.sayto.gtastudio.core.components.StatusPill
import com.sayto.gtastudio.core.components.StudioModuleTopBar
import com.sayto.gtastudio.core.components.WorkstationPanel
import com.sayto.gtastudio.core.localization.LocalAppStrings
import com.sayto.gtastudio.core.theme.SaytoColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceValidationScreen(
    viewModel: DeviceValidationViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)
    val strings = LocalAppStrings.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current

    Scaffold(
        modifier = modifier.testTag("device_validation_screen"),
        containerColor = SaytoColors.DeepCharcoal,
        topBar = {
            StudioModuleTopBar(
                title = strings.deviceValidationTitle,
                subtitle = strings.deviceValidationSubtitle,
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
            if (uiState.isRunning) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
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

            item {
                NoticeBanner(
                    icon = Icons.Default.Info,
                    message = strings.deviceValidationHonestyNotice,
                    accentColor = SaytoColors.CyanBlue,
                    containerColor = SaytoColors.CyanBlueMuted
                )
            }

            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { viewModel.runAutomatedChecks() },
                        modifier = Modifier.testTag("validation_run_auto_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.runAutomatedChecksLabel)
                    }

                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(viewModel.buildValidationReport()))
                            viewModel.markReportCopied()
                        },
                        modifier = Modifier.testTag("validation_export_report_button")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.exportValidationReportLabel)
                    }
                }
            }

            item {
                SectionHeader(title = strings.automatedChecksSectionTitle, icon = Icons.Default.VerifiedUser)
            }

            items(uiState.automatedChecks, key = { it.id }) { check ->
                val (fg, bg) = validationColors(check.status)
                WorkstationPanel(borderColor = fg.copy(alpha = 0.45f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = check.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(
                            label = strings.validationStatusLabel(check.status),
                            foregroundColor = fg,
                            backgroundColor = bg
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = check.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (check.measuredDetail.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = check.measuredDetail,
                            style = MaterialTheme.typography.labelSmall,
                            color = SaytoColors.CyanBlue
                        )
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                SectionHeader(title = strings.manualChecklistSectionTitle, icon = Icons.Default.PhoneAndroid)
            }

            items(uiState.manualChecklist, key = { it.id }) { check ->
                val (fg, bg) = validationColors(check.status)
                WorkstationPanel(borderColor = fg.copy(alpha = 0.35f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = check.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(
                            label = strings.validationStatusLabel(check.status),
                            foregroundColor = fg,
                            backgroundColor = bg
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = check.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            ValidationItemStatus.NOT_TESTED,
                            ValidationItemStatus.PASSED,
                            ValidationItemStatus.PARTIAL,
                            ValidationItemStatus.FAILED
                        ).forEach { candidate ->
                            FilterChip(
                                selected = check.status == candidate,
                                onClick = { viewModel.updateManualCheckStatus(check.id, candidate) },
                                label = { Text(strings.validationStatusLabel(candidate)) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = check.notes,
                        onValueChange = { viewModel.updateManualCheckNotes(check.id, it) },
                        label = { Text(strings.validationNotesHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

private fun validationColors(status: ValidationItemStatus) = when (status) {
    ValidationItemStatus.PASSED -> SaytoColors.SuccessGreen to SaytoColors.SuccessContainer
    ValidationItemStatus.PARTIAL -> SaytoColors.WarningAmber to SaytoColors.WarningContainer
    ValidationItemStatus.FAILED -> SaytoColors.ErrorCrimson to SaytoColors.ErrorContainer
    ValidationItemStatus.NOT_TESTED -> SaytoColors.MutedGrey to SaytoColors.CharcoalElevated
}
