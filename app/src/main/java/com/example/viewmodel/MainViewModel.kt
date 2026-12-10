package com.example.viewmodel

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.StudioRoomApp
import com.example.data.AudioAlbumGroup
import com.example.data.AudioArtistGroup
import com.example.data.AudioFolderGroup
import com.example.data.AudioTrack
import com.example.data.PlaylistWithTracks
import com.example.data.PlaylistFilter
import com.example.dsp.DspParams
import com.example.dsp.DspTelemetry
import com.example.dsp.EqBandConfig
import com.example.dsp.LoopAction
import com.example.dsp.LoopController
import com.example.dsp.LoopPhase
import com.example.dsp.LoopPoints
import com.example.dsp.LoopState
import com.example.dsp.StudioPreset
import com.example.dsp.TrackAnalysis
import com.example.dsp.UserPreset
import com.example.playback.OutputRouteInfo
import com.example.playback.PlaybackMapper
import com.example.playback.StudioPlaybackService
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class LibraryFilterTab(val label: String) {
    TRACKS("Tracks"),
    FOLDERS("Folders"),
    ALBUMS("Albums"),
    ARTISTS("Artists")
}

data class PlaybackUiState(
    val isPlaying: Boolean = false,
    val currentTrack: AudioTrack? = null,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val queue: List<AudioTrack> = emptyList(),
    val currentIndex: Int = -1,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as StudioRoomApp
    private val dspEngine = app.dspEngine
    private val telemetryCollector = app.telemetryCollector
    private val dspPreferences = app.dspPreferences
    private val settingsStore = app.settingsStore
    private val trackAnalyzer = app.trackAnalyzer
    private val audioScanner = app.audioScanner
    private val playlistRepo = app.playlistRepository

    val outputRoute: StateFlow<OutputRouteInfo> = app.audioRouteMonitor.route

    private val _dspParams = MutableStateFlow(DspParams())
    val dspParams: StateFlow<DspParams> = _dspParams.asStateFlow()

    private val _telemetry = MutableStateFlow(DspTelemetry())
    val telemetry: StateFlow<DspTelemetry> = _telemetry.asStateFlow()

    private val _playbackState = MutableStateFlow(PlaybackUiState())
    val playbackState: StateFlow<PlaybackUiState> = _playbackState.asStateFlow()

    private val _allTracks = MutableStateFlow<List<AudioTrack>>(emptyList())
    val allTracks: StateFlow<List<AudioTrack>> = _allTracks.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _libraryTab = MutableStateFlow(LibraryFilterTab.TRACKS)
    val libraryTab: StateFlow<LibraryFilterTab> = _libraryTab.asStateFlow()

    private val _selectedFolderPath = MutableStateFlow<String?>(null)
    val selectedFolderPath: StateFlow<String?> = _selectedFolderPath.asStateFlow()

    private val _selectedAlbumId = MutableStateFlow<Long?>(null)
    val selectedAlbumId: StateFlow<Long?> = _selectedAlbumId.asStateFlow()

    private val _selectedArtist = MutableStateFlow<String?>(null)
    val selectedArtist: StateFlow<String?> = _selectedArtist.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _hasAudioPermission = MutableStateFlow(false)
    val hasAudioPermission: StateFlow<Boolean> = _hasAudioPermission.asStateFlow()

    // --- Release 2.0 state: loops, user presets, analysis, playlist filter ---

    private val _loopState = MutableStateFlow(LoopState())
    val loopState: StateFlow<LoopState> = _loopState.asStateFlow()

    private val _userPresets = MutableStateFlow<List<UserPreset>>(emptyList())
    val userPresets: StateFlow<List<UserPreset>> = _userPresets.asStateFlow()

    private val _trackAnalyses = MutableStateFlow<Map<String, TrackAnalysis>>(emptyMap())
    val trackAnalyses: StateFlow<Map<String, TrackAnalysis>> = _trackAnalyses.asStateFlow()

    private val _analyzingUris = MutableStateFlow<Set<String>>(emptySet())
    val analyzingUris: StateFlow<Set<String>> = _analyzingUris.asStateFlow()

    private val _playlistFilter = MutableStateFlow(PlaylistFilter())
    val playlistFilter: StateFlow<PlaylistFilter> = _playlistFilter.asStateFlow()

    val playlists: StateFlow<List<PlaylistWithTracks>> = playlistRepo.playlists.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val filteredTracks: StateFlow<List<AudioTrack>> = combine(_allTracks, _searchQuery) { tracks, q ->
        val query = q.trim()
        if (query.isEmpty()) {
            tracks
        } else {
            tracks.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.artist.contains(query, ignoreCase = true) ||
                    it.album.contains(query, ignoreCase = true) ||
                    it.folderName.contains(query, ignoreCase = true) ||
                    it.formatLabel.contains(query, ignoreCase = true)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val folderGroups: StateFlow<List<AudioFolderGroup>> = filteredTracks.combine(_libraryTab) { tracks, _ ->
        tracks.groupBy { it.folderPath }
            .entries
            .sortedBy { it.key.lowercase() }
            .map { (path, list) ->
                AudioFolderGroup(
                    folderPath = path,
                    folderName = list.firstOrNull()?.folderName ?: path,
                    tracks = list
                )
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val albumGroups: StateFlow<List<AudioAlbumGroup>> = filteredTracks.combine(_libraryTab) { tracks, _ ->
        tracks.groupBy { it.albumId to it.album }
            .entries
            .sortedBy { it.key.second.lowercase() }
            .map { (key, list) ->
                AudioAlbumGroup(
                    albumId = key.first,
                    albumName = key.second,
                    artistName = list.firstOrNull()?.artist ?: "Unknown Artist",
                    artUri = list.firstNotNullOfOrNull { it.albumArtUri },
                    tracks = list
                )
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val artistGroups: StateFlow<List<AudioArtistGroup>> = filteredTracks.combine(_libraryTab) { tracks, _ ->
        tracks.groupBy { it.artist }
            .entries
            .sortedBy { it.key.lowercase() }
            .map { (artist, list) ->
                AudioArtistGroup(artistName = artist, tracks = list)
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var positionJob: Job? = null
    private var telemetryJob: Job? = null
    private var saveDspJob: Job? = null
    private var analysisJob: Job? = null
    private var pendingAnalysisKey: String? = null
    private var lastLoopSeekAt = 0L
    private var isUiVisible = true

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncPlaybackState()
            updateTelemetryLoop()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncPlaybackState()
            enrichCurrentTrackMetadata()
            resetLoopsForNewTrack()
            _playbackState.value.currentTrack?.let { analyzeTrack(it) }
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            syncPlaybackState()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncPlaybackState()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            syncPlaybackState()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            syncPlaybackState()
        }
    }

    init {
        viewModelScope.launch {
            val saved = dspPreferences.dspParamsFlow.first()
            _dspParams.value = saved
            dspEngine.updateParams(saved)
            applyPlaybackParameters(saved)
        }
        viewModelScope.launch {
            _userPresets.value = settingsStore.userPresets.first()
            _trackAnalyses.value = settingsStore.analysisCache.first()
            _playlistFilter.value = settingsStore.playlistFilter.first()
        }
        connectMediaController()
    }

    fun setAudioPermissionState(granted: Boolean) {
        val wasGranted = _hasAudioPermission.value
        _hasAudioPermission.value = granted
        if (granted && (!wasGranted || _allTracks.value.isEmpty())) {
            scanDeviceAudio()
        }
    }

    fun onUiResumed(resumed: Boolean) {
        isUiVisible = resumed
        if (resumed) {
            app.audioRouteMonitor.refresh()
        }
        updateTelemetryLoop()
    }

    private fun connectMediaController() {
        val token = SessionToken(app, ComponentName(app, StudioPlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching {
                val controller = future.get()
                mediaController = controller
                controller.addListener(playerListener)
                applyPlaybackParameters(_dspParams.value)
                syncPlaybackState()
                enrichCurrentTrackMetadata()
                startPositionLoop()
                updateTelemetryLoop()
            }
        }, MoreExecutors.directExecutor())
    }

    private fun startPositionLoop() {
        positionJob?.cancel()
        positionJob = viewModelScope.launch {
            while (isActive) {
                val player = mediaController
                if (player != null && player.isPlaying) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val dur = player.duration.takeIf { it > 0L } ?: _playbackState.value.durationMs
                    _playbackState.value = _playbackState.value.copy(
                        currentPositionMs = pos,
                        durationMs = dur
                    )
                    enforceLoops(player, pos)
                }
                // Loop cycling needs a tight tick so short A→B regions stay in time;
                // otherwise 250 ms is plenty and saves battery.
                delay(if (_loopState.value.isActive) 60L else 250L)
            }
        }
    }

    // --- A/B/C/D Loop controls ---

    private fun enforceLoops(player: MediaController, positionMs: Long) {
        val state = _loopState.value
        if (!state.isActive) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastLoopSeekAt < LoopController.SEEK_GRACE_MS) return

        when (val action = LoopController.nextAction(positionMs, state.points, state.phase)) {
            null -> Unit
            is LoopAction.SwitchPhase -> {
                _loopState.value = state.copy(phase = action.phase)
            }
            is LoopAction.SeekTo -> {
                player.seekTo(action.positionMs.coerceAtLeast(0L))
                lastLoopSeekAt = now
                _loopState.value = state.copy(phase = action.phase)
            }
        }
    }

    fun setLoopPoint(point: Char) {
        val pos = _playbackState.value.currentPositionMs.coerceAtLeast(0L)
        val cur = _loopState.value.points
        val next = when (point.uppercaseChar()) {
            'A' -> cur.copy(a = pos)
            'B' -> cur.copy(b = pos)
            'C' -> cur.copy(c = pos)
            'D' -> cur.copy(d = pos)
            else -> cur
        }
        _loopState.value = _loopState.value.copy(points = next)
    }

    fun clearLoopPoint(point: Char) {
        val cur = _loopState.value.points
        val next = when (point.uppercaseChar()) {
            'A' -> cur.copy(a = null)
            'B' -> cur.copy(b = null)
            'C' -> cur.copy(c = null)
            'D' -> cur.copy(d = null)
            else -> cur
        }
        _loopState.value = _loopState.value.copy(points = next)
    }

    fun clearAllLoops() {
        _loopState.value = LoopState()
    }

    fun toggleLoopCycling() {
        val cur = _loopState.value
        _loopState.value = cur.copy(cycling = !cur.cycling)
    }

    private fun resetLoopsForNewTrack() {
        _loopState.value = LoopState()
    }

    // --- User presets (save / apply / delete) ---

    fun saveUserPreset(name: String) {
        val cleanName = name.trim().ifBlank { "Preset" }
        val preset = UserPreset(
            id = "p${System.currentTimeMillis()}${(Math.random() * 1000).toInt()}",
            name = cleanName,
            params = _dspParams.value,
            createdAt = System.currentTimeMillis()
        )
        val next = _userPresets.value + preset
        _userPresets.value = next
        viewModelScope.launch { settingsStore.saveUserPresets(next) }
    }

    fun applyUserPreset(preset: UserPreset) {
        val restored = preset.params
        applyDspParams(restored)
        applyPlaybackParameters(restored)
    }

    fun deleteUserPreset(id: String) {
        val next = _userPresets.value.filterNot { it.id == id }
        _userPresets.value = next
        viewModelScope.launch { settingsStore.saveUserPresets(next) }
    }

    // --- BPM / Key analysis ---

    fun analysisFor(track: AudioTrack?): TrackAnalysis? {
        if (track == null) return null
        return _trackAnalyses.value[track.contentUri.toString()]
    }

    fun isAnalyzing(track: AudioTrack?): Boolean {
        if (track == null) return false
        return track.contentUri.toString() in _analyzingUris.value
    }

    private fun analyzeTrack(track: AudioTrack) {
        val key = track.contentUri.toString()
        if (_trackAnalyses.value.containsKey(key)) return
        if (key in _analyzingUris.value) return
        // Clear the in-flight marker of the previous track before cancelling its job,
        // otherwise that row would show "ANALYZING…" forever.
        pendingAnalysisKey?.let { _analyzingUris.value = _analyzingUris.value - it }
        analysisJob?.cancel()
        pendingAnalysisKey = key
        _analyzingUris.value = _analyzingUris.value + key
        analysisJob = viewModelScope.launch {
            val result = trackAnalyzer.analyze(track.contentUri)
            _analyzingUris.value = _analyzingUris.value - key
            if (pendingAnalysisKey == key) pendingAnalysisKey = null
            if (result != null) {
                val next = _trackAnalyses.value + (key to result)
                _trackAnalyses.value = next
                if (_playbackState.value.currentTrack?.contentUri == track.contentUri) {
                    settingsStore.saveAnalysisCache(next)
                }
            }
        }
    }

    // --- Playlist short-track filter ---

    fun setPlaylistFilterEnabled(enabled: Boolean) {
        val next = _playlistFilter.value.copy(enabled = enabled)
        _playlistFilter.value = next
        viewModelScope.launch { settingsStore.setPlaylistFilterEnabled(enabled) }
    }

    fun setPlaylistFilterSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(1, 3600)
        val next = _playlistFilter.value.copy(minSeconds = clamped)
        _playlistFilter.value = next
        viewModelScope.launch { settingsStore.setPlaylistFilterSeconds(clamped) }
    }

    private fun updateTelemetryLoop() {
        val shouldRun = isUiVisible && (_playbackState.value.isPlaying)
        telemetryCollector.isActive = shouldRun
        if (shouldRun) {
            if (telemetryJob?.isActive == true) return
            telemetryJob = viewModelScope.launch(Dispatchers.Default) {
                while (isActive && telemetryCollector.isActive) {
                    val snapshot = telemetryCollector.computeTelemetry()
                    _telemetry.value = snapshot
                    delay(42L) // ~24 fps smooth low-CPU visualizers
                }
            }
        } else {
            telemetryJob?.cancel()
            telemetryJob = null
        }
    }

    private fun syncPlaybackState() {
        val player = mediaController ?: return
        val count = player.mediaItemCount
        val queueList = ArrayList<AudioTrack>(count)
        for (i in 0 until count) {
            queueList.add(PlaybackMapper.fromMediaItem(player.getMediaItemAt(i)))
        }
        val idx = player.currentMediaItemIndex.takeIf { it in queueList.indices } ?: -1
        val current = if (idx >= 0) queueList[idx] else null
        val duration = player.duration.takeIf { it > 0L } ?: current?.durationMs ?: 0L

        _playbackState.value = _playbackState.value.copy(
            isPlaying = player.isPlaying,
            currentTrack = preserveEnrichedTrack(current, _playbackState.value.currentTrack),
            currentPositionMs = player.currentPosition.coerceAtLeast(0L),
            durationMs = duration,
            queue = queueList,
            currentIndex = idx,
            shuffleEnabled = player.shuffleModeEnabled,
            repeatMode = player.repeatMode
        )
    }

    private fun preserveEnrichedTrack(incoming: AudioTrack?, existing: AudioTrack?): AudioTrack? {
        if (incoming == null) return null
        return if (existing != null && existing.contentUri == incoming.contentUri && existing.sampleRateHz > 0) {
            incoming.copy(sampleRateHz = existing.sampleRateHz, bitrateKbps = existing.bitrateKbps)
        } else {
            incoming
        }
    }

    private fun enrichCurrentTrackMetadata() {
        val current = _playbackState.value.currentTrack ?: return
        viewModelScope.launch {
            val enriched = audioScanner.enrichTechnicalDetails(current)
            if (_playbackState.value.currentTrack?.contentUri == enriched.contentUri) {
                _playbackState.value = _playbackState.value.copy(currentTrack = enriched)
            }
        }
    }

    // --- DSP Controls ---

    fun selectPreset(preset: StudioPreset) {
        val current = _dspParams.value
        val updated = if (preset == StudioPreset.BYPASS_AB) {
            current.copy(preset = preset, isBypassed = true)
        } else {
            DspParams.forPreset(preset, current)
        }
        applyDspParams(updated)
    }

    fun toggleBypassAB() {
        val current = _dspParams.value
        val nextBypass = !current.isBypassed
        val nextPreset = if (nextBypass) {
            StudioPreset.BYPASS_AB
        } else if (current.preset == StudioPreset.BYPASS_AB) {
            StudioPreset.NEARFIELD_STUDIO
        } else {
            current.preset
        }
        applyDspParams(current.copy(preset = nextPreset, isBypassed = nextBypass))
    }

    fun updateCrossfeed(value: Float) {
        val cur = _dspParams.value
        applyDspParams(cur.copy(crossfeedAmount = value.coerceIn(0f, 1f), isBypassed = false))
    }

    fun updateRoomSpace(value: Float) {
        val cur = _dspParams.value
        applyDspParams(cur.copy(roomSpace = value.coerceIn(0f, 1f), isBypassed = false))
    }

    fun updateReverbAmount(value: Float) {
        val cur = _dspParams.value
        applyDspParams(cur.copy(reverbAmount = value.coerceIn(0f, 1f), isBypassed = false))
    }

    fun updateReverbDecay(value: Float) {
        val cur = _dspParams.value
        applyDspParams(cur.copy(reverbDecay = value.coerceIn(0f, 1f), isBypassed = false))
    }

    fun updateStereoWidth(value: Float) {
        val cur = _dspParams.value
        applyDspParams(cur.copy(stereoWidth = value.coerceIn(0.5f, 1.6f), isBypassed = false))
    }

    fun updateSubBass(db: Float) {
        val cur = _dspParams.value
        applyDspParams(cur.copy(subBassDb = db.coerceIn(-6f, 6f), isBypassed = false))
    }

    fun updatePresence(db: Float) {
        val cur = _dspParams.value
        applyDspParams(cur.copy(presenceDb = db.coerceIn(-4f, 6f), isBypassed = false))
    }

    fun updateEqBand(bandIndex: Int, gainDb: Float) {
        if (bandIndex !in 0 until EqBandConfig.BAND_COUNT) return
        val cur = _dspParams.value
        val nextBands = cur.eqBandsDb.toMutableList()
        while (nextBands.size < EqBandConfig.BAND_COUNT) nextBands.add(0f)
        nextBands[bandIndex] = gainDb.coerceIn(EqBandConfig.MIN_DB, EqBandConfig.MAX_DB)
        applyDspParams(cur.copy(eqBandsDb = nextBands, isBypassed = false))
    }

    fun resetEq() {
        val cur = _dspParams.value
        applyDspParams(cur.copy(eqBandsDb = List(EqBandConfig.BAND_COUNT) { 0f }))
    }

    fun updateSpeed(speed: Float) {
        val cur = _dspParams.value
        val clamped = speed.coerceIn(0.5f, 2.0f)
        val nextPitch = if (cur.linkPitchAndSpeed) {
            DspParams.speedToSemitones(clamped)
        } else {
            cur.pitchSemitones
        }
        val next = cur.copy(playbackSpeed = clamped, pitchSemitones = nextPitch)
        applyDspParams(next)
        applyPlaybackParameters(next)
    }

    fun updatePitchSemitones(semitones: Float) {
        val cur = _dspParams.value
        val clamped = semitones.coerceIn(-12f, 12f)
        val nextSpeed = if (cur.linkPitchAndSpeed) {
            DspParams.semitonesToPitchRatio(clamped)
        } else {
            cur.playbackSpeed
        }
        val next = cur.copy(playbackSpeed = nextSpeed, pitchSemitones = clamped)
        applyDspParams(next)
        applyPlaybackParameters(next)
    }

    fun toggleLinkPitchAndSpeed() {
        val cur = _dspParams.value
        val nextLink = !cur.linkPitchAndSpeed
        val next = if (nextLink) {
            if (kotlin.math.abs(cur.playbackSpeed - 1.0f) < 0.01f && kotlin.math.abs(cur.pitchSemitones) > 0.05f) {
                cur.copy(
                    linkPitchAndSpeed = true,
                    playbackSpeed = DspParams.semitonesToPitchRatio(cur.pitchSemitones)
                )
            } else {
                cur.copy(
                    linkPitchAndSpeed = true,
                    pitchSemitones = DspParams.speedToSemitones(cur.playbackSpeed)
                )
            }
        } else {
            cur.copy(linkPitchAndSpeed = false)
        }
        applyDspParams(next)
        applyPlaybackParameters(next)
    }

    fun resetSpeedAndPitch() {
        val cur = _dspParams.value
        val next = cur.copy(playbackSpeed = 1.0f, pitchSemitones = 0.0f)
        applyDspParams(next)
        applyPlaybackParameters(next)
    }

    // --- FX rack controls (0% = effect off) ---

    fun updateDrive(value: Float) {
        val cur = _dspParams.value
        applyDspParams(cur.copy(driveAmount = value.coerceIn(0f, 1f), isBypassed = false))
    }

    fun updateBitCrush(value: Float) {
        val cur = _dspParams.value
        applyDspParams(cur.copy(bitCrushAmount = value.coerceIn(0f, 1f), isBypassed = false))
    }

    fun updateTremoloDepth(value: Float) {
        val cur = _dspParams.value
        applyDspParams(cur.copy(tremoloDepth = value.coerceIn(0f, 1f), isBypassed = false))
    }

    fun updateTremoloRate(value: Float) {
        val cur = _dspParams.value
        applyDspParams(cur.copy(tremoloRateHz = value.coerceIn(0.5f, 14f), isBypassed = false))
    }

    fun updatePhaser(value: Float) {
        val cur = _dspParams.value
        applyDspParams(cur.copy(phaserAmount = value.coerceIn(0f, 1f), isBypassed = false))
    }

    fun updateFlanger(value: Float) {
        val cur = _dspParams.value
        applyDspParams(cur.copy(flangerAmount = value.coerceIn(0f, 1f), isBypassed = false))
    }

    fun updateChorus(value: Float) {
        val cur = _dspParams.value
        applyDspParams(cur.copy(chorusAmount = value.coerceIn(0f, 1f), isBypassed = false))
    }

    private fun applyPlaybackParameters(params: DspParams) {
        mediaController?.setPlaybackParameters(
            PlaybackParameters(
                params.playbackSpeed.coerceIn(0.5f, 2.0f),
                params.pitchRatio.coerceIn(0.5f, 2.0f)
            )
        )
    }

    private fun applyDspParams(params: DspParams) {
        _dspParams.value = params
        dspEngine.updateParams(params)
        saveDspJob?.cancel()
        saveDspJob = viewModelScope.launch {
            delay(180L)
            dspPreferences.saveParams(params)
        }
    }

    // --- Library & Scanning ---

    fun scanDeviceAudio() {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            val scanned = audioScanner.scanDeviceAudio()
            val existingPicked = _allTracks.value.filter { it.id < 0L }
            _allTracks.value = (scanned + existingPicked).distinctBy { it.contentUri }
            _isScanning.value = false
        }
    }

    fun importPickedFiles(uris: List<Uri>, playImmediately: Boolean = true) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isScanning.value = true
            val imported = uris.mapNotNull { audioScanner.inspectSingleUri(it) }
            if (imported.isNotEmpty()) {
                _allTracks.value = (imported + _allTracks.value).distinctBy { it.contentUri }
                if (playImmediately) {
                    playTracks(imported, 0)
                }
            }
            _isScanning.value = false
        }
    }

    fun importPickedFolder(treeUri: Uri) {
        viewModelScope.launch {
            _isScanning.value = true
            val folderTracks = audioScanner.scanSafTree(treeUri)
            if (folderTracks.isNotEmpty()) {
                _allTracks.value = (_allTracks.value + folderTracks).distinctBy { it.contentUri }
            }
            _isScanning.value = false
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectLibraryTab(tab: LibraryFilterTab) {
        _libraryTab.value = tab
        _selectedFolderPath.value = null
        _selectedAlbumId.value = null
        _selectedArtist.value = null
    }

    fun openFolder(path: String?) {
        _selectedFolderPath.value = path
    }

    fun openAlbum(albumId: Long?) {
        _selectedAlbumId.value = albumId
    }

    fun openArtist(artist: String?) {
        _selectedArtist.value = artist
    }

    // --- Transport & Queue Controls ---

    fun playTracks(tracks: List<AudioTrack>, startIndex: Int = 0) {
        val player = mediaController ?: return
        if (tracks.isEmpty()) return
        val clampedIndex = startIndex.coerceIn(0, tracks.lastIndex)
        val mediaItems = tracks.map { PlaybackMapper.toMediaItem(it) }
        player.setMediaItems(mediaItems, clampedIndex, 0L)
        player.prepare()
        player.play()
    }

    fun togglePlayPause() {
        val player = mediaController ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0) {
                player.prepare()
            }
            player.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val player = mediaController ?: return
        player.seekTo(positionMs.coerceAtLeast(0L))
        _playbackState.value = _playbackState.value.copy(currentPositionMs = positionMs)
    }

    fun seekNext() {
        val player = mediaController ?: return
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
        }
    }

    fun seekPrevious() {
        val player = mediaController ?: return
        if (player.currentPosition > 3000L) {
            player.seekTo(0L)
        } else if (player.hasPreviousMediaItem()) {
            player.seekToPreviousMediaItem()
        } else {
            player.seekTo(0L)
        }
    }

    fun toggleShuffle() {
        val player = mediaController ?: return
        player.shuffleModeEnabled = !player.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        val player = mediaController ?: return
        player.repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun addToQueue(track: AudioTrack) {
        val player = mediaController ?: return
        val item = PlaybackMapper.toMediaItem(track)
        player.addMediaItem(item)
        if (player.mediaItemCount == 1) {
            player.prepare()
        }
    }

    fun playNext(track: AudioTrack) {
        val player = mediaController ?: return
        val item = PlaybackMapper.toMediaItem(track)
        val insertIndex = if (player.mediaItemCount == 0) 0 else (player.currentMediaItemIndex + 1).coerceAtMost(player.mediaItemCount)
        player.addMediaItem(insertIndex, item)
        if (player.mediaItemCount == 1) {
            player.prepare()
        }
    }

    fun jumpToQueueIndex(index: Int) {
        val player = mediaController ?: return
        if (index in 0 until player.mediaItemCount) {
            player.seekTo(index, 0L)
            player.prepare()
            player.play()
        }
    }

    fun removeFromQueue(index: Int) {
        val player = mediaController ?: return
        if (index in 0 until player.mediaItemCount) {
            player.removeMediaItem(index)
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val player = mediaController ?: return
        val count = player.mediaItemCount
        if (fromIndex in 0 until count && toIndex in 0 until count && fromIndex != toIndex) {
            player.moveMediaItem(fromIndex, toIndex)
        }
    }

    fun clearQueue() {
        val player = mediaController ?: return
        player.clearMediaItems()
        player.stop()
    }

    // --- Playlists (Room) ---

    fun createPlaylist(name: String) {
        viewModelScope.launch {
            playlistRepo.createPlaylist(name)
        }
    }

    fun createPlaylistAndAddTrack(name: String, track: AudioTrack) {
        viewModelScope.launch {
            val id = playlistRepo.createPlaylist(name)
            playlistRepo.addTrackToPlaylist(id, track)
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            playlistRepo.deletePlaylist(playlistId)
        }
    }

    fun addTrackToPlaylist(playlistId: Long, track: AudioTrack) {
        viewModelScope.launch {
            playlistRepo.addTrackToPlaylist(playlistId, track)
        }
    }

    fun removeTrackFromPlaylist(rowId: Long) {
        viewModelScope.launch {
            playlistRepo.removeTrackFromPlaylist(rowId)
        }
    }

    fun playPlaylist(playlist: PlaylistWithTracks) {
        var tracks = playlist.tracks.sortedBy { it.positionOrder }.map { it.toAudioTrack() }
        val filter = _playlistFilter.value
        if (filter.enabled) {
            val minMs = filter.minSeconds * 1000L
            tracks = tracks.filter { it.durationMs >= minMs }
        }
        if (tracks.isNotEmpty()) {
            playTracks(tracks, 0)
        }
    }

    override fun onCleared() {
        positionJob?.cancel()
        telemetryJob?.cancel()
        telemetryCollector.isActive = false
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onCleared()
    }
}
