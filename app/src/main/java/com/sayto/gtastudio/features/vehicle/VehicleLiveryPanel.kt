package com.sayto.gtastudio.features.vehicle

import android.graphics.Bitmap
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.sayto.gtastudio.core.components.EmptyStatePanel
import com.sayto.gtastudio.core.components.KeyValueRow
import com.sayto.gtastudio.core.components.NoticeBanner
import com.sayto.gtastudio.core.components.SectionHeader
import com.sayto.gtastudio.core.components.WorkstationPanel
import com.sayto.gtastudio.core.theme.SaytoColors
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.engine.renderware.txd.TxdDictionary
import com.sayto.gtastudio.engine.vehicle.VehicleLiveryCompositor
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VehicleLiveryPanel(
    isArabic: Boolean,
    txdDictionary: TxdDictionary?,
    selectedTextureIndex: Int,
    previewBitmap: Bitmap?,
    loadedDecalName: String?,
    decalPlacement: VehicleLiveryCompositor.DecalPlacement,
    hasUnsavedTxd: Boolean,
    exportState: OperationState<String>,
    onPickCompanionTxd: () -> Unit,
    onSelectTxdTexture: (Int) -> Unit,
    onReplaceSelectedTextureImage: () -> Unit,
    onPickDecalOverlayImage: () -> Unit,
    onUpdateDecalPlacement: (VehicleLiveryCompositor.DecalPlacement) -> Unit,
    onApplyDecalOverlay: () -> Unit,
    onExportTxd: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (exportState) {
            is OperationState.Success -> NoticeBanner(
                icon = Icons.Default.CheckCircle,
                message = if (isArabic) "تم تصدير TXD المركبة بنجاح: ${exportState.data}" else "Exported companion TXD: ${exportState.data}",
                accentColor = SaytoColors.SuccessGreen,
                containerColor = SaytoColors.SuccessContainer
            )
            is OperationState.Error -> NoticeBanner(
                icon = Icons.Default.WarningAmber,
                message = exportState.message,
                accentColor = SaytoColors.ErrorCrimson,
                containerColor = SaytoColors.ErrorContainer
            )
            else -> Unit
        }

        WorkstationPanel {
            SectionHeader(
                title = if (isArabic) "ملف الخامات والملصقات (Companion TXD & Livery)" else "Companion TXD & Decal / Livery Studio",
                icon = Icons.Default.Style
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = onPickCompanionTxd, modifier = Modifier.testTag("livery_pick_txd_btn")) {
                    Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isArabic) "فتح TXD المركبة" else "Load Companion TXD")
                }
                OutlinedButton(
                    onClick = onExportTxd,
                    enabled = txdDictionary != null,
                    modifier = Modifier.testTag("livery_export_txd_btn")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isArabic) "تصدير TXD" else if (hasUnsavedTxd) "Export TXD*" else "Export TXD")
                }
            }

            if (txdDictionary == null) {
                Spacer(modifier = Modifier.height(10.dp))
                EmptyStatePanel(
                    icon = Icons.Default.Layers,
                    title = if (isArabic) "لا يوجد ملف TXD مرافق" else "No Companion TXD Loaded",
                    description = if (isArabic) "قم بتحميل ملف .txd الخاص بالمركبة لاستبدال الخامات أو إضافة ملصق/شعار (Decal)"
                    else "Load the vehicle's .txd dictionary to preview, replace textures, or composite custom decals."
                )
            } else {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    txdDictionary.textures.forEachIndexed { idx, tex ->
                        FilterChip(
                            selected = idx == selectedTextureIndex,
                            onClick = { onSelectTxdTexture(idx) },
                            label = { Text("${tex.name} (${tex.width}×${tex.height})") },
                            modifier = Modifier.testTag("livery_tex_chip_$idx")
                        )
                    }
                }

                val activeTex = txdDictionary.textures.getOrNull(selectedTextureIndex)
                if (activeTex != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    KeyValueRow("Format", "${activeTex.pixelFormat.name} • Alpha=${activeTex.hasAlpha}", monospaceValue = true)
                    Spacer(modifier = Modifier.height(8.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SaytoColors.CharcoalElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        if (previewBitmap != null) {
                            Image(
                                bitmap = previewBitmap.asImageBitmap(),
                                contentDescription = activeTex.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            Text(
                                text = if (isArabic) "معاينة غير متاحة لهذا التنسيق (${activeTex.pixelFormat})" else "Preview unavailable for ${activeTex.pixelFormat}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onReplaceSelectedTextureImage,
                            modifier = Modifier.testTag("livery_replace_tex_btn")
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isArabic) "استبدال الخامة (PNG/JPG)" else "Replace Slot Image")
                        }
                        OutlinedButton(
                            onClick = onPickDecalOverlayImage,
                            enabled = activeTex.decodedRgba != null,
                            modifier = Modifier.testTag("livery_pick_decal_btn")
                        ) {
                            Text(if (isArabic) "اختيار ملصق (Decal)" else "Pick Decal / Logo")
                        }
                    }

                    if (loadedDecalName != null && activeTex.decodedRgba != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (isArabic) "ضبط الملصق: $loadedDecalName" else "Decal Placement: $loadedDecalName",
                            style = MaterialTheme.typography.titleSmall,
                            color = SaytoColors.CyanBlue
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "X: %.0f%%  Y: %.0f%%  Scale: %.2fx  Alpha: %.0f%%",
                                decalPlacement.offsetXNorm * 100f,
                                decalPlacement.offsetYNorm * 100f,
                                decalPlacement.scale,
                                decalPlacement.opacity * 100f
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Slider(
                            value = decalPlacement.offsetXNorm,
                            onValueChange = { onUpdateDecalPlacement(decalPlacement.copy(offsetXNorm = it)) }
                        )
                        Slider(
                            value = decalPlacement.offsetYNorm,
                            onValueChange = { onUpdateDecalPlacement(decalPlacement.copy(offsetYNorm = it)) }
                        )
                        Slider(
                            value = decalPlacement.scale,
                            valueRange = 0.1f..2.0f,
                            onValueChange = { onUpdateDecalPlacement(decalPlacement.copy(scale = it)) }
                        )
                        Slider(
                            value = decalPlacement.opacity,
                            valueRange = 0.1f..1.0f,
                            onValueChange = { onUpdateDecalPlacement(decalPlacement.copy(opacity = it)) }
                        )
                        Button(
                            onClick = onApplyDecalOverlay,
                            modifier = Modifier.testTag("livery_apply_decal_btn")
                        ) {
                            Text(if (isArabic) "دمج الملصق على الخامة" else "Stamp Decal onto Texture")
                        }
                    }
                }
            }
        }
    }
}
