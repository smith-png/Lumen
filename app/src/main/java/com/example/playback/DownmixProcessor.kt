package com.example.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

/** Mixes 5.1 and 7.1 to stereo ourselves, so dialogue (the centre channel) is never lost. */
@OptIn(UnstableApi::class)
class DownmixProcessor : BaseAudioProcessor() {
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.channelCount in listOf(6, 8)) {
            AudioProcessor.AudioFormat(inputAudioFormat.sampleRate, 2, C.ENCODING_PCM_16BIT)
        } else AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val channels = inputAudioFormat.channelCount
        val frames = inputBuffer.remaining() / (channels * 2)
        if (frames == 0) return
        val output = replaceOutputBuffer(frames * 4)
        val s = FloatArray(channels)
        repeat(frames) {
            for (c in 0 until channels) s[c] = inputBuffer.short.toFloat()
            // Order: left, right, centre, bass, then surround pairs. Bass is left out.
            var left = s[0] + 0.85f * s[2] + 0.5f * s[4]
            var right = s[1] + 0.85f * s[2] + 0.5f * s[5]
            if (channels == 8) { left += 0.5f * s[6]; right += 0.5f * s[7] }
            output.putShort((left * 0.6f).coerceIn(-32768f, 32767f).toInt().toShort())
            output.putShort((right * 0.6f).coerceIn(-32768f, 32767f).toInt().toShort())
        }
        output.flip()
    }
}
