package com.example.timer

import android.graphics.*
import kotlin.math.*

/** Aurora, ported from the approved HTML prototype. */
internal class NatureArt {
    private var c = Canvas()
    private var w = 0f
    private var h = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val path = Path()
    private val rect = RectF()

    /** Draws one frame in a w by h space. Returns true when the sky is light, so controls use dark ink. */
    fun draw(canvas: Canvas, width: Float, height: Float, t: Float, p: Float, clock: Boolean): Boolean {
        c = canvas; w = width; h = height
        return aurora(t, p, clock)
    }

    // ---- small helpers ----
    private fun clamp(v: Float, a: Float = 0f, b: Float = 1f) = min(b, max(a, v))
    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun mod(a: Float, b: Float) = ((a % b) + b) % b
    private fun smooth(a: Float, b: Float, v: Float): Float { val t = clamp((v - a) / (b - a)); return t * t * (3 - 2 * t) }
    private fun nz(a: Int, b: Int): Float { val v = sin(a * 127.1 + b * 311.7) * 43758.5453; return (v - floor(v)).toFloat() }
    private fun wob(x: Float, s: Int): Float { val i = floor(x).toInt(); val f = x - i; return lerp(nz(i, s), nz(i + 1, s), f * f * (3 - 2 * f)) }
    private fun rgb(r: Int, g: Int, b: Int) = Color.rgb(r, g, b)
    private fun a(col: Int, alpha: Float) = (col and 0xFFFFFF) or ((clamp(alpha) * 255).toInt() shl 24)
    private fun mix(x: Int, y: Int, t: Float) = rgb(
        lerp(Color.red(x).toFloat(), Color.red(y).toFloat(), t).toInt(),
        lerp(Color.green(x).toFloat(), Color.green(y).toFloat(), t).toInt(),
        lerp(Color.blue(x).toFloat(), Color.blue(y).toFloat(), t).toInt())
    private fun fill(col: Int): Paint { paint.shader = null; paint.style = Paint.Style.FILL; paint.color = col; return paint }
    private fun box(x: Float, y: Float, bw: Float, bh: Float, col: Int) = c.drawRect(x, y, x + bw, y + bh, fill(col))
    private fun disc(x: Float, y: Float, rad: Float, col: Int) = c.drawCircle(x, y, max(0f, rad), fill(col))
    private fun vertical(y0: Float, y1: Float, cols: IntArray, stops: FloatArray? = null): Paint {
        fill(Color.BLACK).shader = LinearGradient(0f, y0, 0f, y1, cols, stops, Shader.TileMode.CLAMP); return paint
    }
    private fun poly(pts: FloatArray, col: Int) {
        path.reset(); path.moveTo(pts[0], pts[1]); var i = 2
        while (i < pts.size) { path.lineTo(pts[i], pts[i + 1]); i += 2 }
        path.close(); c.drawPath(path, fill(col))
    }

    // ---- time of day: keys are position then colours ----
    private fun keyed(keys: Array<FloatArray>, cols: Array<IntArray>, t: Float): IntArray {
        var i = 0; while (i < keys[0].size - 2 && t > keys[0][i + 1]) i++
        val q = clamp((t - keys[0][i]) / (keys[0][i + 1] - keys[0][i]))
        return IntArray(cols[0].size) { mix(cols[i][it], cols[i + 1][it], q) }
    }
    private fun pal(vararg rows: String) = Array(rows.size) { rows[it].split(' ').map { s -> Color.parseColor("#$s") }.toIntArray() }

    // ---- aurora ----
    private var sheet: Bitmap? = null
    private var soft: Bitmap? = null
    private val add = PorterDuffXfermode(PorterDuff.Mode.ADD)
    private val auroraTimerAt = arrayOf(floatArrayOf(0f, .3f, .8f, 1f))
    private val auroraTimer = pal("2a2c68 8a5a88 141a3a", "07102c 173258 070f22", "040a1e 10304a 050c1c", "22275a c87c86 141a38")
    private val auroraDayAt = arrayOf(floatArrayOf(0f, .2f, .27f, .5f, .73f, .82f, 1f))
    private val auroraDay = pal("030819 0f2c46 040b19", "0a1334 263a68 081126", "3a3f7a e59a8c 1c2448", "2f5f9a a9cbe4 2a466a", "3d356e e6906e 22234a", "0d1438 2b3968 0a1228", "030819 0f2c46 040b19")

    private fun aurora(t: Float, p: Float, clock: Boolean): Boolean {
        val k3 = if (clock) keyed(auroraDayAt, auroraDay, p) else keyed(auroraTimerAt, auroraTimer, p)
        val top = k3[0]; val low = k3[1]; val near = k3[2]
        val dayness = if (clock) smooth(.23f, .34f, p) * (1 - smooth(.68f, .8f, p)) else 0f
        val power = if (clock) 1 - dayness * .88f else .3f + .7f * smooth(0f, .35f, p) * (1 - .6f * smooth(.85f, 1f, p))
        val hz = h * .6f; val f = max(w, h) * .55f
        c.drawRect(0f, 0f, w, hz + 2, vertical(0f, hz, intArrayOf(top, mix(top, low, .4f), low), floatArrayOf(0f, .55f, 1f)))
        for (i in 0 until 150) {
            val u = mod(nz(i, 1) + t * .006f, 1f); val ang = nz(i, 2) * 6.283f; val d = hypot(w, h) * .7f * (.12f + u * u)
            val x = w / 2 + cos(ang) * d; val y = hz + sin(ang) * d
            if (y < hz) disc(x, y, .5f + u * 1.3f, a(rgb(225, 236, 255), (1 - dayness) * min(1f, u * 5) * (.35f + .5f * wob(t + i, 3))))
        }

        // Curtains are painted at a quarter of the size and scaled up with filtering, which keeps them soft.
        val aw = max(2, ceil(w / 4).toInt()); val ah = max(2, ceil(hz / 4).toInt())
        var s0 = sheet
        if (s0 == null || s0.width != aw || s0.height != ah) {
            s0 = Bitmap.createBitmap(aw, ah, Bitmap.Config.ARGB_8888); sheet = s0
            soft = Bitmap.createBitmap(aw / 2, ah / 2, Bitmap.Config.ARGB_8888)
        }
        s0.eraseColor(0)
        val g = Canvas(s0); val strip = Paint().apply { xfermode = add }
        val cam = t * .55f; val gap = 9
        var n = floor(cam / gap).toInt() + 7
        while (n * gap > cam + 6) {
            val z = n * gap - cam; val k = f / z; val al = power * smooth(6f, 15f, z) * (1 - smooth(28f, 42f, z))
            if (al > .01f) {
                val hue = mix(rgb(30, 255, 140), rgb(60, 225, 190), wob(n * .7f, 9))
                val crown = mix(rgb(110, 70, 230), rgb(200, 80, 210), if (clock) wob(n.toFloat(), 8) else p)
                strip.shader = LinearGradient(0f, 0f, 0f, 1f,
                    intArrayOf(a(crown, 0f), a(crown, .36f), a(hue, .46f), a(mix(hue, rgb(200, 255, 225), .35f), .72f), a(hue, 0f)),
                    floatArrayOf(0f, .33f, .6f, .74f, 1f), Shader.TileMode.CLAMP)
                for (s in 0 until aw) {
                    val x = ((s + .5f) * 4 - w / 2) / k
                    val lift = 4.6f + sin(x * .22f + n * 1.7f + t * .16f) * 1.5f + sin(x * .61f - t * .27f + n) * .5f
                    val yb = (hz - lift * k * .9f) / 4; val hg = min(h * .55f, (2.6f + wob(x * .5f + n * 3, 4) * 2.6f) * k) / 4
                    val ray = (.45f + .55f * wob(x * .7f + n * 11 + t * .35f, 5)) * smooth(.15f, .65f, wob(x * .16f + n * 5 - t * .05f, 6))
                    if (ray < .01f || yb < 0) continue
                    strip.alpha = (al * ray * 255).toInt()
                    g.save(); g.translate(s.toFloat(), yb - hg); g.scale(1f, hg * 1.14f); g.drawRect(0f, 0f, 1f, 1f, strip); g.restore()
                }
            }
            n--
        }
        val sf = soft!!
        sf.eraseColor(0)
        rect.set(0f, 0f, sf.width.toFloat(), sf.height.toFloat()); Canvas(sf).drawBitmap(s0, null, rect, fill(Color.BLACK))
        rect.set(0f, 0f, aw * 4f, ah * 4f)
        fill(Color.BLACK).xfermode = add
        paint.alpha = 178; c.drawBitmap(sf, null, rect, paint); paint.alpha = 128; c.drawBitmap(s0, null, rect, paint)
        paint.xfermode = null

        box(0f, hz, w, h - hz, mix(near, low, .55f))
        val rc = t * .9f; val sp = 14
        fun ridge(x: Float, n: Int): Float {
            var s = clamp((abs(x) - .6f) / 8); s = s * s * (3 - 2 * s)
            return s * (1.3f + sin(x * .35f + n * .19f) * .9f + sin(x * .6f - n * .31f) * .2f) + sin(x * .5f + n * .45f) * .06f
        }
        var rn = (floor(rc / sp).toInt() + 3) * sp
        while (rn > rc) {
            val z = rn - rc; val k = f / z; val fog = clamp(z / 42).pow(.8f); val col = mix(near, low, fog * .65f)
            val alpha = clamp((42 - z) / 8)
            path.reset(); path.moveTo(0f, h)
            for (s in 0..90) { val sx = w * s / 90; path.lineTo(sx, hz + (3 - ridge((sx - w / 2) / k, rn)) * k) }
            path.lineTo(w, h); path.close()
            val glow = mix(col, rgb(90, 220, 180), .22f * power * (1 - fog * .5f))
            val foot = mix(col, rgb(1, 4, 12), .45f * (1 - fog))
            c.drawPath(path, vertical(hz + .8f * k, hz + 2.8f * k, intArrayOf(a(glow, alpha), a(foot, alpha))))
            val half = min(60f, w / 2 / k + 2)
            val tree = a(mix(col, rgb(1, 5, 12), .4f), alpha)
            for (i in floor(-half).toInt() until half.toInt()) {
                val x = i + nz(i, rn) * .8f
                if (abs(x) < 1.6f || nz(i, rn + 1) < .45f) continue
                val px = w / 2 + x * k; val by = hz + (3 - ridge(x, rn) + .12f) * k; val s = (.5f + nz(i, rn + 2) * .7f) * k
                for (j in 0 until 3) { val yy = by - s * j * .38f; val ww = s * (.34f - j * .07f); poly(floatArrayOf(px, yy - s * .75f, px + ww, yy, px - ww, yy), tree) }
            }
            rn -= sp
        }
        return dayness > .6f
    }
}
