package com.sayto.gtastudio.features.explorer

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sayto.gtastudio.core.components.EmptyStatePanel
import com.sayto.gtastudio.core.components.KeyValueRow
import com.sayto.gtastudio.core.components.NoticeBanner
import com.sayto.gtastudio.core.components.StatusPill
import com.sayto.gtastudio.core.components.StudioModuleTopBar
import com.sayto.gtastudio.core.components.WorkstationPanel
import com.sayto.gtastudio.core.localization.LocalAppStrings
import com.sayto.gtastudio.core.navigation.Routes
import com.sayto.gtastudio.core.theme.SaytoColors
import com.sayto.gtastudio.core.utilities.FormatUtils
import com.sayto.gtastudio.domain.models.AppLanguage
import com.sayto.gtastudio.domain.models.ExplorerFilter
import com.sayto.gtastudio.domain.models.ExplorerNodeItem
import com.sayto.gtastudio.domain.models.FileInspectionDetails
import com.sayto.gtastudio.domain.models.GtaFileCategory
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.WorkspaceStatus

@Composable
fun FileExplorerScreen(
    viewModel: FileExplorerViewModel,
    onNavigateBack: () -> Unit,
    onLaunchInStudio: ((uriString: String, fileName: String, extension: String, targetRoute: String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    BackHandler {
        if (!viewModel.navigateUp()) {
            onNavigateBack()
        }
    }

    val strings = LocalAppStrings.current
    val isArabic = strings.language == AppLanguage.ARABIC
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) viewModel.onWorkspaceFolderSelected(uri)
    }

    Scaffold(
        modifier = modifier.testTag("file_explorer_screen"),
        containerColor = SaytoColors.DeepCharcoal,
        topBar = {
            StudioModuleTopBar(
                title = strings.explorerTitle,
                subtitle = strings.explorerSubtitle,
                onNavigateBack = onNavigateBack,
                actions = {
                    IconButton(
                        onClick = { viewModel.refreshCurrentDirectory() },
                        modifier = Modifier.testTag("explorer_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = strings.explorerRefresh,
                            tint = SaytoColors.CyanBlue
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        val workspace = uiState.workspace
        val hasWorkspace = workspace?.status == WorkspaceStatus.FOLDER_SELECTED

        if (!hasWorkspace) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                EmptyStatePanel(
                    icon = Icons.Default.FolderOpen,
                    title = strings.explorerNoWorkspaceTitle,
                    description = strings.explorerNoWorkspaceDesc
                )
                Button(
                    onClick = { folderPicker.launch(null) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("explorer_select_workspace_button")
                ) {
                    Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.selectGameFolder)
                }
            }
            return@Scaffold
        }

        // Build flattened visible tree list (respecting expanded folders + filter)
        val rawNodes = if (uiState.isSearchMode) {
            uiState.searchResults
        } else {
            buildList {
                for (node in uiState.entries) {
                    add(node)
                    if (node.entry.isDirectory && node.entry.uriString in uiState.expandedFolderUris) {
                        val children = uiState.expandedChildrenByFolder[node.entry.uriString].orEmpty()
                        addAll(children)
                    }
                }
            }
        }
        val filteredNodes = rawNodes.filter { viewModel.matchesFilter(it, uiState.selectedFilter) }

        val dirCount = uiState.entries.count { it.entry.isDirectory }
        val fileCount = uiState.entries.count { !it.entry.isDirectory }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (uiState.loadState is OperationState.Loading) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    NoticeBanner(
                        icon = Icons.Default.Info,
                        message = strings.explorerReadOnlyBanner,
                        accentColor = SaytoColors.CyanBlue,
                        containerColor = SaytoColors.CyanBlueMuted
                    )
                }

                // Breadcrumbs + counts
                item {
                    WorkstationPanel(containerColor = SaytoColors.CharcoalElevated) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            uiState.breadcrumbs.forEachIndexed { index, segment ->
                                Surface(
                                    onClick = { viewModel.navigateToBreadcrumb(index) },
                                    shape = MaterialTheme.shapes.extraSmall,
                                    color = if (index == uiState.breadcrumbs.lastIndex) {
                                        SaytoColors.ElectricBlueMuted
                                    } else {
                                        SaytoColors.DarkNavy
                                    }
                                ) {
                                    Text(
                                        text = segment.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (index == uiState.breadcrumbs.lastIndex) {
                                            SaytoColors.PureWhite
                                        } else {
                                            SaytoColors.SoftGrey
                                        },
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                                if (index < uiState.breadcrumbs.lastIndex) {
                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = SaytoColors.MutedGrey,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.explorerCountsFormat(dirCount, fileCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            if (uiState.breadcrumbs.size > 1) {
                                OutlinedButton(
                                    onClick = { viewModel.navigateUp() },
                                    modifier = Modifier.testTag("explorer_up_button")
                                ) {
                                    Text(strings.navigateUp)
                                }
                            }
                        }
                    }
                }

                // Search bar & subdirectory toggle
                item {
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = { viewModel.updateSearchQuery(it) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("explorer_search_field"),
                        placeholder = { Text(strings.explorerSearchHint) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.explorerIncludeSubdirs,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Switch(
                            checked = uiState.includeSubdirectories,
                            onCheckedChange = { viewModel.setIncludeSubdirectories(it) }
                        )
                    }
                }

                // Filter chips
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(ExplorerFilter.entries) { filter ->
                            FilterChip(
                                selected = uiState.selectedFilter == filter,
                                onClick = { viewModel.setFilter(filter) },
                                label = { Text(strings.explorerFilterLabel(filter)) },
                                modifier = Modifier.testTag("explorer_filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }

                if (filteredNodes.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Default.FolderOpen,
                            title = strings.explorerTitle,
                            description = strings.browseFolderEmpty
                        )
                    }
                } else {
                    items(
                        items = filteredNodes,
                        key = { "${it.depth}:${it.entry.uriString}" }
                    ) { node ->
                        ExplorerRowItem(
                            node = node,
                            isExpanded = node.entry.uriString in uiState.expandedFolderUris,
                            childCounts = uiState.folderCountsByUri[node.entry.uriString],
                            isSearchResult = uiState.isSearchMode,
                            isArabic = isArabic,
                            onToggleExpand = { viewModel.toggleFolderExpanded(node) },
                            onOpenFolder = { viewModel.navigateIntoFolder(node.entry) },
                            onInspectFile = { viewModel.inspectFile(node) },
                            onOpenContainingFolder = { viewModel.openContainingFolder(node) }
                        )
                    }
                }
            }
        }
    }

    val inspectedState = uiState.inspectedFileState
    if (inspectedState != null) {
        FileInspectionDialog(
            state = inspectedState,
            isArabic = isArabic,
            onDismiss = { viewModel.dismissFileInspection() },
            onLaunchInStudio = onLaunchInStudio
        )
    }
}

@Composable
private fun ExplorerRowItem(
    node: ExplorerNodeItem,
    isExpanded: Boolean,
    childCounts: Pair<Int, Int>?,
    isSearchResult: Boolean,
    isArabic: Boolean,
    onToggleExpand: () -> Unit,
    onOpenFolder: () -> Unit,
    onInspectFile: () -> Unit,
    onOpenContainingFolder: () -> Unit
) {
    val strings = LocalAppStrings.current
    val entry = node.entry
    val (icon, tint) = categoryVisual(node.category)

    Surface(
        onClick = {
            if (entry.isDirectory) {
                onOpenFolder()
            } else {
                onInspectFile()
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (node.depth * 18).dp),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, SaytoColors.SubtleBlueGreyBorder)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (entry.isDirectory && !isSearchResult) {
                    IconButton(
                        onClick = onToggleExpand,
                        modifier = Modifier.testTag("explorer_expand_${entry.name}")
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = SaytoColors.CyanBlue
                        )
                    }
                } else {
                    if (node.depth > 0) {
                        Icon(
                            imageVector = Icons.Default.SubdirectoryArrowRight,
                            contentDescription = null,
                            tint = SaytoColors.MutedGrey,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                }

                if (entry.isDirectory && !isSearchResult) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = if (entry.isDirectory) {
                        if (childCounts != null) {
                            strings.explorerCountsFormat(childCounts.first, childCounts.second)
                        } else {
                            strings.fileCategoryLabel(node.category)
                        }
                    } else {
                        val sizePart = FormatUtils.formatFileSize(entry.sizeBytes)
                        val datePart = if (entry.lastModifiedMillis > 0L) {
                            " • ${FormatUtils.formatTimestamp(entry.lastModifiedMillis, isArabic)}"
                        } else {
                            ""
                        }
                        "${strings.fileCategoryLabel(node.category)} • $sizePart$datePart"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isSearchResult) {
                        Text(
                            text = node.relativePath,
                            style = MaterialTheme.typography.labelSmall,
                            color = SaytoColors.CyanBlue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!entry.isDirectory && entry.extension.isNotBlank()) {
                    Spacer(modifier = Modifier.width(6.dp))
                    StatusPill(
                        label = entry.extension.uppercase(),
                        foregroundColor = tint,
                        backgroundColor = SaytoColors.CharcoalElevated
                    )
                }
            }

            if (isSearchResult) {
                Spacer(modifier = Modifier.height(6.dp))
                TextButton(
                    onClick = onOpenContainingFolder,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(strings.explorerOpenContainingFolder)
                }
            }
        }
    }
}

@Composable
private fun FileInspectionDialog(
    state: OperationState<FileInspectionDetails>,
    isArabic: Boolean,
    onDismiss: () -> Unit,
    onLaunchInStudio: ((uriString: String, fileName: String, extension: String, targetRoute: String) -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        title = {
            Text(strings.explorerDetailsTitle, style = MaterialTheme.typography.titleLarge)
        },
        text = {
            when (state) {
                is OperationState.Loading -> {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                is OperationState.Error -> {
                    NoticeBanner(
                        icon = Icons.Default.WarningAmber,
                        message = state.message,
                        accentColor = SaytoColors.ErrorCrimson,
                        containerColor = SaytoColors.ErrorContainer
                    )
                }
                is OperationState.PermissionRequired -> {
                    NoticeBanner(
                        icon = Icons.Default.WarningAmber,
                        message = state.reason,
                        accentColor = SaytoColors.WarningAmber,
                        containerColor = SaytoColors.WarningContainer
                    )
                }
                is OperationState.Success -> {
                    val details = state.data
                    val ext = details.entry.extension.lowercase()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        KeyValueRow(strings.fileNameField, details.entry.name, monospaceValue = true)
                        KeyValueRow(strings.explorerCategoryLabel, strings.fileCategoryLabel(details.category))
                        KeyValueRow(strings.fileExtensionField, details.entry.extension.uppercase().ifBlank { "—" }, monospaceValue = true)
                        KeyValueRow(strings.fileSizeField, FormatUtils.formatFileSize(details.entry.sizeBytes))
                        if (details.entry.lastModifiedMillis > 0L) {
                            KeyValueRow(
                                strings.fileLastModifiedField,
                                FormatUtils.formatTimestamp(details.entry.lastModifiedMillis, isArabic)
                            )
                        }
                        KeyValueRow(strings.explorerPathLabel, details.relativePath, monospaceValue = true)
                        if (!details.headerHex.isNullOrBlank()) {
                            KeyValueRow(strings.explorerHeaderBytesLabel, details.headerHex, monospaceValue = true)
                        }
                        if (details.isImgArchiveV2 == true) {
                            NoticeBanner(
                                icon = Icons.Default.Archive,
                                message = strings.explorerImgV2Detected,
                                accentColor = SaytoColors.CyanBlue,
                                containerColor = SaytoColors.CyanBlueMuted
                            )
                        }

                        if (onLaunchInStudio != null && !details.entry.isDirectory) {
                            val launchActions: List<Pair<String, String>> = when (ext) {
                                "dff" -> listOf(
                                    strings.openInVehicleStudio to Routes.ROUTE_VEHICLE_STUDIO,
                                    strings.openInCharacterStudio to Routes.ROUTE_CHARACTER_STUDIO
                                )
                                "txd", "dds", "tga", "png", "jpg", "jpeg", "bmp", "webp" -> listOf(
                                    strings.openInTextureStudio to Routes.ROUTE_TEXTURE_STUDIO
                                )
                                "img" -> listOf(
                                    strings.openInArchiveManager to Routes.ROUTE_ARCHIVE_MANAGER
                                )
                                "wav", "mp3", "ogg", "m4a", "idx", "osw" -> listOf(
                                    strings.openInAudioStudio to Routes.ROUTE_AUDIO_STUDIO
                                )
                                else -> emptyList()
                            }
                            if (launchActions.isNotEmpty()) {
                                HorizontalDivider(color = SaytoColors.SubtleBlueGreyBorder)
                                launchActions.forEach { (label, route) ->
                                    Button(
                                        onClick = {
                                            onDismiss()
                                            onLaunchInStudio(
                                                details.entry.uriString,
                                                details.entry.name,
                                                ext,
                                                route
                                            )
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("explorer_launch_$route")
                                    ) {
                                        Text(label)
                                    }
                                }
                            }
                        }

                        if (details.textPreview != null) {
                            HorizontalDivider(color = SaytoColors.SubtleBlueGreyBorder)
                            Text(
                                text = strings.explorerTextPreviewTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            if (details.textTruncated) {
                                Text(
                                    text = strings.explorerTextTruncatedNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SaytoColors.WarningAmber
                                )
                            }
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = SaytoColors.DeepCharcoal,
                                border = BorderStroke(1.dp, SaytoColors.SubtleBlueGreyBorder)
                            ) {
                                Text(
                                    text = details.textPreview,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SaytoColors.PureWhite,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        } else {
                            HorizontalDivider(color = SaytoColors.SubtleBlueGreyBorder)
                            NoticeBanner(
                                icon = Icons.Default.Info,
                                message = strings.explorerBinaryMetadataOnlyNote,
                                accentColor = SaytoColors.InfoCyan,
                                containerColor = SaytoColors.InfoContainer
                            )
                        }
                    }
                }
                else -> Unit
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.closeLabel)
            }
        }
    )
}

private fun categoryVisual(category: GtaFileCategory): Pair<ImageVector, Color> = when (category) {
    GtaFileCategory.FOLDER -> Icons.Default.Folder to SaytoColors.ElectricBlueBright
    GtaFileCategory.MODEL_3D -> Icons.Default.ViewInAr to SaytoColors.CyanBlue
    GtaFileCategory.TEXTURE_DICTIONARY -> Icons.Default.Layers to SaytoColors.CyanBlue
    GtaFileCategory.IMAGE_TEXTURE -> Icons.Default.Image to SaytoColors.SuccessGreen
    GtaFileCategory.COLLISION -> Icons.Default.Shield to SaytoColors.WarningAmber
    GtaFileCategory.ARCHIVE -> Icons.Default.Archive to SaytoColors.ElectricBlueBright
    GtaFileCategory.ANIMATION -> Icons.Default.Animation to SaytoColors.CyanBlue
    GtaFileCategory.ITEM_DEFINITION,
    GtaFileCategory.MAP_PLACEMENT,
    GtaFileCategory.GAME_DATA,
    GtaFileCategory.CONFIG -> Icons.Default.Description to SaytoColors.SuccessGreen
    GtaFileCategory.AUDIO -> Icons.Default.AudioFile to SaytoColors.WarningAmber
    GtaFileCategory.OTHER -> Icons.AutoMirrored.Filled.InsertDriveFile to SaytoColors.SoftGrey
}
