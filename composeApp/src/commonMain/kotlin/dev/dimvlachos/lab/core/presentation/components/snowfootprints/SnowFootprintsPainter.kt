package dev.dimvlachos.lab.core.presentation.components.snowfootprints

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.SpriteBatch
import dev.dimvlachos.lab.core.presentation.canvas2d.TAU
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.ui.SnowFootprintsColors
import dev.dimvlachos.lab.core.presentation.ui.SnowTownPaint
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val BrushSize = 76f
private const val FlakeCount = 190
private const val FlakePixels = 32
private const val YouGlowRoom = 8f
private const val DriftDepths = 12
private const val DriftAbove = 16f
private const val DriftBelow = 12f

// How far the deepest drift stands over the card, and how much that is of its thickness.
internal const val DriftHeight = 15.7f
private const val DriftCrest = 1.08f
private const val ThinnestDrift = 2.5f
private const val DriftGrowth = 12f

internal class SnowSprites(density: Density, colors: SnowFootprintsColors, you: TextLayoutResult) {
    val face = sprite(36f, density.density) { paintFace(36f) }
    val friend = friendMarker(density.density)
    val me = meMarker(density.density, colors)
    val youLabel = youSprite(you, colors, density)
    val brush = sprite(BrushSize, density.density) { paintBrush() }
    val brushShadow = ColorFilter.tint(colors.brushShadow, BlendMode.SrcIn)
    val flakes = SpriteBatch(flakeImage(colors), FlakeCount + MaxPowder)
}

private fun sprite(size: Float, density: Float, paint: Canvas2D.() -> Unit): ImageBitmap {
    val pixels = ceil(size * density).toInt()
    return Canvas2D.create(pixels, pixels)
        .apply {
            scale(density, density)
            paint()
        }
        .bitmap
}

private fun Canvas2D.disc(x: Float, y: Float, radius: Float) {
    beginPath()
    arc(x, y, radius, 0f, TAU)
    fill()
}

private fun Canvas2D.oval(x: Float, y: Float, rx: Float, ry: Float, to: Float = TAU) {
    beginPath()
    ellipse(x, y, rx, ry, 0f, 0f, to)
    fill()
}

private fun Canvas2D.paintFace(size: Float) {
    save()
    scale(size / 36f, size / 36f)
    fillStyle = SnowTownPaint.FaceBackground
    disc(18f, 18f, 18f)
    // His coat reaches past the circle, which a clip would leave with a jagged edge.
    globalCompositeOperation = "source-atop"
    fillStyle = SnowTownPaint.Coat
    oval(18f, 37f, 15f, 11f)
    fillStyle = SnowTownPaint.Neck
    fillRect(14.5f, 21f, 7f, 7f)
    fillStyle = SnowTownPaint.Scarf
    oval(18f, 27.6f, 7.5f, 2.9f)
    fillStyle = SnowTownPaint.Skin
    oval(18f, 17.6f, 7f, 8.2f)
    fillStyle = SnowTownPaint.Beard
    oval(18f, 22.2f, 5.8f, 4.2f, to = PI.toFloat())
    fillStyle = SnowTownPaint.Skin
    oval(18f, 21f, 3.2f, 1.9f)
    fillStyle = SnowTownPaint.Hat
    beginPath()
    ellipse(18f, 12.6f, 8.2f, 7.6f, 0f, PI.toFloat(), TAU)
    fill()
    fillStyle = SnowTownPaint.HatBrim
    beginPath()
    roundRect(9.2f, 11.4f, 17.6f, 3.8f, 1.9f)
    fill()
    fillStyle = SnowTownPaint.Bobble
    disc(18f, 4.8f, 2.7f)
    fillStyle = SnowTownPaint.Eyes
    disc(15.3f, 17.8f, .95f)
    disc(20.7f, 17.8f, .95f)
    restore()
}

private fun friendMarker(density: Float): ImageBitmap {
    val face = sprite(34f, density) { paintFace(34f) }
    return sprite(80f, density) {
        setShadowColor(SnowTownPaint.FriendShadow)
        shadowOffsetX = 8f * density
        shadowOffsetY = 6f * density
        shadowBlur = 9f * density
        fillStyle = SnowTownPaint.MarkerRim
        disc(40f, 40f, 20f)
        setShadowColor(SnowTownPaint.FriendShadow.copy(alpha = 0f))
        drawImage(face, 23f, 23f, 34f, 34f)
    }
}

private fun meMarker(density: Float, colors: SnowFootprintsColors) =
    sprite(48f, density) {
        setShadowColor(SnowTownPaint.MeShadow)
        shadowOffsetX = 5f * density
        shadowOffsetY = 4f * density
        shadowBlur = 7f * density
        fillStyle = SnowTownPaint.MarkerRim
        disc(24f, 24f, 11f)
        setShadowColor(SnowTownPaint.MeShadow.copy(alpha = 0f))
        fillStyle = colors.me
        disc(24f, 24f, 7.5f)
    }

private fun Canvas2D.paintBrush() {
    val r = ParkMiller(31)
    translate(BrushSize / 2f, BrushSize / 2f)
    lineWidth = .9f
    for (i in 0 until 420) {
        val x = -25f + 50f * r().toFloat()
        val up = i % 6 != 0
        val length = if (up) 5f + 4f * r().toFloat() else 1.2f + 1.6f * r().toFloat()
        strokeStyle = SnowTownPaint.Bristles[(r() * 4).toInt()]
        beginPath()
        moveTo(x, if (up) -13f else 0f)
        lineTo(x * 1.07f + (r().toFloat() - .5f) * 2f, if (up) -13f - length else length)
        stroke()
    }

    fun wood(x0: Float, y0: Float, x1: Float, y1: Float) =
        createLinearGradient(x0, y0, x1, y1).apply {
            addColorStop(0f, SnowTownPaint.WoodLight)
            addColorStop(.45f, SnowTownPaint.WoodMid)
            addColorStop(1f, SnowTownPaint.WoodDark)
        }

    fillStyle = wood(-5f, 0f, 6f, 0f)
    beginPath()
    moveTo(-6f, -4f)
    bezierCurveTo(-3.6f, 8f, -5.8f, 18f, -5.2f, 28f)
    arc(0f, 28f, 5.2f, PI.toFloat(), 0f, true)
    bezierCurveTo(5.8f, 18f, 3.6f, 8f, 6f, -4f)
    fill()
    fillStyle = SnowTownPaint.HandleHole
    disc(0f, 28.4f, 1.7f)

    beginPath()
    roundRect(-26f, -14f, 52f, 13f, 6f)
    fillStyle = wood(0f, -14f, 0f, 0f)
    fill()
    strokeStyle = SnowTownPaint.WoodGrain
    lineWidth = .7f
    for (i in 0 until 4) {
        val y = i * 2.8f
        beginPath()
        moveTo(-23f, -11.5f + y)
        bezierCurveTo(-8f, -12.8f + y, 8f, -9.8f + y, 23f, -11.4f + y)
        stroke()
    }
    strokeStyle = SnowTownPaint.WoodShine
    lineWidth = 1f
    beginPath()
    moveTo(-21f, -13.2f)
    lineTo(21f, -13.2f)
    stroke()
}

private fun flakeImage(colors: SnowFootprintsColors): ImageBitmap {
    val half = FlakePixels / 2f
    val pixels =
        IntArray(FlakePixels * FlakePixels) {
            val d = hypot(it % FlakePixels + .5f - half, it / FlakePixels + .5f - half) / half
            val alpha = (255 * smooth(1f, .15f, d)).roundToInt()
            alpha shl
                24 or
                (colors.flake.red * 255).roundToInt().shl(16) or
                (colors.flake.green * 255).roundToInt().shl(8) or
                (colors.flake.blue * 255).roundToInt()
        }
    return imageBitmapOf(pixels, FlakePixels, FlakePixels)
}

private class Flake(val x: Float, val y: Float, val z: Float, val phase: Float, val order: Float)

private val flakes: List<Flake> =
    ParkMiller(91).let { r ->
        List(FlakeCount) {
            Flake(
                x = r().toFloat(),
                y = r().toFloat(),
                z = r().toFloat(),
                phase = r().toFloat() * 7f,
                order = it / FlakeCount.toFloat(),
            )
        }
    }

private fun SpriteBatch.addSoft(x: Float, y: Float, size: Float, alpha: Float, density: Float) {
    val pixels = (size * density).roundToInt()
    add(
        (x * density - pixels / 2f).roundToInt(),
        (y * density - pixels / 2f).roundToInt(),
        pixels,
        alpha,
    )
}

internal fun SpriteBatch.addSnowfall(
    amount: Float,
    fall: Float,
    width: Float,
    height: Float,
    density: Float,
) {
    if (amount <= 0f) return
    for (i in flakes.indices) {
        val flake = flakes[i]
        val shown = smooth(flake.order, flake.order + .12f, amount * 1.12f)
        if (shown <= 0f) continue
        val z = .35f + .65f * flake.z
        val y = (flake.y + fall * z).mod(1f) * (height + 20f) - 10f
        val across = flake.x + fall * z * .16f + .012f * sin(fall * 9f * z + flake.phase)
        val x = across.mod(1f) * (width + 20f) - 10f
        addSoft(x, y, 2.4f + 5.2f * z * z, shown * (.35f + .5f * z), density)
    }
}

internal fun SpriteBatch.addPowder(
    powder: List<Powder>,
    shiftX: Float,
    shiftY: Float,
    density: Float,
) {
    for (i in powder.indices) {
        val puff = powder[i]
        addSoft(puff.x + shiftX, puff.y + shiftY, puff.size, puff.alpha, density)
    }
}

internal fun DrawScope.drawCentred(image: ImageBitmap, centre: Offset, alpha: Float) {
    drawImage(image, Offset(centre.x - image.width / 2f, centre.y - image.height / 2f), alpha)
}

internal fun DrawScope.drawBrush(
    sprites: SnowSprites,
    centre: Offset,
    angle: Float,
    lift: Float,
    alpha: Float,
    shadow: ColorFilter,
) {
    val turn = -13f * (1f - lift) + angle
    val corner = Offset(-sprites.brush.width / 2f, -sprites.brush.height / 2f)
    val px = density
    withTransform(
        {
            translate(centre.x + (4f + 7f * lift) * px, centre.y + (3f + 5f * lift) * px)
            rotate(turn, Offset.Zero)
        },
    ) {
        drawImage(sprites.brush, corner, alpha, colorFilter = shadow)
    }
    withTransform(
        {
            translate(centre.x, centre.y - 4f * lift * px)
            rotate(turn, Offset.Zero)
            scale(1f + .08f * lift, 1f + .08f * lift, Offset.Zero)
        },
    ) {
        drawImage(sprites.brush, corner, alpha)
    }
}

internal class SnowName(
    val x: Float,
    val y: Float,
    val angle: Float,
    val layout: TextLayoutResult,
)

// The map keeps its houses clear of the names by their size, so they take no font scale.
private fun Density.mapText(size: Float, spacing: Float, font: FontFamily) =
    TextStyle(
        fontFamily = font,
        fontWeight = FontWeight.Bold,
        fontSize = (size / fontScale).sp,
        letterSpacing = (spacing / fontScale).sp,
    )

internal fun snowNames(
    town: SnowTown,
    measurer: TextMeasurer,
    font: FontFamily,
    density: Density,
): List<SnowName> {
    fun name(label: SnowLabel, style: TextStyle) =
        SnowName(
            label.x,
            label.y,
            label.angle * (180f / PI.toFloat()),
            measurer.measure(label.text, style),
        )
    return with(density) {
        val street = mapText(11.5f, 1.2f, font)
        town.labels.map { name(it, street) } + name(town.green.label, mapText(12f, .1f, font))
    }
}

internal fun DrawScope.drawNames(
    names: List<SnowName>,
    origin: Offset,
    ink: Color,
    shadow: Color,
    alpha: Float,
) {
    val px = density
    for (i in names.indices) {
        val name = names[i]
        val corner = Offset(-name.layout.size.width / 2f, -name.layout.size.height / 2f)
        withTransform(
            {
                translate(origin.x + name.x * px, origin.y + name.y * px)
                rotate(name.angle, Offset.Zero)
            },
        ) {
            drawText(name.layout, shadow, corner + Offset(.8f * density, .9f * density), alpha)
            drawText(name.layout, ink, corner, alpha)
        }
    }
}

internal fun youLabel(
    text: String,
    measurer: TextMeasurer,
    font: FontFamily,
    density: Density,
): TextLayoutResult = with(density) { measurer.measure(text, mapText(12f, 0f, font)) }

// The label's glow is a blur, which drawn once costs a frame nothing.
private fun youSprite(
    layout: TextLayoutResult,
    colors: SnowFootprintsColors,
    density: Density,
): ImageBitmap {
    val room = ceil(YouGlowRoom * density.density)
    val width = layout.size.width + 2 * room.toInt()
    val height = layout.size.height + 2 * room.toInt()
    val image = ImageBitmap(width, height)
    CanvasDrawScope().draw(
        density,
        LayoutDirection.Ltr,
        Canvas(image),
        Size(width.toFloat(), height.toFloat()),
    ) {
        val glow = Shadow(colors.meGlow, Offset.Zero, 4f * this.density)
        repeat(2) { drawText(layout, colors.meInk, Offset(room, room), shadow = glow) }
    }
    return image
}

internal fun DrawScope.drawYouLabel(sprite: ImageBitmap, centre: Offset, alpha: Float) {
    val top = centre.y + (15f - YouGlowRoom) * density
    drawImage(sprite, Offset(centre.x - sprite.width / 2f, top), alpha)
}

private val driftSeeds = ParkMiller(8).let { r -> FloatArray(5) { r().toFloat() * 6.3f } }

// The deepest drift that stands no higher than [height]. One of those drawn ahead, as a blend
// already shows the rim of the deeper one.
internal fun driftWithin(height: Float): Float {
    val amount = (height / DriftCrest - ThinnestDrift) / DriftGrowth
    return floor(amount.coerceIn(0f, 1f) * DriftDepths) / DriftDepths
}

internal fun driftPath(width: Float, amount: Float): Path {
    val thickness = ThinnestDrift + DriftGrowth * amount
    fun edge(x: Float) = minOf(x, width - x)
    fun corner(x: Float): Float {
        val near = 1f - (edge(x) / 22f).coerceIn(0f, 1f)
        return (1f - sqrt(1f - near * near)) * 22f
    }
    fun top(x: Float) =
        corner(x) -
            thickness *
                smooth(4f, 34f, edge(x)) *
                (.78f + .2f * sin(x * .031f + driftSeeds[0]) + .1f * sin(x * .083f + driftSeeds[1]))
    fun bottom(x: Float) =
        .5f +
            corner(x) +
            (1.2f + thickness * .2f) *
                smooth(4f, 24f, edge(x)) *
                (1f + .7f * sin(x * .07f + driftSeeds[2]) * sin(x * .021f + driftSeeds[3]))

    val path = Path()
    path.moveTo(5f, top(5f))
    var x = 7f
    while (x <= width - 5f) {
        path.lineTo(x, top(x))
        x += 2f
    }
    x = width - 5f
    while (x >= 5f) {
        path.lineTo(x, bottom(x))
        x -= 2f
    }
    path.close()
    return path
}

// The drift is drawn ahead at a few depths, and the two nearest blended: a path that changed under
// the running walk would be rasterised and uploaded anew, which makes frames late.
internal class SnowDrift(private val colors: SnowFootprintsColors) {
    private var width = 0
    private var density = 0f
    private var depths = emptyList<ImageBitmap>()

    // Pixels of the sprites to a dp, as coarse as the ground's.
    private var scale = 1f

    fun prepare(width: Int, density: Float) {
        if (width == this.width && density == this.density) return
        this.width = width
        this.density = density
        scale = min(density, 2f)
        val across = width / density
        val pixels =
            IntSize(ceil(across * scale).toInt(), ceil((DriftAbove + DriftBelow) * scale).toInt())
        val buffer = IntArray(pixels.width * pixels.height)
        val snow = Brush.verticalGradient(*colors.drift.toTypedArray(), startY = -15f, endY = 7f)
        depths =
            List(DriftDepths + 1) { depth ->
                val image = ImageBitmap(pixels.width, pixels.height)
                CanvasDrawScope().draw(
                    Density(1f),
                    LayoutDirection.Ltr,
                    Canvas(image),
                    Size(pixels.width.toFloat(), pixels.height.toFloat()),
                ) {
                    scale(scale, scale, Offset.Zero) {
                        translate(top = DriftAbove) {
                            drawPath(driftPath(across, depth / DriftDepths.toFloat()), snow)
                        }
                    }
                }
                image.readPixels(buffer)
                imageBitmapOf(buffer, pixels.width, pixels.height)
            }
    }

    // amount runs from no drift to speak of, at 0, to the deepest, at 1.
    fun DrawScope.draw(amount: Float) {
        if (depths.isEmpty()) return
        val level = amount.coerceIn(0f, 1f) * DriftDepths
        val under = level.toInt().coerceAtMost(DriftDepths - 1)
        val top = IntOffset(0, (-DriftAbove * density).roundToInt())
        val size =
            IntSize(
                (depths[0].width * density / scale).roundToInt(),
                (depths[0].height * density / scale).roundToInt(),
            )
        drawImage(depths[under], dstOffset = top, dstSize = size, filterQuality = FilterQuality.Low)
        // Each depth holds the one before it, so the deeper one only fades its own rim in.
        if (level > under) {
            drawImage(
                depths[under + 1],
                dstOffset = top,
                dstSize = size,
                alpha = level - under,
                filterQuality = FilterQuality.Low,
            )
        }
    }
}
