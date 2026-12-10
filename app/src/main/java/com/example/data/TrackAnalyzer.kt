package com.example.data

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.example.dsp.TrackAnalysis
import com.example.dsp.TrackAnalysisCore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Decodes up to ~90 seconds of a track straight from its content URI using the platform
 * MediaCodec decoder (no extra dependencies) and feeds the PCM into [TrackAnalysisCore]
 * for an accurate BPM + musical key identifier.
 */
class TrackAnalyzer(private val context: Context) {

    companion object {
        private const val MAX_ANALYZE_US = 90_000_000L
        private const val DECODE_TIMEOUT_MS = 25_000L
    }

    suspend fun analyze(uri: Uri): TrackAnalysis? = withContext(Dispatchers.IO) {
        withTimeoutOrNull(DECODE_TIMEOUT_MS) {
            runCatching { decodeAndAnalyze(uri) }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()
        }
    }

    private fun decodeAndAnalyze(uri: Uri): TrackAnalysis? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(context, uri, null)

            var trackIndex = -1
            var mime: String? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val type = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (type.startsWith("audio/")) {
                    trackIndex = i
                    mime = type
                    break
                }
            }
            if (trackIndex < 0 || mime == null) return null

            extractor.selectTrack(trackIndex)
            val decoder = MediaCodec.createDecoderByType(mime)
            codec = decoder
            decoder.configure(extractor.getTrackFormat(trackIndex), null, null, 0)
            decoder.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var outputSampleRate = 0
            var outputChannels = 0
            var outputEncoding = AudioFormat.ENCODING_PCM_16BIT
            var analyzer: TrackAnalysisCore? = null
            var idleSpins = 0

            while (!outputDone) {
                if (!inputDone) {
                    val inIndex = decoder.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val inputBuffer = decoder.getInputBuffer(inIndex)
                        val sampleSize = if (inputBuffer != null) {
                            extractor.readSampleData(inputBuffer, 0)
                        } else {
                            -1
                        }
                        val sampleTime = extractor.sampleTime
                        if (sampleSize < 0 || sampleTime > MAX_ANALYZE_US || inputBuffer == null) {
                            decoder.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inIndex, 0, sampleSize, sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIndex = decoder.dequeueOutputBuffer(bufferInfo, 10_000)
                when {
                    outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        idleSpins++
                        // Input fully consumed and the decoder went quiet: stop instead of spinning.
                        if (inputDone && idleSpins > 150) break
                    }

                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFormat = decoder.outputFormat
                        outputSampleRate = outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        outputChannels = outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        outputEncoding = if (outFormat.containsKey("pcm-encoding")) {
                            outFormat.getInteger("pcm-encoding")
                        } else {
                            AudioFormat.ENCODING_PCM_16BIT
                        }
                        analyzer = TrackAnalysisCore(sampleRate = outputSampleRate)
                        idleSpins = 0
                    }

                    outIndex >= 0 -> {
                        idleSpins = 0
                        val outputBuffer = decoder.getOutputBuffer(outIndex)
                        if (outputBuffer != null && bufferInfo.size > 0 &&
                            analyzer != null && outputSampleRate > 0 && outputChannels > 0
                        ) {
                            feedOutput(
                                outputBuffer,
                                bufferInfo.offset,
                                bufferInfo.size,
                                outputChannels,
                                outputEncoding,
                                analyzer
                            )
                        }
                        decoder.releaseOutputBuffer(outIndex, false)
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            analyzer?.finish()
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /** Converts a decoded PCM buffer to mono floats and feeds the analyzer. */
    private fun feedOutput(
        buffer: ByteBuffer,
        offset: Int,
        size: Int,
        channels: Int,
        encoding: Int,
        analyzer: TrackAnalysisCore
    ) {
        buffer.order(ByteOrder.LITTLE_ENDIAN)
        val ch = channels.coerceAtLeast(1)
        if (encoding == AudioFormat.ENCODING_PCM_FLOAT) {
            buffer.position(offset)
            val floats = size / (4 * ch)
            if (floats <= 0) return
            val mono = FloatArray(floats)
            for (i in 0 until floats) {
                var sum = 0f
                for (c in 0 until ch) sum += buffer.float
                mono[i] = sum / ch
            }
            analyzer.feed(mono, floats)
        } else {
            buffer.position(offset)
            val shorts = size / (2 * ch)
            if (shorts <= 0) return
            val mono = FloatArray(shorts)
            val inv = 1f / 32768f
            for (i in 0 until shorts) {
                var sum = 0f
                for (c in 0 until ch) sum += buffer.short * inv
                mono[i] = sum / ch
            }
            analyzer.feed(mono, shorts)
        }
    }
}
