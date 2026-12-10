package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.dsp.DspParams
import com.example.dsp.EqBandConfig
import com.example.dsp.StudioPreset
import com.example.dsp.TrackAnalysis
import com.example.dsp.UserPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.studioSettingsDataStore by preferencesDataStore(name = "studio_settings")

/** Optional playlist hygiene: hide tracks shorter than [minSeconds] when [enabled]. */
data class PlaylistFilter(
    val enabled: Boolean = false,
    val minSeconds: Int = 30
)

/**
 * App-wide user settings that live outside the audio engine:
 *  - saved (recallable) user presets
 *  - the playlist "skip short tracks" option
 *  - the cached BPM / key analysis results
 */
class StudioSettingsStore(private val context: Context) {

    private object Keys {
        val PLAYLIST_FILTER_ENABLED = booleanPreferencesKey("playlist_filter_enabled")
        val PLAYLIST_FILTER_SECONDS = intPreferencesKey("playlist_filter_seconds")
        val USER_PRESETS = stringPreferencesKey("user_presets_json")
        val ANALYSIS_CACHE = stringPreferencesKey("analysis_cache_json")
    }

    val playlistFilter: Flow<PlaylistFilter> = context.studioSettingsDataStore.data.map { prefs ->
        PlaylistFilter(
            enabled = prefs[Keys.PLAYLIST_FILTER_ENABLED] ?: false,
            minSeconds = (prefs[Keys.PLAYLIST_FILTER_SECONDS] ?: 30).coerceIn(1, 3600)
        )
    }

    suspend fun setPlaylistFilterEnabled(enabled: Boolean) {
        context.studioSettingsDataStore.edit { it[Keys.PLAYLIST_FILTER_ENABLED] = enabled }
    }

    suspend fun setPlaylistFilterSeconds(seconds: Int) {
        context.studioSettingsDataStore.edit {
            it[Keys.PLAYLIST_FILTER_SECONDS] = seconds.coerceIn(1, 3600)
        }
    }

    val userPresets: Flow<List<UserPreset>> = context.studioSettingsDataStore.data.map { prefs ->
        parsePresets(prefs[Keys.USER_PRESETS])
    }

    suspend fun saveUserPresets(presets: List<UserPreset>) {
        context.studioSettingsDataStore.edit { prefs ->
            prefs[Keys.USER_PRESETS] = serializePresets(presets)
        }
    }

    val analysisCache: Flow<Map<String, TrackAnalysis>> = context.studioSettingsDataStore.data.map { prefs ->
        parseAnalysisCache(prefs[Keys.ANALYSIS_CACHE])
    }

    suspend fun saveAnalysisCache(cache: Map<String, TrackAnalysis>) {
        context.studioSettingsDataStore.edit { prefs ->
            prefs[Keys.ANALYSIS_CACHE] = serializeAnalysisCache(cache)
        }
    }

    // --- JSON serialization (kept in this Android-facing class so the DSP models stay pure) ---

    private fun serializePresets(presets: List<UserPreset>): String {
        val array = JSONArray()
        presets.forEach { preset ->
            array.put(JSONObject().apply {
                put("id", preset.id)
                put("name", preset.name)
                put("createdAt", preset.createdAt)
                put("params", serializeParams(preset.params))
            })
        }
        return array.toString()
    }

    private fun parsePresets(raw: String?): List<UserPreset> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val out = ArrayList<UserPreset>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val paramsObj = obj.optJSONObject("params") ?: continue
                out.add(
                    UserPreset(
                        id = obj.optString("id", "p$i"),
                        name = obj.optString("name", "Preset ${i + 1}"),
                        params = parseParams(paramsObj),
                        createdAt = obj.optLong("createdAt", 0L)
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    private fun serializeParams(p: DspParams): JSONObject = JSONObject().apply {
        put("preset", p.preset.name)
        put("bypassed", p.isBypassed)
        put("crossfeed", p.crossfeedAmount.toDouble())
        put("room", p.roomSpace.toDouble())
        put("reverbAmount", p.reverbAmount.toDouble())
        put("reverbDecay", p.reverbDecay.toDouble())
        put("width", p.stereoWidth.toDouble())
        put("subBass", p.subBassDb.toDouble())
        put("presence", p.presenceDb.toDouble())
        put("eq", p.eqBandsDb.joinToString(","))
        put("speed", p.playbackSpeed.toDouble())
        put("pitch", p.pitchSemitones.toDouble())
        put("link", p.linkPitchAndSpeed)
        put("drive", p.driveAmount.toDouble())
        put("crush", p.bitCrushAmount.toDouble())
        put("tremDepth", p.tremoloDepth.toDouble())
        put("tremRate", p.tremoloRateHz.toDouble())
        put("phaser", p.phaserAmount.toDouble())
        put("flanger", p.flangerAmount.toDouble())
        put("chorus", p.chorusAmount.toDouble())
    }

    private fun parseParams(o: JSONObject): DspParams {
        val eq = o.optString("eq", "")
            .split(',')
            .mapNotNull { it.toFloatOrNull() }
        val eqBands = if (eq.size == EqBandConfig.BAND_COUNT) {
            eq
        } else {
            List(EqBandConfig.BAND_COUNT) { 0f }
        }
        val preset = runCatching { StudioPreset.valueOf(o.optString("preset", StudioPreset.NEARFIELD_STUDIO.name)) }
            .getOrDefault(StudioPreset.NEARFIELD_STUDIO)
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
            linkPitchAndSpeed = o.optBoolean("link", false),
            driveAmount = o.optDouble("drive", 0.0).toFloat(),
            bitCrushAmount = o.optDouble("crush", 0.0).toFloat(),
            tremoloDepth = o.optDouble("tremDepth", 0.0).toFloat(),
            tremoloRateHz = o.optDouble("tremRate", 5.0).toFloat(),
            phaserAmount = o.optDouble("phaser", 0.0).toFloat(),
            flangerAmount = o.optDouble("flanger", 0.0).toFloat(),
            chorusAmount = o.optDouble("chorus", 0.0).toFloat()
        )
    }

    private fun serializeAnalysisCache(cache: Map<String, TrackAnalysis>): String {
        val array = JSONArray()
        cache.entries.toList().takeLast(600).forEach { (uri, analysis) ->
            array.put(JSONObject().apply {
                put("uri", uri)
                put("bpm", analysis.bpm)
                put("key", analysis.key)
                put("confidence", analysis.confidence.toDouble())
            })
        }
        return array.toString()
    }

    private fun parseAnalysisCache(raw: String?): Map<String, TrackAnalysis> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val array = JSONArray(raw)
            val out = LinkedHashMap<String, TrackAnalysis>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val uri = obj.optString("uri", "")
                if (uri.isBlank()) continue
                out[uri] = TrackAnalysis(
                    bpm = obj.optInt("bpm", 0),
                    key = obj.optString("key", ""),
                    confidence = obj.optDouble("confidence", 0.0).toFloat()
                )
            }
            out
        }.getOrDefault(emptyMap())
    }
}
