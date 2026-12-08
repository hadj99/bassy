package com.example.playback

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import kotlin.math.sqrt

/**
 * Listens on the microphone while auto-duck is enabled and reports a smoothed
 * 0..1 voice level. Runs on a dedicated low-priority thread; the level is read
 * by the DSP engine (via a @Volatile field) to dip the music when you sing.
 *
 * Capture stops itself on any error (missing permission, device in use, etc.).
 */
class VoiceDuckMonitor(
    private val onLevel: (Float) -> Unit,
    private val onPcm: ((ShortArray, Int) -> Unit)? = null
) {

    private var worker: Thread? = null

    @Volatile
    private var running = false

    val isRunning: Boolean get() = running

    fun start() {
        if (running) return
        running = true
        worker = Thread({
            try {
                recordLoop()
            } catch (t: Throwable) {
                Log.w(TAG, "voice duck monitor stopped: ${t.message}")
            } finally {
                running = false
                onLevel(0f)
            }
        }, "VoiceDuckMonitor").apply {
            priority = Thread.MIN_PRIORITY
            start()
        }
    }

    fun stop() {
        running = false
        worker?.join(500L)
        worker = null
        onLevel(0f)
    }

    private fun recordLoop() {
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return
        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        } catch (e: SecurityException) {
            Log.w(TAG, "RECORD_AUDIO not granted")
            return
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return
        }
        try {
            record.startRecording()
            val buf = ShortArray(800) // 50 ms blocks — ducks under the first syllable
            var smoothed = 0f
            while (running) {
                val read = record.read(buf, 0, buf.size)
                if (read <= 0) break
                onPcm?.invoke(buf, read)
                var sumSq = 0.0
                for (i in 0 until read) {
                    val v = buf[i] / 32768.0
                    sumSq += v * v
                }
                val rms = sqrt(sumSq / read).toFloat()
                // Speech RMS is typically 0.02..0.25; map to 0..1 with headroom.
                val level = (rms * 6.5f).coerceIn(0f, 1f)
                // Near-instant attack so speech and loud noises dip the music
                // immediately; medium release so the bed comes back quickly.
                smoothed = if (level > smoothed) {
                    smoothed + (level - smoothed) * 0.85f
                } else {
                    smoothed + (level - smoothed) * 0.28f
                }
                onLevel(smoothed)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "capture denied mid-run")
        } finally {
            runCatching { record.stop() }
            record.release()
        }
    }

    companion object {
        private const val TAG = "VoiceDuckMonitor"
    }
}
