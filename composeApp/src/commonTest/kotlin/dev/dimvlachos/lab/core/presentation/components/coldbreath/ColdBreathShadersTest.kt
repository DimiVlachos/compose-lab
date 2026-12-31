package dev.dimvlachos.lab.core.presentation.components.coldbreath

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.shader.PixelShader
import dev.dimvlachos.lab.core.presentation.shader.compilePixelShader
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private val Words = listOf("morning.", "mother's", "You", "kettle", "cheddar.")

private const val Scale = 3

private class Alphas(val width: Int, val height: Int, private val pixels: IntArray) {
    operator fun get(x: Int, y: Int): Int = pixels[y * width + x] ushr 24

    fun strongest(): Int = pixels.maxOf { it ushr 24 }

    fun centre(x: Int): Float? {
        var sum = 0f
        var count = 0
        for (y in 0 until height) {
            if (get(x, y) <= 127) continue
            sum += y
            count++
        }
        return if (count == 0) null else sum / count / Scale
    }
}

private fun Lettering.drawn(
    word: SpokenWord,
    draw: (Canvas) -> Unit,
): Alphas {
    val cell = atlas.cells[word.id]
    val image = ImageBitmap(cell.width * Scale, cell.height * Scale)
    val canvas = Canvas(image)
    canvas.scale(Scale.toFloat(), Scale.toFloat())
    draw(canvas)
    val pixels = IntArray(image.width * image.height)
    image.readPixels(pixels)
    return Alphas(image.width, image.height, pixels)
}

private fun Lettering.plain(word: SpokenWord): Alphas {
    val cell = atlas.cells[word.id]
    return drawn(word) { canvas ->
        canvas.drawImageRect(
            atlas.crisp,
            IntOffset(cell.x * 2, cell.y * 2),
            IntSize(cell.width * 2, cell.height * 2),
            IntOffset.Zero,
            IntSize(cell.width, cell.height),
            Paint(),
        )
    }
}

private fun Lettering.letters(
    word: SpokenWord,
    shader: PixelShader?,
    thin: Float,
    extras: Float = 0f,
): Alphas {
    val corner = Offset(CellPadding, film.hangSize + CellPadding)
    val pose =
        WordPose().apply {
            x = corner.x
            y = corner.y
            scaleX = 1f
            scaleY = 1f
            forming = 1f
            alpha = 1f
            gone = thin
            age = 1f
            flight = if (extras > 0f) .5f else 0f
        }
    val letters = ColdBreathLetters(atlas, film.hangSize)
    return drawn(word) { letters.draw(it, shader, word, pose, cold = 1f, time = 2.3f, extras) }
}

class ColdBreathShadersTest {
    private fun bothPaths(check: Lettering.(SpokenWord, PixelShader?, String) -> Unit) =
        withLettering {
            val shader = assertNotNull(compilePixelShader(ColdBreathWordShader), "it compiles")
            for (text in Words) {
                check(word(text), shader, "$text, shader")
                check(word(text), null, "$text, mesh")
            }
        }

    @Test
    fun aFormedWordIsItsCrispCell() = bothPaths { word, shader, name ->
        val expected = plain(word)
        val actual = letters(word, shader, thin = 0f)

        assertTrue(expected.strongest() > 250, name)
        for (y in 0 until expected.height) {
            for (x in 0 until expected.width) {
                val off = abs(expected[x, y] - actual[x, y])
                assertTrue(off <= 2, "$name is $off off at $x,$y")
            }
        }
    }

    // The squiggle check: warming letters may soften and rise, but never bend.
    @Test
    fun aThinningWordStaysUpright() = bothPaths { word, shader, name ->
        val crisp = plain(word)
        val thinned = letters(word, shader, thin = .1f)

        var inked = 0
        val moved = ArrayList<Float>()
        for (x in 0 until crisp.width) {
            val before = crisp.centre(x) ?: continue
            inked++
            val after = thinned.centre(x) ?: continue
            moved += after + .1f * 7f - before
        }
        assertTrue(moved.size >= inked * .95f, "$name keeps ${moved.size} of $inked columns")
        val middle = moved.sorted()[moved.size / 2]
        val off = moved.map { abs(it - middle) }.sorted()
        val most = off[((off.size - 1) * .8f).roundToInt()]
        assertTrue(most <= .5f, "$name bends by $most dp")
    }

    @Test
    fun halfThinnedNothingIsLeftToReadAndThinnedOutNothingAtAll() =
        bothPaths { word, shader, name ->
            assertTrue(letters(word, shader, thin = .5f).strongest() <= 127, name)
            assertTrue(letters(word, shader, thin = 1f).strongest() == 0, name)
            assertTrue(letters(word, shader, thin = 1f, extras = 1f).strongest() == 0, name)
        }
}

private const val AirTime = 7.3f

private fun airFilm() = ColdBreathFilm(427f, 400f) { text, size -> text.length * size * .52f }

private fun PixelMap.bilinear(x: Float, y: Float): FloatArray {
    val left = floor(x - .5f).toInt()
    val top = floor(y - .5f).toInt()
    val alongX = x - .5f - left
    val alongY = y - .5f - top
    fun at(column: Int, row: Int): Color =
        this[column.coerceIn(0, width - 1), row.coerceIn(0, height - 1)]
    fun mixed(channel: (Color) -> Float): Float =
        lerp(
            lerp(channel(at(left, top)), channel(at(left + 1, top)), alongX),
            lerp(channel(at(left, top + 1)), channel(at(left + 1, top + 1)), alongX),
            alongY,
        )
    return floatArrayOf(mixed { it.red }, mixed { it.green }, mixed { it.blue })
}

// The prototype's porch pass without its scrim and its snow, worked out from the same art.
private fun expectedAir(
    film: ColdBreathFilm,
    warm: PixelMap,
    cold: PixelMap,
    chill: Float,
    x: Float,
    y: Float,
): FloatArray {
    val across = x / film.width
    val down = y / film.height
    val water = smooth(.63f, .645f, down) * (1f - smooth(.69f, .705f, down))
    val ripple = sin(down * 420f + AirTime * 1.3f + sin(across * 30f + AirTime * .6f) * 1.4f)
    val artX = (x + water * .0035f * film.width * ripple) * warm.width / film.width
    val artY = y * warm.height / film.height
    val t = smooth(0f, 1f, chill * 1.4f - .4f * down)
    val a = warm.bilinear(artX, artY)
    val b = cold.bilinear(artX, artY)
    val d = hypot(x - film.lamp.x, y - film.lamp.y) / film.height
    val flicker = .94f + .06f * ColdBreathNoise.value(AirTime * 1.7f, 3f)
    val near = (.16f + .10f * t) * exp(-d * d * 42f) * flicker
    val wide = .055f * exp(-d * 3.4f) * flicker
    val edge = hypot((across - .5f) * 1.15f, down - .5f)
    val vignette = 1f - .22f * edge.pow(2.2f) * 1.6f
    val glow = floatArrayOf(near + wide, .62f * near + .55f * wide, .28f * near + .25f * wide)
    return FloatArray(3) { ((lerp(a[it], b[it], t) + glow[it]) * vignette).coerceIn(0f, 1f) }
}

class ColdBreathAirTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private val film = airFilm()

    private fun PixelShader?.air(painting: ColdBreathPainting, cold: Float): PixelMap {
        val image = ImageBitmap(film.width.toInt(), film.height.toInt())
        painting.drawAir(Canvas(image), this, cold, AirTime, snow = 0f, density = 1f)
        return image.toPixelMap()
    }

    @Test
    fun theAirShaderGradesShimmersLightsAndDarkensThePorch() = runTest {
        val pictures = readColdBreathPictures(wide = false, EmptyCoroutineContext)
        val painting = ColdBreathPainting(film, pictures)
        val shader = assertNotNull(compilePixelShader(ColdBreathAirShader), "it compiles")
        val warm = pictures.porchWarm.toPixelMap()
        val cold = pictures.porchCold.toPixelMap()
        val probes =
            mapOf(
                "sky" to (90 to 90),
                "lamp" to (film.lamp.x.toInt() to film.lamp.y.toInt()),
                "glow" to (film.lamp.x.toInt() + 70 to film.lamp.y.toInt()),
                "lake" to (150 to 265),
                "railing" to (213 to 330),
                "top left" to (0 to 0),
                "top right" to (426 to 0),
                "foot left" to (0 to 399),
                "foot right" to (426 to 399),
            )

        for (chill in listOf(0f, .5f, 1f)) {
            val drawn = shader.air(painting, chill)
            for ((name, at) in probes) {
                val (x, y) = at
                val want = expectedAir(film, warm, cold, chill, x + .5f, y + .5f)
                val got = drawn[x, y]
                val off =
                    maxOf(
                        abs(got.red - want[0]),
                        abs(got.green - want[1]),
                        abs(got.blue - want[2]),
                    ) * 255f
                assertTrue(off <= 3f, "$name at $chill is $off off")
            }
        }
    }

    // Without the shader the vignette is in the porch's colours and not painted over it, so what
    // it comes to is checked against the same formula. The lake moves in strips there, and is out.
    @Test
    fun withoutTheShaderThePorchIsLitAndDarkenedTheSame() = runTest {
        val pictures = readColdBreathPictures(wide = false, EmptyCoroutineContext)
        val painting = ColdBreathPainting(film, pictures)
        val warm = pictures.porchWarm.toPixelMap()
        val cold = pictures.porchCold.toPixelMap()
        val probes =
            mapOf(
                "sky" to (90 to 90),
                "lamp" to (film.lamp.x.toInt() to film.lamp.y.toInt()),
                "glow" to (film.lamp.x.toInt() + 70 to film.lamp.y.toInt()),
                "railing" to (213 to 330),
                "top left" to (0 to 0),
                "top right" to (426 to 0),
                "foot left" to (0 to 399),
                "foot right" to (426 to 399),
            )

        for (chill in listOf(0f, .5f, 1f)) {
            val drawn = null.air(painting, chill)
            for ((name, at) in probes) {
                val (x, y) = at
                val want = expectedAir(film, warm, cold, chill, x + .5f, y + .5f)
                val got = drawn[x, y]
                val off =
                    maxOf(
                        abs(got.red - want[0]),
                        abs(got.green - want[1]),
                        abs(got.blue - want[2]),
                    ) * 255f
                assertTrue(off <= 4f, "$name at $chill is $off off")
            }
        }
    }

    @Test
    fun halfWayTheTopIsColderThanTheFootOnBothPaths() = runTest {
        val pictures = readColdBreathPictures(wide = false, EmptyCoroutineContext)
        val painting = ColdBreathPainting(film, pictures)
        val shader = assertNotNull(compilePixelShader(ColdBreathAirShader), "it compiles")
        for ((path, air) in listOf("shader" to shader, "simple" to null)) {
            val warm = air.air(painting, 0f)
            val half = air.air(painting, .5f)
            val cold = air.air(painting, 1f)

            // How far the pixels of one row have gone from the warm picture to the cold one.
            fun gone(y: Int): Float {
                var along = 0f
                var whole = 0f
                for (x in 0 until warm.width) {
                    val from = warm[x, y]
                    val to = cold[x, y]
                    val at = half[x, y]
                    along +=
                        (at.red - from.red) * (to.red - from.red) +
                            (at.green - from.green) * (to.green - from.green) +
                            (at.blue - from.blue) * (to.blue - from.blue)
                    whole +=
                        (to.red - from.red).pow(2) +
                            (to.green - from.green).pow(2) +
                            (to.blue - from.blue).pow(2)
                }
                return along / whole
            }

            assertTrue(gone(8) > .65f, "$path: the top is only ${gone(8)} cold")
            assertTrue(gone(390) < .35f, "$path: the foot is already ${gone(390)} cold")
        }
    }

    @Test
    fun theCoatsReachTheFootOfTheFilmAtBothShapes() = runTest {
        val scale = 3
        for (wide in listOf(false, true)) {
            val shape = if (wide) ColdBreathFilm(640f, 400f) { _, _ -> 0f } else film
            val painting =
                ColdBreathPainting(shape, readColdBreathPictures(wide, EmptyCoroutineContext))
            for (step in 0..8) {
                val time = step * .55f
                val image = ImageBitmap(shape.width.toInt() * scale, shape.height.toInt() * scale)
                val canvas = Canvas(image)
                canvas.scale(scale.toFloat(), scale.toFloat())
                painting.drawPeople(canvas, cold = 0f, ColdBreathFigures(), time)
                val pixels = image.toPixelMap()
                fun covered(y: Int) = (0 until pixels.width).count { pixels[it, y].alpha > .98f }

                val above = covered(pixels.height - 10 * scale)
                val foot = covered(pixels.height - 1)

                assertTrue(above > pixels.width / 2, "wide $wide: only $above of coat")
                assertTrue(
                    foot >= above * .95f,
                    "wide $wide at $time: $foot of $above reach the foot",
                )
            }
        }
    }

    @Test
    fun noHeadIsCutOffAtTheTopOfItsCell() = runTest {
        val pictures = readColdBreathPictures(wide = false, EmptyCoroutineContext)
        for (picture in listOf(pictures.peopleWarm, pictures.peopleCold)) {
            val pixels = picture.toPixelMap()
            for (speaker in 0..1) {
                val cell = ColdBreathPeople.head(speaker)
                val across =
                    (ColdBreathPeople.HeadBox.width * ColdBreathPeople.unit(speaker)).toInt()
                val left = cell.x + ColdBreathPeople.Gutter
                val top = cell.y + ColdBreathPeople.Gutter

                val most = (left until left + across).maxOf { pixels[it, top].alpha }

                assertTrue(most < .02f, "speaker $speaker is cut at the top: $most")
            }
        }
    }

    @Test
    fun thePeopleMeshHasNoSeamRoundTheJaw() = runTest {
        val pictures = readColdBreathPictures(wide = false, EmptyCoroutineContext)
        val painting = ColdBreathPainting(film, pictures)
        val nod = .05f
        val figures = ColdBreathFigures().apply { this.nod.fill(nod) }
        val scale = 4
        fun sheet(draw: (Canvas) -> Unit): PixelMap {
            val image = ImageBitmap(film.width.toInt() * scale, film.height.toInt() * scale)
            val canvas = Canvas(image)
            canvas.scale(scale.toFloat(), scale.toFloat())
            draw(canvas)
            return image.toPixelMap()
        }
        val mesh = sheet { painting.drawHeads(it, cold = 0f, figures) }

        for (speaker in 0..1) {
            val head = film.heads[speaker]
            val box = ColdBreathPeople.HeadBox
            val unit = ColdBreathPeople.unit(speaker)
            val whole = sheet { canvas ->
                canvas.translate(head.originX, head.originY)
                canvas.scale(head.facing * head.face, head.face)
                canvas.translate(0f, 1.15f)
                canvas.rotate(nod * 180f / PI.toFloat())
                canvas.translate(box.left, box.top - 1.15f)
                canvas.scale(1f / unit, 1f / unit)
                val size =
                    IntSize((box.width * unit).roundToInt(), (box.height * unit).roundToInt())
                val cell = ColdBreathPeople.head(speaker)
                canvas.drawImageRect(
                    pictures.peopleWarm,
                    IntOffset(cell.x + ColdBreathPeople.Gutter, cell.y + ColdBreathPeople.Gutter),
                    size,
                    IntOffset.Zero,
                    size,
                    Paint(),
                )
            }
            val jaw = ColdBreathPeople.jawBox(speaker)
            var painted = 0
            for (step in 0..300) {
                val part = step / 300f
                val across = lerp(jaw.left, jaw.right, part)
                val down = lerp(jaw.top, jaw.bottom, part)
                val edges =
                    listOf(
                        jaw.left to down,
                        jaw.right to down,
                        across to jaw.top,
                        across to jaw.bottom,
                    )
                for ((ux, uy) in edges) {
                    val s = sin(nod)
                    val c = cos(nod)
                    val x = head.originX + head.facing * head.face * (ux * c - (uy - 1.15f) * s)
                    val y = head.originY + head.face * (1.15f + ux * s + (uy - 1.15f) * c)
                    val px = (x * scale).toInt()
                    val py = (y * scale).toInt()
                    if (whole[px, py].alpha < .995f) continue
                    painted++
                    assertTrue(
                        mesh[px, py].alpha > .98f,
                        "speaker $speaker has a seam at $ux, $uy: ${mesh[px, py].alpha}",
                    )
                }
            }
            assertTrue(painted > 200, "speaker $speaker: only $painted points are painted")
        }
    }
}
