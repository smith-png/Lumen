package com.example.timer

import android.graphics.*
import com.example.timer.RainArt.Companion.lit
import com.example.timer.RainArt.Companion.mix
import com.example.timer.RainArt.Companion.smooth
import java.util.concurrent.Executors
import kotlin.math.*

/** Pine forest and cherry blossom: scenery is painted rarely off the UI thread; frames only move a few sprites. */
internal class ParkArt(private val cherry: Boolean) {
    private class Sprite(val bmp: Bitmap, val x: Float, val y: Float, val w: Float, val h: Float, val phase: Float)
    private class Frame(val key: String, val back: Bitmap, val sprites: List<Sprite>, val light: Int, val low: Int, val night: Float)
    private class Tree(val wood: Bitmap, val crown: Bitmap)

    @Volatile private var ready: Frame? = null
    @Volatile private var pending = ""
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()

    fun draw(c: Canvas, w: Float, h: Float, scale: Float, t: Float, p: Float, clock: Boolean, sync: Boolean): Boolean {
        val q = (p * 16).roundToInt() / 16f
        val key = "$clock $q ${w.toInt()}x${h.toInt()}"
        if (ready?.key != key && pending != key) {
            pending = key
            if (sync) ready = ParkArt(cherry).build(key, w, h, scale, q, clock)
            else painter.execute { if (pending == key) ready = ParkArt(cherry).build(key, w, h, scale, q, clock) }
        }
        val f = ready
        if (f == null) { c.drawColor(Color.rgb(24, 38, 40)); return false }
        rect.set(0f, 0f, w, h)
        paint.colorFilter = null; paint.alpha = 255
        c.drawBitmap(f.back, null, rect, paint)

        if (!cherry) mist(c, w, h, h * .66f, h * .07f, mix(f.low, Color.rgb(165, 188, 182), .4f), t)
        paint.color = Color.BLACK
        paint.colorFilter = if (cherry) LightingColorFilter(f.light, 0) else null
        for (s in f.sprites) {
            val gust = (.5f + .5f * sin(t * .55f - s.x / w * 6f)).pow(3)
            val angle = if (cherry) gust * .7f else sin(t * .8f + s.phase) * .7f + sin(t * .23f + s.phase) * .45f
            c.save()
            c.rotate(angle, s.x + s.w / 2, s.y + s.h * if (cherry) .8f else 1f)
            rect.set(s.x, s.y, s.x + s.w, s.y + s.h)
            c.drawBitmap(s.bmp, null, rect, paint)
            c.restore()
        }
        paint.colorFilter = null
        if (cherry) {
            for (i in 0 until (10 + p * 30).toInt()) {
                val x = ((noise(i, 82) + t * (.02f + noise(i, 86) * .02f)) % 1f) * w + sin(t * 1.1f + i) * 8f
                val y = h * .2f + ((noise(i, 83) + t * (.03f + noise(i, 84) * .04f)) % 1f) * h * .8f
                val r = 2.5f + noise(i, 87) * 4f
                paint.color = lit(petals[i % 3], f.light)
                c.save(); c.rotate((t * 60f + i * 40f) % 360f, x, y)
                rect.set(x - r, y - r * .6f * (.3f + .7f * abs(sin(t * 2 + i))), x + r, y + r * .6f)
                c.drawOval(rect, paint); c.restore()
            }
        } else {
            mist(c, w, h, h * .8f, h * .05f, mix(f.low, Color.rgb(165, 188, 182), .4f), -t)
            for (i in 0 until 28) {
                val a = f.night * (.5f + .5f * sin(t * 1.7f + i * 3))
                if (a <= .05f) continue
                val x = w * noise(i, 211) + sin(t * .4f + i) * 24f
                val y = h * (.6f + .35f * noise(i, 212)) + cos(t * .5f + i * 2) * 14f
                paint.color = Color.argb((a * 90).toInt(), 220, 255, 140); c.drawCircle(x, y, 7f, paint)
                paint.color = Color.argb((a * 255).toInt(), 240, 255, 180); c.drawCircle(x, y, 1.6f, paint)
            }
        }
        return f.night < if (cherry) .45f else .3f
    }

    private fun mist(c: Canvas, w: Float, h: Float, y: Float, tall: Float, col: Int, t: Float) {
        if (glow == null) glow = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawCircle(64f, 64f, 64f, Paint().apply { shader = RadialGradient(64f, 64f, 64f, Color.WHITE, 0x00FFFFFF, Shader.TileMode.CLAMP) })
        }
        paint.color = Color.BLACK; paint.alpha = 100; paint.colorFilter = LightingColorFilter(col, 0)
        for (i in 0 until 5) {
            val half = w * (.28f + .2f * noise(i, 191))
            val span = w + 2 * half
            val x = ((noise(191, i) * span + t * (5 + i * 2)) % span + span) % span - half
            rect.set(x - half, y - tall, x + half, y + tall)
            c.drawBitmap(glow!!, null, rect, paint)
        }
        paint.colorFilter = null; paint.alpha = 255
    }

    private fun build(key: String, w: Float, h: Float, scale: Float, p: Float, clock: Boolean): Frame {
        val at = if (clock) floatArrayOf(0f, .21f, .27f, .4f, .66f, .76f, .84f, 1f) else floatArrayOf(0f, .45f, .75f, 1f)
        fun pick(v: IntArray): Int {
            var i = 0; while (i < at.size - 2 && p > at[i + 1]) i++
            return mix(v[i], v[i + 1], ((p - at[i]) / (at[i + 1] - at[i])).coerceIn(0f, 1f))
        }
        val top = pick(if (clock) RainArt.dayTop else RainArt.timerTop)
        val low = pick(if (clock) RainArt.dayLow else RainArt.timerLow)
        val light = pick(if (clock) RainArt.dayLight else RainArt.timerLight)
        val land = pick(if (clock) dayLand else timerLand)
        val night = if (clock) 1 - smooth(.21f, .3f, p) * (1 - smooth(.73f, .84f, p)) else smooth(.65f, .95f, p)
        val back = Bitmap.createBitmap(max(1, (w * scale * .75f).toInt()), max(1, (h * scale * .75f).toInt()), Bitmap.Config.ARGB_8888)
        val c = Canvas(back); c.scale(scale * .75f, scale * .75f)
        val horizon = h * if (cherry) .52f else .58f
        val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        fill.shader = LinearGradient(0f, 0f, 0f, horizon, top, low, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, fill); fill.shader = null
        for (i in 0 until 100) {
            fill.color = Color.argb((255 * night * (.25f + .6f * noise(i, 103))).toInt(), 235, 238, 255)
            c.drawCircle(noise(i, 101) * w, noise(i, 102) * horizon * .7f, .9f, fill)
        }
        val arc = if (clock) (p + .75f) % .5f * 2 else p
        val orb = if (clock && night > .5f) Color.rgb(238, 238, 228) else mix(Color.rgb(255, 244, 214), Color.rgb(255, 165, 115), smooth(.45f, .9f, arc))
        if (clock || p < .85f) {
            val x = w * (.12f + .76f * arc); val y = horizon - sin(PI.toFloat() * (.08f + .84f * arc)) * horizon * .75f
            val rad = min(w, h) * .3f
            fill.shader = RadialGradient(x, y, rad, (orb and 0xFFFFFF) or 0x66000000, orb and 0xFFFFFF, Shader.TileMode.CLAMP)
            c.drawCircle(x, y, rad, fill); fill.shader = null
            fill.color = orb; c.drawCircle(x, y, min(w, h) * .03f, fill)
        }
        val path = Path()
        fun ridge(color: Int, y: (Float) -> Float) {
            path.rewind(); path.moveTo(0f, h)
            for (i in 0..40) path.lineTo(w * i / 40, y(w * i / 40))
            path.lineTo(w, h); path.close(); fill.color = color; c.drawPath(path, fill)
        }
        fun grass(from: Float, count: Int) {
            fill.style = Paint.Style.STROKE; fill.strokeCap = Paint.Cap.ROUND
            val greens = intArrayOf(Color.rgb(64, 88, 44), Color.rgb(88, 112, 54), Color.rgb(118, 140, 66), Color.rgb(156, 164, 90))
            for (i in 0 until count) {
                val d = (i / count.toFloat()).pow(1.6f) // small and dense far away, large up close
                val x = noise(i, 53) * w; val y = from + (h - from) * d + noise(i, 54) * 6f
                val len = 3f + d * h * .07f
                fill.color = lit(greens[(noise(i, 55) * 4).toInt().coerceAtMost(3)], light); fill.strokeWidth = .6f + d * 1.6f
                for (j in 0 until 4) {
                    val bx = x + (noise(i, j) - .5f) * len; val lean = (noise(i, j + 9) - .5f) * len
                    path.rewind(); path.moveTo(bx, y); path.quadTo(bx + lean * .2f, y - len * .8f, bx + lean, y - len * (.6f + .5f * noise(j, i)))
                    c.drawPath(path, fill)
                }
            }
            fill.style = Paint.Style.FILL
        }
        val sprites = ArrayList<Sprite>()
        if (!cherry) {
            val fog = mix(low, Color.rgb(165, 188, 182), .45f * (1 - night))
            fun tone(r: Int, g: Int, b: Int, haze: Float) = mix(lit(Color.rgb(r, g, b), light), fog, haze)
            fun ground(x: Float, d: Float): Float {
                val u = x / w * 5; val i = floor(u).toInt(); val s = (d * 90).toInt(); val k = u - i
                return horizon + h * d + (noise(i, s) + (noise(i + 1, s) - noise(i, s)) * k * k * (3 - 2 * k) - .5f) * h * .07f
            }
            val firs = firShapes ?: Array(5) { fir(it) }.also { firShapes = it }
            fun trees(n: Int, count: Int, d: Float, size: Float, color: Int, clear: Float, live: Boolean) {
                val tint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = LightingColorFilter(color, 0) }
                for (i in 0 until count) {
                    var u = noise(i, n + 171); if (abs(u - .5f) < clear) u += if (u < .5f) -clear else clear
                    val x = u * w; val th = h * size * (.45f + .9f * noise(i, n + 172).pow(1.5f))
                    val y = ground(x, d) + h * .03f * noise(i, n + 173); val tw = th * .47f * (.8f + .4f * noise(n, i))
                    val bmp = firs[(noise(i, n + 174) * 5).toInt().coerceAtMost(4)]
                    if (live) {
                        val own = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
                        Canvas(own).drawBitmap(bmp, 0f, 0f, tint)
                        sprites += Sprite(own, x - tw / 2, y - th, tw, th, i * 1.7f)
                    } else c.drawBitmap(bmp, null, RectF(x - tw / 2, y - th, x + tw / 2, y), tint)
                }
            }
            ridge(tone(60, 90, 88, .65f)) { ground(it, -.06f) }; trees(1, 110, -.04f, .13f, tone(52, 84, 80, .55f), 0f, false)
            ridge(tone(44, 74, 62, .45f)) { ground(it, .02f) }; trees(2, 60, .02f, .24f, tone(36, 66, 58, .34f), .03f, false)
            ridge(tone(52, 76, 48, .14f)) { ground(it, .09f) }
            grass(horizon + h * .1f, 2600)
            trees(3, 22, .14f, .4f, tone(24, 52, 42, .12f), .17f, false)
            trees(4, 9, .4f, .72f, tone(10, 30, 26, 0f), .3f, true)
        } else {
            val park = treeShapes ?: Array(4) { blossomTree(it) }.also { treeShapes = it }
            ridge(mix(lit(Color.rgb(104, 122, 140), light), low, .55f)) { horizon - h * (.07f + .04f * sin(it / w * 7f)) }
            ridge(mix(lit(land, light), low, .55f)) { horizon }
            fill.shader = LinearGradient(0f, horizon, 0f, h, mix(lit(land, light), low, .55f), lit(land, light), Shader.TileMode.CLAMP)
            c.drawRect(0f, horizon, w, h, fill); fill.shader = null
            path.rewind(); path.moveTo(w * .49f, horizon); path.cubicTo(w * .6f, h * .65f, w * .25f, h * .75f, w * .2f, h)
            path.lineTo(w * .8f, h); path.cubicTo(w * .6f, h * .75f, w * .66f, h * .65f, w * .51f, horizon); path.close()
            fill.color = lit(Color.rgb(186, 170, 152), light); c.drawPath(path, fill)
            grass(horizon, 2200)
            val tint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = LightingColorFilter(light, 0) }
            for (n in 16 downTo 2) {
                val z = n * 1.7f; val k = max(w, h) * .55f / z
                val side = if (n % 2 == 1) 1 else -1
                val x = w / 2 + side * (3.3f + noise(n, 71) * if (noise(n, 72) > .55f) 6.5f else 1.6f) * k
                val base = horizon + 2.2f * k; val s = k * 8 * (.8f + noise(n, 74) * .35f)
                if (x + s / 2 < 0 || x - s / 2 > w) continue
                fill.color = Color.argb(70, 6, 16, 14); c.drawOval(x - s * .32f, base - s * .05f, x + s * .32f, base + s * .05f, fill)
                for (i in 0 until (p * 260).toInt()) { // petals gather under each tree as time passes
                    val a = noise(i, n) * 6.283f; val d = noise(n, i).pow(.6f) * s * .36f
                    val px = x + cos(a) * d; val py = base + sin(a) * d * .18f; val r = max(.8f, .03f * k)
                    fill.color = lit(petals[i % 3], light); c.drawOval(px - r, py - r * .45f, px + r, py + r * .45f, fill)
                }
                val tree = park[(noise(n, 73) * 4).toInt().coerceAtMost(3)]
                val box = RectF(x - s / 2, base - s * .98f, x + s / 2, base + s * .02f)
                c.drawBitmap(tree.wood, null, box, tint)
                if (z < 14) sprites += Sprite(tree.crown, box.left, box.top, s, s, n.toFloat())
                else c.drawBitmap(tree.crown, null, box, tint)
            }
        }
        return Frame(key, back, sprites, light, low, night)
    }

    /** White fir, tinted when drawn. */
    private fun fir(v: Int): Bitmap {
        val b = Bitmap.createBitmap(300, 640, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = 2f }
        val path = Path().apply { moveTo(150f, 10f); lineTo(157f + v, 640f); lineTo(143f - v, 640f); close() }
        c.drawPath(path, ink)
        val bare = floatArrayOf(.1f, .28f, .06f, .4f, .16f)[v]; val wide = intArrayOf(125, 95, 142, 80, 112)[v]
        for (i in 0 until 90) {
            val u = i / 90f; val y = 25 + u * 590 * (1 - bare); val s = if (i % 2 == 1) 1f else -1f
            val len = (12 + wide * u.pow(.8f)) * (.45f + .65f * noise(i, v + 401)); val droop = len * (.18f + .2f * noise(v, i))
            path.rewind(); path.moveTo(150f, y); path.quadTo(150 + s * len * .5f, y + droop * 1.2f, 150 + s * len, y + droop * .6f)
            ink.style = Paint.Style.STROKE; c.drawPath(path, ink); ink.style = Paint.Style.FILL
            for (j in 1..9) {
                val q = j / 9f; val x = 150 + s * len * q; val yy = y + droop * (2.4f * q * (1 - q) + .6f * q * q)
                val n = (1 - q * .7f) * (5 + 9 * u)
                c.save(); c.rotate((s * .45f + noise(i, j) - .5f) * 57.3f, x, yy + n * .35f)
                c.drawOval(x - n * 1.1f, yy - n * .2f, x + n * 1.1f, yy + n * .9f, ink); c.restore()
            }
        }
        return b
    }

    private fun blossomTree(v: Int): Tree {
        fun layer() = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val wood = layer(); val crown = layer()
        val w = Canvas(wood).apply { scale(.5f, .5f) }; val g = Canvas(crown).apply { scale(.5f, .5f) }
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(70, 52, 58) }
        var seed = 0
        fun rnd() = noise(++seed, v * 17 + 3)
        val tips = ArrayList<PointF>()
        fun limb(x: Float, y: Float, a0: Float, a1: Float, len: Float, w0: Float, depth: Int) {
            val cx = x + cos(a0) * len * .5f; val cy = y + sin(a0) * len * .5f
            val ex = cx + cos(a1) * len * .5f; val ey = cy + sin(a1) * len * .5f
            val w1 = w0 * if (depth == 5) .3f else .64f
            val n = ceil(len / 2).toInt()
            for (i in 0..n) {
                val u = i / n.toFloat(); val m = 1 - u
                w.drawCircle(m * m * x + 2 * m * u * cx + u * u * ex, m * m * y + 2 * m * u * cy + u * u * ey, max(.7f, (w0 + (w1 - w0) * u) / 2), ink)
            }
            if (depth >= 2) { tips += PointF(cx, cy); tips += PointF(ex, ey) }
            if (depth == 5) return
            val kids = if (depth == 0) 3 else 2
            for (i in 0 until kids) {
                var na = a1 + (i - (kids - 1) / 2f) * (if (depth == 0) .9f else .8f) + (rnd() - .5f) * .4f
                na += (-1.5708f - na) * if (depth < 2) .12f else -.08f
                limb(ex, ey, a1 + (na - a1) * .35f, na, len * (.72f + rnd() * .16f), w1 * if (i == 0) 1f else .85f, depth + 1)
            }
        }
        limb(512f, 1004f, -1.5708f, -1.5708f + (rnd() - .5f) * .2f, 195f, 59f, 0)
        val tones = RainArt.hex("a86b80 c98fa1 e2b3bf efd0d6 fbeaec fffaf8")
        val lift = floatArrayOf(14f, 0f, -12f); val counts = intArrayOf(14, 20, 12)
        for (pass in 0..2) for (tip in tips) for (j in 0 until counts[pass]) {
            val a = rnd() * 6.283f; val d = sqrt(rnd()) * 48
            val x = tip.x + cos(a) * d * 1.15f; val y = tip.y + sin(a) * d * .8f + lift[pass]
            ink.color = tones[(pass * 2 + (rnd() * 2.4f).toInt() - if (y > 563) 1 else 0).coerceIn(0, 5)]
            ink.alpha = (140 + rnd() * 115).toInt()
            val rx = 2 + rnd() * 3.4f; val ry = 1.6f + rnd() * 2.4f
            g.drawOval(x - rx, y - ry, x + rx, y + ry, ink)
        }
        return Tree(wood, crown)
    }

    private companion object {
        val painter = Executors.newSingleThreadExecutor { Thread(it, "park-art").apply { isDaemon = true } }
        @Volatile var firShapes: Array<Bitmap>? = null
        @Volatile var treeShapes: Array<Tree>? = null
        var glow: Bitmap? = null // UI thread only
        val petals = RainArt.hex("fae2e6 ecbeca d79bae")
        val timerLand = RainArt.hex("7f9262 7c8c5a 5d6148 1c2a30")
        val dayLand = RainArt.hex("132025 232f33 5f6e50 7f9262 7c8c5a 5d6148 1f2c31 132025")
    }
}
