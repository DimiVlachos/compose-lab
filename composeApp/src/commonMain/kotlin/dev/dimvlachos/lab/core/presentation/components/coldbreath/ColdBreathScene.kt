package dev.dimvlachos.lab.core.presentation.components.coldbreath

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.IntOffset
import dev.dimvlachos.lab.core.presentation.canvas2d.CornersPerQuad
import dev.dimvlachos.lab.core.presentation.canvas2d.IndicesPerQuad
import dev.dimvlachos.lab.core.presentation.canvas2d.SpriteBatch
import dev.dimvlachos.lab.core.presentation.canvas2d.SpritePen
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.shader.PixelShader
import dev.dimvlachos.lab.core.presentation.ui.ColdBreathFilmColors
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.coldbreath_people_cold
import dev.dimvlachos.lab.resources.coldbreath_people_warm
import dev.dimvlachos.lab.resources.coldbreath_portrait_cold
import dev.dimvlachos.lab.resources.coldbreath_portrait_warm
import dev.dimvlachos.lab.resources.coldbreath_wide_cold
import dev.dimvlachos.lab.resources.coldbreath_wide_warm
import kotlin.coroutines.CoroutineContext
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.imageResource

internal class ColdBreathPictures(
    val porchWarm: ImageBitmap,
    val porchCold: ImageBitmap,
    val peopleWarm: ImageBitmap,
    val peopleCold: ImageBitmap,
)

// Not imageResource, which decodes these megapixels on the main thread while composing.
internal suspend fun readColdBreathPictures(
    wide: Boolean,
    decoding: CoroutineContext,
): ColdBreathPictures =
    withContext(decoding) {
        suspend fun read(name: String): ImageBitmap =
            Res.readBytes("drawable/coldbreath_$name.webp").decodeToImageBitmap().also {
                it.freeze()
                // Or the cold ones would go to the GPU in the first frame of the first pull.
                it.prepareToDraw()
            }
        val shape = if (wide) "wide" else "portrait"
        ColdBreathPictures(
            porchWarm = read("${shape}_warm"),
            porchCold = read("${shape}_cold"),
            peopleWarm = read("people_warm"),
            peopleCold = read("people_cold"),
        )
    }

// The four stills of the episodes that follow, two by two.
internal suspend fun readColdBreathStills(decoding: CoroutineContext): ImageBitmap =
    withContext(decoding) {
        Res.readBytes("drawable/coldbreath_next.webp").decodeToImageBitmap()
    }

// For previews, which draw one frame and wait for nothing.
@Composable
internal fun coldBreathPicturesNow(wide: Boolean): ColdBreathPictures =
    ColdBreathPictures(
        porchWarm =
            imageResource(
                if (wide) Res.drawable.coldbreath_wide_warm
                else Res.drawable.coldbreath_portrait_warm,
            ),
        porchCold =
            imageResource(
                if (wide) Res.drawable.coldbreath_wide_cold
                else Res.drawable.coldbreath_portrait_cold,
            ),
        peopleWarm = imageResource(Res.drawable.coldbreath_people_warm),
        peopleCold = imageResource(Res.drawable.coldbreath_people_cold),
    )

// How the two stand at one moment, one value to each speaker: the jaw and the eyes from 0 to 1,
// the nod in radians. [time] only runs while the film plays.
internal class ColdBreathFigures {
    val open = FloatArray(2)
    val nod = FloatArray(2)
    val shut = FloatArray(2)
    var time = 0f
}

private const val PivotY = 1.15f
private const val MouthX = .47f
private const val MouthY = .705f

internal fun ColdBreathFilm.mouth(speaker: Speaker, nod: Float): Offset {
    val head = heads[speaker.ordinal]
    val c = cos(nod)
    val s = sin(nod)
    val dy = MouthY - PivotY
    return Offset(
        head.originX + head.facing * head.face * (MouthX * c - dy * s),
        head.originY + head.face * (PivotY + MouthX * s + dy * c),
    )
}

// Where each drawing sits in the people's picture, and the part of a head it shows, in units of the
// face: the hairline at 0, the chin at 1, looking right.
internal object ColdBreathPeople {
    const val JawFrames = 13
    const val Gutter = 2
    val HeadBox = Rect(-1f, -.958696f, .95f, 1.6f)
    val BodyBox = Rect(-1.32f, .93f, .92f, 3f)
    val EyeBox = Rect(.25f, .28f, .43f, .39f)
    private val jawBoxes = arrayOf(Rect(0f, .6f, .53f, 1.08f), Rect(-.16f, .26f, .53f, 1.24f))
    private val units = floatArrayOf(184f, 193.2f)

    fun unit(speaker: Int): Float = units[speaker]

    fun jawBox(speaker: Int): Rect = jawBoxes[speaker]

    fun head(speaker: Int): IntOffset = IntOffset(if (speaker == 0) 0 else 363, 0)

    fun body(speaker: Int): IntOffset = IntOffset(if (speaker == 0) 744 else 1161, 0)

    fun eye(speaker: Int): IntOffset = IntOffset(if (speaker == 0) 1598 else 1636, 0)

    fun jaw(speaker: Int, frame: Int): IntOffset =
        if (speaker == 0) {
            if (frame < 5) IntOffset(1518 + 102 * frame, 499) else IntOffset(102 * (frame - 5), 693)
        } else {
            if (frame < 2) IntOffset(1675 + 138 * frame, 0) else IntOffset(138 * (frame - 2), 499)
        }
}

// The mesh rows are this tall, so that cold can come down the people from the top.
private const val PeopleRow = 10f
private const val PorchRows = 16
private const val PorchColumns = 12
private const val LakeStrips = 12
private const val LakeTop = .63f
private const val LakeFoot = .705f
private const val MaxFlakes = 1600
private const val VignetteUnits = 1000f
private const val VignetteReach = .77f
private val VignetteStops = floatArrayOf(0f, .25f, .4f, .55f, .7f, .85f, 1f)
private val VignetteShades =
    FloatArray(VignetteStops.size) {
        min(1f, .352f * (VignetteStops[it] * VignetteReach).pow(2.2f))
    }

// Past this the lamp's chill is under half of one step of a colour, in film heights.
private const val ChillReach = .36f

private const val Head = 0
private const val Jaw = 1
private const val Eye = 2

private class PeopleQuad(val speaker: Int, val part: Int, val box: Rect)

// The painted film with no breath and no words on it. The canvas is in film dp.
internal class ColdBreathPainting(
    private val film: ColdBreathFilm,
    private val pictures: ColdBreathPictures,
) {
    private val width = film.width
    private val height = film.height
    private val paint = Paint()
    private var bound: PixelShader? = null

    private val porchWarmPen by lazy { SpritePen(pictures.porchWarm) }
    private val porchColdPen by lazy { SpritePen(pictures.porchCold) }
    private val peopleWarmPen by lazy { SpritePen(pictures.peopleWarm) }
    private val peopleColdPen by lazy { SpritePen(pictures.peopleCold) }

    private val headQuads =
        listOf(0, 1).flatMap { speaker ->
            val box = ColdBreathPeople.HeadBox
            val jaw = ColdBreathPeople.jawBox(speaker)
            val rows = cuts(box.top, box.bottom, film.heads[speaker].face, jaw.top, jaw.bottom)
            val columns = listOf(box.left, jaw.left, jaw.right, box.right)
            val skin = ArrayList<PeopleQuad>()
            val mouth = ArrayList<PeopleQuad>()
            for ((top, bottom) in rows.zipWithNext()) {
                for ((left, right) in columns.zipWithNext()) {
                    val inJaw = left == jaw.left && top >= jaw.top && bottom <= jaw.bottom
                    val part = if (inJaw) Jaw else Head
                    val into = if (inJaw) mouth else skin
                    into += PeopleQuad(speaker, part, Rect(left, top, right, bottom))
                }
            }
            skin + mouth + PeopleQuad(speaker, Eye, ColdBreathPeople.EyeBox)
        }
    private val heads = Quads(headQuads.size)

    private val bodyQuads =
        listOf(0, 1).flatMap { speaker ->
            val box = ColdBreathPeople.BodyBox
            cuts(box.top, box.bottom, film.heads[speaker].face).zipWithNext { top, bottom ->
                PeopleQuad(speaker, Head, Rect(box.left, top, box.right, bottom))
            }
        }
    private val bodies = Quads(bodyQuads.size)

    private val porch = Quads(PorchRows * PorchColumns)
    private val lake = Quads(LakeStrips * PorchColumns)
    // The vignette at the corners of the porch's and the lake's quads. The lake moves too little
    // for its share to change.
    private val porchShades = shades(PorchRows) { row -> row / PorchRows.toFloat() }
    private val lakeShades = shades(LakeStrips) { strip -> lakeLine(strip) }
    private val lampShade by lazy { lit(film.lamp.x, film.lamp.y) }
    private var shaded = false
    private val scrim = Quads(ScrimStops.size - 1)
    private val scrimPen by lazy { SpritePen(imageBitmapOf(IntArray(4) { -1 }, 2, 2)) }
    private val flakes by lazy { SpriteBatch(flakeSprite(), MaxFlakes) }

    private val lampGlow = glow { d -> .16f * exp(-d * d * 42f) to .055f * exp(-d * 3.4f) }
    private val lampChill = glow { d -> .10f * exp(-d * d * 42f) to 0f }
    private val vignette =
        Paint().apply {
            shader =
                RadialGradientShader(
                    center = Offset.Zero,
                    radius = VignetteReach * VignetteUnits,
                    colors = VignetteShades.map { Color(0f, 0f, 0f, it) },
                    colorStops = VignetteStops.toList(),
                )
        }

    init {
        fillPorch()
        fillScrimPlace()
    }

    fun drawAir(
        canvas: Canvas,
        shader: PixelShader?,
        cold: Float,
        time: Float,
        snow: Float,
        density: Float,
    ) {
        val flicker = .94f + .06f * ColdBreathNoise.value(time * 1.7f, 3f)
        if (shader != null) {
            bind(shader)
            shader.set(AirUniforms.Chill, cold)
            shader.set(AirUniforms.Time, time)
            shader.set(AirUniforms.Snow, snow)
            shader.set(AirUniforms.Flicker, flicker)
            paint.shader = shader.shader()
            canvas.drawRect(0f, 0f, width, height, paint)
            return
        }
        // Without snow the vignette is in the porch's own colours, which saves a layer over the
        // whole film. Snow lies over the porch, so then it has to be painted on top of both.
        shaded = snow <= 0.001f
        drawPorch(canvas, cold, time)
        drawLamp(canvas, cold, flicker)
        if (!shaded) {
            drawSnow(canvas, time, snow, density)
            drawVignette(canvas)
        }
    }

    fun drawPeople(canvas: Canvas, cold: Float, figures: ColdBreathFigures, time: Float) {
        drawHeads(canvas, cold, figures)
        drawBodies(canvas, cold, time)
    }

    fun drawHeads(canvas: Canvas, cold: Float, figures: ColdBreathFigures) {
        for (i in headQuads.indices) {
            val quad = headQuads[i]
            val speaker = quad.speaker
            val head = film.heads[speaker]
            val c = cos(figures.nod[speaker])
            val s = sin(figures.nod[speaker])
            val box = quad.box
            for (corner in 0 until CornersPerQuad) {
                val ux = if (corner == 1 || corner == 2) box.right else box.left
                val uy = if (corner >= 2) box.bottom else box.top
                val x = head.originX + head.facing * head.face * (ux * c - (uy - PivotY) * s)
                val y = head.originY + head.face * (PivotY + ux * s + (uy - PivotY) * c)
                heads.place(i, corner, x, y)
                val alpha = if (quad.part == Eye && figures.shut[speaker] <= .5f) 0f else 1f
                heads.warm[i * CornersPerQuad + corner] = white(alpha)
                heads.cold[i * CornersPerQuad + corner] = white(alpha * grade(cold, y))
            }
            val open = figures.open[speaker].coerceIn(0f, 1f)
            val frame = (open * (ColdBreathPeople.JawFrames - 1)).roundToInt()
            val cell =
                when (quad.part) {
                    Jaw -> ColdBreathPeople.jaw(speaker, frame)
                    Eye -> ColdBreathPeople.eye(speaker)
                    else -> ColdBreathPeople.head(speaker)
                }
            val shown =
                when (quad.part) {
                    Jaw -> ColdBreathPeople.jawBox(speaker)
                    Eye -> ColdBreathPeople.EyeBox
                    else -> ColdBreathPeople.HeadBox
                }
            source(heads, i, speaker, cell, shown, box)
        }
        heads.draw(canvas, peopleWarmPen, heads.warm)
        if (cold > 0f) heads.draw(canvas, peopleColdPen, heads.cold)
    }

    private fun drawBodies(canvas: Canvas, cold: Float, time: Float) {
        for (i in bodyQuads.indices) {
            val quad = bodyQuads[i]
            val speaker = quad.speaker
            val head = film.heads[speaker]
            val breath = .0028f * sin(time * (if (speaker == 0) 1.5f else 1.27f) + speaker * 2)
            val box = quad.box
            for (corner in 0 until CornersPerQuad) {
                val ux = if (corner == 1 || corner == 2) box.right else box.left
                val uy = if (corner >= 2) box.bottom else box.top
                val rest = head.originY + head.face * uy
                val y = rest - breath * (1f - smooth(.62f, 1f, rest / height)) * height
                bodies.place(i, corner, head.originX + head.facing * head.face * ux, y)
                bodies.warm[i * CornersPerQuad + corner] = white(1f)
                bodies.cold[i * CornersPerQuad + corner] = white(grade(cold, y))
            }
            val cell = ColdBreathPeople.body(speaker)
            source(bodies, i, speaker, cell, ColdBreathPeople.BodyBox, box)
        }
        bodies.draw(canvas, peopleWarmPen, bodies.warm)
        if (cold > 0f) bodies.draw(canvas, peopleColdPen, bodies.cold)
    }

    // The darkening at the film's foot, which the captions stand on.
    fun drawScrim(canvas: Canvas, cold: Float) {
        for (i in 0 until ScrimStops.size - 1) {
            for (corner in 0 until CornersPerQuad) {
                val y = ScrimStops[if (corner >= 2) i + 1 else i]
                val shade = .30f * smooth(.80f, .93f, y)
                val ink = smooth(.68f, .82f, y) * .80f * smooth(.1f, .85f, cold)
                val alpha = 1f - (1f - shade) * (1f - ink)
                val of = if (alpha > 0f) ink / alpha else 1f
                scrim.warm[i * CornersPerQuad + corner] =
                    Color(.018f * of, .040f * of, .072f * of, alpha).argb()
            }
        }
        scrim.draw(canvas, scrimPen, scrim.warm)
    }

    private fun source(
        quads: Quads,
        at: Int,
        speaker: Int,
        cell: IntOffset,
        shown: Rect,
        box: Rect,
    ) {
        val unit = ColdBreathPeople.unit(speaker)
        val left = cell.x + ColdBreathPeople.Gutter - shown.left * unit
        val top = cell.y + ColdBreathPeople.Gutter - shown.top * unit
        quads.source(
            at,
            left + box.left * unit,
            top + box.top * unit,
            left + box.right * unit,
            top + box.bottom * unit,
        )
    }

    private fun bind(shader: PixelShader) {
        if (bound === shader) return
        shader.set(AirUniforms.WarmPorch, pictures.porchWarm)
        shader.set(AirUniforms.ColdPorch, pictures.porchCold)
        shader.set(
            AirUniforms.Art,
            pictures.porchWarm.width / width,
            pictures.porchWarm.height / height,
        )
        shader.set(AirUniforms.Film, width, height)
        shader.set(AirUniforms.Lamp, film.lamp.x, film.lamp.y)
        bound = shader
    }

    private fun fillPorch() {
        val across = pictures.porchWarm.width.toFloat() / PorchColumns
        val down = pictures.porchWarm.height.toFloat() / PorchRows
        for (row in 0 until PorchRows) {
            val top = row / PorchRows.toFloat()
            val bottom = (row + 1) / PorchRows.toFloat()
            for (column in 0 until PorchColumns) {
                val quad = row * PorchColumns + column
                val left = column * width / PorchColumns
                val right = (column + 1) * width / PorchColumns
                porch.rect(quad, left, top * height, right, bottom * height)
                porch.source(
                    quad,
                    column * across,
                    row * down,
                    (column + 1) * across,
                    (row + 1) * down,
                )
            }
        }
    }

    private fun fillScrimPlace() {
        for (i in 0 until ScrimStops.size - 1) {
            scrim.rect(i, 0f, ScrimStops[i] * height, width, ScrimStops[i + 1] * height)
            scrim.source(i, 1f, 1f, 1f, 1f)
        }
    }

    // The warm porch, then the cold one as far as it has come down, then the lake again in strips,
    // each moved sideways by its own slow wave.
    private fun drawPorch(canvas: Canvas, cold: Float, time: Float) {
        for (row in 0 until PorchRows) {
            for (column in 0 until PorchColumns) {
                val quad = row * PorchColumns + column
                val top = row / PorchRows.toFloat() * height
                val bottom = (row + 1) / PorchRows.toFloat() * height
                colour(porch, quad, porchShades, row, column, cold, top, bottom)
            }
        }
        val across = pictures.porchWarm.width.toFloat() / PorchColumns
        val down = pictures.porchWarm.height.toFloat()
        val strip = (LakeFoot - LakeTop) / LakeStrips
        for (i in 0 until LakeStrips) {
            val top = lakeLine(i)
            val middle = top + strip / 2
            val water = smooth(.63f, .645f, middle) * (1f - smooth(.69f, .705f, middle))
            val aside = -.0035f * width * water * sin(middle * 420f + time * 1.3f)
            for (column in 0 until PorchColumns) {
                val quad = i * PorchColumns + column
                val left = aside + column * width / PorchColumns
                val right = aside + (column + 1) * width / PorchColumns
                lake.rect(quad, left, top * height, right, (top + strip) * height)
                lake.source(
                    quad,
                    column * across,
                    top * down,
                    (column + 1) * across,
                    (top + strip) * down,
                )
                val y = top * height
                colour(lake, quad, lakeShades, i, column, cold, y, y + strip * height)
            }
        }
        porch.draw(canvas, porchWarmPen, porch.warm)
        if (cold > 0f) porch.draw(canvas, porchColdPen, porch.cold)
        lake.draw(canvas, porchWarmPen, lake.warm)
        if (cold > 0f) lake.draw(canvas, porchColdPen, lake.cold)
    }

    // The warm and cold colours of one quad of the porch or the lake.
    private fun colour(
        quads: Quads,
        quad: Int,
        shades: IntArray,
        row: Int,
        column: Int,
        cold: Float,
        top: Float,
        bottom: Float,
    ) {
        for (corner in 0 until CornersPerQuad) {
            val at = quad * CornersPerQuad + corner
            val below = corner >= 2
            val vertexRow = if (below) row + 1 else row
            val vertexColumn = if (corner == 1 || corner == 2) column + 1 else column
            val colour =
                if (shaded) shades[vertexRow * (PorchColumns + 1) + vertexColumn] else White
            quads.warm[at] = colour
            quads.cold[at] = faded(colour, grade(cold, if (below) bottom else top))
        }
        quads.hideCovered(quad)
    }

    private fun shades(rows: Int, line: (Int) -> Float): IntArray =
        IntArray((rows + 1) * (PorchColumns + 1)) { at ->
            val column = at % (PorchColumns + 1)
            val row = at / (PorchColumns + 1)
            grey(lit(column * width / PorchColumns, line(row) * height))
        }

    private fun lakeLine(strip: Int): Float = LakeTop + strip * (LakeFoot - LakeTop) / LakeStrips

    // How much of the porch the vignette leaves at a point, as its own gradient would.
    private fun lit(x: Float, y: Float): Float {
        val across = (x / width - .5f) * 1.15f
        val down = y / height - .5f
        val at = hypot(across, down) / VignetteReach
        var stop = 1
        while (stop < VignetteStops.size - 1 && at > VignetteStops[stop]) stop++
        val from = VignetteStops[stop - 1]
        val part = ((at - from) / (VignetteStops[stop] - from)).coerceIn(0f, 1f)
        return 1f - lerp(VignetteShades[stop - 1], VignetteShades[stop], part)
    }

    private fun glow(parts: (Float) -> Pair<Float, Float>): Paint {
        val stops = listOf(0f, .05f, .1f, .15f, .2f, .3f, .45f, .65f, 1f)
        val reach = .8f
        val colors = stops.map { stop ->
            val (near, wide) = parts(stop * reach)
            val red = near + wide
            if (red <= 0f) {
                Color(1f, .62f, .28f, 0f)
            } else {
                Color(
                    1f,
                    (.62f * near + .55f * wide) / red,
                    (.28f * near + .25f * wide) / red,
                    red,
                )
            }
        }
        return Paint().apply {
            blendMode = BlendMode.Plus
            shader =
                RadialGradientShader(
                    center = film.lamp,
                    radius = reach * height,
                    colors = colors,
                    colorStops = stops,
                )
        }
    }

    private fun drawLamp(canvas: Canvas, cold: Float, flicker: Float) {
        // The glow hardly reaches past the middle of the vignette, so one share of it will do.
        val strength = if (shaded) flicker * lampShade else flicker
        lampGlow.alpha = strength
        canvas.drawCircle(film.lamp, .8f * height, lampGlow)
        val chill = grade(cold, film.lamp.y)
        if (chill <= 0f) return
        lampChill.alpha = strength * chill
        canvas.drawCircle(film.lamp, ChillReach * height, lampChill)
    }

    // The same flakes as the shader's four layers. SpriteBatch places whole numbers, so they are
    // placed in pixels.
    private fun drawSnow(canvas: Canvas, time: Float, snow: Float, density: Float) {
        for (layer in 0 until 4) {
            val size = (.028f + .014f * layer) * height
            val shiftX = sin(time * .35f + layer) * .8f + layer * 3.7f
            val shiftY = -time * (1.5f - .1f * layer)
            val dot = max(1, (2 * .085f * size * density).roundToInt())
            val strength = (.35f + .16f * layer) * snow
            var row = floor(shiftY).toInt()
            val lastRow = floor(.8f * height / size + shiftY).toInt()
            while (row <= lastRow) {
                var column = floor(shiftX).toInt()
                val lastColumn = floor(width / size + shiftX).toInt()
                while (column <= lastColumn) {
                    val x = column.toFloat()
                    val y = row.toFloat()
                    if (ColdBreathNoise.hash(x + layer * 5 + 11, y + layer * 5 + 11) >= .62f) {
                        val asideX = ColdBreathNoise.hash(x + layer * 9, y + layer * 9)
                        val asideY = ColdBreathNoise.hash(x + 31 + layer, y + 31 + layer)
                        val atX = (x + .5f + (asideX - .5f) * .7f - shiftX) * size
                        val atY = (y + .5f + (asideY - .5f) * .7f - shiftY) * size
                        flakes.add(
                            (atX * density - dot / 2f).roundToInt(),
                            (atY * density - dot / 2f).roundToInt(),
                            dot,
                            strength * (1f - smooth(.70f, .80f, atY / height)),
                        )
                    }
                    column++
                }
                row++
            }
        }
        canvas.save()
        canvas.scale(1f / density, 1f / density)
        flakes.draw(canvas)
        canvas.restore()
    }

    private fun drawVignette(canvas: Canvas) {
        val halfWidth = .575f * VignetteUnits
        val halfHeight = .5f * VignetteUnits
        canvas.save()
        canvas.translate(width / 2, height / 2)
        canvas.scale(width / (2 * halfWidth), height / (2 * halfHeight))
        canvas.drawRect(-halfWidth, -halfHeight, halfWidth, halfHeight, vignette)
        canvas.restore()
    }

    private fun grade(cold: Float, y: Float): Float = smooth(0f, 1f, cold * 1.4f - .4f * y / height)

    private fun cuts(from: Float, to: Float, face: Float, vararg also: Float): List<Float> {
        val step = PeopleRow / face
        val rows = generateSequence(from) { it + step }.takeWhile { it < to - step / 4 }.toList()
        return (rows + also.toList() + to).distinct().sorted()
    }
}

private val ScrimStops =
    floatArrayOf(.68f, .70f, .72f, .74f, .76f, .78f, .80f, .82f, .84f, .87f, .90f, .93f, 1f)

private const val White = -1

private fun white(alpha: Float): Int = faded(White, alpha)

private fun faded(colour: Int, alpha: Float): Int =
    ((alpha.coerceIn(0f, 1f) * 255f + .5f).toInt() shl 24) or (colour and 0xFFFFFF)

private fun grey(light: Float): Int = (light * 255f + .5f).toInt() * 0x010101 or (0xFF shl 24)

private fun Color.argb(): Int {
    fun byte(value: Float) = (value * 255f + .5f).toInt()
    return (byte(alpha) shl 24) or (byte(red) shl 16) or (byte(green) shl 8) or byte(blue)
}

private const val FlakePixels = 32

private fun flakeSprite(): ImageBitmap {
    val half = FlakePixels / 2f
    val pixels =
        IntArray(FlakePixels * FlakePixels) { at ->
            val x = at % FlakePixels + .5f - half
            val y = at / FlakePixels + .5f - half
            val alpha = 1f - smooth(.02f / .085f, 1f, hypot(x, y) / half)
            ((alpha * 255f + .5f).toInt() shl 24) or 0xD1E6FF
        }
    return imageBitmapOf(pixels, FlakePixels, FlakePixels)
}

// Quads of one picture, for a SpritePen. The corners go round from the top left.
private class Quads(private val count: Int) {
    private val corners = FloatArray(count * CornersPerQuad * 2)
    private val inSprite = FloatArray(corners.size)
    private val order =
        ShortArray(count * IndicesPerQuad) { i ->
            val corner = intArrayOf(0, 1, 2, 0, 2, 3)[i % IndicesPerQuad]
            (i / IndicesPerQuad * CornersPerQuad + corner).toShort()
        }
    val warm = IntArray(count * CornersPerQuad)
    val cold = IntArray(count * CornersPerQuad)
    private val shown = ShortArray(order.size)

    fun place(quad: Int, corner: Int, x: Float, y: Float) {
        val at = (quad * CornersPerQuad + corner) * 2
        corners[at] = x
        corners[at + 1] = y
    }

    fun rect(quad: Int, left: Float, top: Float, right: Float, bottom: Float) {
        put(corners, quad, left, top, right, bottom)
    }

    fun source(quad: Int, left: Float, top: Float, right: Float, bottom: Float) {
        put(inSprite, quad, left, top, right, bottom)
    }

    private fun put(
        into: FloatArray,
        quad: Int,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ) {
        val at = quad * CornersPerQuad * 2
        into[at] = left
        into[at + 1] = top
        into[at + 2] = right
        into[at + 3] = top
        into[at + 4] = right
        into[at + 5] = bottom
        into[at + 6] = left
        into[at + 7] = bottom
    }

    // The cold picture is opaque where it has come all the way down, so no warm one is needed
    // under it.
    fun hideCovered(quad: Int) {
        val first = quad * CornersPerQuad
        for (at in first until first + CornersPerQuad) if (cold[at] ushr 24 != 255) return
        warm.fill(0, first, first + CornersPerQuad)
    }

    // A quad that is clear at all four corners would only cost the GPU its fill.
    fun draw(canvas: Canvas, pen: SpritePen, colors: IntArray) {
        var at = 0
        var last = 0
        for (quad in 0 until count) {
            val first = quad * CornersPerQuad
            val alphas =
                colors[first] or colors[first + 1] or colors[first + 2] or colors[first + 3]
            if (alphas ushr 24 == 0) continue
            order.copyInto(shown, at, quad * IndicesPerQuad, (quad + 1) * IndicesPerQuad)
            at += IndicesPerQuad
            last = quad + 1
        }
        if (at == 0) return
        shown.fill(0, at)
        pen.draw(canvas, corners, inSprite, colors, shown, last, null)
    }
}

// Everything on the film, in its order: the painted scene, the breath, the words still in the air,
// and the settled captions over them.
internal class ColdBreathScene(
    val film: ColdBreathFilm,
    private val captionOf: (SpokenWord) -> TextLayoutResult,
) {
    var painting: ColdBreathPainting? by mutableStateOf(null)

    private var atlas: ColdBreathAtlas? = null
    private var letters: ColdBreathLetters? by mutableStateOf(null)

    val vapour = ColdBreathVapour(film)

    private val words = ColdBreathScript.words
    private val poses = Array(words.size) { WordPose() }
    private val shown = BooleanArray(words.size)
    private val paint = Paint()

    fun letter(atlas: ColdBreathAtlas) {
        this.atlas = atlas
        letters = ColdBreathLetters(atlas, film.hangSize)
    }

    val lettered: Boolean
        get() = letters != null

    fun puff(
        speaker: Speaker,
        strength: Float,
        idle: Boolean,
        cold: Float,
        figures: ColdBreathFigures,
    ) {
        val mouth = film.mouth(speaker, figures.nod[speaker.ordinal])
        vapour.puff(speaker, mouth.x, mouth.y, strength, cold, figures.time, idle)
    }

    // One frame of the breath, [dt] in film seconds.
    fun breathe(position: Float, dt: Float, time: Float, cold: Float, still: Boolean) {
        // Unseen with motion reduced, and it would show as it was left once motion is back.
        if (still) {
            vapour.drop()
            return
        }
        vapour.step(dt, time, cold)
        if (dt <= 0f) return
        val atlas = atlas ?: return
        place(position, still = false)
        for (i in words.indices) {
            if (shown[i]) vapour.add(words[i], poses[i], atlas.masks[i], dt, cold, time)
        }
        for (i in words.indices) {
            if (shown[i]) vapour.eat(poses[i], atlas.masks[i], dt, cold)
        }
    }

    // [still] is for reduced motion: nothing drifts, and words stand in their row. The canvas is in
    // film dp, [density] pixels to one.
    fun draw(
        canvas: Canvas,
        density: Float,
        air: PixelShader?,
        word: PixelShader?,
        cold: Float,
        position: Float,
        figures: ColdBreathFigures,
        still: Boolean,
    ) {
        canvas.save()
        canvas.clipRect(0f, 0f, film.width, film.height)
        val time = if (still) 0f else figures.time
        val painting = painting
        if (painting == null) {
            paint.color =
                lerpColor(ColdBreathFilmColors.warmSky, ColdBreathFilmColors.coldSky, cold)
            canvas.drawRect(0f, 0f, film.width, film.height, paint)
        } else {
            val snow = ColdBreathScript.snow(cold, position)
            painting.drawAir(canvas, air, cold, time, snow, density)
            painting.drawPeople(canvas, cold, figures, time)
            painting.drawScrim(canvas, cold)
        }
        if (!still) vapour.draw(canvas, cold)
        place(position, still)
        val letters = letters
        if (letters != null && cold > .02f) {
            for (i in words.indices) {
                if (shown[i]) letters.draw(canvas, word, words[i], poses[i], cold, figures.time)
            }
        }
        for (i in words.indices) {
            if (shown[i]) caption(canvas, words[i], poses[i], cold)
        }
        canvas.restore()
    }

    private fun place(position: Float, still: Boolean) {
        for (i in words.indices) shown[i] = film.poseOf(words[i], position, poses[i], still)
    }

    private fun caption(canvas: Canvas, word: SpokenWord, pose: WordPose, cold: Float) {
        val alpha = textShare(pose, cold) * pose.alpha
        if (alpha <= 0f) return
        val layout = captionOf(word)
        canvas.save()
        canvas.translate(pose.x, pose.y - layout.firstBaseline)
        layout.multiParagraph.paint(
            canvas,
            ColdBreathFilmColors.captionInk.copy(alpha = alpha.coerceAtMost(1f)),
        )
        canvas.restore()
    }

    private fun lerpColor(from: Color, to: Color, part: Float): Color =
        Color(
            lerp(from.red, to.red, part),
            lerp(from.green, to.green, part),
            lerp(from.blue, to.blue, part),
        )
}
