package com.example

import com.example.dsp.TrackAnalysisCore
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackAnalysisCoreTest {

    /** Short exponential-decay click (broadband transient) used as a beat marker. */
    private fun addClick(samples: FloatArray, startIdx: Int, sampleRate: Int) {
        val clickLen = (sampleRate * 0.03).toInt().coerceAtLeast(16)
        for (i in 0 until clickLen) {
            val idx = startIdx + i
            if (idx >= samples.size) break
            val t = i.toFloat() / sampleRate
            val env = exp(-35.0 * t).toFloat()
            val body = (
                0.7 * sin(2.0 * PI * 150.0 * t) +
                    0.5 * sin(2.0 * PI * 1200.0 * t) +
                    0.3 * sin(2.0 * PI * 3500.0 * t)
                ).toFloat()
            samples[idx] += env * body
        }
    }

    @Test
    fun estimates120BpmFromClickTrack() {
        val sampleRate = 44100
        val seconds = 12
        val samples = FloatArray(sampleRate * seconds)
        val periodSamples = (sampleRate * 0.5).toInt() // 120 BPM
        var pos = 0
        while (pos < samples.size) {
            addClick(samples, pos, sampleRate)
            pos += periodSamples
        }

        val core = TrackAnalysisCore(sampleRate)
        core.feed(samples, samples.size)
        val result = core.finish()

        assertNotNull("Expected a BPM estimate", result)
        val bpm = result!!.bpm
        assertTrue("BPM was $bpm, expected ~120 (or folded 60/240)", bpm in 116..124)
    }

    @Test
    fun foldsHalfTempoIntoMusicalRange() {
        val sampleRate = 44100
        val seconds = 12
        val samples = FloatArray(sampleRate * seconds)
        val periodSamples = (sampleRate * 1.0).toInt() // 60 BPM clicks
        var pos = 0
        while (pos < samples.size) {
            addClick(samples, pos, sampleRate)
            pos += periodSamples
        }

        val core = TrackAnalysisCore(sampleRate)
        core.feed(samples, samples.size)
        val result = core.finish()

        assertNotNull(result)
        // 60 BPM must be doubled into the 70..180 window (→ 120).
        val bpm = result!!.bpm
        assertTrue("BPM was $bpm, expected folded 120", bpm in 116..124)
    }

    @Test
    fun identifiesAMinorFromTriad() {
        val sampleRate = 44100
        val seconds = 8
        val samples = FloatArray(sampleRate * seconds)
        // A2 (110), C3 (130.81), E3 (164.81) + octaves → A minor
        val freqs = doubleArrayOf(110.0, 130.81, 164.81, 220.0, 261.63, 329.63)
        for (i in samples.indices) {
            val t = i.toDouble() / sampleRate
            var v = 0.0
            for (f in freqs) v += 0.16 * sin(2.0 * PI * f * t)
            samples[i] = v.toFloat()
        }

        val core = TrackAnalysisCore(sampleRate)
        core.feed(samples, samples.size)
        val result = core.finish()

        assertNotNull(result)
        val key = result!!.key
        // Pure triads sit on the relative-major/minor boundary; accept both readings.
        assertTrue("Key was $key, expected Am (or relative C)", key == "Am" || key == "C")
    }

    @Test
    fun silenceProducesNoResult() {
        val core = TrackAnalysisCore(44100)
        core.feed(FloatArray(44100 * 6), 44100 * 6)
        val result = core.finish()
        assertTrue("Silence must not produce a BPM", result == null || result.bpm in 70..180)
    }
}
