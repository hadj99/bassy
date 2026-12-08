package com.example.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.max

/**
 * Real-time Studio Reference Monitor, 5-Band Graphic EQ & Acoustic Reverb DSP Engine.
 *
 * Signal Chain:
 *  1. Subsonic rumble HPF (28 Hz) + Sub-Bass tightness/depth shelf (54 Hz)
 *  2. Boxy/boomy mid-bass taming bell (~195 Hz)
 *  3. 5-Band Studio Graphic EQ (60, 230, 910, 3.6k, 12k Hz) with flat-band bypass optimization
 *  4. Presence & vocal/transient forward clarity (2.85 kHz + 9.5 kHz air)
 *  5. Stereo Crossfeed with Inter-Aural Time Delay (~280 us) + Head-Shadowing LPF (~850 Hz)
 *  6. Frequency-aware Mid/Side Stereo Width (mono-solid sub-bass below 95 Hz)
 *  7. Sparse 6-tap Treated Near-Field Control Room Early Reflections (180 Hz - 4.6 kHz)
 *  8. Lightweight Schroeder 4-Comb + 2-Allpass Studio Reverb Tail (skipped at 0% for weak CPUs)
 *  9. Loudness-matched A/B compensation + Smooth de-click crossfade
 * 10. Transparent Look-Ahead Peak Limiter (-0.5 dBFS ceiling)
 *
 * Zero heap allocations inside processBlock().
 */
class StudioRoomDspEngine(
    private val telemetry: DspTelemetryCollector
) {
    private var sampleRate = 48000f

    @Volatile
    private var targetParams = DspParams()

    @Volatile
    private var paramsDirty = true

    // Biquad chains (L & R)
    private val hpfL = BiquadFilter()
    private val hpfR = BiquadFilter()
    private val subShelfL = BiquadFilter()
    private val subShelfR = BiquadFilter()
    private val midBassCutL = BiquadFilter()
    private val midBassCutR = BiquadFilter()
    private val presenceL = BiquadFilter()
    private val presenceR = BiquadFilter()
    private val airShelfL = BiquadFilter()
    private val airShelfR = BiquadFilter()

    // Pitch-shift anti-aliasing lowpass: tracks the downstream Sonic pitch ratio
    // so content above Nyquist/pitchRatio never folds back into the audible band
    // when the song is pitched up (always engaged; transparent at ratio <= 1).
    private val aaLpfL = BiquadFilter()
    private val aaLpfR = BiquadFilter()

    // --- FX & Feel: freeze pad, head-tracked stereo, auto-duck ---
    // Rolling capture ring (post-DSP, pre-pad) powers the freeze snapshot.
    private var capL = FloatArray(0)
    private var capR = FloatArray(0)
    private var capW = 0
    private var capMask = 0

    @Volatile var freezeRequested = false   // UI presses FREEZE -> audio thread snapshots
    @Volatile var freezeActive = false
    @Volatile var freezeLevel = 0.55f
    private var freezeBufL: FloatArray? = null
    private var freezeBufR: FloatArray? = null
    private var cfCos: FloatArray? = null
    private var cfSin: FloatArray? = null
    private var freezeLen = 0
    private var freezeXf = 0
    private var freezeP = 0
    private var activeFreezeGain = 0f

    @Volatile var headRotationTarget = 0f   // -1..1 from the gyroscope
    private var activeHeadRot = 0f

    @Volatile var duckVoiceLevel = 0f       // 0..1 from the mic monitor
    private var activeDuckGain = 1f
    private var duckHoldSamples = 0

    // 5-Band Studio Graphic EQ filters + active flags to skip flat 0dB bands
    private val eqFiltersL = Array(EqBandConfig.BAND_COUNT) { BiquadFilter() }
    private val eqFiltersR = Array(EqBandConfig.BAND_COUNT) { BiquadFilter() }
    private val eqBandActive = BooleanArray(EqBandConfig.BAND_COUNT)

    // Side-channel HPF so sub-bass remains phase-coherent and punchy when widening
    private val sideHpf = BiquadFilter()

    // Crossfeed ITD delay lines & head-shadowing 1-pole LPF
    private val crossDelaySize = 64
    private val crossBufL = FloatArray(crossDelaySize)
    private val crossBufR = FloatArray(crossDelaySize)
    private var crossWriteIdx = 0
    private var crossItdSamples = 13
    private var crossShadowL = 0f
    private var crossShadowR = 0f
    private var crossShadowCoeff = 0.89f

    // 6-tap treated studio room early reflections (max 4096 samples ~ 85 ms @ 48 kHz)
    private val roomDelaySize = 4096
    private val roomBufL = FloatArray(roomDelaySize)
    private val roomBufR = FloatArray(roomDelaySize)
    private var roomWriteIdx = 0
    private val roomTapsL = IntArray(6)
    private val roomTapsR = IntArray(6)
    private val roomTapGains = floatArrayOf(0.28f, -0.22f, 0.18f, -0.15f, 0.11f, -0.08f)
    private val roomHpfL = BiquadFilter()
    private val roomHpfR = BiquadFilter()
    private val roomLpfL = BiquadFilter()
    private val roomLpfR = BiquadFilter()

    // Ultra-lightweight Stereo Schroeder Reverb (4 parallel damped combs + 2 series allpass)
    private val combCount = 4
    private val maxCombSize = 4096
    private val combBufL = Array(combCount) { FloatArray(maxCombSize) }
    private val combBufR = Array(combCount) { FloatArray(maxCombSize) }
    private val combLenL = IntArray(combCount)
    private val combLenR = IntArray(combCount)
    private val combIdxL = IntArray(combCount)
    private val combIdxR = IntArray(combCount)
    private val combDampL = FloatArray(combCount)
    private val combDampR = FloatArray(combCount)
    private var combFeedback = 0.72f
    private val combDampCoeff = 0.34f

    private val allpassCount = 2
    private val maxAllpassSize = 1024
    private val apBufL = Array(allpassCount) { FloatArray(maxAllpassSize) }
    private val apBufR = Array(allpassCount) { FloatArray(maxAllpassSize) }
    private val apLenL = IntArray(allpassCount)
    private val apLenR = IntArray(allpassCount)
    private val apIdxL = IntArray(allpassCount)
    private val apIdxR = IntArray(allpassCount)
    private val reverbHpfL = BiquadFilter()
    private val reverbHpfR = BiquadFilter()

    // Transparent look-ahead peak limiter (~2.2 ms look-ahead)
    private val limMaxBuffer = 256
    private val limDelayL = FloatArray(limMaxBuffer)
    private val limDelayR = FloatArray(limMaxBuffer)
    private val limPeakRing = FloatArray(limMaxBuffer)
    private var limWriteIdx = 0
    private var limLookAheadSamples = 96
    private var limGain = 1f
    private var limReleaseCoeff = 0.9996f
    private val limCeiling = 0.944f // -0.5 dBFS

    // Active smoothed parameters
    private var activeBypassMix = 1f // 1f = DSP Active, 0f = Bypass
    private var activeCrossAmount = 0.42f
    private var activeRoomAmount = 0.24f
    private var activeReverbAmount = 0.14f
    private var activeStereoWidth = 1.04f
    private var makeupGainLinear = 1f

    fun configure(sampleRateHz: Int, encodingLabel: String) {
        sampleRate = sampleRateHz.coerceAtLeast(8000).toFloat()
        telemetry.configure(sampleRateHz, encodingLabel)

        crossItdSamples = (0.00028f * sampleRate).roundToInt().coerceIn(4, crossDelaySize - 2)
        crossShadowCoeff = exp(-2.0 * PI * 850.0 / sampleRate).toFloat()

        // Treated studio control room reflection tap times (ms)
        val tapMsL = floatArrayOf(4.6f, 8.1f, 11.8f, 16.4f, 22.1f, 28.5f)
        val tapMsR = floatArrayOf(5.1f, 7.6f, 12.4f, 15.8f, 23.0f, 27.9f)
        for (i in 0 until 6) {
            roomTapsL[i] = (tapMsL[i] * 0.001f * sampleRate).roundToInt().coerceIn(16, roomDelaySize - 2)
            roomTapsR[i] = (tapMsR[i] * 0.001f * sampleRate).roundToInt().coerceIn(16, roomDelaySize - 2)
        }

        // Prime-proportioned Schroeder comb & allpass lengths scaled to current sampleRate
        val combMsBase = floatArrayOf(29.7f, 37.1f, 41.1f, 43.7f)
        val stereoSpreadMs = 0.52f
        for (c in 0 until combCount) {
            combLenL[c] = (combMsBase[c] * 0.001f * sampleRate).roundToInt().coerceIn(64, maxCombSize - 1)
            combLenR[c] = ((combMsBase[c] + stereoSpreadMs) * 0.001f * sampleRate).roundToInt().coerceIn(64, maxCombSize - 1)
        }

        val apMsBase = floatArrayOf(5.0f, 1.7f)
        for (a in 0 until allpassCount) {
            apLenL[a] = (apMsBase[a] * 0.001f * sampleRate).roundToInt().coerceIn(16, maxAllpassSize - 1)
            apLenR[a] = ((apMsBase[a] + 0.28f) * 0.001f * sampleRate).roundToInt().coerceIn(16, maxAllpassSize - 1)
        }

        limLookAheadSamples = (0.0022f * sampleRate).roundToInt().coerceIn(16, limMaxBuffer - 2)
        limReleaseCoeff = exp(-1.0 / (0.065 * sampleRate)).toFloat()

        // Freeze-pad capture ring: >= 4 s, power of two for masked indexing.
        var ring = 1
        while (ring < (4.0f * sampleRate).toInt()) ring = ring shl 1
        capL = FloatArray(ring)
        capR = FloatArray(ring)
        capMask = ring - 1
        capW = 0
        freezeRequested = false
        freezeActive = false
        freezeBufL = null
        freezeBufR = null
        cfCos = null
        cfSin = null
        freezeLen = 0
        freezeXf = 0
        freezeP = 0
        activeFreezeGain = 0f
        activeDuckGain = 1f
        duckHoldSamples = 0
        activeHeadRot = headRotationTarget

        hpfL.setHighPass(sampleRate, 28f, 0.707f)
        hpfR.setHighPass(sampleRate, 28f, 0.707f)
        aaLpfL.setLowPass(sampleRate, 0.45f * sampleRate, 0.707f)
        aaLpfR.setLowPass(sampleRate, 0.45f * sampleRate, 0.707f)
        sideHpf.setHighPass(sampleRate, 95f, 0.707f)
        roomHpfL.setHighPass(sampleRate, 180f, 0.707f)
        roomHpfR.setHighPass(sampleRate, 180f, 0.707f)
        roomLpfL.setLowPass(sampleRate, 4600f, 0.707f)
        roomLpfR.setLowPass(sampleRate, 4600f, 0.707f)
        reverbHpfL.setHighPass(sampleRate, 200f, 0.707f)
        reverbHpfR.setHighPass(sampleRate, 200f, 0.707f)

        paramsDirty = true
        flush()
    }

    fun updateParams(params: DspParams) {
        targetParams = params
        paramsDirty = true
    }

    fun flush() {
        hpfL.reset()
        hpfR.reset()
        subShelfL.reset()
        subShelfR.reset()
        midBassCutL.reset()
        midBassCutR.reset()
        presenceL.reset()
        presenceR.reset()
        airShelfL.reset()
        airShelfR.reset()
        aaLpfL.reset()
        aaLpfR.reset()
        for (b in 0 until EqBandConfig.BAND_COUNT) {
            eqFiltersL[b].reset()
            eqFiltersR[b].reset()
        }
        sideHpf.reset()
        roomHpfL.reset()
        roomHpfR.reset()
        roomLpfL.reset()
        roomLpfR.reset()
        reverbHpfL.reset()
        reverbHpfR.reset()

        crossBufL.fill(0f)
        crossBufR.fill(0f)
        crossShadowL = 0f
        crossShadowR = 0f

        roomBufL.fill(0f)
        roomBufR.fill(0f)

        for (c in 0 until combCount) {
            combBufL[c].fill(0f)
            combBufR[c].fill(0f)
            combDampL[c] = 0f
            combDampR[c] = 0f
            combIdxL[c] = 0
            combIdxR[c] = 0
        }
        for (a in 0 until allpassCount) {
            apBufL[a].fill(0f)
            apBufR[a].fill(0f)
            apIdxL[a] = 0
            apIdxR[a] = 0
        }

        limDelayL.fill(0f)
        limDelayR.fill(0f)
        limPeakRing.fill(0f)
        limGain = 1f
        telemetry.reset()
    }

    private fun applyFilterCoefficients(p: DspParams) {
        subShelfL.setLowShelf(sampleRate, 54f, p.subBassDb)
        subShelfR.setLowShelf(sampleRate, 54f, p.subBassDb)

        val midBassCutDb = -1.6f - (p.roomSpace * 1.4f)
        midBassCutL.setPeakingEq(sampleRate, 195f, midBassCutDb, 1.35f)
        midBassCutR.setPeakingEq(sampleRate, 195f, midBassCutDb, 1.35f)

        presenceL.setPeakingEq(sampleRate, 2850f, p.presenceDb * 0.85f, 0.9f)
        presenceR.setPeakingEq(sampleRate, 2850f, p.presenceDb * 0.85f, 0.9f)

        airShelfL.setHighShelf(sampleRate, 9500f, p.presenceDb * 0.45f)
        airShelfR.setHighShelf(sampleRate, 9500f, p.presenceDb * 0.45f)

        // Anti-alias cutoff follows the pitch ratio (transparent when <= 1.02).
        // sampleRate is always >= 8000, so 0.45*sampleRate >= 3600 > 800 (min bound).
        val aaCutoffHz = (0.5f * sampleRate / p.pitchRatio.coerceAtLeast(1.02f))
            .coerceIn(800f, 0.45f * sampleRate)
        aaLpfL.setLowPass(sampleRate, aaCutoffHz, 0.707f)
        aaLpfR.setLowPass(sampleRate, aaCutoffHz, 0.707f)

        var eqAvgDb = 0f
        for (b in 0 until EqBandConfig.BAND_COUNT) {
            val gainDb = p.eqBandsDb.getOrElse(b) { 0f }.coerceIn(EqBandConfig.MIN_DB, EqBandConfig.MAX_DB)
            val active = abs(gainDb) >= 0.05f
            eqBandActive[b] = active
            if (active) {
                eqAvgDb += gainDb
                val freq = EqBandConfig.FREQUENCIES_HZ[b]
                when (b) {
                    0 -> {
                        eqFiltersL[b].setLowShelf(sampleRate, freq, gainDb, 0.85f)
                        eqFiltersR[b].setLowShelf(sampleRate, freq, gainDb, 0.85f)
                    }
                    EqBandConfig.BAND_COUNT - 1 -> {
                        eqFiltersL[b].setHighShelf(sampleRate, freq, gainDb, 0.85f)
                        eqFiltersR[b].setHighShelf(sampleRate, freq, gainDb, 0.85f)
                    }
                    else -> {
                        eqFiltersL[b].setPeakingEq(sampleRate, freq, gainDb, 1.15f)
                        eqFiltersR[b].setPeakingEq(sampleRate, freq, gainDb, 1.15f)
                    }
                }
            }
        }
        eqAvgDb /= EqBandConfig.BAND_COUNT.toFloat()

        // Reverb decay maps 0..1 -> feedback 0.45 .. 0.92 (stays < 1 with comb damping)
        combFeedback = 0.45f + p.reverbDecay.coerceIn(0f, 1f) * 0.47f

        // Loudness-matched A/B compensation across EQ, crossfeed, room, and reverb
        val eqEnergyCompDb = -(p.subBassDb * 0.14f + p.presenceDb * 0.16f + midBassCutDb * 0.12f + eqAvgDb * 0.38f)
        val spaceCompDb = (p.crossfeedAmount * 0.55f) - (p.roomSpace * 0.35f) - (p.reverbAmount * 0.45f)
        val totalCompDb = (eqEnergyCompDb + spaceCompDb).coerceIn(-5f, 4f)
        makeupGainLinear = 10.0.pow(totalCompDb / 20.0).toFloat()
    }

    /** Snapshot the recent audio into an endless crossfaded drone (UI thread safe). */
    fun requestFreeze() {
        freezeRequested = true
    }

    /** Fade the pad out; buffers stay cached for the next freeze. */
    fun unfreeze() {
        freezeActive = false
    }

    /**
     * Processes stereo audio in-place inside [leftSamples] and [rightSamples] for [frameCount] frames.
     */
    fun processBlock(leftSamples: FloatArray, rightSamples: FloatArray, frameCount: Int) {
        val p = targetParams
        if (paramsDirty) {
            applyFilterCoefficients(p)
            paramsDirty = false
        }

        if (freezeRequested) {
            freezeRequested = false
            snapshotFreeze()
        }

        val targetMix = if (p.isBypassed) 0f else 1f
        val targetCross = p.crossfeedAmount.coerceIn(0f, 1f)
        val targetRoom = p.roomSpace.coerceIn(0f, 1f)
        val targetReverb = p.reverbAmount.coerceIn(0f, 1f)
        val targetWidth = p.stereoWidth.coerceIn(0.5f, 2.4f)
        val slew = 0.0018f

        val crossMask = crossDelaySize - 1
        val roomMask = roomDelaySize - 1
        val limMask = limMaxBuffer - 1

        val eq0 = eqBandActive[0]
        val eq1 = eqBandActive[1]
        val eq2 = eqBandActive[2]
        val eq3 = eqBandActive[3]
        val eq4 = eqBandActive[4]

        for (i in 0 until frameCount) {
            val rawL = leftSamples[i]
            val rawR = rightSamples[i]

            activeBypassMix += (targetMix - activeBypassMix) * slew
            activeHeadRot += (headRotationTarget - activeHeadRot) * 0.001f
            activeCrossAmount += (targetCross - activeCrossAmount) * slew
            activeRoomAmount += (targetRoom - activeRoomAmount) * slew
            activeReverbAmount += (targetReverb - activeReverbAmount) * slew
            activeStereoWidth += (targetWidth - activeStereoWidth) * slew

            val runDsp = activeBypassMix > 0.001f

            val stageL: Float
            val stageR: Float
            if (runDsp) {
                // 1. Sub-bass tightness + mid-bass taming + presence/clarity
                var l = hpfL.process(rawL)
                var r = hpfR.process(rawR)
                l = subShelfL.process(l)
                r = subShelfR.process(r)
                l = midBassCutL.process(l)
                r = midBassCutR.process(r)

                // 2. 5-Band Studio Graphic EQ (flat bands skipped for CPU efficiency)
                if (eq0) { l = eqFiltersL[0].process(l); r = eqFiltersR[0].process(r) }
                if (eq1) { l = eqFiltersL[1].process(l); r = eqFiltersR[1].process(r) }
                if (eq2) { l = eqFiltersL[2].process(l); r = eqFiltersR[2].process(r) }
                if (eq3) { l = eqFiltersL[3].process(l); r = eqFiltersR[3].process(r) }
                if (eq4) { l = eqFiltersL[4].process(l); r = eqFiltersR[4].process(r) }

                l = presenceL.process(l)
                r = presenceR.process(r)
                l = airShelfL.process(l)
                r = airShelfR.process(r)

                // Pitch-shift anti-aliasing (transparent at normal pitch)
                l = aaLpfL.process(l)
                r = aaLpfR.process(r)

                // 3. Stereo Crossfeed (ITD + Acoustic Head Shadowing LPF)
                crossBufL[crossWriteIdx] = l
                crossBufR[crossWriteIdx] = r
                // Head-tracked rotation: differential ITD + gain tilt so the
                // soundstage slides opposite the way the phone turns.
                val rot = activeHeadRot
                val rotDelay = (rot * 10f).roundToInt()
                val readL = (crossWriteIdx - crossItdSamples - rotDelay) and crossMask
                val readR = (crossWriteIdx - crossItdSamples + rotDelay) and crossMask
                val delayedL = crossBufL[readL]
                val delayedR = crossBufR[readR]
                crossWriteIdx = (crossWriteIdx + 1) and crossMask

                crossShadowL = (1f - crossShadowCoeff) * delayedL + crossShadowCoeff * crossShadowL
                crossShadowR = (1f - crossShadowCoeff) * delayedR + crossShadowCoeff * crossShadowR

                val directScale = 1f - 0.22f * activeCrossAmount
                val crossScale = 0.34f * activeCrossAmount
                val cfL = l * directScale * (1f + 0.30f * rot) + crossShadowR * crossScale
                val cfR = r * directScale * (1f - 0.30f * rot) + crossShadowL * crossScale

                // 4. Frequency-aware Mid/Side Stereo Width (sub-bass < 95 Hz kept centered)
                val mid = 0.5f * (cfL + cfR)
                val side = 0.5f * (cfL - cfR)
                val sideHigh = sideHpf.process(side)
                val sideLow = side - sideHigh
                val scaledSide = sideLow * 0.65f + sideHigh * activeStereoWidth
                var outStageL = mid + scaledSide
                var outStageR = mid - scaledSide

                // 5. Studio Near-Field Room Early Reflections (skipped if < 0.5%)
                if (activeRoomAmount > 0.005f) {
                    roomBufL[roomWriteIdx] = outStageL
                    roomBufR[roomWriteIdx] = outStageR
                    var earlyL = 0f
                    var earlyR = 0f
                    for (t in 0 until 6) {
                        val tapL = roomBufL[(roomWriteIdx - roomTapsL[t]) and roomMask]
                        val tapR = roomBufR[(roomWriteIdx - roomTapsR[t]) and roomMask]
                        val g = roomTapGains[t]
                        if ((t and 1) == 0) {
                            earlyL += tapL * g
                            earlyR += tapR * g
                        } else {
                            earlyL += tapR * g
                            earlyR += tapL * g
                        }
                    }
                    roomWriteIdx = (roomWriteIdx + 1) and roomMask
                    earlyL = roomLpfL.process(roomHpfL.process(earlyL))
                    earlyR = roomLpfR.process(roomHpfR.process(earlyR))
                    val roomBlend = 0.20f * activeRoomAmount
                    outStageL += earlyL * roomBlend
                    outStageR += earlyR * roomBlend
                }

                // 6. Lightweight Studio Reverb Tail (4 damped combs + 2 allpass, skipped at 0%)
                if (activeReverbAmount > 0.005f) {
                    val revInL = reverbHpfL.process(outStageL) * 0.35f
                    val revInR = reverbHpfR.process(outStageR) * 0.35f
                    var revSumL = 0f
                    var revSumR = 0f

                    for (c in 0 until combCount) {
                        val idxL = combIdxL[c]
                        val bufL = combBufL[c]
                        val outCL = bufL[idxL]
                        var dampL = outCL * (1f - combDampCoeff) + combDampL[c] * combDampCoeff
                        if (abs(dampL) < 1e-18f) dampL = 0f
                        combDampL[c] = dampL
                        bufL[idxL] = revInL + dampL * combFeedback
                        combIdxL[c] = if (idxL + 1 >= combLenL[c]) 0 else idxL + 1
                        revSumL += outCL

                        val idxR = combIdxR[c]
                        val bufR = combBufR[c]
                        val outCR = bufR[idxR]
                        var dampR = outCR * (1f - combDampCoeff) + combDampR[c] * combDampCoeff
                        if (abs(dampR) < 1e-18f) dampR = 0f
                        combDampR[c] = dampR
                        bufR[idxR] = revInR + dampR * combFeedback
                        combIdxR[c] = if (idxR + 1 >= combLenR[c]) 0 else idxR + 1
                        revSumR += outCR
                    }

                    var apOutL = revSumL * 0.25f
                    var apOutR = revSumR * 0.25f
                    for (a in 0 until allpassCount) {
                        val idxAL = apIdxL[a]
                        val bufAL = apBufL[a]
                        val delayedAL = bufAL[idxAL]
                        val nextAL = apOutL + delayedAL * 0.5f
                        bufAL[idxAL] = if (abs(nextAL) < 1e-18f) 0f else nextAL
                        apOutL = delayedAL - apOutL * 0.5f
                        apIdxL[a] = if (idxAL + 1 >= apLenL[a]) 0 else idxAL + 1

                        val idxAR = apIdxR[a]
                        val bufAR = apBufR[a]
                        val delayedAR = bufAR[idxAR]
                        val nextAR = apOutR + delayedAR * 0.5f
                        bufAR[idxAR] = if (abs(nextAR) < 1e-18f) 0f else nextAR
                        apOutR = delayedAR - apOutR * 0.5f
                        apIdxR[a] = if (idxAR + 1 >= apLenR[a]) 0 else idxAR + 1
                    }

                    val wet = activeReverbAmount * 0.42f
                    outStageL += apOutL * wet
                    outStageR += apOutR * wet
                }

                stageL = outStageL * makeupGainLinear
                stageR = outStageR * makeupGainLinear
            } else {
                stageL = rawL
                stageR = rawR
            }

            // 7. Instant Loudness-Matched A/B Crossfade
            var mixedL = rawL * (1f - activeBypassMix) + stageL * activeBypassMix
            var mixedR = rawR * (1f - activeBypassMix) + stageR * activeBypassMix

            // 7b. Rolling capture for the freeze pad (live signal only - never
            // feeds the pad back into itself).
            if (capL.isNotEmpty()) {
                capL[capW] = mixedL
                capR[capW] = mixedR
                capW = (capW + 1) and capMask
            }

            // 7c. Freeze pad: endless equal-power-crossfaded loop of the snapshot.
            val fTarget = if (freezeActive) freezeLevel.coerceIn(0f, 1f) else 0f
            activeFreezeGain += (fTarget - activeFreezeGain) * 0.0006f
            val fbL = freezeBufL
            val fbR = freezeBufR
            if ((freezeActive || activeFreezeGain > 1e-5f) && fbL != null && fbR != null && freezeLen > 0) {
                val fp = freezeP
                val sl: Float
                val sr2: Float
                if (fp >= freezeLen - freezeXf) {
                    val local = fp - (freezeLen - freezeXf)
                    val c = cfCos?.getOrNull(local) ?: 1f
                    val sn = cfSin?.getOrNull(local) ?: 0f
                    sl = fbL[fp] * c + fbL[local] * sn
                    sr2 = fbR[fp] * c + fbR[local] * sn
                } else {
                    sl = fbL[fp]
                    sr2 = fbR[fp]
                }
                if (activeFreezeGain > 1e-5f) {
                    mixedL += sl * activeFreezeGain
                    mixedR += sr2 * activeFreezeGain
                }
                freezeP = fp + 1
                if (freezeP >= freezeLen) freezeP = freezeXf
            }

            // 7d. Auto-duck: voice from the mic dips the whole mix for ~0.9 s.
            if (duckVoiceLevel > 0.14f) {
                duckHoldSamples = (0.9f * sampleRate).toInt()
            } else if (duckHoldSamples > 0) {
                duckHoldSamples -= 1
            }
            val duckTarget = if (duckHoldSamples > 0) 0.38f else 1f
            activeDuckGain += (duckTarget - activeDuckGain) * 0.0005f
            if (activeDuckGain < 0.9985f || activeDuckGain > 1.0015f) {
                mixedL *= activeDuckGain
                mixedR *= activeDuckGain
            }

            // 8. Look-Ahead Peak Limiter
            limDelayL[limWriteIdx] = mixedL
            limDelayR[limWriteIdx] = mixedR
            val instantPeak = max(abs(mixedL), abs(mixedR))
            limPeakRing[limWriteIdx] = instantPeak

            var windowMaxPeak = 0f
            for (k in 0 until limLookAheadSamples) {
                val pVal = limPeakRing[(limWriteIdx - k) and limMask]
                if (pVal > windowMaxPeak) windowMaxPeak = pVal
            }

            val targetGain = if (windowMaxPeak > limCeiling) {
                limCeiling / windowMaxPeak
            } else {
                1f
            }

            limGain = if (targetGain < limGain) {
                limGain * 0.65f + targetGain * 0.35f
            } else {
                limGain * limReleaseCoeff + targetGain * (1f - limReleaseCoeff)
            }

            val limOutIdx = (limWriteIdx - limLookAheadSamples) and limMask
            val outL = (limDelayL[limOutIdx] * limGain).coerceIn(-1f, 1f)
            val outR = (limDelayR[limOutIdx] * limGain).coerceIn(-1f, 1f)
            limWriteIdx = (limWriteIdx + 1) and limMask

            leftSamples[i] = outL
            rightSamples[i] = outR

            val grDb = if (limGain < 0.999f) {
                (-20f * ln(limGain.coerceAtLeast(1e-4f)) / ln(10f)).coerceIn(0f, 24f)
            } else {
                0f
            }

            telemetry.recordFrame(
                inL = rawL,
                inR = rawR,
                outL = outL,
                outR = outR,
                limiterGrDb = grDb,
                isBypassed = activeBypassMix < 0.5f
            )
        }
    }

    /** Copies the last ~3.5 s of captured audio into a seamless loop (audio thread). */
    private fun snapshotFreeze() {
        if (capL.isEmpty()) return
        val wantLen = (3.5f * sampleRate).toInt()
        val len = minOf(wantLen, capL.size)
        if (len < (sampleRate * 1.0f).toInt()) return // need at least 1 s of audio
        val xf = (0.5f * sampleRate).toInt().coerceIn(64, len / 4)
        val bufL = FloatArray(len)
        val bufR = FloatArray(len)
        val start = (capW - len) and capMask
        for (i in 0 until len) {
            val idx = (start + i) and capMask
            bufL[i] = capL[idx]
            bufR[i] = capR[idx]
        }
        val cArr = FloatArray(xf)
        val sArr = FloatArray(xf)
        for (i in 0 until xf) {
            val t = (i + 1) / xf.toFloat()
            cArr[i] = kotlin.math.cos((t * PI / 2.0)).toFloat()
            sArr[i] = kotlin.math.sin((t * PI / 2.0)).toFloat()
        }
        freezeBufL = bufL
        freezeBufR = bufR
        cfCos = cArr
        cfSin = sArr
        freezeLen = len
        freezeXf = xf
        freezeP = 0
        activeFreezeGain = 0f
        freezeActive = true
    }
}
