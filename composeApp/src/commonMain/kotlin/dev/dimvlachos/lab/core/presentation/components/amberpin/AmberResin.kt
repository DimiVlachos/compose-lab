package dev.dimvlachos.lab.core.presentation.components.amberpin

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.TAU
import dev.dimvlachos.lab.core.presentation.canvas2d.cssColor
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.components.amberpin.AmberPinState.Companion.ease
import dev.dimvlachos.lab.core.presentation.components.amberpin.AmberPinState.Companion.lerp
import dev.dimvlachos.lab.core.presentation.components.amberpin.AmberPinState.Companion.smooth
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

internal const val AmberPad = 11f

internal fun frontY(x: Float, cover: Float, w: Float, h: Float): Float {
    val g = ease(smooth(.1f, 1f, cover))
    val dx = (x - w / 2) / (w / 2)
    val sag = abs(dx).pow(1.6f) * (h + 50) * 1.15f * (1 - g)
    val lobes = (3.6f * sin(x * .11f + 1.3f) + 2.6f * sin(x * .047f + 4.1f)) * sin(PI.toFloat() * g)
    return -10 + (h + 28) * g - sag + lobes
}

internal fun meltY(x: Float, melt: Float, w: Float, h: Float): Float {
    val g = ease(melt)
    val dx = (x - w / 2) / (w / 2)
    val pi = PI.toFloat()
    return -12 +
        (h + 26) * g +
        dx * dx * h * .45f * sin(pi * g) +
        3 * sin(x * .09f + 2) * sin(pi * g)
}

internal class AmberFlight(slab: Rect, bezel: Rect, k: Float) {
    val cx: Float
    val cy: Float
    val x: Float
    val y: Float
    val scale: Float
    val rotation: Float
    val swell: Float
    val cut: Float
    val rw: Float
    val rh: Float

    init {
        val ew = bezel.width / 2 - 3.1f
        val eh = bezel.height / 2 - 3.1f
        val sh0 = CutW * eh / ew
        cx = AmberPad + 44
        cy = min(slab.height * .5f, AmberPad + sh0 * .5f + 4)
        val scEnd = (ew * 2) / CutW * 1.3f
        val e = ease(k)
        scale = lerp(1f, scEnd, e)
        val arc = sin(PI.toFloat() * e) * 30
        x = lerp(slab.left + cx, bezel.center.x, e) + arc * .3f
        y = lerp(slab.top + cy, bezel.center.y, e) - arc
        rotation = -.05f * sin(PI.toFloat() * e)
        swell = sin(PI.toFloat() * min(1f, k * 1.5f)) * .035f
        // It starts as an oval just round the whole slab, so the outline morphs from the slab to
        // the cut with no step.
        cut = smooth(.25f, .95f, k)
        val rw0 = max(cx, slab.width - cx) * scale * 1.42f
        val rh0 = max(cy, slab.height - cy) * scale * 1.42f
        rw = lerp(rw0, ew, cut)
        rh = lerp(rh0, eh, cut)
    }

    val oval: Rect
        get() = Rect(x - rw, y - rh, x + rw, y + rh)

    companion object {
        const val CutW = 118f
    }
}

internal fun cutOval(k: Float, slab: Rect, bezel: Rect): Rect = AmberFlight(slab, bezel, k).oval

internal class AmberHoney(
    val liquidEdge: Color,
    val liquidMid: Color,
    val liquidCore: Color,
    val setEdge: Color,
    val setMid: Color,
    val setCore: Color,
)

internal class AmberPiece(
    val w: Float,
    val h: Float,
    val dpr: Float,
    val dark: Boolean,
    val sprite: ImageBitmap,
) {
    var gem: ImageBitmap? = null

    val shadow: ImageBitmap

    class Speck(val x: Float, val y: Float, val r: Float, val drift: Float)

    val specks: List<Speck>
    val fleckX = w * .83f
    val fleckY = h * .72f

    init {
        val m = ShadowMargin
        val sg = Canvas2D.create(((w + m * 2) * dpr).roundToInt(), ((h + m * 2) * dpr).roundToInt())
        sg.scale(dpr, dpr)
        sg.translate(m, m)
        // Only the shadow: the shape is drawn far off the canvas and its shadow brought back.
        sg.save()
        sg.translate(-4000f, 0f)
        AmberResin.blob(sg, w, h)
        sg.shadowColor = if (dark) "rgba(0,0,0,.55)" else "rgba(96,46,4,.32)"
        sg.shadowBlur = 12 * dpr
        sg.shadowOffsetX = 4000 * dpr
        sg.shadowOffsetY = 5 * dpr
        sg.fillStyle = "#000"
        sg.fill()
        sg.restore()
        val cg = sg.createRadialGradient(w * .5f, h + 4, 2f, w * .5f, h + 4, w * .5f)
        cg.addColorStop(0f, if (dark) "rgba(255,160,50,.22)" else "rgba(255,170,60,.28)")
        cg.addColorStop(1f, "rgba(255,160,50,0)")
        sg.save()
        sg.translate(0f, h + 4)
        sg.scale(1f, .16f)
        sg.translate(0f, -(h + 4))
        sg.fillStyle = cg
        sg.fillRect(-m, h - 200, w + m * 2, 400f)
        sg.restore()
        shadow = sg.bitmap.also { it.freeze() }

        val rnd = parkMiller(9173)
        specks =
            List(9) {
                val x = AmberPad * .5f + rnd() * (w - AmberPad)
                val y = AmberPad * .5f + rnd() * (h - AmberPad)
                val r = .8f + rnd() * rnd() * 2.6f
                Speck(x, y, r, 3 + rnd() * 7)
            }
    }

    companion object {
        const val ShadowMargin = 30f

        // Seeded as the prototype's, so the trapped bubbles sit where they did.
        fun parkMiller(seed: Long): () -> Float {
            var s = seed
            return {
                s = (s * 16807) % 2147483647
                (s.toDouble() / 2147483647.0).toFloat()
            }
        }
    }
}

internal object AmberResin {
    private val Tau = TAU

    fun blob(g: Canvas2D, w: Float, h: Float) {
        val r = min(20f, h / 2 - 1)
        val b = 2.2f
        g.beginPath()
        g.moveTo(r, 0f)
        g.quadraticCurveTo(w / 2, -b, w - r, 0f)
        g.quadraticCurveTo(w, 0f, w, r)
        g.quadraticCurveTo(w + b, h / 2, w, h - r)
        g.quadraticCurveTo(w, h, w - r, h)
        g.quadraticCurveTo(w / 2, h + b * 1.6f, r, h)
        g.quadraticCurveTo(0f, h, 0f, h - r)
        g.quadraticCurveTo(-b, h / 2, 0f, r)
        g.quadraticCurveTo(0f, 0f, r, 0f)
        g.closePath()
    }

    private fun coverPath(g: Canvas2D, w: Float, h: Float, cover: Float, melt: Float) {
        g.beginPath()
        val stepX = 5f
        if (melt > 0f) {
            g.moveTo(-10f, h + 40)
            var x = -10f
            while (x <= w + 10) {
                g.lineTo(x, meltY(x, melt, w, h))
                x += stepX
            }
            g.lineTo(w + 10, h + 40)
            g.closePath()
            return
        }
        g.moveTo(-10f, -40f)
        g.lineTo(w + 10, -40f)
        var x = w + 10
        while (x >= -10f) {
            g.lineTo(x, frontY(x, cover, w, h))
            x -= stepX
        }
        g.closePath()
        val rd = 2 + 12 * smooth(0f, .2f, cover)
        g.moveTo(w / 2 + rd, AmberPad * .7f + rd * .25f)
        g.arc(w / 2, AmberPad * .7f + rd * .25f, rd, 0f, Tau)
    }

    private fun frontStroke(g: Canvas2D, w: Float, h: Float, cover: Float, melt: Float) {
        g.beginPath()
        var x = -10f
        while (x <= w + 10) {
            val y = if (melt > 0f) meltY(x, melt, w, h) else frontY(x, cover, w, h)
            if (x == -10f) g.moveTo(x, y) else g.lineTo(x, y)
            x += 5f
        }
    }

    fun drawAmber(
        g: Canvas2D,
        piece: AmberPiece,
        honey: AmberHoney,
        cover: Float,
        set: Float,
        melt: Float,
        now: Float,
    ) {
        val w = piece.w
        val h = piece.h
        val s = set
        val liquid = 1 - s
        val dark = piece.dark
        val full = melt == 0f && cover >= 1f
        val thick = if (melt > 0f) 1 - ease(melt) else ease(smooth(.05f, 1f, cover))
        g.save()
        blob(g, w, h)
        g.clip()
        if (!full) {
            coverPath(g, w, h, cover, melt)
            g.clip()
        }
        val spr = piece.sprite
        val dpr = piece.dpr
        val n = 44
        val k = (.016f + .012f * s) * (.4f + .6f * thick)
        val cy = h * .5f
        val cx = w * .5f
        for (i in 0 until n) {
            val y0 = h * i / n
            val y1 = h * (i + 1) / n
            val yc = (y0 + y1) / 2
            val v = (yc - cy) / (h / 2)
            val mag = 1 + k * (1 - v * v) * 2.4f
            val wob = (liquid * thick) * .9f * sin(v * 3.2f + now / 520)
            val syc = cy + (yc - cy) * (1 - k * 1.3f) + wob
            val sh = (y1 - y0) / mag
            val sw = w / mag
            g.drawImage(
                spr,
                (cx - sw / 2) * dpr,
                (syc - sh / 2) * dpr,
                sw * dpr,
                sh * dpr,
                0f,
                y0 - .25f,
                w,
                y1 - y0 + .5f,
            )
        }
        val c0 = lerp(honey.liquidEdge, honey.setEdge, s)
        val c1 = lerp(honey.liquidMid, honey.setMid, s)
        val c2 = lerp(honey.liquidCore, honey.setCore, s)
        g.globalCompositeOperation = "multiply"
        g.globalAlpha = .45f + .55f * thick
        g.save()
        g.translate(w * .5f, h * .56f)
        g.scale(1f, h / w * 1.25f)
        val tint = g.createRadialGradient(0f, 0f, 0f, 0f, 0f, w * .62f)
        tint.addColorStop(0f, c2)
        tint.addColorStop(.55f, c1)
        tint.addColorStop(.9f, c0)
        tint.addColorStop(1f, c0)
        g.fillStyle = tint
        g.fillRect(-w, -w, w * 2, w * 2)
        g.restore()
        g.globalAlpha = 1f
        g.globalCompositeOperation = "screen"
        g.save()
        g.translate(w * .62f, h * .8f)
        g.scale(1f, .55f)
        val glow = g.createRadialGradient(0f, 0f, 0f, 0f, 0f, w * .42f)
        glow.addColorStop(0f, PoolCore.copy(alpha = (if (dark) .5f else .34f) * thick))
        glow.addColorStop(.5f, PoolEdge.copy(alpha = (if (dark) .2f else .1f) * thick))
        glow.addColorStop(1f, PoolEdge.copy(alpha = 0f))
        g.fillStyle = glow
        g.fillRect(-w, -w, w * 2, w * 2)
        g.restore()
        if (dark) {
            g.fillStyle = DarkDepth.copy(alpha = .32f * thick)
            g.fillRect(0f, 0f, w, h)
        }
        blob(g, w, h)
        g.lineWidth = 9f
        g.strokeStyle = Bevel.copy(alpha = .16f * thick)
        g.stroke()
        g.globalCompositeOperation = "multiply"
        g.lineWidth = 2.6f
        g.strokeStyle = EdgeLine.copy(alpha = .5f * thick)
        g.stroke()
        g.globalCompositeOperation = "source-over"
        for (p in piece.specks) {
            val y =
                p.y + liquid * p.drift * (1 - cover) * 4 -
                    liquid * p.drift * .3f * sin(now / 900 + p.x)
            g.beginPath()
            g.arc(p.x, y, p.r, 0f, Tau)
            g.fillStyle = SpeckFill.copy(alpha = .14f * thick)
            g.fill()
            g.lineWidth = .5f
            g.strokeStyle = SpeckRim.copy(alpha = .35f * thick)
            g.stroke()
            g.beginPath()
            g.arc(p.x - p.r * .3f, y - p.r * .38f, p.r * .3f, 0f, Tau)
            g.fillStyle = White.copy(alpha = .8f * thick)
            g.fill()
            g.beginPath()
            g.arc(p.x + p.r * .25f, y + p.r * .3f, p.r * .55f, .2f, 1.6f)
            g.lineWidth = .5f
            g.strokeStyle = SpeckShine.copy(alpha = .5f * thick)
            g.stroke()
        }
        g.save()
        g.translate(piece.fleckX, piece.fleckY)
        g.rotate(-.5f)
        g.globalAlpha = .65f * thick
        g.strokeStyle = "#4a2208"
        g.lineWidth = 1.1f
        g.lineCap = "round"
        g.beginPath()
        g.moveTo(-7f, 1f)
        g.quadraticCurveTo(-1f, -1.5f, 7f, .5f)
        g.stroke()
        g.lineWidth = .8f
        for (i in -1..1) {
            g.beginPath()
            g.moveTo(i * 4f, 0f)
            g.lineTo(i * 4f + 2.2f, -2.8f)
            g.stroke()
        }
        g.restore()
        g.globalCompositeOperation = "screen"
        val sa = (.22f + .26f * s) * thick
        val band = g.createLinearGradient(0f, 2f, 0f, h * .42f)
        band.addColorStop(0f, Window.copy(alpha = sa))
        band.addColorStop(.5f, WindowFade.copy(alpha = sa * .35f))
        band.addColorStop(1f, WindowFade.copy(alpha = 0f))
        g.save()
        g.beginPath()
        g.ellipse(w * .44f, h * .06f, w * .46f, h * .38f, 0f, 0f, Tau)
        g.clip()
        g.fillStyle = band
        g.fillRect(0f, 0f, w, h * .45f)
        g.restore()
        g.beginPath()
        g.moveTo(w * .1f, 4.2f)
        g.quadraticCurveTo(w * .4f, 2.2f, w * .7f, 3.6f)
        g.lineWidth = 1.6f
        g.strokeStyle = White.copy(alpha = (.25f + .5f * s) * thick)
        g.stroke()
        g.globalCompositeOperation = "source-over"
        g.save()
        g.translate(AmberPad + 3, AmberPad * .75f)
        g.rotate(-.4f)
        g.scale(1f, .45f)
        g.beginPath()
        g.arc(0f, 0f, 3.6f, 0f, Tau)
        g.fillStyle = White.copy(alpha = .95f * s * thick)
        g.fill()
        g.restore()
        g.beginPath()
        g.ellipse(w - AmberPad * 1.6f, h - 4.5f, w * .07f, 1.1f, -.03f, 0f, Tau)
        g.fillStyle = FootGlint.copy(alpha = .55f * s * thick)
        g.fill()
        blob(g, w, h)
        val rim = g.createLinearGradient(0f, 0f, 0f, h)
        rim.addColorStop(0f, RimTop.copy(alpha = .75f * thick))
        rim.addColorStop(.5f, RimMid.copy(alpha = .15f * thick))
        rim.addColorStop(1f, RimFoot.copy(alpha = .6f * thick))
        g.lineWidth = 1.6f
        g.strokeStyle = rim
        g.stroke()
        if (!full) {
            frontStroke(g, w, h, cover, melt)
            g.globalCompositeOperation = "multiply"
            g.lineWidth = 6f
            g.strokeStyle = "rgba(176,84,14,.34)"
            g.stroke()
            g.globalCompositeOperation = "source-over"
            g.lineWidth = 1.5f
            g.strokeStyle = LipLight.copy(alpha = .8f * (1 - melt))
            g.stroke()
            g.lineWidth = 3f
            g.strokeStyle = "rgba(255,250,230,.22)"
            g.translate(0f, -3f)
            g.stroke()
        }
        g.restore()
    }

    fun drawGem(g: Canvas2D, piece: AmberPiece, honey: AmberHoney) {
        g.save()
        blob(g, piece.w, piece.h)
        g.clip()
        g.drawImage(piece.sprite, 0f, 0f, piece.w, piece.h)
        g.restore()
        drawAmber(g, piece, honey, cover = 1f, set = 1f, melt = 0f, now = 0f)
    }

    // Paint it in a layer of its own: its tints multiply and screen over its own pixels only.
    fun drawCab(
        g: Canvas2D,
        piece: AmberPiece,
        gem: ImageBitmap,
        cw: Float,
        ch: Float,
        warm: Float,
    ) {
        val bz = 2.6f
        val ew = cw / 2 - bz - .5f
        val eh = ch / 2 - bz - .5f
        val ox = cw / 2
        val oy = ch / 2
        g.save()
        g.beginPath()
        g.ellipse(ox, oy, ew, eh, 0f, 0f, Tau)
        g.clip()
        val gs = gem.width / piece.w
        val sw0 = AmberFlight.CutW
        val sh0 = sw0 * eh / ew
        val scx = AmberPad + 44
        val scy = min(piece.h * .5f, AmberPad + sh0 * .5f + 4)
        val n = 30
        for (i in 0 until n) {
            val y0 = oy - eh + 2 * eh * i / n
            val y1 = y0 + 2 * eh / n
            val v = ((y0 + y1) / 2 - oy) / eh
            val m = 1 + .55f * (1 - v * v)
            val rowW = sw0 / m * (1 - .15f * v * v)
            val srcY = scy + v * sh0 * .5f * (1 - .28f * (1 - v * v))
            val srcH = sh0 / n / m * 1.1f
            g.drawImage(
                gem,
                (scx - rowW / 2) * gs,
                (srcY - srcH / 2) * gs,
                rowW * gs,
                srcH * gs,
                ox - ew,
                y0 - .3f,
                ew * 2,
                y1 - y0 + .6f,
            )
        }
        g.globalCompositeOperation = "multiply"
        g.save()
        g.translate(ox, oy * 1.08f)
        g.scale(1f, eh / ew)
        val t = g.createRadialGradient(0f, 0f, 0f, 0f, 0f, ew * 1.05f)
        t.addColorStop(0f, "#d97a1c")
        t.addColorStop(.55f, "#eda246")
        t.addColorStop(.85f, "#f6c26c")
        t.addColorStop(1f, "#a8510e")
        g.fillStyle = t
        g.fillRect(-ew * 2, -ew * 2, ew * 4, ew * 4)
        g.restore()
        g.globalCompositeOperation = "screen"
        g.save()
        g.translate(ox + ew * .2f, oy + eh * .5f)
        g.scale(1f, .6f)
        val lo = g.createRadialGradient(0f, 0f, 0f, 0f, 0f, ew * .8f)
        lo.addColorStop(0f, CabPool.copy(alpha = .55f + warm * .4f))
        lo.addColorStop(1f, "rgba(255,170,60,0)")
        g.fillStyle = lo
        g.fillRect(-ew * 2, -ew * 2, ew * 4, ew * 4)
        g.restore()
        if (warm > 0f) {
            g.fillStyle = Warmth.copy(alpha = warm * .3f)
            g.fillRect(0f, 0f, cw, ch)
        }
        g.globalCompositeOperation = "multiply"
        g.beginPath()
        g.ellipse(ox, oy, ew, eh, 0f, 0f, Tau)
        g.lineWidth = 3f
        g.strokeStyle = "rgba(140,56,8,.55)"
        g.stroke()
        g.globalCompositeOperation = "screen"
        g.save()
        g.translate(ox - ew * .28f, oy - eh * .48f)
        g.rotate(-.18f)
        g.scale(1f, .42f)
        val hl = g.createRadialGradient(0f, 0f, 0f, 0f, 0f, ew * .62f)
        hl.addColorStop(0f, "rgba(255,253,240,.95)")
        hl.addColorStop(.45f, "rgba(255,248,226,.45)")
        hl.addColorStop(1f, "rgba(255,248,226,0)")
        g.fillStyle = hl
        g.beginPath()
        g.arc(0f, 0f, ew * .62f, 0f, Tau)
        g.fill()
        g.restore()
        g.globalCompositeOperation = "source-over"
        g.beginPath()
        g.ellipse(ox - ew * .5f, oy - eh * .5f, 2.4f, 1.2f, -.5f, 0f, Tau)
        g.fillStyle = "rgba(255,255,255,.95)"
        g.fill()
        g.beginPath()
        g.ellipse(ox + ew * .42f, oy + eh * .62f, ew * .22f, 1f, -.25f, 0f, Tau)
        g.fillStyle = "rgba(255,236,190,.6)"
        g.fill()
        g.restore()
        val gb = g.createLinearGradient(0f, 0f, cw, ch)
        gb.addColorStop(0f, "#f6e1a0")
        gb.addColorStop(.45f, "#c99a3e")
        gb.addColorStop(1f, "#7c5a1c")
        g.beginPath()
        g.ellipse(ox, oy, ew + bz / 2, eh + bz / 2, 0f, 0f, Tau)
        g.lineWidth = bz
        g.strokeStyle = gb
        g.stroke()
        g.beginPath()
        g.ellipse(
            ox,
            oy,
            ew + bz - .4f,
            eh + bz - .4f,
            0f,
            PI.toFloat() * 1.05f,
            PI.toFloat() * 1.65f,
        )
        g.lineWidth = .8f
        g.strokeStyle = "rgba(255,250,225,.8)"
        g.stroke()
    }

    // Only the shadow, as the browser's `drop-shadow` filter gives.
    fun drawCabShadow(g: Canvas2D, cw: Float, ch: Float, alpha: Float, density: Float) {
        if (alpha <= 0f) return
        g.save()
        g.translate(-4000f, 0f)
        g.beginPath()
        g.ellipse(cw / 2, ch / 2, cw / 2 - .5f, ch / 2 - .5f, 0f, 0f, Tau)
        g.setShadowColor(CabShadow.copy(alpha = .35f * alpha))
        g.shadowBlur = 2 * density
        g.shadowOffsetX = 4000 * density
        g.shadowOffsetY = 1.5f * density
        g.fillStyle = "#000"
        g.fill()
        g.restore()
    }

    fun drawPieceAt(
        g: Canvas2D,
        piece: AmberPiece,
        honey: AmberHoney,
        x: Float,
        y: Float,
        cover: Float,
        set: Float,
        melt: Float,
        shadowA: Float,
        now: Float,
    ) {
        val m = AmberPiece.ShadowMargin
        g.save()
        g.translate(x, y)
        if (shadowA > 0f) {
            // Only outside the resin's outline, so the uncovered bubble isn't dimmed.
            g.save()
            blob(g, piece.w, piece.h)
            g.rect(-m, -m, piece.w + m * 2, piece.h + m * 2)
            g.clip("evenodd")
            g.globalAlpha = shadowA
            g.drawImage(piece.shadow, -m, -m, piece.w + m * 2, piece.h + m * 2)
            g.restore()
        }
        drawAmber(g, piece, honey, cover, set, melt, now)
        g.restore()
    }

    fun drawFlight(
        g: Canvas2D,
        piece: AmberPiece,
        honey: AmberHoney,
        slab: Rect,
        bezel: Rect,
        k: Float,
        shadowA: Float,
        cab: (Canvas2D) -> Unit,
    ) {
        val f = AmberFlight(slab, bezel, k)
        val m = AmberPiece.ShadowMargin
        g.save()
        if (shadowA > 0f) {
            g.globalAlpha = shadowA
            g.drawImage(
                piece.shadow,
                slab.left - m + 3 * (1 - shadowA),
                slab.top - m + 8 * (1 - shadowA),
                piece.w + m * 2,
                piece.h + m * 2,
            )
            g.globalAlpha = 1f
        }
        if (f.cut > 0f) {
            g.beginPath()
            g.ellipse(f.x, f.y, f.rw, f.rh, 0f, 0f, Tau)
            g.clip()
        }
        val sc = f.scale * (1 + f.swell)
        g.translate(f.x, f.y)
        g.rotate(f.rotation)
        g.scale(sc, sc)
        val gem = piece.gem
        if (gem != null) {
            g.drawImage(gem, -f.cx, -f.cy, piece.w, piece.h)
        } else {
            g.translate(-f.cx, -f.cy)
            drawGem(g, piece, honey)
        }
        g.restore()
        val fade = smooth(.72f, 1f, k)
        if (fade > 0f && gem != null) {
            g.save()
            g.translate(bezel.left, bezel.top)
            g.beginLayer(0f, 0f, bezel.width, bezel.height, fade)
            cab(g)
            g.endLayer()
            g.restore()
        }
    }

    fun drawDrips(g: Canvas2D, drips: List<Drip>, slab: Rect, piece: AmberPiece) {
        for (d in drips) {
            if (d.t < 0f) continue
            val a = if (d.fall) (1 - d.ft / AmberPinState.DripHangS).coerceIn(0f, 1f) else 1f
            if (a <= 0f) continue
            val len = d.len
            val r = d.r
            g.save()
            g.translate(slab.left + d.x0 * piece.w, slab.top + piece.h + d.y)
            g.globalAlpha = a
            g.beginPath()
            g.moveTo(-r * .3f, -len)
            g.bezierCurveTo(-r * .35f, -len * .35f, -r, -r * .5f, -r, r * .2f)
            g.arc(0f, r * .2f, r, PI.toFloat(), 0f, ccw = true)
            g.bezierCurveTo(r, -r * .5f, r * .35f, -len * .35f, r * .3f, -len)
            g.closePath()
            val gr = g.createLinearGradient(-r, 0f, r, 0f)
            gr.addColorStop(0f, "rgba(176,84,14,.92)")
            gr.addColorStop(.45f, "rgba(244,170,60,.9)")
            gr.addColorStop(1f, "rgba(150,64,10,.92)")
            g.fillStyle = gr
            g.fill()
            g.beginPath()
            g.ellipse(-r * .35f, r * .05f, r * .22f, r * .45f, 0f, 0f, Tau)
            g.fillStyle = "rgba(255,248,226,.8)"
            g.fill()
            g.restore()
        }
    }

    fun drawWarmth(g: Canvas2D, x: Float, y: Float, warm: Float) {
        if (warm <= 0f) return
        val r = 46f
        val gr = g.createRadialGradient(x, y, 0f, x, y, r)
        gr.addColorStop(0f, FingerWarmth.copy(alpha = .32f * warm))
        gr.addColorStop(1f, FingerWarmth.copy(alpha = 0f))
        g.globalCompositeOperation = "screen"
        g.fillStyle = gr
        g.fillRect(x - r, y - r, r * 2, r * 2)
        g.globalCompositeOperation = "source-over"
    }

    // The prototype's colours whose alpha follows the motion.
    private val PoolCore = cssColor("rgb(255,196,96)")
    private val PoolEdge = cssColor("rgb(250,150,40)")
    private val DarkDepth = cssColor("rgb(120,56,8)")
    private val Bevel = cssColor("rgb(255,226,160)")
    private val EdgeLine = cssColor("rgb(150,62,10)")
    private val SpeckFill = cssColor("rgb(255,236,190)")
    private val SpeckRim = cssColor("rgb(150,70,10)")
    private val SpeckShine = cssColor("rgb(255,240,200)")
    private val White = cssColor("rgb(255,255,255)")
    private val Window = cssColor("rgb(255,252,238)")
    private val WindowFade = cssColor("rgb(255,250,230)")
    private val FootGlint = cssColor("rgb(255,240,200)")
    private val RimTop = cssColor("rgb(255,246,214)")
    private val RimMid = cssColor("rgb(255,214,140)")
    private val RimFoot = cssColor("rgb(255,170,70)")
    private val LipLight = cssColor("rgb(255,240,196)")
    private val CabPool = cssColor("rgb(255,190,80)")
    private val Warmth = cssColor("rgb(255,110,20)")
    private val CabShadow = cssColor("rgb(90,40,0)")
    private val FingerWarmth = cssColor("rgb(255,150,50)")
}
