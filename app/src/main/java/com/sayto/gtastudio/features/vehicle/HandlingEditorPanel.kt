package com.sayto.gtastudio.features.vehicle

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.sayto.gtastudio.core.components.EmptyStatePanel
import com.sayto.gtastudio.core.components.NoticeBanner
import com.sayto.gtastudio.core.components.SectionHeader
import com.sayto.gtastudio.core.components.WorkstationPanel
import com.sayto.gtastudio.core.theme.SaytoColors
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.vehicle.HandlingDocument
import com.sayto.gtastudio.engine.vehicle.HandlingPreset
import com.sayto.gtastudio.engine.vehicle.HandlingValidationWarning
import com.sayto.gtastudio.engine.vehicle.ParsedVehicleHandling
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HandlingEditorPanel(
    isArabic: Boolean,
    document: HandlingDocument?,
    fileName: String?,
    searchQuery: String,
    filteredEntries: List<ParsedVehicleHandling>,
    selectedEntry: ParsedVehicleHandling?,
    warnings: List<HandlingValidationWarning>,
    hasChanges: Boolean,
    statusState: OperationState<String>,
    onLoadFromWorkspace: () -> Unit,
    onPickHandlingFile: () -> Unit,
    onExportHandlingFile: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectEntry: (ParsedVehicleHandling) -> Unit,
    onUpdateEntry: ((ParsedVehicleHandling) -> ParsedVehicleHandling) -> Unit,
    onApplyPreset: (HandlingPreset) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (statusState) {
            is OperationState.Success -> NoticeBanner(
                icon = Icons.Default.CheckCircle,
                message = statusState.data,
                accentColor = SaytoColors.SuccessGreen,
                containerColor = SaytoColors.SuccessContainer
            )
            is OperationState.Error -> NoticeBanner(
                icon = Icons.Default.WarningAmber,
                message = statusState.message,
                accentColor = SaytoColors.ErrorCrimson,
                containerColor = SaytoColors.ErrorContainer
            )
            else -> Unit
        }

        WorkstationPanel {
            SectionHeader(
                title = if (isArabic) "محرر فيزياء القيادة (handling.cfg)" else "Handling Physics Editor (handling.cfg)",
                icon = Icons.Default.Speed
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = onLoadFromWorkspace, modifier = Modifier.testTag("handling_load_ws_btn")) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isArabic) "من مساحة العمل" else "Load from Workspace")
                }
                FilledTonalButton(onClick = onPickHandlingFile, modifier = Modifier.testTag("handling_pick_file_btn")) {
                    Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isArabic) "فتح ملف handling.cfg" else "Pick handling.cfg")
                }
                OutlinedButton(
                    onClick = onExportHandlingFile,
                    enabled = document != null && warnings.none { it.isCritical },
                    modifier = Modifier.testTag("handling_export_btn")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (isArabic) {
                            if (hasChanges) "تصدير handling.cfg*" else "تصدير handling.cfg"
                        } else {
                            if (hasChanges) "Export handling.cfg*" else "Export handling.cfg"
                        }
                    )
                }
            }

            if (document == null) {
                Spacer(modifier = Modifier.height(10.dp))
                EmptyStatePanel(
                    icon = Icons.Default.Tune,
                    title = if (isArabic) "لم يتم تحميل handling.cfg" else "No handling.cfg Loaded",
                    description = if (isArabic) "قم بتحميل handling.cfg من مجلد اللعبة أو عبر مستعرض الملفات لتعديل السرعة والتماسك والتعليق والوزن."
                    else "Load data/handling.cfg from your active GTA SA workspace or file picker to edit physics, drivetrain, brakes, and suspension."
                )
            } else {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "${fileName ?: "handling.cfg"} • ${document.entries.size} vehicles",
                    style = MaterialTheme.typography.labelMedium,
                    color = SaytoColors.CyanBlue
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    label = { Text(if (isArabic) "بحث عن مُعرّف المركبة (مثل INFERNUS)" else "Search handling ID (e.g. INFERNUS)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("handling_search_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filteredEntries.take(40).forEach { entry ->
                        FilterChip(
                            selected = selectedEntry?.identifier == entry.identifier,
                            onClick = { onSelectEntry(entry) },
                            label = { Text(entry.identifier) },
                            modifier = Modifier.testTag("handling_chip_${entry.identifier}")
                        )
                    }
                }
            }
        }

        if (selectedEntry != null) {
            warnings.forEach { warn ->
                NoticeBanner(
                    icon = Icons.Default.WarningAmber,
                    message = warn.message,
                    accentColor = if (warn.isCritical) SaytoColors.ErrorCrimson else SaytoColors.WarningAmber,
                    containerColor = if (warn.isCritical) SaytoColors.ErrorContainer else SaytoColors.WarningContainer
                )
            }

            // Quick Physics Presets
            WorkstationPanel {
                SectionHeader(
                    title = if (isArabic) "أنماط القيادة الجاهزة (${selectedEntry.identifier})" else "Physics Presets (${selectedEntry.identifier})",
                    icon = Icons.Default.Tune
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HandlingPreset.entries.forEach { preset ->
                        FilledTonalButton(
                            onClick = { onApplyPreset(preset) },
                            modifier = Modifier.testTag("handling_preset_${preset.name}")
                        ) {
                            Text(preset.label)
                        }
                    }
                }
            }

            // Engine & Drivetrain
            WorkstationPanel {
                SectionHeader(
                    title = if (isArabic) "المحرك ونظام الدفع" else "Drivetrain & Top Speed",
                    icon = Icons.Default.Speed
                )
                Spacer(modifier = Modifier.height(8.dp))
                HandlingSliderControl(
                    label = if (isArabic) "السرعة القصوى (km/h)" else "Max Velocity (km/h)",
                    value = selectedEntry.maxVelocity,
                    range = 40f..400f,
                    onValueChange = { v -> onUpdateEntry { it.copy(maxVelocity = v) } }
                )
                HandlingSliderControl(
                    label = if (isArabic) "التسارع" else "Engine Acceleration",
                    value = selectedEntry.engineAcceleration,
                    range = 3f..80f,
                    onValueChange = { v -> onUpdateEntry { it.copy(engineAcceleration = v) } }
                )
                HandlingSliderControl(
                    label = if (isArabic) "عزم القصور الذاتي" else "Engine Inertia",
                    value = selectedEntry.engineInertia,
                    range = 1f..50f,
                    onValueChange = { v -> onUpdateEntry { it.copy(engineInertia = v) } }
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(if (isArabic) "نوع الدفع:" else "Drive Type:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("F" to "FWD (F)", "R" to "RWD (R)", "4" to "AWD (4)").forEach { (code, lbl) ->
                        FilterChip(
                            selected = selectedEntry.driveType == code,
                            onClick = { onUpdateEntry { it.copy(driveType = code) } },
                            label = { Text(lbl) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(if (isArabic) "نوع المحرك:" else "Engine Fuel/Type:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("P" to "Petrol (P)", "D" to "Diesel (D)", "E" to "Electric (E)").forEach { (code, lbl) ->
                        FilterChip(
                            selected = selectedEntry.engineType == code,
                            onClick = { onUpdateEntry { it.copy(engineType = code) } },
                            label = { Text(lbl) }
                        )
                    }
                }
            }

            // Mass, Traction & Brakes
            WorkstationPanel {
                SectionHeader(
                    title = if (isArabic) "الوزن والتماسك والفرامل" else "Mass, Grip & Brakes",
                    icon = Icons.Default.Tune
                )
                Spacer(modifier = Modifier.height(8.dp))
                HandlingSliderControl(
                    label = if (isArabic) "الكتلة (kg)" else "Mass (kg)",
                    value = selectedEntry.mass,
                    range = 200f..15000f,
                    onValueChange = { v -> onUpdateEntry { it.copy(mass = v) } }
                )
                HandlingSliderControl(
                    label = if (isArabic) "كتلة الدوران" else "Turn Mass",
                    value = selectedEntry.turnMass,
                    range = 200f..35000f,
                    onValueChange = { v -> onUpdateEntry { it.copy(turnMass = v) } }
                )
                HandlingSliderControl(
                    label = if (isArabic) "معامل مقاومة الهواء" else "Drag Multiplier",
                    value = selectedEntry.dragMult,
                    range = 0.2f..10f,
                    onValueChange = { v -> onUpdateEntry { it.copy(dragMult = v) } }
                )
                HandlingSliderControl(
                    label = if (isArabic) "قوة التماسك" else "Traction Multiplier",
                    value = selectedEntry.tractionMultiplier,
                    range = 0.3f..2.8f,
                    onValueChange = { v -> onUpdateEntry { it.copy(tractionMultiplier = v) } }
                )
                HandlingSliderControl(
                    label = if (isArabic) "فقدان التماسك" else "Traction Loss",
                    value = selectedEntry.tractionLoss,
                    range = 0.2f..2.0f,
                    onValueChange = { v -> onUpdateEntry { it.copy(tractionLoss = v) } }
                )
                HandlingSliderControl(
                    label = if (isArabic) "توازن التماسك أمام/خلف" else "Traction Bias",
                    value = selectedEntry.tractionBias,
                    range = 0.15f..0.85f,
                    onValueChange = { v -> onUpdateEntry { it.copy(tractionBias = v) } }
                )
                HandlingSliderControl(
                    label = if (isArabic) "قوة الفرامل" else "Brake Deceleration",
                    value = selectedEntry.brakeDeceleration,
                    range = 2f..30f,
                    onValueChange = { v -> onUpdateEntry { it.copy(brakeDeceleration = v) } }
                )
                HandlingSliderControl(
                    label = if (isArabic) "زاوية الالتفاف" else "Steering Lock (°)",
                    value = selectedEntry.steeringLock,
                    range = 15f..60f,
                    onValueChange = { v -> onUpdateEntry { it.copy(steeringLock = v) } }
                )
            }

            // Suspension & Center of Mass
            WorkstationPanel {
                SectionHeader(
                    title = if (isArabic) "نظام التعليق ومركز الثقل" else "Suspension & Center of Mass",
                    icon = Icons.Default.Tune
                )
                Spacer(modifier = Modifier.height(8.dp))
                HandlingSliderControl(
                    label = if (isArabic) "قوة التعليق" else "Suspension Force",
                    value = selectedEntry.suspensionForceLevel,
                    range = 0.3f..3.5f,
                    onValueChange = { v -> onUpdateEntry { it.copy(suspensionForceLevel = v) } }
                )
                HandlingSliderControl(
                    label = if (isArabic) "تخميد التعليق" else "Suspension Damping",
                    value = selectedEntry.suspensionDampingLevel,
                    range = 0.02f..0.60f,
                    onValueChange = { v -> onUpdateEntry { it.copy(suspensionDampingLevel = v) } }
                )
                HandlingSliderControl(
                    label = if (isArabic) "الحد الأعلى للتعليق" else "Suspension Upper Limit",
                    value = selectedEntry.suspensionUpperLimit,
                    range = -0.2f..1.0f,
                    onValueChange = { v -> onUpdateEntry { it.copy(suspensionUpperLimit = v) } }
                )
                HandlingSliderControl(
                    label = if (isArabic) "الحد الأدنى للتعليق" else "Suspension Lower Limit",
                    value = selectedEntry.suspensionLowerLimit,
                    range = -1.0f..0.3f,
                    onValueChange = { v -> onUpdateEntry { it.copy(suspensionLowerLimit = v) } }
                )
                HandlingSliderControl(
                    label = if (isArabic) "ارتفاع مركز الثقل (CoM Z)" else "Center of Mass Z",
                    value = selectedEntry.centerOfMassZ,
                    range = -1.5f..1.5f,
                    onValueChange = { v -> onUpdateEntry { it.copy(centerOfMassZ = v) } }
                )
            }
        }
    }
}

@Composable
private fun HandlingSliderControl(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = SaytoColors.SoftGrey)
            Text(
                text = String.format(Locale.US, "%.2f", value),
                style = MaterialTheme.typography.labelMedium,
                color = SaytoColors.CyanBlue
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}
