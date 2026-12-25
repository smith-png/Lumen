package com.example.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/** A peaking filter per band, applied to the samples so it works on every device. */
@OptIn(UnstableApi::class)
class EqualizerProcessor : BaseAudioProcessor() {
    private var gains: FloatArray? = null
    private var filters = FloatArray(0) // b0, b1, b2, a1, a2 for each band
    private var state = FloatArray(0) // two values for each band and channel
    private var preamp = 1f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        gains = null // the sample rate may have changed
        return if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) inputAudioFormat
        else AudioProcessor.AudioFormat.NOT_SET
    }

    private fun design(next: FloatArray) {
        val rate = inputAudioFormat.sampleRate
        filters = FloatArray(next.size * 5)
        state = FloatArray(next.size * inputAudioFormat.channelCount * 2)
        next.forEachIndexed { band, db ->
            val hz = AudioEffects.bandHz[band]
            // A band too close to the sample rate's limit is left flat.
            val gain = if (hz < rate * 0.45f) db else 0f
            val a = 10f.pow(gain / 40f)
            val w = (2 * PI * hz / rate).toFloat()
            val alpha = sin(w) / 2f // Q of 1
            val a0 = 1 + alpha / a
            filters[band * 5] = (1 + alpha * a) / a0
            filters[band * 5 + 1] = -2 * cos(w) / a0
            filters[band * 5 + 2] = (1 - alpha * a) / a0
            filters[band * 5 + 3] = -2 * cos(w) / a0
            filters[band * 5 + 4] = (1 - alpha / a) / a0
        }
        // Turn everything down by half of the largest boost, to limit clipping.
        preamp = 10f.pow(-max(0f, next.maxOrNull() ?: 0f) / 40f)
        gains = next
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val output = replaceOutputBuffer(size)
        val next = AudioEffects.activeGains
        if (next == null) {
            gains = null
            output.put(inputBuffer).flip()
            return
        }
        if (next !== gains) design(next)
        val channels = inputAudioFormat.channelCount
        while (inputBuffer.remaining() >= channels * 2) {
            for (c in 0 until channels) {
                var x = inputBuffer.short * preamp
                for (band in next.indices) {
                    val f = band * 5
                    val s = (band * channels + c) * 2
                    val y = filters[f] * x + state[s]
                    state[s] = filters[f + 1] * x - filters[f + 3] * y + state[s + 1]
                    state[s + 1] = filters[f + 2] * x - filters[f + 4] * y
                    x = y
                }
                output.putShort(x.coerceIn(-32768f, 32767f).toInt().toShort())
            }
        }
        output.flip()
    }

    override fun onReset() {
        gains = null
    }
}
