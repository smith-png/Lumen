package com.example.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.min

/**
 * Applies the manual audio delay to the sound itself and leaves the playback clock alone.
 * A later delay adds silence; an earlier delay drops audio. The delay can change while
 * playing: only the difference from what is already applied is added or dropped.
 */
@OptIn(UnstableApi::class)
class AudioDelayProcessor(
    private val delayUs: () -> Long = { SyncDelays.audioUs },
) : BaseAudioProcessor() {

    /** Frames of silence added (positive) or audio dropped (negative) in this stream. */
    private var appliedFrames = 0L
    private var drained = false

    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat,
    ): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val frameSize = inputAudioFormat.bytesPerFrame
        val sampleRate = inputAudioFormat.sampleRate
        val missing = delayUs() * sampleRate / 1_000_000L - appliedFrames

        if (missing > 0L) {
            // Add silence in short blocks, and keep the input for the next call.
            val frames = min(missing, sampleRate / 10L).toInt()
            val output = replaceOutputBuffer(frames * frameSize)
            repeat(frames * frameSize) { output.put(0.toByte()) }
            output.flip()
            appliedFrames += frames
            return
        }

        if (missing < 0L) {
            val frames = min(-missing, (inputBuffer.remaining() / frameSize).toLong()).toInt()
            inputBuffer.position(inputBuffer.position() + frames * frameSize)
            appliedFrames -= frames
        }

        if (inputBuffer.hasRemaining()) {
            replaceOutputBuffer(inputBuffer.remaining()).put(inputBuffer).flip()
        }
    }

    override fun onQueueEndOfStream() {
        drained = true
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        // A flush straight after a drain (for example a speed change) continues the same
        // stream, so the delay is already in place. Any other flush starts again. After a
        // seek the player always makes one of these before new audio arrives.
        if (!drained) appliedFrames = 0L
        drained = false
    }

    override fun onReset() {
        appliedFrames = 0L
        drained = false
    }
}
