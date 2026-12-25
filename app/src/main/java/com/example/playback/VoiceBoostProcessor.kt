package com.example.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.example.data.PlayerPrefs
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow

/** Lifts quiet sound and holds back loud sound, so speech is easier to follow. */
@OptIn(UnstableApi::class)
class VoiceBoostProcessor : BaseAudioProcessor() {
    private var envelope = 0f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) inputAudioFormat
        else AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val output = replaceOutputBuffer(size)
        if (!PlayerPrefs.voiceBoost) {
            output.put(inputBuffer).flip()
            return
        }
        val channels = inputAudioFormat.channelCount
        val samples = FloatArray(channels)
        while (inputBuffer.remaining() >= channels * 2) {
            var peak = 0f
            for (c in 0 until channels) {
                samples[c] = inputBuffer.short / 32768f
                peak = max(peak, abs(samples[c]))
            }
            // Rise quickly on loud sound, fall slowly afterwards.
            envelope += (peak - envelope) * if (peak > envelope) 0.01f else 0.0002f
            var gain = if (envelope <= 0.2f) 2.5f else 2.5f * (0.2f / envelope).pow(0.7f)
            if (envelope < 0.005f) gain = 1f
            for (c in 0 until channels) {
                var v = samples[c] * gain
                val a = abs(v)
                if (a > 0.8f) v = (0.8f + 0.2f * ((a - 0.8f) / (a - 0.6f))) * if (v < 0f) -1f else 1f
                output.putShort((v * 32767f).toInt().toShort())
            }
        }
        output.flip()
    }

    override fun onReset() {
        envelope = 0f
    }
}
