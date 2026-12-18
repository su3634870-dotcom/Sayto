package com.sayto.gtastudio.features.texture

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.sayto.gtastudio.core.components.SectionHeader
import com.sayto.gtastudio.core.components.WorkstationPanel
import com.sayto.gtastudio.core.theme.SaytoColors
import com.sayto.gtastudio.engine.renderware.txd.TxdPixelFormat
import com.sayto.gtastudio.engine.textures.TextureAdjustmentParams
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TexturePaintingPanel(
    isArabic: Boolean,
    enabled: Boolean,
    currentWidth: Int,
    currentHeight: Int,
    currentPixelFormat: TxdPixelFormat,
    adjustments: TextureAdjustmentParams,
    cropInsetPercent: Float,
    show3dCubePreview: Boolean,
    onUpdateAdjustments: (TextureAdjustmentParams) -> Unit,
    onApplyAdjustments: () -> Unit,
    onResizePreset: (Int, Int) -> Unit,
    onUpdateCropInset: (Float) -> Unit,
    onApplyCenterCrop: () -> Unit,
    onChangePixelFormat: (TxdPixelFormat) -> Unit,
    onToggle3dPreview: () -> Unit,
    onResetTextureEdits: () -> Unit
) {
    WorkstationPanel {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SectionHeader(
                title = if (isArabic) "استوديو الرسم والتعديل والتحويل" else "Texture Paint, Resize, Crop & Codec",
                icon = Icons.Default.Brush,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = onToggle3dPreview,
                modifier = Modifier.testTag("texture_toggle_3d_preview")
            ) {
                Text(if (show3dCubePreview) (if (isArabic) "إخفاء 3D" else "Hide 3D") else "3D Cube")
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = String.format(
                Locale.US,
                "Brightness: %+.2f  •  Contrast: %.2f  •  Alpha: %.0f%%  •  Tint: %.0f%%",
                adjustments.brightness,
                adjustments.contrast,
                adjustments.alphaScale * 100f,
                adjustments.tintStrength * 100f
            ),
            style = MaterialTheme.typography.bodySmall,
            color = SaytoColors.CyanBlue
        )
        Slider(
            value = adjustments.brightness,
            onValueChange = { onUpdateAdjustments(adjustments.copy(brightness = it)) },
            valueRange = -0.5f..0.5f,
            enabled = enabled
        )
        Slider(
            value = adjustments.contrast,
            onValueChange = { onUpdateAdjustments(adjustments.copy(contrast = it)) },
            valueRange = 0.4f..2.0f,
            enabled = enabled
        )
        Slider(
            value = adjustments.alphaScale,
            onValueChange = { onUpdateAdjustments(adjustments.copy(alphaScale = it)) },
            valueRange = 0.1f..1.0f,
            enabled = enabled
        )
        Slider(
            value = adjustments.tintStrength,
            onValueChange = { onUpdateAdjustments(adjustments.copy(tintStrength = it)) },
            valueRange = 0f..1.0f,
            enabled = enabled
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                0xFF9D4EDD.toInt() to "Violet",
                0xFF00E5FF.toInt() to "Cyan",
                0xFFFF3B30.toInt() to "Crimson",
                0xFFFFB300.toInt() to "Gold",
                0xFF00D68F.toInt() to "Emerald"
            ).forEach { (argb, label) ->
                FilterChip(
                    selected = adjustments.tintColorArgb == argb && adjustments.tintStrength > 0f,
                    onClick = {
                        onUpdateAdjustments(
                            adjustments.copy(
                                tintColorArgb = argb,
                                tintStrength = if (adjustments.tintStrength <= 0.01f) 0.45f else adjustments.tintStrength
                            )
                        )
                    },
                    label = { Text(label) }
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onApplyAdjustments,
                enabled = enabled,
                modifier = Modifier.testTag("texture_apply_paint_btn")
            ) {
                Text(if (isArabic) "تطبيق التعديلات اللونية" else "Apply Color & Alpha")
            }
            OutlinedButton(
                onClick = onResetTextureEdits,
                enabled = enabled,
                modifier = Modifier.testTag("texture_reset_paint_btn")
            ) {
                Icon(Icons.Default.Restore, contentDescription = null)
                Text(if (isArabic) "تراجع للأصل" else "Reset Original")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = if (isArabic) "تغيير الدقة (${currentWidth}×${currentHeight})" else "Resize Power-of-Two (${currentWidth}×${currentHeight})",
            style = MaterialTheme.typography.labelMedium,
            color = SaytoColors.SoftGrey
        )
        Spacer(modifier = Modifier.height(4.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(128, 256, 512, 1024).forEach { dim ->
                FilledTonalButton(
                    onClick = { onResizePreset(dim, dim) },
                    enabled = enabled,
                    modifier = Modifier.testTag("texture_resize_${dim}")
                ) {
                    Text("${dim}×${dim}")
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = if (isArabic) "قص مركزي (${(cropInsetPercent * 100).toInt()}%)" else "Center Crop Margin (${(cropInsetPercent * 100).toInt()}%)",
            style = MaterialTheme.typography.labelMedium,
            color = SaytoColors.SoftGrey
        )
        Slider(
            value = cropInsetPercent,
            onValueChange = onUpdateCropInset,
            valueRange = 0.05f..0.35f,
            enabled = enabled
        )
        OutlinedButton(
            onClick = onApplyCenterCrop,
            enabled = enabled,
            modifier = Modifier.testTag("texture_apply_crop_btn")
        ) {
            Icon(Icons.Default.Crop, contentDescription = null)
            Text(if (isArabic) "تنفيذ القص" else "Crop Texture")
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = if (isArabic) "تنسيق التصدير لملف TXD" else "Target TXD Pixel Format",
            style = MaterialTheme.typography.labelMedium,
            color = SaytoColors.SoftGrey
        )
        Spacer(modifier = Modifier.height(4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                TxdPixelFormat.DXT5 to "DXT5 (Alpha)",
                TxdPixelFormat.DXT1 to "DXT1 (Opaque)",
                TxdPixelFormat.BGRA8888 to "RGBA32 (Lossless)"
            ).forEach { (fmt, label) ->
                FilterChip(
                    selected = currentPixelFormat == fmt,
                    onClick = { onChangePixelFormat(fmt) },
                    label = { Text(label) }
                )
            }
        }
    }
}
