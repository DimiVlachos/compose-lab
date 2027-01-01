package dev.dimvlachos.lab.core.presentation.components.teasteep

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.TeaSteepColors
import dev.dimvlachos.lab.core.presentation.ui.TeaSteepInk
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private val Themes = listOf(false, true)

private class Stage(val width: Float, val height: Float, val density: Float) {
    val across = (width * density).roundToInt()
    val down = (height * density).roundToInt()

    fun draw(page: Color, block: DrawScope.() -> Unit): IntArray {
        val image = ImageBitmap(across, down)
        CanvasDrawScope().draw(
            Density(density),
            LayoutDirection.Ltr,
            Canvas(image),
            Size(across.toFloat(), down.toFloat()),
        ) {
            drawRect(page)
            block()
        }
        return IntArray(across * down).also { image.readPixels(it) }
    }
}

private fun channel(argb: Int, channel: Int): Int = argb ushr (16 - 8 * channel) and 255

private fun apart(a: Int, b: Int): Int = (0..2).maxOf { abs(channel(a, it) - channel(b, it)) }

private fun hardLight(page: Float, c: Float, channel: Int): Float {
    val m =
        when (channel) {
            0 -> 1f - .5f * exp(-.105f * c * (1f + .22f * c))
            1 -> .5f * exp(-.125f * c)
            else -> .5f * exp(-.66f * c)
        }
    return if (m <= .5f) 2f * m * page else 1f - 2f * (1f - m) * (1f - page)
}

// A liquid that has been pulled on, so that it has a column of strands to paint.
private fun pulled(width: Float, height: Float): Pair<TeaSteepLiquid, TeaInput> {
    val state = TeaSteepState().apply { size(width, height) }
    val place = checkNotNull(state.place)
    val liquid = TeaSteepLiquid(width, height, place.anchor)
    val input = TeaInput()
    val grip = place.rest + 44f
    state.down(place.anchor, grip, 1L)
    for (i in 1..40) {
        state.move(place.anchor, grip + (place.range + 10f) * .8f * i / 40, 1L)
        state.step(1f / 60f)
        if (state.take(input)) liquid.step(input)
    }
    return liquid to input
}

private fun painted(liquid: TeaSteepLiquid, dark: Boolean): TeaSteepPicture =
    TeaSteepPicture(liquid).apply {
        paint(TeaInput().also { it.dark = dark })
        commit()
    }

private fun even(stage: Stage, strength: Float, dark: Boolean): TeaSteepPicture {
    val (liquid, _) = pulled(stage.width, stage.height)
    liquid.tint.fill(strength)
    liquid.strands.fill(0f)
    return painted(liquid, dark)
}

private fun TeaSteepPainter.over(
    stage: Stage,
    page: Color,
    picture: TeaSteepPicture,
): IntArray = stage.draw(page) { drawTea(picture) }

private fun luminance(argb: Int): Float {
    val linear =
        (0..2).map {
            val v = channel(argb, it) / 255f
            if (v <= .03928f) v / 12.92f else ((v + .055f) / 1.055f).pow(2.4f)
        }
    return .2126f * linear[0] + .7152f * linear[1] + .0722f * linear[2]
}

private fun contrast(a: Int, b: Int): Float {
    val one = luminance(a)
    val other = luminance(b)
    return (max(one, other) + .05f) / (min(one, other) + .05f)
}

class TeaSteepPainterTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private val stage = Stage(411f, 811f, 1f)
    private val pages =
        listOf(
            Color.White,
            Color.Black,
            Color.Gray,
            TeaSteepColors.Dark.page,
            TeaSteepColors.Dark.ink,
        )

    @Test
    fun darksTwoPassesAreHardLight() {
        val painter = TeaSteepPainter(amber = 0f)
        val small = Stage(4f, 4f, 1f)
        for (step in listOf(0, 1, 17, 30, TeaSteps)) {
            val strength = step.toFloat() / TeaSteps
            for (page in pages) {
                val drawn = small.draw(page) { with(painter) { drawFlatTea(strength, true) } }[5]
                for (c in 0..2) {
                    val want = hardLight(channel(page.toArgb(), c) / 255f, strength, c) * 255f
                    assertTrue(
                        abs(channel(drawn, c) - want) <= 2f,
                        "$step on ${page.toArgb()} $c: ${channel(drawn, c)} for $want",
                    )
                }
            }
        }
    }

    @Test
    fun anEvenLiquidGivesOneColourEverywhereItsColumnsEdgesIncluded() {
        val painter = TeaSteepPainter()
        val stages =
            listOf(
                stage,
                Stage(411f, 811f, 2.625f),
                Stage(360f, 690f, 3f),
                Stage(640f, 270f, 1.5f),
                Stage(393f, 701f, 2.75f),
            )
        for (stage in stages) {
            for (dark in Themes) {
                val page = if (dark) TeaSteepColors.Dark.page else TeaSteepColors.Light.page
                val picture = even(stage, .6f, dark)
                assertNotNull(picture.column, "the column's edges are not under test")

                val drawn = with(painter) { over(stage, page, picture) }

                val off = drawn.indices.firstOrNull { drawn[it] != drawn[0] }
                assertNull(
                    off?.let { it % stage.across to it / stage.across },
                    "${stage.width} at ${stage.density}, dark $dark",
                )
            }
        }
    }

    @Test
    fun withStrandsThePageIsBothPicturesLaidOnOneCanvasAndBlendedOnce() {
        val painter = TeaSteepPainter()
        val er1 = channel(teaTint(1f, true), 0)
        for (stage in listOf(stage, Stage(411f, 811f, 2.625f))) {
            for (dark in Themes) {
                val (liquid, input) = pulled(stage.width, stage.height)
                input.dark = dark
                val picture = TeaSteepPicture(liquid)
                picture.paint(input)
                picture.commit()
                val column = assertNotNull(picture.column)
                val d = stage.density
                val left = (picture.columnLeft * d).roundToInt()
                val top = ceil(picture.columnTop * d).toInt()
                val bottom = floor(picture.columnBottom * d).toInt()
                val one =
                    stage.draw(Color.Black) {
                        val full = IntSize(stage.across, stage.down)
                        drawImage(picture.page, dstSize = full)
                        clipRect(
                            left.toFloat(),
                            top.toFloat(),
                            stage.across.toFloat(),
                            bottom.toFloat(),
                        ) {
                            drawImage(
                                column,
                                dstOffset = IntOffset(left, 0),
                                dstSize = IntSize(stage.across - left, stage.down),
                            )
                        }
                    }
                val page = if (dark) TeaSteepColors.Dark.ink else TeaSteepColors.Light.page

                val drawn = with(painter) { over(stage, page, picture) }

                var worst = 0f
                for (i in drawn.indices) {
                    for (c in 0..2) {
                        var want = channel(page.toArgb(), c) * channel(one[i], c) / 255f
                        if (dark) {
                            val red = channel(one[i], 0)
                            want +=
                                when (c) {
                                    0 -> 255f - red
                                    1 -> max(0f, TeaSteepInk.AmberInDark * (er1 - red))
                                    else -> 0f
                                }
                        }
                        worst = max(worst, abs(channel(drawn[i], c) - min(255f, want)))
                    }
                }
                assertTrue(worst <= 2f, "dark $dark at $d: $worst of 255")
            }
        }
    }

    @Test
    fun theLastMovingPictureAndTheFlatColourAreAlike() {
        val painter = TeaSteepPainter()
        for (dark in Themes) {
            val page = if (dark) TeaSteepColors.Dark.page else TeaSteepColors.Light.page
            for (step in listOf(0, 1, 21, TeaSteps)) {
                val strength = step.toFloat() / TeaSteps
                val moving = with(painter) { over(stage, page, even(stage, strength, dark)) }
                val flat = stage.draw(page) { with(painter) { drawFlatTea(strength, dark) } }

                val worst = moving.indices.maxOf { apart(moving[it], flat[it]) }
                assertTrue(worst <= 2, "dark $dark step $step: $worst of 255")
            }
        }
    }

    @Test
    fun textKeepsItsContrastAt2200K() {
        val painter = TeaSteepPainter()
        val small = Stage(3f, 1f, 1f)
        for (dark in Themes) {
            val colors = if (dark) TeaSteepColors.Dark else TeaSteepColors.Light
            val drawn =
                small.draw(colors.page) {
                    drawRect(colors.ink, Offset(1f, 0f), Size(1f, 1f))
                    drawRect(colors.muted, Offset(2f, 0f), Size(1f, 1f))
                    with(painter) { drawFlatTea(1f, dark) }
                }

            assertTrue(contrast(drawn[0], drawn[1]) >= 4.5f, "text, dark $dark")
            assertTrue(contrast(drawn[0], drawn[2]) >= 4.5f, "small text, dark $dark")
        }
    }

    @Test
    fun everyPackedPictureIsReadAtItsSize() = runTest {
        val pictures = assertNotNull(readTeaSteepPictures())
        fun size(image: ImageBitmap) = image.width to image.height

        assertEquals(1944 to 1023, size(pictures.lake))
        for (bag in listOf(pictures.lightBag, pictures.darkBag)) {
            assertEquals(248 to 320, size(bag.dry))
            assertEquals(248 to 320, size(bag.wet))
        }
        assertEquals(102 to 120, size(pictures.bagShadow))
        assertEquals(280 to 224, size(pictures.lemon))
        assertEquals(94 to 76, size(pictures.lemonShadow))
        assertEquals(48 to 72, size(pictures.teaDrop))
        assertEquals(48 to 72, size(pictures.lemonDrop))
    }

    private fun rested(state: TeaSteepState) {
        var left = 2000
        while (!state.settled && left-- > 0) {
            state.step(1f / 60f)
            state.take(TeaInput())
        }
        assertTrue(state.settled)
    }

    private fun drawn(
        state: TeaSteepState,
        block: TeaSteepPainter.(DrawScope) -> Unit,
    ): (Float, Float) -> Boolean {
        val painter = TeaSteepPainter()
        val pixels = stage.draw(Color.Magenta) { painter.block(this) }
        return { x, y -> pixels[y.toInt() * stage.across + x.toInt()] != Color.Magenta.toArgb() }
    }

    @Test
    fun theBagAndItsStringHangWhereTheStateHasThem() = runTest {
        val pictures = assertNotNull(readTeaSteepPictures())
        val state = TeaSteepState().apply { size(stage.width, stage.height) }
        val place = checkNotNull(state.place)

        val painted = drawn(state) { scope -> with(scope) { drawBag(state, pictures, false) } }

        assertTrue(painted(place.anchor, place.rest + 40f), "the bag")
        assertTrue((-4..6).any { painted(place.anchor + it, 60f) }, "the string")
        assertTrue(!painted(place.anchor - 60f, place.rest + 40f), "paint beside the bag")
        assertTrue(!painted(place.anchor, place.rest + 120f), "paint under the bag")
    }

    @Test
    fun aWarmBagIsWet() = runTest {
        val pictures = assertNotNull(readTeaSteepPictures())
        val painter = TeaSteepPainter()
        fun middle(state: TeaSteepState): Int {
            val place = checkNotNull(state.place)
            val pixels =
                stage.draw(Color.White) { with(painter) { drawBag(state, pictures, false) } }
            return pixels[(place.rest + 30f).toInt() * stage.across + place.anchor.toInt()]
        }
        val dry = TeaSteepState().apply { size(stage.width, stage.height) }
        val wet = TeaSteepState().apply { size(stage.width, stage.height) }
        wet.changeWarmth(TeaSteps)
        rested(wet)

        assertTrue(channel(middle(dry), 2) - channel(middle(wet), 2) > 80)
    }

    @Test
    fun theLemonComesOutFromUnderItsRimOnlyWhenThereIsWarmth() = runTest {
        val pictures = assertNotNull(readTeaSteepPictures())
        val state = TeaSteepState().apply { size(stage.width, stage.height) }
        val place = checkNotNull(state.place)
        val lemon: TeaSteepPainter.(DrawScope) -> Unit = { scope ->
            with(scope) { drawLemon(state, pictures, false) }
        }
        assertTrue(!drawn(state, lemon)(place.lemonX, TeaRim + 20f))

        state.changeWarmth(20)
        repeat(20) { state.step(1f / 60f) }
        val coming = drawn(state, lemon)
        assertTrue(coming(place.lemonX, TeaRim + 1f), "on its way out")
        assertTrue(!coming(place.lemonX, TeaRim - 2f), "over the rim")
        rested(state)

        val out = drawn(state, lemon)
        assertTrue(out(place.lemonX, TeaRim + 25f))
        assertTrue(!out(place.lemonX, TeaRim - 2f))
    }

    @Test
    fun aSqueezedLemonIsNarrower() = runTest {
        val pictures = assertNotNull(readTeaSteepPictures())
        val painter = TeaSteepPainter()
        val state = TeaSteepState().apply { size(stage.width, stage.height) }
        val place = checkNotNull(state.place)
        state.changeWarmth(TeaSteps)
        rested(state)
        fun width(): Int {
            val pixels =
                stage.draw(Color.Magenta) { with(painter) { drawLemon(state, pictures, false) } }
            val from = (TeaRim + 30f).toInt() * stage.across + (place.lemonX - 45f).toInt()
            // The shadow under it keeps its width: only the rind and flesh bring green.
            return (0 until 90).count { channel(pixels[from + it], 1) > 100 }
        }
        val whole = width()

        assertTrue(state.down(place.lemonX, TeaRim + 20f, 1L))
        repeat(14) { state.step(1f / 60f) }

        assertTrue(state.pinch > .5f)
        assertTrue(width() < whole - 4, "${width()} of $whole")
    }

    @Test
    fun aDropIsDrawnOnceItFalls() = runTest {
        val pictures = assertNotNull(readTeaSteepPictures())
        val painter = TeaSteepPainter()
        val state = TeaSteepState().apply { size(stage.width, stage.height) }
        state.changeWarmth(TeaSteps)
        rested(state)
        fun painted() =
            stage
                .draw(Color.Magenta) { with(painter) { drawDrops(state, pictures) } }
                .count {
                    it != Color.Magenta.toArgb()
                }
        state.squeezeLemon()
        assertEquals(0, painted(), "before the first drop leaves the lemon")

        repeat(15) { state.step(1f / 60f) }

        assertTrue(state.drops.any { it.time >= 0f })
        assertTrue(painted() > 40)
    }
}
