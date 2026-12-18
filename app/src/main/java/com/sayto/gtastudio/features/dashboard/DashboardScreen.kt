package com.sayto.gtastudio.features.dashboard

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Workspaces
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.sayto.gtastudio.core.components.SaytoBrandHeroCard
import com.sayto.gtastudio.core.components.SaytoBrandingShowcaseDialog
import com.sayto.gtastudio.core.components.SaytoLogoMark
import com.sayto.gtastudio.core.components.SectionHeader
import com.sayto.gtastudio.core.components.StatusPill
import com.sayto.gtastudio.core.components.WorkstationPanel
import com.sayto.gtastudio.core.localization.LocalAppStrings
import com.sayto.gtastudio.core.navigation.Routes
import com.sayto.gtastudio.core.theme.SaytoColors
import com.sayto.gtastudio.core.utilities.FormatUtils
import com.sayto.gtastudio.domain.models.ActivityStatus
import com.sayto.gtastudio.domain.models.AppLanguage
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.RecentActivityItem
import com.sayto.gtastudio.domain.models.RecentProjectEntry
import com.sayto.gtastudio.domain.models.StudioModule
import com.sayto.gtastudio.domain.models.WorkspaceInfo
import com.sayto.gtastudio.domain.models.WorkspaceStatus

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    compactCards: Boolean,
    onOpenModule: (StudioModule) -> Unit,
    onOpenExplorer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenRoute: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isArabic = strings.language == AppLanguage.ARABIC
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val recentActivities by viewModel.recentActivities.collectAsStateWithLifecycle()
    val recentProjects by viewModel.recentProjects.collectAsStateWithLifecycle()
    var showBrandingShowcase by remember { mutableStateOf(false) }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.onWorkspaceFolderSelected(uri)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("dashboard_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // HEADER
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    SaytoLogoMark(size = 42.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = strings.appTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            StatusPill(
                                label = strings.versionTag,
                                foregroundColor = SaytoColors.CyanBlue,
                                backgroundColor = SaytoColors.CyanBlueMuted
                            )
                        }
                        Text(
                            text = strings.appSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenDiagnostics,
                        modifier = Modifier.testTag("dashboard_diagnostics_shortcut")
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = strings.diagnosticsTitle,
                            tint = SaytoColors.CyanBlue
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("dashboard_settings_shortcut")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = strings.settingsTitle,
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // BRAND HERO BANNER (Image 1 Artwork)
        item {
            SaytoBrandHeroCard(
                isArabic = isArabic,
                onOpenShowcase = { showBrandingShowcase = true }
            )
        }

        // WORKSPACE STATUS
        item {
            WorkspaceStatusCard(
                workspace = uiState.workspace,
                operationState = uiState.workspaceOperationState,
                onSelectFolder = { folderPickerLauncher.launch(null) },
                onBrowseFolder = onOpenExplorer,
                onVerifyFolder = { viewModel.refreshWorkspaceStatus() },
                onRemoveFolder = { viewModel.removeWorkspace() }
            )
        }

        // GAME INFORMATION CARD
        if (uiState.workspace.status != WorkspaceStatus.NO_FOLDER_SELECTED) {
            item {
                GameInfoCard(
                    workspace = uiState.workspace,
                    isArabic = isArabic
                )
            }
        }

        // QUICK ACTIONS
        item {
            WorkstationPanel {
                SectionHeader(
                    title = strings.quickActionsTitle,
                    icon = Icons.Default.Extension
                )
                Spacer(modifier = Modifier.height(12.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { folderPickerLauncher.launch(null) },
                        modifier = Modifier.testTag("quick_action_select_folder")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CreateNewFolder,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.selectGameFolder)
                    }

                    FilledTonalButton(
                        onClick = onOpenExplorer,
                        modifier = Modifier.testTag("quick_action_browse_files")
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.browseGameFiles)
                    }

                    OutlinedButton(
                        onClick = { onOpenModule(StudioModule.ARCHIVE) },
                        modifier = Modifier.testTag("quick_action_archive_manager")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Archive,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.openArchiveManager)
                    }

                    OutlinedButton(
                        onClick = { viewModel.setRecentProjectsDialogVisible(true) },
                        modifier = Modifier.testTag("quick_action_recent_projects")
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.openRecentProjects)
                    }

                    FilledTonalButton(
                        onClick = { onOpenRoute(Routes.ROUTE_VEHICLE_TRANSFER) },
                        modifier = Modifier.testTag("quick_action_vehicle_transfer")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "نقل المركبات" else "Vehicle Transfer")
                    }

                    FilledTonalButton(
                        onClick = { onOpenRoute(Routes.ROUTE_WORLD_STUDIO) },
                        modifier = Modifier.testTag("quick_action_world_studio")
                    ) {
                        Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "استوديو العالم" else "World Studio")
                    }

                    OutlinedButton(
                        onClick = { onOpenRoute(Routes.ROUTE_ASSET_BROWSER) },
                        modifier = Modifier.testTag("quick_action_asset_browser")
                    ) {
                        Icon(Icons.Default.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "مستعرض الأصول" else "Assets")
                    }

                    OutlinedButton(
                        onClick = { onOpenRoute(Routes.ROUTE_PROJECT_MANAGER) },
                        modifier = Modifier.testTag("quick_action_projects")
                    ) {
                        Icon(Icons.Default.Workspaces, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "المشاريع" else "Projects")
                    }

                    OutlinedButton(
                        onClick = { onOpenRoute(Routes.ROUTE_BATCH_EDITOR) },
                        modifier = Modifier.testTag("quick_action_batch")
                    ) {
                        Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "دفعة" else "Batch")
                    }

                    OutlinedButton(
                        onClick = { onOpenRoute(Routes.ROUTE_EXPORT_CENTER) },
                        modifier = Modifier.testTag("quick_action_export")
                    ) {
                        Icon(Icons.Default.Publish, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "التصدير 5-Tier" else "Export")
                    }
                }
            }
        }

        // MAIN MODULE GRID (6 cards)
        item {
            SectionHeader(
                title = strings.modulesGridTitle,
                icon = Icons.Default.DirectionsCar
            )
        }

        val moduleCards = listOf(
            ModuleCardMeta(
                module = StudioModule.VEHICLE,
                icon = Icons.Default.DirectionsCar,
                title = strings.vehicleStudioTitle,
                description = strings.vehicleStudioDesc,
                testTag = "module_card_vehicle"
            ),
            ModuleCardMeta(
                module = StudioModule.CHARACTER,
                icon = Icons.Default.Person,
                title = strings.characterStudioTitle,
                description = strings.characterStudioDesc,
                testTag = "module_card_character"
            ),
            ModuleCardMeta(
                module = StudioModule.TEXTURE,
                icon = Icons.Default.Image,
                title = strings.textureStudioTitle,
                description = strings.textureStudioDesc,
                testTag = "module_card_texture"
            ),
            ModuleCardMeta(
                module = StudioModule.AUDIO,
                icon = Icons.Default.GraphicEq,
                title = strings.audioStudioTitle,
                description = strings.audioStudioDesc,
                testTag = "module_card_audio"
            ),
            ModuleCardMeta(
                module = StudioModule.ARCHIVE,
                icon = Icons.Default.Archive,
                title = strings.archiveManagerTitle,
                description = strings.archiveManagerDesc,
                testTag = "module_card_archive"
            ),
            ModuleCardMeta(
                module = StudioModule.MOD_MANAGER,
                icon = Icons.Default.Extension,
                title = strings.modManagerTitle,
                description = strings.modManagerDesc,
                testTag = "module_card_mod_manager"
            )
        )

        items(moduleCards.chunked(2)) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { card ->
                    ModuleGridCard(
                        meta = card,
                        compact = compactCards,
                        openLabel = strings.openModule,
                        onClick = { onOpenModule(card.module) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        // RECENT ACTIVITY
        item {
            SectionHeader(
                title = strings.recentActivityTitle,
                icon = Icons.Default.History
            )
        }

        if (recentActivities.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Default.History,
                    title = strings.recentActivityTitle,
                    description = strings.recentActivityEmpty
                )
            }
        } else {
            items(recentActivities.take(10), key = { it.id }) { item ->
                RecentActivityRow(item = item, isArabic = isArabic)
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }

    if (showBrandingShowcase) {
        SaytoBrandingShowcaseDialog(
            isArabic = isArabic,
            onDismiss = { showBrandingShowcase = false }
        )
    }

    if (uiState.showRecentProjectsDialog) {
        RecentProjectsDialog(
            projects = recentProjects,
            isArabic = isArabic,
            onDismiss = { viewModel.setRecentProjectsDialogVisible(false) },
            onSelectModule = { module ->
                viewModel.setRecentProjectsDialogVisible(false)
                onOpenModule(module)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkspaceStatusCard(
    workspace: WorkspaceInfo,
    operationState: OperationState<WorkspaceInfo>,
    onSelectFolder: () -> Unit,
    onBrowseFolder: () -> Unit,
    onVerifyFolder: () -> Unit,
    onRemoveFolder: () -> Unit
) {
    val strings = LocalAppStrings.current
    val (statusColor, statusBg, statusIcon) = when (workspace.status) {
        WorkspaceStatus.FOLDER_SELECTED ->
            Triple(SaytoColors.SuccessGreen, SaytoColors.SuccessContainer, Icons.Default.CheckCircle)
        WorkspaceStatus.NO_FOLDER_SELECTED ->
            Triple(SaytoColors.CyanBlue, SaytoColors.CyanBlueMuted, Icons.Default.FolderOpen)
        WorkspaceStatus.ACCESS_UNAVAILABLE ->
            Triple(SaytoColors.ErrorCrimson, SaytoColors.ErrorContainer, Icons.Default.ErrorOutline)
        WorkspaceStatus.REQUIRES_VERIFICATION ->
            Triple(SaytoColors.WarningAmber, SaytoColors.WarningContainer, Icons.Default.WarningAmber)
    }

    WorkstationPanel(
        borderColor = statusColor.copy(alpha = 0.55f),
        modifier = Modifier.testTag("workspace_status_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = statusIcon,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = strings.workspaceStatusTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            StatusPill(
                label = strings.workspaceStatusLabel(workspace.status),
                foregroundColor = statusColor,
                backgroundColor = statusBg
            )
        }

        if (operationState is OperationState.Loading) {
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary
            )
        }

        if (!workspace.errorReason.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            NoticeBanner(
                icon = Icons.Default.WarningAmber,
                message = workspace.errorReason,
                accentColor = SaytoColors.ErrorCrimson,
                containerColor = SaytoColors.ErrorContainer
            )
        } else if (operationState is OperationState.Error) {
            Spacer(modifier = Modifier.height(10.dp))
            NoticeBanner(
                icon = Icons.Default.ErrorOutline,
                message = operationState.message,
                accentColor = SaytoColors.ErrorCrimson,
                containerColor = SaytoColors.ErrorContainer
            )
        } else if (operationState is OperationState.PermissionRequired) {
            Spacer(modifier = Modifier.height(10.dp))
            NoticeBanner(
                icon = Icons.Default.WarningAmber,
                message = operationState.reason,
                accentColor = SaytoColors.WarningAmber,
                containerColor = SaytoColors.WarningContainer
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = strings.safRestrictionNote,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(12.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onSelectFolder,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.testTag("select_game_folder_button")
            ) {
                Icon(
                    imageVector = Icons.Default.CreateNewFolder,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (workspace.status == WorkspaceStatus.NO_FOLDER_SELECTED) {
                        strings.selectGameFolder
                    } else {
                        strings.changeFolder
                    }
                )
            }

            if (workspace.status == WorkspaceStatus.FOLDER_SELECTED) {
                FilledTonalButton(
                    onClick = onBrowseFolder,
                    modifier = Modifier.testTag("reopen_folder_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.reopenFolder)
                }
            }

            if (workspace.status != WorkspaceStatus.NO_FOLDER_SELECTED) {
                OutlinedButton(
                    onClick = onVerifyFolder,
                    modifier = Modifier.testTag("verify_workspace_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.verifyWorkspace)
                }

                OutlinedButton(
                    onClick = onRemoveFolder,
                    modifier = Modifier.testTag("remove_workspace_button")
                ) {
                    Text(
                        text = strings.removeWorkspace,
                        color = SaytoColors.ErrorCrimson
                    )
                }
            }
        }
    }
}

@Composable
private fun GameInfoCard(
    workspace: WorkspaceInfo,
    isArabic: Boolean
) {
    val strings = LocalAppStrings.current
    val analysis = workspace.analysis

    WorkstationPanel(modifier = Modifier.testTag("game_info_card")) {
        SectionHeader(
            title = strings.gameInfoTitle,
            icon = Icons.Default.Info
        )
        Spacer(modifier = Modifier.height(10.dp))

        KeyValueRow(
            label = strings.folderNameLabel,
            value = workspace.folderName ?: "—",
            monospaceValue = true
        )

        val accessText = when {
            workspace.status != WorkspaceStatus.FOLDER_SELECTED -> strings.noAccessLabel
            workspace.hasPersistedWritePermission -> strings.readWriteLabel
            else -> strings.readOnlyLabel
        }
        val accessColor = when {
            workspace.status != WorkspaceStatus.FOLDER_SELECTED -> SaytoColors.ErrorCrimson
            workspace.hasPersistedWritePermission -> SaytoColors.SuccessGreen
            else -> SaytoColors.WarningAmber
        }
        KeyValueRow(
            label = strings.accessStatusLabel,
            value = accessText,
            valueColor = accessColor
        )

        if (analysis == null || !analysis.isAnalyzed) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = strings.notAnalyzedMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            KeyValueRow(
                label = strings.detectedPackageLabel,
                value = analysis.detectedPackage.packageId ?: strings.packageUnknown,
                monospaceValue = analysis.detectedPackage.packageId != null
            )
            KeyValueRow(
                label = strings.detectedFilesLabel,
                value = strings.foldersCountFormat(
                    analysis.detectedFolderCount,
                    analysis.detectedFileCount
                )
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (analysis.hasModLoaderDirectory) {
                    strings.modLoaderDetected
                } else {
                    strings.modLoaderNotDetected
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (analysis.hasModLoaderDirectory) {
                    SaytoColors.SuccessGreen
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            if (analysis.detectedConfigFiles.isNotEmpty() || analysis.detectedArchiveFiles.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                val combined = (analysis.detectedArchiveFiles + analysis.detectedConfigFiles)
                    .take(6)
                    .joinToString(", ")
                Text(
                    text = combined,
                    style = MaterialTheme.typography.labelSmall,
                    color = SaytoColors.CyanBlue
                )
            }
            if (workspace.lastVerifiedMillis != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = FormatUtils.formatTimestamp(workspace.lastVerifiedMillis, isArabic),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private data class ModuleCardMeta(
    val module: StudioModule,
    val icon: ImageVector,
    val title: String,
    val description: String,
    val testTag: String
)

@Composable
private fun ModuleGridCard(
    meta: ModuleCardMeta,
    compact: Boolean,
    openLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.testTag(meta.testTag),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, SaytoColors.SubtleBlueGreyBorder)
    ) {
        Column(
            modifier = Modifier.padding(if (compact) 12.dp else 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = SaytoColors.ElectricBlueMuted
                ) {
                    Box(
                        modifier = Modifier.padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = meta.icon,
                            contentDescription = null,
                            tint = SaytoColors.CyanBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = openLabel,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = meta.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!compact) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = meta.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = openLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

@Composable
private fun RecentActivityRow(
    item: RecentActivityItem,
    isArabic: Boolean
) {
    val strings = LocalAppStrings.current
    val (color, bg) = when (item.status) {
        ActivityStatus.SUCCESS -> SaytoColors.SuccessGreen to SaytoColors.SuccessContainer
        ActivityStatus.INFO -> SaytoColors.CyanBlue to SaytoColors.CyanBlueMuted
        ActivityStatus.WARNING -> SaytoColors.WarningAmber to SaytoColors.WarningContainer
        ActivityStatus.ERROR -> SaytoColors.ErrorCrimson to SaytoColors.ErrorContainer
        ActivityStatus.AWAITING_ENGINE -> SaytoColors.ElectricBlueBright to SaytoColors.ElectricBlueMuted
    }
    WorkstationPanel(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.activityActionLabel(item.actionKey),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.targetName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = FormatUtils.formatTimestamp(item.timestampMillis, isArabic),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            StatusPill(
                label = strings.activityStatusLabel(item.status),
                foregroundColor = color,
                backgroundColor = bg
            )
        }
    }
}

@Composable
private fun RecentProjectsDialog(
    projects: List<RecentProjectEntry>,
    isArabic: Boolean,
    onDismiss: () -> Unit,
    onSelectModule: (StudioModule) -> Unit
) {
    val strings = LocalAppStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        title = {
            Text(
                text = strings.openRecentProjects,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            if (projects.isEmpty()) {
                Text(
                    text = strings.recentProjectsEmpty,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(projects, key = { it.id }) { proj ->
                        Surface(
                            onClick = { onSelectModule(proj.module) },
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, SaytoColors.SubtleBlueGreyBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = proj.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${strings.moduleTitle(proj.module)} • ${FormatUtils.formatFileSize(proj.sizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = FormatUtils.formatTimestamp(proj.openedAtMillis, isArabic),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        HorizontalDivider(color = Color.Transparent)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.closeLabel)
            }
        }
    )
}
