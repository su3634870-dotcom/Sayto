package com.sayto.gtastudio.features.character

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sayto.gtastudio.core.components.DffGeometrySelectorRow
import com.sayto.gtastudio.core.components.DffMaterialEditorPanel
import com.sayto.gtastudio.core.components.DffModelSummaryPanel
import com.sayto.gtastudio.core.components.DffTransformEditorPanel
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
import com.sayto.gtastudio.domain.models.CharacterFileStatus
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.scene3d.DffViewportComposable

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CharacterStudioScreen(
    viewModel: CharacterStudioViewModel,
    launchCoordinator: StudioLaunchCoordinator? = null,
    onSendToModManager: ((String, String) -> Unit)? = null,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)
    val strings = LocalAppStrings.current
    val isArabic = strings.language == AppLanguage.ARABIC
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val pendingLaunch = launchCoordinator?.pendingLaunch?.collectAsStateWithLifecycle()?.value
    LaunchedEffect(pendingLaunch) {
        if (pendingLaunch != null && pendingLaunch.targetRoute == Routes.ROUTE_CHARACTER_STUDIO) {
            launchCoordinator.consumeForRoute(Routes.ROUTE_CHARACTER_STUDIO)?.let {
                viewModel.onCharacterFileSelected(it.uri)
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.onCharacterFileSelected(uri)
    }
    val txdPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.onCompanionTxdSelected(uri)
    }
    val skinImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.replaceSkinTextureWithImage(uri)
    }
    val exportCreator = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) viewModel.exportModifiedDff(uri)
    }
    val exportTxdCreator = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) viewModel.exportCompanionTxd(uri)
    }

    val (statusFg, statusBg) = when (uiState.fileStatus) {
        CharacterFileStatus.NO_CHARACTER_LOADED -> SaytoColors.CyanBlue to SaytoColors.CyanBlueMuted
        CharacterFileStatus.FILE_SELECTED -> SaytoColors.ElectricBlueBright to SaytoColors.ElectricBlueMuted
        CharacterFileStatus.MODEL_PARSED -> SaytoColors.SuccessGreen to SaytoColors.SuccessContainer
        CharacterFileStatus.FORMAT_UNSUPPORTED -> SaytoColors.ErrorCrimson to SaytoColors.ErrorContainer
        CharacterFileStatus.RENDERING_UNAVAILABLE -> SaytoColors.WarningAmber to SaytoColors.WarningContainer
    }

    Scaffold(
        modifier = modifier.testTag("character_studio_screen"),
        containerColor = SaytoColors.DeepCharcoal,
        topBar = {
            StudioModuleTopBar(
                title = strings.characterStudioTitle,
                subtitle = strings.characterStudioDesc,
                onNavigateBack = onNavigateBack,
                actions = {
                    if (uiState.editingSession?.hasUnsavedChanges == true || uiState.txdHasUnsavedChanges) {
                        StatusPill(
                            label = strings.unsavedChangesBadge,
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
            if (uiState.exportState is OperationState.Loading || uiState.txdExportState is OperationState.Loading) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }

            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { filePicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.testTag("character_select_file_button")
                    ) {
                        Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.selectCharacterFile)
                    }

                    FilledTonalButton(
                        onClick = { txdPicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.testTag("character_load_txd_button")
                    ) {
                        Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.loadCompanionTxd)
                    }

                    val model = uiState.activeModel
                    OutlinedButton(
                        onClick = {
                            val base = (model?.modelName ?: "character.dff").substringBeforeLast('.')
                            exportCreator.launch("${base}_edited.dff")
                        },
                        enabled = model != null && model.compatibility.isSupportedForEditing
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.exportValidatedDffLabel)
                    }

                    StatusPill(
                        label = strings.characterStatusLabel(uiState.fileStatus),
                        foregroundColor = statusFg,
                        backgroundColor = statusBg
                    )

                    val selectedMeta = uiState.selectedFile
                    if (selectedMeta != null && onSendToModManager != null &&
                        (selectedMeta.extension.equals("dff", ignoreCase = true) || selectedMeta.extension.equals("ifp", ignoreCase = true))
                    ) {
                        OutlinedButton(
                            onClick = { onSendToModManager(selectedMeta.uriString, selectedMeta.fileName) },
                            modifier = Modifier.testTag("character_send_to_mod_manager")
                        ) {
                            Text(strings.sendToModManagerAction)
                        }
                    }
                }
            }

            if (uiState.exportState is OperationState.Success) {
                item {
                    NoticeBanner(
                        icon = Icons.Default.CheckCircle,
                        message = strings.dffExportSuccess,
                        accentColor = SaytoColors.SuccessGreen,
                        containerColor = SaytoColors.SuccessContainer
                    )
                }
            } else if (uiState.exportState is OperationState.Error) {
                item {
                    NoticeBanner(
                        icon = Icons.Default.WarningAmber,
                        message = (uiState.exportState as OperationState.Error).message,
                        accentColor = SaytoColors.ErrorCrimson,
                        containerColor = SaytoColors.ErrorContainer
                    )
                }
            }

            item {
                DffViewportComposable(
                    model = uiState.activeModel,
                    selectedGeometryIndex = uiState.selectedGeometryIndex,
                    emptyTitle = strings.characterStatusNoLoaded,
                    emptyDescription = strings.characterStage3RigNote
                )
            }

            val file = uiState.selectedFile
            val model = uiState.activeModel
            if (file != null) {
                item {
                    WorkstationPanel {
                        SectionHeader(title = strings.characterSidePanelTitle, icon = Icons.Default.Person)
                        Spacer(modifier = Modifier.height(8.dp))
                        KeyValueRow(strings.fileNameField, file.fileName, monospaceValue = true)
                        KeyValueRow(strings.fileExtensionField, file.extension.uppercase(), monospaceValue = true)
                        KeyValueRow(strings.fileSizeField, FormatUtils.formatFileSize(file.sizeBytes))
                        uiState.ifpSummary?.let { ifp ->
                            KeyValueRow("Animation Container", ifp.signature, monospaceValue = true)
                            KeyValueRow("Clip Count", ifp.animationCount.toString(), monospaceValue = true)
                            ifp.internalName?.let { KeyValueRow("Internal Pack", it, monospaceValue = true) }
                        }
                        if (uiState.statusDetail.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = uiState.statusDetail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Companion Skin TXD Editor
            val skinTxd = uiState.companionTxdDictionary
            if (skinTxd != null) {
                item {
                    WorkstationPanel {
                        SectionHeader(
                            title = if (isArabic) "قوام السكن المرافق (${uiState.companionTxd?.fileName ?: "skin.txd"})" else "Companion Skin TXD (${uiState.companionTxd?.fileName ?: "skin.txd"})",
                            icon = Icons.Default.Layers
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            skinTxd.textures.forEachIndexed { idx, tex ->
                                FilterChip(
                                    selected = idx == uiState.selectedTxdTextureIndex,
                                    onClick = { viewModel.selectTxdTexture(idx) },
                                    label = { Text("${tex.name} (${tex.width}×${tex.height})") }
                                )
                            }
                        }
                        uiState.txdPreviewBitmap?.let { bmp ->
                            Spacer(modifier = Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SaytoColors.CharcoalElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Character skin texture preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = { skinImagePicker.launch(arrayOf("image/*", "*/*")) }) {
                                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isArabic) "استبدال خامة السكن" else "Replace Skin Texture")
                            }
                            OutlinedButton(
                                onClick = {
                                    val base = (uiState.companionTxd?.fileName ?: "skin.txd").substringBeforeLast('.')
                                    exportTxdCreator.launch("${base}_edited.txd")
                                }
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isArabic) "تصدير TXD" else if (uiState.txdHasUnsavedChanges) "Export TXD*" else "Export TXD")
                            }
                        }
                        if (uiState.txdExportState is OperationState.Success) {
                            Spacer(modifier = Modifier.height(6.dp))
                            NoticeBanner(
                                icon = Icons.Default.CheckCircle,
                                message = if (isArabic) "تم تصدير TXD بنجاح" else "Exported ${(uiState.txdExportState as OperationState.Success).data}",
                                accentColor = SaytoColors.SuccessGreen,
                                containerColor = SaytoColors.SuccessContainer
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

                // Frame / HAnim Bone / SkinPLG inspection panel
                item {
                    WorkstationPanel {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionHeader(
                                title = strings.framesHierarchyTitle,
                                icon = Icons.Default.AccessibilityNew,
                                modifier = Modifier.weight(1f)
                            )
                            if (model.compatibility.hasSkinning) {
                                StatusPill(
                                    label = strings.skinningBadge,
                                    foregroundColor = SaytoColors.CyanBlue,
                                    backgroundColor = SaytoColors.CyanBlueMuted
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        NoticeBanner(
                            icon = Icons.Default.Info,
                            message = strings.characterStage3RigNote,
                            accentColor = SaytoColors.CyanBlue,
                            containerColor = SaytoColors.CyanBlueMuted
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val skinnedGeom = model.geometries.firstOrNull { it.hasSkinPlg }
                        if (skinnedGeom != null) {
                            KeyValueRow(
                                "SkinPLG Bones",
                                (skinnedGeom.skinBoneCount ?: 0).toString(),
                                monospaceValue = true
                            )
                        }
                        model.frames.take(28).forEachIndexed { idx, frame ->
                            val boneTag = frame.hAnimBoneId?.let { " • Bone #$it" } ?: ""
                            val indent = if (frame.parentIndex >= 0) "└ " else ""
                            KeyValueRow(
                                label = "$indent#${idx} (p:${frame.parentIndex})",
                                value = "${frame.name ?: "unnamed"}$boneTag",
                                monospaceValue = true
                            )
                        }
                        if (model.frames.size > 28) {
                            Text(
                                text = "+${model.frames.size - 28} more frames",
                                style = MaterialTheme.typography.labelSmall,
                                color = SaytoColors.SoftGrey
                            )
                        }
                    }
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
                    DffMaterialEditorPanel(
                        geometry = model.geometries.getOrNull(uiState.selectedGeometryIndex),
                        selectedMaterialIndex = uiState.selectedMaterialIndex,
                        editingEnabled = model.compatibility.isSupportedForEditing,
                        availableTxdTextureNames = skinTxd?.textures?.map { it.name }.orEmpty(),
                        onSelectMaterial = viewModel::selectMaterial,
                        onAssignColor = viewModel::assignMaterialColor,
                        onAssignTextureName = viewModel::assignTextureName
                    )
                }
            }
        }
    }
}
