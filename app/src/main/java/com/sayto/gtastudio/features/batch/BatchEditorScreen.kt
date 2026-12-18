package com.sayto.gtastudio.features.batch

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sayto.gtastudio.core.components.NoticeBanner
import com.sayto.gtastudio.core.components.SectionHeader
import com.sayto.gtastudio.core.components.StatusPill
import com.sayto.gtastudio.core.components.WorkstationPanel
import com.sayto.gtastudio.core.localization.LocalAppStrings
import com.sayto.gtastudio.core.theme.SaytoColors
import com.sayto.gtastudio.core.utilities.FormatUtils
import com.sayto.gtastudio.domain.models.AppLanguage

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatchEditorScreen(
    viewModel: BatchEditorViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isArabic = strings.language == AppLanguage.ARABIC
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val pickFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) viewModel.addDocumentUris(uris)
    }

    val pickOutDirLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) viewModel.setOutputFolder(uri)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("batch_editor_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            WorkstationPanel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("batch_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backLabel)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isArabic) "المحرر الجماعي (Batch Editor)" else "Batch Asset & Texture Processor",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${uiState.inputs.size} queued file(s) • Output: ${uiState.outputFolderLabel ?: "Not set"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SaytoColors.CyanBlue
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { pickFilesLauncher.launch(arrayOf("*/*")) },
                        enabled = !uiState.isRunning,
                        modifier = Modifier.testTag("batch_pick_files_btn")
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "إضافة ملفات" else "Add Files")
                    }
                    FilledTonalButton(
                        onClick = { pickOutDirLauncher.launch(null) },
                        enabled = !uiState.isRunning,
                        modifier = Modifier.testTag("batch_pick_out_btn")
                    ) {
                        Icon(Icons.Default.CreateNewFolder, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "مجلد الحفظ" else "Output Folder")
                    }
                    OutlinedButton(onClick = { viewModel.clearInputs() }, enabled = !uiState.isRunning && uiState.inputs.isNotEmpty()) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isArabic) "تفريغ" else "Clear")
                    }
                }
            }
        }

        item {
            WorkstationPanel {
                SectionHeader(title = if (isArabic) "العملية الجماعية ونطاق التنفيذ" else "Operation & Scope Preview")
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BatchOperationKind.entries.forEach { op ->
                        FilterChip(
                            selected = uiState.selectedOperation == op,
                            onClick = { viewModel.selectOperation(op) },
                            label = { Text(if (isArabic) op.arLabel else op.enLabel) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.executeBatch() },
                        enabled = !uiState.isRunning && uiState.inputs.isNotEmpty(),
                        modifier = Modifier.testTag("batch_run_btn")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "بدء التنفيذ" else "Run Batch (${uiState.inputs.size})")
                    }
                    if (uiState.isRunning) {
                        OutlinedButton(onClick = { viewModel.cancelBatch() }) {
                            Icon(Icons.Default.Cancel, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isArabic) "إلغاء" else "Cancel")
                        }
                    }
                }
                if (uiState.isRunning) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { uiState.progress }, modifier = Modifier.fillMaxWidth())
                }
                uiState.statusMessage?.let { msg ->
                    Spacer(modifier = Modifier.height(8.dp))
                    NoticeBanner(Icons.Default.Info, msg)
                }
            }
        }

        if (uiState.outcomes.isNotEmpty()) {
            items(uiState.outcomes) { outcome ->
                val (fg, bg) = when (outcome.status) {
                    "SUCCESS" -> SaytoColors.SuccessGreen to SaytoColors.SuccessContainer
                    "SKIPPED" -> SaytoColors.WarningAmber to SaytoColors.WarningContainer
                    else -> SaytoColors.ErrorCrimson to SaytoColors.ErrorContainer
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = SaytoColors.DarkNavyElevated,
                    border = BorderStroke(1.dp, SaytoColors.SubtleBlueGreyBorder)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(outcome.fileName, style = MaterialTheme.typography.titleSmall)
                            Text(outcome.detail, style = MaterialTheme.typography.bodySmall, color = SaytoColors.SoftGrey)
                        }
                        StatusPill(outcome.status, fg, bg)
                    }
                }
            }
        } else {
            items(uiState.inputs, key = { it.uriString }) { inp ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = SaytoColors.DarkNavyElevated
                ) {
                    Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(inp.fileName, style = MaterialTheme.typography.bodyMedium)
                        Text(FormatUtils.formatFileSize(inp.sizeBytes), style = MaterialTheme.typography.labelSmall, color = SaytoColors.SoftGrey)
                    }
                }
            }
        }
    }
}
