package com.sayto.gtastudio.features.modmanager

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.sayto.gtastudio.core.components.EmptyStatePanel
import com.sayto.gtastudio.core.components.KeyValueRow
import com.sayto.gtastudio.core.components.NoticeBanner
import com.sayto.gtastudio.core.components.SectionHeader
import com.sayto.gtastudio.core.components.StatusPill
import com.sayto.gtastudio.core.components.WorkstationPanel
import com.sayto.gtastudio.core.localization.AppStrings
import com.sayto.gtastudio.core.theme.SaytoColors
import com.sayto.gtastudio.core.utilities.FormatUtils
import com.sayto.gtastudio.domain.models.AppLanguage
import com.sayto.gtastudio.domain.models.ModCategory
import com.sayto.gtastudio.domain.models.ModInstallOverallStatus
import com.sayto.gtastudio.domain.models.VehicleIdeEntry

private val COMMON_GTA_SA_VEHICLE_SLOTS = listOf(
    VehicleIdeEntry(411, "infernus", "infernus", "car", "INFERNUS", "INFERNUS", "null", "executive", "411, infernus"),
    VehicleIdeEntry(415, "cheetah", "cheetah", "car", "CHEETAH", "CHEETAH", "null", "executive", "415, cheetah"),
    VehicleIdeEntry(451, "turismo", "turismo", "car", "TURISMO", "TURISMO", "null", "executive", "451, turismo"),
    VehicleIdeEntry(541, "bullet", "bullet", "car", "BULLET", "BULLET", "null", "executive", "541, bullet"),
    VehicleIdeEntry(560, "sultan", "sultan", "car", "SULTAN", "SULTAN", "null", "richfamily", "560, sultan"),
    VehicleIdeEntry(562, "elegy", "elegy", "car", "ELEGY", "ELEGY", "null", "richfamily", "562, elegy"),
    VehicleIdeEntry(400, "landstal", "landstal", "car", "LANDSTAL", "LANDSTAL", "null", "normal", "400, landstal"),
    VehicleIdeEntry(522, "nrg500", "nrg500", "bike", "NRG500", "NRG500", "bikes", "motorbike", "522, nrg500")
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VehicleAssistantContent(
    uiState: ModManagerUiState,
    strings: AppStrings,
    onConfirmSlot: (Int, VehicleIdeEntry) -> Unit
) {
    val candidates = uiState.vehicleCandidates
    if (candidates.isEmpty()) {
        EmptyStatePanel(
            icon = Icons.Default.DirectionsCar,
            title = strings.modVehicleAssistantTitle,
            description = strings.modVehicleAssistantEmpty
        )
        return
    }

    val availableSlots = uiState.analysisReport?.workspaceVehiclesIdeEntries?.takeIf { it.isNotEmpty() }
        ?: COMMON_GTA_SA_VEHICLE_SLOTS

    candidates.forEachIndexed { idx, candidate ->
        WorkstationPanel(borderColor = SaytoColors.AccentBlueBorder.copy(alpha = 0.5f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(
                    title = strings.modVehicleAssistantTitle,
                    icon = Icons.Default.DirectionsCar,
                    modifier = Modifier.weight(1f)
                )
                if (candidate.confirmedTargetSlot != null) {
                    StatusPill(
                        label = strings.modVehicleConfirmedBadge,
                        foregroundColor = SaytoColors.SuccessGreen,
                        backgroundColor = SaytoColors.SuccessContainer
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            KeyValueRow(strings.modVehicleDisplayNameLabel, candidate.modDisplayName, monospaceValue = true)
            KeyValueRow("DFF", candidate.sourceDffFile?.displayName ?: "—", monospaceValue = true)
            KeyValueRow("TXD", candidate.sourceTxdFile?.displayName ?: "—", monospaceValue = true)
            KeyValueRow("COL", candidate.sourceColFile?.displayName ?: "—", monospaceValue = true)
            KeyValueRow(
                strings.modVehicleMatchedSlotLabel,
                candidate.confirmedTargetSlot?.let { "${it.modelName} (ID ${it.id})" }
                    ?: candidate.matchedIdeEntry?.let { "${it.modelName} (ID ${it.id})" }
                    ?: "—",
                monospaceValue = true
            )

            if (candidate.missingAssets.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                NoticeBanner(
                    icon = Icons.Default.WarningAmber,
                    message = "${strings.modVehicleMissingAssetsLabel}: ${candidate.missingAssets.joinToString()}",
                    accentColor = SaytoColors.WarningAmber,
                    containerColor = SaytoColors.WarningContainer
                )
            }

            if (candidate.requiresManualSlotChoice) {
                Spacer(modifier = Modifier.height(6.dp))
                NoticeBanner(
                    icon = Icons.Default.WarningAmber,
                    message = strings.modVehicleAmbiguousNotice,
                    accentColor = SaytoColors.WarningAmber,
                    containerColor = SaytoColors.WarningContainer
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = strings.modVehicleChooseSlotLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            val suggestedList = (listOfNotNull(candidate.matchedIdeEntry) +
                candidate.ambiguousMatches +
                availableSlots.take(16))
                .distinctBy { it.id }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                suggestedList.forEach { slot ->
                    FilterChip(
                        selected = candidate.confirmedTargetSlot?.id == slot.id,
                        onClick = { onConfirmSlot(idx, slot) },
                        label = { Text("${slot.modelName} (${slot.id})") },
                        modifier = Modifier.testTag("vehicle_slot_chip_${slot.modelName}")
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryAndHistoryContent(
    uiState: ModManagerUiState,
    strings: AppStrings,
    onSearchChange: (String) -> Unit,
    onCategoryFilter: (ModCategory?) -> Unit,
    onStatusFilter: (ModInstallOverallStatus?) -> Unit,
    onToggleSort: () -> Unit,
    onDeleteLibraryEntry: (String) -> Unit,
    onClearHistory: () -> Unit
) {
    val isArabic = strings.language == AppLanguage.ARABIC
    WorkstationPanel {
        OutlinedTextField(
            value = uiState.librarySearchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("mod_library_search_field"),
            placeholder = { Text(strings.modSearchHint) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true
        )
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = uiState.libraryCategoryFilter == null,
                onClick = { onCategoryFilter(null) },
                label = { Text(strings.filterAll) }
            )
            listOf(
                ModCategory.VEHICLE,
                ModCategory.CHARACTER,
                ModCategory.TEXTURE,
                ModCategory.AUDIO,
                ModCategory.CONFIG
            ).forEach { cat ->
                FilterChip(
                    selected = uiState.libraryCategoryFilter == cat,
                    onClick = {
                        onCategoryFilter(if (uiState.libraryCategoryFilter == cat) null else cat)
                    },
                    label = { Text(strings.modCategoryLabel(cat)) }
                )
            }
            OutlinedButton(
                onClick = onToggleSort,
                modifier = Modifier.testTag("mod_library_sort_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (uiState.sortNewestFirst) strings.modSortNewest else strings.modSortName)
            }
        }
    }

    Spacer(modifier = Modifier.height(12.dp))
    SectionHeader(title = "${strings.modLibraryTitle} (${uiState.filteredLibraryEntries.size})", icon = Icons.AutoMirrored.Filled.LibraryBooks)
    Spacer(modifier = Modifier.height(8.dp))

    if (uiState.filteredLibraryEntries.isEmpty()) {
        EmptyStatePanel(
            icon = Icons.AutoMirrored.Filled.LibraryBooks,
            title = strings.modLibraryTitle,
            description = strings.modLibraryEmpty
        )
    } else {
        uiState.filteredLibraryEntries.forEach { entry ->
            Surface(
                shape = MaterialTheme.shapes.small,
                color = SaytoColors.DarkNavyElevated,
                border = BorderStroke(1.dp, SaytoColors.SubtleBlueGreyBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.modName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${strings.modCategoryLabel(entry.category)} • ${entry.fileCount} files • ${FormatUtils.formatFileSize(entry.totalSizeBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${entry.destinationSummary} (${entry.latestStatus})",
                            style = MaterialTheme.typography.labelSmall,
                            color = SaytoColors.CyanBlue
                        )
                    }
                    IconButton(onClick = { onDeleteLibraryEntry(entry.id) }) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = strings.removeTextureAction,
                            tint = SaytoColors.SoftGrey
                        )
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(14.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SectionHeader(
            title = "${strings.modHistoryTitle} (${uiState.filteredHistory.size})",
            icon = Icons.Default.History,
            modifier = Modifier.weight(1f)
        )
        if (uiState.installHistory.isNotEmpty()) {
            OutlinedButton(onClick = onClearHistory) {
                Text(strings.modClearHistoryButton)
            }
        }
    }
    Spacer(modifier = Modifier.height(6.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FilterChip(
            selected = uiState.historyStatusFilter == null,
            onClick = { onStatusFilter(null) },
            label = { Text(strings.filterAll) }
        )
        ModInstallOverallStatus.entries.forEach { st ->
            FilterChip(
                selected = uiState.historyStatusFilter == st,
                onClick = { onStatusFilter(if (uiState.historyStatusFilter == st) null else st) },
                label = { Text(strings.modInstallStatusLabel(st)) }
            )
        }
    }
    Spacer(modifier = Modifier.height(8.dp))

    if (uiState.filteredHistory.isEmpty()) {
        EmptyStatePanel(
            icon = Icons.Default.History,
            title = strings.modHistoryTitle,
            description = strings.modHistoryEmpty
        )
    } else {
        uiState.filteredHistory.forEach { rec ->
            val (fg, bg) = when (rec.overallStatus) {
                ModInstallOverallStatus.SUCCESS -> SaytoColors.SuccessGreen to SaytoColors.SuccessContainer
                ModInstallOverallStatus.PARTIAL -> SaytoColors.WarningAmber to SaytoColors.WarningContainer
                ModInstallOverallStatus.CANCELLED -> SaytoColors.CyanBlue to SaytoColors.CyanBlueMuted
                ModInstallOverallStatus.FAILED -> SaytoColors.ErrorCrimson to SaytoColors.ErrorContainer
            }
            WorkstationPanel(borderColor = fg.copy(alpha = 0.4f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = rec.modName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    StatusPill(
                        label = strings.modInstallStatusLabel(rec.overallStatus),
                        foregroundColor = fg,
                        backgroundColor = bg
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                KeyValueRow("Timestamp", FormatUtils.formatTimestamp(rec.timestampMillis, isArabic))
                KeyValueRow("Counts", "OK=${rec.installedCount}, Skip=${rec.skippedCount}, Fail=${rec.failedCount}")
                if (rec.fileManifestSummary.isNotBlank()) {
                    Text(
                        text = rec.fileManifestSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!rec.failureDetails.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = rec.failureDetails,
                        style = MaterialTheme.typography.labelSmall,
                        color = SaytoColors.ErrorCrimson
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
