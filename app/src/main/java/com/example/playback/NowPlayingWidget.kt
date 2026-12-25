package com.example.playback

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Size
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import com.example.MainActivity
import com.example.R
import com.example.ui.theme.AccentColor

internal fun widgetAccent(context: Context): AccentColor {
    val saved = context.getSharedPreferences("lumen_appearance", Context.MODE_PRIVATE).getString("accent", null)
    return AccentColor.entries.firstOrNull { it.name == saved } ?: AccentColor.TEAL
}

/** Music only: videos never replace what is shown here. */
class NowPlayingWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw(context)

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != PREVIOUS && action != TOGGLE && action != NEXT) return super.onReceive(context, intent)
        val player = controllable()
        if (player != null) {
            when (action) {
                PREVIOUS -> player.seekToPrevious()
                NEXT -> player.seekToNextMediaItem()
                else -> if (player.isPlaying) player.pause() else {
                    if (player.playbackState == Player.STATE_IDLE) player.prepare()
                    if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
                    player.play()
                }
            }
        }
        draw(context)
    }

    companion object {
        private const val PREVIOUS = "com.example.widget.PREVIOUS"
        private const val TOGGLE = "com.example.widget.TOGGLE"
        private const val NEXT = "com.example.widget.NEXT"

        /** Set by the playback service while it is alive. */
        var player: Player? = null

        private fun isMusic(player: Player) = player.currentMediaItem != null &&
            player.currentMediaItem?.mediaMetadata?.mediaType != MediaMetadata.MEDIA_TYPE_VIDEO

        private fun controllable() = player?.takeIf { isMusic(it) }

        private fun prefs(context: Context) = context.getSharedPreferences("lumen_widget", Context.MODE_PRIVATE)

        fun update(context: Context) {
            val current = controllable()
            val item = current?.currentMediaItem
            if (item != null) {
                prefs(context).edit()
                    .putString("song", item.mediaMetadata.title?.toString())
                    .putString("artist", item.mediaMetadata.artist?.toString())
                    .putString("song_uri", item.localConfiguration?.uri?.toString())
                    .putString("art_uri", item.mediaMetadata.artworkUri?.toString())
                    .apply()
            }
            draw(context)
        }

        private fun art(context: Context): Bitmap? {
            val saved = prefs(context)
            val song = saved.getString("song_uri", null)?.let(Uri::parse)
            val cover = saved.getString("art_uri", null)?.let(Uri::parse)
            if (Build.VERSION.SDK_INT >= 29 && song != null) {
                runCatching { context.contentResolver.loadThumbnail(song, Size(256, 256), null) }
                    .getOrNull()?.let { return it }
            }
            return cover?.let { uri ->
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 2 })
                    }
                }.getOrNull()
            }
        }

        fun draw(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, NowPlayingWidget::class.java))
            if (ids.isEmpty()) return
            val current = controllable()
            val saved = prefs(context)
            val cover = art(context)
            val open = PendingIntent.getActivity(
                context, 2,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            // With nothing loaded, the buttons open the app instead.
            fun press(action: String, code: Int) = if (current == null) open else PendingIntent.getBroadcast(
                context, code, Intent(context, NowPlayingWidget::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val views = RemoteViews(context.packageName, R.layout.widget_now_playing)
            views.setTextViewText(R.id.np_title, saved.getString("song", null) ?: "Nothing playing")
            views.setTextViewText(R.id.np_artist, saved.getString("artist", null) ?: "Lumen")
            if (cover != null) views.setImageViewBitmap(R.id.np_art, cover)
            else views.setImageViewResource(R.id.np_art, widgetAccent(context).emblem)
            views.setImageViewResource(
                R.id.np_toggle,
                if (current?.isPlaying == true) R.drawable.widget_pause else R.drawable.widget_play,
            )
            views.setInt(R.id.np_toggle, "setColorFilter", widgetAccent(context).color.toArgb())
            views.setOnClickPendingIntent(R.id.np_root, open)
            views.setOnClickPendingIntent(R.id.np_previous, press(PREVIOUS, 10))
            views.setOnClickPendingIntent(R.id.np_toggle, press(TOGGLE, 11))
            views.setOnClickPendingIntent(R.id.np_next, press(NEXT, 12))
            ids.forEach { manager.updateAppWidget(it, views) }
        }
    }
}
