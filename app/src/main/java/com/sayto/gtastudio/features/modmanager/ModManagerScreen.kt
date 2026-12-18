package com.sayto.gtastudio.features.modmanager

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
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
import com.sayto.gtastudio.core.components.StudioModuleTopBar
import com.sayto.gtastudio.core.components.WorkstationPanel
import com.sayto.gtastudio.core.localization.LocalAppStrings
import com.sayto.gtastudio.core.navigation.Routes
import com.sayto.gtastudio.core.navigation.StudioLaunchCoordinator
import com.sayto.gtastudio.core.theme.SaytoColors
import com.sayto.gtastudio.domain.models.OperationState

@Composable
fun ModManagerScreen(
    viewModel: ModManagerViewModel,
    launchCoordinator: StudioLaunchCoordinator? = null,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)
    val strings = LocalAppStrings.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val pendingLaunch = launchCoordinator?.pendingLaunch?.collectAsStateWithLifecycle()?.value
    LaunchedEffect(pendingLaunch) {
        if (pendingLaunch != null && pendingLaunch.targetRoute == Routes.ROUTE_MOD_MANAGER) {
            launchCoordinator.consumeForRoute(Routes.ROUTE_MOD_MANAGER)?.let {
                viewModel.importPendingStudioFile(it.uri, it.fileName)
            }
        }
    }

    val zipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importZipUri(uri)
    }

    val filesPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importDocumentUris(uris)
    }

    val sourceFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) viewModel.onModSourceFolderSelected(uri)
    }

    val destinationPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) viewModel.onManualDestinationSelected(uri)
    }

    Scaffold(
        modifier = modifier.testTag("mod_manager_screen"),
        containerColor = SaytoColors.DeepCharcoal,
        topBar = {
            StudioModuleTopBar(
                title = strings.modManagerTitle,
                subtitle = strings.modManagerDesc,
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
            item {
                val tabs = listOf(
                    ModManagerTab.IMPORT_ANALYZE to strings.modTabImportAnalyze,
                    ModManagerTab.PREVIEW_INSTALL to strings.modTabPreviewInstall,
                    ModManagerTab.VEHICLE_ASSISTANT to strings.modTabVehicleAssistant,
                    ModManagerTab.LIBRARY_HISTORY to strings.modTabLibraryHistory
                )
                ScrollableTabRow(
                    selectedTabIndex = tabs.indexOfFirst { it.first == uiState.activeTab }.coerceAtLeast(0),
                    containerColor = SaytoColors.CharcoalElevated,
                    contentColor = SaytoColors.CyanBlue,
                    edgePadding = 4.dp
                ) {
                    tabs.forEach { (tab, label) ->
                        Tab(
                            selected = uiState.activeTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                            text = { Text(label) },
                            modifier = Modifier.testTag("mod_tab_${tab.name.lowercase()}")
                        )
                    }
                }
            }

            if (uiState.operationState is OperationState.Loading) {
                item {
                    WorkstationPanel {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = uiState.installProgress?.stageLabel
                                    ?: (uiState.operationState as OperationState.Loading).message
                                    ?: "...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = { viewModel.cancelActiveOperation() },
                                modifier = Modifier.testTag("mod_cancel_operation_button")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.modCancelOperationButton)
                            }
                        }
                    }
                }
            } else if (uiState.operationState is OperationState.Error) {
                item {
                    NoticeBanner(
                        icon = Icons.Default.WarningAmber,
                        message = (uiState.operationState as OperationState.Error).message,
                        accentColor = SaytoColors.ErrorCrimson,
                        containerColor = SaytoColors.ErrorContainer
                    )
                }
            } else if (uiState.operationState is OperationState.PermissionRequired) {
                item {
                    NoticeBanner(
                        icon = Icons.Default.WarningAmber,
                        message = (uiState.operationState as OperationState.PermissionRequired).reason,
                        accentColor = SaytoColors.WarningAmber,
                        containerColor = SaytoColors.WarningContainer
                    )
                }
            }

            item {
                when (uiState.activeTab) {
                    ModManagerTab.IMPORT_ANALYZE -> ImportAndAnalysisContent(
                        uiState = uiState,
                        strings = strings,
                        onImportZip = { zipPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*")) },
                        onImportFiles = { filesPicker.launch(arrayOf("*/*")) },
                        onBrowseFolder = { sourceFolderPicker.launch(null) },
                        onClearBatch = { viewModel.clearActiveBatch() },
                        onGoToPreview = { viewModel.selectTab(ModManagerTab.PREVIEW_INSTALL) },
                        onGoToVehicles = { viewModel.selectTab(ModManagerTab.VEHICLE_ASSISTANT) }
                    )

                    ModManagerTab.PREVIEW_INSTALL -> PreviewAndInstallContent(
                        uiState = uiState,
                        strings = strings,
                        onSetInstallMethod = viewModel::setInstallMethod,
                        onPickManualDestination = { destinationPicker.launch(null) },
                        onToggleIncludeFile = viewModel::toggleFileIncluded,
                        onSetFileRoute = viewModel::setFileRoute,
                        onSetConflictResolution = viewModel::setConflictResolution,
                        onResolveAllConflicts = viewModel::resolveAllConflicts,
                        onExecuteInstall = viewModel::executeInstallation
                    )

                    ModManagerTab.VEHICLE_ASSISTANT -> VehicleAssistantContent(
                        uiState = uiState,
                        strings = strings,
                        onConfirmSlot = viewModel::confirmVehicleSlot
                    )

                    ModManagerTab.LIBRARY_HISTORY -> LibraryAndHistoryContent(
                        uiState = uiState,
                        strings = strings,
                        onSearchChange = viewModel::updateLibrarySearch,
                        onCategoryFilter = viewModel::updateCategoryFilter,
                        onStatusFilter = viewModel::updateHistoryStatusFilter,
                        onToggleSort = viewModel::toggleSortOrder,
                        onDeleteLibraryEntry = viewModel::deleteLibraryEntry,
                        onClearHistory = viewModel::clearInstallHistory
                    )
                }
            }
        }
    }
}
