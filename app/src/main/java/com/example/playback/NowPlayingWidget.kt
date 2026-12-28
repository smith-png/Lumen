package com.example.playback

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Size
import android.view.View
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

    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle,
    ) = draw(context)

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

        /** "Quavo_Future_-_BA_(mp3.pm)" becomes "Quavo Future - BA". */
        private fun cleanTitle(raw: String?): String? = raw
            ?.replace(Regex("\\.(mp3|m4a|flac|wav|ogg|aac|opus)$", RegexOption.IGNORE_CASE), "")
            ?.replace(Regex("[\\[(][^\\])]*\\.(com|net|org|pm|in|cc|me)[^\\])]*[\\])]", RegexOption.IGNORE_CASE), "")
            ?.replace('_', ' ')
            ?.replace(Regex("\\s+"), " ")
            ?.trim(' ', '-')
            ?.takeIf { it.isNotEmpty() }

        /** A timer scene still for songs without a cover; the same song always gets the same one. */
        private fun placeholder(context: Context, song: String?): Bitmap {
            val scenes = intArrayOf(
                R.drawable.widget_scene_dawn, R.drawable.widget_scene_dusk, R.drawable.widget_scene_mountain,
                R.drawable.widget_scene_night, R.drawable.widget_scene_city, R.drawable.widget_scene_ocean,
            )
            return BitmapFactory.decodeResource(context.resources, scenes[Math.floorMod(song.hashCode(), scenes.size)])
        }

        /** Centre square; the card itself rounds the outer corners. */
        private fun squared(source: Bitmap): Bitmap {
            val side = minOf(source.width, source.height)
            val out = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
            val left = (source.width - side) / 2
            val top = (source.height - side) / 2
            Canvas(out).drawBitmap(
                source, Rect(left, top, left + side, top + side), Rect(0, 0, 256, 256),
                Paint(Paint.FILTER_BITMAP_FLAG),
            )
            return out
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
            val title = cleanTitle(saved.getString("song", null)) ?: "Nothing playing"
            val artist = saved.getString("artist", null)
                ?.takeUnless { it.isBlank() || it.contains("unknown", ignoreCase = true) } ?: "Lumen"
            val accent = widgetAccent(context)
            val square = cover?.let(::squared) ?: placeholder(context, saved.getString("song_uri", null))
            val idle = current == null && saved.getString("song", null) == null
            fun face(w: Float, h: Float): RemoteViews {
                val compact = w < 220f || h < 90f
                val layout = when {
                    idle -> R.layout.widget_now_playing_idle
                    compact -> R.layout.widget_now_playing_compact
                    else -> R.layout.widget_now_playing
                }
                val views = RemoteViews(context.packageName, layout)
                views.setInt(R.id.np_bg, "setColorFilter", accent.containerDark.toArgb())
                views.setImageViewBitmap(
                    R.id.np_toggle, roundButton(accent.color.toArgb(), current?.isPlaying == true),
                )
                views.setOnClickPendingIntent(R.id.np_root, open)
                if (idle) return views
                if (!compact) {
                    views.setTextViewText(R.id.np_title, title)
                    views.setTextViewText(R.id.np_artist, artist)
                    views.setImageViewBitmap(R.id.np_art, square)
                    // A tall, narrow widget has no room for both the cover and the buttons.
                    views.setViewVisibility(R.id.np_art, if (w >= h * 1.7f) View.VISIBLE else View.GONE)
                }
                views.setOnClickPendingIntent(R.id.np_previous, press(PREVIOUS, 10))
                views.setOnClickPendingIntent(R.id.np_toggle, press(TOGGLE, 11))
                views.setOnClickPendingIntent(R.id.np_next, press(NEXT, 12))
                return views
            }
            ids.forEach { manager.updateAppWidget(it, responsive(manager, it, ::face)) }
        }
    }
}
