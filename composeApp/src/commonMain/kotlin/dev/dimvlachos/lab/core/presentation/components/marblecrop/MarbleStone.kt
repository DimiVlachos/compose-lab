package dev.dimvlachos.lab.core.presentation.components.marblecrop

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.ui.MarbleCropColors
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

// The prototype's own generator, so the photo paints as it did there.
internal fun parkMiller(seed: Int): () -> Double {
    var s = seed.toLong()
    return {
        s = (s * 16807L) % 2147483647L
        s / 2147483647.0
    }
}

internal object MarbleNoise {
    private val perm =
        IntArray(512).also { perm ->
            val r = parkMiller(4242)
            val p = IntArray(256) { it }
            for (i in 255 downTo 1) {
                val j = floor(r() * (i + 1)).toInt()
                val t = p[i]
                p[i] = p[j]
                p[j] = t
            }
            for (i in 0 until 512) perm[i] = p[i and 255]
        }

    fun vn(x: Double, y: Double): Double {
        val xi = floor(x).toInt()
        val yi = floor(y).toInt()
        val xf = x - xi
        val yf = y - yi
        val u = xf * xf * (3 - 2 * xf)
        val v = yf * yf * (3 - 2 * yf)
        val a = perm[(perm[xi and 255] + yi) and 255]
        val b = perm[(perm[(xi + 1) and 255] + yi) and 255]
        val c = perm[(perm[xi and 255] + yi + 1) and 255]
        val d = perm[(perm[(xi + 1) and 255] + yi + 1) and 255]
        return (a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v) / 255
    }

    fun fbm(x0: Double, y0: Double, octaves: Int): Double {
        var x = x0
        var y = y0
        var s = 0.0
        var a = .5
        var n = 0.0
        for (i in 0 until octaves) {
            s += vn(x, y) * a
            n += a
            x = x * 2.03 + 17.1
            y = y * 2.03 + 3.7
            a *= .5
        }
        return s / n
    }
}

internal class MarbleStoneArt(
    val marble: ImageBitmap,
    val rough: ImageBitmap,
    val photo: ImageBitmap,
    val scale: Float,
)

internal object MarbleStone {
    const val ShadowPad = 56f

    // No denser than the prototype's canvas: the stone is baked a pixel at a time.
    const val MaxScale = 1.5f

    // Every pixel of the stone is worked out from noise: run it off the main thread.
    suspend fun bake(
        slabW: Float,
        slabH: Float,
        photoW: Float,
        photoH: Float,
        scale: Float,
    ): MarbleStoneArt {
        val ts = scale.coerceAtMost(MaxScale)
        val tw = max(1, (slabW * ts).roundToInt())
        val th = max(1, (slabH * ts).roundToInt())
        val md = IntArray(tw * th)
        val rd = IntArray(tw * th)
        for (py in 0 until th) {
            currentCoroutineContext().ensureActive()
            for (px in 0 until tw) {
                val x = px / ts + 31.0
                val y = py / ts + 57.0
                val n = MarbleNoise.fbm(x * .011, y * .011, 4)
                val w = MarbleNoise.fbm(x * .0055 + 3.1, y * .0055 + 7.7, 3)
                val v1 = 1 - abs(sin((x * .016 + y * .009 + w * 4.2) * 3.1))
                val v2 = 1 - abs(sin((x * .006 - y * .013) * 8 + n * 7.5))
                val v3 = 1 - abs(sin((x * .021 + y * .004) * 5 + w * 9 + n * 3))
                val vein = v1.pow(12) * .85 + v2.pow(46) * .7 + v3.pow(70) * .45
                val cloud = (n - .5) * 16 + (w - .5) * 8
                val d = vein * 52
                val r = 244 + cloud - d
                val g = 242 + cloud - d * .95
                val b = 236 + cloud * .9 - d * .8
                val i = py * tw + px
                md[i] = argb(r, g, b)
                val pit = MarbleNoise.fbm(x * .33, y * .33, 2)
                val pit2 = MarbleNoise.vn(x * .33 + .9, y * .33 + .4)
                val groove = sin((x * .62 + y * .38) + MarbleNoise.fbm(x * .04, y * .04, 2) * 7) * 3
                val shade =
                    (pit2 - pit) * 26 + groove + (MarbleNoise.fbm(x * .09, y * .09, 2) - .5) * 14
                val f = .87
                rd[i] = argb(r * f + shade + 6, g * f + shade + 2, b * f + shade - 2)
            }
        }
        val marble = Canvas2D.create(tw, th)
        marble.drawImage(imageBitmapOf(md, tw, th), 0f, 0f)
        marble.save()
        marble.scale(ts, ts)
        fun edgeGlow(x0: Float, y0: Float, x1: Float, y1: Float, a: Float) {
            val g = marble.createLinearGradient(x0, y0, x1, y1)
            g.addColorStop(0f, Color(255, 247, 232).copy(alpha = a))
            g.addColorStop(1f, "rgba(255,247,232,0)")
            marble.fillStyle = g
            marble.fillRect(0f, 0f, slabW, slabH)
        }
        edgeGlow(0f, 0f, 0f, 12f, .45f)
        edgeGlow(0f, 0f, 12f, 0f, .35f)
        edgeGlow(slabW, 0f, slabW - 12f, 0f, .2f)
        edgeGlow(0f, slabH, 0f, slabH - 12f, .2f)
        val g = marble.createLinearGradient(0f, 0f, slabW, slabH)
        g.addColorStop(0f, "rgba(255,255,255,.16)")
        g.addColorStop(.5f, "rgba(255,255,255,0)")
        g.addColorStop(1f, "rgba(70,60,50,.08)")
        marble.fillStyle = g
        marble.fillRect(0f, 0f, slabW, slabH)
        marble.restore()

        val rough = Canvas2D.create(tw, th)
        rough.drawImage(imageBitmapOf(rd, tw, th), 0f, 0f)
        // The channel's outer walls throw a shadow onto the floor, baked here rather than blurred
        // every frame: the walls never move.
        rough.save()
        rough.scale(ts, ts)
        val rim = MarbleCropState.Rim
        rough.beginPath()
        rough.rect(rim, rim, photoW, photoH)
        rough.clip()
        rough.shadowColor = "rgba(45,34,22,.7)"
        rough.shadowBlur = 10f
        rough.shadowOffsetX = 3f
        rough.shadowOffsetY = 4.5f
        rough.beginPath()
        rough.rect(-60f, -60f, slabW + 120f, slabH + 120f)
        rough.rect(rim, rim, photoW, photoH)
        rough.fillStyle = "#000"
        rough.fill("evenodd")
        rough.restore()

        val photo = paintPhoto(photoW, photoH, ts)
        return MarbleStoneArt(
            marble.bitmap.also { it.freeze() },
            rough.bitmap.also { it.freeze() },
            photo,
            ts,
        )
    }

    fun shadow(
        slabW: Float,
        slabH: Float,
        scale: Float,
        dark: Boolean,
    ): ImageBitmap {
        val ts = scale.coerceAtMost(MaxScale)
        val c =
            Canvas2D.create(
                ((slabW + 2 * ShadowPad) * ts).roundToInt(),
                ((slabH + 2 * ShadowPad) * ts).roundToInt(),
            )
        c.scale(ts, ts)
        c.shadowColor = if (dark) "rgba(0,0,0,.6)" else "rgba(60,45,30,.32)"
        c.shadowBlur = 26f
        c.shadowOffsetY = 12f
        c.fillStyle = MarbleCropColors.Slab
        c.beginPath()
        c.roundRect(ShadowPad, ShadowPad, slabW, slabH, 5f)
        c.fill()
        return c.bitmap.also { it.freeze() }
    }

    private fun argb(r: Double, g: Double, b: Double): Int =
        (0xFF shl 24) or (byte(r) shl 16) or (byte(g) shl 8) or byte(b)

    private fun byte(v: Double) = v.roundToInt().coerceIn(0, 255)

    // A CSS rgba() with the fractional channels the prototype writes, rounded as the browser does.
    private fun rgba(r: Double, g: Double, b: Double, a: Double) =
        Color(byte(r), byte(g), byte(b), (a.coerceIn(0.0, 1.0) * 255).roundToInt())

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    private fun paintPhoto(w: Float, h: Float, dpr: Float): ImageBitmap {
        val x = Canvas2D.create(max(1, (w * dpr).roundToInt()), max(1, (h * dpr).roundToInt()))
        val r = parkMiller(77)
        fun rf() = r().toFloat()
        x.scale(dpr, dpr)
        val hz = h * .6f
        var g = x.createLinearGradient(0f, 0f, 0f, hz)
        g.addColorStop(0f, MarbleCropColors.PhotoSky)
        g.addColorStop(.35f, "#5f7697")
        g.addColorStop(.7f, "#d9a487")
        g.addColorStop(1f, "#f4cf9c")
        x.fillStyle = g
        x.fillRect(0f, 0f, w, hz + 1)
        val sx = w * .3f
        val sy = hz - h * .015f
        g = x.createRadialGradient(sx, sy, 0f, sx, sy, w * .55f)
        g.addColorStop(0f, "rgba(255,236,190,.95)")
        g.addColorStop(.08f, "rgba(255,214,150,.7)")
        g.addColorStop(.4f, "rgba(250,180,130,.2)")
        g.addColorStop(1f, "rgba(250,180,130,0)")
        x.fillStyle = g
        x.fillRect(0f, 0f, w, hz)
        x.fillStyle = "#fff3d6"
        x.beginPath()
        x.arc(sx, sy, w * .028f, 0f, 7f)
        x.fill()
        for (i in 0 until 70) {
            val cy = h * (.08f + rf() * .42f)
            val cx = rf() * w
            val len = w * (.1f + rf() * .35f)
            val t = cy / hz
            x.strokeStyle =
                if (t > .6f) rgba(255.0, 190 + r() * 40, 150 + r() * 40, .12 + r() * .18)
                else rgba(150 + r() * 60, 140 + r() * 40, 170 + r() * 40, .1 + r() * .16)
            x.lineWidth = 1.5f + rf() * 4
            x.lineCap = "round"
            x.beginPath()
            x.moveTo(cx, cy)
            x.quadraticCurveTo(cx + len * .5f, cy - 2 - rf() * 4, cx + len, cy + (rf() - .5f) * 3)
            x.stroke()
        }
        g = x.createLinearGradient(0f, hz, 0f, h)
        g.addColorStop(0f, "#8d8fa3")
        g.addColorStop(.25f, "#56677f")
        g.addColorStop(1f, MarbleCropColors.PhotoSea)
        x.fillStyle = g
        x.fillRect(0f, hz, w, h - hz)
        for (i in 0 until 260) {
            val yy = hz + rf().toDouble().pow(1.6).toFloat() * (h - hz)
            val d = (yy - hz) / (h - hz)
            val xx = rf() * w
            val near = abs(xx - sx) < w * (.05f + d * .22f)
            x.strokeStyle =
                if (near) rgba(255.0, 210 + r() * 40, 150 + r() * 60, .35 + r() * .45)
                else rgba(170 + r() * 60, 180 + r() * 50, 200 + r() * 40, .08 + r() * .14)
            x.lineWidth = .8f + d * 2.4f
            val l = (4 + rf() * 14) * (1 + d * 2.5f)
            x.beginPath()
            x.moveTo(xx - l / 2, yy)
            x.lineTo(xx + l / 2, yy)
            x.stroke()
        }
        x.fillStyle = "#3b3f2f"
        x.beginPath()
        x.moveTo(w * .4f, h * .69f)
        x.bezierCurveTo(w * .48f, h * .63f, w * .53f, h * .52f, w * .6f, h * .505f)
        x.lineTo(w * 1.02f, h * .47f)
        x.lineTo(w * 1.02f, h * 1.01f)
        x.lineTo(w * .3f, h * 1.01f)
        x.closePath()
        x.fill()
        g = x.createLinearGradient(w * .45f, h * .55f, w * .8f, h * .95f)
        g.addColorStop(0f, "#9a7a5c")
        g.addColorStop(.5f, "#6c5644")
        g.addColorStop(1f, "#3a3029")
        x.fillStyle = g
        x.beginPath()
        x.moveTo(w * .42f, h * .69f)
        x.bezierCurveTo(w * .5f, h * .64f, w * .55f, h * .56f, w * .62f, h * .54f)
        x.lineTo(w * .7f, h * .6f)
        x.lineTo(w * .62f, h * .82f)
        x.lineTo(w * .45f, h * 1.01f)
        x.lineTo(w * .32f, h * 1.01f)
        x.closePath()
        x.fill()
        for (i in 0 until 140) {
            val yy = h * (.56f + rf() * .44f)
            val xx = w * (.38f + rf() * .35f)
            val light = r() < .5
            val a = .08 + r() * .14
            x.strokeStyle = if (light) rgba(230.0, 190.0, 150.0, a) else rgba(40.0, 30.0, 24.0, a)
            x.lineWidth = .8f + rf() * 2
            x.beginPath()
            x.moveTo(xx, yy)
            x.lineTo(xx + (rf() - .3f) * 8, yy + 3 + rf() * 9)
            x.stroke()
        }
        g = x.createLinearGradient(0f, h * .47f, 0f, h * .56f)
        g.addColorStop(0f, "#6f7a3c")
        g.addColorStop(1f, "#3f4a28")
        x.fillStyle = g
        x.beginPath()
        x.moveTo(w * .55f, h * .515f)
        x.bezierCurveTo(w * .6f, h * .5f, w * .66f, h * .497f, w * 1.02f, h * .47f)
        x.lineTo(w * 1.02f, h * .53f)
        x.bezierCurveTo(w * .8f, h * .54f, w * .7f, h * .56f, w * .62f, h * .545f)
        x.closePath()
        x.fill()
        for (i in 0 until 90) {
            val t = rf()
            val xx = lerp(w * .3f, w * .44f, t) + (rf() - .5f) * 10
            val yy = lerp(h * .99f, h * .7f, t) + (rf() - .5f) * 6
            x.strokeStyle = rgba(255.0, 248.0, 236.0, .2 + r() * .4)
            x.lineWidth = 1 + rf() * 2.2f
            x.beginPath()
            x.moveTo(xx - 5, yy)
            x.lineTo(xx + 4, yy - 1)
            x.stroke()
        }
        for (i in 0 until 14) {
            val fx = w * (.82f + rf() * .22f)
            val base = h * (.48f + (fx / w - .8f) * -.02f)
            val fh = h * (.06f + rf() * .07f)
            val fw = fh * .38f
            x.fillStyle = rgba(28 + r() * 14, 44 + r() * 14, 34 + r() * 10, 1.0)
            for (k in 0 until 4) {
                val ty = base - fh * (k / 4f)
                val tw = fw * (1 - k / 5f)
                x.beginPath()
                x.moveTo(fx, ty - fh * .38f)
                x.lineTo(fx - tw / 2, ty)
                x.lineTo(fx + tw / 2, ty)
                x.closePath()
                x.fill()
            }
        }
        val kx = w * .71f
        val ky = h * .497f
        x.fillStyle = "#efe6d8"
        x.fillRect(kx, ky - h * .028f, w * .09f, h * .028f)
        x.fillStyle = "#e4b791"
        x.fillRect(kx, ky - h * .028f, w * .025f, h * .028f)
        x.fillStyle = "#8e3428"
        x.beginPath()
        x.moveTo(kx - w * .006f, ky - h * .027f)
        x.lineTo(kx + w * .045f, ky - h * .05f)
        x.lineTo(kx + w * .096f, ky - h * .027f)
        x.closePath()
        x.fill()
        x.fillStyle = "#f6c56c"
        x.fillRect(kx + w * .055f, ky - h * .02f, w * .012f, h * .01f)
        val lx = w * .64f
        val lb = h * .51f
        val lt = h * .3f
        val bw = w * .042f
        val tw2 = w * .03f
        g = x.createLinearGradient(lx - bw, 0f, lx + bw, 0f)
        g.addColorStop(0f, "#ffe9cf")
        g.addColorStop(.45f, "#f4eee4")
        g.addColorStop(1f, "#9fa3ae")
        x.fillStyle = g
        x.beginPath()
        x.moveTo(lx - bw, lb)
        x.lineTo(lx - tw2, lt)
        x.lineTo(lx + tw2, lt)
        x.lineTo(lx + bw, lb)
        x.closePath()
        x.fill()
        x.fillStyle = "rgba(60,50,60,.35)"
        for (k in 1 until 4) {
            val yy = lerp(lb, lt, k / 4f)
            val ww = lerp(bw, tw2, k / 4f)
            x.fillRect(lx - ww * .15f, yy - 3, ww * .3f, 4f)
        }
        x.fillStyle = "#26262c"
        x.fillRect(lx - tw2 * 1.35f, lt - h * .006f, tw2 * 2.7f, h * .007f)
        g = x.createRadialGradient(lx, lt - h * .022f, 0f, lx, lt - h * .022f, w * .05f)
        g.addColorStop(0f, "rgba(255,240,190,1)")
        g.addColorStop(.35f, "rgba(255,214,120,.55)")
        g.addColorStop(1f, "rgba(255,214,120,0)")
        x.fillStyle = g
        x.fillRect(lx - w * .1f, lt - h * .08f, w * .2f, h * .12f)
        x.fillStyle = "#ffe9a8"
        x.fillRect(lx - tw2 * .8f, lt - h * .03f, tw2 * 1.6f, h * .024f)
        x.strokeStyle = "#2a2a30"
        x.lineWidth = 1f
        for (k in -1..1) {
            x.beginPath()
            x.moveTo(lx + k * tw2 * .5f, lt - h * .03f)
            x.lineTo(lx + k * tw2 * .5f, lt - h * .006f)
            x.stroke()
        }
        x.fillStyle = "#9e3a2c"
        x.beginPath()
        x.moveTo(lx - tw2 * 1.05f, lt - h * .03f)
        x.quadraticCurveTo(lx, lt - h * .06f, lx + tw2 * 1.05f, lt - h * .03f)
        x.closePath()
        x.fill()
        x.fillStyle = "#2a2a30"
        x.fillRect(lx - .8f, lt - h * .068f, 1.6f, h * .012f)
        g = x.createLinearGradient(lx, 0f, w * .05f, 0f)
        g.addColorStop(0f, "rgba(255,236,180,.3)")
        g.addColorStop(1f, "rgba(255,236,180,0)")
        x.fillStyle = g
        x.beginPath()
        x.moveTo(lx - tw2, lt - h * .02f)
        x.lineTo(0f, lt - h * .09f)
        x.lineTo(0f, lt + h * .03f)
        x.closePath()
        x.fill()
        x.strokeStyle = "rgba(40,40,55,.7)"
        x.lineWidth = 1.1f
        for ((gx, gy, s) in
            listOf(Triple(.22f, .26f, 1f), Triple(.27f, .23f, .8f), Triple(.48f, .18f, .7f))) {
            val px = w * gx
            val py = h * gy
            val k = 5 * s
            x.beginPath()
            x.moveTo(px - k, py)
            x.quadraticCurveTo(px - k / 2, py - k * .6f, px, py)
            x.quadraticCurveTo(px + k / 2, py - k * .6f, px + k, py)
            x.stroke()
        }
        for (i in 0 until 1400) {
            x.fillStyle =
                if (r() < .5) rgba(255.0, 250.0, 240.0, r() * .05)
                else rgba(20.0, 20.0, 30.0, r() * .06)
            val xx = rf() * w
            val yy = rf() * h
            x.fillRect(xx, yy, 1 + rf() * 3, 1 + rf() * 1.5f)
        }
        return x.bitmap.also { it.freeze() }
    }
}
