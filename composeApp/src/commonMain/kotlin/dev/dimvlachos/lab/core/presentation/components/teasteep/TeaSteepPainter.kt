@file:Suppress("NOTHING_TO_INLINE")

package dev.dimvlachos.lab.core.presentation.components.teasteep

import androidx.compose.runtime.Stable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import co.touchlab.kermit.Logger
import dev.dimvlachos.lab.core.presentation.components.singingglasses.drawTriangles
import dev.dimvlachos.lab.core.presentation.ui.TeaSteepInk
import dev.dimvlachos.lab.resources.Res
import kotlin.coroutines.CoroutineContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

private const val BagWidth = 62f
private const val ShadowMargin = 14f
private const val ShadowLift = 10f
private const val StringTop = 48f
private const val StringKnot = 11f

private const val LemonWidth = 70f
private const val LemonHeight = 56f
private const val LemonHidden = 62f
private const val LemonWindow = 90f
private const val LemonColumns = 46

private const val Gravity = 1500f
private const val DropRise = 5f

internal class TeaBag(val dry: ImageBitmap, val wet: ImageBitmap)

@Stable
internal class TeaSteepPictures(
    val lake: ImageBitmap,
    val lightBag: TeaBag,
    val darkBag: TeaBag,
    val bagShadow: ImageBitmap,
    val lemon: ImageBitmap,
    val lemonShadow: ImageBitmap,
    val teaDrop: ImageBitmap,
    val lemonDrop: ImageBitmap,
)

internal suspend fun readTeaSteepPictures(
    on: CoroutineContext = Dispatchers.Default,
): TeaSteepPictures? =
    try {
        withContext(on) {
            suspend fun read(name: String) =
                Res.readBytes("files/teasteep/$name").decodeToImageBitmap().also {
                    it.prepareToDraw()
                }
            TeaSteepPictures(
                lake = read("lake.jpg"),
                lightBag = TeaBag(read("bag-dry-light.png"), read("bag-wet-light.png")),
                darkBag = TeaBag(read("bag-dry-dark.png"), read("bag-wet-dark.png")),
                bagShadow = read("bag-shadow.png"),
                lemon = read("lemon.png"),
                lemonShadow = read("lemon-shadow.png"),
                teaDrop = read("drop-tea.png"),
                lemonDrop = read("drop-lemon.png"),
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Logger.withTag("TeaSteep").w(e) { "The pictures could not be read" }
        null
    }

private inline fun byte(argb: Int, shift: Int): Int = argb ushr shift and 255

internal class TeaSteepPainter(private val amber: Float = TeaSteepInk.AmberInDark) {
    // The red that the deepest pull lets through in the dark, out of 255.
    private val deepest = byte(teaTint(1f, true), 16)

    // What the second pass adds: what multiplying took from the red, and some green past the
    // deepest pull.
    private val added =
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    -1f,
                    0f,
                    0f,
                    0f,
                    255f,
                    -amber,
                    0f,
                    0f,
                    0f,
                    amber * deepest,
                    0f,
                    0f,
                    0f,
                    0f,
                    0f,
                    0f,
                    0f,
                    0f,
                    1f,
                    0f,
                ),
            ),
        )

    private val lakeDimmed = ColorFilter.tint(TeaSteepInk.lakeInDark, BlendMode.Modulate)

    private val string = Path()
    private val stringShadow = Stroke(width = 2.4f, cap = StrokeCap.Round)
    private val stringBody = Stroke(width = 2f, cap = StrokeCap.Round)
    private val stringThread =
        Stroke(width = 1.3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.6f, .9f)))

    private val lemonPoints = FloatArray((LemonColumns + 1) * 4)
    private val lemonTexels = FloatArray((LemonColumns + 1) * 4)
    private val lemonColours = IntArray((LemonColumns + 1) * 2)
    private val lemonTriangles =
        ShortArray(LemonColumns * 6) { i ->
            val top = i / 6 * 2
            when (i % 6) {
                0 -> top
                1 -> top + 1
                2 -> top + 2
                3 -> top + 2
                4 -> top + 1
                else -> top + 3
            }.toShort()
        }
    private val lemonPaint = Paint()
    private var lemonImage: ImageBitmap? = null

    fun DrawScope.drawTeaLake(lake: ImageBitmap, dark: Boolean) {
        val scale = max(size.height / lake.height, size.width / lake.width)
        clipRect {
            withTransform(
                {
                    translate(0f, (size.height - lake.height * scale) / 2f)
                    scale(scale, scale, Offset.Zero)
                },
            ) {
                drawImage(lake, colorFilter = if (dark) lakeDimmed else null)
            }
        }
    }

    fun DrawScope.drawFlatTea(strength: Float, dark: Boolean) {
        if (strength <= 0f) return
        val tint = teaTint(strength, dark)
        drawRect(Color(tint), blendMode = BlendMode.Modulate)
        if (!dark) return
        val red = byte(tint, 16)
        val green = (amber * (deepest - red)).roundToInt().coerceIn(0, 255)
        drawRect(Color(255 - red, green, 0), blendMode = BlendMode.Plus)
    }

    fun DrawScope.drawTea(picture: TeaSteepPicture) {
        drawPass(picture, BlendMode.Modulate, null)
        if (picture.dark) drawPass(picture, BlendMode.Plus, added)
    }

    private fun DrawScope.drawPass(
        picture: TeaSteepPicture,
        blend: BlendMode,
        filter: ColorFilter?,
    ) {
        val across = size.width.roundToInt()
        val down = size.height.roundToInt()
        val column = picture.column
        if (column == null) {
            drawPage(picture, across, down, blend, filter)
            return
        }
        val left = (picture.columnLeft * density).roundToInt().toFloat()
        val top = ceil(picture.columnTop * density)
        val bottom = floor(picture.columnBottom * density).coerceAtLeast(top)
        val right = across.toFloat()
        clipRect(0f, 0f, right, top) { drawPage(picture, across, down, blend, filter) }
        clipRect(0f, bottom, right, down.toFloat()) {
            drawPage(picture, across, down, blend, filter)
        }
        clipRect(0f, top, left, bottom) { drawPage(picture, across, down, blend, filter) }
        clipRect(left, top, right, bottom) {
            drawImage(
                column,
                dstOffset = IntOffset(left.toInt(), 0),
                dstSize = IntSize(across - left.toInt(), down),
                colorFilter = filter,
                blendMode = blend,
            )
        }
    }

    private fun DrawScope.drawPage(
        picture: TeaSteepPicture,
        across: Int,
        down: Int,
        blend: BlendMode,
        filter: ColorFilter?,
    ) {
        drawImage(
            picture.page,
            dstSize = IntSize(across, down),
            colorFilter = filter,
            blendMode = blend,
        )
    }

    fun DrawScope.drawBag(state: TeaSteepState, pictures: TeaSteepPictures, dark: Boolean) {
        val place = state.place ?: return
        val sway = state.sway
        val depth = state.depth
        val speed = state.depthSpeed
        val angle = sway / (34f + max(0f, depth)) * 24f + state.swaySpeed * .018f
        val x = place.anchor + sway
        val bob = if (state.held && !state.reducedMotion) sin(state.time * 2.1f) * .6f else 0f
        val y = place.rest + depth + bob
        val left = x - BagWidth / 2f
        val d = density

        withTransform(
            {
                translate((left - ShadowMargin) * d, (y - ShadowLift) * d)
                rotate(-angle, Offset((BagWidth / 2f + 20f) * d, 20f * d))
                scale(d, d, Offset.Zero)
            },
        ) {
            drawImage(pictures.bagShadow)
        }

        val tip = y + StringKnot
        val slack = (-speed * .012f).coerceIn(0f, 9f) + (3f - depth * .05f).coerceIn(0f, 3f)
        val drop = tip - StringTop
        string.reset()
        string.moveTo(place.anchor, StringTop)
        string.cubicTo(
            place.anchor + slack,
            StringTop + drop * .35f,
            x - slack * .8f,
            StringTop + drop * .7f,
            x,
            tip,
        )
        withTransform({ scale(d, d, Offset.Zero) }) {
            withTransform({ translate(3f, 4f) }) {
                drawPath(string, TeaSteepInk.stringShadow, style = stringShadow)
            }
            drawPath(string, TeaSteepInk.stringBody, style = stringBody)
            drawPath(string, TeaSteepInk.stringThread, style = stringThread)
        }

        val bag = if (dark) pictures.darkBag else pictures.lightBag
        val scale = BagWidth * d / bag.dry.width
        withTransform(
            {
                translate(left * d, y * d)
                rotate(-angle, Offset(BagWidth / 2f * d, 0f))
                scale(scale, scale, Offset.Zero)
            },
        ) {
            drawImage(bag.dry)
            val wetness = state.wetness
            if (wetness > 0f) drawImage(bag.wet, alpha = wetness)
        }
    }

    fun DrawScope.drawLemon(state: TeaSteepState, pictures: TeaSteepPictures, dark: Boolean) {
        val place = state.place ?: return
        val arrival = state.lemonArrival
        if (arrival <= .01f) return
        val out = if (state.reducedMotion) 1f else smooth(0f, 1f, arrival)
        val d = density
        clipRect(top = TeaRim * d, bottom = (TeaRim + LemonWindow) * d) {
            withTransform(
                {
                    translate(
                        (place.lemonX - LemonWidth / 2f) * d,
                        (TeaRim - (1f - out) * LemonHidden) * d,
                    )
                    scale(d, d, Offset.Zero)
                },
            ) {
                drawImage(pictures.lemonShadow, Offset(-6f, -5f))
                drawWedge(pictures.lemon, state.pinch.coerceIn(0f, 1.15f), dark)
            }
        }
    }

    // Pinching the two ends folds the wedge, so each column moves in and down by how far it is
    // from the middle.
    private fun DrawScope.drawWedge(lemon: ImageBitmap, pinch: Float, dark: Boolean) {
        if (lemon !== lemonImage) {
            lemonImage = lemon
            lemonPaint.shader = ImageShader(lemon)
        }
        val colour = (if (dark) TeaSteepInk.lemonInDark else Color.White).toArgb()
        val wide = lemon.width.toFloat()
        val tall = lemon.height.toFloat()
        for (i in 0..LemonColumns) {
            val u = i.toFloat() / LemonColumns
            val m = 2f * u - 1f
            val folded = .5f + (u - .5f) * (1f - .24f * pinch * (.6f + .8f * abs(u - .5f)))
            val top = (m * m * 8f - 1.5f) * pinch
            val p = i * 4
            lemonPoints[p] = folded * LemonWidth
            lemonPoints[p + 1] = top
            lemonPoints[p + 2] = folded * LemonWidth
            lemonPoints[p + 3] = top + LemonHeight * (1f + .07f * pinch * (1f - m * m))
            lemonTexels[p] = u * wide
            lemonTexels[p + 1] = 0f
            lemonTexels[p + 2] = u * wide
            lemonTexels[p + 3] = tall
            lemonColours[i * 2] = colour
            lemonColours[i * 2 + 1] = colour
        }
        drawIntoCanvas {
            drawTriangles(
                it,
                lemonPoints,
                lemonTexels,
                lemonColours,
                lemonColours.size,
                lemonTriangles,
                lemonTriangles.size,
                lemonPaint,
            )
        }
    }

    fun DrawScope.drawDrops(state: TeaSteepState, pictures: TeaSteepPictures) {
        val falling = state.drops
        val d = density
        for (i in falling.indices) {
            val drop = falling[i]
            val time = drop.time
            if (time < 0f) continue
            val part = time / drop.duration
            val speed = (drop.x1 - drop.x0) / drop.duration
            val x = drop.x0 + speed * time
            val y = drop.y0 + (drop.y1 - drop.y0) * part * part
            val grown = .5f + .5f * smooth(0f, .18f, part)
            val image = if (drop.amber) pictures.teaDrop else pictures.lemonDrop
            val scale = 12f * d / image.width
            val lean = atan2(speed, Gravity * time + 200f) * 180f / PI.toFloat()
            withTransform(
                {
                    translate(x * d, (y - DropRise) * d)
                    rotate(-lean, Offset.Zero)
                    scale(grown * scale, (grown + .15f * part) * scale, Offset.Zero)
                },
            ) {
                drawImage(image, Offset(-image.width / 2f, -image.height / 2f))
            }
        }
    }
}
