package com.sayto.gtastudio.features.texture

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import com.sayto.gtastudio.domain.models.OperationState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextureStudioScreen(
    viewModel: TextureStudioViewModel,
    launchCoordinator: StudioLaunchCoordinator? = null,
    onSendTxdToModManager: ((String, String) -> Unit)? = null,
    onNavigateBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val pendingLaunch = launchCoordinator?.pendingLaunch?.collectAsStateWithLifecycle()?.value
    LaunchedEffect(pendingLaunch) {
        if (pendingLaunch != null && pendingLaunch.targetRoute == Routes.ROUTE_TEXTURE_STUDIO) {
            launchCoordinator.consumeForRoute(Routes.ROUTE_TEXTURE_STUDIO)?.let {
                viewModel.onFileImported(it.uri)
            }
        }
    }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.onFileImported(uri) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) viewModel.onFileImported(uri) }

    val replacePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.stageReplacementFromUri(uri) }

    val addPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.addNewTextureFromUri(uri) }

    val pngExporter = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri -> if (uri != null) viewModel.exportSelectedImageToPng(uri) }

    val txdExporter = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> if (uri != null) viewModel.exportModifiedTxd(uri) }

    Scaffold(
        modifier = modifier.testTag("texture_studio_screen"),
        containerColor = SaytoColors.DeepCharcoal,
        topBar = {
            StudioModuleTopBar(
                title = strings.textureStudioTitle,
                subtitle = strings.textureStudioDesc,
                onNavigateBack = onNavigateBack,
                actions = {
                    if (uiState.hasUnsavedTxdChanges) {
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
            if (uiState.loadState is OperationState.Loading || uiState.exportState is OperationState.Loading) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }

            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { docPicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.testTag("texture_import_file_button")
                    ) {
                        Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.importImageOrTxd)
                    }

                    FilledTonalButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.testTag("texture_photo_picker_button")
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("PNG / JPG")
                    }

                    FilledTonalButton(
                        onClick = { addPicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.testTag("texture_add_entry_button")
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.addTextureAction)
                    }

                    val dict = uiState.loadedDictionary
                    OutlinedButton(
                        onClick = {
                            val base = (uiState.activeTxdFileName ?: "textures.txd").substringBeforeLast('.')
                            txdExporter.launch("${base}_edited.txd")
                        },
                        enabled = dict != null && dict.textures.isNotEmpty(),
                        modifier = Modifier.testTag("texture_export_txd_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.exportTxdAction)
                    }

                    if (dict != null && dict.textures.isNotEmpty() && onSendTxdToModManager != null) {
                        FilledTonalButton(
                            onClick = {
                                val txdName = uiState.activeTxdFileName ?: "custom_textures.txd"
                                viewModel.stageValidatedTxdForModManager { stagedUri ->
                                    onSendTxdToModManager(stagedUri.toString(), txdName)
                                }
                            },
                            modifier = Modifier.testTag("texture_send_to_mod_manager")
                        ) {
                            Text(strings.sendTxdToModManagerAction)
                        }
                    }
                }
            }

            if (uiState.loadState is OperationState.Error) {
                item {
                    NoticeBanner(
                        icon = Icons.Default.WarningAmber,
                        message = (uiState.loadState as OperationState.Error).message,
                        accentColor = SaytoColors.ErrorCrimson,
                        containerColor = SaytoColors.ErrorContainer
                    )
                }
            } else if (uiState.loadState is OperationState.Unsupported) {
                item {
                    NoticeBanner(
                        icon = Icons.Default.WarningAmber,
                        message = (uiState.loadState as OperationState.Unsupported).formatOrReason,
                        accentColor = SaytoColors.WarningAmber,
                        containerColor = SaytoColors.WarningContainer
                    )
                }
            }

            if (uiState.loadedDictionary != null) {
                val dict = uiState.loadedDictionary!!
                item {
                    WorkstationPanel {
                        SectionHeader(title = strings.txdDictionarySummaryTitle, icon = Icons.Default.Info)
                        Spacer(modifier = Modifier.height(6.dp))
                        KeyValueRow(strings.fileNameField, uiState.activeTxdFileName ?: "dictionary.txd", monospaceValue = true)
                        KeyValueRow("RenderWare", dict.libraryVersion, monospaceValue = true)
                        KeyValueRow("Textures", dict.textures.size.toString(), monospaceValue = true)
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = { viewModel.updateSearchQuery(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("texture_search_field"),
                    placeholder = { Text(strings.searchTexturesHint) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true
                )
            }

            val selected = uiState.selectedTexture
            if (selected == null) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Default.Image,
                        title = strings.textureEmptyTitle,
                        description = strings.textureEmptyDesc
                    )
                }
            } else {
                item {
                    WorkstationPanel(borderColor = SaytoColors.AccentBlueBorder.copy(alpha = 0.5f)) {
                        SectionHeader(
                            title = strings.texturePreviewTitle,
                            icon = Icons.Default.Image,
                            trailing = {
                                StatusPill(
                                    label = selected.formatLabel,
                                    foregroundColor = if (selected.isSupported) SaytoColors.SuccessGreen else SaytoColors.WarningAmber,
                                    backgroundColor = if (selected.isSupported) SaytoColors.SuccessContainer else SaytoColors.WarningContainer
                                )
                            }
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        // Current or Before/After / Replacement Comparison Preview
                        val replacement = uiState.pendingReplacementPreview
                        val hasModifiedFromOriginal = selected.originalPreviewBitmap != null &&
                            selected.originalPreviewBitmap !== selected.previewBitmap
                        if (replacement != null) {
                            Text(
                                text = strings.comparisonTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = SaytoColors.CyanBlue
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TextureBitmapBox(
                                    label = strings.currentTextureLabel,
                                    bitmap = selected.previewBitmap,
                                    fallbackText = selected.unsupportedReason ?: strings.textureEmptyTitle,
                                    modifier = Modifier.weight(1f)
                                )
                                TextureBitmapBox(
                                    label = strings.replacementTextureLabel,
                                    bitmap = replacement.previewBitmap,
                                    fallbackText = "—",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = { viewModel.applyPendingReplacement() },
                                modifier = Modifier.testTag("texture_apply_replacement_button")
                            ) {
                                Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.replaceTextureAction)
                            }
                        } else if (hasModifiedFromOriginal) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TextureBitmapBox(
                                    label = "Before (${selected.originalRawRgba?.width ?: selected.width}×${selected.originalRawRgba?.height ?: selected.height})",
                                    bitmap = selected.originalPreviewBitmap,
                                    fallbackText = "—",
                                    modifier = Modifier.weight(1f)
                                )
                                TextureBitmapBox(
                                    label = "After (${selected.width}×${selected.height})",
                                    bitmap = selected.previewBitmap,
                                    fallbackText = "—",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            TextureBitmapBox(
                                label = "${selected.width} × ${selected.height} px",
                                bitmap = selected.previewBitmap,
                                fallbackText = selected.unsupportedReason ?: strings.textureEmptyDesc,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (uiState.show3dCubePreview && uiState.preview3dCubeModel != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            com.sayto.gtastudio.engine.scene3d.DffViewportComposable(
                                model = uiState.preview3dCubeModel,
                                selectedGeometryIndex = 0,
                                emptyTitle = strings.texturePreviewTitle,
                                emptyDescription = ""
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        KeyValueRow(strings.fileNameField, selected.name, monospaceValue = true)
                        KeyValueRow(strings.textureDimensionsLabel, "${selected.width} × ${selected.height} px", monospaceValue = true)
                        KeyValueRow("Format", selected.formatLabel, monospaceValue = true)
                        KeyValueRow("Mipmaps", selected.mipCount.toString(), monospaceValue = true)

                        if (selected.txdEntryIndex != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            var renameInput by remember(selected.id) { mutableStateOf(selected.name) }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = renameInput,
                                    onValueChange = { renameInput = it },
                                    label = { Text(strings.renameTextureAction) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                FilledTonalButton(onClick = { viewModel.renameSelectedTexture(renameInput) }) {
                                    Icon(Icons.Default.DriveFileRenameOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { pngExporter.launch("${selected.name.substringBeforeLast('.')}.png") },
                                enabled = selected.isSupported && selected.rawRgba != null,
                                modifier = Modifier.testTag("texture_export_button")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.exportImageAction)
                            }

                            OutlinedButton(
                                onClick = { replacePicker.launch(arrayOf("*/*")) },
                                modifier = Modifier.testTag("texture_replace_picker_button")
                            ) {
                                Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.replaceTextureAction)
                            }

                            if (selected.txdEntryIndex != null) {
                                OutlinedButton(onClick = { viewModel.removeSelectedTexture() }) {
                                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.removeTextureAction)
                                }
                            }
                        }

                        when (val exportState = uiState.exportState) {
                            is OperationState.Success -> {
                                Spacer(modifier = Modifier.height(8.dp))
                                NoticeBanner(
                                    icon = Icons.Default.CheckCircle,
                                    message = if (exportState.data == "TXD_EXPORTED") {
                                        strings.txdExportSuccess
                                    } else {
                                        strings.textureExportSuccess
                                    },
                                    accentColor = SaytoColors.SuccessGreen,
                                    containerColor = SaytoColors.SuccessContainer
                                )
                            }
                            is OperationState.Error -> {
                                Spacer(modifier = Modifier.height(8.dp))
                                NoticeBanner(
                                    icon = Icons.Default.WarningAmber,
                                    message = exportState.message,
                                    accentColor = SaytoColors.ErrorCrimson,
                                    containerColor = SaytoColors.ErrorContainer
                                )
                            }
                            else -> Unit
                        }
                    }
                }
                item {
                    val isArabic = strings.language == com.sayto.gtastudio.domain.models.AppLanguage.ARABIC
                    TexturePaintingPanel(
                        isArabic = isArabic,
                        enabled = selected.isSupported && selected.rawRgba != null,
                        currentWidth = selected.width,
                        currentHeight = selected.height,
                        currentPixelFormat = selected.pixelFormat,
                        adjustments = uiState.adjustments,
                        cropInsetPercent = uiState.cropInsetPercent,
                        show3dCubePreview = uiState.show3dCubePreview,
                        onUpdateAdjustments = viewModel::updateAdjustments,
                        onApplyAdjustments = viewModel::applyPaintAdjustments,
                        onResizePreset = viewModel::resizeSelectedTexture,
                        onUpdateCropInset = viewModel::updateCropInset,
                        onApplyCenterCrop = viewModel::applyCenterCrop,
                        onChangePixelFormat = viewModel::changeSelectedPixelFormat,
                        onToggle3dPreview = viewModel::toggle3dCubePreview,
                        onResetTextureEdits = viewModel::resetSelectedTextureEdits
                    )
                }
            }

            if (uiState.filteredTextures.isNotEmpty()) {
                item {
                    SectionHeader(title = strings.textureListTitle, icon = Icons.Default.Image)
                }
                items(uiState.filteredTextures, key = { it.id }) { item ->
                    val isSelected = item.id == selected?.id
                    Surface(
                        onClick = { viewModel.selectTexture(item) },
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
                                    text = item.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.width}×${item.height} • ${item.formatLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                label = if (item.isSupported) "OK" else "UNSUPPORTED",
                                foregroundColor = if (item.isSupported) SaytoColors.CyanBlue else SaytoColors.WarningAmber,
                                backgroundColor = SaytoColors.CharcoalElevated
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TextureBitmapBox(
    label: String,
    bitmap: android.graphics.Bitmap?,
    fallbackText: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SaytoColors.SoftGrey
        )
        Spacer(modifier = Modifier.height(4.dp))
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp),
            shape = MaterialTheme.shapes.small,
            color = SaytoColors.DeepCharcoal,
            border = BorderStroke(1.dp, SaytoColors.SubtleBlueGreyBorder)
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = fallbackText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
