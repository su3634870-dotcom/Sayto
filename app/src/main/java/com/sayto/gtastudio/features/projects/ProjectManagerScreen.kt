package com.sayto.gtastudio.features.projects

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.WarningAmber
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.sayto.gtastudio.data.history.ModProfileProjectEntity
import com.sayto.gtastudio.domain.models.AppLanguage
import com.sayto.gtastudio.domain.models.OperationState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectManagerScreen(
    viewModel: ProjectManagerViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isArabic = strings.language == AppLanguage.ARABIC
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var newName by remember { mutableStateOf("") }
    var newDesc by remember { mutableStateOf("") }
    var targetPkg by remember { mutableStateOf("com.rockstargames.gtasa") }
    var pendingExportProfile by remember { mutableStateOf<ModProfileProjectEntity?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? -> if (uri != null) viewModel.importProfileJson(uri) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        val p = pendingExportProfile
        if (uri != null && p != null) viewModel.exportProfileJson(p, uri)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("project_manager_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            WorkstationPanel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("projects_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backLabel)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isArabic) "إدارة المشاريع وملفات التعريف" else "Mod Profiles & Project Manager",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${uiState.profiles.size} profiles • ${uiState.operationHistory.size} tracked operations",
                            style = MaterialTheme.typography.bodySmall,
                            color = SaytoColors.CyanBlue
                        )
                    }
                    OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) }) {
                        Icon(Icons.Default.FileUpload, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isArabic) "استيراد" else "Import")
                    }
                }

                if (uiState.recoveredInterruptedCount > 0) {
                    Spacer(modifier = Modifier.height(8.dp))
                    NoticeBanner(
                        icon = Icons.Default.WarningAmber,
                        message = "Recovered ${uiState.recoveredInterruptedCount} interrupted operation(s) cleanly on startup.",
                        accentColor = SaytoColors.WarningAmber,
                        containerColor = SaytoColors.WarningContainer
                    )
                }

                when (val s = uiState.actionState) {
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

        // Create New Profile
        item {
            WorkstationPanel {
                SectionHeader(title = if (isArabic) "إنشاء ملف تعريف / مشروع جديد" else "Create Mod Profile / Project")
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(if (isArabic) "اسم المشروع" else "Profile / Project Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("project_name_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = newDesc,
                    onValueChange = { newDesc = it },
                    label = { Text(if (isArabic) "ملاحظات الحزمة" else "Description / Modpack Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("com.rockstargames.gtasa", "com.sayto.gtasa").forEach { pkg ->
                        FilterChip(
                            selected = targetPkg == pkg,
                            onClick = { targetPkg = pkg },
                            label = { Text(pkg) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        viewModel.createProfile(newName, newDesc, targetPkg)
                        newName = ""
                        newDesc = ""
                    },
                    modifier = Modifier.testTag("project_create_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isArabic) "حفظ المشروع" else "Create Profile")
                }
            }
        }

        // Saved Profiles + Diff Comparison
        item {
            WorkstationPanel {
                SectionHeader(title = if (isArabic) "المشاريع المحفوظة والمقارنة" else "Saved Mod Profiles & Diff")
                Spacer(modifier = Modifier.height(8.dp))

                uiState.profiles.forEach { prof ->
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        shape = MaterialTheme.shapes.small,
                        color = SaytoColors.DarkNavyElevated,
                        border = BorderStroke(1.dp, if (prof.isActive) SaytoColors.CyanBlue else SaytoColors.SubtleBlueGreyBorder)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(prof.name, style = MaterialTheme.typography.titleSmall)
                                    Text(prof.targetPackageId, style = MaterialTheme.typography.bodySmall, color = SaytoColors.SoftGrey)
                                }
                                if (prof.isActive) {
                                    StatusPill(
                                        label = if (isArabic) "نشط" else "ACTIVE",
                                        foregroundColor = SaytoColors.SuccessGreen,
                                        backgroundColor = SaytoColors.SuccessContainer
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!prof.isActive) {
                                    FilledTonalButton(onClick = { viewModel.activateProfile(prof) }) {
                                        Text(if (isArabic) "تفعيل" else "Activate")
                                    }
                                }
                                OutlinedButton(onClick = {
                                    if (uiState.compareLeftId == null || uiState.compareLeftId == prof.id) {
                                        viewModel.setCompareProfiles(prof.id, uiState.compareRightId)
                                    } else {
                                        viewModel.setCompareProfiles(uiState.compareLeftId, prof.id)
                                    }
                                }) {
                                    Text(if (uiState.compareLeftId == prof.id) "Left ✓" else if (uiState.compareRightId == prof.id) "Right ✓" else "Compare")
                                }
                                OutlinedButton(onClick = {
                                    pendingExportProfile = prof
                                    exportLauncher.launch("${prof.name.replace(' ', '_')}.json")
                                }) {
                                    Icon(Icons.Default.FileDownload, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("JSON")
                                }
                                IconButton(onClick = { viewModel.deleteProfile(prof.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete")
                                }
                            }
                        }
                    }
                }

                uiState.comparisonDiff?.let { diff ->
                    Spacer(modifier = Modifier.height(8.dp))
                    NoticeBanner(
                        icon = Icons.Default.CheckCircle,
                        message = "${diff.leftName} vs ${diff.rightName}: ${diff.deltas.joinToString(" • ")}",
                        accentColor = SaytoColors.CyanBlue,
                        containerColor = SaytoColors.InfoContainer
                    )
                }
            }
        }

        // Unified Operation History & Undo/Recovery Log
        item {
            WorkstationPanel {
                SectionHeader(title = if (isArabic) "السجل الموحد والتراجع والاسترداد" else "Unified Operation History & Recovery")
                Spacer(modifier = Modifier.height(8.dp))
                if (uiState.operationHistory.isEmpty()) {
                    Text(
                        text = if (isArabic) "لا توجد عمليات مسجلة بعد." else "No tracked operations yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SaytoColors.SoftGrey
                    )
                } else {
                    uiState.operationHistory.take(25).forEach { op ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            shape = MaterialTheme.shapes.small,
                            color = SaytoColors.DarkNavyElevated
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${op.moduleName}: ${op.actionLabel} (${op.targetName})", style = MaterialTheme.typography.labelMedium)
                                    Text("${op.beforeSnapshotSummary} → ${op.afterSnapshotSummary}", style = MaterialTheme.typography.bodySmall, color = SaytoColors.SoftGrey)
                                }
                                OutlinedButton(onClick = { viewModel.toggleOperationUndo(op) }) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(op.status)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
