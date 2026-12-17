package dev.dimvlachos.lab.core.presentation.ui

import androidx.compose.ui.graphics.Color
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.components.underdrawing.ArtOutline
import dev.dimvlachos.lab.core.presentation.components.underdrawing.Contour
import dev.dimvlachos.lab.core.presentation.components.underdrawing.PostArt
import dev.dimvlachos.lab.core.presentation.components.underdrawing.SketchRandom
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

// The prototype's PAL. The pencil is opaque because each stroke sets its own alpha; [grain] is
// the paper's speckle.
internal class UnderDrawingColors(
    val paper: Color,
    val card: Color,
    val edge: Color,
    val shadow: Color,
    val pencil: Color,
    val ink: Color,
    val body: Color,
    val muted: Color,
    val line: Color,
    val accent: Color,
    val grain: Color,
) {
    internal companion object {
        val Light =
            UnderDrawingColors(
                paper = Color(0xFFF4F0E7),
                card = Color(0xFFFFFDF8),
                edge = Color(0x1A503C1E),
                shadow = Color(0x21463214),
                pencil = Color(0xFF3E3932),
                ink = Color(0xFF221E19),
                body = Color(0xFF4A433A),
                muted = Color(0xFF7D7366),
                line = Color(0xFFE3DCCD),
                accent = Color(0xFF3F5F86),
                grain = Color.Black,
            )
        val Dark =
            UnderDrawingColors(
                paper = Color(0xFF191714),
                card = Color(0xFF23211D),
                edge = Color(0x12FFFFFF),
                shadow = Color(0x80000000),
                pencil = Color(0xFFD6CEC0),
                ink = Color(0xFFEFE9DE),
                body = Color(0xFFCFC6B8),
                muted = Color(0xFFA39A8C),
                line = Color(0xFF2D2A24),
                accent = Color(0xFFA9C1E0),
                grain = Color.White,
            )
    }
}

internal class UnderDrawingPiece(val outline: ArtOutline, val paint: (Canvas2D) -> Unit)

// The paintings' colours are their own, the same in both themes.
internal object UnderDrawingArt {
    val Avatars =
        listOf(
            Color(0xFFB0674A),
            Color(0xFF4F7290),
            Color(0xFF7A8A3C),
            Color(0xFF8A5A8A),
            Color(0xFF3F7F7A),
            Color(0xFFB07A3C),
        )

    val Initials = Color(0xFFFFFAF0)

    fun piece(art: PostArt, w: Float, h: Float): UnderDrawingPiece =
        when (art) {
            PostArt.Ridge -> ridge(w, h)
            PostArt.Lake -> lake(w, h)
            PostArt.Orchard -> orchard(w, h)
            PostArt.Falls -> falls(w, h)
            PostArt.River -> river(w, h)
            PostArt.Cabin -> cabin(w, h)
        }

    fun outline(art: PostArt, w: Float, h: Float) = piece(art, w, h).outline

    private fun ridgeLine(
        w: Float,
        h: Float,
        base: Float,
        amp: Float,
        ph: Float,
        f: Float,
    ): FloatArray {
        val pts = ArrayList<Float>()
        var x = -8f
        val step = max(4f, w / 40f)
        while (x <= w + 8f) {
            val u = x / w
            pts += x
            pts +=
                h *
                    (base -
                        amp *
                            (sin(u * f + ph) * .6f +
                                sin(u * f * 2.3f + ph * 1.7f) * .3f +
                                sin(u * f * 5.1f + ph * .3f) * .1f))
            x += step
        }
        return pts.toFloatArray()
    }

    private fun Canvas2D.wash(path: Canvas2D.() -> Unit, fill: String, edge: String?) {
        save()
        fillStyle = fill
        globalAlpha = .82f
        path()
        fill()
        globalAlpha = .35f
        translate(.9f, .6f)
        path()
        fill()
        restore()
        if (edge != null) {
            save()
            strokeStyle = edge
            globalAlpha = .35f
            lineWidth = 1.3f
            path()
            stroke()
            restore()
        }
    }

    private fun polyPath(pts: FloatArray, down: Boolean, w: Float, h: Float): Canvas2D.() -> Unit =
        {
            beginPath()
            moveTo(pts[0], pts[1])
            for (i in 0 until pts.size / 2) lineTo(pts[2 * i], pts[2 * i + 1])
            if (down) {
                lineTo(w + 10f, h + 10f)
                lineTo(-10f, h + 10f)
            }
            closePath()
        }

    private fun Canvas2D.disc(x: Float, y: Float, r: Float) {
        beginPath()
        arc(x, y, r, 0f, 7f)
    }

    private fun ridge(w: Float, h: Float): UnderDrawingPiece {
        val r = SketchRandom(11)
        val ridges =
            (0..3).map { k ->
                ridgeLine(w, h, .44f + k * .15f, .1f - k * .012f, r.next() * 6, 3f + k * .8f)
            }
        val sx = w * .7f
        val sy = h * .34f
        val sr = h * .075f
        val outline =
            ArtOutline(ridges.map { Contour.Poly(it) } + Contour.Circle(sx, sy, sr), sx, sy)
        return UnderDrawingPiece(outline) { g ->
            val gr = g.createLinearGradient(0f, 0f, 0f, h * .6f)
            gr.addColorStop(0f, "#f2d2b6")
            gr.addColorStop(.55f, "#f7e3c6")
            gr.addColorStop(1f, "#d6e3ea")
            g.fillStyle = gr
            g.fillRect(0f, 0f, w, h)
            g.fillStyle = "rgba(255,246,226,.95)"
            g.disc(sx, sy, sr)
            g.fill()
            g.fillStyle = "rgba(255,240,210,.35)"
            g.disc(sx, sy, sr * 2.2f)
            g.fill()
            val cols = listOf("#adc0d2", "#839fbd", "#5a7ba0", "#30496b")
            ridges.forEachIndexed { k, line ->
                g.wash(polyPath(line, true, w, h), cols[k], "#24364f")
                val y = h * (.5f + k * .15f)
                val m = g.createLinearGradient(0f, y - h * .05f, 0f, y + h * .08f)
                m.addColorStop(0f, Color(250, 244, 236, 0))
                m.addColorStop(.5f, Color(250 / 255f, 244 / 255f, 236 / 255f, .45f - k * .08f))
                m.addColorStop(1f, Color(250, 244, 236, 0))
                g.fillStyle = m
                g.fillRect(0f, y - h * .05f, w, h * .13f)
            }
        }
    }

    private fun lake(w: Float, h: Float): UnderDrawingPiece {
        val r = SketchRandom(23)
        val hor = h * .5f
        val hill = ridgeLine(w, h, .4f, .06f, 1.2f, 2.6f)
        val pines = ArrayList<FloatArray>()
        var x = -4f
        while (x < w + 6f) {
            if (!(x > w * .42f && x < w * .64f)) {
                val ph = h * (.12f + r.next() * .14f)
                val pw = ph * .42f
                pines += floatArrayOf(x - pw / 2, hor, x, hor - ph, x + pw / 2, hor)
            }
            x += w * (.07f + r.next() * .05f)
        }
        val canoe = floatArrayOf(w * .48f, h * .72f, w * .55f, h * .755f, w * .66f, h * .72f)
        val contours =
            listOf(Contour.Poly(hill), Contour.Poly(floatArrayOf(-6f, hor, w + 6f, hor))) +
                pines.map { Contour.Poly(it) } +
                Contour.Poly(canoe)
        return UnderDrawingPiece(ArtOutline(contours, w * .5f, h * .38f)) { g ->
            var gr = g.createLinearGradient(0f, 0f, 0f, hor)
            gr.addColorStop(0f, "#cdb3d2")
            gr.addColorStop(.6f, "#efc3a8")
            gr.addColorStop(1f, "#f6cf8f")
            g.fillStyle = gr
            g.fillRect(0f, 0f, w, hor)
            gr = g.createLinearGradient(0f, hor, 0f, h)
            gr.addColorStop(0f, "#e8b98a")
            gr.addColorStop(.5f, "#b99db6")
            gr.addColorStop(1f, "#7f7398")
            g.fillStyle = gr
            g.fillRect(0f, hor, w, h - hor)
            g.wash(
                polyPath(hill + floatArrayOf(w + 8f, hor, -8f, hor), false, w, h),
                "#8e80a6",
                "#5d4f78",
            )
            for (p in pines) {
                g.wash(polyPath(p, false, w, h), "#2f403b", null)
                g.save()
                g.globalAlpha = .28f
                g.fillStyle = "#2f403b"
                g.beginPath()
                g.moveTo(p[0], hor)
                g.lineTo(p[2], hor + (hor - p[3]) * .8f)
                g.lineTo(p[4], hor)
                g.fill()
                g.restore()
            }
            g.fillStyle = "rgba(255,236,200,.45)"
            for (i in 0 until 9) {
                val y = hor + 4f + i * (h - hor) / 10f
                val rx = w * (.2f + r.next() * .5f)
                g.fillRect(rx, y, w * (.1f + r.next() * .25f), 1.2f)
            }
            g.wash(
                {
                    beginPath()
                    moveTo(canoe[0], canoe[1])
                    quadraticCurveTo(canoe[2], canoe[3] + h * .02f, canoe[4], canoe[5])
                    closePath()
                },
                "#5a2f22",
                null,
            )
            g.fillStyle = "#3c2a24"
            g.disc(w * .56f, h * .69f, h * .022f)
            g.fill()
        }
    }

    private fun orchard(w: Float, h: Float): UnderDrawingPiece {
        val r = SketchRandom(37)
        val far = ridgeLine(w, h, .44f, .05f, .4f, 2f)
        val near = ridgeLine(w, h, .64f, .05f, 2.2f, 1.6f)
        val bx = w * .6f
        val by = h * .45f
        val bw = w * .26f
        val bh = h * .2f
        val trees = ArrayList<FloatArray>()
        for (j in 0 until 2) {
            var x = w * .05f + j * w * .06f
            while (x < w * .54f) {
                trees += floatArrayOf(x, h * (.66f + j * .17f), h * (.075f + j * .012f))
                x += w * .13f
            }
        }
        val barn =
            floatArrayOf(
                bx,
                by + bh,
                bx,
                by,
                bx + bw / 2,
                by - bh * .55f,
                bx + bw,
                by,
                bx + bw,
                by + bh,
            )
        val contours =
            listOf(Contour.Poly(far), Contour.Poly(near), Contour.Poly(barn)) +
                trees.map { Contour.Circle(it[0], it[1], it[2]) }
        return UnderDrawingPiece(ArtOutline(contours, bx + bw / 2, by + bh / 2)) { g ->
            val gr = g.createLinearGradient(0f, 0f, 0f, h * .5f)
            gr.addColorStop(0f, "#cfe3ee")
            gr.addColorStop(1f, "#f6efd8")
            g.fillStyle = gr
            g.fillRect(0f, 0f, w, h)
            g.wash(polyPath(far, true, w, h), "#a7c27c", "#6f8f4a")
            g.wash(
                {
                    beginPath()
                    roundRect(bx, by, bw, bh, 1f)
                },
                "#b23b2c",
                "#6e1f17",
            )
            g.wash(
                polyPath(
                    floatArrayOf(bx - 2f, by, bx + bw / 2, by - bh * .55f, bx + bw + 2f, by),
                    false,
                    w,
                    h,
                ),
                "#7a2a22",
                null,
            )
            g.strokeStyle = "rgba(255,246,230,.85)"
            g.lineWidth = 1f
            val dx = bx + bw * .36f
            val dw = bw * .28f
            val dy = by + bh * .35f
            val dh = bh * .65f
            g.beginPath()
            g.rect(dx, dy, dw, dh)
            g.stroke()
            g.beginPath()
            g.moveTo(dx, dy)
            g.lineTo(dx + dw, dy + dh)
            g.moveTo(dx + dw, dy)
            g.lineTo(dx, dy + dh)
            g.stroke()
            g.wash(polyPath(near, true, w, h), "#6f9a4f", "#45682d")
            for (t in trees) {
                val tx = t[0]
                val ty = t[1]
                val tr = t[2]
                g.fillStyle = "#6b4a2f"
                g.fillRect(tx - 1f, ty, 2.2f, tr * 1.2f)
                g.wash({ disc(tx, ty, tr) }, "#4d7d39", "#2f5222")
                g.fillStyle = "#d4463a"
                for (k in 0 until 5) {
                    val a = r.next() * 6.28f
                    val d = r.next() * tr * .75f
                    g.disc(tx + cos(a) * d, ty + sin(a) * d, 1.4f)
                    g.fill()
                }
            }
        }
    }

    private fun falls(w: Float, h: Float): UnderDrawingPiece {
        val r = SketchRandom(51)
        val left =
            floatArrayOf(
                -6f,
                h * .1f,
                w * .38f,
                h * .16f,
                w * .42f,
                h * .7f,
                w * .3f,
                h * .82f,
                -6f,
                h * .8f,
            )
        val right =
            floatArrayOf(
                w + 6f,
                h * .06f,
                w * .6f,
                h * .14f,
                w * .57f,
                h * .72f,
                w * .72f,
                h * .8f,
                w + 6f,
                h * .78f,
            )
        val contours =
            listOf(
                Contour.Poly(left),
                Contour.Poly(right),
                Contour.Poly(floatArrayOf(w * .41f, h * .15f, w * .43f, h * .78f)),
                Contour.Poly(floatArrayOf(w * .59f, h * .14f, w * .57f, h * .78f)),
            )
        return UnderDrawingPiece(ArtOutline(contours, w * .5f, h * .2f)) { g ->
            var gr = g.createLinearGradient(0f, 0f, 0f, h)
            gr.addColorStop(0f, "#7fa565")
            gr.addColorStop(1f, "#2f5a3e")
            g.fillStyle = gr
            g.fillRect(0f, 0f, w, h)
            for (i in 0 until 40) {
                val red = 40f + r.next() * 40f
                val green = 90f + r.next() * 50f
                val blue = 50f + r.next() * 30f
                g.fillStyle = Color(red / 255f, green / 255f, blue / 255f, .35f)
                val cx = r.next() * w
                val cy = r.next() * h * .5f
                g.disc(cx, cy, 3f + r.next() * 6f)
                g.fill()
            }
            gr = g.createLinearGradient(w * .42f, 0f, w * .58f, 0f)
            gr.addColorStop(0f, "#cfe4e6")
            gr.addColorStop(.5f, "#f7fbfa")
            gr.addColorStop(1f, "#bfd9de")
            g.fillStyle = gr
            g.fillRect(w * .4f, h * .12f, w * .2f, h * .74f)
            g.strokeStyle = "rgba(120,160,170,.35)"
            g.lineWidth = .8f
            for (i in 0 until 9) {
                val x = w * (.42f + i * .019f)
                g.beginPath()
                g.moveTo(x, h * .15f)
                g.lineTo(x + r.next() * 2f - 1f, h * .8f)
                g.stroke()
            }
            g.wash(
                {
                    beginPath()
                    ellipse(w * .5f, h * .86f, w * .36f, h * .09f, 0f, 0f, 7f)
                },
                "#7fb6b2",
                "#4e8582",
            )
            g.fillStyle = "rgba(255,255,255,.7)"
            g.beginPath()
            g.ellipse(w * .5f, h * .86f - h * .02f, w * .14f, h * .035f, 0f, 0f, 7f)
            g.fill()
            g.wash(polyPath(left, false, w, h), "#6d6355", "#3d352c")
            g.wash(polyPath(right, false, w, h), "#7a6e5f", "#3d352c")
        }
    }

    private fun pineRow(
        r: SketchRandom,
        w: Float,
        h: Float,
        base: Float,
        skip: (Float) -> Boolean,
    ): List<FloatArray> {
        val pines = ArrayList<FloatArray>()
        var x = -4f
        while (x < w + 6f) {
            if (!skip(x)) {
                val ph = h * (.1f + r.next() * .12f)
                val pw = ph * .42f
                pines += floatArrayOf(x - pw / 2, base, x, base - ph, x + pw / 2, base)
            }
            x += w * (.06f + r.next() * .05f)
        }
        return pines
    }

    private fun river(w: Float, h: Float): UnderDrawingPiece {
        val r = SketchRandom(63)
        val far = ridgeLine(w, h, .34f, .08f, r.next() * 6, 2.4f)
        val near = ridgeLine(w, h, .5f, .06f, r.next() * 6, 3.4f)
        val bank = h * .56f
        val left = floatArrayOf(w * .47f, bank, w * .4f, h * .68f, w * .2f, h * .84f, -6f, h * .95f)
        val right =
            floatArrayOf(w * .55f, bank, w * .62f, h * .68f, w * .6f, h * .86f, w * .52f, h + 6f)
        val pines = pineRow(r, w, h, bank + 2f) { it > w * .4f && it < w * .62f }
        val tx = w * .44f
        val ty = h * .8f
        val tr = h * .05f
        val contours =
            listOf(Contour.Poly(far), Contour.Poly(near), Contour.Poly(left), Contour.Poly(right)) +
                pines.map { Contour.Poly(it) } +
                Contour.Circle(tx, ty, tr)
        return UnderDrawingPiece(ArtOutline(contours, w * .5f, h * .62f)) { g ->
            val gr = g.createLinearGradient(0f, 0f, 0f, h * .55f)
            gr.addColorStop(0f, "#f3d9bd")
            gr.addColorStop(.6f, "#efe6d2")
            gr.addColorStop(1f, "#d3e2e6")
            g.fillStyle = gr
            g.fillRect(0f, 0f, w, h)
            g.wash(polyPath(far, true, w, h), "#9fb2c6", "#4a5f7d")
            g.wash(polyPath(near, true, w, h), "#7e9a6a", "#4b6a3c")
            g.wash(
                {
                    beginPath()
                    moveTo(left[0], left[1])
                    for (i in 1 until left.size / 2) lineTo(left[2 * i], left[2 * i + 1])
                    for (i in right.size / 2 - 1 downTo 0) lineTo(right[2 * i], right[2 * i + 1])
                    closePath()
                },
                "#8fbccb",
                "#4e8296",
            )
            g.fillStyle = "rgba(255,246,226,.5)"
            for (i in 0 until 7) {
                val y = bank + 6f + i * (h - bank) / 8f
                val half = (y - bank) * .22f + 2f
                g.fillRect(w * .5f - half + r.next() * half, y, half * (.4f + r.next() * .5f), 1.1f)
            }
            for (p in pines) {
                g.wash(polyPath(p, false, w, h), "#2f403b", null)
            }
            g.wash({ disc(tx, ty, tr) }, "#d0643c", "#7a3220")
            g.fillStyle = "#8fbccb"
            g.disc(tx, ty, tr * .45f)
            g.fill()
        }
    }

    private fun cabin(w: Float, h: Float): UnderDrawingPiece {
        val r = SketchRandom(77)
        val ridge = ridgeLine(w, h, .38f, .09f, r.next() * 6, 2.8f)
        val ground = ridgeLine(w, h, .62f, .03f, r.next() * 6, 1.8f)
        val creek = ridgeLine(w, h, .84f, .025f, r.next() * 6, 3f)
        val cx = w * .3f
        val cy = h * .46f
        val cw = w * .3f
        val ch = h * .2f
        val house =
            floatArrayOf(
                cx,
                cy + ch,
                cx,
                cy,
                cx + cw / 2,
                cy - ch * .6f,
                cx + cw,
                cy,
                cx + cw,
                cy + ch,
            )
        val pines = pineRow(r, w, h, h * .68f) { it > cx - w * .06f && it < cx + cw + w * .06f }
        val contours =
            listOf(Contour.Poly(ridge), Contour.Poly(ground), Contour.Poly(house)) +
                pines.map { Contour.Poly(it) } +
                Contour.Poly(creek)
        return UnderDrawingPiece(ArtOutline(contours, cx + cw / 2, cy + ch / 2)) { g ->
            val gr = g.createLinearGradient(0f, 0f, 0f, h * .5f)
            gr.addColorStop(0f, "#c9b8d8")
            gr.addColorStop(.55f, "#efc8aa")
            gr.addColorStop(1f, "#f5dcb2")
            g.fillStyle = gr
            g.fillRect(0f, 0f, w, h)
            g.wash(polyPath(ridge, true, w, h), "#7f88aa", "#4b4f72")
            g.wash(polyPath(ground, true, w, h), "#8fae6c", "#5a7a3e")
            g.wash(
                {
                    beginPath()
                    rect(cx, cy, cw, ch)
                },
                "#8a5a3a",
                "#4a2e1c",
            )
            g.wash(
                polyPath(
                    floatArrayOf(cx - 2f, cy, cx + cw / 2, cy - ch * .6f, cx + cw + 2f, cy),
                    false,
                    w,
                    h,
                ),
                "#4e3a30",
                null,
            )
            g.fillStyle = "#ffd98a"
            g.fillRect(cx + cw * .14f, cy + ch * .3f, cw * .22f, ch * .28f)
            g.fillStyle = "#3a281c"
            g.fillRect(cx + cw * .58f, cy + ch * .36f, cw * .22f, ch * .64f)
            for (p in pines) {
                g.wash(polyPath(p, false, w, h), "#2f403b", null)
            }
            g.wash(polyPath(creek, true, w, h), "#86b3c0", "#4e8592")
            g.fillStyle = "rgba(255,246,226,.5)"
            for (i in 0 until 4) {
                val y = h * (.88f + i * .03f)
                g.fillRect(w * (.1f + r.next() * .6f), y, w * (.08f + r.next() * .14f), 1.1f)
            }
        }
    }
}
