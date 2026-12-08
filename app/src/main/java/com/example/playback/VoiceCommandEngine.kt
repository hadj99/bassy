package com.example.playback

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * On-device keyword spotting without a neural net: every command is taught
 * from the user's own voice.
 *
 *  - MFCC front end (25 ms frames, 10 ms hop, 26 mel bands, 13 coefficients + deltas)
 *  - adaptive energy VAD segments speech out of the mic stream
 *  - DTW template matching classifies a segment against enrolled takes
 *  - per-word accept thresholds calibrated from enrollment intra-distances
 *
 * Everything runs on the mic thread; commands are dispatched through [onCommand].
 */
class VoiceCommandEngine(
    private val onCommand: (String) -> Unit
) {

    data class Enrollment(
        val wordIndex: Int,
        val takeIndex: Int,
        val recording: Boolean
    )

    // words in fixed order; templates[wordIdx] = list of takes, each take = frames
    private val templates = MutableList(WORDS.size) { mutableListOf<List<FloatArray>>() }
    private val thresholds = DoubleArray(WORDS.size) { DEFAULT_THRESHOLD }

    var hasTemplates: Boolean = false
        private set

    // ---- runtime segmentation state (mic thread) ----
    private val sampleRate = 16000
    private var noiseFloor = 0.01
    private var inSpeech = false
    private var quietFrames = 0
    private var speechFrames = 0
    private var segment = ArrayList<FloatArray>(128)
    private var lastFireAt = 0L

    // ---- enrollment capture state (mic thread) ----
    @Volatile var captureTake = false
    private var captureBuf = ArrayList<Short>(sampleRate * 2)
    private val captureLock = Any()

    fun clearTemplates() {
        for (i in templates.indices) templates[i].clear()
        thresholds.fill(DEFAULT_THRESHOLD)
        hasTemplates = false
    }

    fun addTake(wordIndex: Int, frames: List<FloatArray>) {
        if (wordIndex !in WORDS.indices || frames.size < MIN_FRAMES) return
        templates[wordIndex].add(withDeltas(frames))
        calibrate()
        hasTemplates = templates.all { it.size >= 2 }
    }

    /** Append first-order delta coefficients (26 dims total). */
    private fun withDeltas(frames: List<FloatArray>): List<FloatArray> {
        val n = frames.size
        if (n < 3) return frames
        return frames.mapIndexed { t, c ->
            val out = FloatArray(NUM_CEPS * 2)
            System.arraycopy(c, 0, out, 0, NUM_CEPS)
            for (d in 0 until NUM_CEPS) {
                val prev = frames[maxOf(t - 2, 0)][d]
                val next = frames[minOf(t + 2, n - 1)][d]
                out[NUM_CEPS + d] = (next - prev) / 4f
            }
            out
        }
    }

    /** Recompute per-word accept thresholds from enrollment consistency. */
    private fun calibrate() {
        for (w in templates.indices) {
            val takes = templates[w]
            if (takes.size < 2) continue
            var sum = 0.0
            var pairs = 0
            for (i in takes.indices) for (j in i + 1 until takes.size) {
                sum += dtw(takes[i], takes[j])
                pairs++
            }
            if (pairs > 0) {
                val intra = sum / pairs
                thresholds[w] = (intra * 1.65 + 0.05).coerceIn(0.15, 4.0)
            }
        }
    }

    fun encode(): String {
        val root = JSONObject()
        val words = JSONArray()
        for (w in WORDS.indices) {
            val takesArr = JSONArray()
            for (take in templates[w]) {
                val framesArr = JSONArray()
                for (frame in take) {
                    val fb = JSONArray()
                    for (v in frame) fb.put(v.toDouble())
                    framesArr.put(fb)
                }
                takesArr.put(framesArr)
            }
            words.put(takesArr)
        }
        root.put("words", words)
        return root.toString()
    }

    fun load(json: String) {
        clearTemplates()
        if (json.isBlank()) return
        try {
            val root = JSONObject(json)
            val words = root.getJSONArray("words")
            for (w in 0 until minOf(words.length(), WORDS.size)) {
                val takesArr = words.getJSONArray(w)
                for (t in 0 until takesArr.length()) {
                    val framesArr = takesArr.getJSONArray(t)
                    val take = ArrayList<FloatArray>(framesArr.length())
                    for (f in 0 until framesArr.length()) {
                        val fb = framesArr.getJSONArray(f)
                        val frame = FloatArray(fb.length())
                        for (c in frame.indices) frame[c] = fb.getDouble(c).toFloat()
                        take.add(frame)
                    }
                    templates[w].add(take)
                }
            }
            calibrate()
            hasTemplates = templates.all { it.size >= 2 }
        } catch (_: Exception) {
            clearTemplates()
        }
    }

    // ---- enrollment capture (fed from the mic thread) ----

    fun beginCapture() {
        synchronized(captureLock) {
            captureBuf = ArrayList<Short>(sampleRate * 2)
            captureTake = true
        }
    }

    /** Stops capture and returns the trimmed MFCC frames, or null if too short. */
    fun endCapture(): List<FloatArray>? {
        val pcm: ShortArray
        synchronized(captureLock) {
            captureTake = false
            pcm = captureBuf.toShortArray()
        }
        if (pcm.size < sampleRate / 4) return null // < 250 ms
        return segmentToFrames(pcm, 0, pcm.size)
    }

    // ---- runtime streaming (mic thread) ----

    fun feed(samples: ShortArray, count: Int) {
        synchronized(captureLock) {
            if (captureTake) {
                for (i in 0 until count) captureBuf.add(samples[i])
                if (captureBuf.size > sampleRate * 3) captureTake = false
            }
        }
        if (!hasTemplates) return

        for (i in 0 until count) {
            val x = samples[i] / 32768f
            val energy = abs(x)

            // adaptive noise floor: follows quiet quickly, loud slowly
            if (energy < noiseFloor) noiseFloor += (energy - noiseFloor) * 0.05f
            else noiseFloor += (energy - noiseFloor) * 0.001f

            // frame accumulator: 400-sample frames, hop 160 handled below
            frameBuf[frameLen] = x
            frameLen++
            if (frameLen >= FRAME_LEN) {
                processFrame()
                // shift by hop
                System.arraycopy(frameBuf, HOP, frameBuf, 0, FRAME_LEN - HOP)
                frameLen = FRAME_LEN - HOP
            }
        }
    }

    private val frameBuf = FloatArray(FRAME_LEN)
    private var frameLen = 0
    private val runtimePreemph = FloatArray(1)

    private fun processFrame() {
        // VAD on frame RMS
        var sumSq = 0.0
        for (i in 0 until FRAME_LEN) sumSq += frameBuf[i].toDouble() * frameBuf[i]
        val rms = sqrt(sumSq / FRAME_LEN)
        val threshold = maxOf(noiseFloor * 3.5, 0.008)
        val voiced = rms > threshold

        if (voiced) {
            if (!inSpeech) {
                inSpeech = true
                segment.clear()
                speechFrames = 0
            }
            quietFrames = 0
        } else if (inSpeech) {
            quietFrames++
            if (quietFrames > QUIET_END_FRAMES) {
                inSpeech = false
                finishSegment()
                return
            }
        }

        if (inSpeech && voiced) {
            val mfcc = mfccFrame(frameBuf.copyOf(), runtimePreemph)
            if (mfcc != null) {
                segment.add(mfcc)
                speechFrames++
                if (segment.size > MAX_FRAMES) finishSegment()
            }
        }
    }

    private fun finishSegment() {
        val frames = segment
        segment = ArrayList(128)
        inSpeech = false
        quietFrames = 0
        if (frames.size < MIN_FRAMES) return

        val now = System.currentTimeMillis()
        if (now - lastFireAt < COOLDOWN_MS) return

        val word = classify(withDeltas(frames)) ?: return
        lastFireAt = now
        onCommand(WORD_COMMANDS[word])
    }

    private fun classify(frames: List<FloatArray>): Int? {
        var bestWord = -1
        var bestCost = Double.MAX_VALUE
        var secondCost = Double.MAX_VALUE
        for (w in templates.indices) {
            if (templates[w].isEmpty()) continue
            var wordBest = Double.MAX_VALUE
            for (take in templates[w]) {
                val cost = dtw(frames, take)
                if (cost < wordBest) wordBest = cost
            }
            if (wordBest < bestCost) {
                secondCost = bestCost
                bestCost = wordBest
                bestWord = w
            } else if (wordBest < secondCost) {
                secondCost = wordBest
            }
        }
        if (bestWord < 0) return null
        if (bestCost > thresholds[bestWord]) return null
        // margin: the winner must clearly beat the runner-up
        if (secondCost < Double.MAX_VALUE && bestCost > secondCost * 0.92) return null
        return bestWord
    }

    // ---- feature extraction ----

    private fun segmentToFrames(pcm: ShortArray, off: Int, len: Int): List<FloatArray>? {
        // VAD trim: drop leading/trailing low-energy frames
        val frames = ArrayList<FloatArray>(len / HOP + 1)
        val preemph = FloatArray(1) // fresh state per take
        var i = off
        while (i + FRAME_LEN <= off + len) {
            val frame = FloatArray(FRAME_LEN)
            var sumSq = 0.0
            for (j in 0 until FRAME_LEN) {
                val v = pcm[i + j] / 32768f
                frame[j] = v
                sumSq += v.toDouble() * v
            }
            val rms = sqrt(sumSq / FRAME_LEN)
            if (rms > 0.01) {
                val m = mfccFrame(frame, preemph)
                if (m != null) frames.add(m)
            }
            i += HOP
        }
        if (frames.size < MIN_FRAMES) return null
        return frames
    }

    private fun mfccFrame(frame: FloatArray, preemphState: FloatArray): FloatArray? {
        // pre-emphasis (state[0] carries the previous sample across frames)
        val emphasized = FloatArray(FRAME_LEN)
        for (i in frame.indices) {
            val x = frame[i]
            emphasized[i] = x - 0.97f * preemphState[0]
            preemphState[0] = x
        }
        // Hamming window
        for (i in emphasized.indices) {
            val w = (0.54 - 0.46 * cos(2.0 * PI_D * i / (FRAME_LEN - 1))).toFloat()
            emphasized[i] *= w
        }
        // FFT (radix-2, zero-padded to 512)
        val re = FloatArray(FFT_LEN)
        val im = FloatArray(FFT_LEN)
        System.arraycopy(emphasized, 0, re, 0, FRAME_LEN)
        fft(re, im)
        // power spectrum
        val power = FloatArray(FFT_LEN / 2 + 1)
        for (k in power.indices) power[k] = re[k] * re[k] + im[k] * im[k]
        // mel filterbank
        val mel = FloatArray(MEL_BANDS)
        for (m in 0 until MEL_BANDS) {
            val (f0, f1, f2) = melPoints(m)
            var acc = 0f
            val k0 = ((f0 / sampleRate) * FFT_LEN).toInt().coerceIn(0, power.lastIndex)
            val k1 = ((f1 / sampleRate) * FFT_LEN).toInt().coerceIn(0, power.lastIndex)
            val k2 = ((f2 / sampleRate) * FFT_LEN).toInt().coerceIn(0, power.lastIndex)
            for (k in k0..k1) {
                val denom = (k1 - k0).coerceAtLeast(1)
                acc += power[k] * ((k - k0) / denom.toFloat())
            }
            for (k in k1..k2) {
                val denom = (k2 - k1).coerceAtLeast(1)
                acc += power[k] * ((k2 - k) / denom.toFloat())
            }
            mel[m] = ln(acc + 1e-10f)
        }
        // DCT-II -> 13 cepstra
        val coeffs = FloatArray(NUM_CEPS)
        for (c in 0 until NUM_CEPS) {
            var sum = 0f
            for (m in 0 until MEL_BANDS) {
                sum += (mel[m] * cos(PI_D * c * (2.0 * m + 1) / (2.0 * MEL_BANDS))).toFloat()
            }
            coeffs[c] = sum
        }
        return coeffs
    }

    private fun melPoints(m: Int): Triple<Float, Float, Float> {
        val melLo = 0.0
        val melHi = hzToMel(4000.0)
        val step = (melHi - melLo) / (MEL_BANDS + 1)
        val mLo = melLo + step * m
        val mC = melLo + step * (m + 1)
        val mHi = melLo + step * (m + 2)
        return Triple(melToHz(mLo).toFloat(), melToHz(mC).toFloat(), melToHz(mHi).toFloat())
    }

    private fun hzToMel(hz: Double) = 2595.0 * kotlin.math.log10(1.0 + hz / 700.0)
    private fun melToHz(mel: Double) = 700.0 * (10.0.pow(mel / 2595.0) - 1.0)

    // ---- DTW ----

    private fun dtw(a: List<FloatArray>, b: List<FloatArray>): Double {
        val n = a.size
        val m = b.size
        val dp = Array(n + 1) { DoubleArray(m + 1) { Double.MAX_VALUE } }
        dp[0][0] = 0.0
        for (i in 1..n) {
            for (j in 1..m) {
                val d = dist(a[i - 1], b[j - 1])
                val best = minOf(dp[i - 1][j], dp[i][j - 1], dp[i - 1][j - 1])
                dp[i][j] = d + best
            }
        }
        return dp[n][m] / (n + m).toDouble()
    }

    private fun dist(x: FloatArray, y: FloatArray): Double {
        var sum = 0.0
        val n = minOf(x.size, y.size)
        for (i in 0 until n) {
            val d = (x[i] - y[i]).toDouble()
            sum += d * d
        }
        return sqrt(sum / n)
    }

    // ---- FFT ----

    private fun fft(re: FloatArray, im: FloatArray) {
        val n = re.size
        // bit reversal
        var j = 0
        for (i in 0 until n - 1) {
            if (i < j) {
                var t = re[i]; re[i] = re[j]; re[j] = t
                t = im[i]; im[i] = im[j]; im[j] = t
            }
            var m = n shr 1
            while (m >= 1 && j >= m) {
                j -= m
                m = m shr 1
            }
            j += m
        }
        // Cooley-Tukey
        var size = 2
        while (size <= n) {
            val half = size / 2
            val step = n / size
            var k = 0
            while (k < n) {
                var idx = k
                for (pair in 0 until half) {
                    val wr = cos(-2.0 * PI_D * pair / size).toFloat()
                    val wi = sin(-2.0 * PI_D * pair / size).toFloat()
                    val i0 = idx
                    val i1 = idx + half
                    val tr = re[i1] * wr - im[i1] * wi
                    val ti = re[i1] * wi + im[i1] * wr
                    re[i1] = re[i0] - tr
                    im[i1] = im[i0] - ti
                    re[i0] += tr
                    im[i0] += ti
                    idx++
                }
                k += size
            }
            size = size shl 1
        }
    }

    companion object {
        const val PI_D = kotlin.math.PI
        val WORDS = listOf("NEXT", "PREV", "LOUDER", "QUIETER", "STOP", "PLAY")
        private val WORD_COMMANDS = listOf("next", "prev", "louder", "quieter", "stop", "play")

        private const val FRAME_LEN = 400    // 25 ms @ 16 kHz
        private const val HOP = 160          // 10 ms
        private const val FFT_LEN = 512
        private const val MEL_BANDS = 26
        private const val NUM_CEPS = 13
        private const val MIN_FRAMES = 12    // ~120 ms of speech
        private const val MAX_FRAMES = 110   // ~1.1 s
        private const val QUIET_END_FRAMES = 30
        private const val COOLDOWN_MS = 1400L
        private const val DEFAULT_THRESHOLD = 1.65
    }
}
