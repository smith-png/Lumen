package com.example.playback

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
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
            val thumb = uri?.let { thumbnail(context, it) }
            val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (uri != null) intent.setAction(Intent.ACTION_VIEW).setData(uri).putExtra("media_id", id)
            val open = PendingIntent.getActivity(
                context, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val started = position > 0L && duration > position
            ids.forEach {
                val views = RemoteViews(context.packageName, R.layout.widget_resume)
                views.setTextViewText(R.id.widget_title, saved.getString("title", null) ?: "Open Lumen")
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

        private fun thumbnail(context: Context, uri: Uri): Bitmap? =
            if (Build.VERSION.SDK_INT < 29) null
            else runCatching { context.contentResolver.loadThumbnail(uri, Size(480, 270), null) }.getOrNull()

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
