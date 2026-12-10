package com.example

import android.app.Application
import com.example.data.DspPreferencesRepository
import com.example.data.LocalAudioScanner
import com.example.data.PlaylistRepository
import com.example.data.StudioRoomDatabase
import com.example.data.StudioSettingsStore
import com.example.data.TrackAnalyzer
import com.example.dsp.DspTelemetryCollector
import com.example.dsp.StudioRoomDspEngine
import com.example.playback.AudioRouteMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class StudioRoomApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val telemetryCollector by lazy { DspTelemetryCollector() }
    val dspEngine by lazy { StudioRoomDspEngine(telemetryCollector) }
    val dspPreferences by lazy { DspPreferencesRepository(this) }
    val settingsStore by lazy { StudioSettingsStore(this) }
    val trackAnalyzer by lazy { TrackAnalyzer(this) }
    val audioScanner by lazy { LocalAudioScanner(this) }
    val audioRouteMonitor by lazy { AudioRouteMonitor(this) }
    val database by lazy { StudioRoomDatabase.getInstance(this) }
    val playlistRepository by lazy { PlaylistRepository(database.playlistDao()) }

    override fun onCreate() {
        super.onCreate()
        // Pre-load saved DSP parameters into the engine immediately before playback begins
        appScope.launch {
            val saved = dspPreferences.dspParamsFlow.first()
            dspEngine.updateParams(saved)
        }
    }
}
