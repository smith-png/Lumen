package com.example.playback

import android.appwidget.AppWidgetManager
import android.os.Build
import android.util.SizeF
import android.widget.RemoteViews

/** Builds a widget for the exact sizes the launcher reports; [build] takes width and height in dp. */
@Suppress("DEPRECATION")
internal fun responsive(
    manager: AppWidgetManager, id: Int, build: (Float, Float) -> RemoteViews,
): RemoteViews {
    val options = manager.getAppWidgetOptions(id)
    if (Build.VERSION.SDK_INT >= 31) {
        val sizes = options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
        if (!sizes.isNullOrEmpty()) {
            return RemoteViews(sizes.distinct().take(4).associateWith { build(it.width, it.height) })
        }
    }
    // Older launchers give a range: portrait is narrow and tall, landscape wide and short.
    val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).takeIf { it > 0 } ?: 250
    val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0).takeIf { it > 0 } ?: 110
    val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0).takeIf { it > 0 } ?: minW
    val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0).takeIf { it > 0 } ?: minH
    return RemoteViews(build(maxW.toFloat(), minH.toFloat()), build(minW.toFloat(), maxH.toFloat()))
}
