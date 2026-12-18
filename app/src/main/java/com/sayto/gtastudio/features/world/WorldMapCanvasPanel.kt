package com.sayto.gtastudio.features.world

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AssistChip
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sayto.gtastudio.core.components.WorkstationPanel
import com.sayto.gtastudio.core.theme.SaytoColors
import com.sayto.gtastudio.engine.world.IplInstance
import com.sayto.gtastudio.engine.world.IplParkedCar
import com.sayto.gtastudio.engine.world.SavedWorldLocation
import com.sayto.gtastudio.engine.world.WorldObjectCatalog
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorldMapCanvasPanel(
    isArabic: Boolean,
    cursorX: Float,
    cursorY: Float,
    cursorZ: Float,
    detectedRegion: String,
    instances: List<IplInstance>,
    parkedCars: List<IplParkedCar>,
    selectedInstanceUid: String?,
    savedLocations: List<SavedWorldLocation>,
    onCoordinatesPicked: (Float, Float, Float) -> Unit,
    onSelectInstance: (String) -> Unit,
    onSaveLocation: (String) -> Unit,
    onDeleteSavedLocation: (Long) -> Unit
) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    var xText by remember(cursorX) { mutableStateOf(String.format(Locale.US, "%.2f", cursorX)) }
    var yText by remember(cursorY) { mutableStateOf(String.format(Locale.US, "%.2f", cursorY)) }
    var zText by remember(cursorZ) { mutableStateOf(String.format(Locale.US, "%.2f", cursorZ)) }
    var bookmarkLabel by remember { mutableStateOf("") }

    WorkstationPanel {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isArabic) "خريطة سان أندرياس التفاعلية (-3000..3000)" else "San Andreas Interactive Map (-3000..3000)",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "$detectedRegion • X=${String.format(Locale.US, "%.1f", cursorX)} Y=${String.format(Locale.US, "%.1f", cursorY)} Z=${String.format(Locale.US, "%.1f", cursorZ)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SaytoColors.CyanBlue
                )
            }
            OutlinedButton(
                onClick = { zoom = 1f; panOffset = Offset.Zero },
                modifier = Modifier.testTag("world_reset_map_view")
            ) {
                Icon(Icons.Default.CenterFocusStrong, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (isArabic) "توسيط" else "Reset")
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(SaytoColors.DeepCharcoal)
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        zoom = (zoom * gestureZoom).coerceIn(1f, 6f)
                        panOffset = Offset(
                            (panOffset.x + pan.x).coerceIn(-size.width * zoom * 0.5f, size.width * zoom * 0.5f),
                            (panOffset.y + pan.y).coerceIn(-size.height * zoom * 0.5f, size.height * zoom * 0.5f)
                        )
                    }
                }
                .pointerInput(zoom, panOffset) {
                    detectTapGestures { tap ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val unpannedX = ((tap.x - w * 0.5f - panOffset.x) / (w * 0.5f * zoom)).coerceIn(-1f, 1f)
                        val unpannedY = -((tap.y - h * 0.5f - panOffset.y) / (h * 0.5f * zoom)).coerceIn(-1f, 1f)
                        val worldX = unpannedX * 3000f
                        val worldY = unpannedY * 3000f

                        // Hit test closest instance within 90 world units first
                        val hit = instances.minByOrNull { inst ->
                            val dx = inst.posX - worldX
                            val dy = inst.posY - worldY
                            dx * dx + dy * dy
                        }?.takeIf { inst ->
                            val dx = inst.posX - worldX
                            val dy = inst.posY - worldY
                            (dx * dx + dy * dy) <= (120f / zoom) * (120f / zoom)
                        }
                        if (hit != null) {
                            onSelectInstance(hit.uid)
                        } else {
                            onCoordinatesPicked(worldX, worldY, cursorZ)
                        }
                    }
                }
                .testTag("world_map_canvas")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * 0.5f + panOffset.x
                val cy = size.height * 0.5f + panOffset.y
                val halfW = size.width * 0.5f * zoom
                val halfH = size.height * 0.5f * zoom

                fun worldToScreen(wx: Float, wy: Float): Offset {
                    return Offset(
                        cx + (wx / 3000f) * halfW,
                        cy - (wy / 3000f) * halfH
                    )
                }

                // Region approximate blocks: San Fierro, Las Venturas, Los Santos
                val sfTopLeft = worldToScreen(-2900f, 1500f)
                val sfBotRight = worldToScreen(-1000f, -400f)
                drawRect(
                    color = Color(0xFF1D3557).copy(alpha = 0.35f),
                    topLeft = sfTopLeft,
                    size = Size(sfBotRight.x - sfTopLeft.x, sfBotRight.y - sfTopLeft.y)
                )

                val lvTopLeft = worldToScreen(850f, 2900f)
                val lvBotRight = worldToScreen(2900f, 650f)
                drawRect(
                    color = Color(0xFF4A2545).copy(alpha = 0.35f),
                    topLeft = lvTopLeft,
                    size = Size(lvBotRight.x - lvTopLeft.x, lvBotRight.y - lvTopLeft.y)
                )

                val lsTopLeft = worldToScreen(150f, -450f)
                val lsBotRight = worldToScreen(2950f, -2900f)
                drawRect(
                    color = Color(0xFF264653).copy(alpha = 0.4f),
                    topLeft = lsTopLeft,
                    size = Size(lsBotRight.x - lsTopLeft.x, lsBotRight.y - lsTopLeft.y)
                )

                // Sector grid lines every 1000 units
                for (step in -2000..2000 step 1000) {
                    val vStart = worldToScreen(step.toFloat(), 3000f)
                    val vEnd = worldToScreen(step.toFloat(), -3000f)
                    drawLine(SaytoColors.SubtleBlueGreyBorder.copy(alpha = 0.45f), vStart, vEnd, strokeWidth = 1f)

                    val hStart = worldToScreen(-3000f, step.toFloat())
                    val hEnd = worldToScreen(3000f, step.toFloat())
                    drawLine(SaytoColors.SubtleBlueGreyBorder.copy(alpha = 0.45f), hStart, hEnd, strokeWidth = 1f)
                }

                // World outer frame
                val frameTL = worldToScreen(-3000f, 3000f)
                val frameBR = worldToScreen(3000f, -3000f)
                drawRect(
                    color = SaytoColors.ElectricBlue.copy(alpha = 0.55f),
                    topLeft = frameTL,
                    size = Size(frameBR.x - frameTL.x, frameBR.y - frameTL.y),
                    style = Stroke(width = 2f)
                )

                // Saved locations
                savedLocations.forEach { loc ->
                    val pt = worldToScreen(loc.x, loc.y)
                    drawCircle(Color(0xFF4ADE80), radius = 5f, center = pt)
                }

                // Placed parked cars
                parkedCars.forEach { car ->
                    val pt = worldToScreen(car.posX, car.posY)
                    drawRect(
                        color = SaytoColors.WarningAmber,
                        topLeft = Offset(pt.x - 4f, pt.y - 4f),
                        size = Size(8f, 8f)
                    )
                }

                // Placed instances
                instances.forEach { inst ->
                    val pt = worldToScreen(inst.posX, inst.posY)
                    val isSel = inst.uid == selectedInstanceUid
                    drawCircle(
                        color = if (isSel) SaytoColors.WarningAmber else Color(0xFFA855F7),
                        radius = if (isSel) 7f else 4.5f,
                        center = pt
                    )
                }

                // Cursor crosshair
                val cursorPt = worldToScreen(cursorX, cursorY)
                drawCircle(SaytoColors.CyanBlue, radius = 9f, center = cursorPt, style = Stroke(width = 2.5f))
                drawLine(SaytoColors.CyanBlue, Offset(cursorPt.x - 14f, cursorPt.y), Offset(cursorPt.x + 14f, cursorPt.y), 2f)
                drawLine(SaytoColors.CyanBlue, Offset(cursorPt.x, cursorPt.y - 14f), Offset(cursorPt.x, cursorPt.y + 14f), 2f)
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(color = SaytoColors.CharcoalElevated.copy(alpha = 0.85f), shape = MaterialTheme.shapes.small) {
                    Text(
                        text = if (isArabic) "تكبير ${String.format(Locale.US, "%.1f", zoom)}x • انقر لتحديد نقطة" else "Zoom ${String.format(Locale.US, "%.1f", zoom)}x • Tap to pick X/Y",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Manual X / Y / Z coordinates
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = xText,
                onValueChange = {
                    xText = it
                    it.toFloatOrNull()?.let { v -> onCoordinatesPicked(v, cursorY, cursorZ) }
                },
                label = { Text("X") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f).testTag("world_coord_x")
            )
            OutlinedTextField(
                value = yText,
                onValueChange = {
                    yText = it
                    it.toFloatOrNull()?.let { v -> onCoordinatesPicked(cursorX, v, cursorZ) }
                },
                label = { Text("Y") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f).testTag("world_coord_y")
            )
            OutlinedTextField(
                value = zText,
                onValueChange = {
                    zText = it
                    it.toFloatOrNull()?.let { v -> onCoordinatesPicked(cursorX, cursorY, v) }
                },
                label = { Text("Z") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f).testTag("world_coord_z")
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Quick Landmarks
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WorldObjectCatalog.landmarks.forEach { lm ->
                AssistChip(
                    onClick = { onCoordinatesPicked(lm.x, lm.y, lm.z) },
                    label = { Text("${lm.label} (${lm.region})") }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Save location bookmark bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = bookmarkLabel,
                onValueChange = { bookmarkLabel = it },
                label = { Text(if (isArabic) "اسم الموقع المحفوظ" else "Bookmark name") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(
                onClick = {
                    onSaveLocation(bookmarkLabel)
                    bookmarkLabel = ""
                },
                modifier = Modifier.testTag("world_save_location_btn")
            ) {
                Icon(Icons.Default.AddLocationAlt, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isArabic) "حفظ" else "Save")
            }
        }

        if (savedLocations.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                savedLocations.forEach { loc ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = SaytoColors.DarkNavyElevated,
                        border = BorderStroke(1.dp, SaytoColors.SubtleBlueGreyBorder)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FilterChip(
                                selected = false,
                                onClick = { onCoordinatesPicked(loc.x, loc.y, loc.z) },
                                leadingIcon = { Icon(Icons.Default.Bookmark, contentDescription = null) },
                                label = { Text("${loc.label} (${loc.regionName})") }
                            )
                            IconButton(
                                onClick = { onDeleteSavedLocation(loc.id) }
                            ) {
                                Icon(Icons.Default.Close, contentDescription = if (isArabic) "حذف الموقع" else "Remove location")
                            }
                        }
                    }
                }
            }
        }
    }
}
