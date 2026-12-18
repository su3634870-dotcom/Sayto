package com.sayto.gtastudio.features.world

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import com.sayto.gtastudio.core.components.WorkstationPanel
import com.sayto.gtastudio.core.localization.LocalAppStrings
import com.sayto.gtastudio.core.theme.SaytoColors
import com.sayto.gtastudio.domain.models.AppLanguage
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.scene3d.DffViewportComposable
import com.sayto.gtastudio.engine.world.WorldPaletteCategory
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorldStudioScreen(
    viewModel: WorldStudioViewModel,
    onNavigateBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isArabic = strings.language == AppLanguage.ARABIC
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadWorldFileUri(uri)
    }

    val exportIplLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) viewModel.exportIplToUri(uri)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("world_studio_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Bar
        item {
            WorkstationPanel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        if (onNavigateBack != null) {
                            IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("world_back_btn")) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backLabel)
                            }
                        }
                        Column {
                            Text(
                                text = if (isArabic) "استوديو العالم والخرائط (World Studio)" else "Interactive World Studio",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "${uiState.activeIpl.fileName} • ${uiState.activeIpl.instances.size} inst • ${uiState.activeIpl.parkedCars.size} cars",
                                style = MaterialTheme.typography.bodySmall,
                                color = SaytoColors.CyanBlue
                            )
                        }
                    }
                    Row {
                        IconButton(
                            onClick = { viewModel.undo() },
                            enabled = uiState.undoCount > 0,
                            modifier = Modifier.testTag("world_undo_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                        }
                        IconButton(
                            onClick = { viewModel.redo() },
                            enabled = uiState.redoCount > 0,
                            modifier = Modifier.testTag("world_redo_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { openFileLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.testTag("world_open_file_btn")
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "فتح IPL / IDE / COL / DAT" else "Open IPL/IDE/COL/DAT")
                    }
                    FilledTonalButton(
                        onClick = { viewModel.scanWorkspaceWorldFiles() },
                        modifier = Modifier.testTag("world_scan_workspace_btn")
                    ) {
                        Icon(Icons.Default.Search, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "مسح مجلد اللعبة" else "Scan Workspace")
                    }
                    OutlinedButton(
                        onClick = { viewModel.toggle3dPreview() },
                        modifier = Modifier.testTag("world_toggle_3d_btn")
                    ) {
                        Icon(Icons.Default.ViewInAr, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (uiState.show3dPreview) (if (isArabic) "إخفاء 3D" else "Hide 3D") else (if (isArabic) "معاينة 3D" else "3D Preview"))
                    }
                    FilledTonalButton(
                        onClick = { exportIplLauncher.launch(uiState.activeIpl.fileName) },
                        modifier = Modifier.testTag("world_export_ipl_btn")
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "تصدير IPL" else "Export IPL")
                    }
                }

                when (val ls = uiState.loadState) {
                    is OperationState.Success -> {
                        Spacer(modifier = Modifier.height(8.dp))
                        NoticeBanner(
                            icon = Icons.Default.CheckCircle,
                            message = ls.data,
                            accentColor = SaytoColors.SuccessGreen,
                            containerColor = SaytoColors.SuccessContainer
                        )
                    }
                    is OperationState.Error -> {
                        Spacer(modifier = Modifier.height(8.dp))
                        NoticeBanner(
                            icon = Icons.Default.ErrorOutline,
                            message = ls.message,
                            accentColor = SaytoColors.ErrorCrimson,
                            containerColor = SaytoColors.ErrorContainer
                        )
                    }
                    is OperationState.Unsupported -> {
                        Spacer(modifier = Modifier.height(8.dp))
                        NoticeBanner(
                            icon = Icons.Default.WarningAmber,
                            message = "Unsupported: ${ls.formatOrReason}",
                            accentColor = SaytoColors.WarningAmber,
                            containerColor = SaytoColors.WarningContainer
                        )
                    }
                    else -> Unit
                }

                when (val es = uiState.exportState) {
                    is OperationState.Success -> {
                        Spacer(modifier = Modifier.height(8.dp))
                        NoticeBanner(
                            icon = Icons.Default.CheckCircle,
                            message = es.data,
                            accentColor = SaytoColors.SuccessGreen,
                            containerColor = SaytoColors.SuccessContainer
                        )
                    }
                    is OperationState.Error -> {
                        Spacer(modifier = Modifier.height(8.dp))
                        NoticeBanner(
                            icon = Icons.Default.ErrorOutline,
                            message = es.message,
                            accentColor = SaytoColors.ErrorCrimson,
                            containerColor = SaytoColors.ErrorContainer
                        )
                    }
                    else -> Unit
                }
            }
        }

        // Interactive SA Map Canvas & Bookmarks
        item {
            WorldMapCanvasPanel(
                isArabic = isArabic,
                cursorX = uiState.cursorX,
                cursorY = uiState.cursorY,
                cursorZ = uiState.cursorZ,
                detectedRegion = uiState.detectedRegion,
                instances = uiState.activeIpl.instances,
                parkedCars = uiState.activeIpl.parkedCars,
                selectedInstanceUid = uiState.selectedInstanceUid,
                savedLocations = uiState.savedLocations,
                onCoordinatesPicked = { x, y, z -> viewModel.setCursorCoordinates(x, y, z) },
                onSelectInstance = { uid -> viewModel.selectInstance(uid) },
                onSaveLocation = { label -> viewModel.addSavedLocation(label) },
                onDeleteSavedLocation = { id -> viewModel.removeSavedLocation(id) }
            )
        }

        // Optional 3D Scene Sector Viewport
        if (uiState.show3dPreview && uiState.preview3dScene != null) {
            item {
                WorkstationPanel {
                    SectionHeader(
                        title = if (isArabic) "معاينة ثلاثية الأبعاد للموقع والعناصر المجاورة" else "3D Sector Placement Preview"
                    )
                    Text(
                        text = if (isArabic) "العمود الأزرق = المؤشر • البنفسجي/الذهبي = العناصر المضافة" else "Cyan pillar = Target cursor • Purple/Gold = Nearby IPL objects",
                        style = MaterialTheme.typography.bodySmall,
                        color = SaytoColors.SoftGrey
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    DffViewportComposable(
                        model = uiState.preview3dScene,
                        selectedGeometryIndex = -1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .testTag("world_3d_viewport")
                    )
                }
            }
        }

        // SCM / Ped honest documentation note if triggered
        uiState.scmNoteBanner?.let { note ->
            item {
                NoticeBanner(
                    icon = Icons.Default.Info,
                    message = note,
                    accentColor = SaytoColors.WarningAmber,
                    containerColor = SaytoColors.WarningContainer
                )
            }
        }

        // Selected Instance Transform Inspector
        uiState.selectedInstance?.let { sel ->
            item {
                WorkstationPanel {
                    SectionHeader(
                        title = if (isArabic) "تعديل العنصر المحدد: ${sel.modelName} (#${sel.modelId})" else "Selected Instance: ${sel.modelName} (#${sel.modelId})"
                    )
                    Text(
                        text = String.format(Locale.US, "X=%.2f Y=%.2f Z=%.2f • Heading=%.1f°", sel.posX, sel.posY, sel.posZ, sel.headingDegrees),
                        style = MaterialTheme.typography.bodySmall,
                        color = SaytoColors.CyanBlue
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = { viewModel.updateSelectedInstanceTransform(dx = -1f) }) { Text("X -1m") }
                        OutlinedButton(onClick = { viewModel.updateSelectedInstanceTransform(dx = 1f) }) { Text("X +1m") }
                        OutlinedButton(onClick = { viewModel.updateSelectedInstanceTransform(dy = -1f) }) { Text("Y -1m") }
                        OutlinedButton(onClick = { viewModel.updateSelectedInstanceTransform(dy = 1f) }) { Text("Y +1m") }
                        OutlinedButton(onClick = { viewModel.updateSelectedInstanceTransform(dz = -0.5f) }) { Text("Z -0.5m") }
                        OutlinedButton(onClick = { viewModel.updateSelectedInstanceTransform(dz = 0.5f) }) { Text("Z +0.5m") }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isArabic) "اتجاه الدوران: ${sel.headingDegrees.toInt()}°" else "Heading Rotation: ${sel.headingDegrees.toInt()}°",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Slider(
                        value = sel.headingDegrees.coerceIn(0f, 359f),
                        onValueChange = { deg -> viewModel.updateSelectedInstanceTransform(newHeadingDeg = deg) },
                        valueRange = 0f..359f
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { viewModel.duplicateSelectedInstance() },
                            modifier = Modifier.testTag("world_duplicate_inst_btn")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isArabic) "نسخ" else "Duplicate")
                        }
                        OutlinedButton(
                            onClick = { viewModel.deleteSelectedInstance() },
                            modifier = Modifier.testTag("world_delete_inst_btn")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isArabic) "حذف" else "Delete")
                        }
                    }
                }
            }
        }

        // Object & Ped Placement Palette
        item {
            WorkstationPanel {
                SectionHeader(
                    title = if (isArabic) "مكتبة العناصر والشرطة والمركبات" else "Object, Vehicle & Ped Palette"
                )
                Text(
                    text = if (isArabic) "اختر عنصراً لوضعه مباشرة عند إحداثيات المؤشر الحالية" else "Place compatible IPL inst objects or parked vehicles at active cursor",
                    style = MaterialTheme.typography.bodySmall,
                    color = SaytoColors.SoftGrey
                )
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = uiState.paletteSearch,
                    onValueChange = { viewModel.updatePaletteSearch(it) },
                    label = { Text(if (isArabic) "بحث بالاسم أو ID..." else "Search by name or model ID...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WorldPaletteCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = uiState.selectedCategory == cat,
                            onClick = { viewModel.selectCategory(cat) },
                            label = { Text(if (isArabic) cat.arLabel else cat.enLabel) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                uiState.mergedPalette.take(20).forEach { item ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        shape = MaterialTheme.shapes.small,
                        color = SaytoColors.DarkNavyElevated,
                        border = BorderStroke(1.dp, SaytoColors.SubtleBlueGreyBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.displayLabel, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "#${item.id} • ${item.modelName} • ${item.sourceTag}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SaytoColors.SoftGrey
                                )
                            }
                            FilledTonalButton(
                                onClick = { viewModel.placePaletteItemAtCursor(item) },
                                modifier = Modifier.testTag("world_place_${item.id}")
                            ) {
                                Icon(Icons.Default.AddBox, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (item.category == WorldPaletteCategory.PED_DEFINITIONS) (if (isArabic) "مرجع" else "Ref") else (if (isArabic) "وضع" else "Place"))
                            }
                        }
                    }
                }
            }
        }

        // COL / DAT / Workspace Files Inspection
        if (uiState.colSummary != null || uiState.datConfig != null || uiState.workspaceFiles.isNotEmpty()) {
            item {
                WorkstationPanel {
                    SectionHeader(
                        title = if (isArabic) "ملفات العالم والتصادم (.COL / .DAT / مجلد اللعبة)" else "World Config, .COL & Workspace Files"
                    )
                    Text(
                        text = if (isArabic) "فحص حقيقي للملفات داخل مساحة عمل اللعبة" else "Real files discovered in workspace or inspected directly",
                        style = MaterialTheme.typography.bodySmall,
                        color = SaytoColors.SoftGrey
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    uiState.colSummary?.let { col ->
                        NoticeBanner(
                            icon = if (col.isValid) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                            message = "${col.fileName} [${col.versionTags.joinToString()}]: ${col.notes}",
                            accentColor = if (col.isValid) SaytoColors.SuccessGreen else SaytoColors.WarningAmber,
                            containerColor = if (col.isValid) SaytoColors.SuccessContainer else SaytoColors.WarningContainer
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    uiState.datConfig?.let { dat ->
                        Text(
                            text = "${dat.fileName}: ${dat.iplPaths.size} IPL • ${dat.idePaths.size} IDE • ${dat.colPaths.size} COL • ${dat.imgPaths.size} IMG",
                            style = MaterialTheme.typography.bodySmall,
                            color = SaytoColors.CyanBlue
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    uiState.workspaceFiles.take(25).forEach { wf ->
                        Surface(
                            onClick = { viewModel.loadWorldFileUri(Uri.parse(wf.uriString)) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            shape = MaterialTheme.shapes.small,
                            color = SaytoColors.DarkNavyElevated
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(wf.relativePath, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Text(wf.extension.uppercase(), style = MaterialTheme.typography.labelSmall, color = SaytoColors.CyanBlue)
                            }
                        }
                    }
                }
            }
        }
    }
}
