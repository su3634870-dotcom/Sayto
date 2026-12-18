package com.sayto.gtastudio.features.exportcenter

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
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.sayto.gtastudio.core.components.KeyValueRow
import com.sayto.gtastudio.core.components.NoticeBanner
import com.sayto.gtastudio.core.components.SectionHeader
import com.sayto.gtastudio.core.components.StatusPill
import com.sayto.gtastudio.core.components.WorkstationPanel
import com.sayto.gtastudio.core.localization.LocalAppStrings
import com.sayto.gtastudio.core.theme.SaytoColors
import com.sayto.gtastudio.domain.models.AppLanguage
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.validation.ValidationTier

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExportCenterScreen(
    viewModel: ExportCenterViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isArabic = strings.language == AppLanguage.ARABIC
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val pickFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) viewModel.addFilesToBundle(uris) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? -> if (uri != null) viewModel.exportJsonReport(uri) }

    val exportMdLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri: Uri? -> if (uri != null) viewModel.exportMarkdownReport(uri) }

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? -> if (uri != null) viewModel.exportValidatedZipBundle(uri) }

    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("export_center_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            WorkstationPanel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("export_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backLabel)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isArabic) "مركز التصدير والفحص المتقدم" else "Export Center & 5-Tier Validator",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Profile: ${uiState.activeProfile?.name ?: "Default"} • ${uiState.packageFiles.size} file(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = SaytoColors.CyanBlue
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { pickFilesLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.testTag("export_pick_files_btn")
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "إضافة ملفات للحزمة" else "Add Mod Files")
                    }
                    FilledTonalButton(
                        onClick = { viewModel.runPreExportValidation() },
                        enabled = uiState.packageFiles.isNotEmpty()
                    ) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "فحص 5-Tier" else "Run 5-Tier Check")
                    }
                    FilledTonalButton(
                        onClick = { exportZipLauncher.launch("sayto_validated_mod_bundle.zip") },
                        enabled = uiState.packageFiles.isNotEmpty(),
                        modifier = Modifier.testTag("export_zip_btn")
                    ) {
                        Icon(Icons.Default.Archive, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "تصدير ZIP" else "Export ZIP")
                    }
                    OutlinedButton(
                        onClick = { exportJsonLauncher.launch("sayto_validation_report.json") },
                        enabled = uiState.reports.isNotEmpty()
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("JSON")
                    }
                    OutlinedButton(
                        onClick = { exportMdLauncher.launch("VALIDATION_REPORT.md") },
                        enabled = uiState.reports.isNotEmpty()
                    ) {
                        Text("Markdown")
                    }
                }

                when (val s = uiState.exportState) {
                    is OperationState.Success -> {
                        Spacer(modifier = Modifier.height(8.dp))
                        NoticeBanner(Icons.Default.CheckCircle, s.data, SaytoColors.SuccessGreen, SaytoColors.SuccessContainer)
                    }
                    is OperationState.Error -> {
                        Spacer(modifier = Modifier.height(8.dp))
                        NoticeBanner(Icons.Default.ErrorOutline, s.message, SaytoColors.ErrorCrimson, SaytoColors.ErrorContainer)
                    }
                    else -> Unit
                }
            }
        }

        if (uiState.liveComparison.isNotEmpty()) {
            item {
                WorkstationPanel {
                    SectionHeader(title = if (isArabic) "المقارنة الحية قبل / بعد الفحص" else "Live Pre-Export Comparison")
                    Spacer(modifier = Modifier.height(6.dp))
                    uiState.liveComparison.forEach { d ->
                        KeyValueRow(label = d.label, value = "${d.beforeValue} → ${d.afterValue}")
                    }
                }
            }
        }

        items(uiState.reports) { rep ->
            val (fg, bg) = when (rep.tier) {
                ValidationTier.SAFE -> SaytoColors.SuccessGreen to SaytoColors.SuccessContainer
                ValidationTier.REQUIRES_REVIEW, ValidationTier.PARTIALLY_SUPPORTED -> SaytoColors.WarningAmber to SaytoColors.WarningContainer
                else -> SaytoColors.ErrorCrimson to SaytoColors.ErrorContainer
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = SaytoColors.DarkNavyElevated,
                border = BorderStroke(1.dp, SaytoColors.SubtleBlueGreyBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(rep.fileName, style = MaterialTheme.typography.titleSmall)
                        StatusPill(rep.tier.name, fg, bg)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(rep.summary, style = MaterialTheme.typography.bodySmall, color = SaytoColors.SoftGrey)
                }
            }
        }
    }
}
