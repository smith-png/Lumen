package com.example.playback

import android.content.Context
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.text.TextOutput

/** The default renderers, with the manual delays from [SyncDelays] applied. */
@OptIn(UnstableApi::class)
class SyncRenderersFactory(context: Context) : DefaultRenderersFactory(context) {

    // Subtitles: the text renderer is told the time is earlier or later than it is.
    override fun buildTextRenderers(
        context: Context,
        output: TextOutput,
        outputLooper: Looper,
        extensionRendererMode: Int,
        out: ArrayList<Renderer>,
    ) {
        val built = ArrayList<Renderer>()
        super.buildTextRenderers(context, output, outputLooper, extensionRendererMode, built)
        built.forEach { renderer ->
            out.add(
                object : ForwardingRenderer(renderer) {
                    override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
                        super.render(positionUs - SyncDelays.subtitleUs, elapsedRealtimeUs)
                    }
                },
            )
        }
    }

    // Audio: audio is the playback clock, so shifting the reported time moves the
    // picture against the sound.
    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioOutputPlaybackParams: Boolean,
    ): AudioSink? {
        val sink = super.buildAudioSink(context, enableFloatOutput, enableAudioOutputPlaybackParams)
            ?: return null
        return object : ForwardingAudioSink(sink) {
            override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
                val position = super.getCurrentPositionUs(sourceEnded)
                return if (position == AudioSink.CURRENT_POSITION_NOT_SET) {
                    position
                } else {
                    position + SyncDelays.audioUs
                }
            }
        }
    }
}
