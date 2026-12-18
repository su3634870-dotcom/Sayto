package com.sayto.gtastudio.features.archive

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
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
import com.sayto.gtastudio.core.navigation.Routes
import com.sayto.gtastudio.core.navigation.StudioLaunchCoordinator
import com.sayto.gtastudio.core.theme.SaytoColors
import com.sayto.gtastudio.core.utilities.FormatUtils
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.img.ImgVersion
import com.sayto.gtastudio.engine.img.PendingImgEdit

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArchiveManagerScreen(
    viewModel: ArchiveManagerViewModel,
    launchCoordinator: StudioLaunchCoordinator? = null,
    onNavigateBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val pendingLaunch = launchCoordinator?.pendingLaunch?.collectAsStateWithLifecycle()?.value
    LaunchedEffect(pendingLaunch) {
        if (pendingLaunch != null && pendingLaunch.targetRoute == Routes.ROUTE_ARCHIVE_MANAGER) {
            launchCoordinator.consumeForRoute(Routes.ROUTE_ARCHIVE_MANAGER)?.let {
                viewModel.onArchiveSelected(it.uri)
            }
        }
    }

    val archivePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.onArchiveSelected(uri) }

    val dirPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.onDirPairSelected(uri) }

    val addEntryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.stageAddOrReplaceEntry(uri) }

    val replaceEntryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val selectedName = uiState.selectedEntry?.name
        if (uri != null && selectedName != null) {
            viewModel.stageAddOrReplaceEntry(uri, selectedName)
        }
    }

    val extractCreator = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> if (uri != null) viewModel.extractSelectedEntryTo(uri) }

    val rebuildCreator = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> if (uri != null) viewModel.rebuildAndExportArchiveTo(uri) }

    Scaffold(
        modifier = modifier.testTag("archive_manager_screen"),
        containerColor = SaytoColors.DeepCharcoal,
        topBar = {
            StudioModuleTopBar(
                title = strings.archiveManagerTitle,
                subtitle = strings.archiveManagerDesc,
                onNavigateBack = onNavigateBack,
                actions = {
                    if (uiState.pendingEdits.isNotEmpty()) {
                        StatusPill(
                            label = "${uiState.pendingEdits.size}",
                            foregroundColor = SaytoColors.WarningAmber,
                            backgroundColor = SaytoColors.WarningContainer
                        )
                    }
                }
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
            if (uiState.loadState is OperationState.Loading || uiState.actionState is OperationState.Loading) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }

            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { archivePicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.testTag("archive_select_button")
                    ) {
                        Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.selectArchiveFile)
                    }

                    OutlinedButton(onClick = { dirPicker.launch(arrayOf("*/*")) }) {
                        Text(".DIR (v1)")
                    }

                    val archive = uiState.archive
                    if (archive != null && archive.version == ImgVersion.VER2) {
                        FilledTonalButton(onClick = { addEntryPicker.launch(arrayOf("*/*")) }) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.archiveAddEntryAction)
                        }

                        FilledTonalButton(
                            onClick = {
                                val base = archive.fileName.substringBeforeLast('.')
                                rebuildCreator.launch("${base}_rebuilt.img")
                            },
                            modifier = Modifier.testTag("archive_rebuild_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.archiveRebuildAction)
                        }
                    }
                }
            }

            when (val st = uiState.actionState) {
                is OperationState.Success -> item {
                    NoticeBanner(
                        icon = Icons.Default.CheckCircle,
                        message = if (st.data.startsWith("REBUILT:")) {
                            strings.archiveRebuildSuccess
                        } else {
                            strings.archiveExtractSuccess
                        },
                        accentColor = SaytoColors.SuccessGreen,
                        containerColor = SaytoColors.SuccessContainer
                    )
                }
                is OperationState.Error -> item {
                    NoticeBanner(
                        icon = Icons.Default.WarningAmber,
                        message = st.message,
                        accentColor = SaytoColors.ErrorCrimson,
                        containerColor = SaytoColors.ErrorContainer
                    )
                }
                is OperationState.Unsupported -> item {
                    NoticeBanner(
                        icon = Icons.Default.WarningAmber,
                        message = st.formatOrReason,
                        accentColor = SaytoColors.WarningAmber,
                        containerColor = SaytoColors.WarningContainer
                    )
                }
                else -> Unit
            }

            when (val load = uiState.loadState) {
                is OperationState.Error -> item {
                    NoticeBanner(
                        icon = Icons.Default.WarningAmber,
                        message = load.message,
                        accentColor = SaytoColors.ErrorCrimson,
                        containerColor = SaytoColors.ErrorContainer
                    )
                }
                is OperationState.Unsupported -> item {
                    NoticeBanner(
                        icon = Icons.Default.WarningAmber,
                        message = load.formatOrReason,
                        accentColor = SaytoColors.WarningAmber,
                        containerColor = SaytoColors.WarningContainer
                    )
                }
                else -> Unit
            }

            item {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = { viewModel.updateSearchQuery(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("archive_search_field"),
                    placeholder = { Text(strings.searchArchiveHint) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ArchiveExtensionFilter.entries.forEach { filter ->
                        val label = when (filter) {
                            ArchiveExtensionFilter.ALL -> strings.filterAll
                            ArchiveExtensionFilter.DFF -> "DFF"
                            ArchiveExtensionFilter.TXD -> "TXD"
                            ArchiveExtensionFilter.COL -> "COL"
                            ArchiveExtensionFilter.IFP -> "IFP"
                        }
                        FilterChip(
                            selected = uiState.selectedFilter == filter,
                            onClick = { viewModel.setFilter(filter) },
                            label = { Text(label) }
                        )
                    }
                }
            }

            val archive = uiState.archive
            if (archive == null) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Default.Archive,
                        title = strings.archiveEmptyTitle,
                        description = strings.archiveEmptyDesc
                    )
                }
            } else {
                item {
                    WorkstationPanel(borderColor = SaytoColors.AccentBlueBorder.copy(alpha = 0.5f)) {
                        SectionHeader(
                            title = strings.archiveInfoTitle,
                            icon = Icons.Default.Archive,
                            trailing = {
                                StatusPill(
                                    label = archive.version.label,
                                    foregroundColor = SaytoColors.CyanBlue,
                                    backgroundColor = SaytoColors.CyanBlueMuted
                                )
                            }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        KeyValueRow(strings.fileNameField, archive.fileName, monospaceValue = true)
                        KeyValueRow(strings.fileSizeField, FormatUtils.formatFileSize(archive.fileSizeBytes))
                        KeyValueRow(strings.archiveVersionLabel, archive.version.label, monospaceValue = true)
                        KeyValueRow(strings.archiveEntryCountLabel, archive.entryCount.toString(), monospaceValue = true)
                        if (archive.invalidEntryCount > 0) {
                            KeyValueRow("Bounds Warnings", "${archive.invalidEntryCount} entries", valueColor = SaytoColors.WarningAmber)
                        }
                    }
                }

                if (uiState.pendingEdits.isNotEmpty()) {
                    item {
                        WorkstationPanel(borderColor = SaytoColors.WarningAmber.copy(alpha = 0.5f)) {
                            SectionHeader(title = strings.archivePendingEditsLabel, icon = Icons.Default.SwapHoriz)
                            Spacer(modifier = Modifier.height(6.dp))
                            uiState.pendingEdits.forEach { edit ->
                                val tag = if (edit is PendingImgEdit.Remove) "REMOVE" else "REPLACE/ADD"
                                KeyValueRow(tag, edit.entryName, monospaceValue = true)
                            }
                        }
                    }
                }

                val selectedEntry = uiState.selectedEntry
                if (selectedEntry != null) {
                    item {
                        WorkstationPanel {
                            SectionHeader(title = selectedEntry.name, icon = Icons.Default.Archive)
                            Spacer(modifier = Modifier.height(6.dp))
                            KeyValueRow("Offset", "${selectedEntry.offsetSectors} sectors (${selectedEntry.byteOffset} B)", monospaceValue = true)
                            KeyValueRow("Size", "${selectedEntry.sizeSectors} sectors (${FormatUtils.formatFileSize(selectedEntry.byteSize)})", monospaceValue = true)
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { extractCreator.launch(selectedEntry.name) },
                                    enabled = selectedEntry.isBoundsValid,
                                    modifier = Modifier.testTag("archive_extract_entry_button")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.extractAction)
                                }
                                if (archive.version == ImgVersion.VER2) {
                                    FilledTonalButton(onClick = { replaceEntryPicker.launch(arrayOf("*/*")) }) {
                                        Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.replaceAction)
                                    }
                                    OutlinedButton(onClick = { viewModel.stageRemoveEntry(selectedEntry) }) {
                                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.archiveRemoveAction)
                                    }
                                }
                            }
                        }
                    }
                }

                val entries = uiState.filteredEntries.take(400)
                item {
                    SectionHeader(
                        title = "${strings.archiveEntryListTitle} (${uiState.filteredEntries.size})",
                        icon = Icons.Default.Archive
                    )
                }
                items(entries, key = { "${it.index}:${it.name}" }) { entry ->
                    val isSelected = entry.index == selectedEntry?.index
                    Surface(
                        onClick = { viewModel.selectEntry(entry) },
                        shape = MaterialTheme.shapes.small,
                        color = if (isSelected) SaytoColors.DarkNavyElevated else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) SaytoColors.ElectricBlue else SaytoColors.SubtleBlueGreyBorder
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${FormatUtils.formatFileSize(entry.byteSize)} • sector ${entry.offsetSectors}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (entry.isBoundsValid) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        SaytoColors.WarningAmber
                                    }
                                )
                            }
                            StatusPill(
                                label = entry.extension.uppercase().ifBlank { "BIN" },
                                foregroundColor = SaytoColors.CyanBlue,
                                backgroundColor = SaytoColors.CyanBlueMuted
                            )
                        }
                    }
                }
            }
        }
    }
}
