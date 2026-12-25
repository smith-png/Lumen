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
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Bundle
import android.util.TypedValue
import android.view.View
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
import com.example.playback.responsive
import com.example.playback.widgetAccent
import com.example.ui.theme.AccentColor
import com.example.ui.theme.AccentStore
import com.example.ui.theme.LumenTheme

private enum class ClockArt(val label: String) {
    DAWN("Dawn hills"), DUSK("Desert dusk"), PLAIN("Plain accent")
}

private fun store(context: Context) = context.getSharedPreferences("lumen_clock_widget", Context.MODE_PRIVATE)

/** Older widgets saved "FOLLOW"; anything unknown shows the dusk scene. */
private fun savedArt(context: Context, id: Int): ClockArt {
    val saved = store(context).getString("art_$id", null)
    return ClockArt.entries.firstOrNull { it.name == saved } ?: ClockArt.DUSK
}

/** A still picture of the scene; widgets cannot animate. */
private fun picture(context: Context, art: ClockArt, width: Int, height: Int): Bitmap {
    val w = width.toFloat()
    val h = height.toFloat()
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    if (art == ClockArt.PLAIN) {
        canvas.drawColor(widgetAccent(context).containerDark.toArgb())
        return bitmap
    }
    val dawn = art == ClockArt.DAWN
    val sky = if (dawn) intArrayOf(0xFF4F8FA8.toInt(), 0xFFF6DFA6.toInt(), 0xFFF6DFA6.toInt())
        else intArrayOf(0xFF241C62.toInt(), 0xFFE58A8A.toInt(), 0xFFF5B47A.toInt())
    paint.shader = LinearGradient(0f, 0f, 0f, h, sky, floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, w, h, paint)
    // A soft glow behind the digits, like the one in the app.
    paint.shader = RadialGradient(
        w / 2f, h / 2f, minOf(w, h) * 0.6f,
        if (dawn) 0x66FFFFFF else 0x55FFE3B0, 0x00FFFFFF, Shader.TileMode.CLAMP,
    )
    canvas.drawRect(0f, 0f, w, h, paint)
    paint.shader = null
    paint.color = if (dawn) 0xFFFFF3C4.toInt() else 0xFFFFD27A.toInt()
    // Placed from the corner by its own size, so no shape can cut it off.
    val r = minOf(w, h) * 0.09f
    canvas.drawCircle(w - r * 2.4f, r * 2.2f, r, paint)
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

    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle,
    ) = draw(context, manager, id)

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
            val art = savedArt(context, id)
            val views = responsive(manager, id) { w, h -> face(context, art, w, h) }
            manager.updateAppWidget(id, views)
        }

        /** Draws the face for one exact widget size, in dp. */
        private fun face(context: Context, art: ClockArt, w: Float, h: Float): RemoteViews {
            val accent = widgetAccent(context)
            val px = minOf(context.resources.displayMetrics.density, 600f / maxOf(w, h))
            val views = RemoteViews(context.packageName, R.layout.widget_clock)
            views.setImageViewBitmap(
                R.id.clock_art,
                picture(context, art, (w * px).toInt().coerceAtLeast(1), (h * px).toInt().coerceAtLeast(1)),
            )
            val time = when (art) {
                ClockArt.DAWN -> R.id.time_dawn
                ClockArt.DUSK -> R.id.time_dusk
                ClockArt.PLAIN -> when (accent) {
                    AccentColor.ORANGE -> R.id.time_orange
                    AccentColor.TEAL -> R.id.time_teal
                    AccentColor.VIOLET -> R.id.time_violet
                    AccentColor.ROSE -> R.id.time_rose
                }
            }
            listOf(
                R.id.time_dawn, R.id.time_dusk, R.id.time_orange,
                R.id.time_teal, R.id.time_violet, R.id.time_rose,
            ).forEach { views.setViewVisibility(it, if (it == time) View.VISIBLE else View.GONE) }
            val showDate = h >= 90f
            // "00:00" is about 2.15 ems wide and one line about 1.2 ems tall in this font.
            val size = minOf(w * 0.86f / 2.15f, h * (if (showDate) 0.68f else 0.9f) / 1.2f)
            views.setTextViewTextSize(time, TypedValue.COMPLEX_UNIT_DIP, size.coerceAtLeast(16f))
            views.setViewVisibility(R.id.clock_date, if (showDate) View.VISIBLE else View.GONE)
            views.setTextViewTextSize(
                R.id.clock_date, TypedValue.COMPLEX_UNIT_DIP, (size * 0.17f).coerceIn(11f, 26f),
            )
            views.setTextColor(
                R.id.clock_date,
                when (art) {
                    ClockArt.DAWN -> 0xFF17362A.toInt()
                    ClockArt.DUSK -> 0xFF381E72.toInt()
                    ClockArt.PLAIN -> 0xFFFFFFFF.toInt()
                },
            )
            return views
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
                        ClockArt.entries.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                pair.forEach { art ->
                                    val preview = remember(art) {
                                        picture(this@ClockWidgetSetup, art, 640, 400).asImageBitmap()
                                    }
                                    Column(
                                        Modifier.weight(1f).clickable {
                                            store(this@ClockWidgetSetup).edit()
                                                .putString("art_$id", art.name).apply()
                                            ClockWidget.draw(
                                                this@ClockWidgetSetup,
                                                AppWidgetManager.getInstance(this@ClockWidgetSetup), id,
                                            )
                                            setResult(Activity.RESULT_OK, result)
                                            finish()
                                        },
                                    ) {
                                        Image(
                                            preview, contentDescription = null, contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxWidth().aspectRatio(1.6f)
                                                .clip(RoundedCornerShape(20.dp)),
                                        )
                                        Text(art.label, Modifier.padding(top = 6.dp))
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}
