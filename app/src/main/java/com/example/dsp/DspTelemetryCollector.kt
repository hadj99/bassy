package com.example.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lock-free circular snapshot collector + lightweight UI-side analyzer.
 * Audio thread only pushes 4 floats every decimated step; all spectrum / vectorscope
 * math runs on the UI/Default dispatcher at ~24 fps so weak phones never stutter.
 */
class DspTelemetryCollector {
    private val capacity = 256
    private val rawL = FloatArray(capacity)
    private val rawR = FloatArray(capacity)
    private val procL = FloatArray(capacity)
    private val procR = FloatArray(capacity)

    @Volatile
    private var writeIndex = 0

    @Volatile
    private var sampleRate = 48000

    @Volatile
    private var encodingLabel = "PCM 16-bit"

    @Volatile
    private var maxLimiterGrDb = 0f

    @Volatile
    private var rawPeakLinear = 0f

    @Volatile
    private var procPeakLinear = 0f

    @Volatile
    private var bypassed = false

    @Volatile
    var isActive = false

    private var decimateCounter = 0

    // Pre-allocated snapshot scratchpads for UI polling
    private val snapRawL = FloatArray(capacity)
    private val snapRawR = FloatArray(capacity)
    private val snapProcL = FloatArray(capacity)
    private val snapProcR = FloatArray(capacity)

    private val smoothedRawBands = FloatArray(DspTelemetry.BAND_COUNT)
    private val smoothedProcBands = FloatArray(DspTelemetry.BAND_COUNT)
    private var smoothedPhase = 1f
    private var smoothedWidth = 0f
    private var smoothedGrDb = 0f

    // 24 logarithmic center frequencies from 36 Hz to 15.5 kHz
    private val bandFreqs = FloatArray(DspTelemetry.BAND_COUNT) { idx ->
        val t = idx.toFloat() / (DspTelemetry.BAND_COUNT - 1)
        36f * (15500f / 36f).pow(t)
    }

    private var cachedSampleRate = -1
    private var cosTable = Array(DspTelemetry.BAND_COUNT) { FloatArray(128) }
    private var sinTable = Array(DspTelemetry.BAND_COUNT) { FloatArray(128) }
    private val hannWindow = FloatArray(128) { n ->
        (0.5 - 0.5 * cos(2.0 * PI * n / 127.0)).toFloat()
    }

    fun configure(sampleRateHz: Int, encoding: String) {
        sampleRate = sampleRateHz
        encodingLabel = encoding
    }

    /**
     * Called on the audio thread. Zero allocations.
     */
    fun recordFrame(
        inL: Float,
        inR: Float,
        outL: Float,
        outR: Float,
        limiterGrDb: Float,
        isBypassed: Boolean
    ) {
        bypassed = isBypassed
        val absIn = max(kotlin.math.abs(inL), kotlin.math.abs(inR))
        if (absIn > rawPeakLinear) rawPeakLinear = absIn
        val absOut = max(kotlin.math.abs(outL), kotlin.math.abs(outR))
        if (absOut > procPeakLinear) procPeakLinear = absOut
        if (limiterGrDb > maxLimiterGrDb) maxLimiterGrDb = limiterGrDb

        if (!isActive) return

        // Decimate by 2 when sample rate > 44.1 kHz? Actually storing consecutive samples
        // at native rate gives accurate high-frequency spectrum up to 16 kHz.
        val idx = writeIndex
        rawL[idx] = inL
        rawR[idx] = inR
        procL[idx] = outL
        procR[idx] = outR
        writeIndex = (idx + 1) and (capacity - 1)
        decimateCounter++
    }

    fun reset() {
        rawL.fill(0f)
        rawR.fill(0f)
        procL.fill(0f)
        procR.fill(0f)
        smoothedRawBands.fill(0f)
        smoothedProcBands.fill(0f)
        maxLimiterGrDb = 0f
        rawPeakLinear = 0f
        procPeakLinear = 0f
    }

    private fun ensureTrigTables(sr: Int) {
        if (cachedSampleRate == sr) return
        cachedSampleRate = sr
        val effectiveSr = sr.coerceAtLeast(8000).toDouble()
        for (b in 0 until DspTelemetry.BAND_COUNT) {
            val omega = 2.0 * PI * bandFreqs[b] / effectiveSr
            val cArr = cosTable[b]
            val sArr = sinTable[b]
            for (n in 0 until 128) {
                val angle = omega * n
                cArr[n] = cos(angle).toFloat()
                sArr[n] = sin(angle).toFloat()
            }
        }
    }

    /**
     * Computes 24-band Raw vs Processed spectrum, 64-point goniometer vectorscope,
     * stereo phase correlation, and limiter GR on the caller coroutine thread.
     */
    fun computeTelemetry(): DspTelemetry {
        val sr = sampleRate
        ensureTrigTables(sr)

        val head = writeIndex
        for (i in 0 until capacity) {
            val src = (head + i) and (capacity - 1)
            snapRawL[i] = rawL[src]
            snapRawR[i] = rawR[src]
            snapProcL[i] = procL[src]
            snapProcR[i] = procR[src]
        }

        // Compute 24-band DFT over the latest 128 windowed mono-summed samples
        val startOffset = capacity - 128
        for (b in 0 until DspTelemetry.BAND_COUNT) {
            val cArr = cosTable[b]
            val sArr = sinTable[b]
            var rawRe = 0f
            var rawIm = 0f
            var procRe = 0f
            var procIm = 0f
            for (n in 0 until 128) {
                val w = hannWindow[n]
                val idx = startOffset + n
                val rMono = 0.5f * (snapRawL[idx] + snapRawR[idx]) * w
                val pMono = 0.5f * (snapProcL[idx] + snapProcR[idx]) * w
                val c = cArr[n]
                val s = sArr[n]
                rawRe += rMono * c
                rawIm -= rMono * s
                procRe += pMono * c
                procIm -= pMono * s
            }
            val rawMag = sqrt(rawRe * rawRe + rawIm * rawIm) / 32f
            val procMag = sqrt(procRe * procRe + procIm * procIm) / 32f
            val rawNorm = ((20f * log10(rawMag.coerceAtLeast(1e-4f)) + 56f) / 56f).coerceIn(0f, 1f)
            val procNorm = ((20f * log10(procMag.coerceAtLeast(1e-4f)) + 56f) / 56f).coerceIn(0f, 1f)

            smoothedRawBands[b] = if (rawNorm > smoothedRawBands[b]) {
                0.65f * rawNorm + 0.35f * smoothedRawBands[b]
            } else {
                0.24f * rawNorm + 0.76f * smoothedRawBands[b]
            }
            smoothedProcBands[b] = if (procNorm > smoothedProcBands[b]) {
                0.65f * procNorm + 0.35f * smoothedProcBands[b]
            } else {
                0.24f * procNorm + 0.76f * smoothedProcBands[b]
            }
        }

        // Vectorscope (64 goniometer points rotated 45 deg: X = (R - L)*0.707, Y = (L + R)*0.707)
        val vecX = FloatArray(DspTelemetry.VECTOR_POINT_COUNT)
        val vecY = FloatArray(DspTelemetry.VECTOR_POINT_COUNT)
        val vecStart = capacity - DspTelemetry.VECTOR_POINT_COUNT * 2
        var sumLR = 0f
        var sumLL = 0f
        var sumRR = 0f
        var sumMidSq = 0f
        var sumSideSq = 0f

        for (i in 0 until DspTelemetry.VECTOR_POINT_COUNT) {
            val sIdx = vecStart + i * 2
            val l = snapProcL[sIdx]
            val r = snapProcR[sIdx]
            // Goniometer orientation: +Y is Center/Mono (L+R), +X is Right-leaning, -X is Left-leaning
            vecX[i] = ((r - l) * 0.7071f).coerceIn(-1f, 1f)
            vecY[i] = ((l + r) * 0.7071f).coerceIn(-1f, 1f)
        }

        for (i in startOffset until capacity) {
            val l = snapProcL[i]
            val r = snapProcR[i]
            sumLR += l * r
            sumLL += l * l
            sumRR += r * r
            val m = 0.5f * (l + r)
            val s = 0.5f * (l - r)
            sumMidSq += m * m
            sumSideSq += s * s
        }

        val denom = sqrt(sumLL * sumRR)
        val instantPhase = if (denom > 1e-7f) (sumLR / denom).coerceIn(-1f, 1f) else 1f
        smoothedPhase = 0.25f * instantPhase + 0.75f * smoothedPhase

        val totalEnergy = sumMidSq + sumSideSq
        val instantWidth = if (totalEnergy > 1e-7f) (sumSideSq / totalEnergy).coerceIn(0f, 1f) else 0f
        smoothedWidth = 0.25f * instantWidth + 0.75f * smoothedWidth

        val grSample = maxLimiterGrDb
        maxLimiterGrDb = 0f
        smoothedGrDb = if (grSample > smoothedGrDb) grSample else smoothedGrDb * 0.78f

        val inPeak = rawPeakLinear
        val outPeak = procPeakLinear
        rawPeakLinear = 0f
        procPeakLinear = 0f

        val inPeakDb = if (inPeak > 1e-4f) (20f * ln(inPeak) / ln(10f)).coerceIn(-60f, 0f) else -60f
        val outPeakDb = if (outPeak > 1e-4f) (20f * ln(outPeak) / ln(10f)).coerceIn(-60f, 0f) else -60f

        return DspTelemetry(
            rawSpectrum = smoothedRawBands.copyOf(),
            processedSpectrum = smoothedProcBands.copyOf(),
            vectorPointsX = vecX,
            vectorPointsY = vecY,
            phaseCorrelation = smoothedPhase,
            stereoWidthMeter = smoothedWidth,
            limiterGainReductionDb = smoothedGrDb,
            inputPeakDb = inPeakDb,
            outputPeakDb = outPeakDb,
            isBypassed = bypassed,
            sampleRateHz = sr,
            encodingLabel = encodingLabel
        )
    }
}
