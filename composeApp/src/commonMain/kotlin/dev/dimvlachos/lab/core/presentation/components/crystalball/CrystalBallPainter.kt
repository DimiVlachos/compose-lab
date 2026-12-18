package dev.dimvlachos.lab.core.presentation.components.crystalball

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.Gradient2D
import dev.dimvlachos.lab.core.presentation.canvas2d.TAU
import dev.dimvlachos.lab.core.presentation.components.crystalball.CrystalBallState.Companion.ease
import dev.dimvlachos.lab.core.presentation.components.crystalball.CrystalBallState.Companion.ease3
import dev.dimvlachos.lab.core.presentation.components.crystalball.CrystalBallState.Companion.lerp
import dev.dimvlachos.lab.core.presentation.components.crystalball.CrystalBallState.Companion.smooth
import dev.dimvlachos.lab.core.presentation.ui.CrystalBallScreenColors
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// The halo and the glass's still parts are baked once per size into sprites, and every gradient
// that only changes in strength is made once and drawn at that strength, so a frame makes no new
// shader for the ball and nothing is clipped.
internal class CrystalBallPainter {
    private var spritePx = -1f
    private var haloCold: ImageBitmap? = null
    private var haloWarm: ImageBitmap? = null
    private var under: ImageBitmap? = null
    private var over: ImageBitmap? = null

    // Unit gradients, centred on the origin with a radius of 1: drawn under a translate and a
    // scale, at the strength of the frame.
    private val blobs = CrystalBallScreenColors.Mist.map(::unitBlob)
    private val blobWarm = unitBlob(CrystalBallScreenColors.MistWarm)
    private val fogPuff =
        Gradient2D.radial(0f, 0f, 0f, 0f, 0f, 1f).apply {
            addColorStop(0f, Color.White.copy(alpha = .5f))
            addColorStop(1f, Color.White.copy(alpha = 0f))
        }
    private var fogBody: Gradient2D? = null
    private var underglow: Gradient2D? = null
    private var innerRim: Gradient2D? = null
    private var bodyKey = Float.NaN

    private var tinted: CrystalBallScreenColors? = null
    private lateinit var wispHead: Gradient2D
    private lateinit var amberGlow: Gradient2D

    // Each letter is laid out once per size, not once a frame.
    private val glyphs = HashMap<Char, TextLayoutResult>()
    private var glyphSize = Float.NaN
    private var glyphMeasurer: TextMeasurer? = null

    private fun unitBlob(c: Color) =
        Gradient2D.radial(0f, 0f, 0f, 0f, 0f, 1f).apply {
            addColorStop(0f, c)
            addColorStop(1f, c.copy(alpha = 0f))
        }

    fun Canvas2D.drawBall(state: CrystalBallState, t: Float, density: Float) {
        val x = state.ball.x
        val y = state.ball.y
        val r = state.ballR
        bake(r, density)
        val glow = state.glow
        val warm = state.warm
        val fog = state.fog
        val ga = .1f + glow * .32f + fog * .12f
        val hr = r * 2.6f
        globalAlpha = ga * (1 - warm)
        drawImage(haloCold!!, x - hr, y - hr, hr * 2, hr * 2)
        globalAlpha = ga * warm
        drawImage(haloWarm!!, x - hr, y - hr, hr * 2, hr * 2)
        globalAlpha = 1f
        drawImage(under!!, x - r * Pad, y - r * Pad, r * Pad * 2, r * Pad * 2)
        if (bodyKey != r) gradients(x, y, r)
        // Every fill is the disc itself, so nothing is clipped.
        globalCompositeOperation = "lighter"
        val swirl = state.swirl
        for (k in 0 until 4) {
            val a = swirl * (.8f + k * .23f) * (if (k % 2 == 1) -1f else 1f) + k * 1.7f
            val rad = r * (.3f + .16f * sin(t * .6f + k * 2.1f))
            val bx = x + cos(a) * rad
            val by = y + sin(a) * rad * .8f
            val br = r * (.62f + .1f * sin(t * .9f + k))
            val al = (.24f + glow * .3f + (if (k == 2) warm * .25f else 0f)) * (1 - fog * .4f)
            if (k == 2) {
                disc(blobs[2], x, y, r, bx, by, br, al * (1 - warm))
                disc(blobWarm, x, y, r, bx, by, br, al * warm)
            } else disc(blobs[k], x, y, r, bx, by, br, al)
        }
        globalAlpha = 1f
        strokeStyle = CrystalBallScreenColors.Strand.copy(alpha = .16f + glow * .2f)
        lineWidth = max(.6f, r * .05f)
        for (k in 0 until 2) {
            beginPath()
            for (i in 0..18) {
                val u = i / 18f
                val a = swirl * 1.3f * (if (k == 1) -1f else 1f) + u * 3.2f + k * 2.4f
                val rr = r * (.12f + u * .55f)
                val px = x + cos(a) * rr
                val py = y + sin(a) * rr * .7f
                if (i == 0) moveTo(px, py) else lineTo(px, py)
            }
            stroke()
        }
        globalCompositeOperation = "source-over"
        if (fog > .002f) {
            globalAlpha = fog
            fillStyle = fogBody!!
            beginPath()
            arc(x, y, r, 0f, TAU)
            fill()
            for (k in 0 until 3) {
                val a = swirl * 1.6f + k * 2.1f
                disc(fogPuff, x, y, r, x + cos(a) * r * .35f, y + sin(a) * r * .3f, r * .6f, fog)
            }
        }
        globalAlpha = .18f + glow * .2f
        fillStyle = underglow!!
        beginPath()
        arc(x, y, r, 0f, TAU)
        fill()
        globalAlpha = .3f + glow * .15f
        fillStyle = innerRim!!
        fill()
        globalAlpha = 1f
        drawImage(over!!, x - r * Pad, y - r * Pad, r * Pad * 2, r * Pad * 2)
    }

    private fun Canvas2D.disc(
        g: Gradient2D,
        x: Float,
        y: Float,
        r: Float,
        cx: Float,
        cy: Float,
        cr: Float,
        alpha: Float,
    ) {
        if (alpha <= 0f) return
        save()
        translate(cx, cy)
        scale(cr, cr)
        globalAlpha = alpha
        fillStyle = g
        beginPath()
        arc((x - cx) / cr, (y - cy) / cr, r / cr, 0f, TAU)
        fill()
        restore()
    }

    private fun gradients(x: Float, y: Float, r: Float) {
        bodyKey = r
        fogBody =
            Gradient2D.radial(x, y + r * .1f, 0f, x, y, r).apply {
                addColorStop(0f, CrystalBallScreenColors.Fog0.copy(alpha = .92f))
                addColorStop(.7f, CrystalBallScreenColors.Fog1.copy(alpha = .82f))
                addColorStop(1f, CrystalBallScreenColors.Fog2.copy(alpha = .7f))
            }
        underglow =
            Gradient2D.radial(x, y + r * .7f, 0f, x, y + r * .7f, r * .6f).apply {
                addColorStop(0f, CrystalBallScreenColors.Underglow)
                addColorStop(1f, CrystalBallScreenColors.Underglow.copy(alpha = 0f))
            }
        innerRim =
            Gradient2D.radial(x, y, r * .78f, x, y, r).apply {
                addColorStop(0f, CrystalBallScreenColors.InnerRim.copy(alpha = 0f))
                addColorStop(1f, CrystalBallScreenColors.InnerRim)
            }
    }

    fun moved() {
        bodyKey = Float.NaN
    }

    private fun bake(r: Float, density: Float) {
        val px = r * density
        if (px == spritePx && haloCold != null) return
        spritePx = px
        val hs = ceil(px * 2.6f * 2).toInt()
        haloCold = halo(hs, CrystalBallScreenColors.HaloCold)
        haloWarm = halo(hs, CrystalBallScreenColors.HaloWarm)
        val bs = ceil(px * Pad * 2).toInt()
        under =
            Canvas2D.create(bs, bs)
                .apply {
                    val k = bs / (r * Pad * 2)
                    scale(k, k)
                    val x = r * Pad
                    val y = r * Pad
                    val sy = y + r * .74f
                    val by = y + r * 1.2f
                    fillStyle =
                        Gradient2D.linear(x - r, 0f, x + r, 0f).apply {
                            addColorStop(0f, CrystalBallScreenColors.Brass0)
                            addColorStop(.35f, CrystalBallScreenColors.Brass1)
                            addColorStop(.55f, CrystalBallScreenColors.Brass2)
                            addColorStop(1f, CrystalBallScreenColors.Brass3)
                        }
                    beginPath()
                    moveTo(x - r * .5f, sy)
                    lineTo(x + r * .5f, sy)
                    lineTo(x + r * .78f, by)
                    lineTo(x - r * .78f, by)
                    closePath()
                    fill()
                    beginPath()
                    ellipse(x, by, r * .8f, r * .14f, 0f, 0f, TAU)
                    fill()
                    fillStyle =
                        Gradient2D.radial(x - r * .25f, y - r * .3f, r * .05f, x, y, r).apply {
                            addColorStop(0f, CrystalBallScreenColors.GlassHi)
                            addColorStop(.62f, CrystalBallScreenColors.GlassMid)
                            addColorStop(1f, CrystalBallScreenColors.GlassRim)
                        }
                    beginPath()
                    arc(x, y, r, 0f, TAU)
                    fill()
                }
                .bitmap
        over =
            Canvas2D.create(bs, bs)
                .apply {
                    val k = bs / (r * Pad * 2)
                    scale(k, k)
                    val x = r * Pad
                    val y = r * Pad
                    strokeStyle = Color.White.copy(alpha = .22f)
                    lineWidth = .8f
                    beginPath()
                    arc(x, y, r - .4f, 0f, TAU)
                    stroke()
                    save()
                    translate(x - r * .38f, y - r * .43f)
                    rotate(-.65f)
                    fillStyle =
                        Gradient2D.radial(0f, 0f, 0f, 0f, 0f, r * .3f).apply {
                            addColorStop(0f, Color.White.copy(alpha = .82f))
                            addColorStop(1f, Color.White.copy(alpha = 0f))
                        }
                    beginPath()
                    ellipse(0f, 0f, r * .3f, r * .17f, 0f, 0f, TAU)
                    fill()
                    restore()
                    fillStyle = Color.White.copy(alpha = .5f)
                    beginPath()
                    arc(x + r * .42f, y + r * .38f, r * .06f, 0f, TAU)
                    fill()
                }
                .bitmap
    }

    private fun halo(size: Int, heart: Color): ImageBitmap =
        Canvas2D.create(size, size)
            .apply {
                val c = size / 2f
                val r = size / 2f / 2.6f
                fillStyle =
                    Gradient2D.radial(c, c, r * .8f, c, c, r * 2.6f).apply {
                        addColorStop(0f, heart.copy(alpha = .55f))
                        addColorStop(.45f, CrystalBallScreenColors.HaloOuter.copy(alpha = .28f))
                        addColorStop(1f, CrystalBallScreenColors.HaloOuter.copy(alpha = 0f))
                    }
                beginPath()
                arc(c, c, r * 2.6f, 0f, TAU)
                fill()
            }
            .bitmap

    private fun tint(colors: CrystalBallScreenColors) {
        if (tinted === colors) return
        tinted = colors
        wispHead = unitBlob(colors.wispFrom)
        amberGlow = unitBlob(colors.amber.copy(alpha = .38f))
    }

    fun Canvas2D.drawWisps(state: CrystalBallState, colors: CrystalBallScreenColors) {
        tint(colors)
        val dark = colors.dark
        for (w in state.wisps) {
            val q = ((state.now - w.t0) / w.dur).coerceIn(0f, 1f)
            val s = if (w.dir > 0) ease(q) else 1 - ease(q)
            val fade =
                (if (w.dir > 0) 1 - smooth(.8f, 1f, q)
                else smooth(0f, .12f, q) * (1 - smooth(.88f, 1f, q))) * state.dyingFade(w)
            drawWisp(state, w, s, fade, colors, dark)
        }
    }

    private val pts = FloatArray((WispN + 1) * 2)

    private fun Canvas2D.drawWisp(
        state: CrystalBallState,
        w: Wisp,
        s: Float,
        fade: Float,
        colors: CrystalBallScreenColors,
        dark: Boolean,
    ) {
        globalCompositeOperation = if (dark) "lighter" else "source-over"
        lineCap = "round"
        globalAlpha = 1f
        var n = 0
        for (k in 0..WispN) {
            val sk = s - k * .009f * w.dir
            if (sk < 0f || sk > 1f) break
            wispAt(state, w, sk)
            pts[n * 2] = wx
            pts[n * 2 + 1] = wy
            n++
        }
        for (pass in 0 until 2) {
            val wid = if (pass == 0) 7f else 2.6f
            val al = if (pass == 0) (if (dark) .16f else .12f) else (if (dark) .6f else .5f)
            for (k in 1 until n) {
                val u = k / WispN.toFloat()
                strokeStyle = wispColor(colors, u, (1 - u) * al * fade)
                lineWidth = lerp(wid, wid * .2f, u)
                beginPath()
                moveTo(pts[k * 2 - 2], pts[k * 2 - 1])
                lineTo(pts[k * 2], pts[k * 2 + 1])
                stroke()
            }
        }
        val hx: Float
        val hy: Float
        if (n > 0) {
            hx = pts[0]
            hy = pts[1]
        } else {
            wispAt(state, w, s)
            hx = wx
            hy = wy
        }
        save()
        translate(hx, hy)
        scale(14f, 14f)
        globalAlpha = (if (dark) .55f else .36f) * fade
        fillStyle = wispHead
        beginPath()
        arc(0f, 0f, 1f, 0f, TAU)
        fill()
        restore()
        globalCompositeOperation = "source-over"
    }

    private var wx = 0f
    private var wy = 0f

    private fun wispAt(state: CrystalBallState, w: Wisp, s: Float) {
        val r = state.ballR
        val bx = state.ball.x
        val by = state.ball.y
        val a = w.a0 + s * TAU * 1.05f * w.spin
        val rr = r * (.7f + 2.6f * sin(min(1f, s * 1.4f) * PI.toFloat() * .5f))
        val ca = cos(a)
        val ox = bx + ca * rr * (if (ca < 0) .5f else 1f)
        val oy = by + sin(a) * rr * .85f
        val k = smooth(.36f, 1f, s)
        wx = lerp(ox, w.tx, k)
        wy = lerp(oy, w.ty, k)
    }

    private fun wispColor(colors: CrystalBallScreenColors, u: Float, a: Float): Color =
        lerp(colors.wispFrom, colors.wispTo, u).copy(alpha = a.coerceIn(0f, 1f))

    fun Canvas2D.drawFlights(
        state: CrystalBallState,
        colors: CrystalBallScreenColors,
        measurer: TextMeasurer,
        letterSize: Float,
        density: Float,
    ) {
        if (state.flights.isEmpty()) return
        tint(colors)
        textMeasurer = measurer
        textResolution = density
        font = "400 ${letterSize}px sans-serif"
        textAlign = "center"
        textBaseline = "middle"
        if (glyphSize != letterSize * density || glyphMeasurer !== measurer) {
            glyphs.clear()
            glyphSize = letterSize * density
            glyphMeasurer = measurer
        }
        val ex = state.ball.x
        val ey = state.ball.y
        for (p in state.flights) {
            val raw = (state.now - p.t0) / p.dur
            if (raw < 0f) {
                // Drawn where the glyph was until it leaves, as the field drops its glyphs on the
                // same frame, so nothing blinks.
                if (!p.peel) {
                    globalAlpha = 1f
                    fillStyle = colors.ink
                    fillText(glyph(p.ch), p.sx, p.sy)
                }
                continue
            }
            val q = raw.coerceIn(0f, 1f)
            val e = ease3(q)
            val cx = (p.sx + ex) / 2
            val cy = min(p.sy, ey) - p.lift
            val x = (1 - e) * (1 - e) * p.sx + 2 * (1 - e) * e * cx + e * e * ex
            val y = (1 - e) * (1 - e) * p.sy + 2 * (1 - e) * e * cy + e * e * ey
            val sc = lerp(1f, .32f, e)
            val warmK = smooth(0f, .55f, q)
            val al = 1 - smooth(.72f, 1f, q)
            save()
            translate(x, y)
            scale(sc, sc)
            if (warmK > 0f) {
                save()
                scale(14f, 14f)
                globalAlpha = warmK * al
                fillStyle = amberGlow
                beginPath()
                arc(0f, 0f, 1f, 0f, TAU)
                fill()
                restore()
            }
            val laid = glyph(p.ch)
            if (warmK < 1f) {
                globalAlpha = al * (1 - warmK)
                fillStyle = colors.ink
                fillText(laid, 0f, 0f)
            }
            globalAlpha = al * warmK
            fillStyle = colors.amber
            fillText(laid, 0f, 0f)
            restore()
        }
        globalAlpha = 1f
    }

    private fun Canvas2D.glyph(ch: Char) = glyphs.getOrPut(ch) { layoutText(ch.toString()) }

    private companion object {
        // The sprites reach past the glass to the stand's foot, 1.34 radii below the centre.
        const val Pad = 1.4f
        const val WispN = 40
    }
}
