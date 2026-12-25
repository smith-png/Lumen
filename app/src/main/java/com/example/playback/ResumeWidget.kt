package com.example.playback

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.example.MainActivity
import com.example.R

/** Home screen widget that reopens the last video. */
class ResumeWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw(context, manager, ids)

    companion object {
        private fun prefs(context: Context) = context.getSharedPreferences("lumen_widget", Context.MODE_PRIVATE)

        fun remember(context: Context, item: MediaItem?) {
            if (item?.mediaMetadata?.mediaType != MediaMetadata.MEDIA_TYPE_VIDEO) return
            val id = item.mediaId.toLongOrNull()?.takeIf { it > 0L } ?: return
            val uri = item.localConfiguration?.uri ?: return
            prefs(context).edit().putLong("id", id).putString("uri", uri.toString())
                .putString("title", item.mediaMetadata.title?.toString()).apply()
            val manager = AppWidgetManager.getInstance(context)
            draw(context, manager, manager.getAppWidgetIds(ComponentName(context, ResumeWidget::class.java)))
        }

        private fun draw(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val saved = prefs(context)
            val uri = saved.getString("uri", null)
            val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (uri != null) {
                intent.setAction(Intent.ACTION_VIEW).setData(Uri.parse(uri))
                    .putExtra("media_id", saved.getLong("id", 0L))
            }
            val open = PendingIntent.getActivity(
                context, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            ids.forEach {
                val views = RemoteViews(context.packageName, R.layout.widget_resume)
                views.setTextViewText(R.id.widget_title, saved.getString("title", null) ?: "Open Lumen")
                views.setOnClickPendingIntent(R.id.widget_root, open)
                manager.updateAppWidget(it, views)
            }
        }
    }
}
