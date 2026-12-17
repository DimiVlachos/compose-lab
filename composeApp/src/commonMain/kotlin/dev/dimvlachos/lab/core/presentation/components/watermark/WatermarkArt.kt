package dev.dimvlachos.lab.core.presentation.components.watermark

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.Gradient2D
import dev.dimvlachos.lab.core.presentation.canvas2d.TAU
import dev.dimvlachos.lab.core.presentation.canvas2d.cssColor
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.components.watermark.WatermarkGeometry.Companion.smooth
import dev.dimvlachos.lab.core.presentation.components.watermark.WatermarkState.Companion.prototypeRandom
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val WatermarkSerif = "serif"

internal class WatermarkArtSpec(
    val width: Float,
    val height: Float,
    val bubbleW: Float,
    val bubbleH: Float,
    val sheetH: Float,
    val lift: Float,
    val density: Float,
    val fontScale: Float,
    val message: String,
    val messageStyle: TextStyle,
    val rows: List<Pair<String, String>>,
    val padX: Float,
    val padY: Float,
    val out1: Color,
    val out2: Color,
    val outInk: Color,
    val fonts: Map<String, FontFamily>,
) {
    // The sheet is baked sharp for its held-up size on this screen.
    val sr: Float = min(MaxSheetScale, density * lift)

    // The sheets don't change with the theme or with a screen size that leaves their lift; only
    // the window follows the screen.
    val sheetKey: String =
        listOf(bubbleW, bubbleH, sheetH, lift, density, fontScale, message, rows, fonts)
            .joinToString(":")

    val windowKey: String = "$width:$height"

    val key: String = "$sheetKey|$windowKey"

    private companion object {
        const val MaxSheetScale = 4.5f
    }
}

internal class WatermarkArt(
    val spec: WatermarkArtSpec,
    val bubble: ImageBitmap,
    val shadow: ImageBitmap,
    val front: ImageBitmap,
    val back: ImageBitmap,
    val glow: ImageBitmap,
    val glowR: Float,
    val window: ImageBitmap,
    val mote: ImageBitmap,
) {
    val blue: Gradient2D =
        Gradient2D.linear(0f, 0f, 0f, spec.bubbleH).apply {
            addColorStop(0f, spec.out1)
            addColorStop(1f, spec.out2)
        }

    val radii = FloatArray(4)
}

// The prototype's blurs are in its canvas's pixels, which on a phone are its sheet scale,
// min(2.4, 1.5 × the lift), per sheet unit and 1.5 per dp for the window.
private fun protoSheetScale(lift: Float) = min(2.4f, 1.5f * lift)

private const val ProtoWindowScale = 1.5f
private const val WindowScale = 1.5f
private const val ShadowPad = 30f

internal fun watermarkInk(
    measurer: TextMeasurer,
    message: String,
    style: TextStyle,
    bubbleW: Float,
    padX: Float,
    density: Float,
    fontScale: Float,
): TextLayoutResult {
    val inside = (bubbleW * density).roundToInt() - 2 * (padX * density).roundToInt()
    return measurer.measure(
        AnnotatedString(message),
        style,
        constraints = Constraints(maxWidth = inside.coerceAtLeast(0)),
        density = Density(density, fontScale),
    )
}

// Text is laid out and painted on the caller's (main) thread, as off-main text layout isn't known
// to be safe on skiko; only the blurs and the pixel reads go to the background.
internal suspend fun bakeWatermarkArt(
    spec: WatermarkArtSpec,
    measurer: TextMeasurer,
    previous: WatermarkArt?,
): WatermarkArt {
    val keptWindow = previous?.takeIf { it.spec.windowKey == spec.windowKey }?.window
    val kept = previous?.takeIf { it.spec.sheetKey == spec.sheetKey }
    if (kept != null) {
        val window =
            keptWindow ?: withContext(Dispatchers.Default) { windowArt(spec).also { it.freeze() } }
        return WatermarkArt(
            spec,
            kept.bubble,
            kept.shadow,
            kept.front,
            kept.back,
            kept.glow,
            kept.glowR,
            window,
            kept.mote,
        )
    }
    val w = spec.bubbleW
    val h = spec.sheetH
    val bh = spec.bubbleH
    val sr = spec.sr
    val blurK = sr / protoSheetScale(spec.lift)
    val ink =
        watermarkInk(
            measurer,
            spec.message,
            spec.messageStyle,
            spec.bubbleW,
            spec.padX,
            spec.density,
            spec.fontScale,
        )
    fun inkText(c: Canvas2D, color: Color) {
        c.drawUnder { canvas ->
            canvas.translate(spec.padX, spec.padY)
            canvas.scale(1f / spec.density, 1f / spec.density)
            ink.multiParagraph.paint(canvas, color)
        }
    }
    fun sheet(width: Float, height: Float): Canvas2D =
        Canvas2D.create(ceil(width * sr).toInt(), ceil(height * sr).toInt()).apply {
            scale(sr, sr)
            textMeasurer = measurer
            fonts = spec.fonts
            textResolution = sr
        }

    val bubble =
        sheet(w, bh).run {
            val g = createLinearGradient(0f, 0f, 0f, bh)
            g.addColorStop(0f, spec.out1)
            g.addColorStop(1f, spec.out2)
            fillStyle = g
            beginPath()
            roundRect(0f, 0f, w, bh, WatermarkGeometry.BubbleCorners)
            fill()
            inkText(this, spec.outInk)
            bitmap
        }
    val mask = watermarkMask(spec, sheet(w, h))
    val blurred =
        withContext(Dispatchers.Default) {
            val blur = MaskBlur(mask)
            Blurred(
                dark = blur.blurred(1f * blurK, 0x5a3a12),
                glow3 = blur.blurred(3f * blurK, 0xffffff),
                glow07 = blur.blurred(.7f * blurK, 0xffffff),
                glow035 = blur.blurred(.35f * blurK, 0xffffff),
                shadow =
                    sheet(w + ShadowPad * 2, bh + ShadowPad * 2).run {
                        filter = "blur(${9f * blurK}px)"
                        fillStyle = "rgba(0,0,0,.9)"
                        beginPath()
                        roundRect(ShadowPad, ShadowPad, w, bh, 16f)
                        fill()
                        filter = "none"
                        bitmap
                    },
                window = keptWindow ?: windowArt(spec),
            )
        }
    val front =
        sheet(w, h).run {
            sheetPath(this, w, h, 12f)
            save()
            clip()
            val g = createLinearGradient(0f, 0f, w, h)
            g.addColorStop(0f, "#f7f1e3")
            g.addColorStop(1f, "#ece3cf")
            fillStyle = g
            fillRect(0f, 0f, w, h)
            fibres(this, w, h, 11, 260, "rgba(120,100,70,.10)", "rgba(255,255,255,.35)")
            globalAlpha = .025f
            drawImage(mask, 0f, 0f, w, h)
            globalAlpha = 1f
            restore()
            deckle(this, w, h, 23, "#e9dfc9", .9f)
            strokeStyle = "rgba(120,100,70,.22)"
            lineWidth = .7f
            sheetPath(this, w, h, 12f)
            stroke()
            inkText(this, cssColor("#2a2621"))
            bitmap
        }
    val back =
        sheet(w, h).run {
            sheetPath(this, w, h, 12f)
            save()
            clip()
            val g = createRadialGradient(w * .5f, h * .45f, 4f, w * .5f, h * .5f, max(w, h) * .75f)
            g.addColorStop(0f, "#f5dfae")
            g.addColorStop(.6f, "#e9c88c")
            g.addColorStop(1f, "#cfa262")
            fillStyle = g
            fillRect(0f, 0f, w, h)
            val r = prototypeRandom(71)
            repeat(340) {
                val x = r() * w
                val y = r() * h
                val rr = 3 + r() * 10
                val d = r() < .55f
                val rg = createRadialGradient(x, y, 0f, x, y, rr)
                rg.addColorStop(0f, if (d) "rgba(150,105,45,.07)" else "rgba(255,250,235,.10)")
                rg.addColorStop(1f, "rgba(0,0,0,0)")
                fillStyle = rg
                fillRect(x - rr, y - rr, rr * 2, rr * 2)
            }
            fillStyle = "rgba(120,80,30,.028)"
            var ly = 0f
            while (ly < h) {
                fillRect(0f, ly, w, .45f)
                ly += 1.25f
            }
            var cx = 14f
            while (cx < w) {
                val lg = createLinearGradient(cx - 2.5f, 0f, cx + 2.5f, 0f)
                lg.addColorStop(0f, "rgba(110,70,25,0)")
                lg.addColorStop(.5f, "rgba(110,70,25,.045)")
                lg.addColorStop(1f, "rgba(110,70,25,0)")
                fillStyle = lg
                fillRect(cx - 2.5f, 0f, 5f, h)
                cx += 23f
            }
            fibres(this, w, h, 11, 260, "rgba(105,70,30,.30)", "rgba(255,252,240,.55)")
            fibres(this, w, h, 37, 140, "rgba(105,70,30,.16)", "rgba(255,252,240,.4)")
            val tx = w * .86f
            fillStyle = "rgba(80,55,25,.30)"
            fillRect(tx - 1.1f, 0f, 2.2f, h)
            save()
            translate(tx, h)
            rotate(-PI.toFloat() / 2)
            font = "600 3.2px $WatermarkSerif"
            fillStyle = "rgba(255,248,230,.85)"
            textBaseline = "middle"
            var mx = 6f
            while (mx < h - 20) {
                fillText("ENCRYPTED", mx, .1f)
                mx += 40f
            }
            restore()
            globalAlpha = .5f
            drawImage(blurred.dark, .8f, 1f, w, h)
            globalCompositeOperation = "lighter"
            globalAlpha = .35f
            drawImage(blurred.glow3, 0f, 0f, w, h)
            globalAlpha = .9f
            drawImage(blurred.glow07, -.3f, -.3f, w, h)
            globalAlpha = .45f
            drawImage(blurred.glow035, -.3f, -.3f, w, h)
            globalCompositeOperation = "source-over"
            globalAlpha = 1f
            restore()
            strokeStyle = "rgba(255,245,215,.65)"
            lineWidth = 1.6f
            sheetPath(this, w, h, 12f)
            stroke()
            deckle(this, w, h, 23, "#fff3d4", .55f)
            inkText(this, cssColor("rgba(48,33,18,.94)"))
            bitmap
        }
    val glowR = max(w, h) * .55f
    val glow =
        sheet(glowR * 2, glowR * 2).run {
            val g = createRadialGradient(glowR, glowR, 0f, glowR, glowR, glowR)
            g.addColorStop(0f, "rgba(255,253,240,.85)")
            g.addColorStop(.5f, "rgba(255,240,205,.25)")
            g.addColorStop(1f, "rgba(255,240,205,0)")
            fillStyle = g
            fillRect(0f, 0f, glowR * 2, glowR * 2)
            bitmap
        }
    val mote =
        Canvas2D.create(16, 16).run {
            val g = createRadialGradient(8f, 8f, 0f, 8f, 8f, 8f)
            g.addColorStop(0f, "rgba(255,246,220,.9)")
            g.addColorStop(1f, "rgba(255,246,220,0)")
            fillStyle = g
            fillRect(0f, 0f, 16f, 16f)
            bitmap
        }
    val shadow = blurred.shadow
    val window = blurred.window
    for (b in listOf(bubble, shadow, front, back, glow, window, mote)) b.freeze()
    return WatermarkArt(spec, bubble, shadow, front, back, glow, glowR, window, mote)
}

private class Blurred(
    val dark: ImageBitmap,
    val glow3: ImageBitmap,
    val glow07: ImageBitmap,
    val glow035: ImageBitmap,
    val shadow: ImageBitmap,
    val window: ImageBitmap,
)

private fun windowArt(spec: WatermarkArtSpec): ImageBitmap {
    val ww0 = spec.width
    val hh0 = spec.height
    val c = Canvas2D.create(ceil(ww0 * WindowScale).toInt(), ceil(hh0 * WindowScale).toInt())
    c.scale(WindowScale, WindowScale)
    val ww = ww0 * .9f
    val wh = min(hh0 * .66f, ww * 1.5f)
    val x0 = (ww0 - ww) / 2
    val y0 = hh0 * .44f - wh / 2
    c.filter = "blur(${(ww0 * .05f).roundToInt() * WindowScale / ProtoWindowScale}px)"
    val halo =
        c.createRadialGradient(
            ww0 / 2,
            hh0 * .44f,
            10f,
            ww0 / 2,
            hh0 * .44f,
            max(ww0, hh0) * .7f,
        )
    halo.addColorStop(0f, "rgba(255,236,200,.22)")
    halo.addColorStop(1f, "rgba(255,236,200,0)")
    c.fillStyle = halo
    c.fillRect(-40f, -40f, ww0 + 80, hh0 + 80)
    val sky = c.createLinearGradient(0f, y0, 0f, y0 + wh)
    sky.addColorStop(0f, "#d7e9f6")
    sky.addColorStop(.55f, "#fff4dc")
    sky.addColorStop(1f, "#ffe2b0")
    c.fillStyle = sky
    c.beginPath()
    c.roundRect(x0, y0, ww, wh, 10f)
    c.fill()
    c.fillStyle = "rgba(60,45,30,.55)"
    c.fillRect(ww0 / 2 - 5, y0, 10f, wh)
    c.fillRect(x0, y0 + wh * .48f, ww, 10f)
    c.strokeStyle = "rgba(60,45,30,.6)"
    c.lineWidth = 16f
    c.beginPath()
    c.rect(x0, y0, ww, wh)
    c.stroke()
    c.filter = "none"
    return c.bitmap
}

private fun watermarkMask(spec: WatermarkArtSpec, c: Canvas2D): ImageBitmap {
    val w = spec.bubbleW
    val h = spec.sheetH
    c.fillStyle = "#fff"
    c.strokeStyle = "#fff"
    val top = spec.bubbleH + 2
    val ah = h - top - 10
    val sx = w * .25f
    val sy = top + ah * .5f
    val rx = min(w * .17f, ah * .44f)
    val ry = ah * .44f
    c.lineWidth = 2.2f
    c.beginPath()
    c.ellipse(sx, sy, rx, ry, 0f, 0f, TAU)
    c.stroke()
    c.lineWidth = .9f
    c.beginPath()
    c.ellipse(sx, sy, rx * .74f, ry * .76f, 0f, 0f, TAU)
    c.stroke()
    val ring = "END-TO-END ENCRYPTED · END-TO-END ENCRYPTED · "
    c.font = "600 ${max(5f, ry * .14f)}px $WatermarkSerif"
    c.textAlign = "center"
    c.textBaseline = "middle"
    for (i in ring.indices) {
        val a = -PI.toFloat() / 2 + i.toFloat() / ring.length * TAU
        c.save()
        c.translate(sx + cos(a) * rx * .87f, sy + sin(a) * ry * .87f)
        c.rotate(a + PI.toFloat() / 2)
        c.fillText(ring[i].toString(), 0f, 0f)
        c.restore()
    }
    val l = ry * .62f
    c.lineWidth = l * .13f
    c.lineCap = "round"
    c.beginPath()
    c.arc(sx, sy - l * .12f, l * .26f, PI.toFloat(), 0f)
    c.lineTo(sx + l * .26f, sy + l * .02f)
    c.moveTo(sx - l * .26f, sy - l * .12f)
    c.lineTo(sx - l * .26f, sy + l * .02f)
    c.stroke()
    c.beginPath()
    c.roundRect(sx - l * .42f, sy, l * .84f, l * .64f, l * .1f)
    c.fill()
    c.globalCompositeOperation = "destination-out"
    c.beginPath()
    c.arc(sx, sy + l * .26f, l * .09f, 0f, TAU)
    c.fill()
    c.fillRect(sx - l * .035f, sy + l * .3f, l * .07f, l * .2f)
    c.globalCompositeOperation = "source-over"
    val tx = w * .5f
    val fs = min(13f, (w - tx - 14) / 11.5f)
    c.textAlign = "left"
    c.textBaseline = "alphabetic"
    for ((i, row) in spec.rows.withIndex()) {
        val y = top + ah * (.22f + i * .3f)
        c.font = "700 ${fs * .7f}px $WatermarkSerif"
        c.fillText(row.first.toList().joinToString(" "), tx, y)
        // Georgia's bold italic, as Gelasio's bold slanted: no italic of it is bundled, and
        // another face's italic reads 9:43 as 9:45 once it glows.
        c.font = "700 ${fs * 1.22f}px $WatermarkSerif"
        c.save()
        c.translate(tx, y + fs * 1.25f)
        c.transform(1f, 0f, -.2f, 1f, 0f, 0f)
        c.fillText(row.second, 0f, 0f)
        c.restore()
    }
    return c.bitmap
}

private fun sheetPath(c: Canvas2D, w: Float, h: Float, r: Float) {
    c.beginPath()
    c.moveTo(r, 0f)
    c.lineTo(w - r, 0f)
    c.quadraticCurveTo(w, 0f, w, r)
    c.lineTo(w, h - r)
    c.quadraticCurveTo(w, h, w - r, h)
    c.lineTo(r, h)
    c.quadraticCurveTo(0f, h, 0f, h - r)
    c.lineTo(0f, r)
    c.quadraticCurveTo(0f, 0f, r, 0f)
    c.closePath()
}

private fun deckle(c: Canvas2D, w: Float, h: Float, seed: Int, col: String, alpha: Float) {
    val r = prototypeRandom(seed)
    c.save()
    c.globalAlpha = alpha
    c.fillStyle = col
    for (i in 0 until 420) {
        val side = i % 4
        val t = r()
        val x = if (side == 0 || side == 2) t * w else if (side == 1) w - r() * 1.6f else r() * 1.6f
        val y = if (side == 1 || side == 3) t * h else if (side == 2) h - r() * 1.6f else r() * 1.6f
        c.beginPath()
        c.arc(x, y, .4f + r() * 1.1f, 0f, TAU)
        c.fill()
    }
    c.restore()
}

private fun fibres(
    c: Canvas2D,
    w: Float,
    h: Float,
    seed: Int,
    n: Int,
    dark: String,
    light: String,
) {
    val r = prototypeRandom(seed)
    c.save()
    c.lineCap = "round"
    repeat(n) {
        val x = r() * w
        val y = r() * h
        val a = r() * TAU
        val len = 3 + r() * 11
        val bend = (r() - .5f) * 6
        c.strokeStyle = if (r() < .62f) dark else light
        c.lineWidth = .25f + r() * .45f
        c.beginPath()
        c.moveTo(x, y)
        c.quadraticCurveTo(
            x + cos(a) * len * .5f - sin(a) * bend,
            y + sin(a) * len * .5f + cos(a) * bend,
            x + cos(a) * len,
            y + sin(a) * len,
        )
        c.stroke()
    }
    c.restore()
}

// A canvas filter blurs what an image draws, which a paint's mask filter can't: it blurs only the
// image's bounds. So the mask's alpha is blurred here, once, as a Gaussian of [sigma] pixels, and
// filled with [rgb].
private class MaskBlur(mask: ImageBitmap) {
    private val w = mask.width
    private val h = mask.height
    private val out = IntArray(w * h)
    private val alpha: FloatArray
    private val work = FloatArray(w * h)
    private val tmp = FloatArray(w * h)

    init {
        mask.readPixels(out)
        alpha = FloatArray(w * h) { (out[it] ushr 24).toFloat() }
    }

    fun blurred(sigma: Float, rgb: Int): ImageBitmap {
        alpha.copyInto(work)
        if (sigma > .3f) gaussian(work, tmp, w, h, sigma)
        for (i in out.indices) {
            out[i] = (work[i].roundToInt().coerceIn(0, 255) shl 24) or (rgb and 0xFFFFFF)
        }
        return imageBitmapOf(out, w, h)
    }
}

private fun gaussian(a: FloatArray, tmp: FloatArray, w: Int, h: Int, sigma: Float) {
    val r = ceil(sigma * 3).toInt()
    val k = FloatArray(r * 2 + 1) { exp(-((it - r) * (it - r)) / (2 * sigma * sigma)) }
    val sum = k.sum()
    for (i in k.indices) k[i] /= sum
    for (y in 0 until h) {
        val row = y * w
        for (x in 0 until w) {
            var s = 0f
            val lo = max(-r, -x)
            val hi = min(r, w - 1 - x)
            for (j in lo..hi) s += a[row + x + j] * k[j + r]
            tmp[row + x] = s
        }
    }
    for (x in 0 until w) {
        for (y in 0 until h) {
            var s = 0f
            val lo = max(-r, -y)
            val hi = min(r, h - 1 - y)
            for (j in lo..hi) s += tmp[(y + j) * w + x] * k[j + r]
            a[y * w + x] = s
        }
    }
}

internal fun drawWatermark(
    c: Canvas2D,
    s: WatermarkState,
    art: WatermarkArt,
    pose: SheetPose,
    scrim: Color,
    windowAlpha: Float,
) {
    val spec = art.spec
    val g = s.geometry
    val ww = g.width
    val hh = g.height
    c.fillStyle = scrim
    c.globalAlpha = pose.dim * .8f
    c.fillRect(0f, 0f, ww, hh)
    c.globalAlpha = pose.win * windowAlpha
    c.drawImage(art.window, (pose.cx - ww / 2) * .25f, (pose.cy - hh * .44f) * .25f, ww, hh)
    if (!s.reducedMotion && pose.win > .05f) {
        c.globalCompositeOperation = "lighter"
        val now = s.now
        for (i in 0 until WatermarkState.Motes) {
            val y = s.moteY[i]
            val tw =
                (.35f + .65f * abs(sin(now / 1300 + s.motePh[i]).toFloat())) *
                    smooth(hh * .08f, hh * .2f, y) *
                    smooth(hh * .8f, hh * .66f, y)
            c.globalAlpha = pose.win * .55f * tw
            val m = s.moteS[i]
            c.drawImage(art.mote, s.moteX[i] - m * 2, y - m * 2, m * 4, m * 4)
        }
        c.globalCompositeOperation = "source-over"
    }
    c.globalAlpha = 1f
    c.save()
    c.translate(pose.cx, pose.cy)
    c.rotate(pose.rot)
    c.scale(pose.k, pose.k)
    val bw = spec.bubbleW
    val ph = spec.sheetH
    val x0 = -bw / 2
    val y0 = -pose.hv / 2
    if (pose.shadow > .01f) {
        c.globalAlpha = pose.shadow * .26f
        c.drawImage(
            art.shadow,
            x0 - ShadowPad + 2,
            y0 - ShadowPad + 9,
            bw + ShadowPad * 2,
            pose.hv + ShadowPad * 2,
        )
    }
    if (pose.paper < 1f) {
        // One outline morphs from the bubble to the sheet; the blue fills it as it grows, with the
        // bubble's own ink on top. The blue stays opaque under the paper as the paper fades in, so
        // the sheet is never see-through half-way.
        c.globalAlpha = 1 - smooth(.75f, 1f, pose.paper)
        for (i in 0..3) art.radii[i] = g.corner(i, pose.paper)
        c.fillStyle = art.blue
        c.save()
        c.translate(x0, y0)
        c.beginPath()
        c.roundRect(0f, 0f, bw, pose.hv, art.radii)
        c.fill()
        c.restore()
        c.drawImage(art.bubble, x0, y0, bw, spec.bubbleH)
    }
    if (pose.paper > 0f) {
        c.globalAlpha = pose.paper
        paper(c, art.front, bw, ph, x0, y0, pose.hv)
        if (pose.light > 0f) {
            c.globalAlpha = pose.paper * pose.light
            paper(c, art.back, bw, ph, x0, y0, pose.hv)
            c.save()
            c.translate(x0, y0)
            sheetPath(c, bw, pose.hv, 12f)
            c.clip()
            c.globalAlpha = pose.paper * pose.light * .45f
            val hx = bw * .5f - pose.rot * 900 + sin(s.now / 2300).toFloat() * 10 * s.sway
            val hy = ph * .42f
            val r = art.glowR
            c.drawImage(art.glow, hx - r, hy - r, r * 2, r * 2)
            c.restore()
        }
    }
    c.restore()
    c.globalAlpha = 1f
}

// While it grows, the sheet keeps its own rounded, deckled foot: the top slice plus the last strip
// of the sheet.
private fun paper(
    c: Canvas2D,
    image: ImageBitmap,
    bw: Float,
    ph: Float,
    x0: Float,
    y0: Float,
    hv: Float,
) {
    if (hv >= ph - .01f) {
        c.drawImage(image, x0, y0, bw, ph)
        return
    }
    val foot = min(16f, hv / 2)
    val top = hv - foot
    val k = image.height / ph
    val iw = image.width.toFloat()
    c.drawImage(image, 0f, 0f, iw, top * k, x0, y0, bw, top)
    c.drawImage(image, 0f, (ph - foot) * k, iw, foot * k, x0, y0 + top, bw, foot)
}
