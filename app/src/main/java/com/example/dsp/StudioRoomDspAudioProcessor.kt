package com.example.dsp

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

/**
 * Media3 AudioProcessor bridging ExoPlayer decoded PCM buffers into StudioRoomDspEngine.
 * Supports both 16-bit PCM and 32-bit Float PCM, mono or stereo input, outputting stereo.
 */
@OptIn(UnstableApi::class)
class StudioRoomDspAudioProcessor(
    private val engine: StudioRoomDspEngine
) : BaseAudioProcessor() {

    private var scratchL = FloatArray(4096)
    private var scratchR = FloatArray(4096)

    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat
    ): AudioProcessor.AudioFormat {
        val validEncoding = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val validChannels = inputAudioFormat.channelCount == 1 || inputAudioFormat.channelCount == 2
        if (!validEncoding || !validChannels) {
            return AudioProcessor.AudioFormat.NOT_SET
        }

        val encLabel = if (inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) {
            "32-bit Float"
        } else {
            "16-bit PCM"
        }
        engine.configure(inputAudioFormat.sampleRate, encLabel)

        return AudioProcessor.AudioFormat(
            inputAudioFormat.sampleRate,
            2,
            inputAudioFormat.encoding
        )
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val inChannels = inputAudioFormat.channelCount
        val bytesPerFrame = inputAudioFormat.bytesPerFrame
        val frameCount = remaining / bytesPerFrame
        if (frameCount <= 0) return

        if (scratchL.size < frameCount) {
            scratchL = FloatArray(frameCount)
            scratchR = FloatArray(frameCount)
        }

        if (inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) {
            for (i in 0 until frameCount) {
                val l = inputBuffer.float
                val r = if (inChannels == 2) inputBuffer.float else l
                scratchL[i] = l
                scratchR[i] = r
            }
        } else {
            val invScale = 1f / 32768f
            for (i in 0 until frameCount) {
                val l = inputBuffer.short * invScale
                val r = if (inChannels == 2) inputBuffer.short * invScale else l
                scratchL[i] = l
                scratchR[i] = r
            }
        }

        engine.processBlock(scratchL, scratchR, frameCount)

        val outBytes = frameCount * outputAudioFormat.bytesPerFrame
        val outBuffer = replaceOutputBuffer(outBytes)

        if (outputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) {
            for (i in 0 until frameCount) {
                outBuffer.putFloat(scratchL[i])
                outBuffer.putFloat(scratchR[i])
            }
        } else {
            for (i in 0 until frameCount) {
                val sL = (scratchL[i] * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                val sR = (scratchR[i] * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                outBuffer.putShort(sL)
                outBuffer.putShort(sR)
            }
        }
        outBuffer.flip()
    }

    override fun onFlush() {
        engine.flush()
    }

    override fun onReset() {
        engine.flush()
    }
}
