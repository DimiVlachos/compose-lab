package dev.dimvlachos.lab.core.presentation.components.pinholeroom

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.util.lerp
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.ui.PinholeControlColors
import dev.dimvlachos.lab.core.presentation.ui.PinholeCoverSpan
import dev.dimvlachos.lab.core.presentation.ui.PinholePlankHeight
import dev.dimvlachos.lab.core.presentation.ui.PinholeRingSpan
import dev.dimvlachos.lab.core.presentation.ui.PinholeRoomColors
import dev.dimvlachos.lab.core.presentation.ui.PinholeRoomShades
import dev.dimvlachos.lab.core.presentation.ui.PinholeSprites
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

private const val SharpUnder = .4f

internal class PinholeControlText(
    val notNow: TextLayoutResult,
    val action: TextLayoutResult,
    val name: TextLayoutResult,
    val detail: TextLayoutResult,
    val match: TextLayoutResult,
    val liveTitle: TextLayoutResult,
    val liveDetail: TextLayoutResult,
    val holdToCover: TextLayoutResult,
    val tapToTurnOff: TextLayoutResult,
)

private inline fun DrawScope.inDp(crossinline block: Canvas2D.() -> Unit) {
    drawIntoCanvas {
        val g = Canvas2D(it, size.width.toInt(), size.height.toInt())
        g.scale(density, density)
        g.block()
    }
}

private fun Canvas2D.clipRoom(at: PinholeRoomAt) {
    beginPath()
    roundRect(at.clip.left, at.clip.top, at.clip.width, at.clip.height, at.radius)
    clip()
}

private fun Canvas2D.poly(points: List<Offset>) {
    beginPath()
    points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
    closePath()
}

internal fun DrawScope.drawPinholeRoom(
    state: PinholeRoomState,
    layout: PinholeLayout,
    street: PinholeStreet,
    live: Painter?,
    picture: GraphicsLayer,
) {
    val tau = state.tau
    val at = layout.room(tau)
    val sprites = street.sprites
    // A layer holds what it last recorded, the camera's frame with it, until recorded over.
    if (state.picture == 0f) picture.record(Density(density), layoutDirection, IntSize(1, 1)) {}
    inDp {
        beginPath()
        roundRect(at.clip.left, at.clip.top, at.clip.width, at.clip.height, at.radius)
        fillStyle = PinholeRoomShades.Dark
        fill()
    }
    if (sprites == null) return
    val light = state.light
    val bright = pinholeImageBrightness(tau, light)
    val leak = state.leak * (1 - pinholeSmooth(0f, .3f, state.cover)) * (1 - state.thumbShade)
    inDp {
        save()
        clipRoom(at)
        if (at.grow < 1) planes(at, light, leak, tau)
        farWall(at, state, bright, tau) { drawPicture(state, at, street, live, picture) }
        if (at.grow < 1) {
            wallDressing(at, sprites, leak)
            furnishings(layout, at, sprites, state, light, leak)
        }
        scrims(
            layout,
            pinholeSmooth(PinholeTimeline.WordsFrom - .5f, PinholeTimeline.WordsTo, tau) * bright,
        )
        restore()
        hole(layout, at, sprites, state, light, leak)
    }
}

// The picture is upside down, so the sky lights the floor and the street lights the ceiling.
private fun Canvas2D.planes(at: PinholeRoomAt, light: Float, leak: Float, tau: Float) {
    val near = at.near
    val wall = at.wall
    val ambient = .1f + leak * .05f
    val turned = pinholeTurn(tau)
    fun towards(from: IntArray, to: IntArray) =
        Color(
            lerp(from[0].toFloat(), to[0].toFloat(), turned).toInt(),
            lerp(from[1].toFloat(), to[1].toFloat(), turned).toInt(),
            lerp(from[2].toFloat(), to[2].toFloat(), turned).toInt(),
        )
    val sky = PinholeRoomShades.SkyLight
    val street = PinholeRoomShades.StreetLight
    fun face(
        base: String,
        lit: Color,
        strength: Float,
        from: Offset,
        to: Offset,
        corners: List<Offset>,
    ) {
        poly(corners)
        fillStyle = base
        fill()
        val alpha = min(.95f, ambient * .55f + light * strength)
        val glow = createLinearGradient(from.x, from.y, to.x, to.y)
        glow.addColorStop(0f, lit.copy(alpha = alpha))
        glow.addColorStop(.45f, lit.copy(alpha = alpha * .34f))
        glow.addColorStop(1f, lit.copy(alpha = alpha * .06f))
        fillStyle = glow
        fill()
    }
    face(
        PinholeRoomShades.Ceiling,
        towards(street, sky),
        .42f,
        Offset(0f, wall.top),
        Offset(0f, near.top),
        listOf(near.topLeft, near.topRight, wall.topRight, wall.topLeft),
    )
    face(
        PinholeRoomShades.Floor,
        towards(sky, street),
        .62f,
        Offset(0f, wall.bottom),
        Offset(0f, lerp(wall.bottom, near.bottom, .8f)),
        listOf(near.bottomLeft, near.bottomRight, wall.bottomRight, wall.bottomLeft),
    )
    face(
        PinholeRoomShades.LeftWall,
        PinholeRoomShades.SideLight,
        .4f,
        Offset(wall.left, 0f),
        Offset(near.left, 0f),
        listOf(near.topLeft, wall.topLeft, wall.bottomLeft, near.bottomLeft),
    )
    face(
        PinholeRoomShades.RightWall,
        PinholeRoomShades.SideLight,
        .34f,
        Offset(wall.right, 0f),
        Offset(near.right, 0f),
        listOf(near.topRight, wall.topRight, wall.bottomRight, near.bottomRight),
    )
    lineWidth = 1f
    strokeStyle = PinholeRoomShades.FloorSeam
    beginPath()
    for (i in 1 until 11) {
        val from = at.between(i / 11f, 1f, 1f)
        val to = at.between(i / 11f, 1f, 0f)
        moveTo(from.x, from.y)
        lineTo(to.x, to.y)
    }
    stroke()
    strokeStyle = PinholeRoomShades.WallRib.copy(alpha = .025f + light * .05f)
    beginPath()
    for (u in 0..1) {
        for (i in 1 until 9) {
            val depth = 1 - (i / 9f).pow(1.7f)
            val from = at.between(u.toFloat(), 0f, depth)
            val to = at.between(u.toFloat(), .93f, depth)
            moveTo(from.x, from.y)
            lineTo(to.x, to.y)
        }
    }
    stroke()
    for (u in 0..1) {
        val x = u.toFloat()
        poly(
            listOf(
                at.between(x, .93f, 0f),
                at.between(x, .93f, 1f),
                at.between(x, 1f, 1f),
                at.between(x, 1f, 0f),
            ),
        )
        fillStyle = PinholeRoomShades.baseboard(light)
        fill()
    }
}

private fun PinholeRoomAt.between(u: Float, v: Float, depth: Float) =
    Offset(
        lerp(near.left + near.width * u, wall.left + wall.width * u, depth),
        lerp(near.top + near.height * v, wall.top + wall.height * v, depth),
    )

private fun Canvas2D.farWall(
    at: PinholeRoomAt,
    state: PinholeRoomState,
    bright: Float,
    tau: Float,
    drawPicture: () -> Unit,
) {
    val wall = at.wall
    val bare =
        createRadialGradient(
            wall.center.x,
            wall.top + wall.height * .6f,
            0f,
            wall.center.x,
            wall.center.y,
            wall.width * .8f,
        )
    bare.addColorStop(0f, PinholeRoomShades.FarWall[0])
    bare.addColorStop(1f, PinholeRoomShades.FarWall[1])
    fun bareWall() {
        fillStyle = bare
        fillRect(wall.left, wall.top, wall.width, wall.height)
    }
    save()
    beginPath()
    rect(wall.left, wall.top, wall.width, wall.height)
    clip()
    if (bright > .003f) {
        if (state.picture < 1) bareWall()
        if (state.picture > 0) drawPicture()
        val wash = .2f * pinholeSmooth(PinholeSizes.Pin, PinholeSizes.Wide, pinholeIris(tau))
        if (wash > .005f) {
            fillStyle = PinholeRoomShades.Wash.copy(alpha = wash)
            fillRect(wall.left, wall.top, wall.width, wall.height)
        }
        if (bright < .999f) {
            globalAlpha = 1 - bright
            bareWall()
            globalAlpha = 1f
        }
    } else {
        bareWall()
    }
    restore()
}

// The picture and a margin round it, in a layer of its own so the blur is over that and no more.
private fun DrawScope.drawPicture(
    state: PinholeRoomState,
    at: PinholeRoomAt,
    street: PinholeStreet,
    live: Painter?,
    layer: GraphicsLayer,
) {
    val margin = PinholeSizes.Margin
    val wall = at.wall
    val across = wall.width + 2 * margin
    val down = wall.height + 2 * margin
    val tau = state.tau
    val px = IntSize(ceil(across * density).toInt(), ceil(down * density).toInt())
    // The shorthand would hand this scope to the layer as its own density, which then asks itself.
    layer.record(Density(density, fontScale), layoutDirection, px) {
        if (state.source == PinholeSource.Street) {
            inDp { street.draw(this, across / 2, down / 2, at.scale, at.turn, state.streetTime) }
        } else if (live != null) {
            drawLive(live, at, Offset(across / 2, down / 2) * density, pinholeTurn(tau))
        }
    }
    val blur = pinholeBlur(tau)
    // Skia's and Android's blur radius r is a sigma of .57735·r + .5.
    val radius = (.54f * blur * density - .5f) / .57735f
    layer.renderEffect =
        if (blur >= SharpUnder && radius > 0) BlurEffect(radius, radius, TileMode.Clamp) else null
    layer.alpha = state.picture
    translate((wall.left - margin) * density, (wall.top - margin) * density) { drawLayer(layer) }
}

// The camera's picture, covering the wall (and, while blurred, its margin), so it only ever grows
// with the wall. Mid-turn its mirror image continues it past its edges.
private fun DrawScope.drawLive(live: Painter, at: PinholeRoomAt, centre: Offset, turned: Float) {
    val margin = PinholeSizes.Margin * (1 - at.grow)
    val cover = Size(at.wall.width + 2 * margin, at.wall.height + 2 * margin) * density
    val own = live.intrinsicSize
    val frame = if (own == Size.Unspecified || own.width <= 0f || own.height <= 0f) cover else own
    val covering = frame * max(cover.width / frame.width, cover.height / frame.height)
    // The frame is centred on half of each side: an odd or broken side leaves a half-pixel line.
    val picture = Size(evenUp(covering.width), evenUp(covering.height))
    withTransform(
        {
            translate(centre.x, centre.y)
            rotate(at.turn * 180f / PI.toFloat(), Offset.Zero)
            translate(-picture.width / 2, -picture.height / 2)
        },
    ) {
        val around = if (turned > 0f && turned < 1f) -1..1 else 0..0
        for (column in around) {
            for (row in around) {
                withTransform(
                    {
                        translate(column * picture.width, row * picture.height)
                        scale(
                            if (column == 0) 1f else -1f,
                            if (row == 0) 1f else -1f,
                            Offset(picture.width / 2, picture.height / 2),
                        )
                    },
                ) {
                    with(live) { draw(picture) }
                }
            }
        }
    }
}

private fun evenUp(length: Float) = 2 * ceil(length / 2)

private fun Canvas2D.wallDressing(at: PinholeRoomAt, sprites: PinholeSprites, leak: Float) {
    val wall = at.wall
    save()
    beginPath()
    rect(wall.left, wall.top, wall.width, wall.height)
    clip()
    globalAlpha = 1 - at.grow
    drawImage(sprites.grain, wall.left, wall.top, wall.width, wall.height)
    drawImage(sprites.vignette, wall.left, wall.top, wall.width, wall.height)
    globalAlpha = 1f
    if (leak > .01f) {
        globalCompositeOperation = "lighter"
        globalAlpha = .16f * leak
        drawImage(
            sprites.glow,
            wall.left + wall.width * .12f,
            wall.top + wall.height * .1f,
            wall.width * .76f,
            wall.height * .8f,
        )
    }
    restore()
}

private fun Canvas2D.furnishings(
    layout: PinholeLayout,
    at: PinholeRoomAt,
    sprites: PinholeSprites,
    state: PinholeRoomState,
    light: Float,
    leak: Float,
) {
    val wall = at.wall
    val far = 1 - at.grow
    val hole = layout.hole
    fillStyle = PinholeRoomShades.skirting(light)
    fillRect(
        wall.left,
        wall.top + wall.height * (1 - .045f * far),
        wall.width,
        wall.height * .045f * far + .5f,
    )
    strokeStyle = Color.Black.copy(alpha = .4f * far)
    lineWidth = 1f
    beginPath()
    rect(wall.left, wall.top, wall.width, wall.height)
    stroke()
    val foot = at.between(.13f, 1f, .62f) - Offset(at.grow * at.grow * layout.width * .75f, 0f)
    val height = lerp(wall.height * .62f, wall.height * .8f, at.grow)
    val width = height * .6f
    fillStyle = PinholeRoomShades.ChairShadow.copy(alpha = .3f + .3f * light)
    beginPath()
    ellipse(foot.x + width * .02f, foot.y + 1, width * .55f, height * .05f, 0f, 0f, 7f)
    fill()
    drawImage(sprites.chair, foot.x - width / 2, foot.y - height * .97f, width, height)
    val iris = pinholeIris(state.tau)
    val beam = light * far * far + leak * .05f
    if (beam > .004f) {
        val time = state.streetTime
        globalCompositeOperation = "lighter"
        globalAlpha = min(.8f, beam * .85f)
        drawImage(
            sprites.cone,
            wall.left - wall.width * .04f,
            wall.top,
            wall.width * 1.08f,
            hole.y - wall.top,
        )
        for (mote in sprites.motes) {
            val u = (mote.u + .07f * sin(time * mote.w * .5f + mote.p)).coerceIn(.02f, .98f)
            val v = (mote.v + .08f * sin(time * mote.w * .37f + mote.q)).coerceIn(.02f, .98f)
            val t = (mote.t + .03f * sin(time * mote.w * .3f + mote.q)).coerceIn(.03f, .95f)
            val x = lerp(hole.x + (u - .5f) * iris, wall.left + wall.width * u, t)
            val y = lerp(hole.y, wall.top + wall.height * v, t)
            val twinkle = .55f + .45f * sin(time * mote.w * 2.2f + mote.p)
            val s = mote.s * lerp(3.4f, 1.7f, t)
            globalAlpha = min(1f, beam * twinkle * lerp(1f, .5f, t))
            drawImage(sprites.glow, x - s, y - s, 2 * s, 2 * s)
        }
        globalAlpha = 1f
        globalCompositeOperation = "source-over"
    }
    if (at.plank < layout.height) {
        drawImage(sprites.plank, 0f, at.plank, layout.width, PinholePlankHeight)
        fillStyle = PinholeRoomShades.PlankShade.copy(alpha = (.3f * (1 - light)).coerceIn(0f, 1f))
        fillRect(0f, at.plank, layout.width, PinholePlankHeight)
    }
}

// Scrims for the viewfinder's words. The top one starts where the prototype's status bar did.
private fun Canvas2D.scrims(layout: PinholeLayout, shown: Float) {
    if (shown <= .01f) return
    val top = createLinearGradient(0f, -28f, 0f, 82f)
    top.addColorStop(0f, PinholeRoomShades.TopScrim.copy(alpha = .5f * shown))
    top.addColorStop(1f, PinholeRoomShades.TopScrim.copy(alpha = 0f))
    fillStyle = top
    fillRect(0f, 0f, layout.width, 82f)
    val foot = createLinearGradient(0f, layout.height - 230, 0f, layout.height)
    foot.addColorStop(0f, PinholeRoomShades.FootScrim.copy(alpha = 0f))
    foot.addColorStop(1f, PinholeRoomShades.FootScrim.copy(alpha = .74f * shown))
    fillStyle = foot
    fillRect(0f, layout.height - 230, layout.width, 230f)
}

private fun Canvas2D.hole(
    layout: PinholeLayout,
    at: PinholeRoomAt,
    sprites: PinholeSprites,
    state: PinholeRoomState,
    light: Float,
    leak: Float,
) {
    val (x, y) = layout.hole
    val iris = pinholeIris(state.tau)
    val wide = PinholeSizes.Wide
    save()
    clipRoom(at)
    drawImage(
        sprites.ring,
        x - PinholeRingSpan / 2,
        y - PinholeRingSpan / 2,
        PinholeRingSpan,
        PinholeRingSpan,
    )
    save()
    beginPath()
    arc(x, y, wide + 1.4f, 0f, 7f)
    clip()
    fillStyle = PinholeRoomShades.Leaves
    fillRect(x - 22, y - 22, 44f, 44f)
    strokeStyle = PinholeRoomShades.LeafEdge
    lineWidth = .8f
    val twist = (wide - iris) * .07f
    beginPath()
    for (i in 0 until 8) {
        val a = i * PI.toFloat() / 4 + twist
        moveTo(x + cos(a) * iris, y + sin(a) * iris)
        lineTo(x + cos(a + .9f) * 22, y + sin(a + .9f) * 22)
    }
    stroke()
    beginPath()
    arc(x, y, iris, 0f, 7f)
    clip()
    fillStyle = PinholeRoomShades.Pinhole
    fillRect(x - 20, y - 20, 40f, 40f)
    globalAlpha = 1 - pinholeThumbOcclusion(state.tau, state.thumbShade)
    val daylight = createLinearGradient(0f, y - iris, 0f, y + iris)
    listOf(0f, .6f, 1f).forEachIndexed { i, stop ->
        daylight.addColorStop(stop, PinholeRoomShades.Daylight[i])
    }
    fillStyle = daylight
    fillRect(x - 20, y - 20, 40f, 40f)
    restore()
    val glow = max(light, leak * .16f) * lerp(1f, .3f, at.grow)
    if (glow > .004f) {
        save()
        globalCompositeOperation = "lighter"
        val r = lerp(34f, 92f, light) * lerp(1f, .5f, at.grow)
        globalAlpha = min(.62f, glow * .62f)
        drawImage(sprites.glow, x - r, y - r, 2 * r, 2 * r)
        restore()
    }
    // The cover rides on the board, so it sinks away with it.
    val coverY = at.plank + PinholeSizes.PlankAbove
    if (coverY < layout.height + 40) {
        val coverX = x + state.cover * PinholeSizes.Slide
        if (leak > .01f) {
            globalCompositeOperation = "lighter"
            strokeStyle = PinholeRoomShades.LeakEdge.copy(alpha = leak.coerceAtMost(1f))
            lineWidth = 1.6f
            beginPath()
            arc(coverX - .8f, coverY, PinholeSizes.Cover + .5f, 3.5f, 5.6f)
            stroke()
            globalCompositeOperation = "source-over"
        }
        globalAlpha = 1 - pinholeSmooth(.55f, .95f, at.grow)
        drawImage(
            sprites.cover,
            coverX - PinholeCoverSpan / 2,
            coverY - PinholeCoverSpan / 2,
            PinholeCoverSpan,
            PinholeCoverSpan,
        )
        globalAlpha = 1f
    }
    restore()
}

// Component by component, as the prototype mixes them.
private fun mixed(from: Color, to: Color, t: Float) =
    Color(
        lerp(from.red, to.red, t),
        lerp(from.green, to.green, t),
        lerp(from.blue, to.blue, t),
        lerp(from.alpha, to.alpha, t),
    )

internal fun DrawScope.drawPinholeControls(
    state: PinholeRoomState,
    layout: PinholeLayout,
    colors: PinholeRoomColors,
    text: PinholeControlText,
) {
    val tau = state.tau
    val grow = pinholeGrow(tau)
    val shown = pinholeSmooth(PinholeTimeline.WordsFrom, PinholeTimeline.WordsTo, tau)
    val morph = pinholeSmoother(.25f, 1f, grow)
    val street = state.source == PinholeSource.Street

    fun words(
        layoutResult: TextLayoutResult,
        x: Float,
        baseline: Float,
        color: Color,
        alpha: Float,
        anchor: Float = 0f,
    ) {
        drawText(
            layoutResult,
            color = color,
            topLeft =
                Offset(
                    x * density - layoutResult.size.width * anchor,
                    baseline * density - layoutResult.firstBaseline,
                ),
            alpha = alpha.coerceIn(0f, 1f),
        )
    }

    fun box(rect: Rect, radius: Float, fill: Color, edge: Color? = null) {
        inDp {
            beginPath()
            roundRect(rect.left, rect.top, rect.width, rect.height, radius)
            fillStyle = fill
            fill()
            if (edge != null) {
                strokeStyle = edge
                lineWidth = 1f
                stroke()
            }
        }
    }

    if (grow < .6f) {
        val alpha = 1 - pinholeSmooth(0f, .5f, grow)
        val notNow = layout.notNow.translate(0f, pinholeSmooth(0f, .6f, grow) * 90)
        box(
            notNow,
            24f,
            colors.card.copy(alpha = alpha),
            colors.line.copy(alpha = alpha),
        )
        words(text.notNow, notNow.center.x, notNow.top + 29, colors.ink, alpha, .5f)
    }
    val from = layout.action
    val to = layout.result
    val card =
        Rect(
            lerp(from.left, to.left, morph),
            lerp(from.top, to.top, morph),
            lerp(from.right, to.right, morph),
            lerp(from.bottom, to.bottom, morph),
        )
    box(card, lerp(24f, 20f, morph), mixed(colors.accent, colors.result, morph))
    val label = 1 - pinholeSmooth(0f, .35f, morph)
    if (label > .01f) {
        words(text.action, card.center.x, card.center.y + 5, colors.onAccent, label, .5f)
    }
    if (shown <= .01f) return
    val y = card.top + (1 - shown) * 8
    if (street) {
        inDp {
            globalAlpha = shown
            pinholeLeaf(
                card.left + 34,
                y + layout.result.height / 2,
                PinholeControlColors.SugarMaple,
                PinholeLeaf.Maple,
            )
        }
        words(text.name, card.left + 62, y + layout.lines.title, colors.ink, shown)
        words(text.detail, card.left + 62, y + layout.lines.detail, colors.muted, shown)
        words(text.match, card.right - 16, y + layout.lines.title, colors.accent, shown, 1f)
        corners(layout, shown)
    } else {
        // Nothing says the camera is on once its picture has gone.
        val seen = shown * state.picture
        words(text.liveTitle, card.left + 20, y + layout.lines.title, colors.ink, seen)
        words(text.liveDetail, card.left + 20, y + layout.lines.detail, colors.muted, seen)
    }
    val labels = shown * (1 - state.thumbShade)
    if (labels > .01f) {
        val x = layout.hole.x + PinholeSizes.Ring + 12
        val white = PinholeControlColors.OverPicture
        val first = layout.hole.y - 2
        val second =
            first +
                pinholeLabelGap(
                    text.holdToCover.size.height / density,
                    text.holdToCover.firstBaseline / density,
                    text.tapToTurnOff.firstBaseline / density,
                )
        words(text.holdToCover, x, first, white, labels)
        words(text.tapToTurnOff, x, second, white, labels * .82f)
    }
}

private fun DrawScope.corners(layout: PinholeLayout, shown: Float) {
    val unit = pinholeStreetUnit(layout.width, layout.height)
    val cx = layout.width / 2 + 59 * unit
    val cy = layout.height / 2 - 62 * unit
    val half = lerp(118f, 102f, shown) * unit
    val arm = 18f
    inDp {
        strokeStyle = PinholeControlColors.OverPicture.copy(alpha = (.95f * shown).coerceIn(0f, 1f))
        lineWidth = 2.4f
        lineCap = "round"
        lineJoin = "round"
        beginPath()
        for ((a, c) in listOf(-1 to -1, 1 to -1, 1 to 1, -1 to 1)) {
            val x = cx + a * half
            val y = cy + c * half
            moveTo(x - a * arm, y)
            arcTo(x, y, x, y - c * arm, 9f)
            lineTo(x, y - c * arm)
        }
        stroke()
    }
}

internal enum class PinholeLeaf {
    Oak,
    Ginkgo,
    Birch,
    Maple,
}

internal fun Canvas2D.pinholeLeaf(x: Float, y: Float, color: String, kind: PinholeLeaf) {
    save()
    translate(x, y)
    fillStyle = color
    strokeStyle = PinholeControlColors.Midrib
    lineWidth = 1f
    beginPath()
    when (kind) {
        PinholeLeaf.Ginkgo -> {
            moveTo(0f, 9f)
            quadraticCurveTo(-13f, -1f, -10f, -7f)
            quadraticCurveTo(-5f, -12f, 0f, -7f)
            quadraticCurveTo(5f, -12f, 10f, -7f)
            quadraticCurveTo(13f, -1f, 0f, 9f)
        }
        PinholeLeaf.Birch -> {
            moveTo(0f, -12f)
            quadraticCurveTo(10f, -1f, 0f, 10f)
            quadraticCurveTo(-10f, -1f, 0f, -12f)
        }
        PinholeLeaf.Maple -> {
            val half =
                listOf(
                    Offset(0f, -13f),
                    Offset(3f, -7f),
                    Offset(7f, -9f),
                    Offset(6f, -3f),
                    Offset(13f, -5f),
                    Offset(10f, 1f),
                    Offset(12f, 3f),
                    Offset(5f, 6f),
                    Offset(6f, 9f),
                    Offset(0f, 8f),
                )
            half.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
            half.subList(1, half.size - 1).asReversed().forEach { lineTo(-it.x, it.y) }
        }
        PinholeLeaf.Oak -> {
            moveTo(0f, -12f)
            quadraticCurveTo(7f, -11f, 4f, -6f)
            quadraticCurveTo(12f, -5f, 5f, -1f)
            quadraticCurveTo(11f, 5f, 3f, 5f)
            quadraticCurveTo(3f, 8f, 0f, 10f)
            quadraticCurveTo(-3f, 8f, -3f, 5f)
            quadraticCurveTo(-11f, 5f, -5f, -1f)
            quadraticCurveTo(-12f, -5f, -4f, -6f)
            quadraticCurveTo(-7f, -11f, 0f, -12f)
        }
    }
    fill()
    beginPath()
    moveTo(0f, -8f)
    lineTo(0f, 13f)
    stroke()
    restore()
}
