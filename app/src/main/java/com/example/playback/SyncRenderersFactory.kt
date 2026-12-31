package com.example.playback

import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import com.example.data.PlayerPrefs
import android.content.Context
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.text.TextOutput

/** The default renderers, with the manual delays from [SyncDelays] applied. */
@OptIn(UnstableApi::class)
class SyncRenderersFactory(context: Context) : DefaultRenderersFactory(context) {

    init {
        PlayerPrefs.load(context)
        // FFmpeg covers AC3, E-AC3 and DTS; "Software" tries it before the device's decoders.
        setExtensionRendererMode(
            if (PlayerPrefs.decoder == "Software") EXTENSION_RENDERER_MODE_PREFER
            else EXTENSION_RENDERER_MODE_ON,
        )
        setEnableDecoderFallback(true)
        setMediaCodecSelector { mimeType, secure, tunneling ->
            val codecs = MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, secure, tunneling)
            // Sorting keeps the other kind as a fallback.
            when (PlayerPrefs.decoder) {
                "Hardware" -> codecs.sortedBy { it.softwareOnly }
                "Software" -> codecs.sortedByDescending { it.softwareOnly }
                else -> codecs
            }
        }
    }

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

    // Audio: the delay is applied to the samples, not to the clock. Shifting the clock made
    // the picture freeze after every seek. Passthrough (encoded) output is not delayed.
    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioOutputPlaybackParams: Boolean,
    ): AudioSink =
        DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
            .setAudioProcessors(arrayOf<AudioProcessor>(DownmixProcessor(), AudioDelayProcessor(), EqualizerProcessor(), VoiceBoostProcessor()))
            .build()
}
