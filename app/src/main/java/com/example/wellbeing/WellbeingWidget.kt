package com.example.wellbeing

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.R

/** Today's time in Lumen and focus time. */
class WellbeingWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw(context, manager, ids)

    companion object {
        fun update(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            draw(context, manager, manager.getAppWidgetIds(ComponentName(context, WellbeingWidget::class.java)))
        }

        private fun draw(context: Context, manager: AppWidgetManager, ids: IntArray) {
            if (ids.isEmpty()) return
            val today = Wellbeing.day(context)
            val open = PendingIntent.getActivity(
                context, 40, Intent(context, WellbeingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            ids.forEach {
                val views = RemoteViews(context.packageName, R.layout.widget_wellbeing)
                views.setTextViewText(R.id.wellbeing_total, usageTime(Wellbeing.total(today)))
                views.setTextViewText(R.id.wellbeing_focus, "Focus: " + usageTime(today.optLong("focus")))
                views.setOnClickPendingIntent(R.id.wellbeing_root, open)
                manager.updateAppWidget(it, views)
            }
        }
    }
}
