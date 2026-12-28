package com.example.timer

import android.graphics.*
import kotlin.math.*

/** Aurora and rainforest, ported from the approved HTML prototype. */
internal class NatureArt(private val scene: Int) { // 0 aurora, 1 rain
    private var c = Canvas()
    private var w = 0f
    private var h = 0f
    private var r = 1f // bitmap pixels per unit
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val path = Path()
    private val rect = RectF()

    private class Layer(val bmp: Bitmap) { var key = "" }
    private val layers = HashMap<String, Layer>()
    private class Env(val p: Float, val top: Int, val low: Int, val land: Int, val light: Int, val night: Float, val key: String) {
        fun lit(col: Int) = Color.rgb(Color.red(col) * Color.red(light) / 255, Color.green(col) * Color.green(light) / 255, Color.blue(col) * Color.blue(light) / 255)
    }

    /** Draws one frame in a w by h space. Returns true when the sky is light, so controls use dark ink. */
    fun draw(canvas: Canvas, width: Float, height: Float, scale: Float, t: Float, p: Float, clock: Boolean): Boolean {
        c = canvas; w = width; h = height; r = scale
        return if (scene == 0) aurora(t, p, clock) else rain(t, p, clock)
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
    private fun line(col: Int, width: Float): Paint { fill(col).style = Paint.Style.STROKE; paint.strokeWidth = width; paint.strokeCap = Paint.Cap.ROUND; return paint }
    private fun box(x: Float, y: Float, bw: Float, bh: Float, col: Int) = c.drawRect(x, y, x + bw, y + bh, fill(col))
    private fun disc(x: Float, y: Float, rad: Float, col: Int) = c.drawCircle(x, y, max(0f, rad), fill(col))
    private fun oval(x: Float, y: Float, rx: Float, ry: Float, col: Int) { rect.set(x - rx, y - ry, x + rx, y + ry); c.drawOval(rect, fill(col)) }
    private fun vertical(y0: Float, y1: Float, cols: IntArray, stops: FloatArray? = null): Paint {
        fill(Color.BLACK).shader = LinearGradient(0f, y0, 0f, y1, cols, stops, Shader.TileMode.CLAMP); return paint
    }
    private fun halo(x: Float, y: Float, rad: Float, col: Int, alpha: Float) {
        if (alpha <= 0f) return
        fill(Color.BLACK).shader = RadialGradient(x, y, max(1f, rad), a(col, alpha), a(col, 0f), Shader.TileMode.CLAMP)
        c.drawCircle(x, y, max(1f, rad), paint)
    }
    private fun poly(pts: FloatArray, col: Int) {
        path.reset(); path.moveTo(pts[0], pts[1]); var i = 2
        while (i < pts.size) { path.lineTo(pts[i], pts[i + 1]); i += 2 }
        path.close(); c.drawPath(path, fill(col))
    }

    private fun layer(id: String, key: String, paintIt: () -> Unit): Bitmap {
        val pw = max(1, (w * r).toInt()); val ph = max(1, (h * r).toInt())
        var l = layers[id]
        if (l == null || l.bmp.width != pw || l.bmp.height != ph) { l = Layer(Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)); layers[id] = l }
        if (l.key != key) {
            l.key = key; l.bmp.eraseColor(0)
            val main = c; c = Canvas(l.bmp); c.scale(r, r); paintIt(); c = main
        }
        return l.bmp
    }
    private fun blit(b: Bitmap) { rect.set(0f, 0f, w, h); c.drawBitmap(b, null, rect, fill(Color.BLACK)) }

    // ---- time of day: keys are position then colours ----
    private fun keyed(keys: Array<FloatArray>, cols: Array<IntArray>, t: Float): IntArray {
        var i = 0; while (i < keys[0].size - 2 && t > keys[0][i + 1]) i++
        val q = clamp((t - keys[0][i]) / (keys[0][i + 1] - keys[0][i]))
        return IntArray(cols[0].size) { mix(cols[i][it], cols[i + 1][it], q) }
    }
    private fun pal(vararg rows: String) = Array(rows.size) { rows[it].split(' ').map { s -> Color.parseColor("#$s") }.toIntArray() }
    private val timerAt = arrayOf(floatArrayOf(0f, .45f, .75f, 1f))
    private val timerSky = pal("9db8d6 e9e4e2 7f9262 ffffff", "8fa9cf f3ddcf 7c8c5a fff1e2", "56568a e7a184 5d6148 dda8a0", "111a38 3a3f66 1c2a30 66709e")
    private val dayAt = arrayOf(floatArrayOf(0f, .21f, .27f, .4f, .66f, .76f, .84f, 1f))
    private val daySky = pal("0a1128 1e2a4c 132025 4c5886", "1d2850 4d4a72 232f33 6b6f98", "7f8fbc f2bfa8 5f6e50 eec3b8", "9db8d6 e9e4e2 7f9262 ffffff",
        "8fa9cf f3ddcf 7c8c5a fff1e2", "56568a e7a184 5d6148 dda8a0", "141d3e 3f416a 1f2c31 66709e", "0a1128 1e2a4c 132025 4c5886")

    private fun env(time01: Float, clock: Boolean): Env {
        val p = (time01 * 150).roundToInt() / 150f
        val k = if (clock) keyed(dayAt, daySky, p) else keyed(timerAt, timerSky, p)
        val night = if (clock) 1 - smooth(.21f, .3f, p) * (1 - smooth(.73f, .84f, p)) else smooth(.65f, .95f, p)
        return Env(p, k[0], k[1], k[2], k[3], night, "$clock$p")
    }
    private fun sky(e: Env, clock: Boolean, horizon: Float, orb: Boolean = true) {
        c.drawRect(0f, 0f, w, h, vertical(0f, horizon, intArrayOf(e.top, e.low)))
        for (i in 0 until 100) disc(nz(i, 101) * w, nz(i, 102) * horizon * .7f, .9f, a(rgb(235, 238, 255), e.night * (.25f + .6f * nz(i, 103))))
        if (!orb) return
        val q = if (clock) mod(e.p - .25f, .5f) * 2 else e.p
        val col = if (clock && e.night > .5f) rgb(238, 238, 228) else mix(rgb(255, 244, 214), rgb(255, 165, 115), smooth(.45f, .9f, q))
        val x = w * (.12f + .76f * q); val y = horizon - sin(PI.toFloat() * (.08f + .84f * q)) * horizon * .75f
        halo(x, y, min(w, h) * .4f, col, .35f); disc(x, y, min(w, h) * .03f, col)
    }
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
        val hz = h * .6f; val f = max(w, h) * .55f; val m = min(w, h)
        c.drawRect(0f, 0f, w, hz + 2, vertical(0f, hz, intArrayOf(top, mix(top, low, .4f), low), floatArrayOf(0f, .55f, 1f)))
        for (i in 0 until 150) {
            val u = mod(nz(i, 1) + t * .006f, 1f); val ang = nz(i, 2) * 6.283f; val d = hypot(w, h) * .7f * (.12f + u * u)
            val x = w / 2 + cos(ang) * d; val y = hz + sin(ang) * d
            if (y < hz) disc(x, y, .5f + u * 1.3f, a(rgb(225, 236, 255), (1 - dayness) * min(1f, u * 5) * (.35f + .5f * wob(t + i, 3))))
        }
        val q = if (clock) mod(p - .25f, .5f) * 2 else p
        val ox = w * (.1f + .8f * q); val oy = hz - sin(PI.toFloat() * (.08f + .84f * q)) * (hz - h * .22f)
        val orb = if (dayness > .5f) rgb(255, 230, 170) else rgb(243, 239, 217)
        halo(ox, oy, m * .28f, orb, .22f); disc(ox, oy, m * .038f, orb)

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

    // ---- rainforest: lying on the forest floor, looking straight up ----
    private fun leaf(x: Float, y: Float, len: Float, ang: Float, col: Int) {
        c.save(); c.translate(x, y); c.rotate(ang * 57.3f)
        path.reset(); path.moveTo(0f, 0f); path.quadTo(len * .45f, -len * .32f, len, 0f); path.quadTo(len * .45f, len * .32f, 0f, 0f)
        c.drawPath(path, fill(col)); c.restore()
    }
    private fun rain(t: Float, time01: Float, clock: Boolean): Boolean {
        val e = env(time01, clock); val m = min(w, h); val cx = w / 2; val cy = h * .48f; val far = hypot(w, h) / 2
        fun tone(col: Int, haze: Float) = mix(e.lit(col), e.low, haze)
        fun px(ang: Float, d: Float) = cx + cos(ang) * d * if (w > h) 1.25f else 1f
        fun py(ang: Float, d: Float) = cy + sin(ang) * d
        fun ring(id: String, n: Int, inner: Float, size: Float, col: Int, haze: Float) = layer(id, e.key) {
            for (i in 0 until n) {
                val ang = nz(i, n) * 6.283f; val d = far * (inner + (1.05f - inner) * nz(n, i).pow(.7f))
                for (j in 0 until 8) leaf(px(ang, d), py(ang, d), m * size * (.6f + .7f * nz(i, j)), j * .79f + nz(j, i), tone(mix(col, rgb(140, 184, 60), nz(i, j + 3) * .4f), haze))
            }
        }
        fun sway(b: Bitmap, i: Int) {
            c.save(); c.rotate(sin(t * .35f + i * 2) * .008f * i * 57.3f, cx, cy)
            val s = 1.05f + sin(t * .5f + i) * .006f * i; c.scale(s, s, cx, cy); blit(b); c.restore()
        }
        blit(layer("upSky", e.key) { sky(e, clock, h, false) })
        sway(ring("far", 520, .27f, .055f, rgb(64, 122, 70), .45f), 1)
        sway(ring("mid", 300, .47f, .075f, rgb(36, 96, 52), .18f), 2)
        for (i in 0 until 46) {
            val u = mod(nz(i, 331) + t * (.18f + .14f * nz(i, 332)), 1f); val ang = nz(i, 333) * 6.283f; val d = far * (.02f + u * u)
            val d2 = d + u * u * m * .05f
            c.drawLine(px(ang, d), py(ang, d), px(ang, d2), py(ang, d2), line(a(rgb(230, 246, 255), .5f * u), .5f + u * 2.5f))
        }
        sway(ring("near", 120, .74f, .11f, rgb(18, 66, 36), 0f), 3)
        for (i in 0 until 5) {
            val ang = i * 1.3f + .5f; val x = px(ang, far * 1.02f); val y = py(ang, far * 1.02f)
            val dir = atan2(cy - y, cx - x) + sin(t * .6f + i) * .04f; val len = m * .42f
            for (j in 1 until 14) {
                val u = j / 14f; val lx = x + cos(dir) * len * u; val ly = y + sin(dir) * len * u + sin(u * 3) * len * .08f
                for (side in intArrayOf(-1, 1)) leaf(lx, ly, len * .3f * (1 - u * .7f), dir + side * .9f, tone(rgb(30, 88 + i * 6, 44), 0f))
            }
        }
        val wings = pal("3296f0 1e64c8", "faaa3c d6701e", "f5f5eb bec8be")
        for (b in 0 until 3) {
            fun fx(u: Float) = cx + sin(u * (.19f + b * .04f) + b * 2.1f) * w * (.36f - b * .06f)
            fun fy(u: Float) = cy + sin(u * (.31f + b * .05f) + b * 4) * h * (.27f + b * .03f)
            val x = fx(t); val y = fy(t); val flap = .25f + .75f * abs(sin(t * (6 + b) + b)); val s = m * (.03f - b * .004f)
            c.save(); c.translate(x, y); c.rotate((atan2(fy(t + .3f) - y, fx(t + .3f) - x) + PI.toFloat() / 2) * 57.3f)
            for (d in intArrayOf(-1, 1)) {
                val base = if (d < 0) PI.toFloat() else 0f
                leaf(0f, 0f, s * (.3f + 1.1f * flap), base - d * .45f, tone(wings[b][0], 0f))
                leaf(0f, 0f, s * (.3f + .8f * flap), base + d * .65f, tone(wings[b][1], 0f))
            }
            c.restore()
        }
        return e.night < .3f
    }
}
