package com.example.viewmodel

import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.StudioRoomApp
import com.example.data.DspPreferencesRepository
import com.example.data.AudioAlbumGroup
import com.example.data.AudioArtistGroup
import com.example.data.AudioFolderGroup
import com.example.data.AudioTrack
import com.example.data.PlaylistWithTracks
import com.example.dsp.DspParams
import com.example.dsp.DspTelemetry
import com.example.dsp.EqBandConfig
import com.example.dsp.StudioPreset
import com.example.dsp.UserPreset
import com.example.playback.OutputRouteInfo
import com.example.playback.PlaybackMapper
import com.example.playback.VoiceCommandEngine
import com.example.playback.StudioPlaybackService
import com.example.playback.VoiceDuckMonitor
import com.example.ui.theme.AppTheme
import com.example.ui.theme.StudioTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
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

/** A-B loop region markers. Null points mean "not set yet". */
data class AbLoopState(
    val pointAMs: Long? = null,
    val pointBMs: Long? = null,
    val enabled: Boolean = false
) {
    val isComplete: Boolean get() = pointAMs != null && pointBMs != null
}

const val TAKES_PER_WORD = 4

/** UI state for the word-by-word voice enrollment flow. */
data class VoiceEnrollmentState(
    val wordIndex: Int,
    val takeIndex: Int,
    val recording: Boolean
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as StudioRoomApp
    private val dspEngine = app.dspEngine
    private val telemetryCollector = app.telemetryCollector
    private val dspPreferences = app.dspPreferences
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

    val userPresets: StateFlow<List<UserPreset>> = dspPreferences.userPresetsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val minDurationSec: StateFlow<Int> = dspPreferences.minDurationSecFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _abLoop = MutableStateFlow(AbLoopState())
    val abLoop: StateFlow<AbLoopState> = _abLoop.asStateFlow()

    private val _hasAudioPermission = MutableStateFlow(false)
    val hasAudioPermission: StateFlow<Boolean> = _hasAudioPermission.asStateFlow()

    val playlists: StateFlow<List<PlaylistWithTracks>> = playlistRepo.playlists.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val filteredTracks: StateFlow<List<AudioTrack>> =
        combine(_allTracks, _searchQuery, minDurationSec) { tracks, q, minSec ->
            val query = q.trim()
            val minMs = minSec * 1000L
            tracks.filter { track ->
                // Length filter: hide tracks shorter than minSec (0 = off).
                // durationMs == 0 means "unknown" (some SAF files) - never hide those.
                val passesLength = minMs <= 0L || track.durationMs == 0L || track.durationMs >= minMs
                if (!passesLength) {
                    false
                } else if (query.isEmpty()) {
                    true
                } else {
                    track.title.contains(query, ignoreCase = true) ||
                        track.artist.contains(query, ignoreCase = true) ||
                        track.album.contains(query, ignoreCase = true) ||
                        track.folderName.contains(query, ignoreCase = true) ||
                        track.formatLabel.contains(query, ignoreCase = true)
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

    private var voiceMonitor: VoiceDuckMonitor? = null

    private val voiceCmd = VoiceCommandEngine { cmd -> handleVoiceCommand(cmd) }
    private val audioManager: AudioManager =
        application.getSystemService(Application.AUDIO_SERVICE) as AudioManager
    private var sensorManager: SensorManager? = null
    private var lightRegistered = false
    private var lastLightRoom = -1f
    private val lightListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (!_lightReverbOn.value) return
            val lux = event.values[0].toDouble()
            val norm = (log10(lux + 1.0) / log10(401.0)).coerceIn(0.0, 1.0)
            val room = (1.0 - 0.95 * norm).toFloat().coerceIn(0.05f, 1f)
            val quantized = (room * 50f).toInt() / 50f
            if (abs(quantized - lastLightRoom) >= 0.02f) {
                lastLightRoom = quantized
                updateRoomSpace(quantized)
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }
    private var headCenterYaw: Float? = null
    private var headSmoothedRot = 0f

    private val _theme = MutableStateFlow(StudioTheme.OBSIDIAN_AMBER)
    val theme: StateFlow<StudioTheme> = _theme.asStateFlow()

    private val _duckDepth = MutableStateFlow(0.62f)
    val duckDepth: StateFlow<Float> = _duckDepth.asStateFlow()

    private val _lightReverbOn = MutableStateFlow(false)
    val lightReverbOn: StateFlow<Boolean> = _lightReverbOn.asStateFlow()

    private val _voiceCmdOn = MutableStateFlow(false)
    val voiceCmdOn: StateFlow<Boolean> = _voiceCmdOn.asStateFlow()

    private val _voiceCmdEnrolled = MutableStateFlow(false)
    val voiceCmdEnrolled: StateFlow<Boolean> = _voiceCmdEnrolled.asStateFlow()

    private val _enrollment = MutableStateFlow<VoiceEnrollmentState?>(null)
    val enrollment: StateFlow<VoiceEnrollmentState?> = _enrollment.asStateFlow()

    private val _filesHistory = MutableStateFlow<List<String>>(emptyList())
    val filesHistory: StateFlow<List<String>> = _filesHistory.asStateFlow()

    private val _headTrackOn = MutableStateFlow(false)
    val headTrackOn: StateFlow<Boolean> = _headTrackOn.asStateFlow()

    private val _autoDuckOn = MutableStateFlow(false)
    val autoDuckOn: StateFlow<Boolean> = _autoDuckOn.asStateFlow()

    private var fxSaveJob: Job? = null

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var positionJob: Job? = null
    private var telemetryJob: Job? = null
    private var saveDspJob: Job? = null
    private var isUiVisible = true

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncPlaybackState()
            updateTelemetryLoop()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (_abLoop.value.pointAMs != null || _abLoop.value.pointBMs != null) {
                _abLoop.value = AbLoopState() // loop points belong to the previous song
            }
            syncPlaybackState()
            enrichCurrentTrackMetadata()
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

            val fx = dspPreferences.fxSettingsFlow.first()
            val theme = runCatching { StudioTheme.valueOf(fx.theme) }
                .getOrDefault(StudioTheme.OBSIDIAN_AMBER)
            _theme.value = theme
            AppTheme.current = theme
            _headTrackOn.value = fx.headTrackOn
            _duckDepth.value = fx.duckDepth.coerceIn(0f, 1f)
            dspEngine.duckDepth = _duckDepth.value
            _lightReverbOn.value = fx.lightReverbOn
            if (fx.lightReverbOn) startLightSensor()
            voiceCmd.load(fx.voiceTemplates)
            _voiceCmdEnrolled.value = voiceCmd.hasTemplates
            _voiceCmdOn.value = fx.voiceCmdOn && voiceCmd.hasTemplates
            if (_voiceCmdOn.value) updateVoiceMonitor()
            if (fx.autoDuckOn) {
                // Restarts capture when RECORD_AUDIO is already granted;
                // otherwise the state stays on and capture resumes on next grant.
                setAutoDuck(true)
            }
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
                if (player != null) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val dur = player.duration.takeIf { it > 0L } ?: _playbackState.value.durationMs
                    _playbackState.value = _playbackState.value.copy(
                        currentPositionMs = pos,
                        durationMs = dur
                    )
                    enforceAbLoop(player, pos)
                }
                delay(250L)
            }
        }
    }

    private fun enforceAbLoop(player: MediaController, pos: Long) {
        val loop = _abLoop.value
        if (!loop.enabled) return
        val a = loop.pointAMs ?: return
        val b = loop.pointBMs ?: return
        if (b <= a) return
        if (pos >= b) {
            player.seekTo(a)
            _playbackState.value = _playbackState.value.copy(currentPositionMs = a)
        }
    }

    private fun updateTelemetryLoop() {
        val shouldRun = _playbackState.value.isPlaying && isUiVisible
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
        applyDspParams(cur.copy(stereoWidth = value.coerceIn(0.5f, 2.4f), isBypassed = false))
    }

    fun updateSubBass(db: Float) {
        val cur = _dspParams.value
        applyDspParams(cur.copy(subBassDb = db.coerceIn(-12f, 12f), isBypassed = false))
    }

    fun updatePresence(db: Float) {
        val cur = _dspParams.value
        applyDspParams(cur.copy(presenceDb = db.coerceIn(-8f, 12f), isBypassed = false))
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
        val clamped = speed.coerceIn(0.25f, 4.0f)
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

    private fun applyPlaybackParameters(params: DspParams) {
        mediaController?.setPlaybackParameters(
            PlaybackParameters(
                params.playbackSpeed.coerceIn(0.25f, 4.0f),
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

    // --- FX & Feel: theme, head tracking, auto-duck, light reverb, voice cmds ---

    fun setTheme(theme: StudioTheme) {
        _theme.value = theme
        AppTheme.current = theme
        persistFx()
    }

    fun setDuckDepth(depth: Float) {
        _duckDepth.value = depth.coerceIn(0f, 1f)
        dspEngine.duckDepth = _duckDepth.value
        persistFx()
    }

    fun toggleLightReverb() = setLightReverb(!_lightReverbOn.value)

    fun setLightReverb(on: Boolean) {
        _lightReverbOn.value = on
        if (on) startLightSensor() else stopLightSensor()
        persistFx()
    }

    private fun startLightSensor() {
        if (lightRegistered) return
        val mgr = sensorManager
            ?: (application.getSystemService(Application.SENSOR_SERVICE) as SensorManager)
                .also { sensorManager = it }
        val sensor = mgr.getDefaultSensor(Sensor.TYPE_LIGHT) ?: return
        mgr.registerListener(lightListener, sensor, SensorManager.SENSOR_DELAY_UI)
        lightRegistered = true
    }

    private fun stopLightSensor() {
        if (!lightRegistered) return
        sensorManager?.unregisterListener(lightListener)
        lightRegistered = false
        lastLightRoom = -1f
    }

    fun toggleHeadTrack() {
        _headTrackOn.value = !_headTrackOn.value
        if (_headTrackOn.value) {
            recenterHeadTrack()
        } else {
            dspEngine.headRotationTarget = 0f
            headSmoothedRot = 0f
        }
        persistFx()
    }

    fun recenterHeadTrack() {
        headCenterYaw = null
        headSmoothedRot = 0f
        dspEngine.headRotationTarget = 0f
    }

    /** Raw yaw from the gyroscope bridge (radians). */
    fun onHeadYaw(yawRad: Float) {
        if (!_headTrackOn.value) return
        val center = headCenterYaw ?: yawRad.also { headCenterYaw = it }
        var delta = yawRad - center
        while (delta > PI) delta -= (2f * PI).toFloat()
        while (delta < -PI) delta += (2f * PI).toFloat()
        val rot = (delta / (PI / 2.0)).toFloat().coerceIn(-1f, 1f)
        headSmoothedRot += (rot - headSmoothedRot) * 0.18f
        dspEngine.headRotationTarget = headSmoothedRot
    }

    fun toggleAutoDuck() {
        setAutoDuck(!_autoDuckOn.value)
    }

    fun setAutoDuck(on: Boolean) {
        _autoDuckOn.value = on
        updateVoiceMonitor()
        persistFx()
    }

    private fun hasMicPermission(): Boolean =
        androidx.core.content.ContextCompat.checkSelfPermission(
            app, android.Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

    /** One shared mic stream powers both auto-duck and voice commands. */
    private fun updateVoiceMonitor() {
        val want = _autoDuckOn.value || (_voiceCmdOn.value && voiceCmd.hasTemplates)
        if (want && hasMicPermission()) {
            if (voiceMonitor == null) {
                voiceMonitor = VoiceDuckMonitor(
                    onLevel = { level ->
                        dspEngine.duckVoiceLevel =
                            if (_autoDuckOn.value) level else 0f
                    },
                    onPcm = { samples, count ->
                        if (_voiceCmdOn.value) voiceCmd.feed(samples, count)
                    }
                )
            }
            voiceMonitor?.start()
        } else {
            voiceMonitor?.stop()
            dspEngine.duckVoiceLevel = 0f
        }
    }

    // --- Voice commands (enrollment + actions) ---

    fun setVoiceCmd(on: Boolean) {
        _voiceCmdOn.value = on && voiceCmd.hasTemplates
        updateVoiceMonitor()
        persistFx()
    }

    fun beginVoiceEnrollment() {
        if (_enrollment.value != null) return
        if (!hasMicPermission()) return
        voiceCmd.clearTemplates()
        _voiceCmdEnrolled.value = false
        _voiceCmdOn.value = true
        updateVoiceMonitor()
        _enrollment.value = VoiceEnrollmentState(0, 0, false)
    }

    fun recordVoiceTake() {
        val cur = _enrollment.value ?: return
        if (cur.recording || !hasMicPermission()) return
        _enrollment.value = cur.copy(recording = true)
        voiceCmd.beginCapture()
        viewModelScope.launch {
            delay(1300L)
            val frames = voiceCmd.endCapture()
            val state = _enrollment.value ?: return@launch
            if (frames == null) {
                toast("Didn't catch that — try again")
                _enrollment.value = state.copy(recording = false)
                return@launch
            }
            voiceCmd.addTake(state.wordIndex, frames)
            var w = state.wordIndex
            var t = state.takeIndex + 1
            if (t >= TAKES_PER_WORD) { t = 0; w += 1 }
            if (w >= VoiceCommandEngine.WORDS.size) {
                _voiceCmdEnrolled.value = voiceCmd.hasTemplates
                _voiceCmdOn.value = voiceCmd.hasTemplates
                updateVoiceMonitor()
                _enrollment.value = null
                persistFx()
                if (voiceCmd.hasTemplates) {
                    toast("Voice commands ready — try saying NEXT")
                } else {
                    toast("Enrollment incomplete — retry from the FX tab")
                }
            } else {
                _enrollment.value = VoiceEnrollmentState(w, t, false)
            }
        }
    }

    fun cancelVoiceEnrollment() {
        viewModelScope.launch { voiceCmd.endCapture() }
        _enrollment.value = null
        voiceCmd.clearTemplates()
        _voiceCmdEnrolled.value = false
        _voiceCmdOn.value = false
        updateVoiceMonitor()
        persistFx()
    }

    private fun handleVoiceCommand(cmd: String) {
        viewModelScope.launch {
            when (cmd) {
                "next" -> { seekNext(); toast("Next") }
                "prev" -> { seekPrevious(); toast("Previous") }
                "louder" -> {
                    audioManager.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0
                    )
                    toast("Louder")
                }
                "quieter" -> {
                    audioManager.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0
                    )
                    toast("Quieter")
                }
                "stop" -> { mediaController?.pause(); toast("Stop") }
                "play" -> {
                    val p = mediaController
                    if (p != null) {
                        if (p.playbackState == Player.STATE_IDLE && p.mediaItemCount > 0) {
                            p.prepare()
                        }
                        p.play()
                        toast("Play")
                    }
                }
            }
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
    }

    // --- Files tab (directory history survives tab switches) ---

    fun filesEnterDir(path: String) {
        _filesHistory.value = _filesHistory.value + path
    }

    fun filesUp() {
        val h = _filesHistory.value
        if (h.isNotEmpty()) _filesHistory.value = h.dropLast(1)
    }

    private fun persistFx() {
        fxSaveJob?.cancel()
        fxSaveJob = viewModelScope.launch {
            delay(200L)
            dspPreferences.saveFxSettings(
                DspPreferencesRepository.FxSettings(
                    theme = _theme.value.name,
                    headTrackOn = _headTrackOn.value,
                    autoDuckOn = _autoDuckOn.value,
                    duckDepth = _duckDepth.value,
                    lightReverbOn = _lightReverbOn.value,
                    voiceCmdOn = _voiceCmdOn.value,
                    voiceTemplates = if (_voiceCmdEnrolled.value) voiceCmd.encode() else ""
                )
            )
        }
    }

    // --- User Presets (save / load / delete named snapshots) ---

    fun saveUserPreset(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val current = _dspParams.value
            val existing = dspPreferences.userPresetsFlow.first()
            val withoutSameName = existing.filterNot { it.name.equals(trimmed, ignoreCase = true) }
            dspPreferences.saveUserPresets(withoutSameName + UserPreset(trimmed, current))
        }
    }

    fun loadUserPreset(preset: UserPreset) {
        applyDspParams(preset.params)
    }

    fun deleteUserPreset(name: String) {
        viewModelScope.launch {
            val existing = dspPreferences.userPresetsFlow.first()
            dspPreferences.saveUserPresets(existing.filterNot { it.name == name })
        }
    }

    // --- Library length filter ---

    fun setMinDurationFilter(seconds: Int) {
        viewModelScope.launch {
            dspPreferences.setMinDurationSec(seconds)
        }
    }

    // --- A-B Loop ---

    fun setLoopPointA() {
        if (_playbackState.value.currentTrack == null) return
        val pos = _playbackState.value.currentPositionMs.coerceAtLeast(0L)
        val cur = _abLoop.value
        // Setting A past the current B invalidates B (re-set it afterwards).
        _abLoop.value = if (cur.pointBMs != null && pos >= cur.pointBMs) {
            cur.copy(pointAMs = pos, pointBMs = null, enabled = false)
        } else {
            cur.copy(pointAMs = pos)
        }
    }

    fun setLoopPointB() {
        if (_playbackState.value.currentTrack == null) return
        val pos = _playbackState.value.currentPositionMs.coerceAtLeast(0L)
        val cur = _abLoop.value
        if (cur.pointAMs == null) return // A must exist first for a meaningful region
        // Keep A < B: if B would land before A, swap the markers instead.
        val next = if (cur.pointAMs > pos) {
            cur.copy(pointAMs = pos, pointBMs = cur.pointAMs)
        } else {
            cur.copy(pointBMs = pos)
        }
        _abLoop.value = next
    }

    fun toggleAbLoop() {
        val cur = _abLoop.value
        if (!cur.isComplete) return
        _abLoop.value = cur.copy(enabled = !cur.enabled)
    }

    fun clearAbLoop() {
        _abLoop.value = AbLoopState()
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

    /** Plays audio files directly from storage (file browser). */
    fun playFiles(files: List<java.io.File>, startIndex: Int = 0) {
        if (files.isEmpty()) return
        val tracks = files.map { f ->
            AudioTrack(
                id = f.absolutePath.hashCode().toLong(),
                contentUri = android.net.Uri.fromFile(f),
                title = f.nameWithoutExtension,
                artist = f.parentFile?.name ?: "Files",
                album = "Direct Files",
                albumId = 0L,
                albumArtUri = null,
                durationMs = 0L,
                folderPath = f.parent ?: "",
                folderName = f.parentFile?.name ?: "",
                fileName = f.name,
                formatLabel = f.extension.ifEmpty { "AUDIO" }.uppercase()
            )
        }
        playTracks(tracks, startIndex)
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
        val tracks = playlist.tracks.sortedBy { it.positionOrder }.map { it.toAudioTrack() }
        if (tracks.isNotEmpty()) {
            playTracks(tracks, 0)
        }
    }

    override fun onCleared() {
        positionJob?.cancel()
        telemetryJob?.cancel()
        voiceMonitor?.stop()
        dspEngine.duckVoiceLevel = 0f
        dspEngine.headRotationTarget = 0f
        telemetryCollector.isActive = false
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onCleared()
    }
}
