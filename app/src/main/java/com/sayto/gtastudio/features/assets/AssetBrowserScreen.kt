package com.sayto.gtastudio.features.assets

import android.net.Uri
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.validation.ValidationTier

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssetBrowserScreen(
    viewModel: AssetBrowserViewModel,
    onOpenInStudio: (uriString: String, fileName: String, ext: String, route: String) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isArabic = strings.language == AppLanguage.ARABIC
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val pickFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) viewModel.scanTreeUri(uri)
    }

    LaunchedEffect(Unit) {
        if (uiState.assets.isEmpty()) viewModel.scanActiveWorkspace()
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("asset_browser_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            WorkstationPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("asset_browser_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backLabel)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isArabic) "مستعرض أصول GTA SA" else "GTA SA Asset Browser",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = if (isArabic) "${uiState.assets.size} ملف • ${uiState.duplicateCount} مكرر • ${uiState.missingDependencyCount} بدون TXD"
                            else "${uiState.assets.size} assets • ${uiState.duplicateCount} duplicate names • ${uiState.missingDependencyCount} DFF missing TXD",
                            style = MaterialTheme.typography.bodySmall,
                            color = SaytoColors.CyanBlue
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.scanActiveWorkspace() },
                        modifier = Modifier.testTag("asset_scan_workspace")
                    ) {
                        Icon(Icons.Default.Search, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "مسح مجلد اللعبة" else "Scan Workspace")
                    }
                    OutlinedButton(
                        onClick = { pickFolderLauncher.launch(null) },
                        modifier = Modifier.testTag("asset_pick_folder")
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "اختيار مجلد" else "Pick Folder")
                    }
                }

                when (val s = uiState.scanState) {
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

        // Validation Report Result Banner if triggered
        uiState.selectedValidationReport?.let { rep ->
            item {
                val (fg, bg) = when (rep.tier) {
                    ValidationTier.SAFE -> SaytoColors.SuccessGreen to SaytoColors.SuccessContainer
                    ValidationTier.REQUIRES_REVIEW, ValidationTier.PARTIALLY_SUPPORTED -> SaytoColors.WarningAmber to SaytoColors.WarningContainer
                    else -> SaytoColors.ErrorCrimson to SaytoColors.ErrorContainer
                }
                WorkstationPanel {
                    SectionHeader(title = "${rep.fileName} — ${if (isArabic) rep.tier.labelAr else rep.tier.labelEn}")
                    Spacer(modifier = Modifier.height(6.dp))
                    StatusPill(label = rep.tier.name, foregroundColor = fg, backgroundColor = bg)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(rep.summary, style = MaterialTheme.typography.bodySmall)
                    rep.checks.forEach { chk ->
                        Text(
                            text = "• ${chk.title}: ${chk.detail}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (chk.passed) SaytoColors.SuccessGreen else SaytoColors.WarningAmber
                        )
                    }
                }
            }
        }

        // Filter & Search
        item {
            WorkstationPanel {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = { viewModel.updateSearch(it) },
                    label = { Text(if (isArabic) "بحث في الأصول..." else "Search assets...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("asset_search_input")
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GtaAssetCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = uiState.selectedCategory == cat,
                            onClick = { viewModel.selectCategory(cat) },
                            label = { Text(if (isArabic) cat.arLabel else cat.enLabel) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ALL", "dff", "txd", "img", "ipl", "ide", "col", "wav", "ifp").forEach { ext ->
                        FilterChip(
                            selected = uiState.extensionFilter.equals(ext, ignoreCase = true),
                            onClick = { viewModel.selectExtensionFilter(ext) },
                            label = { Text(ext.uppercase()) }
                        )
                    }
                }
            }
        }

        items(uiState.filteredAssets.take(120), key = { it.id }) { item ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = SaytoColors.DarkNavyElevated,
                border = BorderStroke(1.dp, SaytoColors.SubtleBlueGreyBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.fileName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${item.relativePath} • ${FormatUtils.formatFileSize(item.sizeBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SaytoColors.SoftGrey
                            )
                        }
                        StatusPill(
                            label = item.extension.uppercase(),
                            foregroundColor = SaytoColors.CyanBlue,
                            backgroundColor = SaytoColors.InfoContainer
                        )
                    }

                    if (item.hasDuplicateName || item.missingCompanionTxd) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (item.hasDuplicateName) {
                                StatusPill(
                                    label = if (isArabic) "اسم مكرر" else "Duplicate",
                                    foregroundColor = SaytoColors.WarningAmber,
                                    backgroundColor = SaytoColors.WarningContainer
                                )
                            }
                            if (item.missingCompanionTxd) {
                                StatusPill(
                                    label = if (isArabic) "TXD مفقود" else "Missing TXD",
                                    foregroundColor = SaytoColors.ErrorCrimson,
                                    backgroundColor = SaytoColors.ErrorContainer
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { viewModel.validateAsset(item) }) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isArabic) "فحص 5-Tier" else "Validate")
                        }
                        FilledTonalButton(
                            onClick = {
                                onOpenInStudio(item.uriString, item.fileName, item.extension, item.targetStudioRoute)
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isArabic) "فتح بالاستوديو" else "Open Studio")
                        }
                    }
                }
            }
        }
    }
}
