package dev.dimvlachos.lab.core.presentation.components.bedsheet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.BedsheetColors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private val Themes = listOf("light" to BedsheetColors.Light, "dark" to BedsheetColors.Dark)

private val Form = TestForm(411f, 760f)

private val TextRows =
    listOf(20 to 44, Form.guestY.toInt() + 12 to Form.guestY.toInt() + 42) +
        (0 until 3).map {
            val top = (Form.rowY + it * Form.rowHeight).toInt()
            top + 12 to top + 52
        } +
        (Form.noteY.toInt() - 10 to Form.noteY.toInt() + 8)

class BedsheetPainterTest {
    @BeforeTest fun graphics() = registerComposeGraphics()

    @Test
    fun theWeaveTilesWithoutASeam() {
        val weave = weave()

        for (map in listOf(weave.leanX, weave.leanY, weave.bright)) {
            fun columns(a: Int, b: Int) =
                (0 until WeaveSize).sumOf {
                    abs(map[it * WeaveSize + a] - map[it * WeaveSize + b]).toDouble()
                }
            fun rows(a: Int, b: Int) =
                (0 until WeaveSize).sumOf {
                    abs(map[a * WeaveSize + it] - map[b * WeaveSize + it]).toDouble()
                }
            val inside = 0 until WeaveSize - 1
            assertTrue(columns(WeaveSize - 1, 0) <= inside.maxOf { columns(it, it + 1) })
            assertTrue(rows(WeaveSize - 1, 0) <= inside.maxOf { rows(it, it + 1) })
        }
    }

    // On the stage of the references: how much is cut off goes by where the window falls on the
    // lying cloth, and so by the stage's height. The prototype loses .017 of the same picture.
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun littleOfTheLightIsCutOff() = runComposeUiTest {
        val form = TestForm(411f, 891f)
        var tools: Pair<TestFonts, TextMeasurer>? = null
        var linens by mutableStateOf<List<BedsheetLinen>>(emptyList())
        setContent {
            tools = testFonts() to rememberTextMeasurer()
            LaunchedEffect(Unit) { linens = Themes.map { (_, colors) -> form.linen(colors) } }
        }
        waitUntil(timeoutMillis = 30_000) { linens.isNotEmpty() }
        val (fonts, measurer) = checkNotNull(tools)
        for ((i, theme) in Themes.withIndex()) {
            val (name, colors) = theme
            for (frame in listOf(0, peak(form))) {
                val skin = shaped(frame, density = 2f, form)
                val print =
                    picture(skin.widthPx(2f), (form.visible * 2).roundToInt(), 2f) {
                        drawTestForm(measurer, fonts, colors, form)
                    }
                val drawn =
                    picture(2 * form.width.toInt(), 2 * form.height.toInt(), 2f) {
                            with(BedsheetPainter(skin, colors)) {
                                drawSheet(linens[i], 1f, form.band(1), 0f, print)
                            }
                        }
                        .toPixelMap()
                var sheet = 0
                var full = 0
                for (y in 0 until drawn.height) {
                    for (x in 0 until drawn.width) {
                        val pixel = drawn[x, y]
                        if (pixel.alpha < 1f) continue
                        sheet++
                        if (maxOf(pixel.red, pixel.green, pixel.blue) >= 1f) full++
                    }
                }
                assertTrue(sheet > 200_000, "$name, frame $frame: $sheet of the sheet")
                val share = full.toFloat() / sheet
                assertTrue(share < .025f, "$name, frame $frame: $share cut off")
            }
        }
    }

    @Test
    fun theWeaveKeepsTheLinensColour() = runTest {
        for ((theme, colors) in Themes) {
            val linen = Form.linen(colors)
            val skin = shaped(0)
            fun mean(made: BedsheetLinen?): FloatArray {
                val drawn =
                    picture(Form.width.toInt(), Form.height.toInt(), 1f) {
                            with(BedsheetPainter(skin, colors)) {
                                drawSheet(made, 1f, Float.NaN, 0f, null)
                            }
                        }
                        .toPixelMap()
                val sum = FloatArray(3)
                var count = 0
                for (y in Form.place.open.toInt() + 90 until Form.height.toInt() - 10) {
                    for (x in 30 until 381) {
                        sum[0] += drawn[x, y].red
                        sum[1] += drawn[x, y].green
                        sum[2] += drawn[x, y].blue
                        count++
                    }
                }
                return FloatArray(3) { sum[it] / count * 255f }
            }
            val plain = mean(null)
            val woven = mean(linen)
            for (k in 0 until 3) {
                assertTrue(
                    abs(plain[k] - woven[k]) < 20f,
                    "$theme: ${plain.toList()} against ${woven.toList()}",
                )
            }
        }
    }

    @Test
    fun thereIsNoGapBetweenTheTriangles() = runTest {
        val linen = Form.linen(BedsheetColors.Light)
        for (frame in listOf(0, peak())) {
            val skin = shaped(frame)
            val drawn = cloth(skin, BedsheetColors.Light, linen).toPixelMap()
            var looked = 0
            for (y in 4 until drawn.height - 4 step 9) {
                for (x in 4 until drawn.width - 4 step 9) {
                    // Well inside the sheet: cloth on every side of the pixel.
                    val inside =
                        listOf(-3f to 0f, 3f to 0f, 0f to -3f, 0f to 3f).all { (dx, dy) ->
                            skin.lookup(x + dx, y + dy) != null
                        }
                    if (!inside) continue
                    looked++
                    assertEquals(1f, drawn[x, y].alpha, "frame $frame at $x, $y")
                }
            }
            assertTrue(looked > 300, "$looked places looked at")
        }
    }

    @Test
    fun theEdgeIsSoft() = runTest {
        val colors = BedsheetColors.Light.copy(shadowStrength = 0f)
        val drawn = cloth(shaped(0), colors, Form.linen(colors)).toPixelMap()
        val y = Form.place.open.toInt() + 200

        assertEquals(0f, drawn[5, y].alpha)
        assertTrue(drawn[7, y].alpha in 0.2f..0.8f, "${drawn[7, y].alpha}")
        assertEquals(1f, drawn[9, y].alpha)
    }

    @Test
    fun theShadowFadesWithNoEdgeAndNoSeam() {
        val peak = peak()
        for ((theme, colors) in Themes) {
            for (frame in listOf(0, peak / 2, peak, peak + 20, peak + 40)) {
                val skin = shaped(frame)
                val drawn =
                    picture(Form.width.toInt(), Form.height.toInt(), 1f) {
                            with(BedsheetPainter(skin, colors)) { drawShadow() }
                        }
                        .toPixelMap()
                var most = 0f
                var where = ""
                for (y in 1 until drawn.height) {
                    for (x in 1 until drawn.width) {
                        val here = drawn[x, y].alpha
                        val jump =
                            max(
                                abs(here - drawn[x - 1, y].alpha),
                                abs(here - drawn[x, y - 1].alpha),
                            )
                        if (jump > most) {
                            most = jump
                            where = "$x, $y"
                        }
                    }
                }
                assertTrue(most <= .1f, "$theme, frame $frame: $most at $where")
            }
        }
    }

    @Test
    fun theLyingSheetHasAShadowBesideIt() {
        val drawn =
            picture(Form.width.toInt(), Form.height.toInt(), 1f) {
                    with(BedsheetPainter(shaped(0), BedsheetColors.Light)) { drawShadow() }
                }
                .toPixelMap()
        val y = Form.place.open.toInt() + 200

        assertTrue(drawn[6, y].alpha in .04f..0.25f, "${drawn[6, y].alpha}")
        assertEquals(0f, drawn[Form.width.toInt() / 2, Form.place.open.toInt() - 60].alpha)
    }

    @Test
    fun theFormHasTheRoomsLightOnItAsInTheReferences() {
        fun assertNear(measured: Long, colour: Color) {
            val reference = Color(measured)
            val apart =
                maxOf(
                    abs(colour.red - reference.red),
                    abs(colour.green - reference.green),
                    abs(colour.blue - reference.blue),
                )
            assertTrue(apart * 255f <= 4f, "$colour, measured $reference")
        }

        assertNear(0xFF263C61, BedsheetColors.Light.button)
        assertNear(0xFF1D2B44, BedsheetColors.Light.ink)
        assertNear(0xFFE5E3E2, BedsheetColors.Light.buttonInk)
        assertNear(0xFFDCC5B3, BedsheetColors.Dark.button)
        assertNear(0xFFF4E1D3, BedsheetColors.Dark.ink)
        assertNear(0xFF192030, BedsheetColors.Dark.buttonInk)
    }

    @Test
    fun textStandsOutFromTheLyingCloth() = runTest {
        for ((theme, colors) in Themes) {
            val drawn = cloth(shaped(0), colors, Form.linen(colors)).toPixelMap()
            val top = Form.place.open.toInt()
            val under =
                TextRows.flatMap { (from, to) ->
                        (top + from until top + to).flatMap { y ->
                            (30 until 381).map { x -> drawn[x, y].luminance() }
                        }
                    }
                    .sorted()
            val worst = under[(under.size * if (theme == "light") .05f else .95f).toInt()]
            for (ink in listOf(colors.ink, colors.soft)) {
                val contrast = contrast(ink.luminance(), worst)
                assertTrue(contrast >= 4.5f, "$theme $ink: $contrast")
            }
            assertTrue(contrast(colors.buttonInk.luminance(), colors.button.luminance()) >= 4.5f)
        }
    }

    @Test
    fun textStandsOutAtThePeakInTheDark() = runTest {
        val colors = BedsheetColors.Dark
        val skin = shaped(peak())
        val drawn = cloth(skin, colors, Form.linen(colors)).toPixelMap()
        val factors = IntArray(skin.vertices)
        skin.ink(
            BedsheetLamps(colors.ambient, colors.sun, colors.shine),
            colors.printShade,
            factors,
        )
        fun Color.taking(factor: Int) =
            Color(
                red = red * (factor shr 16 and 0xff) / 255f,
                green = green * (factor shr 8 and 0xff) / 255f,
                blue = blue * (factor and 0xff) / 255f,
            )
        val contrasts = mutableListOf<Float>()
        for (i in 0 until skin.corners) {
            val v = skin.v(i)
            if (skin.u(i) !in 22f..Form.sheetWidth - 22f) continue
            if (TextRows.none { (from, to) -> v >= from && v <= to }) continue
            val x = skin.positions[2 * i].roundToInt()
            val y = skin.positions[2 * i + 1].roundToInt()
            if (x !in 0 until drawn.width || y !in 0 until drawn.height) continue
            val under = drawn[x, y].luminance()
            // Only where this place is the one seen: a fold may lie over it.
            val seen = skin.lookup(x.toFloat(), y.toFloat()) ?: continue
            if (abs(seen.u - skin.u(i)) > 3f || abs(seen.v - skin.v(i)) > 3f) continue
            contrasts += contrast(colors.soft.taking(factors[i]).luminance(), under)
            contrasts +=
                contrast(
                    colors.buttonInk.taking(factors[i]).luminance(),
                    colors.button.taking(factors[i]).luminance(),
                )
        }
        contrasts.sort()

        assertTrue(contrasts.size > 1000)
        assertTrue(contrasts[contrasts.size / 100] >= 4.5f, "${contrasts[contrasts.size / 100]}")
    }

    @Test fun theFormLooksTheSameFromItsPrintInTheLight() = printsTheSame(BedsheetColors.Light)

    @Test fun theFormLooksTheSameFromItsPrintInTheDark() = printsTheSame(BedsheetColors.Dark)

    @OptIn(ExperimentalTestApi::class)
    private fun printsTheSame(colors: BedsheetColors) = runComposeUiTest {
        val sheet = sheetAt(Form.place)
        sheet.step(SheetEnd.Open)
        val skin = BedsheetSkin(sheet.cloth)
        val painter = BedsheetPainter(skin, colors)
        var linen by mutableStateOf<BedsheetLinen?>(null)
        var asked by mutableStateOf(false)
        var moving by mutableStateOf(false)
        var print: BedsheetPrint? = null
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                val layer = rememberGraphicsLayer()
                val held = remember { BedsheetPrint(layer) }.also { print = it }
                val fonts = testFonts()
                val measurer = rememberTextMeasurer()
                LaunchedEffect(Unit) { linen = Form.linen(colors) }
                LaunchedEffect(asked) { if (asked) held.take() }
                Box(
                    Modifier.requiredSize(Form.width.dp, Form.height.dp)
                        .background(colors.page)
                        .testTag("stage"),
                ) {
                    Canvas(Modifier.requiredSize(Form.width.dp, Form.height.dp)) {
                        skin.shape(density)
                        with(painter) {
                            drawSheet(
                                linen,
                                1f,
                                Form.band(1),
                                0f,
                                held.image.takeIf { moving },
                            )
                        }
                    }
                    Box(Modifier.align(androidx.compose.ui.Alignment.TopStart)) {
                        Canvas(
                            Modifier.offset {
                                    IntOffset(
                                        skin.leftPx(density),
                                        (sheet.hemY * density).roundToInt(),
                                    )
                                }
                                .requiredSize(Form.sheetWidth.dp, Form.visible.dp)
                                .drawWithContent {
                                    with(held) { drawAndTake(show = !moving) }
                                },
                        ) {
                            drawTestForm(measurer, fonts, colors, Form)
                        }
                    }
                }
            }
        }
        waitUntil(timeoutMillis = 30_000) { linen != null }
        val still = onNodeWithTag("stage").captureToImage()

        asked = true
        waitUntil(timeoutMillis = 30_000) { print?.image != null }
        moving = true
        val printed = onNodeWithTag("stage").captureToImage()

        val most = mostApart(still, printed)
        assertTrue(most <= 3f, "$most of 255 apart")
    }

    private fun mostApart(a: ImageBitmap, b: ImageBitmap): Float {
        val one = a.toPixelMap()
        val two = b.toPixelMap()
        var most = 0f
        for (top in 0..one.height - 8 step 8) {
            for (left in 0..one.width - 8 step 8) {
                var sum = 0f
                for (y in top until top + 8) {
                    for (x in left until left + 8) {
                        sum +=
                            abs(one[x, y].red - two[x, y].red) +
                                abs(one[x, y].green - two[x, y].green) +
                                abs(one[x, y].blue - two[x, y].blue)
                    }
                }
                most = max(most, sum / (64 * 3) * 255f)
            }
        }
        return most
    }

    private fun contrast(a: Float, b: Float) = (max(a, b) + .05f) / (min(a, b) + .05f)

    private fun peak(form: TestForm = Form): Int {
        val sheet = sheetAt(form.place)
        sheet.tapHem()
        var best = 0
        var most = 0f
        repeat(150) {
            sheet.advance(1f / 60)
            if (sheet.cloth.billow() > most) {
                most = sheet.cloth.billow()
                best = it + 1
            }
        }
        return best
    }

    private fun shaped(frame: Int, density: Float = 1f, form: TestForm = Form): BedsheetSkin {
        val sheet = sheetAt(form.place)
        if (frame == 0) {
            sheet.step(SheetEnd.Open)
        } else {
            sheet.tapHem()
            repeat(frame) { sheet.advance(1f / 60) }
        }
        return BedsheetSkin(sheet.cloth).also { it.shape(density) }
    }

    private fun cloth(skin: BedsheetSkin, colors: BedsheetColors, linen: BedsheetLinen) =
        picture(Form.width.toInt(), Form.height.toInt(), 1f) {
            with(BedsheetPainter(skin, colors)) {
                drawSheet(linen, 1f, Form.band(1), 0f, null)
            }
        }
}
