package com.example.dsp

import kotlin.math.ln
import kotlin.math.pow

enum class StudioPreset(
    val displayName: String,
    val shortName: String,
    val description: String
) {
    NEARFIELD_STUDIO(
        displayName = "Nearfield Studio",
        shortName = "NEARFIELD",
        description = "Tight desk monitors • Focused stereo center"
    ),
    CONTROL_ROOM_BIG(
        displayName = "Control Room Big",
        shortName = "MAIN MAINS",
        description = "Soffit main monitors • Deep controlled low-end"
    ),
    WIDE_STAGE(
        displayName = "Wide Stage",
        shortName = "WIDE STAGE",
        description = "Open mastering room • Spacious soundstage"
    ),
    BYPASS_AB(
        displayName = "Bypass A/B",
        shortName = "BYPASS",
        description = "Raw reference • Loudness matched"
    )
}

object EqBandConfig {
    val FREQUENCIES_HZ = floatArrayOf(60f, 230f, 910f, 3600f, 12000f)
    val LABELS = listOf("60", "230", "910", "3.6k", "12k")
    const val BAND_COUNT = 5
    const val MIN_DB = -9f
    const val MAX_DB = 9f
}

data class DspParams(
    val preset: StudioPreset = StudioPreset.NEARFIELD_STUDIO,
    val isBypassed: Boolean = false,
    val crossfeedAmount: Float = 0.42f,   // 0.0f .. 1.0f
    val roomSpace: Float = 0.24f,         // 0.0f .. 1.0f
    val reverbAmount: Float = 0.14f,      // 0.0f .. 1.0f
    val reverbDecay: Float = 0.45f,       // 0.0f .. 1.0f
    val stereoWidth: Float = 1.04f,       // 0.50f .. 1.60f
    val subBassDb: Float = 1.2f,          // -6.0f .. +6.0f dB
    val presenceDb: Float = 1.8f,         // -4.0f .. +6.0f dB
    val eqBandsDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    val playbackSpeed: Float = 1.0f,      // 0.50f .. 2.00f
    val pitchSemitones: Float = 0.0f,     // -12.0f .. +12.0f
    val linkPitchAndSpeed: Boolean = false,
    // --- FX rack (0f = effect fully off) ---
    val driveAmount: Float = 0f,          // 0.0f .. 1.0f warm saturation / distortion
    val bitCrushAmount: Float = 0f,       // 0.0f .. 1.0f sample-rate + bit-depth crusher
    val tremoloDepth: Float = 0f,         // 0.0f .. 1.0f amplitude modulation depth
    val tremoloRateHz: Float = 5f,        // 0.5f .. 14f LFO rate
    val phaserAmount: Float = 0f,         // 0.0f .. 1.0f sweeping all-pass notches
    val flangerAmount: Float = 0f,        // 0.0f .. 1.0f modulated short delay + feedback
    val chorusAmount: Float = 0f          // 0.0f .. 1.0f dual-tap pitch shimmer
) {
    val pitchRatio: Float
        get() = if (linkPitchAndSpeed) {
            playbackSpeed.coerceIn(0.5f, 2.0f)
        } else {
            semitonesToPitchRatio(pitchSemitones)
        }

    companion object {
        fun semitonesToPitchRatio(semitones: Float): Float {
            return 2.0.pow((semitones.coerceIn(-12f, 12f) / 12.0)).toFloat()
        }

        fun speedToSemitones(speed: Float): Float {
            val safe = speed.coerceIn(0.5f, 2.0f).toDouble()
            return (12.0 * ln(safe) / ln(2.0)).toFloat().coerceIn(-12f, 12f)
        }

        fun forPreset(preset: StudioPreset, current: DspParams = DspParams()): DspParams = when (preset) {
            StudioPreset.NEARFIELD_STUDIO -> current.copy(
                preset = preset,
                isBypassed = false,
                crossfeedAmount = 0.42f,
                roomSpace = 0.24f,
                reverbAmount = 0.14f,
                reverbDecay = 0.42f,
                stereoWidth = 1.04f,
                subBassDb = 1.2f,
                presenceDb = 1.8f
            )
            StudioPreset.CONTROL_ROOM_BIG -> current.copy(
                preset = preset,
                isBypassed = false,
                crossfeedAmount = 0.36f,
                roomSpace = 0.44f,
                reverbAmount = 0.24f,
                reverbDecay = 0.56f,
                stereoWidth = 1.12f,
                subBassDb = 3.2f,
                presenceDb = 1.2f
            )
            StudioPreset.WIDE_STAGE -> current.copy(
                preset = preset,
                isBypassed = false,
                crossfeedAmount = 0.24f,
                roomSpace = 0.36f,
                reverbAmount = 0.32f,
                reverbDecay = 0.64f,
                stereoWidth = 1.34f,
                subBassDb = 0.8f,
                presenceDb = 2.4f
            )
            StudioPreset.BYPASS_AB -> current.copy(
                preset = preset,
                isBypassed = true
            )
        }
    }
}

/**
 * A user-saved snapshot of the full DSP chain. Saved presets are stored outside the
 * built-in monitor modes so they can be recalled (applied) at any time.
 */
data class UserPreset(
    val id: String,
    val name: String,
    val params: DspParams,
    val createdAt: Long = 0L
)

/** Result of offline tempo & musical-key analysis for a single track. */
data class TrackAnalysis(
    val bpm: Int,
    val key: String,
    val confidence: Float = 0f
) {
    val displayLabel: String
        get() = "$bpm BPM • $key"
}

data class DspTelemetry(
    val rawSpectrum: FloatArray = FloatArray(BAND_COUNT),
    val processedSpectrum: FloatArray = FloatArray(BAND_COUNT),
    val vectorPointsX: FloatArray = FloatArray(VECTOR_POINT_COUNT),
    val vectorPointsY: FloatArray = FloatArray(VECTOR_POINT_COUNT),
    val phaseCorrelation: Float = 1f,
    val stereoWidthMeter: Float = 0f,
    val limiterGainReductionDb: Float = 0f,
    val inputPeakDb: Float = -60f,
    val outputPeakDb: Float = -60f,
    val isBypassed: Boolean = false,
    val sampleRateHz: Int = 48000,
    val encodingLabel: String = "PCM 16-bit"
) {
    companion object {
        const val BAND_COUNT = 24
        const val VECTOR_POINT_COUNT = 64
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DspTelemetry) return false
        return phaseCorrelation == other.phaseCorrelation &&
            limiterGainReductionDb == other.limiterGainReductionDb &&
            isBypassed == other.isBypassed &&
            sampleRateHz == other.sampleRateHz &&
            rawSpectrum.contentEquals(other.rawSpectrum) &&
            processedSpectrum.contentEquals(other.processedSpectrum)
    }

    override fun hashCode(): Int {
        var result = rawSpectrum.contentHashCode()
        result = 31 * result + processedSpectrum.contentHashCode()
        result = 31 * result + limiterGainReductionDb.hashCode()
        result = 31 * result + isBypassed.hashCode()
        return result
    }
}
