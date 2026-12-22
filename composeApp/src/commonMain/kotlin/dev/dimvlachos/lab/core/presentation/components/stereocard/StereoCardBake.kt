package dev.dimvlachos.lab.core.presentation.components.stereocard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.ui.StereoCardColors
import dev.dimvlachos.lab.core.presentation.ui.StereoCardInks
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val ArchShare = .15f
internal const val ShadowSpriteSize = 160f
internal const val PrintShadowMargin = 26f
internal const val EdgeMargin = 2f
internal const val EdgeScale = 1.16f
internal const val CardCorner = 9f
internal const val BoardTop = 16f

private const val MaxArtDensity = 3.4f
private const val PhotoOversample = 1.18f
private const val SideCaptionSize = 7.5f
private const val SideCaptionSpacing = 1.6f
private const val SideCaptionInset = 13f

internal data class StereoArtSize(
    val cw: Float,
    val pw: Float,
    val ph: Float,
    val ch: Float,
    val density: Float,
) {
    val photoScale: Float
        get() = pw / PhotoW * density * PhotoOversample
}

internal fun StereoGeometry.artSize(density: Float) =
    StereoArtSize(cw, pw, ph, ch, min(density, MaxArtDensity))

internal class BakedLayer(
    val source: StereoLayer,
    val image: ImageBitmap,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
)

internal class StereoPairArt(
    val size: StereoArtSize,
    val layers: List<BakedLayer>,
    val left: ImageBitmap,
    val right: ImageBitmap,
)

internal class StereoSprites(
    val shadow: ImageBitmap,
    val printShadow: ImageBitmap,
    val edge: ImageBitmap,
    val frame: ImageBitmap,
)

internal data class StereoCardCaptions(
    val left: TextLayoutResult,
    val right: TextLayoutResult,
    val resolution: Float,
)

internal fun measureStereoLettering(
    measurer: TextMeasurer,
    serif: FontFamily,
    text: String,
    size: Float,
    spacing: Float,
    resolution: Float,
): TextLayoutResult {
    val unit = Density(1f, 1f)
    val style =
        with(unit) {
            TextStyle(
                fontFamily = serif,
                fontWeight = FontWeight.SemiBold,
                fontSize = (size * resolution).toSp(),
                letterSpacing = (spacing * resolution).toSp(),
            )
        }
    return measurer.measure(text, style, softWrap = false, maxLines = 1, density = unit)
}

internal fun Canvas2D.archPath(x: Float, y: Float, w: Float, h: Float, a: Float, r: Float = 2f) {
    beginPath()
    moveTo(x, y + h - r)
    lineTo(x, y + a)
    bezierCurveTo(x + w * .015f, y + a * .42f, x + w * .2f, y, x + w / 2, y)
    bezierCurveTo(x + w * .8f, y, x + w * .985f, y + a * .42f, x + w, y + a)
    lineTo(x + w, y + h - r)
    quadraticCurveTo(x + w, y + h, x + w - r, y + h)
    lineTo(x + r, y + h)
    quadraticCurveTo(x, y + h, x, y + h - r)
    closePath()
}

// Eyes −½ and +½ are the two photos as taken.
internal fun Canvas2D.stereoView(
    layers: List<BakedLayer>,
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    e: Float,
    z: Float,
) {
    save()
    translate(x, y)
    scale(w / PhotoW, h / PhotoH)
    for (layer in layers) {
        save()
        if (z != 0f) {
            val q = 1 + z * .055f * layer.source.near / 12
            translate(50f, 60f)
            scale(q, q)
            translate(-50f, -60f)
        }
        transform(1f, 0f, e * layer.source.b, 1f, e * layer.source.a, 0f)
        drawImage(layer.image, layer.x, layer.y, layer.w, layer.h)
        restore()
    }
    restore()
}

private fun paint(layer: StereoLayer, canvas: Canvas2D) {
    canvas.lineJoin = "round"
    layer.paint(canvas)
}

internal fun paintedBounds(layer: StereoLayer): Rect {
    val width = (PhotoW + 2 * MarginX).toInt()
    val height = (PhotoH + 2 * MarginY).toInt()
    val probe = Canvas2D.create(width, height)
    probe.translate(MarginX, MarginY)
    paint(layer, probe)
    val pixels = IntArray(width * height)
    probe.bitmap.readPixels(pixels)
    var left = width
    var top = height
    var right = 0
    var bottom = 0
    for (i in pixels.indices) {
        if (pixels[i] ushr 24 == 0) continue
        val x = i % width
        val y = i / width
        left = minOf(left, x)
        right = maxOf(right, x + 1)
        top = minOf(top, y)
        bottom = maxOf(bottom, y + 1)
    }
    if (right == 0) return Rect.Zero
    return Rect(
        (left - 1).coerceAtLeast(0) - MarginX,
        (top - 1).coerceAtLeast(0) - MarginY,
        (right + 1).coerceAtMost(width) - MarginX,
        (bottom + 1).coerceAtMost(height) - MarginY,
    )
}

private fun Canvas2D.done(): ImageBitmap = bitmap.also {
    it.freeze()
    it.prepareToDraw()
}

private fun bakeLayer(layer: StereoLayer, k: Float): BakedLayer {
    val bounds = paintedBounds(layer)
    val width = ceil(bounds.width * k).toInt().coerceAtLeast(1)
    val height = ceil(bounds.height * k).toInt().coerceAtLeast(1)
    val canvas = Canvas2D.create(width, height)
    canvas.scale(k, k)
    canvas.translate(-bounds.left, -bounds.top)
    paint(layer, canvas)
    return BakedLayer(layer, canvas.done(), bounds.left, bounds.top, width / k, height / k)
}

internal fun bakePair(scene: StereoScene, size: StereoArtSize): StereoPairArt {
    val k = size.photoScale
    val layers = StereoScenes.layers(scene).map { bakeLayer(it, k) }

    fun still(e: Float): ImageBitmap {
        val width = (PhotoW * k).roundToInt().coerceAtLeast(1)
        val height = (PhotoH * k).roundToInt().coerceAtLeast(1)
        val canvas = Canvas2D.create(width, height)
        canvas.stereoView(layers, 0f, 0f, width.toFloat(), height.toFloat(), e, 0f)
        return canvas.done()
    }
    return StereoPairArt(size, layers, still(-.5f), still(.5f))
}

private fun scaled(w: Float, h: Float, density: Float): Canvas2D {
    val canvas =
        Canvas2D.create(
            (w * density).roundToInt().coerceAtLeast(1),
            (h * density).roundToInt().coerceAtLeast(1),
        )
    canvas.scale(density, density)
    return canvas
}

private fun shadowSprite(): ImageBitmap {
    val canvas = Canvas2D.create(ShadowSpriteSize.toInt(), ShadowSpriteSize.toInt())
    canvas.setShadowColor(StereoCardInks.Shadow)
    canvas.shadowBlur = 22f
    canvas.shadowOffsetX = 400f
    canvas.fillStyle = StereoCardInks.Shadow
    canvas.fillRect(-370f, 30f, 100f, 100f)
    return canvas.done()
}

// The prints' own shadow has their arch, so nothing square shows past the shoulders.
private fun printShadow(size: StereoArtSize): ImageBitmap {
    val m = PrintShadowMargin
    val d = size.density
    val canvas = scaled(size.pw + 2 * m, size.ph + 2 * m, d)
    canvas.setShadowColor(StereoCardInks.PrintShadow)
    canvas.shadowBlur = 13 * d
    canvas.shadowOffsetX = 2000 * d
    canvas.fillStyle = StereoCardInks.Shadow
    canvas.archPath(m - 2000, m, size.pw, size.ph, size.ph * ArchShare)
    canvas.fill()
    return canvas.done()
}

private fun edgeSprite(size: StereoArtSize, draw: Canvas2D.(Float, Float, Float) -> Unit) =
    scaled(
            size.pw * EdgeScale + 2 * EdgeMargin,
            size.ph * EdgeScale + 2 * EdgeMargin,
            size.density,
        )
        .run {
            translate(EdgeMargin, EdgeMargin)
            draw(size.pw * EdgeScale, size.ph * EdgeScale, size.ph * ArchShare * EdgeScale)
            done()
        }

internal fun bakeSprites(size: StereoArtSize): StereoSprites {
    val edge =
        edgeSprite(size) { w, h, a ->
            archPath(.5f, .5f, w - 1, h - 1, a)
            strokeStyle = StereoCardInks.EdgeDark
            lineWidth = 1.1f
            stroke()
            archPath(1.5f, 1.5f, w - 3, h - 3, a)
            strokeStyle = StereoCardInks.EdgeLight
            stroke()
        }
    val frame =
        edgeSprite(size) { w, h, a ->
            archPath(0f, 0f, w, h, a)
            clip()
            for ((width, alpha) in listOf(15f to .05f, 10f to .06f, 6f to .08f, 3f to .11f)) {
                archPath(1f, 2f, w - 1, h, a)
                lineWidth = width
                strokeStyle = StereoCardInks.Frame.copy(alpha = alpha)
                stroke()
            }
        }
    return StereoSprites(shadowSprite(), printShadow(size), edge, frame)
}

private fun Canvas2D.lettering(
    layout: TextLayoutResult,
    resolution: Float,
    x: Float,
    y: Float,
    angle: Float,
) {
    save()
    translate(x, y)
    rotate(angle)
    scale(1 / resolution, 1 / resolution)
    val width = layout.multiParagraph.getLineWidth(0)
    drawUnder {
        it.translate(-width / 2, 2.5f * resolution - layout.firstBaseline)
        layout.multiParagraph.paint(it, StereoCardInks.SideCaption)
    }
    restore()
}

internal fun bakeCard(
    size: StereoArtSize,
    colors: StereoCardColors,
    captions: StereoCardCaptions?,
): ImageBitmap {
    val w = size.cw
    val h = size.ch
    val canvas = scaled(w, h, size.density)
    canvas.beginPath()
    canvas.roundRect(0f, 0f, w, h, CardCorner)
    canvas.save()
    canvas.clip()
    canvas.fillStyle =
        canvas.createLinearGradient(0f, 0f, w, h).apply {
            addColorStop(0f, colors.cardTop)
            addColorStop(.5f, colors.cardMiddle)
            addColorStop(1f, colors.cardBottom)
        }
    canvas.fillRect(0f, 0f, w, h)

    val r = parkMiller(77)
    repeat(ceil(w * h / 9).toInt()) {
        canvas.fillStyle = if (r() < .5f) StereoCardInks.GrainLight else StereoCardInks.GrainDark
        canvas.fillRect(r() * w, r() * h, .6f + r() * 2.4f, .6f)
    }
    repeat(26) {
        val x = r() * w
        val y = r() * h
        val q = 1 + r() * 4
        canvas.fillStyle =
            canvas.createRadialGradient(x, y, 0f, x, y, q).apply {
                addColorStop(0f, StereoCardInks.Foxing)
                addColorStop(1f, StereoCardInks.FoxingEdge)
            }
        canvas.fillRect(x - q, y - q, 2 * q, 2 * q)
    }

    val left = w / 2 - size.pw - 4
    for (x in floatArrayOf(left, left + size.pw + 8)) {
        canvas.archPath(x - .5f, BoardTop - .5f, size.pw + 1, size.ph + 1, size.ph * ArchShare)
        canvas.fillStyle = colors.board
        canvas.fill()
        canvas.strokeStyle = StereoCardInks.BoardRim
        canvas.lineWidth = .8f
        canvas.stroke()
    }

    canvas.fillStyle =
        canvas.createLinearGradient(0f, 0f, w, 0f).apply {
            addColorStop(0f, StereoCardInks.BowLeft)
            addColorStop(.12f, StereoCardInks.BowLeftFade)
            addColorStop(.42f, StereoCardInks.BowCrest)
            addColorStop(.62f, StereoCardInks.BowCrestFade)
            addColorStop(1f, StereoCardInks.BowRight)
        }
    canvas.fillRect(0f, 0f, w, h)
    canvas.fillStyle =
        canvas.createLinearGradient(0f, 0f, 0f, h).apply {
            addColorStop(0f, StereoCardInks.LipLit)
            addColorStop(.015f, StereoCardInks.LipLitEnd)
            addColorStop(.97f, StereoCardInks.LipShadeStart)
            addColorStop(1f, StereoCardInks.LipShade)
        }
    canvas.fillRect(0f, 0f, w, h)

    if (captions != null) {
        val y = h / 2 - 6
        val quarter = PI.toFloat() / 2
        canvas.lettering(captions.left, captions.resolution, SideCaptionInset, y, -quarter)
        canvas.lettering(captions.right, captions.resolution, w - SideCaptionInset, y, quarter)
    }
    canvas.restore()

    canvas.beginPath()
    canvas.roundRect(.5f, .5f, w - 1, h - 1, CardCorner)
    canvas.strokeStyle = StereoCardInks.Border
    canvas.lineWidth = 1f
    canvas.stroke()
    return canvas.done()
}

// Each piece is baked for one size and kept until another replaces it, drawn scaled meanwhile.
internal class StereoArt {
    private val pairs = mutableStateMapOf<StereoScene, StereoPairArt>()

    var sprites by mutableStateOf<StereoSprites?>(null)
        private set

    var card by mutableStateOf<ImageBitmap?>(null)
        private set

    private var spritesFor: StereoArtSize? = null
    private var cardFor: List<Any?>? = null

    fun pair(scene: StereoScene): StereoPairArt? = pairs[scene]

    suspend fun bake(
        scenes: List<StereoScene>,
        size: StereoArtSize,
        colors: StereoCardColors,
        captions: StereoCardCaptions?,
        dispatcher: CoroutineDispatcher = Dispatchers.Default,
    ) {
        if (spritesFor != size) {
            sprites = withContext(dispatcher) { bakeSprites(size) }
            spritesFor = size
        }
        val cardKey = listOf(size, colors, captions)
        if (cardFor != cardKey) {
            card = withContext(dispatcher) { bakeCard(size, colors, captions) }
            cardFor = cardKey
        }
        for (scene in scenes) {
            if (pairs[scene]?.size != size) {
                pairs[scene] = withContext(dispatcher) { bakePair(scene, size) }
            }
        }
    }
}

// Kept while the screen is up: Watch composes the demo afresh, and the new card draws its prints at
// once rather than on a blank board while they bake again.
private object Baked {
    var art: StereoArt? = null
    var users = 0
}

// Counted from composition, before the screen it replaces is forgotten, so a Watch keeps the art
// and leaving the demo lets it go.
private class BakedClaim : RememberObserver {
    init {
        Baked.users++
    }

    override fun onRemembered() = Unit

    override fun onForgotten() = letGo()

    override fun onAbandoned() = letGo()

    private fun letGo() {
        if (--Baked.users == 0) Baked.art = null
    }
}

@Composable
internal fun rememberStereoArt(
    scenes: List<StereoScene>,
    geometry: StereoGeometry?,
    colors: StereoCardColors,
    serif: FontFamily,
    leftCaption: String,
    rightCaption: String,
): StereoArt {
    remember { BakedClaim() }
    val art = remember { Baked.art ?: StereoArt().also { Baked.art = it } }
    val density = LocalDensity.current.density
    val measurer = rememberTextMeasurer()
    val resolution = min(density, MaxArtDensity)
    val captions =
        remember(measurer, serif, leftCaption, rightCaption, resolution) {
            fun side(text: String) =
                measureStereoLettering(
                    measurer,
                    serif,
                    text,
                    SideCaptionSize,
                    SideCaptionSpacing,
                    resolution,
                )
            StereoCardCaptions(side(leftCaption), side(rightCaption), resolution)
        }
    val size = geometry?.artSize(density)
    LaunchedEffect(art, scenes, size, colors, captions) {
        if (size != null) art.bake(scenes, size, colors, captions)
    }
    return art
}
