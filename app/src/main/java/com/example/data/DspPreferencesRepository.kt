package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.dsp.DspParams
import com.example.dsp.EqBandConfig
import com.example.dsp.StudioPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dspDataStore by preferencesDataStore(name = "studio_dsp_prefs")

class DspPreferencesRepository(private val context: Context) {

    private object Keys {
        val PRESET = stringPreferencesKey("dsp_preset")
        val BYPASSED = booleanPreferencesKey("dsp_bypassed")
        val CROSSFEED = floatPreferencesKey("dsp_crossfeed")
        val ROOM_SPACE = floatPreferencesKey("dsp_room_space")
        val REVERB_AMOUNT = floatPreferencesKey("dsp_reverb_amount")
        val REVERB_DECAY = floatPreferencesKey("dsp_reverb_decay")
        val STEREO_WIDTH = floatPreferencesKey("dsp_stereo_width")
        val SUB_BASS_DB = floatPreferencesKey("dsp_sub_bass_db")
        val PRESENCE_DB = floatPreferencesKey("dsp_presence_db")
        val EQ_BANDS = stringPreferencesKey("dsp_eq_bands")
        val SPEED = floatPreferencesKey("dsp_playback_speed")
        val PITCH_ST = floatPreferencesKey("dsp_pitch_semitones")
        val LINK_PITCH_SPEED = booleanPreferencesKey("dsp_link_pitch_speed")
        val DRIVE = floatPreferencesKey("dsp_drive")
        val BIT_CRUSH = floatPreferencesKey("dsp_bit_crush")
        val TREMOLO_DEPTH = floatPreferencesKey("dsp_tremolo_depth")
        val TREMOLO_RATE = floatPreferencesKey("dsp_tremolo_rate")
        val PHASER = floatPreferencesKey("dsp_phaser")
        val FLANGER = floatPreferencesKey("dsp_flanger")
        val CHORUS = floatPreferencesKey("dsp_chorus")
    }

    val dspParamsFlow: Flow<DspParams> = context.dspDataStore.data.map { prefs ->
        val presetName = prefs[Keys.PRESET] ?: StudioPreset.NEARFIELD_STUDIO.name
        val preset = runCatching { StudioPreset.valueOf(presetName) }
            .getOrDefault(StudioPreset.NEARFIELD_STUDIO)
        val eqSerialized = prefs[Keys.EQ_BANDS]
        val eqBands = if (!eqSerialized.isNullOrBlank()) {
            val parsed = eqSerialized.split(',').mapNotNull { it.toFloatOrNull() }
            if (parsed.size == EqBandConfig.BAND_COUNT) parsed else List(EqBandConfig.BAND_COUNT) { 0f }
        } else {
            List(EqBandConfig.BAND_COUNT) { 0f }
        }

        DspParams(
            preset = preset,
            isBypassed = prefs[Keys.BYPASSED] ?: false,
            crossfeedAmount = prefs[Keys.CROSSFEED] ?: 0.42f,
            roomSpace = prefs[Keys.ROOM_SPACE] ?: 0.24f,
            reverbAmount = prefs[Keys.REVERB_AMOUNT] ?: 0.14f,
            reverbDecay = prefs[Keys.REVERB_DECAY] ?: 0.45f,
            stereoWidth = prefs[Keys.STEREO_WIDTH] ?: 1.04f,
            subBassDb = prefs[Keys.SUB_BASS_DB] ?: 1.2f,
            presenceDb = prefs[Keys.PRESENCE_DB] ?: 1.8f,
            eqBandsDb = eqBands,
            playbackSpeed = prefs[Keys.SPEED] ?: 1.0f,
            pitchSemitones = prefs[Keys.PITCH_ST] ?: 0.0f,
            linkPitchAndSpeed = prefs[Keys.LINK_PITCH_SPEED] ?: false,
            driveAmount = prefs[Keys.DRIVE] ?: 0f,
            bitCrushAmount = prefs[Keys.BIT_CRUSH] ?: 0f,
            tremoloDepth = prefs[Keys.TREMOLO_DEPTH] ?: 0f,
            tremoloRateHz = prefs[Keys.TREMOLO_RATE] ?: 5f,
            phaserAmount = prefs[Keys.PHASER] ?: 0f,
            flangerAmount = prefs[Keys.FLANGER] ?: 0f,
            chorusAmount = prefs[Keys.CHORUS] ?: 0f
        )
    }

    suspend fun saveParams(params: DspParams) {
        context.dspDataStore.edit { prefs ->
            prefs[Keys.PRESET] = params.preset.name
            prefs[Keys.BYPASSED] = params.isBypassed
            prefs[Keys.CROSSFEED] = params.crossfeedAmount
            prefs[Keys.ROOM_SPACE] = params.roomSpace
            prefs[Keys.REVERB_AMOUNT] = params.reverbAmount
            prefs[Keys.REVERB_DECAY] = params.reverbDecay
            prefs[Keys.STEREO_WIDTH] = params.stereoWidth
            prefs[Keys.SUB_BASS_DB] = params.subBassDb
            prefs[Keys.PRESENCE_DB] = params.presenceDb
            prefs[Keys.EQ_BANDS] = params.eqBandsDb.joinToString(",")
            prefs[Keys.SPEED] = params.playbackSpeed
            prefs[Keys.PITCH_ST] = params.pitchSemitones
            prefs[Keys.LINK_PITCH_SPEED] = params.linkPitchAndSpeed
            prefs[Keys.DRIVE] = params.driveAmount
            prefs[Keys.BIT_CRUSH] = params.bitCrushAmount
            prefs[Keys.TREMOLO_DEPTH] = params.tremoloDepth
            prefs[Keys.TREMOLO_RATE] = params.tremoloRateHz
            prefs[Keys.PHASER] = params.phaserAmount
            prefs[Keys.FLANGER] = params.flangerAmount
            prefs[Keys.CHORUS] = params.chorusAmount
        }
    }
}
