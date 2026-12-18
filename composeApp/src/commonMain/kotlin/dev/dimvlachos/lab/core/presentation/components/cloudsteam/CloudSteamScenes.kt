package dev.dimvlachos.lab.core.presentation.components.cloudsteam

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.TAU
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal class PaintedScene(val image: ImageBitmap, val pixels: IntArray, val px: Int)

internal object CloudSteamScenes {
    val Kinds =
        listOf(
            "mesa",
            "lighthouse",
            "wheat",
            "lake",
            "beach",
            "maples",
            "city",
            "redwoods",
            "coast",
            "cabin",
            "canyon",
            "harbor",
        )

    val Order =
        intArrayOf(0, 3, 1, 5, 4, 2, 7, 9, 8, 6, 10, 11, 2, 0, 5, 3, 11, 4, 9, 1, 6, 10, 7, 8)

    fun parkMiller(seed: Int): () -> Double {
        var s = seed.toLong() % 2147483647L
        if (s <= 0) s += 2147483646L
        return {
            s = s * 16807L % 2147483647L
            s / 2147483647.0
        }
    }

    fun paint(kind: Int, seed: Int, size: Float, scale: Float): PaintedScene {
        val px = (size * scale).roundToInt().coerceAtLeast(1)
        val c = Canvas2D.create(px, px)
        c.scale(scale, scale)
        paint(c, size, size, kind, seed, px)
        val pixels = IntArray(px * px)
        c.bitmap.readPixels(pixels)
        return PaintedScene(c.bitmap, pixels, px)
    }

    fun painted(kind: Int, seed: Int, size: Float, scale: Float): IntArray =
        paint(kind, seed, size, scale).pixels

    // The photo's three most telling colours, as 0xRRGGBB: saturated, mid-light, and at least 35°
    // apart in hue.
    fun pickColors(pixels: IntArray, px: Int): IntArray {
        class Cand(val c: Int, val h: Double, val sc: Double)
        val cand = ArrayList<Cand>()
        var y = 2
        while (y < px) {
            var x = 2
            while (x < px) {
                val p = pixels[y * px + x]
                val rgb = p and 0xFFFFFF
                val r = (p shr 16 and 255) / 255.0
                val g = (p shr 8 and 255) / 255.0
                val b = (p and 255) / 255.0
                val mx = max(r, max(g, b))
                val mn = min(r, min(g, b))
                val l = (mx + mn) / 2
                val dd = mx - mn
                if (dd < .02) {
                    cand += Cand(rgb, 0.0, .05)
                } else {
                    val sat = dd / (1 - abs(2 * l - 1) + 1e-6)
                    var hh =
                        when (mx) {
                            r -> ((g - b) / dd) % 6
                            g -> (b - r) / dd + 2
                            else -> (r - g) / dd + 4
                        }
                    hh *= 60
                    if (hh < 0) hh += 360
                    cand += Cand(rgb, hh, sat * (1 - abs(l - .58) * 1.4))
                }
                x += 4
            }
            y += 4
        }
        cand.sortByDescending { it.sc }
        val out = ArrayList<Cand>()
        for (c in cand) {
            if (out.all { min(abs(it.h - c.h), 360 - abs(it.h - c.h)) > 35 }) out += c
            if (out.size == 3) break
        }
        while (out.size < 3) out += cand.getOrNull(out.size * 7) ?: cand[0]
        return IntArray(3) { out[it].c }
    }

    private fun paint(c: Canvas2D, w: Float, h: Float, kind: Int, seed: Int, cw: Int) {
        val r = parkMiller(seed * 97 + 13)
        fun rf() = r().toFloat()
        fun rr(a: Float, b: Float) = a + (b - a) * rf()
        fun sky(stops: List<String>, y1: Float = h) {
            val g = c.createLinearGradient(0f, 0f, 0f, y1)
            stops.forEachIndexed { i, s -> g.addColorStop(i / (stops.size - 1f), s) }
            c.fillStyle = g
            c.fillRect(0f, 0f, w, y1)
        }
        fun ridge(y: Float, amp: Float, col: String, rough: Float = 6f, flat: Boolean = false) {
            c.fillStyle = col
            c.beginPath()
            c.moveTo(0f, h)
            var x = 0f
            while (x <= w + 4) {
                var yy = y + sin(x / w * rough + seed) * amp * .5f + (rf() - .5f) * amp * .5f
                if (flat && x > w * .3f && x < w * .7f) yy = y - amp
                c.lineTo(x, yy)
                x += w / 24
            }
            c.lineTo(w, h)
            c.fill()
        }
        fun blob(x: Float, y: Float, rad: Float, col: String) {
            c.fillStyle = col
            c.beginPath()
            c.arc(x, y, rad, 0f, TAU)
            c.fill()
        }
        fun pine(x: Float, base: Float, ht: Float, col: String) {
            c.fillStyle = col
            c.beginPath()
            c.moveTo(x, base - ht)
            c.lineTo(x - ht * .22f, base)
            c.lineTo(x + ht * .22f, base)
            c.fill()
        }
        fun cloudsW(n: Int, y0: Float, y1: Float, a: Float) {
            repeat(n) {
                val x = rr(0f, w)
                val y = rr(y0, y1)
                val s = rr(.06f, .12f) * w
                for (k in 0 until 4) {
                    blob(
                        x + (k - 1.5f) * s * .7f,
                        y + sin(k * 2f) * s * .2f,
                        s * rr(.5f, .8f),
                        "rgba(255,255,255,$a)",
                    )
                }
            }
        }
        fun band(y0: Float, y1: Float, top: String, bottom: String) {
            val g = c.createLinearGradient(0f, y0, 0f, y1)
            g.addColorStop(0f, top)
            g.addColorStop(1f, bottom)
            c.fillStyle = g
        }
        when (Kinds[kind]) {
            "mesa" -> {
                sky(listOf("#f4b86a", "#f6c98a", "#ea8f6c"), h * .7f)
                blob(w * rr(.3f, .7f), h * .5f, w * .1f, "rgba(255,240,200,.85)")
                ridge(h * .62f, h * .1f, "#c0674a", 5f)
                ridge(h * .72f, h * .16f, "#8a3a26", 3f, flat = true)
                c.fillStyle = "#a8522f"
                c.fillRect(0f, h * .86f, w, h * .14f)
            }
            "lighthouse" -> {
                sky(listOf("#7fb6de", "#cfe6f4"), h * .6f)
                cloudsW(2, h * .1f, h * .3f, .7f)
                c.fillStyle = "#2f6f9a"
                c.fillRect(0f, h * .55f, w, h * .45f)
                ridge(h * .74f, h * .14f, "#3a3633", 4f)
                val x = w * rr(.55f, .7f)
                c.fillStyle = "#f4f1ea"
                c.beginPath()
                c.moveTo(x - w * .04f, h * .7f)
                c.lineTo(x - w * .025f, h * .3f)
                c.lineTo(x + w * .025f, h * .3f)
                c.lineTo(x + w * .04f, h * .7f)
                c.fill()
                c.fillStyle = "#c23b2e"
                c.fillRect(x - w * .035f, h * .24f, w * .07f, h * .07f)
                c.fillStyle = "#2b2b2b"
                c.fillRect(x - w * .045f, h * .3f, w * .09f, h * .015f)
                repeat(18) {
                    c.fillStyle = "rgba(255,255,255,.5)"
                    c.fillRect(rr(0f, w), rr(h * .56f, h * .7f), rr(3f, 9f), 1f)
                }
            }
            "wheat" -> {
                sky(listOf("#4f92d0", "#a9d1f0"), h * .58f)
                cloudsW(3, h * .08f, h * .35f, .85f)
                band(h * .55f, h, "#e6bf55", "#b07d27")
                c.fillRect(0f, h * .55f, w, h * .45f)
                c.strokeStyle = "rgba(140,90,20,.35)"
                c.lineWidth = 1f
                for (i in 0 until 10) {
                    c.beginPath()
                    c.moveTo(w * .5f, h * .55f)
                    c.lineTo(-w + i * w * .35f, h)
                    c.stroke()
                }
                val x = w * rr(.15f, .3f)
                c.fillStyle = "#a2322a"
                c.fillRect(x, h * .47f, w * .12f, h * .09f)
                c.beginPath()
                c.moveTo(x - w * .01f, h * .47f)
                c.lineTo(x + w * .06f, h * .41f)
                c.lineTo(x + w * .13f, h * .47f)
                c.fill()
            }
            "lake" -> {
                sky(listOf("#9cc8e6", "#e2eef6"), h * .55f)
                ridge(h * .45f, h * .3f, "#6e7d8e", 4f)
                c.fillStyle = "rgba(255,255,255,.9)"
                repeat(4) {
                    val x = rr(.1f, .9f) * w
                    c.beginPath()
                    c.moveTo(x, h * .22f)
                    c.lineTo(x - w * .06f, h * .32f)
                    c.lineTo(x + w * .06f, h * .32f)
                    c.fill()
                }
                band(h * .55f, h, "#3f9fae", "#1f6070")
                c.fillRect(0f, h * .55f, w, h * .45f)
                for (i in 0 until 16) pine(
                    i * w / 15 + rr(-3f, 3f),
                    h * .58f,
                    rr(.1f, .2f) * h,
                    "#1f3d2c",
                )
            }
            "beach" -> {
                sky(listOf("#6cc0e6", "#cbeaf5"), h * .5f)
                band(h * .45f, h * .72f, "#1f9fb5", "#7fd8d2")
                c.fillRect(0f, h * .45f, w, h * .3f)
                c.fillStyle = "#efd7a6"
                c.beginPath()
                c.moveTo(0f, h * .72f)
                c.quadraticCurveTo(w * .5f, h * .66f, w, h * .74f)
                c.lineTo(w, h)
                c.lineTo(0f, h)
                c.fill()
                c.strokeStyle = "rgba(255,255,255,.8)"
                c.lineWidth = 1.5f
                c.beginPath()
                c.moveTo(0f, h * .72f)
                c.quadraticCurveTo(w * .5f, h * .655f, w, h * .735f)
                c.stroke()
                val x = w * rr(.7f, .85f)
                c.strokeStyle = "#4a3a28"
                c.lineWidth = w * .025f
                c.beginPath()
                c.moveTo(x, h * .9f)
                c.quadraticCurveTo(x - w * .05f, h * .5f, x - w * .12f, h * .28f)
                c.stroke()
                c.strokeStyle = "#2f5a2a"
                c.lineWidth = w * .02f
                for (k in 0 until 6) {
                    val a = -2.6f + k * .55f
                    c.beginPath()
                    c.moveTo(x - w * .12f, h * .28f)
                    c.quadraticCurveTo(
                        x - w * .12f + cos(a) * w * .14f,
                        h * .28f + sin(a) * h * .1f - h * .04f,
                        x - w * .12f + cos(a) * w * .22f,
                        h * .28f + sin(a) * h * .14f + h * .06f,
                    )
                    c.stroke()
                }
            }
            "maples" -> {
                sky(listOf("#dfe8ee", "#f3efe6"), h * .5f)
                ridge(h * .6f, h * .1f, "#7a8f45", 3f)
                c.fillStyle = "#6b7d3a"
                c.fillRect(0f, h * .7f, w, h * .3f)
                val x = w * rr(.4f, .6f)
                c.fillStyle = "#f7f5f0"
                c.fillRect(x - w * .04f, h * .44f, w * .08f, h * .16f)
                c.beginPath()
                c.moveTo(x, h * .28f)
                c.lineTo(x - w * .02f, h * .44f)
                c.lineTo(x + w * .02f, h * .44f)
                c.fill()
                val leaves = listOf("#d9542b", "#e8892f", "#f0b43a", "#b23a24", "#c96a2a")
                for (i in 0 until 26) {
                    val bx = rr(0f, w)
                    val by = rr(h * .48f, h * .78f)
                    blob(bx, by, rr(.06f, .12f) * w, leaves[i % 5])
                }
            }
            "city" -> {
                sky(listOf("#0f1e3a", "#2b416e", "#5a5f8f"), h)
                blob(w * rr(.7f, .85f), h * .18f, w * .05f, "#f3ead2")
                for (i in 0 until 11) {
                    val bw = rr(.07f, .13f) * w
                    val x = i * w / 10 - bw * .3f
                    val bh = rr(.25f, .6f) * h
                    c.fillStyle = if (i % 2 == 1) "#0b1426" else "#111c33"
                    c.fillRect(x, h - bh, bw, bh)
                    var yy = h - bh + 4
                    while (yy < h - 3) {
                        var xx = x + 2
                        while (xx < x + bw - 2) {
                            if (r() < .32) {
                                c.fillStyle = if (r() < .7) "#f4c96b" else "#f6e3a8"
                                c.fillRect(xx, yy, 1.6f, 2f)
                            }
                            xx += 4
                        }
                        yy += 5
                    }
                }
                c.fillStyle = "rgba(244,201,107,.18)"
                c.fillRect(0f, h * .9f, w, h * .1f)
            }
            "redwoods" -> {
                val g = c.createLinearGradient(0f, 0f, w, h)
                g.addColorStop(0f, "#b9d39a")
                g.addColorStop(.5f, "#4f7a46")
                g.addColorStop(1f, "#1f3a26")
                c.fillStyle = g
                c.fillRect(0f, 0f, w, h)
                repeat(4) {
                    c.fillStyle = "rgba(255,244,205,.16)"
                    c.beginPath()
                    val x = rr(0f, w)
                    c.moveTo(x, 0f)
                    c.lineTo(x + w * .15f, 0f)
                    c.lineTo(x + w * .45f, h)
                    c.lineTo(x + w * .3f, h)
                    c.fill()
                }
                val bark = listOf("#6b3a26", "#7c4630", "#5a2f1f")
                for (i in 0 until 6) {
                    val x = rr(0f, w)
                    val tw = rr(.06f, .13f) * w
                    c.fillStyle = bark[i % 3]
                    c.fillRect(x, 0f, tw, h)
                    c.fillStyle = "rgba(255,220,180,.15)"
                    c.fillRect(x, 0f, tw * .25f, h)
                }
                c.fillStyle = "#2f5a2a"
                c.fillRect(0f, h * .88f, w, h * .12f)
            }
            "coast" -> {
                sky(listOf("#f5c27c", "#f39d6e", "#d77a72"), h * .55f)
                blob(w * .3f, h * .47f, w * .09f, "rgba(255,236,190,.9)")
                c.fillStyle = "#4c6a9c"
                c.fillRect(0f, h * .5f, w, h * .5f)
                repeat(14) {
                    c.fillStyle = "rgba(255,214,170,.55)"
                    c.fillRect(rr(w * .15f, w * .45f), rr(h * .52f, h * .75f), rr(4f, 10f), 1f)
                }
                c.fillStyle = "#5a4636"
                c.beginPath()
                c.moveTo(w * .55f, h)
                c.lineTo(w * .62f, h * .5f)
                c.lineTo(w * .8f, h * .44f)
                c.lineTo(w, h * .42f)
                c.lineTo(w, h)
                c.fill()
                c.strokeStyle = "#efe0b8"
                c.lineWidth = 1.4f
                c.setLineDash(floatArrayOf(3f, 3f))
                c.beginPath()
                c.moveTo(w * .66f, h)
                c.quadraticCurveTo(w * .75f, h * .6f, w, h * .5f)
                c.stroke()
                c.setLineDash(floatArrayOf())
            }
            "cabin" -> {
                sky(listOf("#a9bcd2", "#dbe3ec"), h * .55f)
                ridge(h * .5f, h * .12f, "#8ea0b4", 4f)
                c.fillStyle = "#f4f6f9"
                c.fillRect(0f, h * .6f, w, h * .4f)
                repeat(9) {
                    val x = rr(0f, w)
                    val base = h * rr(.62f, .8f)
                    pine(x, base, h * rr(.2f, .32f), "#203a32")
                }
                val x = w * rr(.35f, .5f)
                c.fillStyle = "#6b4530"
                c.fillRect(x, h * .62f, w * .22f, h * .14f)
                c.fillStyle = "#f4f6f9"
                c.beginPath()
                c.moveTo(x - w * .03f, h * .63f)
                c.lineTo(x + w * .11f, h * .52f)
                c.lineTo(x + w * .25f, h * .63f)
                c.fill()
                c.fillStyle = "#f6c66a"
                c.fillRect(x + w * .04f, h * .66f, w * .05f, h * .04f)
            }
            "canyon" -> {
                sky(listOf("#7ab0dc", "#d6e7f2"), h * .4f)
                ridge(h * .38f, h * .1f, "#d39a6a", 6f)
                ridge(h * .5f, h * .14f, "#c2724a", 5f)
                ridge(h * .64f, h * .16f, "#a4563a", 4f)
                ridge(h * .8f, h * .12f, "#7d3f2a", 3f)
            }
            "harbor" -> {
                sky(listOf("#f1c9a5", "#c9b7c9", "#8aa0c2"), h * .55f)
                band(h * .55f, h, "#6f86a8", "#344b6e")
                c.fillRect(0f, h * .55f, w, h * .45f)
                val hulls = listOf("#f3efe6", "#c8473a", "#2f4b6a", "#e6b84a")
                for (i in 0 until 4) {
                    val x = rr(.1f, .85f) * w
                    val y = rr(.6f, .8f) * h
                    c.fillStyle = hulls[i]
                    c.beginPath()
                    c.moveTo(x - w * .07f, y)
                    c.lineTo(x + w * .07f, y)
                    c.lineTo(x + w * .05f, y + h * .04f)
                    c.lineTo(x - w * .05f, y + h * .04f)
                    c.fill()
                    c.strokeStyle = "#3a3a3a"
                    c.lineWidth = .8f
                    c.beginPath()
                    c.moveTo(x, y)
                    c.lineTo(x, y - h * .18f)
                    c.stroke()
                }
                ridge(h * .52f, h * .06f, "#5d6b80", 5f)
            }
        }
        // Painted over in small strokes of its own colours, read once, so it reads as a painting
        // rather than vector shapes.
        val sc = cw / w
        val d = IntArray(cw * cw)
        c.bitmap.readPixels(d)
        val n = (w * h / 26).roundToInt()
        repeat(n) {
            val x = rf() * w
            val y = rf() * h
            val k = min(cw - 1, (y * sc).toInt()) * cw + min(cw - 1, (x * sc).toInt())
            val v = (rf() - .5f) * 22
            val p = d[k]
            c.strokeStyle =
                Color(
                    red = ((p shr 16 and 255) + v).toInt().coerceIn(0, 255),
                    green = ((p shr 8 and 255) + v).toInt().coerceIn(0, 255),
                    blue = ((p and 255) + v * .8f).toInt().coerceIn(0, 255),
                    alpha = 140,
                )
            c.lineWidth = .6f + rf() * (w / 90)
            val a = (rf() - .5f) * .9f
            val l = w / 40 + rf() * w / 22
            c.beginPath()
            c.moveTo(x, y)
            c.lineTo(x + cos(a) * l, y + sin(a) * l)
            c.stroke()
        }
        val g = c.createRadialGradient(w / 2, h / 2, w * .3f, w / 2, h / 2, w * .75f)
        g.addColorStop(0f, "rgba(0,0,0,0)")
        g.addColorStop(1f, "rgba(0,0,0,.14)")
        c.fillStyle = g
        c.fillRect(0f, 0f, w, h)
    }
}
