package dev.dimvlachos.lab.core.presentation.components.underdrawing

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.text.TextMeasurer
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.components.underdrawing.UnderDrawingState.Companion.ease
import dev.dimvlachos.lab.core.presentation.components.underdrawing.UnderDrawingState.Companion.easeOut
import dev.dimvlachos.lab.core.presentation.components.underdrawing.UnderDrawingState.Companion.smooth
import dev.dimvlachos.lab.core.presentation.ui.UnderDrawingArt
import dev.dimvlachos.lab.core.presentation.ui.UnderDrawingColors
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal class UnderDrawingCardLayers(
    val pencil: ImageBitmap,
    val face: ImageBitmap,
    val paint: ImageBitmap,
    val dark: ImageBitmap,
    val avatar: ImageBitmap,
    val lines: List<ImageBitmap>,
)

internal class UnderDrawingLayers(
    val width: Float,
    val height: Float,
    val paper: ImageBitmap,
    val blobs: List<ImageBitmap>,
    val cards: List<UnderDrawingCardLayers>,
)

private class CanvasSink(private val c: Canvas2D) : PathSink {
    override fun moveTo(x: Float, y: Float) = c.moveTo(x, y)

    override fun lineTo(x: Float, y: Float) = c.lineTo(x, y)
}

private val PencilWidths = floatArrayOf(1.5f, .75f)
private val PencilAlphas = floatArrayOf(.2f, .55f)

private val SrcIn = Paint().apply { blendMode = BlendMode.SrcIn }

private fun bake(w: Float, h: Float, scale: Float, paint: Canvas2D.() -> Unit): ImageBitmap {
    val c = Canvas2D.create(ceil(w * scale).toInt(), ceil(h * scale).toInt())
    c.scale(scale, scale)
    c.paint()
    return c.bitmap.also { it.freeze() }
}

// Capped at 1.5× as the prototype's canvas is, as these layers are soft by nature. The pencil is
// the exception: it takes over from the live strokes at device density, so a softer copy would
// blur at the handover.
internal fun buildUnderDrawingLayers(
    layout: SketchLayout,
    colors: UnderDrawingColors,
    width: Float,
    height: Float,
    density: Float,
    measurer: TextMeasurer,
): UnderDrawingLayers {
    val s = min(1.5f, density)
    val paper =
        bake(width, height, s) {
            fillStyle = colors.paper
            fillRect(0f, 0f, width, height)
            val r = SketchRandom(5)
            val n = (width * height / 70f).toInt()
            for (i in 0 until n) {
                fillStyle = colors.grain.copy(alpha = .015f + r.next() * .03f)
                fillRect(r.next() * width, r.next() * height, 1f, 1f)
            }
            strokeStyle = colors.grain.copy(alpha = .025f)
            lineWidth = .6f
            for (i in 0 until 40) {
                val x = r.next() * width
                val y = r.next() * height
                beginPath()
                moveTo(x, y)
                quadraticCurveTo(
                    x + 6f,
                    y + r.next() * 6f - 3f,
                    x + 10f + r.next() * 8f,
                    y + r.next() * 4f - 2f,
                )
                stroke()
            }
        }
    val blobs =
        (0 until 3).map { v ->
            bake(64f, 64f, 1f) {
                val r = SketchRandom(91 + v)
                val ph0 = r.next() * 6
                val ph1 = r.next() * 6
                val ph2 = r.next() * 6
                fun shape(sc: Float) {
                    beginPath()
                    for (i in 0..40) {
                        val a = i / 40f * 6.283f
                        val rr =
                            64f *
                                .42f *
                                sc *
                                (1 +
                                    .1f * sin(a * 3 + ph0) +
                                    .06f * sin(a * 5 + ph1) +
                                    .04f * sin(a * 9 + ph2))
                        val x = 32f + cos(a) * rr
                        val y = 32f + sin(a) * rr
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    closePath()
                }
                fillStyle = Color.Black
                for (k in 0 until 5) {
                    globalAlpha = .28f
                    shape(1.12f - k * .05f)
                    fill()
                }
                globalAlpha = 1f
                shape(.88f)
                fill()
            }
        }
    val cards =
        layout.cards.map { card ->
            val morphing = card.morph.map { it.first }.toSet()
            val pencil =
                bake(width, card.h + 24f, density) {
                    translate(0f, -(card.y - 12f))
                    pencilPass(card.strokes.filter { it !in morphing }, colors.pencil, 1f) {
                        1f
                    }
                }
            val face =
                bake(width, card.h + 24f, s) {
                    setShadowColor(colors.shadow)
                    shadowBlur = 12f
                    shadowOffsetY = 3f
                    fillStyle = colors.card
                    beginPath()
                    roundRect(card.x, 12f, card.w, card.h, CardRadius)
                    fill()
                    setShadowColor(Color.Transparent)
                    shadowBlur = 0f
                    shadowOffsetY = 0f
                    strokeStyle = colors.edge
                    lineWidth = 1f
                    beginPath()
                    roundRect(card.x + .5f, 12.5f, card.w - 1f, card.h - 1f, CardRadius)
                    stroke()
                }
            val pw = card.photoW
            val ph = card.photoH
            val piece = UnderDrawingArt.piece(card.post.art, pw, ph)
            val paint =
                bake(pw, ph, s) {
                    save()
                    beginPath()
                    roundRect(0f, 0f, pw, ph, card.photoRadius)
                    clip()
                    piece.paint(this)
                    val r = SketchRandom(7 + card.index)
                    val n = (pw * ph / 18f).toInt()
                    for (k in 0 until n) {
                        fillStyle = if (r.next() < .5f) WashDark else WashLight
                        fillRect(r.next() * pw, r.next() * ph, 1f, 1f)
                    }
                    restore()
                }
            val dark =
                Canvas2D.create(paint.width, paint.height).run {
                    drawImage(paint, 0f, 0f)
                    globalCompositeOperation = "source-atop"
                    fillStyle = WetEdge
                    fillRect(0f, 0f, paint.width.toFloat(), paint.height.toFloat())
                    bitmap.also { it.freeze() }
                }
            val ar = card.avatarR
            val avatar =
                bake(ar * 2, ar * 2, s) {
                    fillStyle = card.post.avatarColor
                    beginPath()
                    arc(ar, ar, ar, 0f, 7f)
                    fill()
                    globalAlpha = .25f
                    fillStyle = Color.White
                    beginPath()
                    arc(ar * .75f, ar * .7f, ar * .55f, 0f, 7f)
                    fill()
                    globalAlpha = 1f
                    if (ar > 12f) {
                        textMeasurer = measurer
                        textResolution = s
                        fillStyle = UnderDrawingArt.Initials
                        font = "700 ${ar * .78f}px sans-serif"
                        textAlign = "center"
                        textBaseline = "middle"
                        fillText(card.post.initials, ar, ar + .5f)
                    }
                }
            val px = layout.pixels
            val lines =
                card.lines.map { ln ->
                    bake(ln.w, ln.h, px) {
                        beginPath()
                        rect(0f, 0f, ln.w, ln.h)
                        clip()
                        textResolution = px
                        textAlign = "left"
                        textBaseline = "top"
                        fillStyle = inkOf(ln.role, colors)
                        fillText(ln.block, 1f, -ln.block.getLineTop(ln.line) / px)
                    }
                }
            UnderDrawingCardLayers(pencil, face, paint, dark, avatar, lines)
        }
    return UnderDrawingLayers(width, height, paper, blobs, cards)
}

// The plain avatar takes over at av = 1, so by then the blob's solid core (at least .59 of its
// half-size) must cover the avatar, which reaches 1.42 radii from the seed: less leaves a faint rim
// that pops opaque.
private const val AvatarBlob = 2.8f

private fun inkOf(role: TextRole, colors: UnderDrawingColors) =
    when (role) {
        TextRole.Ink -> colors.ink
        TextRole.Body -> colors.body
        TextRole.Muted -> colors.muted
    }

private val WashDark = Color(40, 25, 10).copy(alpha = .05f)
private val WashLight = Color(255, 250, 240).copy(alpha = .06f)
private val WetEdge = Color(40, 24, 8).copy(alpha = .32f)

private inline fun Canvas2D.pencilPass(
    strokes: List<SketchStroke>,
    pencil: Color,
    alpha: Float,
    q: (Int) -> Float,
) {
    lineCap = "round"
    lineJoin = "round"
    beginPath()
    val sink = CanvasSink(this)
    for (k in strokes.indices) strokes[k].reveal(q(k), sink)
    for (p in 0 until 2) {
        lineWidth = PencilWidths[p]
        strokeStyle = pencil.copy(alpha = PencilAlphas[p] * alpha)
        stroke()
    }
}

private fun Canvas2D.morphPass(
    morph: List<Pair<SketchStroke, Float>>,
    m: Float,
    pencil: Color,
    alpha: Float,
) {
    lineCap = "round"
    lineJoin = "round"
    beginPath()
    val sink = CanvasSink(this)
    for ((s, rad) in morph) s.morph(m, rad, sink)
    for (p in 0 until 2) {
        lineWidth = PencilWidths[p]
        strokeStyle = pencil.copy(alpha = PencilAlphas[p] * alpha)
        stroke()
    }
}

private fun Canvas2D.drawSrcIn(image: ImageBitmap, x: Float, y: Float, w: Float, h: Float) {
    drawUnder { canvas ->
        canvas.translate(x, y)
        canvas.scale(w / image.width, h / image.height)
        canvas.drawImage(image, Offset.Zero, SrcIn)
    }
}

private fun Canvas2D.flood(
    card: SketchCard,
    layers: UnderDrawingCardLayers,
    blobs: List<ImageBitmap>,
    p: Float,
    alpha: Float,
) {
    for (pass in 0 until 2) {
        val k = if (pass == 0) 1f else .82f
        val src = if (pass == 0) layers.dark else layers.paint
        beginLayer(card.photoX, card.photoY, card.photoW, card.photoH, alpha)
        globalAlpha = 1f
        for (b in card.blobs) {
            val t = easeOut(((p - b.delay) / .3f).coerceIn(0f, 1f))
            if (t <= 0f) continue
            val r = b.r * t * k
            drawImage(blobs[b.v], card.photoX + b.x - r, card.photoY + b.y - r, r * 2, r * 2)
        }
        drawSrcIn(src, card.photoX, card.photoY, card.photoW, card.photoH)
        endLayer()
    }
}

internal fun Canvas2D.drawUnderDrawing(
    state: UnderDrawingState,
    layout: SketchLayout,
    layers: UnderDrawingLayers,
    colors: UnderDrawingColors,
    density: Float,
) {
    val w = layers.width
    val h = layers.height
    val off = state.pull
    val pm = (((state.scroll - off) % h) + h) % h
    val snap = (pm * density).roundToInt() / density
    globalAlpha = 1f
    drawImage(layers.paper, 0f, -snap, w, h)
    drawImage(layers.paper, 0f, h - snap, w, h)
    val pencil = colors.pencil
    if (off > 1f) {
        val q = (off / UnderDrawingState.PullThreshold).coerceIn(0f, 1f)
        val cx = w / 2
        val cy = layout.top + min(off / 2, 30f)
        val r = 10f
        lineCap = "round"
        lineJoin = "round"
        strokeStyle = pencil.copy(alpha = .25f + .6f * q)
        lineWidth = 1.4f
        beginPath()
        arc(cx, cy, r, -1.6f, -1.6f + q * 5.6f)
        stroke()
        if (q >= 1f) {
            val a = -1.6f + 5.6f
            val ex = cx + cos(a) * r
            val ey = cy + sin(a) * r
            beginPath()
            moveTo(ex - 4f, ey - 1f)
            lineTo(ex, ey)
            lineTo(ex + 1f, ey - 4.5f)
            stroke()
        }
    }
    val keep = state.keep
    val dy0 = off - state.scroll
    save()
    translate(0f, dy0)
    for (card in layout.cards) {
        if (card.y + dy0 > h + 20f) break
        if (card.y + card.h + 24f + dy0 < -20f) continue
        val i = card.index
        val cl = layers.cards[i]
        val crispA = state.crisp(i) * keep
        if (crispA > 0f) {
            globalAlpha = crispA
            drawImage(cl.face, 0f, card.y - 12f, w, card.h + 24f)
        }
        val flood = state.flood(i)
        if (flood > 0f && keep > 0f) {
            val wet = state.wet(i)
            if (wet < 1f) flood(card, cl, layers.blobs, flood, keep)
            if (wet > 0f) {
                globalAlpha = keep * wet
                drawImage(cl.paint, card.photoX, card.photoY, card.photoW, card.photoH)
            }
        }
        val av = state.avatar(i)
        if (av > 0f && keep > 0f) {
            val ar = card.avatarR
            val ax = card.avatarX - ar
            val ay = card.avatarY - ar
            if (av < 1f) {
                beginLayer(ax, ay, ar * 2, ar * 2, keep)
                globalAlpha = 1f
                val rb = ar * AvatarBlob * av
                drawImage(
                    layers.blobs[i % 3],
                    ax + ar * .7f - rb,
                    ay + ar * .7f - rb,
                    rb * 2,
                    rb * 2,
                )
                drawSrcIn(cl.avatar, ax, ay, ar * 2, ar * 2)
                endLayer()
            } else {
                globalAlpha = keep
                drawImage(cl.avatar, ax, ay, ar * 2, ar * 2)
            }
        }
        // The pencil sits over the paint, as in a real watercolour.
        val pen = 1f - crispA
        if (pen > .01f) {
            val sk = state.sketch(i)
            if (sk < 1f) {
                val n = card.strokes.size
                pencilPass(card.strokes, pencil, pen) { k -> (sk * (n + 4) - k).coerceIn(0f, 1f) }
            } else {
                globalAlpha = pen
                drawImage(cl.pencil, 0f, card.y - 12f, w, card.h + 24f)
                globalAlpha = 1f
                morphPass(
                    card.morph,
                    ease((crispA / .7f).coerceIn(0f, 1f)),
                    pencil,
                    1f - smooth(.55f, 1f, crispA),
                )
            }
            val hn = state.hatch[i]
            if (hn > 0f) {
                pencilPass(card.hatch, pencil, pen * .8f * keep) { k -> (hn - k).coerceIn(0f, 1f) }
            }
        }
        if (keep > 0f) {
            val px = layout.pixels
            for ((k, ln) in card.lines.withIndex()) {
                val r = state.ink(i, ln.t0, ln.t1)
                if (r <= 0f) continue
                val sw = ln.w * r
                val sprite = cl.lines[k]
                val shown = (sw * px).roundToInt().coerceAtMost(sprite.width)
                if (shown > 0) {
                    globalAlpha = keep
                    drawImage(
                        sprite,
                        0f,
                        0f,
                        shown.toFloat(),
                        sprite.height.toFloat(),
                        ln.x,
                        ln.y,
                        shown / px,
                        sprite.height / px,
                    )
                }
                if (r < 1f) {
                    globalAlpha = keep
                    fillStyle = colors.ink
                    beginPath()
                    arc(ln.x + sw, ln.y + ln.h * .66f, 1.15f, 0f, 7f)
                    fill()
                }
            }
        }
        globalAlpha = 1f
    }
    restore()
}
