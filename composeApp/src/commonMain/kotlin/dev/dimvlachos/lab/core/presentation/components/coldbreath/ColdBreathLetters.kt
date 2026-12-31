package dev.dimvlachos.lab.core.presentation.components.coldbreath

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.canvas2d.CornersPerQuad
import dev.dimvlachos.lab.core.presentation.canvas2d.IndicesPerQuad
import dev.dimvlachos.lab.core.presentation.canvas2d.SpritePen
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.shader.PixelShader
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.instrument_sans_bold
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import org.jetbrains.compose.resources.Font

internal const val CellPadding = 24f

// Atlas cells are whole multiples of the mesh's spacing.
private const val MeshStep = 5
private const val CrispPerDp = 2
private const val SoftPerDp = .75f
private const val AtlasWidth = 1000

@Composable
internal fun coldBreathFont(): FontFamily =
    FontFamily(Font(Res.font.instrument_sans_bold, FontWeight.Bold))

internal fun TextMeasurer.captionLayout(
    text: String,
    font: FontFamily,
    size: Float,
): TextLayoutResult =
    measure(
        text = text,
        style = TextStyle(fontFamily = font, fontWeight = FontWeight.Bold, fontSize = size.sp),
        softWrap = false,
        density = Density(1f),
    )

internal fun captionMeasure(
    measurer: TextMeasurer,
    font: FontFamily,
): (String, Float) -> Float = { text, size ->
    measurer.captionLayout(text, font, size).multiParagraph.maxIntrinsicWidth
}

internal class WordCell(val x: Int, val y: Int, val width: Int, val height: Int)

// What the breath reads of a word, one value to each vapour cell of its atlas cell: where the word
// adds to the cloud, and where it eats it. [width] and [height] are the atlas cell's, in dp.
internal class WordMask(val width: Int, val height: Int) {
    private val across = ceil(width / VapourCell).toInt()
    private val down = ceil(height / VapourCell).toInt()
    private val adds = FloatArray(across * down)
    private val eats = FloatArray(across * down)

    // [near] and [wide] are the first two blurs at a point of the cell, from 0 to 1.
    fun fill(near: (Float, Float) -> Float, wide: (Float, Float) -> Float) {
        for (row in 0 until down) {
            for (column in 0 until across) {
                val x = (column + .5f) * VapourCell
                val y = (row + .5f) * VapourCell
                val inside =
                    smooth(0f, 6f, x) *
                        smooth(0f, 6f, width - x) *
                        smooth(0f, 6f, y) *
                        smooth(0f, 6f, height - y)
                if (inside <= 0f) continue
                adds[row * across + column] = wide(x, y) * inside
                eats[row * across + column] = (.9f * near(x, y) + .7f * wide(x, y)) * inside
            }
        }
    }

    fun add(x: Float, y: Float): Float = sample(adds, x, y)

    fun eat(x: Float, y: Float): Float = sample(eats, x, y)

    private fun sample(values: FloatArray, x: Float, y: Float): Float {
        val column = (x / VapourCell - .5f).coerceIn(0f, across - 1f)
        val row = (y / VapourCell - .5f).coerceIn(0f, down - 1f)
        val left = column.toInt()
        val top = row.toInt()
        val right = min(left + 1, across - 1)
        val bottom = min(top + 1, down - 1)
        return lerp(
            lerp(values[top * across + left], values[top * across + right], column - left),
            lerp(values[bottom * across + left], values[bottom * across + right], column - left),
            row - top,
        )
    }
}

// The box round the ink of one word in one picture, in that picture's pixels and a pixel wider each
// way, for the smoothing. A quad that reads nothing inside it draws nothing.
internal class InkBox(val left: Float, val top: Float, val right: Float, val bottom: Float)

// A word's boxes in the crisp picture and in the three blurs stacked in the layers.
internal class WordInk(val crisp: InkBox, val near: InkBox, val wide: InkBox, val widest: InkBox)

// The ink of [width] by [height] pixels of a picture, within [cell] read at [perDp] pixels to the
// dp, [below] pixels down.
private fun inkOf(
    pixels: IntArray,
    width: Int,
    cell: WordCell,
    perDp: Float,
    below: Int,
): InkBox {
    val from = max(0, floor(cell.x * perDp).toInt() - 1)
    val to = min(width, ceil((cell.x + cell.width) * perDp).toInt() + 1)
    val first = max(0, floor(cell.y * perDp).toInt() - 1) + below
    val last = min(pixels.size / width, ceil((cell.y + cell.height) * perDp).toInt() + 1 + below)
    var left = to
    var top = last
    var right = from
    var bottom = first
    for (y in first until last) {
        for (x in from until to) {
            if (pixels[y * width + x] ushr 24 == 0) continue
            left = min(left, x)
            top = min(top, y)
            right = max(right, x + 1)
            bottom = max(bottom, y + 1)
        }
    }
    return InkBox(left - 1f, top - 1f, right + 1f, bottom + 1f)
}

// blurs holds the three blurs as R, G and B of an opaque picture, because a shader gets its
// pictures premultiplied. layers stacks the same three as coverage, for the mesh.
internal class ColdBreathAtlas(
    val width: Int,
    val height: Int,
    val cells: List<WordCell>,
    val crisp: ImageBitmap,
    val blurs: ImageBitmap,
    val layers: ImageBitmap,
    val masks: List<WordMask>,
    val inks: List<WordInk>,
)

internal class ColdBreathAtlasPainter(
    private val film: ColdBreathFilm,
    private val measurer: TextMeasurer,
    private val font: FontFamily,
) {
    private val cells: List<WordCell>
    private val distinct = ColdBreathScript.words.distinctBy { it.text }
    private val width: Int
    private val height: Int
    val crisp: ImageBitmap
    private val soft: ImageBitmap
    private var next = 0

    init {
        fun cellSize(dp: Float) = ceil((dp + 2 * CellPadding) / MeshStep).toInt() * MeshStep

        val cellHeight = cellSize(film.hangSize * 1.3f)
        val widest = distinct.maxOf { cellSize(film.wordWidth(it)) }
        // Multiples of 4 keep the soft copy's pixels whole.
        width = (max(AtlasWidth, widest) + 3) / 4 * 4
        var x = 0
        var y = 0
        val byText = distinct.associate { word ->
            val cellWidth = cellSize(film.wordWidth(word))
            if (x + cellWidth > width) {
                x = 0
                y += cellHeight
            }
            val cell = WordCell(x, y, cellWidth, cellHeight)
            x += cellWidth
            word.text to cell
        }
        cells = ColdBreathScript.words.map { byText.getValue(it.text) }
        height = (y + cellHeight + 3) / 4 * 4
        crisp = ImageBitmap(width * CrispPerDp, height * CrispPerDp)
        soft = ImageBitmap((width * SoftPerDp).toInt(), (height * SoftPerDp).toInt())
    }

    // On the main thread, since it lays out and draws text.
    fun paintNext(): Boolean {
        if (next == distinct.size) return false
        val word = distinct[next++]
        val cell = cells[word.id]
        val layout = measurer.captionLayout(word.text, font, film.hangSize)
        val left = cell.x + CellPadding
        val top = cell.y + CellPadding + film.hangSize - layout.firstBaseline
        paint(crisp, CrispPerDp.toFloat(), layout, left, top)
        paint(soft, SoftPerDp, layout, left, top)
        return next < distinct.size
    }

    private fun paint(
        into: ImageBitmap,
        perDp: Float,
        layout: TextLayoutResult,
        left: Float,
        top: Float,
    ) {
        val canvas = Canvas(into)
        canvas.scale(perDp, perDp)
        canvas.translate(left, top)
        layout.multiParagraph.paint(canvas, Color.White)
    }

    // Long, so off the main thread.
    fun bake(): ColdBreathAtlas {
        val across = soft.width
        val down = soft.height
        val count = across * down
        val pixels = IntArray(count)
        soft.readPixels(pixels)
        val near = FloatArray(count) { (pixels[it] ushr 24).toFloat() }
        val wide = near.copyOf()
        boxBlur(near, across, down, 1)
        boxBlur(wide, across, down, 3)
        val widest = wide.copyOf()
        boxBlur(widest, across, down, 5)

        val map = IntArray(count)
        val layers = IntArray(count * 3)
        for (i in 0 until count) {
            val first = near[i].toInt().coerceAtMost(255)
            val second = (wide[i] * 1.5f).toInt().coerceAtMost(255)
            val third = (widest[i] * 2.2f).toInt().coerceAtMost(255)
            map[i] = (255 shl 24) or (first shl 16) or (second shl 8) or third
            layers[i] = white((near[i] * 1.1f).toInt().coerceAtMost(255))
            layers[count + i] = white(second)
            layers[2 * count + i] = white(third)
        }
        fun masked(cell: WordCell): WordMask {
            fun at(blur: FloatArray, gain: Float): (Float, Float) -> Float = { x, y ->
                val column = ((cell.x + x) * SoftPerDp).toInt().coerceIn(0, across - 1)
                val row = ((cell.y + y) * SoftPerDp).toInt().coerceIn(0, down - 1)
                min(blur[row * across + column] * gain, 255f) / 255f
            }
            return WordMask(cell.width, cell.height).apply { fill(at(near, 1f), at(wide, 1.5f)) }
        }
        val byCell = cells.distinct().associateWith(::masked)
        val painted = whitened(crisp)
        fun inked(cell: WordCell): WordInk {
            fun soft(below: Int) = inkOf(layers, across, cell, SoftPerDp, below)
            return WordInk(
                crisp = inkOf(painted, crisp.width, cell, CrispPerDp.toFloat(), 0),
                near = soft(0),
                wide = soft(down),
                widest = soft(2 * down),
            )
        }
        val inkByCell = cells.distinct().associateWith(::inked)
        // Android's shaders copy a bitmap that can still change, on the main thread at their first
        // set, and keep both. These can't, and the painted one goes with the painter.
        val handed = imageBitmapOf(painted, crisp.width, crisp.height)
        val stacked = imageBitmapOf(layers, across, down * 3)
        // Or they would go to the GPU in the first frame that shows a word.
        handed.prepareToDraw()
        stacked.prepareToDraw()
        return ColdBreathAtlas(
            width = width,
            height = height,
            cells = cells,
            crisp = handed,
            blurs = imageBitmapOf(map, across, down),
            layers = stacked,
            masks = cells.map(byCell::getValue),
            inks = cells.map(inkByCell::getValue),
        )
    }

    private fun whitened(painted: ImageBitmap): IntArray {
        val pixels = IntArray(painted.width * painted.height)
        painted.readPixels(pixels)
        for (i in pixels.indices) pixels[i] = white(pixels[i] ushr 24)
        return pixels
    }

    private fun white(alpha: Int): Int = (alpha shl 24) or 0xFFFFFF
}

// Three passes of a box, across then down, come close to a Gaussian.
private fun boxBlur(values: FloatArray, width: Int, height: Int, radius: Int) {
    val across = FloatArray(values.size)
    val share = 1f / (2 * radius + 1)
    repeat(3) {
        for (y in 0 until height) {
            var sum = 0f
            val row = y * width
            for (x in -radius until width) {
                if (x + radius < width) sum += values[row + x + radius]
                if (x - radius - 1 >= 0) sum -= values[row + x - radius - 1]
                if (x >= 0) across[row + x] = sum * share
            }
        }
        for (x in 0 until width) {
            var sum = 0f
            for (y in -radius until height) {
                if (y + radius < height) sum += across[(y + radius) * width + x]
                if (y - radius - 1 >= 0) sum -= across[(y - radius - 1) * width + x]
                if (y >= 0) values[y * width + x] = sum * share
            }
        }
    }
}

// The word shader's noise, so that both paths gather alike.
internal object ColdBreathNoise {
    fun value(x: Float, y: Float): Float {
        val cellX = floor(x)
        val cellY = floor(y)
        var u = x - cellX
        var v = y - cellY
        u = u * u * (3f - 2f * u)
        v = v * v * (3f - 2f * v)
        val top = lerp(hash(cellX, cellY), hash(cellX + 1f, cellY), u)
        val bottom = lerp(hash(cellX, cellY + 1f), hash(cellX + 1f, cellY + 1f), u)
        return lerp(top, bottom, v)
    }

    fun hash(x: Float, y: Float): Float {
        var a = x * 123.34f
        var b = y * 456.21f
        a -= floor(a)
        b -= floor(b)
        val shift = a * (a + 45.32f) + b * (b + 45.32f)
        val product = (a + shift) * (b + shift)
        return product - floor(product)
    }
}

// [ColdBreathNoise.value] along one line of points. Neighbours mostly share a square of the noise,
// whose corners are then hashed once: hashing them at every point is too slow on a phone.
internal class NoiseRow(points: Int) {
    private val squares = FloatArray(points)
    private val weights = FloatArray(points)

    fun place(point: Int, x: Float) {
        val square = floor(x)
        val u = x - square
        squares[point] = square
        weights[point] = u * u * (3f - 2f * u)
    }

    fun read(y: Float, points: Int, into: FloatArray) {
        val square = floor(y)
        var v = y - square
        v = v * v * (3f - 2f * v)
        var at = Float.NaN
        var left = 0f
        var right = 0f
        for (point in 0 until points) {
            val next = squares[point]
            if (next != at) {
                left = if (next == at + 1f) right else edge(next, square, v)
                right = edge(next + 1f, square, v)
                at = next
            }
            into[point] = lerp(left, right, weights[point])
        }
    }

    private fun edge(x: Float, y: Float, v: Float): Float =
        lerp(ColdBreathNoise.hash(x, y), ColdBreathNoise.hash(x, y + 1f), v)
}

// The word shader's fractal noise, three octaves of the same, a line at a time.
internal class FractalRow(points: Int) {
    private val first = NoiseRow(points)
    private val second = NoiseRow(points)
    private val third = NoiseRow(points)
    private val secondValues = FloatArray(points)
    private val thirdValues = FloatArray(points)

    fun place(point: Int, x: Float) {
        first.place(point, x)
        second.place(point, x * 2.1f + 7.3f)
        third.place(point, x * 4.3f + 3.1f)
    }

    fun read(y: Float, points: Int, into: FloatArray) {
        first.read(y, points, into)
        second.read(y * 2.1f + 7.3f, points, secondValues)
        third.read(y * 4.3f + 3.1f, points, thirdValues)
        for (point in 0 until points) {
            into[point] = .55f * into[point] + .3f * secondValues[point] + .15f * thirdValues[point]
        }
    }
}

internal fun thinning(pose: WordPose, cold: Float): Float =
    max(pose.gone, 1f - smooth(.12f, .86f, cold))

internal fun textShare(pose: WordPose, cold: Float): Float =
    pose.settled * smooth(.94f, 1f, cold) * (1f - smooth(0f, .15f, pose.gone))

private fun letterShare(pose: WordPose, cold: Float): Float =
    pose.alpha * (1f - smooth(.8f, 1f, textShare(pose, cold))) * smooth(0f, .08f, pose.age)

internal class ColdBreathLetters(
    private val atlas: ColdBreathAtlas,
    private val hangSize: Float,
) {
    private val paint = Paint()
    private var bound: PixelShader? = null
    private val crispPen by lazy { SpritePen(atlas.crisp) }
    private val layerPen by lazy { SpritePen(atlas.layers) }
    private val meshes = HashMap<Int, LetterMesh>()

    // The canvas is in film dp.
    fun draw(
        canvas: Canvas,
        shader: PixelShader?,
        word: SpokenWord,
        pose: WordPose,
        cold: Float,
        time: Float,
        extras: Float = 1f,
    ) {
        val visibility = letterShare(pose, cold)
        if (visibility <= 0f) return
        val cell = atlas.cells[word.id]
        val mesh = if (shader == null) fill(word, pose, cold, time, extras) else null
        canvas.save()
        canvas.translate(
            pose.x - CellPadding * pose.scaleX,
            pose.y - (hangSize + CellPadding) * pose.scaleY,
        )
        canvas.scale(pose.scaleX, pose.scaleY)
        if (shader == null) {
            mesh?.draw(canvas, crispPen, layerPen, atlas.inks[word.id])
        } else {
            bind(shader)
            shader.set(
                WordUniforms.Cell,
                cell.x.toFloat(),
                cell.y.toFloat(),
                cell.width.toFloat(),
                cell.height.toFloat(),
            )
            shader.set(WordUniforms.Formed, pose.forming)
            shader.set(WordUniforms.Thin, thinning(pose, cold))
            shader.set(WordUniforms.Time, time)
            shader.set(WordUniforms.Seed, seed(word))
            shader.set(WordUniforms.Side, side(word))
            shader.set(WordUniforms.Visibility, visibility)
            shader.set(WordUniforms.Mist, 1f - pose.flight)
            shader.set(WordUniforms.Extras, extras)
            paint.shader = shader.shader()
            canvas.drawRect(0f, 0f, cell.width.toFloat(), cell.height.toFloat(), paint)
        }
        canvas.restore()
    }

    // Apart from draw so that the mesh's cost can be timed on its own.
    fun fill(
        word: SpokenWord,
        pose: WordPose,
        cold: Float,
        time: Float,
        extras: Float = 1f,
    ): LetterMesh? {
        val visibility = letterShare(pose, cold)
        if (visibility <= 0f) return null
        val cell = atlas.cells[word.id]
        val mesh =
            meshes.getOrPut(cell.width / MeshStep) {
                LetterMesh(cell.width / MeshStep, cell.height / MeshStep, atlas.layers.height / 3)
            }
        mesh.fill(
            cell,
            pose.forming,
            thinning(pose, cold),
            time,
            seed(word),
            side(word),
            visibility,
            1f - pose.flight,
            extras,
        )
        return mesh
    }

    private fun seed(word: SpokenWord): Float = word.id * .731f

    private fun side(word: SpokenWord): Float = word.speaker.ordinal.toFloat()

    private fun bind(shader: PixelShader) {
        if (bound === shader) return
        shader.set(WordUniforms.Crisp, atlas.crisp)
        shader.set(WordUniforms.Blurs, atlas.blurs)
        shader.set(WordUniforms.CrispScale, CrispPerDp.toFloat(), CrispPerDp.toFloat())
        shader.set(WordUniforms.BlurScale, SoftPerDp, SoftPerDp)
        bound = shader
    }
}

private const val Faint = 1f / 255f

// From here the thinning has taken every letter, whatever the noise says.
private const val LettersGone = .6f

private enum class Layer {
    Halo,
    Mist,
    Bank,
    Wide,
    Near,
    Crisp,
}

private const val HaloColour = 0x000000
private const val MistColour = 0xB8D4F0

private fun gatheredAt(formed: Float, across: Float): Float =
    (formed * 1.35f - .35f * across).coerceIn(0f, 1f)

// Fades what reaches the rim of a cell, [at] along a side [span] long.
private fun rim(at: Float, span: Float): Float = smooth(0f, 6f, at) * smooth(0f, 6f, span - at)

private fun byteOf(value: Float): Int = (value * 255f + .5f).toInt()

// SpritePen wants arrays for quads * 4 vertices, though these are shared and fewer.
internal class LetterMesh(
    private val columns: Int,
    private val rows: Int,
    private val layerHeight: Int,
) {
    private val quads = columns * rows
    private val corners = FloatArray(quads * CornersPerQuad * 2)
    private val order = ShortArray(quads * IndicesPerQuad)
    private val shown = ShortArray(order.size)
    private val letters = FloatArray(corners.size)
    private val near = FloatArray(corners.size)
    private val crisp = FloatArray(corners.size)
    private val trail = FloatArray(corners.size)
    private val torn = FloatArray(corners.size)
    private val colors = Array(Layer.entries.size) { IntArray(quads * CornersPerQuad) }
    private val strongest = FloatArray(Layer.entries.size)

    private val points = columns + 1
    private val gatheredDown = FloatArray(points)
    private val softenDown = FloatArray(points)
    private val rimDown = FloatArray(points)
    private val driftNoise = NoiseRow(points)
    private val bentNoise = NoiseRow(points)
    private val fineNoise = FractalRow(points)
    private val broadNoise = NoiseRow(points)
    private val drift = FloatArray(points)
    private val bent = FloatArray(points)
    private val fine = FloatArray(points)
    private val broad = FloatArray(points)

    init {
        for (row in 0..rows) {
            for (column in 0..columns) {
                val at = (row * (columns + 1) + column) * 2
                corners[at] = (column * MeshStep).toFloat()
                corners[at + 1] = (row * MeshStep).toFloat()
            }
        }
        var at = 0
        for (row in 0 until rows) {
            for (column in 0 until columns) {
                val corner = row * (columns + 1) + column
                val below = corner + columns + 1
                order[at++] = corner.toShort()
                order[at++] = (corner + 1).toShort()
                order[at++] = (below + 1).toShort()
                order[at++] = corner.toShort()
                order[at++] = (below + 1).toShort()
                order[at++] = below.toShort()
            }
        }
    }

    fun fill(
        cell: WordCell,
        formed: Float,
        thin: Float,
        time: Float,
        seed: Float,
        side: Float,
        visibility: Float,
        mist: Float,
        extras: Float,
    ) {
        strongest.fill(0f)
        val width = cell.width.toFloat()
        val height = cell.height.toFloat()
        val fresh = (1f - thin) * (1f - thin)
        val banked = smooth(.04f, .34f, thin) * (1f - smooth(.40f, .96f, thin)) * .62f * extras
        val misty = mist * extras
        val haloed = fresh * fresh * visibility * (1f - mist * .4f) * extras
        val thinSoft = smooth(0f, .5f, thin)

        // Only the layers, and the noise, that can show somewhere in this word are worked out: a
        // word's state rules most of them out.
        val loosest = 1f - gatheredAt(formed, 1f)
        val softest = max(smooth(0f, .5f, loosest), thinSoft)
        val firmest = max(smooth(0f, .5f, 1f - gatheredAt(formed, 0f)), thinSoft)
        val gathering = loosest > 0f
        val lettered = thin < LettersGone
        val halos = haloed > 0f
        val mists = misty > 0f && thin < 1f
        val banks = banked > 0f
        val wides = lettered && softest > .5f
        val nears = lettered && softest > 0f && firmest < 1f
        val crisps = lettered && firmest < .5f
        val bending = gathering || mists || banks
        val grained = lettered || mists || banks
        val ragged = lettered && thin > 0f

        placeColumns(width, formed, thinSoft, seed, side)
        for (row in 0..rows) {
            val y = (row * MeshStep).toFloat()
            if (bending) {
                val driftY = y * .052f + seed * 1.9f - time * .55f
                driftNoise.read(driftY, points, drift)
                bentNoise.read(driftY + 1.3f, points, bent)
            }
            if (grained) fineNoise.read(y * .085f + time * .8f, points, fine)
            if (ragged) broadNoise.read(y * .03f + time * .25f, points, broad)
            val rimAcross = rim(y + thin * 7f, height)
            for (column in 0..columns) {
                val x = (column * MeshStep).toFloat()
                val vertex = row * points + column
                val wx = if (bending) (drift[column] - .5f) * 2f else 0f
                val wy = if (bending) (bent[column] - .5f) * 2f else 0f
                val f = fine[column]

                val gathered = gatheredDown[column]
                val loose = 1f - gathered

                val sx = x + wx * loose * loose * 20f
                val sy = y + wy * loose * loose * 20f + thin * 7f
                val k =
                    if (gathering) rim(sx, width) * rim(sy, height) else rimDown[column] * rimAcross

                if (halos || wides) {
                    look(letters, vertex, cell, sx, sy, SoftPerDp, layerHeight)
                }
                if (halos) shade(Layer.Halo, vertex, .72f * k * gathered * haloed, HaloColour)
                if (mists) {
                    look(
                        trail,
                        vertex,
                        cell,
                        x + wx * 13f,
                        y + wy * 9f + 7f,
                        SoftPerDp,
                        layerHeight,
                    )
                    val clouded =
                        smooth(.22f, .75f, f) * k * misty * (1f - thin) * visibility * .5f * .8f
                    shade(Layer.Mist, vertex, clouded, MistColour)
                }
                if (!lettered && !banks) continue

                val dimmed = lerp(1f, .80f + .3f * f, misty * gathered) * k * visibility
                if (banks) {
                    look(
                        torn,
                        vertex,
                        cell,
                        x + wx * thin * 9f,
                        y + wy * thin * 7f + thin * 16f,
                        SoftPerDp,
                        layerHeight * 2,
                    )
                    light(Layer.Bank, vertex, (.45f + .75f * f) * banked * dimmed, gathered)
                }
                if (!lettered) continue

                val cut =
                    if (ragged) {
                        val from = broad[column] * .3f
                        smooth(from, from + .3f, thin)
                    } else {
                        0f
                    }
                val shown = lerp(1f, .35f + 1.35f * f, max(loose, thin)) * (1f - cut)
                val ink = shown * dimmed
                val soften = softenDown[column]
                if (wides) light(Layer.Wide, vertex, max(0f, soften * 2f - 1f) * ink, gathered)
                if (nears) {
                    look(near, vertex, cell, sx, sy, SoftPerDp, 0)
                    light(Layer.Near, vertex, (1f - abs(soften * 2f - 1f)) * ink, gathered)
                }
                if (crisps) {
                    look(crisp, vertex, cell, sx, sy, CrispPerDp.toFloat(), 0)
                    light(Layer.Crisp, vertex, max(0f, 1f - soften * 2f) * ink, gathered)
                }
            }
        }
    }

    // What is the same all the way down a column of vertices.
    private fun placeColumns(
        width: Float,
        formed: Float,
        thinSoft: Float,
        seed: Float,
        side: Float,
    ) {
        for (column in 0..columns) {
            val x = (column * MeshStep).toFloat()
            var across = ((x - CellPadding) / (width - 2f * CellPadding)).coerceIn(0f, 1f)
            if (side > 0f) across = 1f - across
            val gathered = gatheredAt(formed, across)
            gatheredDown[column] = gathered
            softenDown[column] = max(smooth(0f, .5f, 1f - gathered), thinSoft)
            rimDown[column] = rim(x, width)
            val driftX = x * .052f + seed * 3.7f
            driftNoise.place(column, driftX)
            bentNoise.place(column, driftX + 5.2f)
            fineNoise.place(column, x * .085f + seed)
            broadNoise.place(column, x * .03f + seed * 2.3f)
        }
    }

    private fun look(
        into: FloatArray,
        vertex: Int,
        cell: WordCell,
        x: Float,
        y: Float,
        perDp: Float,
        below: Int,
    ) {
        into[vertex * 2] = (cell.x + x.coerceIn(1f, cell.width - 1f)) * perDp
        into[vertex * 2 + 1] = (cell.y + y.coerceIn(1f, cell.height - 1f)) * perDp + below
    }

    private fun shade(layer: Layer, vertex: Int, strength: Float, colour: Int) {
        val alpha = strongestWith(layer, strength)
        val byte = byteOf(alpha)
        // Colours are mixed premultiplied, so a clear corner has none.
        colors[layer.ordinal][vertex] = if (byte == 0) 0 else (byte shl 24) or colour
    }

    // As [shade], with a colour that whitens the stronger and the better gathered the letters are.
    private fun light(layer: Layer, vertex: Int, strength: Float, gathered: Float) {
        val alpha = strongestWith(layer, strength)
        val byte = byteOf(alpha)
        if (byte == 0) {
            colors[layer.ordinal][vertex] = 0
            return
        }
        val lit = (alpha * 1.2f + gathered * .3f).coerceIn(0f, 1f)
        colors[layer.ordinal][vertex] =
            (byte shl 24) or
                (byteOf(lerp(.80f, .985f, lit)) shl 16) or
                (byteOf(lerp(.89f, .992f, lit)) shl 8) or
                byteOf(lerp(.98f, 1f, lit))
    }

    private fun strongestWith(layer: Layer, strength: Float): Float {
        val alpha = min(strength, 1f)
        if (alpha > strongest[layer.ordinal]) strongest[layer.ordinal] = alpha
        return alpha
    }

    fun draw(canvas: Canvas, crispPen: SpritePen, layerPen: SpritePen, ink: WordInk) {
        for (layer in Layer.entries) {
            if (strongest[layer.ordinal] < Faint) continue
            val pen = if (layer == Layer.Crisp) crispPen else layerPen
            val inSprite: FloatArray
            val box: InkBox
            when (layer) {
                Layer.Halo,
                Layer.Wide -> {
                    inSprite = letters
                    box = ink.wide
                }
                Layer.Mist -> {
                    inSprite = trail
                    box = ink.wide
                }
                Layer.Bank -> {
                    inSprite = torn
                    box = ink.widest
                }
                Layer.Near -> {
                    inSprite = near
                    box = ink.near
                }
                Layer.Crisp -> {
                    inSprite = crisp
                    box = ink.crisp
                }
            }
            val coloured = colors[layer.ordinal]
            if (keepShowing(coloured, inSprite, box)) {
                pen.draw(canvas, corners, inSprite, coloured, shown, quads, null)
            }
        }
    }

    // Puts into [shown] the triangles of the quads that have a colour and read some ink, and leaves
    // the rest empty: most of a word's cell is clear, and each layer would fill all of it.
    private fun keepShowing(colored: IntArray, inSprite: FloatArray, box: InkBox): Boolean {
        var at = 0
        for (row in 0 until rows) {
            for (column in 0 until columns) {
                val corner = row * points + column
                val below = corner + points
                val any =
                    colored[corner] or colored[corner + 1] or colored[below] or colored[below + 1]
                if (any == 0 || !reads(inSprite, corner, below, box)) continue
                val from = (row * columns + column) * IndicesPerQuad
                order.copyInto(shown, at, from, from + IndicesPerQuad)
                at += IndicesPerQuad
            }
        }
        shown.fill(0, at)
        return at > 0
    }

    private fun reads(inSprite: FloatArray, corner: Int, below: Int, box: InkBox): Boolean {
        var left = Float.MAX_VALUE
        var top = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        var bottom = -Float.MAX_VALUE
        for (vertex in 0 until CornersPerQuad) {
            val at = (if (vertex < 2) corner + vertex else below + vertex - 2) * 2
            left = min(left, inSprite[at])
            right = max(right, inSprite[at])
            top = min(top, inSprite[at + 1])
            bottom = max(bottom, inSprite[at + 1])
        }
        return right > box.left && left < box.right && bottom > box.top && top < box.bottom
    }
}
