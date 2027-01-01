package dev.dimvlachos.lab.core.presentation.components.soapdrop

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.dimvlachos.lab.core.presentation.canvas2d.PixelSurface
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.canvas2d.smoothImageShader
import dev.dimvlachos.lab.core.presentation.components.singingglasses.drawTriangles
import dev.dimvlachos.lab.core.presentation.ui.SoapDropColors
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val WaveLightX = -.53f
private const val WaveLightY = -.85f

internal class SoapDropPainter {
    private var meshes: SoapMeshes? = null
    private var picture: ImageBitmap? = null
    private var filmed: FilmedPicture? = null
    private val photoPaint = Paint()
    private val filmedPaint = Paint()
    private val photoLightPaint = Paint().apply { blendMode = BlendMode.Plus }
    // Untextured triangles take the paint's colour as well as their own, and a new paint is black.
    private val colourPaint = Paint().apply { color = Color.White }
    private val lightPaint =
        Paint().apply {
            color = Color.White
            blendMode = BlendMode.Plus
        }
    private val filmPaint = Paint()
    private val wavePaint = Paint().apply { filterQuality = FilterQuality.Low }
    private var cropHorizon = 0f
    private var filmHeight = 0f
    private var filmLow = 0f
    private var filmNight = false
    private var filmMade = false
    private var waves: PixelSurface? = null
    // The first drop would be the first to draw a photo as light: it is drawn once at rest, with
    // nothing in it, so that the touch does not pay for setting it up.
    private var lightMade = false
    private val unseen =
        SoapMesh(3, shortArrayOf(0, 1, 2), textured = true).apply {
            place(1, 8f, 0f)
            place(2, 0f, 8f)
        }

    // While the film lies whole, a picture with it painted in saves a pass over the whole screen.
    suspend fun paintFilm(
        state: SoapDropState,
        image: ImageBitmap,
        horizon: Float,
        colours: SoapDropColors,
    ) {
        val width = state.width
        val height = state.height
        if (width <= 0f || height <= 0f) return
        val low = state.filmFoot()
        val crop = soapCrop(image.width, image.height, width, height, horizon)
        val picture =
            withContext(Dispatchers.Default) {
                filmedPicture(image, crop, filmShade(height, low, colours)).also {
                    it.prepareToDraw()
                }
            }
        filmedPaint.shader = smoothImageShader(picture)
        filmed = FilmedPicture(image, horizon, width, height, low, colours.night)
    }

    private fun filmed(state: SoapDropState, colours: SoapDropColors, alpha: Float): Boolean {
        val made = filmed ?: return false
        return state.holes.isEmpty() &&
            state.film >= 1f &&
            alpha >= 1f &&
            made.picture === picture &&
            made.horizon == cropHorizon &&
            made.width == state.width &&
            made.height == state.height &&
            made.low == filmLow &&
            made.night == colours.night
    }

    fun DrawScope.draw(
        state: SoapDropState,
        image: ImageBitmap?,
        horizon: Float,
        colours: SoapDropColors,
        imageAlpha: Float,
    ) {
        val width = state.width
        val height = state.height
        if (width <= 0f || height <= 0f) return
        drawRect(colours.deep, size = Size(width * density, height * density))
        val made = meshes?.takeIf { it.width == width && it.height == height }
        val shapes =
            made
                ?: SoapMeshes(width, height).also {
                    meshes = it
                    picture = null
                }
        if (image != null && (picture !== image || cropHorizon != horizon)) {
            picture = image
            cropHorizon = horizon
            val shader = smoothImageShader(image)
            photoPaint.shader = shader
            photoLightPaint.shader = shader
            shapes.crop = soapCrop(image.width, image.height, width, height, horizon)
        }
        shade(state, height, colours)
        shapes.fill(state)
        drawIntoCanvas { canvas ->
            canvas.save()
            canvas.scale(density, density)
            canvas.clipRect(0f, 0f, width, height)
            val whole = image != null && filmed(state, colours, imageAlpha)
            paint(canvas, shapes, state, image != null, imageAlpha, whole)
            canvas.restore()
        }
    }

    private fun paint(
        canvas: Canvas,
        shapes: SoapMeshes,
        state: SoapDropState,
        photo: Boolean,
        alpha: Float,
        whole: Boolean,
    ) {
        photoPaint.alpha = alpha
        photoLightPaint.alpha = alpha
        if (photo) {
            val paint = if (whole) filmedPaint else photoPaint
            triangles(canvas, shapes.photo, paint)
            for (i in 0 until shapes.rings) triangles(canvas, shapes.ringPhoto[i], photoPaint)
            triangles(canvas, shapes.chipPhoto, paint)
            if (!lightMade && alpha >= 1f) {
                lightMade = true
                triangles(canvas, unseen, photoLightPaint)
            }
        }
        if (!whole) shapes.film?.let { triangles(canvas, it, filmPaint) }
        triangles(canvas, shapes.shadow, colourPaint)
        triangles(canvas, shapes.rimDark, colourPaint)
        triangles(canvas, shapes.rimLight, lightPaint)
        // Still water is drawn once too: it is clear, and its bitmap is made before a touch.
        state.water
            ?.takeIf { it.moving || it.columns != waves?.width || it.rows != waves?.height }
            ?.let { waveLight(canvas, it) }
        for (i in 0 until shapes.rings) {
            triangles(canvas, shapes.soapDark[i], colourPaint)
            if (photo) triangles(canvas, shapes.soapLight[i], photoLightPaint)
        }
        for (i in 0 until shapes.rings) {
            triangles(canvas, shapes.ringDark[i], colourPaint)
            triangles(canvas, shapes.ringLight[i], lightPaint)
        }
    }

    private fun triangles(canvas: Canvas, mesh: SoapMesh, paint: Paint) {
        drawTriangles(
            canvas,
            mesh.positions,
            mesh.texCoords,
            mesh.colours,
            mesh.vertices,
            mesh.indices,
            mesh.indices.size,
            paint,
        )
    }

    private fun shade(state: SoapDropState, height: Float, colours: SoapDropColors) {
        val low = state.filmFoot()
        if (filmMade && height == filmHeight && low == filmLow && colours.night == filmNight) return
        filmHeight = height
        filmLow = low
        filmNight = colours.night
        filmMade = true
        filmPaint.shader =
            smoothImageShader(imageBitmapOf(filmShade(height, low, colours), 1, FilmShadeHeight))
    }

    private fun waveLight(canvas: Canvas, water: SoapWater) {
        val surface =
            waves?.takeIf { it.width == water.columns && it.height == water.rows }
                ?: PixelSurface(water.columns, water.rows).also { waves = it }
        val pixels = surface.pixels
        val slopesX = water.slopesX
        val slopesY = water.slopesY
        val lit = soapColour(0f, 224f / 255f, 238f / 255f, 250f / 255f)
        for (k in pixels.indices) {
            val light = -(slopesX[k] * WaveLightX + slopesY[k] * WaveLightY) * 1.5f
            pixels[k] =
                if (light > 0f) soapAlpha(min(1f, light) * .36f) or lit
                else soapAlpha(min(1f, -light) * .34f)
        }
        val cell = WaterCell.toInt()
        canvas.drawImageRect(
            image = surface.commit(),
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(water.columns, water.rows),
            dstOffset = IntOffset(-2 * cell, -2 * cell),
            dstSize = IntSize(water.columns * cell, water.rows * cell),
            paint = wavePaint,
        )
    }
}

private class FilmedPicture(
    val picture: ImageBitmap,
    val horizon: Float,
    val width: Float,
    val height: Float,
    val low: Float,
    val night: Boolean,
)

// How far up from the bottom the words reach.
private fun SoapDropState.filmFoot(): Float {
    var top = height
    for (i in pieces.indices) {
        val piece = pieces[i]
        if (piece.present && piece.index > SoapPieces.More)
            top = min(top, piece.homeY - piece.height / 2f)
    }
    return height - top
}

private fun filmedPicture(image: ImageBitmap, crop: SoapCrop, shade: IntArray): ImageBitmap {
    val out = ImageBitmap(image.width, image.height)
    val canvas = Canvas(out)
    canvas.drawImage(image, Offset.Zero, Paint())
    val width = image.width.toFloat()
    val paint = Paint().apply { shader = smoothImageShader(imageBitmapOf(shade, 1, shade.size)) }
    canvas.translate(0f, crop.top)
    canvas.scale(1f, crop.height / shade.size)
    // Past the crop the shade keeps its last colour: moving water looks a little over the edge.
    canvas.drawRect(0f, -shade.size.toFloat(), width, shade.size * 2f, paint)
    return out
}

// Not premultiplied, as imageBitmapOf takes it.
internal fun filmShade(height: Float, low: Float, colours: SoapDropColors): IntArray {
    val deep = colours.deep.toArgb()
    val tint = .05f + if (colours.night) .07f else 0f
    return IntArray(FilmShadeHeight) { row ->
        val y = (row + .5f) / FilmShadeHeight * height
        val up = height - y
        val shade =
            maxOf(
                .8f * soapRamp(low + 57f, low - 37f, up) +
                    .1f * soapRamp(low + 125f, low + 25f, up),
                .52f * soapRamp(104f, 0f, y),
            )
        val strength = min(.95f, shade * if (colours.night) 1.06f else 1f)
        val alpha = 1f - (1f - strength) * (1f - tint)
        val part = strength * (1f - tint) / alpha
        soapColour(
            alpha,
            (deep shr 16 and 0xff) / 255f * part,
            (deep shr 8 and 0xff) / 255f * part,
            (deep and 0xff) / 255f * part,
        )
    }
}
