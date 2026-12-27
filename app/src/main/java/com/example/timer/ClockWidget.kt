package com.example.timer

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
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
import com.example.ui.theme.AccentStore
import com.example.ui.theme.LumenTheme

private enum class ClockArt(val label: String, val ink: Int) {
    MOUNTAINS("Mountain dawn", 0xFF2D2748.toInt()),
    NIGHT("Moonlit night", 0xFFEEF0FF.toInt()),
    OCEAN("Ocean sunset", 0xFF2A1638.toInt()),
    CITY("City skyline", 0xFFFBEEE2.toInt()),
    PLAIN("Plain accent", 0xFFFFFFFF.toInt()),
}

private fun store(context: Context) = context.getSharedPreferences("lumen_clock_widget", Context.MODE_PRIVATE)

/** Widgets placed earlier saved DAWN or DUSK; anything unknown shows the ocean. */
private fun savedArt(context: Context, id: Int): ClockArt {
    val saved = store(context).getString("art_$id", null)
    if (saved == "DAWN") return ClockArt.MOUNTAINS
    return ClockArt.entries.firstOrNull { it.name == saved } ?: ClockArt.OCEAN
}

/** A still picture of the scene, drawn on a 400 x 240 grid and stretched to fit. */
private fun picture(context: Context, art: ClockArt, width: Int, height: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    if (art == ClockArt.PLAIN) {
        canvas.drawColor(widgetAccent(context).containerDark.toArgb())
        return bitmap
    }
    val sx = width / 400f
    val sy = height / 240f
    val unit = minOf(sx, sy)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    fun fill(color: Long) { paint.color = color.toInt() }
    fun band(top: Float, bottom: Float, color: Long) {
        fill(color)
        canvas.drawRect(0f, top * sy, width.toFloat(), bottom * sy, paint)
    }
    // Round things keep their shape whatever the widget's proportions.
    fun disc(x: Float, y: Float, r: Float, color: Long) {
        fill(color)
        canvas.drawCircle(x * sx, y * sy, r * unit, paint)
    }
    fun shape(color: Long, vararg points: Int) {
        val path = Path()
        path.moveTo(points[0] * sx, points[1] * sy)
        for (i in 2 until points.size step 2) path.lineTo(points[i] * sx, points[i + 1] * sy)
        path.close()
        fill(color)
        canvas.drawPath(path, paint)
    }
    fun dash(x: Int, y: Int, length: Int, thick: Int, color: Long) {
        fill(color)
        paint.strokeWidth = thick * unit
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(x * sx, y * sy, (x + length) * sx, y * sy, paint)
    }
    when (art) {
        ClockArt.MOUNTAINS -> {
            band(0f, 240f, 0xFFF4C9A8)
            band(0f, 90f, 0xFFE9B7B0)
            disc(336f, 48f, 22f, 0xFFFFF0C4)
            shape(0xFFA98AA6, 0, 170, 70, 110, 130, 155, 210, 90, 300, 160, 350, 130, 400, 165, 400, 240, 0, 240)
            shape(0xFF6F648C, 0, 195, 90, 148, 170, 198, 260, 150, 330, 192, 400, 170, 400, 240, 0, 240)
            shape(0xFF353A5C, 0, 218, 60, 195, 150, 225, 250, 198, 400, 228, 400, 240, 0, 240)
        }
        ClockArt.NIGHT -> {
            band(0f, 240f, 0xFF101A3A)
            disc(330f, 52f, 24f, 0xFFF3EFD9)
            disc(319f, 45f, 22f, 0xFF101A3A)
            listOf(40 to 36, 92 to 70, 150 to 24, 262 to 30, 372 to 110, 28 to 120).forEach { (x, y) ->
                disc(x.toFloat(), y.toFloat(), 1.7f, 0xFFFFFFFF)
            }
            shape(0xFF1C2A55, 0, 190, 50, 170, 100, 168, 200, 188, 300, 196, 400, 178, 400, 240, 0, 240)
            shape(0xFF070D22, 0, 215, 110, 200, 220, 216, 310, 220, 400, 208, 400, 240, 0, 240)
            shape(0xFF070D22, 44, 214, 56, 180, 68, 214)
            shape(0xFF070D22, 66, 220, 75, 194, 84, 220)
            shape(0xFF070D22, 330, 214, 342, 178, 354, 214)
        }
        ClockArt.OCEAN -> {
            band(0f, 240f, 0xFFEF8A62)
            band(0f, 80f, 0xFFC9607A)
            disc(200f, 168f, 62f, 0xFFFFD58A)
            band(168f, 240f, 0xFF3A3F78)
            dash(150, 180, 100, 5, 0xFFFFD58A)
            dash(166, 194, 68, 5, 0xFFFFD58A)
            dash(182, 208, 36, 5, 0xFFFFD58A)
            dash(20, 196, 60, 3, 0xFF7077B0)
            dash(310, 214, 64, 3, 0xFF7077B0)
            dash(46, 224, 40, 3, 0xFF7077B0)
        }
        ClockArt.CITY -> {
            band(0f, 240f, 0xFF2B2350)
            band(90f, 240f, 0xFF553A6E)
            shape(
                0xFF141028,
                0, 240, 0, 170, 34, 170, 34, 142, 64, 142, 64, 192, 92, 192, 92, 126, 130, 126, 130, 208,
                160, 208, 160, 168, 196, 168, 196, 222, 230, 222, 230, 150, 254, 150, 254, 134, 268, 134,
                268, 222, 300, 222, 300, 176, 340, 176, 340, 142, 372, 142, 372, 208, 400, 208, 400, 240,
            )
            listOf(104 to 144, 116 to 162, 242 to 170, 332 to 160, 346 to 178, 44 to 160, 182 to 200).forEach { (x, y) ->
                shape(0xFFFFCF7A, x, y, x + 6, y, x + 6, y + 8, x, y + 8)
            }
        }
        ClockArt.PLAIN -> Unit
    }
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
            val px = minOf(context.resources.displayMetrics.density, 600f / maxOf(w, h))
            val views = RemoteViews(context.packageName, R.layout.widget_clock)
            views.setImageViewBitmap(
                R.id.clock_art,
                picture(context, art, (w * px).toInt().coerceAtLeast(1), (h * px).toInt().coerceAtLeast(1)),
            )
            val showDate = h >= 90f
            // "00:00" is about 2.15 ems wide and one line about 1.2 ems tall in this font.
            val size = minOf(w * 0.86f / 2.15f, h * (if (showDate) 0.68f else 0.9f) / 1.2f)
            views.setTextColor(R.id.clock_time, art.ink)
            views.setTextViewTextSize(R.id.clock_time, TypedValue.COMPLEX_UNIT_DIP, size.coerceAtLeast(16f))
            views.setViewVisibility(R.id.clock_date, if (showDate) View.VISIBLE else View.GONE)
            views.setTextViewTextSize(
                R.id.clock_date, TypedValue.COMPLEX_UNIT_DIP, (size * 0.17f).coerceIn(11f, 26f),
            )
            views.setTextColor(R.id.clock_date, art.ink)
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
