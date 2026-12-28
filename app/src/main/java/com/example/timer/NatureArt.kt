package com.example.timer

import android.graphics.*
import kotlin.math.*

/** Aurora, cherry blossom, pine forest and rainforest, ported from the approved HTML prototype. */
internal class NatureArt(private val scene: Int) { // 0 aurora, 1 cherry, 2 pine, 3 rain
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
        return when (scene) { 0 -> aurora(t, p, clock); 1 -> cherry(t, p, clock); 2 -> pines(t, p, clock); else -> rain(t, p, clock) }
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
    private fun mist(y: Float, mh: Float, col: Int, alpha: Float, t: Float, seed: Int) {
        for (i in 0 until 5) {
            val mw = w * (.28f + .2f * nz(i, seed)); val x = mod(nz(seed, i) * (w + 2 * mw) + t * (5 + i * 2), w + 2 * mw) - mw
            c.save(); c.translate(x, y); c.scale(1f, mh / mw); halo(0f, 0f, mw, col, alpha); c.restore()
        }
    }
    private fun fireflies(t: Float, night: Float) {
        for (i in 0 until 28) {
            val x = w * nz(i, 211) + sin(t * .4f + i) * 24; val y = h * (.6f + .35f * nz(i, 212)) + cos(t * .5f + i * 2) * 14
            val al = night * (.5f + .5f * sin(t * 1.7f + i * 3))
            if (al > .05f) { halo(x, y, 9f, rgb(220, 255, 140), al * .5f); disc(x, y, 1.6f, a(rgb(240, 255, 180), al)) }
        }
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

    // ---- turf and grass, shared by the park and the pines ----
    private fun at(x: Float, y: Float, z: Float, hz: Float, f: Float) = floatArrayOf(w / 2 + x * f / z, hz + (2.2f - y) * f / z)
    private fun turf(e: Env, hz: Float, f: Float, road: (Float) -> Float) {
        for (i in 0 until 220) {
            val z = 2 + nz(i, 57).pow(1.5f) * 26; val x = (nz(i, 58) - .5f) * 24
            if (abs(x - road(z)) < 2) continue
            val s = at(x, 0f, z, hz, f); val rad = (.5f + nz(i, 59)) * f / z
            c.save(); c.translate(s[0], s[1]); c.scale(1f, .22f)
            halo(0f, 0f, rad, e.lit(if (nz(i, 56) > .5f) rgb(152, 166, 92) else rgb(62, 86, 48)), .3f); c.restore()
        }
    }
    private fun blades(e: Env, hz: Float, f: Float, road: (Float) -> Float) {
        val greens = intArrayOf(rgb(64, 88, 44), rgb(88, 112, 54), rgb(118, 140, 66), rgb(156, 164, 90)).map { e.lit(it) }
        for (i in 0 until 4200) {
            val z = 26 - 24 * (i / 4200f).pow(.6f); val x = (nz(i, 53) - .5f) * (z * 2.4f + 4)
            if (abs(x - road(z)) < 1.12f + nz(i, 50) * .12f) continue
            val s = at(x, 0f, z, hz, f); val k = f / z
            if (s[0] < -20 || s[0] > w + 20 || s[1] > h + 30) continue
            for (tone in 0 until 2) {
                path.reset()
                var j = tone
                while (j < 7) {
                    val bx = s[0] + (nz(i, j) - .5f) * .16f * k; val bh = (.05f + .1f * nz(j, i)) * k; val lean = (nz(i, j + 9) - .5f) * bh * 1.3f
                    path.moveTo(bx, s[1]); path.quadTo(bx + lean * .2f, s[1] - bh * .8f, bx + lean, s[1] - bh)
                    j += 2
                }
                c.drawPath(path, line(a(greens[floor(nz(i, 55) * 3).toInt() + tone], .85f * (1 - smooth(18f, 26f, z))), max(.6f, .011f * k)))
            }
        }
    }

    // ---- cherry blossom park ----
    private class Tree(val wood: Bitmap, val crowns: List<Bitmap>, val forkX: Float, val forkY: Float)
    private class Spot(val n: Int, val z: Float, val x: Float, val tree: Int, val size: Float)
    private val trees by lazy { List(4) { makeTree(it) } }

    private fun makeTree(v: Int): Tree {
        val s = 1024f; val px = 768
        fun bmp() = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        fun on(b: Bitmap) = Canvas(b).apply { scale(px / s, px / s) }
        val wood = bmp(); val crownA = bmp(); val crownB = bmp()
        val wc = on(wood); val ca = on(crownA); val cb = on(crownB)
        val tips = ArrayList<FloatArray>(); var seed = 0
        fun rnd() = nz(++seed, v * 17 + 3)
        fun limb(x: Float, y: Float, a0: Float, a1: Float, len: Float, w0: Float, depth: Int) {
            val cx = x + cos(a0) * len * .5f; val cy = y + sin(a0) * len * .5f
            val ex = cx + cos(a1) * len * .5f; val ey = cy + sin(a1) * len * .5f
            val w1 = w0 * (if (depth == 5) .3f else .64f)
            val steps = ceil(len / 2).toInt()
            val bark = fill(rgb(70, 52, 58))
            for (i in 0..steps) {
                val u = i / steps.toFloat(); val q = 1 - u
                wc.drawCircle(q * q * x + 2 * q * u * cx + u * u * ex, q * q * y + 2 * q * u * cy + u * u * ey, max(.7f, lerp(w0, w1, u) / 2), bark)
            }
            if (depth >= 2) { tips.add(floatArrayOf(cx, cy)); tips.add(floatArrayOf(ex, ey)) }
            if (depth == 5) return
            val kids = if (depth == 0) 3 else 2
            for (i in 0 until kids) {
                var na = a1 + (i - (kids - 1) / 2f) * (if (depth == 0) .9f else .8f) + (rnd() - .5f) * .4f
                na = lerp(na, -PI.toFloat() / 2, if (depth < 2) .12f else -.08f)
                limb(ex, ey, lerp(a1, na, .35f), na, len * (.72f + rnd() * .16f), w1 * (if (i == 0) 1f else .85f), depth + 1)
            }
        }
        val up = -PI.toFloat() / 2 + (rnd() - .5f) * .2f
        limb(s / 2, s - 20, -PI.toFloat() / 2, up, s * .19f, s * .058f, 0)
        val fleck = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP) }
        for (i in 0 until 9000) {
            fleck.color = if (nz(i, v + 91) > .5f) Color.argb(76, 130, 100, 100) else Color.argb(76, 24, 14, 18)
            val x = nz(i, v + 92) * s; val y = nz(i, v + 93) * s
            wc.drawRect(x, y, x + 1.6f, y + 5 + nz(i, v + 94) * 7, fleck)
        }
        val tones = pal("a86b80 c98fa1 e2b3bf efd0d6 fbeaec fffaf8")[0]
        for (pass in 0 until 3) tips.forEachIndexed { i, tp ->
            val g = if (i % 2 == 1) ca else cb
            for (j in 0 until intArrayOf(14, 20, 12)[pass]) {
                val ang = rnd() * 6.283f; val d = sqrt(rnd()) * 48
                val x = tp[0] + cos(ang) * d * 1.15f; val y = tp[1] + sin(ang) * d * .8f + floatArrayOf(14f, 0f, -12f)[pass]
                val tone = clamp(pass * 2 + floor(rnd() * 2.4f) - (if (y > s * .55f) 1 else 0), 0f, 5f).toInt()
                val al = .55f + rnd() * .45f; val rx = 2 + rnd() * 3.4f; val ry = 1.6f + rnd() * 2.4f
                g.save(); g.rotate(rnd() * 172, x, y); rect.set(x - rx, y - ry, x + rx, y + ry); g.drawOval(rect, fill(a(tones[tone], al))); g.restore()
            }
        }
        return Tree(wood, listOf(crownA, crownB), s / 2, s - 20 - s * .19f)
    }

    private fun cherry(t: Float, time01: Float, clock: Boolean): Boolean {
        val e = env(time01, clock); val p = e.p
        val hz = h * .52f; val f = max(w, h) * .55f; val m = min(w, h)
        fun road(z: Float) = sin(z * .17f) * 1.5f
        fun gust(x: Float) = (.5f + .5f * sin(t * .55f - x * .28f)).pow(3)
        val petals = intArrayOf(rgb(250, 226, 230), rgb(236, 190, 202), rgb(215, 155, 174)).map { e.lit(it) }
        val spots = (24 downTo 3).map { n ->
            val z = n * 1.7f
            val x = road(z) + (if (n % 2 == 1) 1 else -1) * (3.3f + nz(n, 71) * (if (nz(n, 72) > .55f) 6.5f else 1.6f))
            Spot(n, z, x, floor(nz(n, 73) * 4).toInt(), .8f + nz(n, 74) * .35f)
        }
        val glow = smooth(.3f, .9f, e.night)
        val crop = { c.scale(1.14f, 1.14f, w / 2, h * .56f) }
        fun tree(sp: Spot, sway: Boolean) {
            val k = f / sp.z; val al = smooth(1.2f, 3f, sp.z) * (1 - smooth(30f, 40f, sp.z))
            if (al <= .01f) return
            val base = at(sp.x, 0f, sp.z, hz, f); val s = k * 8 * sp.size; val sc = s / 1024
            val x = base[0] - s / 2; val y = base[1] - 1004 * sc
            if (x > w || x + s < 0) return
            val tr = trees[sp.tree]; val g = if (sway) gust(sp.x + sp.z * .3f) else 0f
            fill(a(Color.BLACK, al)).colorFilter = LightingColorFilter(e.light and 0xFFFFFF, 0)
            rect.set(x, y, x + s, y + s); c.drawBitmap(tr.wood, null, rect, paint)
            val fx = x + tr.forkX * sc; val fy = y + tr.forkY * sc
            tr.crowns.forEachIndexed { j, crown ->
                c.save(); c.rotate(g * (.012f + .005f * j) * 57.3f, fx, fy); c.drawBitmap(crown, null, rect, paint); c.restore()
            }
            paint.colorFilter = null
            if (sp.n % 4 == 0) { // park lamps beside the path
                val lx = road(sp.z) + if (sp.n % 8 != 0) 1.5f else -1.5f
                val foot = at(lx, 0f, sp.z, hz, f); val head = at(lx, 2.3f, sp.z, hz, f)
                box(foot[0] - .025f * k, head[1], .05f * k, foot[1] - head[1], a(e.lit(rgb(52, 56, 60)), al))
                disc(head[0], head[1], .09f * k, a(mix(e.lit(rgb(200, 200, 190)), rgb(255, 222, 170), glow), al))
                halo(head[0], head[1], 1.1f * k, rgb(255, 196, 120), .4f * glow * al)
            }
        }
        val still = layer("park", e.key) {
            crop()
            sky(e, clock, hz)
            for (hill in 0..1) {
                path.reset(); path.moveTo(0f, hz + 2)
                for (s in 0..80) path.lineTo(w * s / 80, hz - h * ((if (hill == 0) .05f else .025f) + (if (hill == 0) .09f else .05f) * wob(s / 13f, 41 + hill * 2)))
                path.lineTo(w, hz + 2); path.close()
                c.drawPath(path, fill(mix(e.lit(if (hill == 0) rgb(104, 122, 140) else rgb(96, 116, 104)), e.low, if (hill == 0) .55f else .35f)))
            }
            for (i in 0 until 26) {
                val tr = trees[i % 4]; val s = h * (.1f + .07f * nz(i, 45)); val x = i / 25f * w * 1.1f - w * .05f + (nz(i, 46) - .5f) * 30 - s / 2
                rect.set(x, hz - s * (1 - 20 / 1024f) + 3, x + s, hz - s * (1 - 20 / 1024f) + 3 + s)
                fill(a(Color.BLACK, .6f)).colorFilter = LightingColorFilter(e.light and 0xFFFFFF, 0)
                c.drawBitmap(tr.wood, null, rect, paint); tr.crowns.forEach { c.drawBitmap(it, null, rect, paint) }
                paint.colorFilter = null
            }
            val lawn = e.lit(e.land)
            c.drawRect(0f, hz, w, h, vertical(hz, h, intArrayOf(mix(lawn, e.low, .55f), lawn, mix(lawn, rgb(8, 18, 14), .45f)), floatArrayOf(0f, .3f, 1f)))
            turf(e, hz, f, ::road)
            val far = intArrayOf(rgb(84, 108, 56), rgb(112, 134, 68), rgb(146, 158, 90)).map { e.lit(it) }
            for (tone in 0 until 3) {
                path.reset()
                for (i in tone until 2400 step 3) {
                    val z = 8 + nz(i, 351).pow(1.3f) * 48; val x = (nz(i, 352) - .5f) * z * 2
                    if (abs(x - road(z)) < 1.2f) continue
                    val s = at(x, 0f, z, hz, f); val bh = (.16f + .14f * nz(i, 353)) * f / z + 1.5f
                    for (j in -2..2) { path.moveTo(s[0] + j * bh * .16f, s[1]); path.lineTo(s[0] + j * bh * .34f, s[1] - bh * (1 - abs(j) * .2f)) }
                }
                c.drawPath(path, line(a(mix(far[tone], e.low, .2f), .8f), 1f))
            }
            for (half in 0..1) {
                val wide = if (half == 0) 1.12f else 1f
                val zs = generateSequence(60f) { it * .92f }.takeWhile { it > .7f }.toList()
                path.reset()
                zs.forEachIndexed { i, z -> val s = at(road(z) - wide, 0f, z, hz, f); if (i == 0) path.moveTo(s[0], s[1]) else path.lineTo(s[0], s[1]) }
                zs.asReversed().forEach { z -> val s = at(road(z) + wide, 0f, z, hz, f); path.lineTo(s[0], s[1]) }
                path.close(); c.drawPath(path, fill(e.lit(if (half == 0) rgb(128, 112, 96) else rgb(186, 170, 152))))
            }
            for (i in 0 until 1400) {
                val z = 2 + nz(i, 51).pow(1.6f) * 22; val s = at(road(z) + (nz(i, 52) - .5f) * 1.95f, 0f, z, hz, f); val k = f / z
                box(s[0], s[1], .03f * k, .012f * k, a(e.lit(if (nz(i, 54) > .5f) rgb(136, 120, 106) else rgb(212, 198, 180)), .55f))
            }
            blades(e, hz, f, ::road)
            for (sp in spots) {
                val s = at(sp.x, 0f, sp.z, hz, f)
                c.save(); c.translate(s[0], s[1]); c.scale(1f, .2f)
                halo(0f, 0f, min(2.6f * sp.size * f / sp.z, w), rgb(6, 16, 14), .34f * (1 - smooth(20f, 40f, sp.z))); c.restore()
            }
            // petals gather on the ground as time passes
            fun petal(x: Float, z: Float, size: Float, tone: Int) {
                val s = at(x, 0f, z, hz, f); if (s[0] < -9 || s[0] > w + 9 || s[1] > h + 9) return
                val rx = max(.6f, size * f / z); oval(s[0], s[1], rx, rx * .42f, a(petals[tone], .9f))
            }
            for (sp in spots) if (sp.z < 22) for (i in 0 until (p * (if (sp.z < 10) 420 else 170)).toInt()) {
                val ang = nz(i, sp.n) * 6.283f; val d = nz(sp.n, i).pow(.6f) * 2.8f * sp.size; val z = sp.z + sin(ang) * d
                if (z > .8f) petal(sp.x + cos(ang) * d, z, .024f + .018f * nz(i, sp.n + 5), i % 3)
            }
            for (i in 0 until (p * p * 1800).toInt()) petal((nz(i, 62) - .5f) * 13, 2 + nz(i, 61) * 18, .022f, i % 3)
            for (sp in spots) if (sp.z >= 14) tree(sp, false)
        }
        blit(still)
        c.save(); crop()
        for (sp in spots) if (sp.z < 14) tree(sp, true)
        for (i in 0 until (10 + p * 50).toInt()) {
            val z = 3 + nz(i, 81) * 10; val k = f / z; val fall = .22f + nz(i, 84) * .3f
            val x = mod(nz(i, 82) * 18 + t * (.35f + nz(i, 86) * .3f), 18f) - 9 + sin(t * 1.1f + i) * .25f
            val y = mod(nz(i, 83) * 5 - t * fall, 5f); val s = at(x + gust(x) * .5f, y, z, hz, f)
            val ang = t * (.8f + nz(i, 85) * 1.6f) + i; val rad = (.028f + .014f * nz(i, 87)) * k; val flip = .25f + .75f * abs(sin(ang * 1.7f))
            c.save(); c.rotate(ang * 57.3f, s[0], s[1]); oval(s[0], s[1], rad, rad * .65f * flip, a(petals[i % 3], .95f * (1 - smooth(9f, 13f, z)) * smooth(0f, .3f, y))); c.restore()
        }
        c.restore()
        if (e.night > 0) box(0f, 0f, w, h, a(rgb(8, 12, 34), e.night * .12f))
        return e.night < .45f
    }

    // ---- pine forest ----
    private val firs = HashMap<Long, Bitmap>()
    private var firKey = ""
    private fun fir(v: Int, col: Int) = firs.getOrPut(col.toLong() * 8 + v) {
        val b = Bitmap.createBitmap(300, 640, Bitmap.Config.ARGB_8888); val g = Canvas(b)
        val main = c; c = g
        poly(floatArrayOf(150f, 10f, 157f + v, 640f, 143f - v, 640f), col)
        val bare = floatArrayOf(.1f, .28f, .06f, .4f, .16f)[v]; val wide = floatArrayOf(125f, 95f, 142f, 80f, 112f)[v]
        for (i in 0 until 90) {
            val u = i / 90f; val y = 25 + u * 590 * (1 - bare); val s = if (i % 2 == 1) 1 else -1
            val len = (12 + wide * u.pow(.8f)) * (.45f + .65f * nz(i, v + 401)); val droop = len * (.18f + .2f * nz(v, i))
            path.reset(); path.moveTo(150f, y); path.quadTo(150 + s * len * .5f, y + droop * 1.2f, 150 + s * len, y + droop * .6f)
            g.drawPath(path, line(col, 2f))
            for (j in 1..9) {
                val q = j / 9f; val x = 150 + s * len * q; val yy = y + droop * (2.4f * q * (1 - q) + .6f * q * q); val n = (1 - q * .7f) * (5 + 9 * u)
                g.save(); g.rotate((s * .45f + nz(i, j) - .5f) * 57.3f, x, yy + n * .35f); oval(x, yy + n * .35f, n * 1.1f, n * .55f, col); g.restore()
            }
        }
        c = main; b
    }

    private fun pines(t: Float, time01: Float, clock: Boolean): Boolean {
        val e = env(time01, clock); val hz = h * .58f
        val fog = mix(e.low, rgb(165, 188, 182), .45f * (1 - e.night))
        fun tone(r0: Int, g0: Int, b0: Int, haze: Float) = mix(e.lit(rgb(r0, g0, b0)), fog, haze)
        fun ground(x: Float, d: Float) = hz + h * d + (wob(x / w * 5, (d * 90).toInt()) - .5f) * h * .07f
        fun hill(d: Float, col: Int) {
            path.reset(); path.moveTo(0f, h)
            for (i in 0..40) path.lineTo(w * i / 40, ground(w * i / 40, d))
            path.lineTo(w, h); path.close(); c.drawPath(path, fill(col))
        }
        fun tree(i: Int, n: Int, d: Float, size: Float, col: Int, clear: Float, sway: Boolean) {
            var u = nz(i, n + 171); if (abs(u - .5f) < clear) u += if (u < .5f) -clear else clear
            val x = u * w; val th = h * size * (.45f + .9f * nz(i, n + 172).pow(1.5f)); val y = ground(x, d) + h * .03f * nz(i, n + 173)
            val tw = th * .47f * (.8f + .4f * nz(n, i))
            c.save(); c.translate(x, y)
            if (sway) c.rotate((sin(t * .8f + i * 1.7f - x * .004f) * .012f + sin(t * .23f - x * .002f) * .008f) * 57.3f)
            val shape = fir(floor(nz(i, n + 174) * 5).toInt(), col) // built first: building it uses rect
            rect.set(-tw / 2, -th, tw / 2, 0f); c.drawBitmap(shape, null, rect, fill(Color.BLACK))
            c.restore()
        }
        if (firKey != e.key) { firKey = e.key; firs.clear() }
        blit(layer("pineFar", e.key) {
            sky(e, clock, hz)
            hill(-.06f, tone(60, 90, 88, .65f)); for (i in 0 until 110) tree(i, 1, -.04f, .13f, tone(52, 84, 80, .55f), 0f, false)
            hill(.02f, tone(44, 74, 62, .45f)); for (i in 0 until 60) tree(i, 2, .02f, .24f, tone(36, 66, 58, .34f), .03f, false)
            hill(.09f, tone(52, 76, 48, .14f))
            val f = max(w, h) * .55f
            turf(e, hz + h * .02f, f) { 1e6f }; blades(e, hz + h * .02f, f) { 1e6f }
        })
        mist(hz + h * .06f, h * .07f, fog, .45f, t, 191)
        for (i in 0 until 22) tree(i, 3, .14f, .4f, tone(24, 52, 42, .12f), .17f, true)
        mist(hz + h * .2f, h * .05f, fog, .28f, -t, 201)
        for (i in 0 until 9) tree(i, 4, .4f, .72f, tone(10, 30, 26, 0f), .3f, true)
        if (e.night < .5f) {
            val bx = mod(t * 38, w * 1.8f) - w * .2f
            for (i in 0 until 5) {
                val x = bx - i * 26 - nz(i, 205) * 14; val y = h * .2f + i % 3 * 16 + sin(t + i) * 6; val flap = sin(t * 7 + i) * 5
                path.reset(); path.moveTo(x - 8, y - flap); path.quadTo(x - 3, y - 4, x, y); path.quadTo(x + 3, y - 4, x + 8, y - flap)
                c.drawPath(path, line(tone(30, 40, 45, .2f), 2f))
            }
        }
        fireflies(t, e.night)
        return e.night < .3f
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
