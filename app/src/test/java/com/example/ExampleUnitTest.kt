package com.example

import com.example.dsp.DspParams
import com.example.dsp.DspTelemetryCollector
import com.example.dsp.StudioPreset
import com.example.dsp.StudioRoomDspEngine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun dspEngine_eqReverbAndLimiterProduceCleanBoundedOutput() {
        val collector = DspTelemetryCollector().apply { isActive = true }
        val engine = StudioRoomDspEngine(collector)
        engine.configure(48000, "16-bit PCM")
        engine.updateParams(
            DspParams.forPreset(StudioPreset.CONTROL_ROOM_BIG).copy(
                subBassDb = 6f,
                presenceDb = 6f,
                reverbAmount = 0.75f,
                reverbDecay = 0.85f,
                eqBandsDb = listOf(6f, -3f, 2f, 4f, 6f)
            )
        )

        val frames = 2048
        val left = FloatArray(frames) { i ->
            (0.95 * sin(2.0 * PI * 60.0 * i / 48000.0)).toFloat()
        }
        val right = FloatArray(frames) { i ->
            (0.85 * sin(2.0 * PI * 440.0 * i / 48000.0)).toFloat()
        }

        engine.processBlock(left, right, frames)

        var maxOut = 0f
        for (i in 0 until frames) {
            assertFalse("Left sample NaN at $i", left[i].isNaN())
            assertFalse("Right sample NaN at $i", right[i].isNaN())
            maxOut = maxOf(maxOut, abs(left[i]), abs(right[i]))
        }
        assertTrue("Limiter must keep output <= 1.0 (was $maxOut)", maxOut <= 1.0f)

        val telemetry = collector.computeTelemetry()
        assertEquals(24, telemetry.processedSpectrum.size)
        assertEquals(64, telemetry.vectorPointsX.size)
        assertFalse(telemetry.phaseCorrelation.isNaN())
    }

    @Test
    fun dspEngine_bypassPreservesSignalWithoutClipping() {
        val collector = DspTelemetryCollector()
        val engine = StudioRoomDspEngine(collector)
        engine.configure(48000, "16-bit PCM")
        engine.updateParams(DspParams(isBypassed = true))

        val frames = 1024
        val left = FloatArray(frames) { i ->
            (0.5 * sin(2.0 * PI * 1000.0 * i / 48000.0)).toFloat()
        }
        val right = left.copyOf()
        val original = left.copyOf()

        engine.processBlock(left, right, frames)

        val tailMax = left.drop(400).maxOf { abs(it) }
        val origMax = original.maxOf { abs(it) }
        assertTrue("Bypass steady-state level should match raw input", abs(tailMax - origMax) < 0.05f)
    }

    @Test
    fun dspParams_pitchAndSpeedLinkMathIsExact() {
        val ratioPlusOctave = DspParams.semitonesToPitchRatio(12f)
        assertEquals(2.0f, ratioPlusOctave, 0.001f)

        val ratioMinusOctave = DspParams.semitonesToPitchRatio(-12f)
        assertEquals(0.5f, ratioMinusOctave, 0.001f)

        val semitonesForDoubleSpeed = DspParams.speedToSemitones(2.0f)
        assertEquals(12.0f, semitonesForDoubleSpeed, 0.01f)

        val linked = DspParams(
            playbackSpeed = 1.25f,
            pitchSemitones = 0f,
            linkPitchAndSpeed = true
        )
        assertEquals(1.25f, linked.pitchRatio, 0.001f)
    }
}
