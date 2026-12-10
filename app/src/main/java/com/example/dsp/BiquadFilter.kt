package com.example.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Lightweight Direct-Form II Transposed biquad filter with zero runtime allocations
 * and denormal suppression for weak/low-power mobile CPUs.
 */
class BiquadFilter {
    private var b0 = 1f
    private var b1 = 0f
    private var b2 = 0f
    private var a1 = 0f
    private var a2 = 0f

    private var z1 = 0f
    private var z2 = 0f

    fun reset() {
        z1 = 0f
        z2 = 0f
    }

    fun process(input: Float): Float {
        val out = b0 * input + z1
        var nextZ1 = b1 * input - a1 * out + z2
        var nextZ2 = b2 * input - a2 * out
        if (abs(nextZ1) < 1e-18f) nextZ1 = 0f
        if (abs(nextZ2) < 1e-18f) nextZ2 = 0f
        z1 = nextZ1
        z2 = nextZ2
        return out
    }

    fun setHighPass(sampleRate: Float, freqHz: Float, q: Float = 0.7071f) {
        val clampedFreq = freqHz.coerceIn(10f, sampleRate * 0.45f)
        val w0 = 2.0 * PI * clampedFreq / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)
        val a0 = 1.0 + alpha
        b0 = ((1.0 + cosW0) * 0.5 / a0).toFloat()
        b1 = (-(1.0 + cosW0) / a0).toFloat()
        b2 = ((1.0 + cosW0) * 0.5 / a0).toFloat()
        a1 = (-2.0 * cosW0 / a0).toFloat()
        a2 = ((1.0 - alpha) / a0).toFloat()
    }

    fun setLowPass(sampleRate: Float, freqHz: Float, q: Float = 0.7071f) {
        val clampedFreq = freqHz.coerceIn(20f, sampleRate * 0.45f)
        val w0 = 2.0 * PI * clampedFreq / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)
        val a0 = 1.0 + alpha
        b0 = ((1.0 - cosW0) * 0.5 / a0).toFloat()
        b1 = ((1.0 - cosW0) / a0).toFloat()
        b2 = ((1.0 - cosW0) * 0.5 / a0).toFloat()
        a1 = (-2.0 * cosW0 / a0).toFloat()
        a2 = ((1.0 - alpha) / a0).toFloat()
    }

    /** First-order all-pass used by the phaser FX: unity magnitude, -90 deg phase at [freqHz]. */
    fun setFirstOrderAllPass(sampleRate: Float, freqHz: Float) {
        val clampedFreq = freqHz.coerceIn(20f, sampleRate * 0.45f)
        val t = tan(PI * clampedFreq / sampleRate)
        val a = ((1.0 - t) / (1.0 + t)).toFloat()
        b0 = a
        b1 = 1f
        b2 = 0f
        a1 = a
        a2 = 0f
    }

    fun setPeakingEq(sampleRate: Float, freqHz: Float, gainDb: Float, q: Float) {
        val clampedFreq = freqHz.coerceIn(20f, sampleRate * 0.45f)
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * clampedFreq / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)
        val a0 = 1.0 + alpha / a
        b0 = ((1.0 + alpha * a) / a0).toFloat()
        b1 = (-2.0 * cosW0 / a0).toFloat()
        b2 = ((1.0 - alpha * a) / a0).toFloat()
        a1 = (-2.0 * cosW0 / a0).toFloat()
        a2 = ((1.0 - alpha / a) / a0).toFloat()
    }

    fun setLowShelf(sampleRate: Float, freqHz: Float, gainDb: Float, slope: Float = 0.85f) {
        val clampedFreq = freqHz.coerceIn(20f, sampleRate * 0.45f)
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * clampedFreq / sampleRate
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / 2.0 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
        val a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
        b0 = (a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha) / a0).toFloat()
        b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0) / a0).toFloat()
        b2 = (a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0).toFloat()
        a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cosW0) / a0).toFloat()
        a2 = (((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0).toFloat()
    }

    fun setHighShelf(sampleRate: Float, freqHz: Float, gainDb: Float, slope: Float = 0.85f) {
        val clampedFreq = freqHz.coerceIn(20f, sampleRate * 0.45f)
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * clampedFreq / sampleRate
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / 2.0 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
        val a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
        b0 = (a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha) / a0).toFloat()
        b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0) / a0).toFloat()
        b2 = (a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0).toFloat()
        a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cosW0) / a0).toFloat()
        a2 = (((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0).toFloat()
    }
}
