package com.sayto.gtastudio.features.audio

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.sayto.gtastudio.core.utilities.FormatUtils
import com.sayto.gtastudio.domain.models.OperationState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioStudioScreen(
    viewModel: AudioStudioViewModel,
    launchCoordinator: StudioLaunchCoordinator? = null,
    onSendAudioToModManager: ((String, String) -> Unit)? = null,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)
    val strings = LocalAppStrings.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val pendingLaunch = launchCoordinator?.pendingLaunch?.collectAsStateWithLifecycle()?.value
    LaunchedEffect(pendingLaunch) {
        if (pendingLaunch != null && pendingLaunch.targetRoute == Routes.ROUTE_AUDIO_STUDIO) {
            launchCoordinator.consumeForRoute(Routes.ROUTE_AUDIO_STUDIO)?.let {
                viewModel.onAudioFileSelected(it.uri)
            }
        }
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.onAudioFileSelected(uri) }

    val exportCreator = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/*")
    ) { uri -> if (uri != null) viewModel.exportSelectedAudioTo(uri) }

    val wavCreator = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/wav")
    ) { uri -> if (uri != null) viewModel.convertSelectedAudioToWav(uri) }

    val audioEventsPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.loadAudioEventsFromUri(uri) }

    val isArabic = strings.language == com.sayto.gtastudio.domain.models.AppLanguage.ARABIC

    Scaffold(
        modifier = modifier.testTag("audio_studio_screen"),
        containerColor = SaytoColors.DeepCharcoal,
        topBar = {
            StudioModuleTopBar(
                title = strings.audioStudioTitle,
                subtitle = strings.audioStudioDesc,
                onNavigateBack = onNavigateBack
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
                        onClick = { audioPicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.testTag("audio_import_button")
                    ) {
                        Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.importAudioFile)
                    }

                    val selected = uiState.selectedTrack
                    FilledTonalButton(
                        onClick = { if (selected != null) exportCreator.launch(selected.name) },
                        enabled = selected?.isNativePlayable == true,
                        modifier = Modifier.testTag("audio_export_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.exportAudioAction)
                    }

                    OutlinedButton(
                        onClick = {
                            if (selected != null) {
                                val base = selected.name.substringBeforeLast('.')
                                wavCreator.launch("${base}.wav")
                            }
                        },
                        enabled = selected?.isNativePlayable == true,
                        modifier = Modifier.testTag("audio_convert_wav_button")
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.exportAsWavAction)
                    }

                    if (onSendAudioToModManager != null) {
                        FilledTonalButton(
                            onClick = {
                                if (selected != null) {
                                    onSendAudioToModManager(selected.uriString, selected.name)
                                }
                            },
                            enabled = selected?.isNativePlayable == true,
                            modifier = Modifier.testTag("audio_send_to_mod_manager")
                        ) {
                            Text(strings.installAudioInModManagerAction)
                        }
                    }
                }
            }

            when (val ex = uiState.exportState) {
                is OperationState.Success -> item {
                    NoticeBanner(
                        icon = Icons.Default.CheckCircle,
                        message = strings.audioWavExportSuccess,
                        accentColor = SaytoColors.SuccessGreen,
                        containerColor = SaytoColors.SuccessContainer
                    )
                }
                is OperationState.Error -> item {
                    NoticeBanner(
                        icon = Icons.Default.WarningAmber,
                        message = ex.message,
                        accentColor = SaytoColors.ErrorCrimson,
                        containerColor = SaytoColors.ErrorContainer
                    )
                }
                else -> Unit
            }

            val selected = uiState.selectedTrack
            if (selected == null) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Default.GraphicEq,
                        title = strings.audioEmptyTitle,
                        description = strings.audioEmptyDesc
                    )
                }
            } else {
                item {
                    WorkstationPanel(borderColor = SaytoColors.AccentBlueBorder.copy(alpha = 0.5f)) {
                        SectionHeader(
                            title = strings.audioInfoTitle,
                            icon = Icons.Default.AudioFile,
                            trailing = {
                                StatusPill(
                                    label = selected.extension.uppercase(),
                                    foregroundColor = if (selected.isNativePlayable) SaytoColors.SuccessGreen else SaytoColors.WarningAmber,
                                    backgroundColor = if (selected.isNativePlayable) SaytoColors.SuccessContainer else SaytoColors.WarningContainer
                                )
                            }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        KeyValueRow(strings.fileNameField, selected.name, monospaceValue = true)
                        KeyValueRow(strings.fileSizeField, FormatUtils.formatFileSize(selected.sizeBytes))

                        uiState.technicalMetadata?.let { tech ->
                            KeyValueRow(strings.audioMimeLabel, tech.mimeType, monospaceValue = true)
                            KeyValueRow(strings.audioSampleRateLabel, "${tech.sampleRateHz} Hz", monospaceValue = true)
                            KeyValueRow(strings.audioChannelsLabel, tech.channelCount.toString(), monospaceValue = true)
                            if (tech.bitrateBps > 0) {
                                KeyValueRow(strings.audioBitrateLabel, "${tech.bitrateBps / 1000} kbps", monospaceValue = true)
                            }
                            KeyValueRow(strings.audioValidationLabel, tech.validationNote)
                        }

                        uiState.waveformAnalysis?.let { wf ->
                            Spacer(modifier = Modifier.height(10.dp))
                            KeyValueRow(
                                "WAV PCM Peak / RMS",
                                "${(wf.peakNormalized * 100).toInt()}% / ${(wf.rmsNormalized * 100).toInt()}% (${wf.bitsPerSample}-bit)",
                                monospaceValue = true
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            AudioWaveformCanvas(peaks = wf.peaks64)
                        }

                        uiState.bankInspection?.let { bank ->
                            Spacer(modifier = Modifier.height(8.dp))
                            KeyValueRow("Format", bank.formatTag, monospaceValue = true)
                            KeyValueRow("Detected Records", bank.detectedRecordsCount.toString(), monospaceValue = true)
                            bank.sampleRecordSummary.forEach { sample ->
                                KeyValueRow("Sample", sample, monospaceValue = true)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            NoticeBanner(
                                icon = Icons.Default.Info,
                                message = bank.summaryNote,
                                accentColor = SaytoColors.WarningAmber,
                                containerColor = SaytoColors.WarningContainer
                            )
                        }

                        if (selected.isNativePlayable) {
                            Spacer(modifier = Modifier.height(12.dp))
                            SectionHeader(title = strings.audioPlaybackTitle, icon = Icons.Default.GraphicEq)
                            Spacer(modifier = Modifier.height(8.dp))

                            val dur = uiState.durationMs.coerceAtLeast(1)
                            Slider(
                                value = uiState.currentPositionMs.toFloat(),
                                onValueChange = { viewModel.seekTo(it.toInt()) },
                                valueRange = 0f..dur.toFloat(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = FormatUtils.formatDurationMillis(uiState.currentPositionMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = FormatUtils.formatDurationMillis(uiState.durationMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { viewModel.togglePlayPause() },
                                    modifier = Modifier.testTag("audio_play_pause_button")
                                ) {
                                    Icon(
                                        imageVector = if (uiState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (uiState.isPlaying) strings.pauseLabel else strings.playLabel)
                                }

                                OutlinedButton(
                                    onClick = { viewModel.stopPlayback() },
                                    modifier = Modifier.testTag("audio_stop_button")
                                ) {
                                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.stopLabel)
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = strings.volumeLabel,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Slider(
                                    value = uiState.volume,
                                    onValueChange = { viewModel.setVolume(it) },
                                    valueRange = 0f..1f,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.comparisonTrack != null && selected != null) {
                val cmp = uiState.comparisonTrack!!
                item {
                    WorkstationPanel {
                        SectionHeader(
                            title = if (isArabic) "مقارنة المسارين (A vs B)" else "Track A vs B Comparison",
                            icon = Icons.Default.GraphicEq
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        KeyValueRow("Track A", "${selected.name} • ${FormatUtils.formatDurationMillis(selected.durationMillis)} (${FormatUtils.formatFileSize(selected.sizeBytes)})", monospaceValue = true)
                        KeyValueRow("Track B", "${cmp.name} • ${FormatUtils.formatDurationMillis(cmp.durationMillis)} (${FormatUtils.formatFileSize(cmp.sizeBytes)})", monospaceValue = true)
                        uiState.comparisonWaveform?.let { cwf ->
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Track B Waveform (RMS ${(cwf.rmsNormalized * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall)
                            AudioWaveformCanvas(peaks = cwf.peaks64)
                        }
                    }
                }
            }

            // AudioEvents.txt Reference & Association
            item {
                WorkstationPanel {
                    SectionHeader(
                        title = if (isArabic) "مرجع أحداث الصوت (AudioEvents.txt)" else "GTA SA AudioEvents.txt Reference",
                        icon = Icons.Default.Info
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = viewModel::loadAudioEventsFromWorkspace) {
                            Text(if (isArabic) "تحميل من مساحة العمل" else "Load from Workspace")
                        }
                        OutlinedButton(onClick = { audioEventsPicker.launch(arrayOf("text/*", "*/*")) }) {
                            Text(if (isArabic) "فتح AudioEvents.txt" else "Pick AudioEvents.txt")
                        }
                    }
                    uiState.selectedEventAssociation?.let { ev ->
                        Spacer(modifier = Modifier.height(8.dp))
                        NoticeBanner(
                            icon = Icons.Default.CheckCircle,
                            message = if (isArabic) "مرتبط بالحدث: ${ev.name} (#${ev.id} • ${ev.category})"
                            else "Linked Event: ${ev.name} (ID #${ev.id} • ${ev.category})",
                            accentColor = SaytoColors.CyanBlue,
                            containerColor = SaytoColors.CyanBlueMuted
                        )
                    }
                    if (uiState.audioEvents.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        androidx.compose.material3.OutlinedTextField(
                            value = uiState.audioEventsSearch,
                            onValueChange = viewModel::updateAudioEventsSearch,
                            label = { Text(if (isArabic) "بحث في أحداث الصوت..." else "Search sound events...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        uiState.filteredAudioEvents.take(10).forEach { ev ->
                            Surface(
                                onClick = { viewModel.associateAudioEvent(ev) },
                                shape = MaterialTheme.shapes.small,
                                color = SaytoColors.CharcoalElevated,
                                border = BorderStroke(1.dp, SaytoColors.SubtleBlueGreyBorder),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${ev.id} • ${ev.name}", style = MaterialTheme.typography.bodySmall)
                                    Text(ev.category, style = MaterialTheme.typography.labelSmall, color = SaytoColors.CyanBlue)
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.loadedTracks.isNotEmpty()) {
                item {
                    SectionHeader(title = strings.audioBrowserTitle, icon = Icons.Default.AudioFile)
                }
                items(uiState.loadedTracks, key = { it.uriString }) { track ->
                    Surface(
                        onClick = { viewModel.selectTrack(track) },
                        shape = MaterialTheme.shapes.small,
                        color = if (track.uriString == selected?.uriString) SaytoColors.DarkNavyElevated else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, SaytoColors.SubtleBlueGreyBorder)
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
                                    text = track.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = FormatUtils.formatFileSize(track.sizeBytes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (uiState.loadedTracks.size > 1 && track.uriString != selected?.uriString) {
                                    OutlinedButton(onClick = { viewModel.setComparisonTrack(track) }) {
                                        Text("Compare")
                                    }
                                }
                                StatusPill(
                                    label = track.extension.uppercase(),
                                    foregroundColor = SaytoColors.CyanBlue,
                                    backgroundColor = SaytoColors.CyanBlueMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioWaveformCanvas(peaks: List<Float>) {
    androidx.compose.foundation.Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
    ) {
        if (peaks.isEmpty()) return@Canvas
        val barWidth = (size.width / peaks.size).coerceAtLeast(2f)
        val centerY = size.height / 2f
        peaks.forEachIndexed { idx, amp ->
            val halfH = (amp.coerceIn(0.05f, 1f) * centerY * 0.9f)
            val x = idx * barWidth + barWidth * 0.2f
            drawRect(
                color = SaytoColors.CyanBlue,
                topLeft = androidx.compose.ui.geometry.Offset(x, centerY - halfH),
                size = androidx.compose.ui.geometry.Size((barWidth * 0.65f).coerceAtLeast(1.5f), halfH * 2f)
            )
        }
    }
}
