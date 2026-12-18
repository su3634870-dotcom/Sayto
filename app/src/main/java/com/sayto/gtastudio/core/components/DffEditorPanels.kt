package com.sayto.gtastudio.core.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.sayto.gtastudio.core.localization.LocalAppStrings
import com.sayto.gtastudio.core.theme.SaytoColors
import com.sayto.gtastudio.domain.models.AppLanguage
import com.sayto.gtastudio.engine.renderware.dff.DffGeometry
import com.sayto.gtastudio.engine.renderware.dff.DffModel
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun DffModelSummaryPanel(
    model: DffModel,
    companionTxdName: String? = null
) {
    val strings = LocalAppStrings.current
    WorkstationPanel {
        SectionHeader(
            title = strings.modelInfoPanelTitle,
            icon = Icons.Default.ViewInAr
        )
        Spacer(modifier = Modifier.height(8.dp))
        KeyValueRow("RenderWare", model.libraryVersion, monospaceValue = true)
        KeyValueRow("Geometries", model.geometries.size.toString(), monospaceValue = true)
        KeyValueRow("Frames", model.frames.size.toString(), monospaceValue = true)
        KeyValueRow("Vertices / Tris", "${model.totalVertexCount} / ${model.totalTriangleCount}", monospaceValue = true)
        KeyValueRow("Materials", model.totalMaterialCount.toString(), monospaceValue = true)
        if (model.hiddenGeometryIndices.isNotEmpty()) {
            KeyValueRow("Hidden Parts", "${model.hiddenGeometryIndices.size} / ${model.geometries.size}", monospaceValue = true)
        }
        if (model.textureReferences.isNotEmpty()) {
            KeyValueRow("Textures", model.textureReferences.joinToString(", "), monospaceValue = true)
        }
        if (companionTxdName != null) {
            KeyValueRow("TXD", companionTxdName, monospaceValue = true)
        }
    }
}

@Composable
fun DffGeometrySelectorRow(
    model: DffModel,
    selectedGeometryIndex: Int,
    onSelectGeometry: (Int) -> Unit,
    onToggleGeometryVisibility: ((Int) -> Unit)? = null,
    onShowAllGeometries: (() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    val isArabic = strings.language == AppLanguage.ARABIC
    if (model.geometries.isEmpty()) return

    WorkstationPanel {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionHeader(title = strings.geometryPartsTitle, icon = Icons.Default.Layers)
            if (onShowAllGeometries != null && model.hiddenGeometryIndices.isNotEmpty()) {
                TextButton(onClick = onShowAllGeometries) {
                    Text(if (isArabic) "إظهار الكل" else "Show All")
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            model.geometries.forEachIndexed { idx, geom ->
                val isHidden = idx in model.hiddenGeometryIndices
                val atomicFrameName = model.atomics.firstOrNull { it.geometryIndex == idx }
                    ?.let { model.frames.getOrNull(it.frameIndex)?.name?.takeIf { n -> n.isNotBlank() } }
                val labelText = buildString {
                    append(atomicFrameName ?: "Part #$idx")
                    append(" (${geom.vertices.size}V/${geom.triangles.size}T)")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = idx == selectedGeometryIndex,
                        onClick = { onSelectGeometry(idx) },
                        label = {
                            Text(
                                text = labelText,
                                color = if (isHidden) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                else Color.Unspecified
                            )
                        },
                        modifier = Modifier.testTag("dff_geom_chip_$idx")
                    )
                    if (onToggleGeometryVisibility != null) {
                        IconButton(
                            onClick = { onToggleGeometryVisibility(idx) },
                            modifier = Modifier.testTag("dff_geom_visibility_$idx")
                        ) {
                            Icon(
                                imageVector = if (isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (isHidden) "Show part $idx" else "Hide part $idx",
                                tint = if (isHidden) SaytoColors.WarningAmber else SaytoColors.CyanBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DffTransformEditorPanel(
    editingEnabled: Boolean,
    onTranslate: (Float, Float, Float) -> Unit,
    onRotate: (Float, Float, Float) -> Unit,
    onScale: (Float, Float, Float) -> Unit,
    onCenterModel: () -> Unit,
    onResetModel: (() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    val isArabic = strings.language == AppLanguage.ARABIC
    var tx by remember { mutableStateOf("0.0") }
    var ty by remember { mutableStateOf("0.0") }
    var tz by remember { mutableStateOf("0.2") }
    var rx by remember { mutableStateOf("0.0") }
    var ry by remember { mutableStateOf("0.0") }
    var rz by remember { mutableStateOf("15.0") }
    var sx by remember { mutableStateOf("1.0") }
    var sy by remember { mutableStateOf("1.0") }
    var sz by remember { mutableStateOf("1.0") }

    WorkstationPanel {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionHeader(title = strings.transformEditorTitle, icon = Icons.Default.Build)
            if (onResetModel != null) {
                OutlinedButton(
                    onClick = onResetModel,
                    enabled = editingEnabled,
                    modifier = Modifier.testTag("dff_reset_model")
                ) {
                    Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isArabic) "استعادة" else "Reset")
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))

        // Translate
        Text(strings.translateLabel, style = MaterialTheme.typography.labelMedium, color = SaytoColors.CyanBlue)
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(value = tx, onValueChange = { tx = it }, label = { Text("dX") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = ty, onValueChange = { ty = it }, label = { Text("dY") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = tz, onValueChange = { tz = it }, label = { Text("dZ") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilledTonalButton(
                onClick = {
                    onTranslate(
                        tx.toFloatOrNull() ?: 0f,
                        ty.toFloatOrNull() ?: 0f,
                        tz.toFloatOrNull() ?: 0f
                    )
                },
                enabled = editingEnabled,
                modifier = Modifier.testTag("dff_apply_translate")
            ) {
                Text(strings.applyTransformLabel)
            }
            OutlinedButton(onClick = { onTranslate(0f, 0f, 0.1f) }, enabled = editingEnabled) {
                Text("+Z 0.1")
            }
            OutlinedButton(onClick = { onTranslate(0f, 0f, -0.1f) }, enabled = editingEnabled) {
                Text("-Z 0.1")
            }
            OutlinedButton(
                onClick = onCenterModel,
                enabled = editingEnabled,
                modifier = Modifier.testTag("dff_center_model")
            ) {
                Icon(Icons.Default.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(strings.centerModelLabel)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        // Rotate
        Text(strings.rotateLabel, style = MaterialTheme.typography.labelMedium, color = SaytoColors.CyanBlue)
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(value = rx, onValueChange = { rx = it }, label = { Text("rX") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = ry, onValueChange = { ry = it }, label = { Text("rY") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = rz, onValueChange = { rz = it }, label = { Text("rZ") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilledTonalButton(
                onClick = {
                    onRotate(
                        rx.toFloatOrNull() ?: 0f,
                        ry.toFloatOrNull() ?: 0f,
                        rz.toFloatOrNull() ?: 0f
                    )
                },
                enabled = editingEnabled,
                modifier = Modifier.testTag("dff_apply_rotate")
            ) {
                Text(strings.rotateLabel)
            }
            OutlinedButton(onClick = { onRotate(0f, 0f, 90f) }, enabled = editingEnabled) {
                Text("+90° Z")
            }
            OutlinedButton(onClick = { onRotate(90f, 0f, 0f) }, enabled = editingEnabled) {
                Text("+90° X")
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        // Scale
        Text(strings.scaleLabel, style = MaterialTheme.typography.labelMedium, color = SaytoColors.CyanBlue)
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(value = sx, onValueChange = { sx = it }, label = { Text("sX") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = sy, onValueChange = { sy = it }, label = { Text("sY") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = sz, onValueChange = { sz = it }, label = { Text("sZ") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilledTonalButton(
                onClick = {
                    onScale(
                        sx.toFloatOrNull() ?: 1f,
                        sy.toFloatOrNull() ?: 1f,
                        sz.toFloatOrNull() ?: 1f
                    )
                },
                enabled = editingEnabled,
                modifier = Modifier.testTag("dff_apply_scale")
            ) {
                Text(strings.scaleLabel)
            }
            OutlinedButton(onClick = { onScale(0.9f, 0.9f, 0.9f) }, enabled = editingEnabled) {
                Text("0.9x")
            }
            OutlinedButton(onClick = { onScale(1.1f, 1.1f, 1.1f) }, enabled = editingEnabled) {
                Text("1.1x")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DffMaterialEditorPanel(
    geometry: DffGeometry?,
    selectedMaterialIndex: Int,
    editingEnabled: Boolean,
    availableTxdTextureNames: List<String> = emptyList(),
    onSelectMaterial: (Int) -> Unit,
    onAssignColor: (Int) -> Unit,
    onAssignTextureName: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val isArabic = strings.language == AppLanguage.ARABIC
    if (geometry == null || geometry.materials.isEmpty()) return

    val activeMat = geometry.materials.getOrNull(selectedMaterialIndex) ?: geometry.materials.first()
    var texInput by remember(selectedMaterialIndex, activeMat.textureName) {
        mutableStateOf(activeMat.textureName ?: "")
    }

    var sliderR by remember(activeMat.colorRgba) {
        mutableFloatStateOf(((activeMat.colorRgba ushr 16) and 0xFF) / 255f)
    }
    var sliderG by remember(activeMat.colorRgba) {
        mutableFloatStateOf(((activeMat.colorRgba ushr 8) and 0xFF) / 255f)
    }
    var sliderB by remember(activeMat.colorRgba) {
        mutableFloatStateOf((activeMat.colorRgba and 0xFF) / 255f)
    }

    // Stored in ARGB order matching RealDffReader & RealDffWriter: (A shl 24) | (R shl 16) | (G shl 8) | B
    val presetCarcols = listOf(
        0xFFFFFFFF.toInt() to "White",
        0xFF1A1D24.toInt() to "Obsidian",
        0xFF9D4EDD.toInt() to "Sayto Violet",
        0xFF00E5FF.toInt() to "Neon Cyan",
        0xFF2979FF.toInt() to "LSPD Blue",
        0xFFFF3B30.toInt() to "Crimson",
        0xFFFF9F0A.toInt() to "Gold",
        0xFF2FD67B.toInt() to "Grove Green"
    )

    WorkstationPanel {
        SectionHeader(title = strings.materialEditorTitle, icon = Icons.Default.Palette)
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            geometry.materials.forEachIndexed { idx, mat ->
                FilterChip(
                    selected = idx == selectedMaterialIndex,
                    onClick = { onSelectMaterial(idx) },
                    label = {
                        Text(mat.textureName?.takeIf { it.isNotBlank() } ?: "Mat #$idx")
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(strings.assignColorLabel, style = MaterialTheme.typography.labelMedium, color = SaytoColors.SoftGrey)
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presetCarcols.forEach { (argb, _) ->
                val a = ((argb ushr 24) and 0xFF) / 255f
                val r = ((argb ushr 16) and 0xFF) / 255f
                val g = ((argb ushr 8) and 0xFF) / 255f
                val b = (argb and 0xFF) / 255f
                val isSelected = activeMat.colorRgba == argb
                Surface(
                    onClick = { if (editingEnabled) onAssignColor(argb) },
                    shape = CircleShape,
                    color = Color.Transparent,
                    border = BorderStroke(
                        if (isSelected) 2.5.dp else 1.dp,
                        if (isSelected) SaytoColors.CyanBlue else SaytoColors.SubtleBlueGreyBorder
                    ),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(r, g, b, a.coerceAtLeast(0.95f)))
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (isArabic) "تخصيص RGB للمادة" else "Custom Material RGB",
            style = MaterialTheme.typography.labelSmall,
            color = SaytoColors.SoftGrey
        )
        Slider(value = sliderR, onValueChange = { sliderR = it }, enabled = editingEnabled)
        Slider(value = sliderG, onValueChange = { sliderG = it }, enabled = editingEnabled)
        Slider(value = sliderB, onValueChange = { sliderB = it }, enabled = editingEnabled)
        OutlinedButton(
            onClick = {
                val r = (sliderR * 255f).roundToInt().coerceIn(0, 255)
                val g = (sliderG * 255f).roundToInt().coerceIn(0, 255)
                val b = (sliderB * 255f).roundToInt().coerceIn(0, 255)
                val argb = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                onAssignColor(argb)
            },
            enabled = editingEnabled
        ) {
            Text(if (isArabic) "تطبيق اللون المخصص" else "Apply Custom RGB")
        }

        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = texInput,
            onValueChange = { texInput = it },
            label = { Text(strings.textureNameLabel) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (availableTxdTextureNames.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                availableTxdTextureNames.forEach { tName ->
                    FilterChip(
                        selected = texInput.equals(tName, ignoreCase = true),
                        onClick = {
                            texInput = tName
                            if (editingEnabled) onAssignTextureName(tName)
                        },
                        label = { Text(tName) }
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Button(
            onClick = { onAssignTextureName(texInput) },
            enabled = editingEnabled,
            modifier = Modifier.testTag("dff_assign_texture_button")
        ) {
            Text(strings.assignTextureLabel)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DffFramesAndDummiesPanel(
    model: DffModel,
    editingEnabled: Boolean,
    onNudgeFrame: ((frameIndex: Int, dx: Float, dy: Float, dz: Float) -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    val isArabic = strings.language == AppLanguage.ARABIC
    if (model.frames.isEmpty()) return

    var showAllFrames by remember { mutableStateOf(false) }
    val wheelOrDummyFrames = remember(model.frames) {
        model.frames.mapIndexedNotNull { idx, frame ->
            val name = frame.name.orEmpty()
            val isWheelOrDummy = name.contains("wheel", ignoreCase = true) ||
                name.contains("dummy", ignoreCase = true) ||
                name.contains("chassis", ignoreCase = true) ||
                name.contains("exhaust", ignoreCase = true) ||
                name.contains("headlight", ignoreCase = true)
            if (isWheelOrDummy) idx to frame else null
        }
    }
    val displayedFrames = if (showAllFrames || wheelOrDummyFrames.isEmpty()) {
        model.frames.mapIndexed { idx, frame -> idx to frame }.take(24)
    } else {
        wheelOrDummyFrames.take(24)
    }

    WorkstationPanel {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionHeader(
                title = if (isArabic) "العظام والهياكل والعجلات (Frames)" else "Frames, Chassis & Wheel Dummies",
                icon = Icons.Default.AccountTree
            )
            if (wheelOrDummyFrames.isNotEmpty() && model.frames.size > wheelOrDummyFrames.size) {
                TextButton(onClick = { showAllFrames = !showAllFrames }) {
                    Text(
                        if (showAllFrames) (if (isArabic) "الدُمى فقط" else "Dummies Only")
                        else (if (isArabic) "عرض الكل (${model.frames.size})" else "All (${model.frames.size})")
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            displayedFrames.forEach { (idx, frame) ->
                val name = frame.name?.takeIf { it.isNotBlank() } ?: "Frame #$idx"
                val isWheel = name.contains("wheel", ignoreCase = true)
                WorkstationPanel(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$name (p=${frame.parentIndex})",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isWheel) SaytoColors.CyanBlue else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "Pos: %.3f, %.3f, %.3f%s",
                                    frame.position.x,
                                    frame.position.y,
                                    frame.position.z,
                                    frame.hAnimBoneId?.let { " • Bone #$it" } ?: ""
                                ),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (onNudgeFrame != null && editingEnabled) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                OutlinedButton(onClick = { onNudgeFrame(idx, 0f, 0f, 0.05f) }) {
                                    Text("+Z")
                                }
                                OutlinedButton(onClick = { onNudgeFrame(idx, 0f, 0f, -0.05f) }) {
                                    Text("-Z")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
