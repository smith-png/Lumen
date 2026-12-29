package com.example.timer

import android.graphics.*
import java.util.concurrent.Executors
import kotlin.math.*

/** Rainforest seen from the floor. Leaves are painted rarely, off the UI thread; frames only move two bitmaps. */
internal class RainArt {
    private class Frame(val key: String, val back: Bitmap, val near: Bitmap, val light: Int)

    @Volatile private var ready: Frame? = null
    @Volatile private var pending = ""
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val path = Path()
    private val rect = RectF()

    fun draw(c: Canvas, w: Float, h: Float, scale: Float, t: Float, p: Float, clock: Boolean, sync: Boolean): Boolean {
        val q = (p * 16).roundToInt() / 16f
        val night = if (clock) 1 - smooth(.21f, .3f, q) * (1 - smooth(.73f, .84f, q)) else smooth(.65f, .95f, q)
        val key = "$clock $q ${w.toInt()}x${h.toInt()}"
        if (ready?.key != key && pending != key) {
            pending = key
            if (sync) ready = build(key, w, h, scale, q, clock, night)
            else painter.execute { if (pending == key) ready = build(key, w, h, scale, q, clock, night) }
        }
        val f = ready
        if (f == null) { c.drawColor(Color.rgb(12, 34, 26)); return false }
        val m = min(w, h); val cx = w / 2; val cy = h * .48f; val r = hypot(w, h) / 2
        rect.set(0f, 0f, w, h)
        paint.style = Paint.Style.FILL; paint.color = Color.BLACK
        c.drawBitmap(f.back, null, rect, paint)

        // drops fall out of the gap towards the viewer
        paint.style = Paint.Style.STROKE; paint.strokeCap = Paint.Cap.ROUND
        for (i in 0 until 30) {
            val u = (noise(i, 331) + t * (.18f + .14f * noise(i, 332))) % 1f
            val a = noise(i, 333) * 6.283f
            val d = r * (.02f + u * u); val e = d + u * u * m * .05f
            val dx = cos(a) * (if (w > h) 1.25f else 1f); val dy = sin(a)
            paint.color = Color.argb((128 * u).toInt(), 230, 246, 255)
            paint.strokeWidth = .5f + u * 2.5f
            c.drawLine(cx + dx * d, cy + dy * d, cx + dx * e, cy + dy * e, paint)
        }

        // the near canopy breathes; scaled up so its edges never show
        paint.style = Paint.Style.FILL; paint.color = Color.BLACK
        c.save()
        c.rotate(sin(t * .35f + 2f) * .9f, cx, cy)
        val s = 1.07f + sin(t * .5f) * .012f
        c.scale(s, s, cx, cy)
        c.drawBitmap(f.near, null, rect, paint)
        c.restore()

        for (b in 0 until 3) {
            fun x(u: Float) = cx + sin(u * (.19f + b * .04f) + b * 2.1f) * w * (.36f - b * .06f)
            fun y(u: Float) = cy + sin(u * (.31f + b * .05f) + b * 4f) * h * (.27f + b * .03f)
            val flap = .25f + .75f * abs(sin(t * (6 + b) + b))
            val size = m * (.03f - b * .004f)
            c.save()
            c.translate(x(t), y(t))
            c.rotate(Math.toDegrees(atan2(y(t + .3f) - y(t), x(t + .3f) - x(t)).toDouble()).toFloat() + 90f)
            for (side in intArrayOf(-1, 1)) {
                val base = if (side < 0) 180f else 0f
                leaf(c, 0f, 0f, size * (.3f + 1.1f * flap), base - side * 26f, lit(wings[b * 2], f.light))
                leaf(c, 0f, 0f, size * (.3f + .8f * flap), base + side * 37f, lit(wings[b * 2 + 1], f.light))
            }
            c.restore()
        }
        return night < .3f
    }

    /** Runs on the painter thread, so it owns its Paint and Path. */
    private fun build(key: String, w: Float, h: Float, scale: Float, p: Float, clock: Boolean, night: Float): Frame {
        val art = RainArt()
        val at = if (clock) floatArrayOf(0f, .21f, .27f, .4f, .66f, .76f, .84f, 1f) else floatArrayOf(0f, .45f, .75f, 1f)
        fun pick(v: IntArray): Int {
            var i = 0; while (i < at.size - 2 && p > at[i + 1]) i++
            return mix(v[i], v[i + 1], ((p - at[i]) / (at[i + 1] - at[i])).coerceIn(0f, 1f))
        }
        val top = pick(if (clock) dayTop else timerTop)
        val low = pick(if (clock) dayLow else timerLow)
        val light = pick(if (clock) dayLight else timerLight)
        val m = min(w, h); val cx = w / 2; val cy = h * .48f; val r = hypot(w, h) / 2

        fun bitmap(res: Float, body: (Canvas) -> Unit): Bitmap {
            val b = Bitmap.createBitmap(max(1, (w * res).toInt()), max(1, (h * res).toInt()), Bitmap.Config.ARGB_8888)
            val c = Canvas(b); c.scale(res, res); body(c); return b
        }
        fun ring(c: Canvas, n: Int, inner: Float, size: Float, col: Int, haze: Float) {
            for (i in 0 until n) {
                val a = noise(i, n) * 6.283f
                val d = r * (inner + (1.05f - inner) * noise(n, i).pow(.7f))
                val x = cx + cos(a) * d * (if (w > h) 1.25f else 1f); val y = cy + sin(a) * d
                for (j in 0 until 8) {
                    val tone = mix(lit(mix(col, Color.rgb(140, 184, 60), noise(i, j + 3) * .4f), light), low, haze)
                    art.leaf(c, x, y, m * size * (.6f + .7f * noise(i, j)), (j * .79f + noise(j, i)) * 57.3f, tone)
                }
            }
        }

        val back = bitmap(scale * .5f) { c ->
            val sky = Paint().apply { shader = LinearGradient(0f, 0f, 0f, h, top, low, Shader.TileMode.CLAMP) }
            c.drawRect(0f, 0f, w, h, sky)
            val star = Paint(Paint.ANTI_ALIAS_FLAG)
            for (i in 0 until 80) {
                star.color = Color.argb((255 * night * (.25f + .6f * noise(i, 103))).toInt(), 235, 238, 255)
                c.drawCircle(noise(i, 101) * w, noise(i, 102) * h * .7f, .9f, star)
            }
            ring(c, 520, .27f, .055f, Color.rgb(64, 122, 70), .45f)
            ring(c, 300, .47f, .075f, Color.rgb(36, 96, 52), .18f)
        }
        val near = bitmap(scale * .75f) { c ->
            ring(c, 120, .74f, .11f, Color.rgb(18, 66, 36), 0f)
            for (i in 0 until 5) { // palm fronds reaching in
                val a = i * 1.3f + .5f
                val x = cx + cos(a) * r * 1.02f * (if (w > h) 1.25f else 1f); val y = cy + sin(a) * r * 1.02f
                val dir = atan2(cy - y, cx - x); val len = m * .42f
                val tone = lit(Color.rgb(30, 88 + i * 6, 44), light)
                for (j in 1 until 14) {
                    val u = j / 14f
                    val px = x + cos(dir) * len * u
                    val py = y + sin(dir) * len * u + sin(u * 3) * len * .08f
                    for (side in intArrayOf(-1, 1)) art.leaf(c, px, py, len * .3f * (1 - u * .7f), (dir + side * .9f) * 57.3f, tone)
                }
            }
        }
        return Frame(key, back, near, light)
    }

    private fun leaf(c: Canvas, x: Float, y: Float, len: Float, degrees: Float, color: Int) {
        c.save(); c.translate(x, y); c.rotate(degrees)
        path.rewind()
        path.quadTo(len * .45f, -len * .32f, len, 0f)
        path.quadTo(len * .45f, len * .32f, 0f, 0f)
        paint.style = Paint.Style.FILL; paint.color = color
        c.drawPath(path, paint)
        c.restore()
    }

    private companion object {
        val painter = Executors.newSingleThreadExecutor { Thread(it, "rain-art").apply { isDaemon = true } }
        fun hex(s: String) = s.split(' ').map { Color.parseColor("#$it") }.toIntArray()
        val timerTop = hex("9db8d6 8fa9cf 56568a 111a38"); val timerLow = hex("e9e4e2 f3ddcf e7a184 3a3f66")
        val timerLight = hex("ffffff fff1e2 dda8a0 66709e")
        val dayTop = hex("0a1128 1d2850 7f8fbc 9db8d6 8fa9cf 56568a 141d3e 0a1128")
        val dayLow = hex("1e2a4c 4d4a72 f2bfa8 e9e4e2 f3ddcf e7a184 3f416a 1e2a4c")
        val dayLight = hex("4c5886 6b6f98 eec3b8 ffffff fff1e2 dda8a0 66709e 4c5886")
        val wings = hex("3296f0 1e64c8 faaa3c d6701e f5f5eb bec8be")

        fun smooth(a: Float, b: Float, v: Float): Float { val t = ((v - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
        fun mix(x: Int, y: Int, t: Float) = Color.rgb(
            (Color.red(x) + (Color.red(y) - Color.red(x)) * t).toInt(),
            (Color.green(x) + (Color.green(y) - Color.green(x)) * t).toInt(),
            (Color.blue(x) + (Color.blue(y) - Color.blue(x)) * t).toInt(),
        )
        fun lit(col: Int, light: Int) = Color.rgb(
            Color.red(col) * Color.red(light) / 255, Color.green(col) * Color.green(light) / 255, Color.blue(col) * Color.blue(light) / 255,
        )
    }
}
