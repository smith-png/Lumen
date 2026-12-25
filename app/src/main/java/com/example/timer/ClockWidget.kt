package com.example.timer

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.os.Bundle
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.playback.widgetAccent
import com.example.ui.theme.AccentStore
import com.example.ui.theme.LumenTheme

private enum class ClockArt(val label: String) {
    DAWN("Dawn hills"), DUSK("Desert dusk"), FOLLOW("Follow timer scene"), PLAIN("Plain accent")
}

private fun store(context: Context) = context.getSharedPreferences("lumen_clock_widget", Context.MODE_PRIVATE)

/** "Follow" turns into whatever the timer page shows now. */
private fun resolve(context: Context, art: ClockArt): ClockArt {
    if (art != ClockArt.FOLLOW) return art
    return when (context.getSharedPreferences("lumen_timer", Context.MODE_PRIVATE).getInt("scene", 0)) {
        1 -> ClockArt.DAWN
        2 -> ClockArt.DUSK
        else -> ClockArt.PLAIN
    }
}

/** A still picture of the scene; widgets cannot animate. */
private fun picture(context: Context, art: ClockArt): Bitmap {
    val w = 600f
    val h = 360f
    val bitmap = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val shown = resolve(context, art)
    if (shown == ClockArt.PLAIN) {
        canvas.drawColor(widgetAccent(context).containerDark.toArgb())
        return bitmap
    }
    val dawn = shown == ClockArt.DAWN
    val sky = if (dawn) intArrayOf(0xFF4F8FA8.toInt(), 0xFFF6DFA6.toInt(), 0xFFF6DFA6.toInt())
        else intArrayOf(0xFF241C62.toInt(), 0xFFE58A8A.toInt(), 0xFFF5B47A.toInt())
    paint.shader = LinearGradient(0f, 0f, 0f, h, sky, floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, w, h, paint)
    paint.shader = null
    paint.color = if (dawn) 0xFFFFF3C4.toInt() else 0xFFFFD27A.toInt()
    canvas.drawCircle(w * 0.8f, h * 0.3f, h * 0.09f, paint)
    fun hill(y: Float, rise: Float, color: Int) {
        val path = Path().apply {
            moveTo(0f, h)
            lineTo(0f, h * y)
            cubicTo(w * 0.25f, h * (y - rise), w * 0.45f, h * (y + rise), w * 0.65f, h * y)
            cubicTo(w * 0.8f, h * (y - rise), w * 0.9f, h * y, w, h * (y - rise / 2))
            lineTo(w, h)
            close()
        }
        paint.color = color
        canvas.drawPath(path, paint)
    }
    hill(0.74f, 0.09f, if (dawn) 0xFF8DB4A6.toInt() else 0xFF9A5C9E.toInt())
    hill(0.84f, 0.07f, if (dawn) 0xFF4F8A84.toInt() else 0xFF5A3A80.toInt())
    hill(0.93f, 0.05f, if (dawn) 0xFF1F4A38.toInt() else 0xFF26165A.toInt())
    return bitmap
}

class ClockWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        ids.forEach { draw(context, manager, it) }

    override fun onDeleted(context: Context, ids: IntArray) {
        val edit = store(context).edit()
        ids.forEach { edit.remove("art_$it") }
        edit.apply()
    }

    companion object {
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            manager.getAppWidgetIds(ComponentName(context, ClockWidget::class.java))
                .forEach { draw(context, manager, it) }
        }

        fun draw(context: Context, manager: AppWidgetManager, id: Int) {
            val saved = store(context).getString("art_$id", null)
            val art = ClockArt.entries.firstOrNull { it.name == saved } ?: ClockArt.FOLLOW
            val color = when (resolve(context, art)) {
                ClockArt.DAWN -> 0xFF17362A.toInt()
                ClockArt.DUSK -> 0xFF381E72.toInt()
                else -> widgetAccent(context).color.toArgb()
            }
            val views = RemoteViews(context.packageName, R.layout.widget_clock)
            views.setImageViewBitmap(R.id.clock_art, picture(context, art))
            views.setTextColor(R.id.clock_time, color)
            views.setTextColor(R.id.clock_date, color)
            manager.updateAppWidget(id, views)
        }
    }
}

/** Shown when the clock widget is placed, and again when it is edited. */
class ClockWidgetSetup : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(Activity.RESULT_CANCELED, result)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return finish()
        AccentStore.load(this)
        setContent {
            LumenTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Clock artwork", style = MaterialTheme.typography.titleLarge)
                        ClockArt.entries.forEach { art ->
                            val preview = remember(art) { picture(this@ClockWidgetSetup, art).asImageBitmap() }
                            Column(
                                Modifier.widthIn(max = 420.dp).clickable {
                                    store(this@ClockWidgetSetup).edit().putString("art_$id", art.name).apply()
                                    ClockWidget.draw(
                                        this@ClockWidgetSetup, AppWidgetManager.getInstance(this@ClockWidgetSetup), id,
                                    )
                                    setResult(Activity.RESULT_OK, result)
                                    finish()
                                },
                            ) {
                                Image(
                                    preview, contentDescription = null, contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(20.dp)),
                                )
                                Text(art.label, Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
