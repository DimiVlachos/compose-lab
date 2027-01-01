package dev.dimvlachos.lab.core.presentation.components.sinkplug

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextPainter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import dev.dimvlachos.lab.core.presentation.canvas2d.PixelSurface
import dev.dimvlachos.lab.core.presentation.canvas2d.SpritePen
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.shader.PixelShader
import dev.dimvlachos.lab.core.presentation.ui.SinkPlugColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val Degrees = (180 / PI).toFloat()

// How far the shadow of a floating letter lies from it, for each dp of the light's reach: the
// light's slope.
private const val ShadowRight = .722f
private const val ShadowDown = .916f

// Dp a second the light patterns drift.
private const val DriftA = 6f
private const val DriftB = 4f

private const val ComposingY = 42f

// In the basin picture's own frame. [wet] is darker, so that it still reads through water.
internal class SinkPlugPlaceholder(val dry: ImageBitmap, val wet: ImageBitmap, val scale: Float)

internal fun sinkPlugPlaceholder(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
    colors: SinkPlugColors,
    geometry: SinkPlugGeometry,
    scale: Float,
    baseline: Float,
    fontScale: Float = 1f,
): SinkPlugPlaceholder {
    val across = ceil((geometry.width + 2 * BasinLeft) * scale).toInt()
    val down = ceil((BasinHeight + BasinTop + BasinBottom) * scale).toInt()
    val left = geometry.textStart + 24f
    val room = max((geometry.drainX - 20f - left) * scale, 0f).toInt()

    fun written(ink: Color): ImageBitmap {
        val words =
            measurer.measure(
                text,
                style.copy(color = ink),
                overflow = TextOverflow.Ellipsis,
                softWrap = false,
                maxLines = 1,
                constraints = Constraints(maxWidth = room),
                density = Density(scale, fontScale),
            )
        val glass =
            Paint().apply {
                color = ink
                this.style = PaintingStyle.Stroke
                strokeWidth = 1.9f * scale
                strokeCap = StrokeCap.Round
            }
        val image = ImageBitmap(across, down)
        val canvas = Canvas(image)
        canvas.translate(BasinLeft * scale, BasinTop * scale)
        val x = geometry.textStart
        canvas.drawCircle(Offset((x + 7f) * scale, 28.5f * scale), 5.6f * scale, glass)
        canvas.drawLine(
            Offset((x + 11.2f) * scale, 32.7f * scale),
            Offset((x + 15f) * scale, 36.5f * scale),
            glass,
        )
        canvas.translate(left * scale, (geometry.drainY + baseline) * scale - words.firstBaseline)
        TextPainter.paint(canvas, words)
        image.freeze()
        return image
    }

    return SinkPlugPlaceholder(
        written(colors.placeholderDry),
        written(colors.placeholderWet),
        scale,
    )
}

// The field's pictures, drawn in two layers so that the text field's selection and caret can lie
// between them. Both draw from the field's top left corner, outside its bounds for the shadow.
internal class SinkPlugPainter(
    val pictures: SinkPlugPictures,
    private val colors: SinkPlugColors,
    private val sprites: SinkPlugSprites,
    shader: PixelShader? = null,
) {
    private val shaded = shader?.let { ShadedWater(it, pictures, colors) }
    private val shore = SinkPlugShore()
    private val body = SinkPlugMesh(WaterRings)
    private val edge = SinkPlugMesh(EdgeRings, holed = false)
    private val bodyPen = pictures.water?.let { SpritePen(it.basin) }
    private val lightAPen = pictures.water?.let { SpritePen(it.lightA, adds = true) }
    private val lightBPen = pictures.water?.let { SpritePen(it.lightB, adds = true) }
    private val edgePen = SpritePen(imageBitmapOf(intArrayOf(-1), 1, 1).also { it.freeze() })
    private val dim = if (colors.night) .25f else .16f
    private val edgeColors =
        intArrayOf(
            colors.surfaceSheen.copy(alpha = 0f).toArgb(),
            colors.surfaceSheen.copy(alpha = .35f).toArgb(),
            Color.Black.copy(alpha = dim).toArgb(),
            0,
        )
    private val chain = SinkPlugChain()
    private val links = Path()
    private val shadowLink = Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    private val wire = Stroke(.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    private val ringLine = Stroke(1.5f)
    private val pose = LetterPose()

    fun DrawScope.drawBelow(
        state: SinkPlugState,
        placeholder: SinkPlugPlaceholder?,
        hint: Float,
    ) {
        state.picture
        sprites.letGo(state)
        scale(density, Offset.Zero) {
            basin()
            if (shaded != null) {
                with(shaded) { draw(state, placeholder, hint) }
            } else {
                water(state)
                if (placeholder != null && hint > 0f) {
                    image(placeholder.dry, placeholder.scale, hint)
                    image(placeholder.wet, placeholder.scale, hint * (1f - state.level))
                }
                plugOnWater(state)
                plugShadow(state)
            }
            letterShadows(state)
        }
    }

    fun DrawScope.drawAbove(state: SinkPlugState, composing: LineSpan? = null) {
        state.picture
        scale(density, Offset.Zero) {
            letters(state)
            if (composing != null) {
                drawLine(
                    colors.letter,
                    Offset(composing.left, ComposingY),
                    Offset(composing.right, ComposingY),
                    strokeWidth = 1.5f,
                )
            }
            plug(state)
        }
    }

    private fun DrawScope.image(picture: ImageBitmap, scale: Float, alpha: Float) {
        if (alpha <= 0f) return
        withTransform(
            {
                translate(-BasinLeft, -BasinTop)
                scale(1f / scale, 1f / scale, Offset.Zero)
            },
        ) {
            drawImage(picture, Offset.Zero, alpha = min(alpha, 1f))
        }
    }

    private fun DrawScope.sprite(
        picture: ImageBitmap,
        x: Float,
        y: Float,
        dp: Float,
        alpha: Float = 1f,
        turn: Float = 0f,
        blend: BlendMode = BlendMode.SrcOver,
        middle: Float = picture.height / 2f,
    ) {
        if (alpha <= 0f || dp <= 0f) return
        withTransform(
            {
                translate(x, y)
                if (turn != 0f) rotate(turn * Degrees, Offset.Zero)
                scale(dp, dp, Offset.Zero)
            },
        ) {
            drawImage(
                picture,
                Offset(-picture.width / 2f, -middle),
                alpha = min(alpha, 1f),
                blendMode = blend,
            )
        }
    }

    private fun DrawScope.basin() {
        image(pictures.basin, pictures.scale, 1f)
    }

    private fun DrawScope.water(state: SinkPlugState) {
        val water = pictures.water ?: return
        if (state.level >= 1f) return
        val geometry = state.geometry
        shore.lay(geometry, state.level, state.spin, state.whirl)

        body.lay(geometry, shore, state.level, state.whirl)
        body.tint { _, depth ->
            val wet = smooth(-.1f, .9f, depth)
            white(wet * (.25f + .75f * deep(depth)))
        }
        body.lie(BasinLeft, BasinTop, pictures.scale)
        drawIntoCanvas { body.draw(it, bodyPen!!) }

        body.tint { _, depth -> white(smooth(-.1f, .9f, depth) * deep(depth)) }
        val slideA = (state.time * DriftA) % LightPeriodA
        body.lie(BasinLeft + slideA, BasinTop + slideA * .4f, 1f)
        drawIntoCanvas { body.draw(it, lightAPen!!) }
        val slideB = (state.time * DriftB) % LightPeriodB
        body.lie(BasinLeft + LightPeriodB - slideB, BasinTop + slideB * .7f, 1f)
        drawIntoCanvas { body.draw(it, lightBPen!!) }

        val reach = geometry.waterRadius(state.level)
        val turning = min(abs(state.whirl) * 1.2f, 1f)
        if (turning > 0f && reach > 6f) {
            val size = min(reach / (WhirlPicture / 2f), 1f)
            sprite(
                water.whirl,
                geometry.drainX,
                geometry.drainY,
                size / pictures.scale,
                alpha = turning,
                turn = state.spin,
            )
        }

        val age = state.ringAge / RingSeconds
        if (age < 1f) {
            drawCircle(
                colors.glint,
                radius = 3f + 17f * age,
                center = state.ringAt,
                alpha = .45f * (1f - age) * (1f - state.level),
                style = ringLine,
            )
        }

        edge.lay(geometry, shore, state.level, state.whirl)
        edge.tint { ring, _ -> edgeColors[ring] }
        edge.lie(0f, 0f, 0f)
        drawIntoCanvas { edge.draw(it, edgePen) }
    }

    private fun DrawScope.plugOnWater(state: SinkPlugState) {
        val geometry = state.geometry
        if (geometry.waterRadius(state.level) < RimPicture / 2f) return
        sprite(
            pictures.rim,
            geometry.drainX,
            geometry.drainY,
            1f / pictures.scale,
            alpha = 1f - smooth(0f, .25f, state.lift),
            blend = BlendMode.Plus,
        )
    }

    private fun DrawScope.plugShadow(state: SinkPlugState) {
        val lift = state.lift
        val x = state.plug.x + 1.2f + 6f * lift
        val y = state.plug.y + 1.8f + 8f * lift
        val dp = ShadowPicture / pictures.shadowSeated.width
        sprite(pictures.shadowSeated, x, y, dp, alpha = .42f * (1f - lift))
        sprite(pictures.shadowLifted, x, y, dp, alpha = .26f * lift)
    }

    private fun DrawScope.letterShadows(state: SinkPlugState) {
        val geometry = state.geometry
        val reach = geometry.waterRadius(state.level)
        val inset = waterInset(state.level)
        state.forEachLetter { letter ->
            if (letter.piece.text.isBlank()) return@forEachLetter
            state.pose(letter, pose)
            if (pose.shadow <= 0f) return@forEachLetter
            // The middle of a joined word may lie past the rim while its end still floats.
            val x = geometry.width / 2f
            val nearest = x.coerceIn(pose.x - letter.spare, pose.x + letter.spare)
            val fromDrain = hypot(nearest - geometry.drainX, pose.y - geometry.drainY)
            val depth = min(-outsideBy(nearest, pose.y, geometry.width) - inset, reach - fromDrain)
            val fall = 1.2f + 3.2f * deep(depth)
            val picture = sprites.of(letter.piece)
            inTheWater(state, letter) {
                sprite(
                    picture.shadow,
                    pose.x + ShadowRight * fall,
                    pose.y + ShadowDown * fall,
                    pose.scale,
                    alpha = pose.shadow * smooth(-.1f, .9f, depth),
                    turn = pose.turn,
                    middle = picture.shadowMiddle,
                )
            }
        }
    }

    // A joined word may be wider than the field. It is cut at the rim and where the letters end
    // before the drain; as it sets off that end opens, so that none of it comes up at once.
    private inline fun DrawScope.inTheWater(
        state: SinkPlugState,
        letter: Floating,
        draw: DrawScope.() -> Unit,
    ) {
        if (letter.spare <= 0f) {
            draw()
            return
        }
        val geometry = state.geometry
        val inset = waterInset(0f)
        val end = geometry.textStart + geometry.textWidth + 8f
        val open = smooth(0f, .3f, state.progressOf(letter))
        clipRect(
            left = inset,
            top = inset,
            right = end + (geometry.width - inset - end) * open,
            bottom = BasinHeight - inset,
        ) {
            draw()
        }
    }

    private fun DrawScope.letters(state: SinkPlugState) {
        state.forEachLetter { letter ->
            if (letter.piece.text.isBlank()) return@forEachLetter
            state.pose(letter, pose)
            if (pose.alpha <= 0f) return@forEachLetter
            val picture = sprites.of(letter.piece)
            inTheWater(state, letter) {
                sprite(
                    picture.ink,
                    pose.x,
                    pose.y,
                    pose.scale * picture.inkWidth / picture.ink.width,
                    alpha = pose.alpha,
                    turn = pose.turn,
                    middle = picture.inkMiddle,
                )
            }
        }
    }

    private fun DrawScope.plug(state: SinkPlugState) {
        val lift = state.lift
        val x = state.plug.x
        val y = state.plug.y - lift * 2f
        chain.hang(state.geometry, x, y)
        links.rewind()
        links.moveTo(chain.x[0], chain.y[0])
        for (i in 1 until chain.x.size) links.lineTo(chain.x[i], chain.y[i])
        translate(1.1f + lift * 3f, 1.7f + lift * 4f) {
            drawPath(links, SinkPlugColors.ChainShadow, style = shadowLink)
        }
        val bead = 1f / pictures.scale
        sprite(pictures.plug, x, y, (1f + lift * .13f) * bead)
        drawPath(links, SinkPlugColors.ChainWire, style = wire)
        for (i in chain.beadX.indices) {
            val size = if (i == chain.beadX.lastIndex) 1.8f else 1f
            sprite(pictures.bead, chain.beadX[i], chain.beadY[i], size * bead)
        }
    }
}

private class ShadedWater(
    private val shader: PixelShader,
    private val pictures: SinkPlugPictures,
    private val colors: SinkPlugColors,
) {
    private val nothing = imageBitmapOf(intArrayOf(0), 1, 1).also { it.freeze() }
    private var floor: ImageBitmap? = null
    private var waves: PixelSurface? = null
    private var rippled = false

    init {
        shader.set("uTex", pictures.basin)
        shader.set("uK", pictures.scale)
        shader.set("uDark", if (colors.night) 1f else 0f)
        set("uWater", colors.water)
        set("uCaustic", colors.causticAdd)
        set("uPane", colors.pane)
        set("uGlint", colors.glint)
        set("uSheen", colors.surfaceSheen)
        set("uRim", colors.plugRim)
    }

    fun DrawScope.draw(state: SinkPlugState, placeholder: SinkPlugPlaceholder?, hint: Float) {
        val geometry = state.geometry
        ripple(state.waves)
        val written = placeholder?.dry ?: nothing
        if (written !== floor) {
            floor = written
            shader.set("uPhT", written)
            shader.set("uPhK", placeholder?.scale ?: 1f)
        }
        shader.set("uPh", if (placeholder == null) 0f else hint.coerceIn(0f, 1f))
        set("uGlaze", lerp(colors.placeholderDry, colors.placeholderWet, 1f - state.level))
        shader.set("uF", geometry.width, BasinHeight)
        shader.set("uS", geometry.drainX, geometry.drainY)
        shader.set("uT", state.time)
        shader.set("uIn", waterInset(state.level))
        shader.set("uR", geometry.waterRadius(state.level))
        shader.set("uV", state.whirl)
        shader.set("uSpin", state.spin)
        shader.set("uFilm", state.film)
        shader.set("uPlug", state.plug.x, state.plug.y, state.lift)
        drawRect(ShaderBrush(shader.shader()), size = Size(geometry.width, BasinHeight))
    }

    // The ripples' picture, made again only while they move and once more when they have stopped.
    private fun ripple(ripples: SinkPlugWaves) {
        var surface = waves
        if (surface == null || surface.width != ripples.columns) {
            surface = PixelSurface(ripples.columns, ripples.rows)
            waves = surface
        } else if (!ripples.active && !rippled) {
            return
        }
        ripples.pack(surface.pixels)
        rippled = ripples.active
        shader.set("uWave", surface.commit())
        shader.set("uGrid", ripples.columns.toFloat(), ripples.rows.toFloat())
    }

    private fun set(name: String, color: Color) =
        shader.set(name, color.red, color.green, color.blue)
}

private fun white(alpha: Float): Int =
    ((alpha.coerceIn(0f, 1f) * 255f).roundToInt() shl 24) or 0xFFFFFF

private fun deep(depth: Float): Float {
    val t = (depth / 11f).coerceIn(0f, 1f)
    return t * (2f - t)
}
