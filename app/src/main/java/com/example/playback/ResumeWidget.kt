package com.example.playback

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.example.MainActivity
import com.example.R
import com.example.data.PlaybackPositionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Continue watching: thumbnail, progress and time left for the last video. */
class ResumeWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                draw(context.applicationContext, manager, ids)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private fun prefs(context: Context) = context.getSharedPreferences("lumen_widget", Context.MODE_PRIVATE)

        fun remember(context: Context, item: MediaItem?) {
            if (item?.mediaMetadata?.mediaType != MediaMetadata.MEDIA_TYPE_VIDEO) return
            val id = item.mediaId.toLongOrNull()?.takeIf { it > 0L } ?: return
            val uri = item.localConfiguration?.uri ?: return
            prefs(context).edit().putLong("id", id).putString("uri", uri.toString())
                .putString("title", item.mediaMetadata.title?.toString()).apply()
            refresh(context)
        }

        /** The short wait lets a position that is still being saved land first. */
        fun refresh(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(app, ResumeWidget::class.java))
            if (ids.isEmpty()) return
            CoroutineScope(Dispatchers.IO).launch {
                delay(800L)
                draw(app, manager, ids)
            }
        }

        private suspend fun draw(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val saved = prefs(context)
            val uri = saved.getString("uri", null)?.let(Uri::parse)
            val id = saved.getLong("id", 0L)
            val position = if (uri == null) 0L else PlaybackPositionStore(context).getSavedPosition(id)
            val duration = uri?.let { durationOf(context, it) } ?: 0L
            val thumb = uri?.let { thumbnail(context, it, position, duration) }
            val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (uri != null) intent.setAction(Intent.ACTION_VIEW).setData(uri).putExtra("media_id", id)
            val open = PendingIntent.getActivity(
                context, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val started = position > 0L && duration > position
            if (uri == null) {
                val accent = widgetAccent(context)
                ids.forEach {
                    val views = RemoteViews(context.packageName, R.layout.widget_resume_empty)
                    views.setInt(R.id.widget_bg, "setColorFilter", accent.containerDark.toArgb())
                    views.setImageViewBitmap(R.id.widget_badge, roundButton(accent.color.toArgb(), false))
                    views.setOnClickPendingIntent(R.id.widget_root, open)
                    manager.updateAppWidget(it, views)
                }
                return
            }
            ids.forEach {
                val views = RemoteViews(context.packageName, R.layout.widget_resume)
                views.setTextViewText(R.id.widget_title, displayTitle(context, uri, saved.getString("title", null)))
                views.setTextViewText(
                    R.id.widget_left,
                    if (started) "${((duration - position) / 60_000L).coerceAtLeast(1L)} min left" else "Continue watching",
                )
                if (thumb != null) views.setImageViewBitmap(R.id.widget_thumb, thumb)
                else views.setImageViewResource(R.id.widget_thumb, android.R.color.transparent)
                views.setViewVisibility(R.id.widget_progress, if (started) View.VISIBLE else View.GONE)
                if (started) views.setImageViewBitmap(R.id.widget_progress, bar(context, position.toFloat() / duration))
                views.setOnClickPendingIntent(R.id.widget_root, open)
                manager.updateAppWidget(it, views)
            }
        }

        private fun durationOf(context: Context, uri: Uri): Long = runCatching {
            context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DURATION), null, null, null)
                ?.use { if (it.moveToFirst()) it.getLong(0) else 0L }
        }.getOrNull() ?: 0L

        /** Camera and number-only file names say nothing, so show the date instead. */
        private fun displayTitle(context: Context, uri: Uri?, title: String?): String {
            if (uri == null) return "Open Lumen"
            val generic = Regex(
                "(\\d+|(VID|MOV|PXL|video|Screenrecorder|Screen_Recording)[-_ ]?\\d[\\w\\-. ()]*)(\\.\\w+)?",
                RegexOption.IGNORE_CASE,
            )
            if (title != null && !generic.matches(title)) return title
            val seconds = runCatching {
                context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATE_MODIFIED), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getLong(0) else 0L }
            }.getOrNull() ?: 0L
            return if (seconds <= 0L) "Video"
            else "Video · " + SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(seconds * 1000L))
        }

        /** The frame where playback stopped; if that is black, a few later ones are tried. */
        private fun thumbnail(context: Context, uri: Uri, position: Long, duration: Long): Bitmap? {
            if (Build.VERSION.SDK_INT >= 27) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    val times = listOf(position, duration / 10, duration / 4, duration / 2).filter { it > 0L }
                    for (time in times) {
                        val frame = retriever.getScaledFrameAtTime(
                            time * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 480, 270,
                        ) ?: continue
                        if (!isDark(frame)) return frame
                    }
                } catch (_: Exception) {
                    // Fall through to the system thumbnail.
                } finally {
                    runCatching { retriever.release() }
                }
            }
            return if (Build.VERSION.SDK_INT < 29) null
            else runCatching { context.contentResolver.loadThumbnail(uri, Size(480, 270), null) }.getOrNull()
        }

        private fun isDark(frame: Bitmap): Boolean {
            var total = 0f
            for (x in 1..8) for (y in 1..8) {
                total += Color.luminance(frame.getPixel(frame.width * x / 9, frame.height * y / 9))
            }
            return total / 64f < 0.02f
        }

        private fun bar(context: Context, fraction: Float): Bitmap {
            val bitmap = Bitmap.createBitmap(400, 8, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.color = 0x55FFFFFF
            canvas.drawRoundRect(0f, 0f, 400f, 8f, 4f, 4f, paint)
            paint.color = widgetAccent(context).color.toArgb()
            canvas.drawRoundRect(0f, 0f, 400f * fraction.coerceIn(0f, 1f), 8f, 4f, 4f, paint)
            return bitmap
        }
    }
}
