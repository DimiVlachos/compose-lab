package dev.dimvlachos.lab.core.presentation.components.stereocard

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.util.lerp
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.ui.StereoCardColors
import dev.dimvlachos.lab.core.presentation.ui.StereoCardInks
import kotlin.math.abs

private const val RowCardX = 16f
private const val RowCardW = 98f
private const val RowCardH = 48f
private const val RowPrintW = 41f
private const val RowPrintH = 40f
private const val RowSeparation = 44f
private const val CaptionBaseline = 45f
private val SpriteCuts = floatArrayOf(0f, 60f, 100f, ShadowSpriteSize)

internal fun StereoGeometry.cardRect(open: Float, column: Float, rowHeight: Float): Rect {
    val x = lerp(RowCardX, (column - cw) / 2, open)
    val y = lerp((rowHeight - RowCardH) / 2, 0f, open)
    return Rect(x, y, x + lerp(RowCardW, cw, open), y + lerp(RowCardH, ch, open))
}

private fun Canvas2D.softShadow(sprite: ImageBitmap, box: Rect, dy: Float, q: Float, a: Float) {
    globalAlpha = a
    val xs = floatArrayOf(box.left - q, box.left + q, box.right - q, box.right + q)
    val ys =
        floatArrayOf(box.top + dy - q, box.top + dy + q, box.bottom + dy - q, box.bottom + dy + q)
    for (i in 0 until 3) {
        for (j in 0 until 3) {
            val w = xs[i + 1] - xs[i]
            val h = ys[j + 1] - ys[j]
            if (w > 0 && h > 0) {
                drawImage(
                    sprite,
                    SpriteCuts[i],
                    SpriteCuts[j],
                    SpriteCuts[i + 1] - SpriteCuts[i],
                    SpriteCuts[j + 1] - SpriteCuts[j],
                    xs[i],
                    ys[j],
                    w,
                    h,
                )
            }
        }
    }
    globalAlpha = 1f
}

// The photo is a little squarer in a row's small print than on the card.
private fun Canvas2D.shot(
    pair: StereoPairArt,
    e: Float,
    print: Rect,
    z: Float,
    quiet: Boolean,
) {
    val crop = print.width * PhotoH / PhotoW
    val top = print.top - (crop - print.height) / 2
    val still =
        when {
            !quiet -> null
            abs(e + .5f) < 1e-3f -> pair.left
            abs(e - .5f) < 1e-3f -> pair.right
            else -> null
        }
    if (still != null) drawImage(still, print.left, top, print.width, crop)
    else stereoView(pair.layers, print.left, top, print.width, crop, e, z)
}

private fun Canvas2D.clipArch(print: Rect, arch: Float) {
    archPath(print.left, print.top, print.width, print.height, arch)
    clip()
}

private fun printRect(cx: Float, cy: Float, w: Float, h: Float) =
    Rect(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)

private fun Canvas2D.print(
    pair: StereoPairArt,
    e: Float,
    print: Rect,
    arch: Float,
    z: Float,
    quiet: Boolean,
) {
    save()
    clipArch(print, arch)
    shot(pair, e, print, z, quiet)
    restore()
}

private fun Canvas2D.printShadow(
    sprites: StereoSprites,
    g: StereoGeometry,
    print: Rect,
    dy: Float,
    a: Float,
) {
    val sx = print.width / g.pw
    val sy = print.height / g.ph
    val m = PrintShadowMargin
    globalAlpha = a
    drawImage(
        sprites.printShadow,
        print.left - m * sx,
        print.top - m * sy + dy,
        print.width + 2 * m * sx,
        print.height + 2 * m * sy,
    )
    globalAlpha = 1f
}

private fun Canvas2D.printEdge(sprites: StereoSprites, g: StereoGeometry, print: Rect, d: Float) {
    val mx = EdgeMargin * print.width / (g.pw * EdgeScale)
    val my = EdgeMargin * print.height / (g.ph * EdgeScale)
    val x = print.left - mx
    val y = print.top - my
    val w = print.width + 2 * mx
    val h = print.height + 2 * my
    drawImage(sprites.edge, x, y, w, h)
    if (d > .01f) {
        globalAlpha = d
        drawImage(sprites.frame, x, y, w, h)
        globalAlpha = 1f
    }
}

private fun Canvas2D.caption(
    layout: TextLayoutResult,
    resolution: Float,
    cx: Float,
    baseline: Float,
    alpha: Float,
) {
    save()
    translate(cx, baseline)
    scale(1 / resolution, 1 / resolution)
    val width = layout.multiParagraph.getLineWidth(0)
    val ink = StereoCardInks.Caption
    drawUnder {
        it.translate(-width / 2, -layout.firstBaseline)
        layout.multiParagraph.paint(it, ink.copy(alpha = ink.alpha * alpha))
    }
    restore()
}

private fun Canvas2D.board(
    card: Rect,
    g: StereoGeometry,
    open: Float,
    art: StereoArt,
    caption: TextLayoutResult,
    resolution: Float,
    colors: StereoCardColors,
) {
    art.sprites?.let {
        softShadow(
            it.shadow,
            card,
            lerp(1f, 5f, open),
            lerp(4f, 16f, open),
            lerp(.16f, colors.cardShadow, open),
        )
    }
    save()
    beginPath()
    roundRect(card.left, card.top, card.width, card.height, lerp(5f, CardCorner, open))
    clip()
    val sprite = art.card
    if (sprite != null) {
        drawImage(sprite, card.left, card.top, card.width, card.height)
    } else {
        fillStyle = colors.cardMiddle
        fillRect(card.left, card.top, card.width, card.height)
    }
    val plain = 1 - smooth(.15f, .75f, open)
    if (plain > 0) {
        globalAlpha = plain
        fillStyle =
            createLinearGradient(card.left, card.top, card.left, card.bottom).apply {
                addColorStop(0f, colors.rowTop)
                addColorStop(1f, colors.rowBottom)
            }
        fillRect(card.left, card.top, card.width, card.height)
        globalAlpha = 1f
    }
    val lettered = smooth(.6f, 1f, open)
    if (lettered > 0) {
        caption(caption, resolution, card.center.x, card.top + g.ph + CaptionBaseline, lettered)
    }
    restore()
}

private fun Canvas2D.prints(
    card: Rect,
    item: StereoItem,
    g: StereoGeometry,
    pair: StereoPairArt,
    sprites: StereoSprites,
) {
    val open = item.open
    val u = item.u
    val v = item.v
    val d = item.d
    val k = lerp(RowPrintW / g.pw, 1f, open)
    val cx = card.center.x
    val cy = card.top + lerp(RowCardH / 2, BoardTop + g.ph / 2, open)
    val separation = separation(u, g.s) * lerp(RowSeparation / g.s, 1f, open)
    val lift = 1 + d * lerp(.04f, .16f, open)
    val w = g.pw * k * lift
    val h = lerp(RowPrintH, g.ph, open) * lift
    val arch = g.ph * ArchShare * k * lift
    val baseline = baseline(u, g.s, g.u)
    val a = printRect(cx - separation / 2, cy, w, h)
    val b = printRect(cx + separation / 2, cy, w, h)
    val middle = printRect(cx, cy, w, h)
    val quiet = abs(v) < 1e-4f && d < 1e-4f

    val alpha = .5f + d * .2f
    val drop = lerp(1f, 2.5f, open) + d * 8 * open
    if (separation > .5f) printShadow(sprites, g, b, drop, alpha)
    printShadow(sprites, g, a, drop, alpha)

    if (baseline == 0f && separation == 0f) {
        print(pair, v, middle, arch, d, quiet)
    } else {
        val left = v - baseline / 2
        val right = v + baseline / 2
        print(pair, right, b, arch, d, quiet)
        if (separation > .5f) printEdge(sprites, g, b, 0f)
        print(pair, left, a, arch, d, quiet)
        // Where both eyes look, the plain average of the two.
        if (separation < w) {
            save()
            clipArch(a, arch)
            beginLayer(b.left, b.top, a.right - b.left, h, .5f)
            print(pair, right, b, arch, d, quiet)
            endLayer()
            restore()
        }
    }
    printEdge(sprites, g, a, d)

    if (d > .02f) {
        save()
        clipArch(middle, arch)
        val gx = cx - w * .22f - v * w * .42f
        fillStyle =
            createLinearGradient(gx - w * .3f, cy - h / 2, gx + w * .3f, cy - h * .32f).apply {
                addColorStop(0f, StereoCardInks.GlareEdge)
                addColorStop(
                    .5f,
                    StereoCardInks.Glare.copy(alpha = (.1f * d * open).coerceIn(0f, 1f)),
                )
                addColorStop(1f, StereoCardInks.GlareEdge)
            }
        fillRect(middle.left, middle.top, w, h)
        restore()
    }
}

internal fun Canvas2D.stereoCard(
    card: Rect,
    item: StereoItem,
    g: StereoGeometry,
    art: StereoArt,
    caption: TextLayoutResult,
    resolution: Float,
    colors: StereoCardColors,
) {
    board(card, g, item.open, art, caption, resolution, colors)
    val pair = art.pair(item.photo.scene) ?: return
    val sprites = art.sprites ?: return
    prints(card, item, g, pair, sprites)
}
