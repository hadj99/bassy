package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.dsp.DspParams
import com.example.dsp.EqBandConfig
import com.example.dsp.StudioPreset
import com.example.dsp.UserPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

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
        val USER_PRESETS = stringPreferencesKey("user_presets")
        val MIN_DURATION_SEC = intPreferencesKey("library_min_duration_sec")
        val THEME = stringPreferencesKey("app_theme")
        val HEAD_TRACK_ON = booleanPreferencesKey("fx_head_track_on")
        val AUTO_DUCK_ON = booleanPreferencesKey("fx_auto_duck_on")
        val DUCK_DEPTH = floatPreferencesKey("fx_duck_depth")
        val LIGHT_REVERB_ON = booleanPreferencesKey("fx_light_reverb_on")
        val VOICE_CMDS_ON = booleanPreferencesKey("fx_voice_cmds_on")
        val VOICE_TEMPLATES = stringPreferencesKey("fx_voice_templates")
    }

    val dspParamsFlow: Flow<DspParams> = context.dspDataStore.data.map { prefs ->
        val presetName = prefs[Keys.PRESET] ?: StudioPreset.NEARFIELD_STUDIO.name
        val preset = runCatching { StudioPreset.valueOf(presetName) }
            .getOrDefault(StudioPreset.NEARFIELD_STUDIO)
        val eqSerialized = prefs[Keys.EQ_BANDS]
        val eqBands = if (!eqSerialized.isNullOrBlank()) {
            val parsed = eqSerialized.split(',').mapNotNull { it.toFloatOrNull() }
            when {
                parsed.size == EqBandConfig.BAND_COUNT -> parsed
                parsed.size > EqBandConfig.BAND_COUNT -> parsed.take(EqBandConfig.BAND_COUNT)
                else -> parsed + List(EqBandConfig.BAND_COUNT - parsed.size) { 0f }
            }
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
            linkPitchAndSpeed = prefs[Keys.LINK_PITCH_SPEED] ?: false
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
        }
    }

    // --- User-named presets (JSON in DataStore; org.json needs no extra dependency) ---

    val userPresetsFlow: Flow<List<UserPreset>> = context.dspDataStore.data.map { prefs ->
        val raw = prefs[Keys.USER_PRESETS]
        if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val name = obj.optString("name")
                        if (name.isNotBlank()) {
                            add(UserPreset(name = name, params = paramsFromJson(obj)))
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }
    }

    suspend fun saveUserPresets(presets: List<UserPreset>) {
        val arr = JSONArray()
        presets.forEach { preset ->
            val obj = JSONObject()
            obj.put("name", preset.name)
            obj.put("params", paramsToJson(preset.params))
            arr.put(obj)
        }
        context.dspDataStore.edit { prefs ->
            prefs[Keys.USER_PRESETS] = arr.toString()
        }
    }

    // --- Hide library tracks shorter than N seconds (0 = show everything) ---

    val minDurationSecFlow: Flow<Int> = context.dspDataStore.data.map { prefs ->
        prefs[Keys.MIN_DURATION_SEC] ?: 0
    }

    suspend fun setMinDurationSec(seconds: Int) {
        context.dspDataStore.edit { prefs ->
            prefs[Keys.MIN_DURATION_SEC] = seconds.coerceIn(0, 3600)
        }
    }

    private fun paramsToJson(p: DspParams): JSONObject = JSONObject().apply {
        put("preset", p.preset.name)
        put("bypassed", p.isBypassed)
        put("crossfeed", p.crossfeedAmount.toDouble())
        put("room", p.roomSpace.toDouble())
        put("reverbAmount", p.reverbAmount.toDouble())
        put("reverbDecay", p.reverbDecay.toDouble())
        put("width", p.stereoWidth.toDouble())
        put("subBass", p.subBassDb.toDouble())
        put("presence", p.presenceDb.toDouble())
        put("eq", JSONArray(p.eqBandsDb.map { it.toDouble() }))
        put("speed", p.playbackSpeed.toDouble())
        put("pitch", p.pitchSemitones.toDouble())
        put("link", p.linkPitchAndSpeed)
    }

    private fun paramsFromJson(o: JSONObject): DspParams {
        val presetName = o.optString("preset", StudioPreset.NEARFIELD_STUDIO.name)
        val preset = runCatching { StudioPreset.valueOf(presetName) }
            .getOrDefault(StudioPreset.NEARFIELD_STUDIO)
        val eqArr = o.optJSONArray("eq")
        val eqBands = if (eqArr != null) {
            val parsed = (0 until eqArr.length()).map { eqArr.getDouble(it).toFloat() }
            when {
                parsed.size >= EqBandConfig.BAND_COUNT -> parsed.take(EqBandConfig.BAND_COUNT)
                else -> parsed + List(EqBandConfig.BAND_COUNT - parsed.size) { 0f }
            }
        } else {
            List(EqBandConfig.BAND_COUNT) { 0f }
        }
        return DspParams(
            preset = preset,
            isBypassed = o.optBoolean("bypassed", false),
            crossfeedAmount = o.optDouble("crossfeed", 0.42).toFloat(),
            roomSpace = o.optDouble("room", 0.24).toFloat(),
            reverbAmount = o.optDouble("reverbAmount", 0.14).toFloat(),
            reverbDecay = o.optDouble("reverbDecay", 0.45).toFloat(),
            stereoWidth = o.optDouble("width", 1.04).toFloat(),
            subBassDb = o.optDouble("subBass", 1.2).toFloat(),
            presenceDb = o.optDouble("presence", 1.8).toFloat(),
            eqBandsDb = eqBands,
            playbackSpeed = o.optDouble("speed", 1.0).toFloat(),
            pitchSemitones = o.optDouble("pitch", 0.0).toFloat(),
            linkPitchAndSpeed = o.optBoolean("link", false)
        )
    }

    // --- FX & Feel / theme settings ---

    data class FxSettings(
        val theme: String = "OBSIDIAN_AMBER",
        val headTrackOn: Boolean = false,
        val autoDuckOn: Boolean = false,
        val duckDepth: Float = 0.62f,
        val lightReverbOn: Boolean = false,
        val voiceCmdOn: Boolean = false,
        val voiceTemplates: String = ""
    )

    val fxSettingsFlow: Flow<FxSettings> = context.dspDataStore.data.map { prefs ->
        FxSettings(
            theme = prefs[Keys.THEME] ?: "OBSIDIAN_AMBER",
            headTrackOn = prefs[Keys.HEAD_TRACK_ON] ?: false,
            autoDuckOn = prefs[Keys.AUTO_DUCK_ON] ?: false,
            duckDepth = prefs[Keys.DUCK_DEPTH] ?: 0.62f,
            lightReverbOn = prefs[Keys.LIGHT_REVERB_ON] ?: false,
            voiceCmdOn = prefs[Keys.VOICE_CMDS_ON] ?: false,
            voiceTemplates = prefs[Keys.VOICE_TEMPLATES] ?: ""
        )
    }

    suspend fun saveFxSettings(fx: FxSettings) {
        context.dspDataStore.edit { prefs ->
            prefs[Keys.THEME] = fx.theme
            prefs[Keys.HEAD_TRACK_ON] = fx.headTrackOn
            prefs[Keys.AUTO_DUCK_ON] = fx.autoDuckOn
            prefs[Keys.DUCK_DEPTH] = fx.duckDepth
            prefs[Keys.LIGHT_REVERB_ON] = fx.lightReverbOn
            prefs[Keys.VOICE_CMDS_ON] = fx.voiceCmdOn
            prefs[Keys.VOICE_TEMPLATES] = fx.voiceTemplates
        }
    }
}
