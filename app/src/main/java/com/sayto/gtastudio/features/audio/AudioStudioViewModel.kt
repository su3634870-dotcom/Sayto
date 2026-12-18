package com.sayto.gtastudio.features.audio

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sayto.gtastudio.core.constants.AppConstants
import com.sayto.gtastudio.domain.models.ActivityStatus
import com.sayto.gtastudio.domain.models.AudioTrackMetadata
import com.sayto.gtastudio.domain.models.OperationState
import com.sayto.gtastudio.domain.models.RecentProjectEntry
import com.sayto.gtastudio.domain.models.StudioModule
import com.sayto.gtastudio.domain.repositories.ActivityHistoryRepository
import com.sayto.gtastudio.domain.repositories.WorkspaceRepository
import com.sayto.gtastudio.engine.audio.AudioEventReference
import com.sayto.gtastudio.engine.audio.AudioEventsAndWaveformEngine
import com.sayto.gtastudio.engine.audio.AudioMetadataInspector
import com.sayto.gtastudio.engine.audio.AudioTechnicalMetadata
import com.sayto.gtastudio.engine.audio.GtaAudioBankInspection
import com.sayto.gtastudio.engine.audio.GtaAudioBankInspector
import com.sayto.gtastudio.engine.audio.RealAudioConversionEngine
import com.sayto.gtastudio.engine.audio.WavWaveformAnalysis
import com.sayto.gtastudio.storage.documentpicker.SafDocumentHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AudioStudioUiState(
    val loadedTracks: List<AudioTrackMetadata> = emptyList(),
    val selectedTrack: AudioTrackMetadata? = null,
    val comparisonTrack: AudioTrackMetadata? = null,
    val technicalMetadata: AudioTechnicalMetadata? = null,
    val waveformAnalysis: WavWaveformAnalysis? = null,
    val comparisonWaveform: WavWaveformAnalysis? = null,
    val bankInspection: GtaAudioBankInspection? = null,
    val audioEvents: List<AudioEventReference> = emptyList(),
    val audioEventsSearch: String = "",
    val selectedEventAssociation: AudioEventReference? = null,
    val isPlaying: Boolean = false,
    val currentPositionMs: Int = 0,
    val durationMs: Int = 0,
    val volume: Float = 0.85f,
    val loadState: OperationState<AudioTrackMetadata> = OperationState.Idle,
    val exportState: OperationState<String> = OperationState.Idle
) {
    val filteredAudioEvents: List<AudioEventReference>
        get() {
            val q = audioEventsSearch.trim().lowercase()
            if (q.isEmpty()) return audioEvents.take(50)
            return audioEvents.filter {
                it.name.lowercase().contains(q) ||
                    it.id.contains(q) ||
                    it.category.lowercase().contains(q)
            }.take(50)
        }
}

class AudioStudioViewModel(
    private val context: Context,
    private val workspaceRepository: WorkspaceRepository,
    private val activityHistoryRepository: ActivityHistoryRepository,
    private val metadataInspector: AudioMetadataInspector,
    private val conversionEngine: RealAudioConversionEngine
) : ViewModel() {

    private val safHelper = SafDocumentHelper(context)
    private val _uiState = MutableStateFlow(AudioStudioUiState())
    val uiState: StateFlow<AudioStudioUiState> = _uiState.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    fun onAudioFileSelected(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                loadState = OperationState.Loading(),
                exportState = OperationState.Idle,
                bankInspection = null,
                technicalMetadata = null,
                waveformAnalysis = null
            )
            when (val metaRes = workspaceRepository.readFileMetadata(uri)) {
                is OperationState.Success -> {
                    val meta = metaRes.data
                    val ext = meta.extension.lowercase()
                    val isNative = ext in AppConstants.SUPPORTED_AUDIO_EXTENSIONS
                    val isGtaBank = ext in AppConstants.PLANNED_AUDIO_EXTENSIONS

                    if (!isNative) {
                        stopAndReleasePlayer()
                        val bankInfo = if (isGtaBank) {
                            (GtaAudioBankInspector.inspectBank(
                                context, uri, meta.fileName, ext, meta.sizeBytes
                            ) as? OperationState.Success)?.data
                        } else null

                        val track = AudioTrackMetadata(
                            name = meta.fileName,
                            uriString = meta.uriString,
                            extension = ext,
                            sizeBytes = meta.sizeBytes,
                            durationMillis = 0,
                            isNativePlayable = false
                        )
                        _uiState.value = _uiState.value.copy(
                            loadedTracks = (_uiState.value.loadedTracks.filterNot { it.uriString == track.uriString } + track),
                            selectedTrack = track,
                            bankInspection = bankInfo,
                            isPlaying = false,
                            currentPositionMs = 0,
                            durationMs = 0,
                            loadState = if (isGtaBank) {
                                OperationState.NotImplemented("GTA SA Audio Bank (Read-Only)")
                            } else {
                                OperationState.Unsupported(".$ext")
                            }
                        )
                        activityHistoryRepository.recordActivity(
                            actionKey = "audio_loaded",
                            targetName = meta.fileName,
                            module = StudioModule.AUDIO,
                            status = if (isGtaBank) ActivityStatus.INFO else ActivityStatus.WARNING
                        )
                        return@launch
                    }

                    val techMeta = (metadataInspector.inspectAudio(uri, meta.fileName, ext) as? OperationState.Success)?.data
                    val wavAnalysis = if (ext == "wav") AudioEventsAndWaveformEngine.sampleWavWaveform(context, uri) else null
                    prepareNativeMediaPlayer(uri, meta.fileName, ext, meta.sizeBytes, techMeta, wavAnalysis)
                }
                is OperationState.Error -> _uiState.value = _uiState.value.copy(loadState = metaRes)
                else -> Unit
            }
        }
    }

    private suspend fun prepareNativeMediaPlayer(
        uri: Uri,
        fileName: String,
        ext: String,
        sizeBytes: Long,
        techMeta: AudioTechnicalMetadata?,
        wavAnalysis: WavWaveformAnalysis?
    ) {
        stopAndReleasePlayer()
        val playerResult = withContext(Dispatchers.IO) {
            runCatching {
                MediaPlayer().apply {
                    setDataSource(context, uri)
                    prepare()
                }
            }
        }

        val player = playerResult.getOrNull()
        if (player == null) {
            _uiState.value = _uiState.value.copy(
                technicalMetadata = techMeta,
                waveformAnalysis = wavAnalysis,
                loadState = OperationState.Error("Android MediaPlayer could not decode $fileName.")
            )
            return
        }

        mediaPlayer = player
        val vol = _uiState.value.volume
        player.setVolume(vol, vol)
        player.setOnCompletionListener {
            _uiState.value = _uiState.value.copy(isPlaying = false, currentPositionMs = 0)
            progressJob?.cancel()
        }

        val track = AudioTrackMetadata(
            name = fileName,
            uriString = uri.toString(),
            extension = ext,
            sizeBytes = sizeBytes,
            durationMillis = player.duration.coerceAtLeast(0),
            isNativePlayable = true
        )

        _uiState.value = _uiState.value.copy(
            loadedTracks = (_uiState.value.loadedTracks.filterNot { it.uriString == track.uriString } + track),
            selectedTrack = track,
            technicalMetadata = techMeta,
            waveformAnalysis = wavAnalysis,
            isPlaying = false,
            currentPositionMs = 0,
            durationMs = track.durationMillis,
            loadState = OperationState.Success(track)
        )

        activityHistoryRepository.recordRecentProject(
            RecentProjectEntry(
                name = fileName,
                uriString = uri.toString(),
                module = StudioModule.AUDIO,
                extension = ext,
                sizeBytes = sizeBytes,
                openedAtMillis = System.currentTimeMillis()
            )
        )
        activityHistoryRepository.recordActivity(
            actionKey = "audio_loaded",
            targetName = fileName,
            module = StudioModule.AUDIO,
            status = ActivityStatus.SUCCESS
        )
    }

    fun selectTrack(track: AudioTrackMetadata) {
        onAudioFileSelected(Uri.parse(track.uriString))
    }

    fun setComparisonTrack(track: AudioTrackMetadata) {
        viewModelScope.launch {
            val wav = if (track.extension.equals("wav", ignoreCase = true)) {
                AudioEventsAndWaveformEngine.sampleWavWaveform(context, Uri.parse(track.uriString))
            } else null
            _uiState.value = _uiState.value.copy(comparisonTrack = track, comparisonWaveform = wav)
        }
    }

    fun loadAudioEventsFromWorkspace() {
        viewModelScope.launch {
            val ws = workspaceRepository.loadCurrentWorkspace()
            val treeStr = ws.treeUriString ?: return@launch
            val node = withContext(Dispatchers.IO) {
                safHelper.findNodeAtRelativePath(Uri.parse(treeStr), "audio/CONFIG/AudioEvents.txt")
                    ?: safHelper.findNodeAtRelativePath(Uri.parse(treeStr), "data/AudioEvents.txt")
                    ?: safHelper.findNodeAtRelativePath(Uri.parse(treeStr), "AudioEvents.txt")
            } ?: return@launch
            loadAudioEventsFromUri(node.uri)
        }
    }

    fun loadAudioEventsFromUri(uri: Uri) {
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
                }.getOrNull()
            } ?: return@launch
            val parsed = withContext(Dispatchers.Default) {
                AudioEventsAndWaveformEngine.parseAudioEventsText(text)
            }
            _uiState.value = _uiState.value.copy(audioEvents = parsed)
        }
    }

    fun updateAudioEventsSearch(query: String) {
        _uiState.value = _uiState.value.copy(audioEventsSearch = query)
    }

    fun associateAudioEvent(event: AudioEventReference) {
        _uiState.value = _uiState.value.copy(selectedEventAssociation = event)
    }

    fun togglePlayPause() {
        val player = mediaPlayer ?: return
        val selected = _uiState.value.selectedTrack ?: return
        if (!selected.isNativePlayable) return

        if (player.isPlaying) {
            player.pause()
            progressJob?.cancel()
            _uiState.value = _uiState.value.copy(isPlaying = false)
        } else {
            player.start()
            _uiState.value = _uiState.value.copy(isPlaying = true)
            startProgressTicker()
        }
    }

    fun stopPlayback() {
        val player = mediaPlayer ?: return
        if (player.isPlaying) player.pause()
        player.seekTo(0)
        progressJob?.cancel()
        _uiState.value = _uiState.value.copy(isPlaying = false, currentPositionMs = 0)
    }

    fun seekTo(positionMs: Int) {
        val player = mediaPlayer ?: return
        val clamped = positionMs.coerceIn(0, _uiState.value.durationMs.coerceAtLeast(0))
        player.seekTo(clamped)
        _uiState.value = _uiState.value.copy(currentPositionMs = clamped)
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        mediaPlayer?.setVolume(clamped, clamped)
        _uiState.value = _uiState.value.copy(volume = clamped)
    }

    fun exportSelectedAudioTo(destinationUri: Uri) {
        val track = _uiState.value.selectedTrack ?: return
        if (!track.isNativePlayable) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    val src = Uri.parse(track.uriString)
                    context.contentResolver.openInputStream(src)?.use { input ->
                        context.contentResolver.openOutputStream(destinationUri)?.use { output ->
                            input.copyTo(output)
                        }
                    }
                }
            }
        }
    }

    fun convertSelectedAudioToWav(destinationUri: Uri) {
        val track = _uiState.value.selectedTrack ?: return
        if (!track.isNativePlayable) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(exportState = OperationState.Loading())
            when (val res = conversionEngine.convertToWav(Uri.parse(track.uriString), destinationUri)) {
                is OperationState.Success -> _uiState.value = _uiState.value.copy(exportState = OperationState.Success("WAV"))
                is OperationState.Error -> _uiState.value = _uiState.value.copy(exportState = res)
                else -> Unit
            }
        }
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            while (isActive) {
                val player = mediaPlayer ?: break
                if (player.isPlaying) {
                    _uiState.value = _uiState.value.copy(
                        currentPositionMs = player.currentPosition.coerceAtLeast(0)
                    )
                }
                delay(250L)
            }
        }
    }

    private fun stopAndReleasePlayer() {
        progressJob?.cancel()
        progressJob = null
        try { mediaPlayer?.stop() } catch (_: Exception) {}
        try { mediaPlayer?.release() } catch (_: Exception) {}
        mediaPlayer = null
    }

    override fun onCleared() {
        super.onCleared()
        stopAndReleasePlayer()
    }

    class Factory(
        private val context: Context,
        private val workspaceRepository: WorkspaceRepository,
        private val activityHistoryRepository: ActivityHistoryRepository,
        private val metadataInspector: AudioMetadataInspector,
        private val conversionEngine: RealAudioConversionEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AudioStudioViewModel(
                context.applicationContext,
                workspaceRepository,
                activityHistoryRepository,
                metadataInspector,
                conversionEngine
            ) as T
        }
    }
}
