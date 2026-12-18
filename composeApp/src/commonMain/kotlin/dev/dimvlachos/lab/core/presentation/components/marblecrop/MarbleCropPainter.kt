package dev.dimvlachos.lab.core.presentation.components.marblecrop

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.Pattern2D
import dev.dimvlachos.lab.core.presentation.ui.MarbleCropColors
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal class MarbleCropPainter {
    // The face's outline: the top, right, bottom and left runs, one after the other, as x, y.
    private var pts = FloatArray(1024)
    private val runStart = IntArray(5)
    private var faceL = 0f
    private var faceT = 0f
    private var faceR = 0f
    private var faceB = 0f

    private var pattern: Pattern2D? = null
    private var patternFor: ImageBitmap? = null

    private val dustGlow =
        Gradient(0f, 0f, 1f).apply {
            stops += 0f to Color(250, 246, 238)
            stops += 1f to Color(250, 246, 238, 0)
        }
    private val sheenGlow =
        Gradient(0f, 0f, 1f).apply {
            stops += 0f to Color(255, 252, 244)
            stops += 1f to Color(255, 252, 244, 0)
        }

    // A radial gradient of radius 1 round the origin, drawn scaled, so a puff of dust or the
    // sheen's glow makes no new shader each frame.
    private class Gradient(val x: Float, val y: Float, val r: Float) {
        val stops = mutableListOf<Pair<Float, Color>>()
        private var made: Any? = null

        fun style(c: Canvas2D): Any =
            made
                ?: c.createRadialGradient(x, y, 0f, x, y, r)
                    .also { g -> stops.forEach { (o, col) -> g.addColorStop(o, col) } }
                    .also { made = it }
    }

    private class ChiselStyles(c: Canvas2D) {
        val blade =
            c.createLinearGradient(0f, -3.4f, 0f, 3.4f).apply {
                addColorStop(0f, "#4f565e")
                addColorStop(.38f, "#f4f7f9")
                addColorStop(.55f, MarbleCropColors.ChiselSteel)
                addColorStop(1f, "#5c636b")
            }
        val ferrule =
            c.createLinearGradient(0f, -3.6f, 0f, 3.6f).apply {
                addColorStop(0f, "#6e501a")
                addColorStop(.4f, MarbleCropColors.ChiselBrass)
                addColorStop(1f, "#7d5c20")
            }
        val handle =
            c.createLinearGradient(0f, -3.9f, 0f, 3.9f).apply {
                addColorStop(0f, "#3e2414")
                addColorStop(.35f, MarbleCropColors.ChiselWalnut)
                addColorStop(.6f, "#5e3a20")
                addColorStop(1f, "#2e1a0e")
            }
    }

    private var chiselStyles: ChiselStyles? = null

    private val chipPaint = Paint()
    private val chipShape = Path()
    private var chipShaderFor: ImageBitmap? = null

    fun draw(
        c: Canvas2D,
        s: MarbleCropState,
        stone: MarbleStoneArt,
        shadow: ImageBitmap,
        dark: Boolean,
        withChips: Boolean = true,
    ) {
        val p = s.photo
        val sl = s.slab
        val pad = MarbleStone.ShadowPad
        c.drawImage(shadow, sl.x - pad, sl.y - pad, sl.w + 2 * pad, sl.h + 2 * pad)
        c.save()
        c.beginPath()
        c.roundRect(sl.x, sl.y, sl.w, sl.h, 5f)
        c.clip()
        c.drawImage(stone.marble, sl.x, sl.y, sl.w, sl.h)
        faceGeometry(s)
        val cutAny = MarbleSide.entries.any { offset(s, it) > .3f }
        if (cutAny) {
            c.save()
            c.beginPath()
            c.rect(p.x, p.y, p.w, p.h)
            facePath(c)
            c.clip("evenodd")
            c.drawImage(stone.rough, sl.x, sl.y, sl.w, sl.h)
            faceShadow(c)
            c.lineWidth = 2f
            c.strokeStyle = "rgba(255,252,246,.75)"
            c.beginPath()
            c.moveTo(p.x + p.w, p.y)
            c.lineTo(p.x + p.w, p.y + p.h)
            c.lineTo(p.x, p.y + p.h)
            c.stroke()
            c.strokeStyle = "rgba(70,58,46,.4)"
            c.beginPath()
            c.moveTo(p.x, p.y + p.h)
            c.lineTo(p.x, p.y)
            c.lineTo(p.x + p.w, p.y)
            c.stroke()
            c.restore()
        }
        c.save()
        c.beginPath()
        c.rect(p.x, p.y, p.w, p.h)
        c.clip()
        c.beginPath()
        facePath(c)
        c.clip()
        c.drawImage(stone.photo, p.x, p.y, p.w, p.h)
        grid(c, s)
        bevel(c, s, stone)
        sheen(c, s)
        c.restore()
        // In the dark, the white block sits a little lower in brightness so it never glares.
        if (dark) {
            c.fillStyle = "rgba(10,9,8,.14)"
            c.fillRect(sl.x, sl.y, sl.w, sl.h)
        }
        c.restore()
        c.lineWidth = 1f
        c.strokeStyle = "rgba(255,255,255,.7)"
        c.beginPath()
        c.moveTo(sl.x + 3, sl.y + sl.h - 1)
        c.lineTo(sl.x + .5f, sl.y + 3)
        c.lineTo(sl.x + sl.w - 3, sl.y + .5f)
        c.stroke()
        if (withChips) drawChips(c, s, stone, dark)
        drawChisels(c, s)
    }

    private fun offset(s: MarbleCropState, side: MarbleSide): Float {
        val v = s.visible(side)
        return when (side) {
            MarbleSide.T -> v * s.photo.h
            MarbleSide.B -> (1 - v) * s.photo.h
            MarbleSide.L -> v * s.photo.w
            MarbleSide.R -> (1 - v) * s.photo.w
        }
    }

    private fun faceGeometry(s: MarbleCropState) {
        val p = s.photo
        val l = p.x + s.visible(MarbleSide.L) * p.w
        val t = p.y + s.visible(MarbleSide.T) * p.h
        val r = p.x + s.visible(MarbleSide.R) * p.w
        val b = p.y + s.visible(MarbleSide.B) * p.h
        faceL = l
        faceT = t
        faceR = r
        faceB = b
        fun j(side: MarbleSide, u: Float, e: Float): Float {
            val k = s.jag(side)
            if (k <= .03f) return 0f
            val off = side.ordinal * 40.0
            return k * (.15f + .85f * MarbleNoise.vn(u * .33 + off, e * .5).toFloat())
        }
        val nx = max(2, ceil((r - l) / 3f).toInt())
        val ny = max(2, ceil((b - t) / 3f).toInt())
        val need = 2 * (2 * (nx + 1) + 2 * (ny + 1))
        if (pts.size < need) pts = FloatArray(need * 2)
        var n = 0
        fun put(x: Float, y: Float) {
            pts[2 * n] = x
            pts[2 * n + 1] = y
            n++
        }
        runStart[0] = 0
        for (i in 0..nx) {
            val x = l + (r - l) * i / nx
            put(x, t - j(MarbleSide.T, x, t))
        }
        runStart[1] = n
        for (i in 0..ny) {
            val y = t + (b - t) * i / ny
            put(r + j(MarbleSide.R, y, r), y)
        }
        runStart[2] = n
        for (i in 0..nx) {
            val x = r + (l - r) * i / nx
            put(x, b + j(MarbleSide.B, x, b))
        }
        runStart[3] = n
        for (i in 0..ny) {
            val y = b + (t - b) * i / ny
            put(l - j(MarbleSide.L, y, l), y)
        }
        runStart[4] = n
    }

    private fun facePath(c: Canvas2D, dx: Float = 0f, dy: Float = 0f) {
        for (i in 0 until runStart[4]) {
            val x = pts[2 * i] + dx
            val y = pts[2 * i + 1] + dy
            if (i == 0) c.moveTo(x, y) else c.lineTo(x, y)
        }
        c.closePath()
    }

    private fun sidePath(
        c: Canvas2D,
        side: MarbleSide,
        ox: Float = 0f,
        oy: Float = 0f,
        k: Float = 1f,
    ) {
        c.beginPath()
        for (i in runStart[side.ordinal] until runStart[side.ordinal + 1]) {
            val x = (pts[2 * i] - ox) * k
            val y = (pts[2 * i + 1] - oy) * k
            if (i == runStart[side.ordinal]) c.moveTo(x, y) else c.lineTo(x, y)
        }
    }

    // The shadow the face casts onto the channel floor: the prototype's 10 px blur offset by
    // (3, 4.5) px at its 1.5 px a dp, built from a few widening strokes instead of a blur every
    // frame.
    private fun faceShadow(c: Canvas2D) {
        c.lineJoin = "round"
        for (i in 8 downTo 1) {
            c.beginPath()
            facePath(c, 2f, 3f)
            c.lineWidth = i * 1.25f
            c.strokeStyle = FaceShade
            c.stroke()
        }
        c.beginPath()
        facePath(c, 2f, 3f)
        c.fillStyle = FaceShade
        c.fill()
    }

    private fun grid(c: Canvas2D, s: MarbleCropState) {
        val g = s.grid
        if (g <= .01f) return
        val gw = faceR - faceL
        val gh = faceB - faceT
        val dark = Color(30, 22, 14).copy(alpha = .32f * g)
        val light = Color(255, 250, 240).copy(alpha = .4f * g)
        for (k in 1 until 3) {
            val x = faceL + gw * k / 3
            val y = faceT + gh * k / 3
            c.fillStyle = dark
            c.fillRect(x - .5f, faceT, 1f, gh)
            c.fillRect(faceL, y - .5f, gw, 1f)
            c.fillStyle = light
            c.fillRect(x + .5f, faceT, 1f, gh)
            c.fillRect(faceL, y + .5f, gw, 1f)
        }
    }

    private fun bevel(c: Canvas2D, s: MarbleCropState, stone: MarbleStoneArt) {
        if (patternFor !== stone.marble) {
            pattern = c.createPattern(stone.marble)
            patternFor = stone.marble
        }
        val sl = s.slab
        val ts = stone.scale
        for (side in BevelOrder) {
            val o = offset(s, side)
            if (o < .3f) continue
            val band = (o / 9f).coerceIn(0f, 1f)
            val bw = 4.6f * band + .6f
            c.globalAlpha = min(1f, band * 1.4f)
            c.lineJoin = "round"
            // The stone's own texture along the cut: drawn in the texture's pixels, so the pattern
            // lands on the slab where the marble is.
            c.save()
            c.translate(sl.x, sl.y)
            c.scale(1f / ts, 1f / ts)
            sidePath(c, side, sl.x, sl.y, ts)
            c.lineWidth = bw * 2 * ts
            c.strokeStyle = pattern!!
            c.stroke()
            c.restore()
            sidePath(c, side)
            c.lineWidth = bw * 2
            c.strokeStyle = BevelTint[side.ordinal]
            c.stroke()
            c.lineWidth = 1.4f
            c.strokeStyle = "rgba(60,48,36,.35)"
            c.stroke()
            c.globalAlpha = 1f
        }
    }

    private fun sheen(c: Canvas2D, s: MarbleCropState) {
        val p = s.sheen
        if (p < 0f) return
        val bell = sin(PI.toFloat() * p.coerceIn(0f, 1f))
        val gw = faceR - faceL
        val gh = faceB - faceT
        var d = p * 2 * (gw + gh)
        val px: Float
        val py: Float
        if (d < gw) {
            px = faceL + d
            py = faceT
        } else if (d - gw < gh) {
            d -= gw
            px = faceR
            py = faceT + d
        } else if (d - gw - gh < gw) {
            d -= gw + gh
            px = faceR - d
            py = faceB
        } else {
            d -= 2 * gw + gh
            px = faceL
            py = faceB - d
        }
        c.save()
        c.beginPath()
        facePath(c)
        c.rect(faceL + 7, faceT + 7, max(0f, gw - 14), max(0f, gh - 14))
        c.clip("evenodd")
        c.globalAlpha = .75f * bell
        c.translate(px, py)
        c.scale(34f, 34f)
        c.fillStyle = sheenGlow.style(c)
        c.fillRect(-36f / 34f, -36f / 34f, 72f / 34f, 72f / 34f)
        c.restore()
        val sx = faceL - gw * .6f + (gw * 2.2f) * p
        val lg = c.createLinearGradient(sx - gw * .35f, faceT, sx + gw * .35f, faceB)
        lg.addColorStop(0f, "rgba(255,250,240,0)")
        lg.addColorStop(.5f, Color(255, 250, 240).copy(alpha = .13f * bell))
        lg.addColorStop(1f, "rgba(255,250,240,0)")
        c.fillStyle = lg
        c.fillRect(faceL, faceT, gw, gh)
    }

    private fun chipPath(c: Canvas2D, pts: FloatArray, sc: Float) {
        c.beginPath()
        for (i in 0 until pts.size / 2) {
            val x = pts[2 * i] * sc
            val y = pts[2 * i + 1] * sc
            if (i == 0) c.moveTo(x, y) else c.lineTo(x, y)
        }
        c.closePath()
    }

    private fun drawChips(c: Canvas2D, s: MarbleCropState, stone: MarbleStoneArt, dark: Boolean) {
        val glow = dustGlow.style(c)
        for (d in s.dust) {
            val a = d.a * if (dark) .16f else .22f
            if (a <= .002f) continue
            c.save()
            c.globalAlpha = a
            c.translate(d.x, d.y)
            c.scale(d.r, d.r)
            c.fillStyle = glow
            c.fillRect(-1f, -1f, 2f, 2f)
            c.restore()
        }
        for (k in s.chips) {
            if (k.alpha <= .01f || !k.visible) continue
            val sc = k.scale
            val lift = k.z
            c.save()
            c.globalAlpha = k.alpha
            c.translate(k.x + lift * .22f + 1.2f, k.y + lift * .32f + 1.8f)
            c.rotate(k.rotation)
            c.fillStyle = ChipShadow.copy(alpha = .26f / (1 + lift * .02f))
            chipPath(c, k.points, sc * (1 + lift * .004f))
            c.fill()
            c.restore()
            c.save()
            c.globalAlpha = k.alpha
            c.translate(k.x, k.y - lift * .55f)
            c.rotate(k.rotation)
            c.save()
            c.translate(.4f, 1.5f)
            chipPath(c, k.points, sc)
            c.fillStyle = MarbleCropColors.ChipEdge
            c.fill()
            c.restore()
            chipPath(c, k.points, sc)
            if (k.stone) {
                c.fillStyle = Color(k.tone)
                c.fill()
            } else {
                photoChip(c, k, sc, stone)
            }
            c.lineWidth = .5f
            c.strokeStyle = "rgba(255,253,248,.45)"
            c.stroke()
            c.restore()
        }
    }

    // Filled with the photo as a shader rather than clipped to it: hundreds of chips each frame
    // would each make a clip path.
    private fun photoChip(c: Canvas2D, k: Chip, sc: Float, stone: MarbleStoneArt) {
        if (chipShaderFor !== stone.photo) {
            chipPaint.shader = ImageShader(stone.photo, TileMode.Clamp, TileMode.Clamp)
            chipShaderFor = stone.photo
        }
        val ts = stone.scale
        val pts = k.points
        chipShape.reset()
        for (i in 0 until pts.size / 2) {
            val x = (pts[2 * i] + k.photoX) * ts
            val y = (pts[2 * i + 1] + k.photoY) * ts
            if (i == 0) chipShape.moveTo(x, y) else chipShape.lineTo(x, y)
        }
        chipShape.close()
        chipPaint.alpha = k.alpha
        c.drawUnder { canvas ->
            canvas.translate(-k.photoX * sc, -k.photoY * sc)
            canvas.scale(sc / ts, sc / ts)
            canvas.drawPath(chipShape, chipPaint)
        }
    }

    private fun drawChisels(c: Canvas2D, s: MarbleCropState) {
        val st = chiselStyles ?: ChiselStyles(c).also { chiselStyles = it }
        for (id in Chisel.entries) {
            val h = s.handle(id)
            val on = s.lift(id)
            val sc = (if (id.corner) .82f else 1f) * (1 + .14f * on)
            c.save()
            c.translate(h.x, h.y)
            c.rotate(h.angle)
            c.scale(sc, sc)
            c.save()
            c.translate(lerp(2f, 3.5f, on), lerp(2.6f, 4.5f, on))
            c.fillStyle = ChiselShadow.copy(alpha = lerp(.3f, .22f, on))
            c.beginPath()
            c.moveTo(-1f, -2.8f)
            c.lineTo(13f, -3.6f)
            c.lineTo(27f, -3.9f)
            c.lineTo(27f, 3.9f)
            c.lineTo(13f, 3.6f)
            c.lineTo(-1f, 2.8f)
            c.closePath()
            c.fill()
            c.restore()
            c.fillStyle = st.blade
            c.beginPath()
            c.moveTo(-1f, -3f)
            c.lineTo(12.5f, -2.6f)
            c.lineTo(12.5f, 2.6f)
            c.lineTo(-1f, 3f)
            c.closePath()
            c.fill()
            c.strokeStyle = "rgba(25,28,34,.6)"
            c.lineWidth = .5f
            c.stroke()
            c.fillStyle = "rgba(255,255,255,.7)"
            c.fillRect(-1f, -3f, 2.4f, 6f)
            c.fillStyle = "rgba(40,44,50,.35)"
            c.fillRect(1.4f, -3f, .5f, 6f)
            c.fillStyle = st.ferrule
            c.beginPath()
            c.roundRect(12.3f, -3.6f, 2.6f, 7.2f, .8f)
            c.fill()
            c.fillStyle = st.handle
            c.beginPath()
            c.roundRect(14.7f, -3.9f, 12.3f, 7.8f, 3.6f)
            c.fill()
            c.strokeStyle = "rgba(255,220,180,.16)"
            c.lineWidth = .45f
            c.beginPath()
            c.moveTo(16f, -1.6f)
            c.lineTo(26f, -1.9f)
            c.moveTo(16.5f, .9f)
            c.lineTo(25.5f, .7f)
            c.stroke()
            c.restore()
        }
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    private companion object {
        val BevelOrder = listOf(MarbleSide.B, MarbleSide.R, MarbleSide.L, MarbleSide.T)

        // By side, T R B L.
        val BevelTint =
            listOf(
                "rgba(255,255,255,.38)",
                "rgba(60,46,32,.16)",
                "rgba(60,46,32,.3)",
                "rgba(255,255,255,.18)",
            )

        // The prototype's rgba(45,34,22,.7) shadow, built up a little at a time.
        val FaceShade = Color(45, 34, 22).copy(alpha = .08f)
        val ChipShadow = Color(35, 26, 16)
        val ChiselShadow = Color(25, 18, 10)
    }
}
