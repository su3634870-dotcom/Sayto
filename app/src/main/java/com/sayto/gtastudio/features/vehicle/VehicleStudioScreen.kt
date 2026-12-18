package com.sayto.gtastudio.features.vehicle

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sayto.gtastudio.core.components.DffFramesAndDummiesPanel
import com.sayto.gtastudio.core.components.DffGeometrySelectorRow
import com.sayto.gtastudio.core.components.DffMaterialEditorPanel
import com.sayto.gtastudio.core.components.DffModelSummaryPanel
import com.sayto.gtastudio.core.components.DffTransformEditorPanel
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
import com.sayto.gtastudio.domain.models.AppLanguage
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.scene3d.DffViewportComposable

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VehicleStudioScreen(
    viewModel: VehicleStudioViewModel,
    launchCoordinator: StudioLaunchCoordinator? = null,
    onNavigateBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isArabic = strings.language == AppLanguage.ARABIC
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val recentVehicles by viewModel.recentVehicleModels.collectAsStateWithLifecycle()

    val pendingLaunch = launchCoordinator?.pendingLaunch?.collectAsStateWithLifecycle()?.value
    LaunchedEffect(pendingLaunch) {
        if (pendingLaunch != null && pendingLaunch.targetRoute == Routes.ROUTE_VEHICLE_STUDIO) {
            launchCoordinator.consumeForRoute(Routes.ROUTE_VEHICLE_STUDIO)?.let {
                viewModel.onVehicleFileSelected(it.uri)
            }
        }
    }

    val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.onVehicleFileSelected(uri)
    }
    val txdPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.onCompanionTxdSelected(uri)
    }
    val exportCreator = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) viewModel.exportModifiedDff(uri)
    }
    val replaceTxdTexPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.replaceSelectedTxdTextureWithImage(uri)
    }
    val decalPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.loadDecalOverlayImage(uri)
    }
    val exportTxdCreator = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) viewModel.exportCompanionTxd(uri)
    }
    val handlingPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.loadHandlingFromUri(uri)
    }
    val exportHandlingCreator = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) viewModel.exportHandlingCfg(uri)
    }

    val anyUnsaved = (uiState.editingSession?.hasUnsavedChanges == true) ||
        uiState.txdHasUnsavedChanges || uiState.handlingHasChanges

    Scaffold(
        modifier = modifier.testTag("vehicle_studio_screen"),
        containerColor = SaytoColors.DeepCharcoal,
        topBar = {
            Column {
                StudioModuleTopBar(
                    title = strings.vehicleStudioTitle,
                    subtitle = strings.vehicleStudioDesc,
                    onNavigateBack = onNavigateBack,
                    actions = {
                        if (anyUnsaved) {
                            StatusPill(
                                label = strings.unsavedChangesBadge,
                                foregroundColor = SaytoColors.WarningAmber,
                                backgroundColor = SaytoColors.WarningContainer
                            )
                        }
                    }
                )
                TabRow(
                    selectedTabIndex = uiState.activeTabIndex,
                    containerColor = SaytoColors.CharcoalElevated,
                    contentColor = SaytoColors.CyanBlue
                ) {
                    Tab(
                        selected = uiState.activeTabIndex == 0,
                        onClick = { viewModel.selectTab(0) },
                        text = { Text(if (isArabic) "الهيكل 3D" else "3D & Body") },
                        modifier = Modifier.testTag("vehicle_tab_3d")
                    )
                    Tab(
                        selected = uiState.activeTabIndex == 1,
                        onClick = { viewModel.selectTab(1) },
                        text = { Text(if (isArabic) "الطلاء والملصقات" else "Paint & Livery") },
                        modifier = Modifier.testTag("vehicle_tab_livery")
                    )
                    Tab(
                        selected = uiState.activeTabIndex == 2,
                        onClick = { viewModel.selectTab(2) },
                        text = { Text(if (isArabic) "الفيزياء" else "Handling.cfg") },
                        modifier = Modifier.testTag("vehicle_tab_handling")
                    )
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (uiState.loadState is OperationState.Loading ||
                uiState.exportState is OperationState.Loading ||
                uiState.txdExportState is OperationState.Loading ||
                uiState.handlingStatusState is OperationState.Loading
            ) {
                item {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            when (uiState.activeTabIndex) {
                0 -> {
                    item {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { modelPicker.launch(arrayOf("*/*")) },
                                modifier = Modifier.testTag("vehicle_import_model_button")
                            ) {
                                Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.importModel)
                            }

                            FilledTonalButton(
                                onClick = { txdPicker.launch(arrayOf("*/*")) },
                                modifier = Modifier.testTag("vehicle_load_txd_button")
                            ) {
                                Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.loadCompanionTxd)
                            }

                            val active = uiState.activeModel
                            OutlinedButton(
                                onClick = {
                                    val base = (active?.modelName ?: "vehicle.dff").substringBeforeLast('.')
                                    exportCreator.launch("${base}_edited.dff")
                                },
                                enabled = active != null && active.compatibility.isSupportedForEditing,
                                modifier = Modifier.testTag("vehicle_export_dff_button")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.exportValidatedDffLabel)
                            }
                        }
                    }

                    when (val exportState = uiState.exportState) {
                        is OperationState.Success -> item {
                            NoticeBanner(
                                icon = Icons.Default.CheckCircle,
                                message = strings.dffExportSuccess,
                                accentColor = SaytoColors.SuccessGreen,
                                containerColor = SaytoColors.SuccessContainer
                            )
                        }
                        is OperationState.Error -> item {
                            NoticeBanner(
                                icon = Icons.Default.WarningAmber,
                                message = exportState.message,
                                accentColor = SaytoColors.ErrorCrimson,
                                containerColor = SaytoColors.ErrorContainer
                            )
                        }
                        else -> Unit
                    }

                    item {
                        DffViewportComposable(
                            model = uiState.activeModel,
                            selectedGeometryIndex = uiState.selectedGeometryIndex,
                            emptyTitle = strings.noModelLoadedTitle,
                            emptyDescription = strings.noModelLoadedDesc
                        )
                    }

                    val selected = uiState.selectedFile
                    val model = uiState.activeModel
                    if (selected == null && model == null) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Default.DirectionsCar,
                                title = strings.noModelLoadedTitle,
                                description = strings.noModelLoadedDesc
                            )
                        }
                    } else {
                        if (uiState.loadState is OperationState.Unsupported) {
                            item {
                                NoticeBanner(
                                    icon = Icons.Default.WarningAmber,
                                    message = (uiState.loadState as OperationState.Unsupported).formatOrReason,
                                    accentColor = SaytoColors.WarningAmber,
                                    containerColor = SaytoColors.WarningContainer
                                )
                            }
                        } else if (uiState.loadState is OperationState.Error) {
                            item {
                                NoticeBanner(
                                    icon = Icons.Default.WarningAmber,
                                    message = (uiState.loadState as OperationState.Error).message,
                                    accentColor = SaytoColors.ErrorCrimson,
                                    containerColor = SaytoColors.ErrorContainer
                                )
                            }
                        }

                        if (selected != null) {
                            item {
                                WorkstationPanel {
                                    SectionHeader(title = strings.fileInfoPanelTitle, icon = Icons.Default.Info)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    KeyValueRow(strings.fileNameField, selected.fileName, monospaceValue = true)
                                    KeyValueRow(strings.fileExtensionField, selected.extension.uppercase(), monospaceValue = true)
                                    KeyValueRow(strings.fileSizeField, FormatUtils.formatFileSize(selected.sizeBytes))
                                    if (selected.lastModifiedMillis > 0L) {
                                        KeyValueRow(
                                            strings.fileLastModifiedField,
                                            FormatUtils.formatTimestamp(selected.lastModifiedMillis, isArabic)
                                        )
                                    }
                                    uiState.companionTxdDictionary?.let { dict ->
                                        KeyValueRow(
                                            "TXD (${uiState.companionTxd?.fileName ?: ""})",
                                            "${dict.textures.size} textures (${dict.libraryVersion})",
                                            monospaceValue = true
                                        )
                                    }
                                }
                            }
                        }

                        if (model != null) {
                            item {
                                DffModelSummaryPanel(
                                    model = model,
                                    companionTxdName = uiState.companionTxd?.fileName
                                )
                            }
                            item {
                                DffGeometrySelectorRow(
                                    model = model,
                                    selectedGeometryIndex = uiState.selectedGeometryIndex,
                                    onSelectGeometry = viewModel::selectGeometry,
                                    onToggleGeometryVisibility = viewModel::toggleGeometryVisibility,
                                    onShowAllGeometries = viewModel::showAllGeometries
                                )
                            }
                            item {
                                DffTransformEditorPanel(
                                    editingEnabled = model.compatibility.isSupportedForEditing,
                                    onTranslate = viewModel::translateSelectedGeometry,
                                    onRotate = viewModel::rotateSelectedGeometry,
                                    onScale = viewModel::scaleSelectedGeometry,
                                    onCenterModel = viewModel::centerModel,
                                    onResetModel = viewModel::resetModelToOriginal
                                )
                            }
                            item {
                                DffFramesAndDummiesPanel(
                                    model = model,
                                    editingEnabled = model.compatibility.isSupportedForEditing,
                                    onNudgeFrame = viewModel::nudgeFramePosition
                                )
                            }
                        }
                    }

                    item {
                        SectionHeader(title = strings.recentVehicleModels, icon = Icons.Default.History)
                    }
                    if (recentVehicles.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Default.History,
                                title = strings.recentVehicleModels,
                                description = strings.recentProjectsEmpty
                            )
                        }
                    } else {
                        items(recentVehicles, key = { it.id }) { proj ->
                            WorkstationPanel(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                                Column {
                                    Text(proj.name, style = MaterialTheme.typography.titleSmall)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        "${FormatUtils.formatFileSize(proj.sizeBytes)} • ${FormatUtils.formatTimestamp(proj.openedAtMillis, isArabic)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    val model = uiState.activeModel
                    if (model != null) {
                        item {
                            DffGeometrySelectorRow(
                                model = model,
                                selectedGeometryIndex = uiState.selectedGeometryIndex,
                                onSelectGeometry = viewModel::selectGeometry
                            )
                        }
                        item {
                            DffMaterialEditorPanel(
                                geometry = model.geometries.getOrNull(uiState.selectedGeometryIndex),
                                selectedMaterialIndex = uiState.selectedMaterialIndex,
                                editingEnabled = model.compatibility.isSupportedForEditing,
                                availableTxdTextureNames = uiState.companionTxdDictionary?.textures?.map { it.name }.orEmpty(),
                                onSelectMaterial = viewModel::selectMaterial,
                                onAssignColor = viewModel::assignMaterialColor,
                                onAssignTextureName = viewModel::assignTextureName
                            )
                        }
                    } else {
                        item {
                            NoticeBanner(
                                icon = Icons.Default.Info,
                                message = if (isArabic) "يمكنك تعديل TXD مباشرة هنا، أو فتح DFF من التبويب الأول لتعديل ألوان المواد."
                                else "You can edit the companion .txd here, or load a .dff in tab 1 to edit material colors & slots.",
                                accentColor = SaytoColors.CyanBlue,
                                containerColor = SaytoColors.CharcoalElevated
                            )
                        }
                    }

                    item {
                        VehicleLiveryPanel(
                            isArabic = isArabic,
                            txdDictionary = uiState.companionTxdDictionary,
                            selectedTextureIndex = uiState.selectedTxdTextureIndex,
                            previewBitmap = uiState.txdPreviewBitmap,
                            loadedDecalName = uiState.loadedDecalName,
                            decalPlacement = uiState.decalPlacement,
                            hasUnsavedTxd = uiState.txdHasUnsavedChanges,
                            exportState = uiState.txdExportState,
                            onPickCompanionTxd = { txdPicker.launch(arrayOf("*/*")) },
                            onSelectTxdTexture = viewModel::selectTxdTexture,
                            onReplaceSelectedTextureImage = { replaceTxdTexPicker.launch(arrayOf("image/*", "*/*")) },
                            onPickDecalOverlayImage = { decalPicker.launch(arrayOf("image/*", "*/*")) },
                            onUpdateDecalPlacement = viewModel::updateDecalPlacement,
                            onApplyDecalOverlay = viewModel::applyDecalOverlayToSelectedTxdTexture,
                            onExportTxd = {
                                val base = (uiState.companionTxd?.fileName ?: "vehicle.txd").substringBeforeLast('.')
                                exportTxdCreator.launch("${base}_edited.txd")
                            }
                        )
                    }
                }

                2 -> {
                    item {
                        HandlingEditorPanel(
                            isArabic = isArabic,
                            document = uiState.handlingDocument,
                            fileName = uiState.handlingFileName,
                            searchQuery = uiState.handlingSearchQuery,
                            filteredEntries = uiState.filteredHandlingEntries,
                            selectedEntry = uiState.selectedHandling,
                            warnings = uiState.handlingWarnings,
                            hasChanges = uiState.handlingHasChanges,
                            statusState = uiState.handlingStatusState,
                            onLoadFromWorkspace = viewModel::loadHandlingFromWorkspace,
                            onPickHandlingFile = { handlingPicker.launch(arrayOf("*/*")) },
                            onExportHandlingFile = { exportHandlingCreator.launch("handling.cfg") },
                            onSearchQueryChange = viewModel::updateHandlingSearch,
                            onSelectEntry = viewModel::selectHandlingEntry,
                            onUpdateEntry = viewModel::updateSelectedHandling,
                            onApplyPreset = viewModel::applyHandlingPreset
                        )
                    }
                }
            }
        }
    }
}
