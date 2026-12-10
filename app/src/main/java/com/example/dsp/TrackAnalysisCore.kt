package com.example.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure-Kotlin tempo (BPM) and musical-key estimator. No Android dependencies so the
 * math can be unit tested on the JVM.
 *
 * BPM  : half-wave rectified energy-flux onset envelope + autocorrelation with
 *        parabolic peak interpolation, folded into the 70..180 BPM dance-music range.
 * Key  : streaming Hann-windowed FFT folded into a 12-bin chroma, scored against the
 *        Krumhansl-Schmuckler major/minor key profiles.
 */
class TrackAnalysisCore(private val sampleRate: Int) {

    companion object {
        const val FFT_SIZE = 4096
        private const val MIN_BPM = 70
        private const val MAX_BPM = 180

        /** Autocorrelation searches down to half-tempo lags so 60 BPM tracks are found, then folded up. */
        private const val SEARCH_MIN_BPM = 35
        private val MAJOR_PROFILE = doubleArrayOf(
            6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88
        )
        private val MINOR_PROFILE = doubleArrayOf(
            6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17
        )
        private val NOTE_NAMES = arrayOf(
            "C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"
        )

        fun keyName(rootPitchClass: Int, minor: Boolean): String {
            val root = NOTE_NAMES[((rootPitchClass % 12) + 12) % 12]
            return if (minor) "${root}m" else root
        }
    }

    // --- Onset envelope (BPM) ---
    private val onsetHop = 1024
    private var energyPrev = 0f
    private var energyCarry = 0f
    private var energyCarryCount = 0
    private val onsetFrames = ArrayList<Float>(4096)

    // --- Chroma (key) ---
    private val window = FloatArray(FFT_SIZE) { n ->
        (0.5 - 0.5 * kotlin.math.cos(2.0 * PI * n / (FFT_SIZE - 1))).toFloat()
    }
    private val fftRe = FloatArray(FFT_SIZE)
    private val fftIm = FloatArray(FFT_SIZE)
    private val windowBuf = FloatArray(FFT_SIZE)
    private var windowFill = 0
    private var chromaHopDone = 0
    private val chroma = FloatArray(12)

    private var totalSamplesFed = 0L

    /**
     * Feed mono PCM (any chunk size). Call [finish] when decoding is done.
     * Returns true when enough audio has been consumed and feeding can stop early.
     */
    fun feed(samples: FloatArray, count: Int): Boolean {
        if (count <= 0) return false
        totalSamplesFed += count

        // 1) Onset envelope: frame energy at 1024-sample hops.
        var i = 0
        while (i < count) {
            val take = min(onsetHop - energyCarryCount, count - i)
            var acc = energyCarry
            for (k in 0 until take) {
                val s = samples[i + k]
                acc += s * s
            }
            energyCarry = acc
            energyCarryCount += take
            i += take
            if (energyCarryCount >= onsetHop) {
                val energy = energyCarry / onsetHop
                val flux = energy - energyPrev
                energyPrev = energy
                energyCarry = 0f
                energyCarryCount = 0
                onsetFrames.add(if (flux > 0f) flux else 0f)
            }
        }

        // 2) Chroma: windowed FFT every FFT_SIZE samples.
        var idx = 0
        while (idx < count) {
            val take = min(FFT_SIZE - windowFill, count - idx)
            System.arraycopy(samples, idx, windowBuf, windowFill, take)
            windowFill += take
            idx += take
            if (windowFill >= FFT_SIZE) {
                accumulateChroma()
                // 50% overlap keeps the chroma stable without doubling the CPU cost.
                val keep = FFT_SIZE / 2
                System.arraycopy(windowBuf, FFT_SIZE - keep, windowBuf, 0, keep)
                windowFill = keep
                chromaHopDone++
            }
        }

        return totalSamplesFed >= maxSamplesWanted()
    }

    private fun maxSamplesWanted(): Long = sampleRate.toLong() * 90

    private fun accumulateChroma() {
        for (n in 0 until FFT_SIZE) {
            val w = window[n]
            fftRe[n] = windowBuf[n] * w
            fftIm[n] = 0f
        }
        fftInPlace(fftRe, fftIm)

        for (bin in 1 until FFT_SIZE / 2) {
            val freq = bin.toFloat() * sampleRate / FFT_SIZE
            if (freq < 55f || freq > 5000f) continue
            val magnitude = sqrt(fftRe[bin] * fftRe[bin] + fftIm[bin] * fftIm[bin])
            if (magnitude <= 0f) continue
            val midi = 69f + 12f * log2(freq / 440f)
            val pitchClass = ((kotlin.math.round(midi).toInt() % 12) + 12) % 12
            chroma[pitchClass] += magnitude
        }
    }

    /** Runs once after feeding. Returns null when there is not enough audio to judge. */
    fun finish(): TrackAnalysis? {
        val frames = FloatArray(onsetFrames.size)
        for (i in onsetFrames.indices) frames[i] = onsetFrames[i]
        onsetFrames.clear()
        val bpm = estimateBpm(frames) ?: return null
        val key = estimateKey() ?: return null
        return TrackAnalysis(bpm = bpm, key = key.first, confidence = key.second)
    }

    private fun estimateBpm(onsets: FloatArray): Int? {
        // Need at least ~4 seconds of envelope for a trustworthy autocorrelation.
        val fps = sampleRate.toFloat() / onsetHop
        if (onsets.size < (4f * fps).toInt()) return null

        // Remove the slow DC drift of the envelope so transient peaks dominate.
        val win = (fps).toInt().coerceAtLeast(8)
        val trimmed = FloatArray(onsets.size)
        for (i in onsets.indices) {
            var sum = 0f
            var n = 0
            var j = i - win
            while (j <= i + win) {
                if (j in onsets.indices) {
                    sum += onsets[j]
                    n++
                }
                j++
            }
            val mean = if (n > 0) sum / n else 0f
            trimmed[i] = (onsets[i] - mean).coerceAtLeast(0f)
        }

        val minLag = (fps / MAX_BPM * 60f).toInt().coerceAtLeast(2)
        val maxLag = (fps / SEARCH_MIN_BPM * 60f).toInt().coerceAtMost(trimmed.size / 2)
        if (maxLag <= minLag + 1) return null

        var bestLag = minLag
        var bestScore = Double.NEGATIVE_INFINITY
        var sumScore = 0.0
        var count = 0
        val scores = DoubleArray(maxLag + 1)
        for (lag in minLag..maxLag) {
            var sum = 0.0
            val limit = trimmed.size - lag
            for (i in 0 until limit) {
                sum += trimmed[i].toDouble() * trimmed[i + lag].toDouble()
            }
            // Light bias toward the middle of the musical tempo range.
            val bpmAtLag = 60.0 * fps / lag
            val bias = 1.0 - 0.12 * abs(log2(bpmAtLag / 120.0))
            val score = sum * bias
            scores[lag] = score
            sumScore += score
            count++
            if (score > bestScore) {
                bestScore = score
                bestLag = lag
            }
        }
        if (count == 0 || bestScore <= 0.0) return null

        // Parabolic interpolation around the peak for sub-frame lag resolution.
        var refinedLag = bestLag.toDouble()
        if (bestLag > minLag && bestLag < maxLag) {
            val y0 = scores[bestLag - 1]
            val y1 = scores[bestLag]
            val y2 = scores[bestLag + 1]
            val denom = y0 - 2.0 * y1 + y2
            if (abs(denom) > 1e-12) {
                val delta = 0.5 * (y0 - y2) / denom
                if (abs(delta) <= 1.0) refinedLag += delta
            }
        }

        var bpm = 60.0 * fps / refinedLag
        while (bpm < MIN_BPM) bpm *= 2.0
        while (bpm > MAX_BPM) bpm /= 2.0

        val meanScore = sumScore / count
        val confidence = if (meanScore > 0) (bestScore / meanScore).coerceIn(0.0, 8.0) / 8.0 else 0.0
        val rounded = bpm.roundToInt()
        return if (rounded in MIN_BPM..MAX_BPM && confidence > 0.05) rounded else null
    }

    private fun estimateKey(): Pair<String, Float>? {
        var total = 0.0
        for (v in chroma) total += v
        if (total <= 1e-6 || chromaHopDone < 4) return null

        val norm = DoubleArray(12)
        for (i in 0 until 12) norm[i] = chroma[i] / total

        var bestRoot = 0
        var bestMinor = false
        var bestCorr = Double.NEGATIVE_INFINITY
        for (root in 0 until 12) {
            val majorCorr = correlation(norm, rotate(MAJOR_PROFILE, root))
            val minorCorr = correlation(norm, rotate(MINOR_PROFILE, root))
            if (majorCorr > bestCorr) {
                bestCorr = majorCorr
                bestRoot = root
                bestMinor = false
            }
            if (minorCorr > bestCorr) {
                bestCorr = minorCorr
                bestRoot = root
                bestMinor = true
            }
        }
        val confidence = bestCorr.coerceIn(0.0, 1.0).toFloat()
        return keyName(bestRoot, bestMinor) to confidence
    }

    private fun rotate(profile: DoubleArray, root: Int): DoubleArray {
        val out = DoubleArray(12)
        for (i in 0 until 12) out[i] = profile[(i - root + 12) % 12]
        return out
    }

    private fun correlation(a: DoubleArray, b: DoubleArray): Double {
        var sumA = 0.0
        var sumB = 0.0
        for (i in 0 until 12) {
            sumA += a[i]
            sumB += b[i]
        }
        val meanA = sumA / 12.0
        val meanB = sumB / 12.0
        var num = 0.0
        var denA = 0.0
        var denB = 0.0
        for (i in 0 until 12) {
            val da = a[i] - meanA
            val db = b[i] - meanB
            num += da * db
            denA += da * da
            denB += db * db
        }
        val den = sqrt(denA * denB)
        return if (den > 1e-12) num / den else 0.0
    }

    /** In-place iterative radix-2 Cooley-Tukey FFT. */
    private fun fftInPlace(re: FloatArray, im: FloatArray) {
        val n = re.size
        // Bit reversal permutation.
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j or bit
            if (i < j) {
                var tmp = re[i]; re[i] = re[j]; re[j] = tmp
                tmp = im[i]; im[i] = im[j]; im[j] = tmp
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wRe = kotlin.math.cos(ang).toFloat()
            val wIm = kotlin.math.sin(ang).toFloat()
            var start = 0
            while (start < n) {
                var curRe = 1f
                var curIm = 0f
                for (k in 0 until len / 2) {
                    val uRe = re[start + k]
                    val uIm = im[start + k]
                    val vRe = re[start + k + len / 2] * curRe - im[start + k + len / 2] * curIm
                    val vIm = re[start + k + len / 2] * curIm + im[start + k + len / 2] * curRe
                    re[start + k] = uRe + vRe
                    im[start + k] = uIm + vIm
                    re[start + k + len / 2] = uRe - vRe
                    im[start + k + len / 2] = uIm - vIm
                    val nextRe = curRe * wRe - curIm * wIm
                    curIm = curRe * wIm + curIm * wRe
                    curRe = nextRe
                }
                start += len
            }
            len = len shl 1
        }
    }
}
