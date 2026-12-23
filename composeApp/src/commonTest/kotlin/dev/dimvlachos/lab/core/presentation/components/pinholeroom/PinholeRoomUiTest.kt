package dev.dimvlachos.lab.core.presentation.components.pinholeroom

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.PinholeRoomColors
import kotlin.coroutines.CoroutineContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable

private const val Width = 360
private const val Height = 640

private val Words =
    PinholeRoomText(
        brand = "Treeline",
        place = "Maple St",
        title = "What tree is that?",
        body = "Let some light in.",
        off = "The camera is off.",
        blocked = "The camera is off.",
        stopped = "The camera stopped.",
        findsTitle = "Recent finds",
        finds =
            listOf(
                PinholeFind("Red oak", "Tue"),
                PinholeFind("Ginkgo", "Sun"),
                PinholeFind("River birch", "Oct 4"),
            ),
        notNow = "Not now",
        allow = "Allow camera",
        openSettings = "Open settings",
        hole = "Camera",
        holdToCover = "Hold to cover",
        tapToTurnOff = "Tap to turn off",
        treeName = "Sugar maple",
        treeDetail = "Acer saccharum",
        treeMatch = "96%",
        liveTitle = "Your camera is on",
        liveDetail = "Treeline would name the tree here",
        spokenLettingIn = "Letting the light in",
        spokenOn = "Camera on",
        spokenStreet = "Camera off. Drawn street",
        spokenCovered = "Camera covered",
        spokenOff = "Camera off",
        spokenRefused = "Camera is off",
        spokenBlocked = "Camera is off",
        spokenStopped = "The camera stopped",
    )

@OptIn(ExperimentalTestApi::class)
class PinholeRoomUiTest {
    private val state = PinholeRoomState()
    private val street = PinholeStreet()
    private var textSize by mutableStateOf<Float?>(null)
    private var shown by mutableStateOf(true)

    private fun ComposeUiTest.show(
        reducedMotion: Boolean = false,
        live: Painter? = null,
        fontScale: Float = 1f,
        height: Int = Height,
    ) {
        setContent {
            val density = Density(1f, textSize ?: fontScale)
            CompositionLocalProvider(LocalDensity provides density) {
                Box(Modifier.size(Width.dp, height.dp).testTag("stage")) {
                    if (!shown) return@Box
                    PinholeRoom(
                        state = state,
                        street = street,
                        text = Words,
                        colors = PinholeRoomColors.Light,
                        sounds = SilentSoundPlayer,
                        live = live,
                        action = PinholeAction.Allow,
                        onOpenRequest = {},
                        onNotNow = {},
                        onOpenSettings = {},
                        reducedMotion = reducedMotion,
                    )
                }
            }
        }
    }

    // The street is painted off the main thread, so it is painted here first and waited for.
    private suspend fun ComposeUiTest.showPainted(
        live: Painter? = null,
        fontScale: Float = 1f,
        height: Int = Height,
    ) {
        registerComposeGraphics()
        street.paint(Width.toFloat(), height.toFloat(), 1f)
        mainClock.autoAdvance = false
        show(live = live, fontScale = fontScale, height = height)
        waitUntil(timeoutMillis = 10_000) {
            mainClock.advanceTimeByFrame()
            street.sprites != null
        }
    }

    private fun ComposeUiTest.openTo(tau: Float) {
        runOnIdle {
            if (state.dir <= 0) state.open()
            while (state.tau < tau) state.step(1f / 120)
        }
        mainClock.advanceTimeByFrame()
    }

    private fun ComposeUiTest.stage(): ImageBitmap = onNodeWithTag("stage").captureToImage()

    private fun painted(
        width: Int,
        height: Int,
        scale: Float,
    ): ImageBitmap {
        val canvas = Canvas2D.create(width, height)
        street.draw(canvas, width / 2f, height / 2f, scale, 0f, state.streetTime)
        return canvas.bitmap
    }

    private fun luminance(
        image: ImageBitmap,
        left: Int,
        top: Int,
        width: Int,
        height: Int,
    ): FloatArray {
        val pixels = image.toPixelMap()
        return FloatArray(width * height) {
            val c = pixels[left + it % width, top + it / width]
            .299f * c.red + .587f * c.green + .114f * c.blue
        }
    }

    private fun correlation(a: FloatArray, b: FloatArray): Float {
        val meanA = a.average().toFloat()
        val meanB = b.average().toFloat()
        var ab = 0f
        var aa = 0f
        var bb = 0f
        for (i in a.indices) {
            val x = a[i] - meanA
            val y = b[i] - meanB
            ab += x * y
            aa += x * x
            bb += y * y
        }
        return ab / sqrt(aa * bb)
    }

    private class Crop(val left: Int, val top: Int, val width: Int, val height: Int)

    private fun middleOfTheWall(): Crop {
        val wall = state.layout!!.room(state.tau).wall
        return Crop(
            (wall.left + wall.width * .15f).roundToInt(),
            (wall.top + wall.height * .15f).roundToInt(),
            (wall.width * .7f).roundToInt(),
            (wall.height * .7f).roundToInt(),
        )
    }

    @Test
    fun theWallsPictureHangsUpsideDown() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            showPainted()
            openTo(2.4f)
            val screen = stage()
            val at = state.layout!!.room(state.tau)
            val width = at.wall.width.roundToInt()
            val height = at.wall.height.roundToInt()
            val crop = middleOfTheWall()
            val seen = luminance(screen, crop.left, crop.top, crop.width, crop.height)
            val upright =
                luminance(
                    painted(width, height, at.scale),
                    (width * .15f).roundToInt(),
                    (height * .15f).roundToInt(),
                    crop.width,
                    crop.height,
                )
            val turned = FloatArray(upright.size) { upright[upright.size - 1 - it] }
            val asTurned = correlation(seen, turned)
            val asUpright = correlation(seen, upright)
            assertTrue(asTurned > .85f, "turned: $asTurned")
            assertTrue(asUpright < .5f, "upright: $asUpright")
        }

    @Test
    fun theViewfinderStandsUpright() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            showPainted()
            openTo(PinholeTimeline.End)
            val screen = stage()
            val top = 120
            val height = Height - 240 - top
            val seen = luminance(screen, 0, top, Width, height)
            val upright = luminance(painted(Width, Height, 1f), 0, top, Width, height)
            val same = correlation(seen, upright)
            assertTrue(same > .9f, "$same")
        }

    @Test
    fun thePictureDimsAndSharpensAsTheHoleNarrows() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            showPainted()
            val seen =
                listOf(1f, 1.35f, 1.6f, 2.3f).map { tau ->
                    openTo(tau)
                    val crop = middleOfTheWall()
                    val pixels = luminance(stage(), crop.left, crop.top, crop.width, crop.height)
                    val brightness = pixels.average().toFloat()
                    var steps = 0f
                    for (i in pixels.indices) {
                        if (i % crop.width != 0) steps += abs(pixels[i] - pixels[i - 1])
                    }
                    brightness to steps / pixels.size / brightness
                }
            seen.zipWithNext { before, after ->
                assertTrue(after.first < before.first, "brightness: $seen")
                assertTrue(after.second > before.second, "sharpness: $seen")
            }
        }

    @Test
    fun theHoleIsASwitchNamedCamera() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            showPainted()
            val hole = onNodeWithContentDescription("Camera")
            hole.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            hole.assertIsOff()
            hole.performClick()
            mainClock.advanceTimeByFrame()
            hole.assertIsOn()
            openTo(PinholeTimeline.End)
            hole.performClick()
            mainClock.advanceTimeByFrame()
            hole.assertIsOff()
            hole.performSemanticsAction(SemanticsActions.OnClick)
            mainClock.advanceTimeByFrame()
            hole.assertIsOn()
        }

    @Test
    fun slidingTheCoverAsideOpensTheRoom() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            showPainted()
            val hole = state.layout!!.hole
            onNodeWithTag("stage").performTouchInput {
                down(hole)
                repeat(6) { moveBy(Offset(PinholeSizes.Slide / 6, 0f), delayMillis = 60) }
                up()
            }
            mainClock.advanceTimeByFrame()
            assertEquals(1, state.dir)
        }

    @Test
    fun aSecondFingerDoesNotTakeOverTheThumbOnTheHole() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            showPainted()
            openTo(PinholeTimeline.End)
            val hole = state.layout!!.hole
            val stage = onNodeWithTag("stage")
            stage.performTouchInput {
                down(0, hole)
                advanceEventTime(400)
                down(1, Offset(40f, 200f))
                up(0)
            }
            assertFalse(state.thumbHeld, "the thumb is still held")
            assertEquals(1, state.dir)
            stage.performTouchInput { up(1) }
        }

    @Test
    fun aSecondFingerDoesNotTakeOverTheCover() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            showPainted()
            val hole = state.layout!!.hole
            val stage = onNodeWithTag("stage")
            stage.performTouchInput {
                down(0, hole)
                repeat(6) { moveBy(0, Offset(PinholeSizes.Slide / 6, 0f), delayMillis = 60) }
                down(1, Offset(40f, 200f))
                up(0)
            }
            assertFalse(state.dragging, "the cover is still held")
            assertEquals(1, state.dir)
            stage.performTouchInput { up(1) }
        }

    private fun ComposeUiTest.assertShutsTheCamera() {
        assertTrue(state.thumbHeld, "the thumb was not taken")
        runOnIdle {
            repeat(600) { state.step(1f / 120) }
        }
        assertEquals(0f, state.tau)
        assertFalse(state.cameraWanted, "the camera is still wanted")
    }

    @Test
    fun theThumbGoesBackOnTheHoleWhileAnotherFingerRests() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            showPainted(SizedPainter())
            openLive()
            val hole = state.layout!!.hole
            val stage = onNodeWithTag("stage")
            stage.performTouchInput {
                down(0, hole)
                advanceEventTime(400)
                down(1, Offset(40f, 200f))
                up(0)
                down(0, hole)
            }
            assertShutsTheCamera()
        }

    @Test
    fun aFingerRestingElsewhereDoesNotKeepTheThumbOffTheHole() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            showPainted(SizedPainter())
            openLive()
            val hole = state.layout!!.hole
            onNodeWithTag("stage").performTouchInput {
                down(1, Offset(40f, 200f))
                down(0, hole)
            }
            assertShutsTheCamera()
        }

    @Test
    fun aFingerRestingElsewhereDoesNotKeepTheCoverShut() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            showPainted()
            val hole = state.layout!!.hole
            onNodeWithTag("stage").performTouchInput {
                down(1, Offset(40f, 200f))
                down(0, hole)
                repeat(6) { moveBy(0, Offset(PinholeSizes.Slide / 6, 0f), delayMillis = 60) }
                up(0)
            }
            mainClock.advanceTimeByFrame()
            assertEquals(1, state.dir)
        }

    @Test
    fun aFingerRestingElsewhereDoesNotKeepAButtonFromBeingPressed() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            showPainted()
            val notNow = state.layout!!.notNow.center
            onNodeWithTag("stage").performTouchInput {
                down(1, Offset(40f, 200f))
                down(0, notNow)
                up(0)
            }
            assertEquals(PinholeWords.Refused, state.words)
        }

    @Test
    fun aFingerAlreadyDownDoesNotBecomeTheNextPress() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            showPainted()
            openTo(PinholeTimeline.End)
            val hole = state.layout!!.hole
            onNodeWithTag("stage").performTouchInput {
                down(0, hole)
                advanceEventTime(400)
                down(1, hole + Offset(10f, 0f))
                up(0)
                moveBy(1, Offset(2f, 0f))
            }
            assertFalse(state.thumbHeld, "the resting finger took the hole")
            assertEquals(1, state.dir)
        }

    @Test
    fun aRestartedTouchInputLetsGoOfTheThumb() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            showPainted()
            openTo(PinholeTimeline.End)
            val stage = onNodeWithTag("stage")
            val hole = state.layout!!.hole
            stage.performTouchInput { down(0, hole) }
            assertTrue(state.thumbHeld)
            textSize = 1.1f
            mainClock.advanceTimeByFrame()
            waitForIdle()
            assertFalse(state.thumbHeld, "the thumb is still held")
            stage.performTouchInput {
                up(0)
                down(0, state.layout!!.hole)
            }
            assertTrue(state.thumbHeld, "the hole no longer answers")
        }

    @Test
    fun aRoomThatLeavesLetsGoOfTheCover() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            showPainted()
            val hole = state.layout!!.hole
            onNodeWithTag("stage").performTouchInput {
                down(hole)
                moveBy(Offset(20f, 0f), delayMillis = 60)
            }
            assertTrue(state.dragging)
            shown = false
            mainClock.advanceTimeByFrame()
            waitForIdle()
            assertFalse(state.dragging, "the cover is still held")
        }

    @Test
    fun notNowLeavesTheRoomDarkAndChangesTheWords() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            showPainted()
            onNodeWithContentDescription("Not now").performClick()
            mainClock.advanceTimeByFrame()
            assertEquals(PinholeWords.Refused, state.words)
            assertEquals(0f, state.tau)
        }

    @Test
    fun onlyTheWordsInUseAreReadOut() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val asking = "Let some light in."
            val refused = "The camera is off."
            showPainted()
            onNodeWithText(asking).assertExists()
            onNodeWithText(refused).assertDoesNotExist()
            onNodeWithContentDescription("Not now").performClick()
            mainClock.advanceTimeByFrame()
            onNodeWithText(asking).assertDoesNotExist()
            onNodeWithText(refused).assertExists()
        }

    @Test
    fun treeNamesAreWholeAtTwiceTheTextSize() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            showPainted(fontScale = 2f, height = 900)
            for (find in Words.finds) {
                val results = mutableListOf<TextLayoutResult>()
                onNodeWithText(find.name).performSemanticsAction(
                    SemanticsActions.GetTextLayoutResult,
                ) {
                    it(results)
                }
                val name = results.single()
                assertFalse(name.isLineEllipsized(name.lineCount - 1), "${find.name} is cut")
            }
        }

    @Test
    fun aButtonsLabelShrinksToFitAndNeverGrows() = runComposeUiTest {
        lateinit var measurer: TextMeasurer
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) {
                measurer = rememberTextMeasurer()
            }
        }
        val style = TextStyle(fontSize = 14.5.sp)
        val whole = measurer.measure("Allow camera", style, maxLines = 1)
        val fits = measurer.fitToWidth("Allow camera", style, whole.size.width + 10)
        assertEquals(style.fontSize, fits.layoutInput.style.fontSize)
        val small = measurer.fitToWidth("Allow camera", style, whole.size.width * 3 / 4)
        assertFalse(small.isLineEllipsized(0))
        assertTrue(small.layoutInput.style.fontSize.value in 14.5f * .6f..14.5f * .8f)
        assertTrue(measurer.fitToWidth("Allow camera", style, 10).isLineEllipsized(0))
    }

    // A grant and its first frame: the live picture on its way in.
    private fun ComposeUiTest.openLive() {
        runOnIdle {
            state.access(PinholeAccess.Granted)
            state.open()
            while (!state.cameraWanted) state.step(1f / 120)
            state.firstFrame()
        }
        openTo(PinholeTimeline.End)
    }

    private class SizedPainter : Painter() {
        val sizes = mutableListOf<Size>()

        override val intrinsicSize = Size(720f, 1280f)

        override fun DrawScope.onDraw() {
            sizes += size
            drawRect(Color.Magenta)
        }
    }

    @Test
    fun theLivePictureIsDrawnInEvenWholePixels() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val live = SizedPainter()
            showPainted(live)
            openLive()
            stage()
            assertTrue(live.sizes.isNotEmpty())
            for (size in live.sizes) {
                assertEquals(0f, size.width % 2, "$size")
                assertEquals(0f, size.height % 2, "$size")
            }
        }

    // How many of the result card's pixels are written on.
    private fun ComposeUiTest.inked(): Int {
        val pixels = stage().toPixelMap()
        val card = state.layout!!.result
        var dark = 0
        for (x in card.left.toInt() + 16 until card.right.toInt() - 16) {
            for (y in card.top.toInt() + 8 until card.bottom.toInt() - 8) {
                if (pixels[x, y].red < .6f) dark++
            }
        }
        return dark
    }

    private fun ComposeUiTest.linesBesideTheHole(): Int {
        val pixels = stage().toPixelMap()
        val layout = state.layout!!
        val from = (layout.hole.x + PinholeSizes.Ring + 12).toInt()
        var lines = 0
        var inked = false
        for (y in layout.hole.y.toInt() - 30 until layout.result.top.toInt()) {
            val white = (from until Width).any { pixels[it, y].green > .5f }
            if (white && !inked) lines++
            inked = white
        }
        return lines
    }

    @Test
    fun theWordsBesideTheHoleStandApartAtTheNormalTextSize() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            showPainted(SizedPainter())
            openLive()
            assertEquals(2, linesBesideTheHole())
        }

    @Test
    fun theWordsBesideTheHoleStandApartAtLargeText() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            showPainted(SizedPainter(), fontScale = 2f)
            openLive()
            assertEquals(2, linesBesideTheHole())
        }

    private fun ComposeUiTest.drop(out: Boolean) {
        runOnIdle {
            state.dropout(out)
            repeat(90) { state.step(1f / 60) }
        }
        mainClock.advanceTimeByFrame()
    }

    @Test
    fun theLiveWordsGoWithThePictureWhenTheCameraDropsOut() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            showPainted(SizedPainter())
            openLive()
            val words = "Your camera is on. Treeline would name the tree here"
            onNodeWithContentDescription(words).assertExists()
            assertTrue(inked() > 50)
            drop(true)
            onNodeWithContentDescription(words).assertDoesNotExist()
            assertEquals(0, inked())
            onNodeWithContentDescription("Camera").assertIsOn()
            drop(false)
            onNodeWithContentDescription(words).assertExists()
            assertTrue(inked() > 50)
        }

    @Test
    fun atVeryLargeTextTheResultCardGrowsForItsTwoLines() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            showPainted(fontScale = 2f)
            val layout = state.layout!!
            assertTrue(layout.result.height > 80f, "${layout.result}")
            assertEquals(Height - 38f, layout.result.bottom)
            assertTrue(layout.result.top >= layout.hole.y + PinholeSizes.Ring, "${layout.result}")
        }

    @Test
    fun atExtremeTextSizesTheRoomKeepsAHeightAndTheWordsScroll() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            showPainted(fontScale = 5f)
            val layout = state.layout!!
            assertTrue(layout.wall.height >= 50f, "a wall ${layout.wall.height} tall")
            val body = onNodeWithText("Let some light in.")
            val before = body.fetchSemanticsNode().positionInRoot.y
            onNodeWithTag("stage").performTouchInput {
                swipe(Offset(150f, 200f), Offset(150f, 40f), durationMillis = 300)
            }
            mainClock.advanceTimeByFrame()
            val after = body.fetchSemanticsNode().positionInRoot.y
            assertTrue(after < before - 50, "$before to $after")
            assertEquals(0, state.dir)
        }

    @Test
    fun thePageUnderTheViewfinderIsOutOfAScreenReadersReach() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            showPainted(height = 816)
            val page = listOf("Treeline", "What tree is that?", "Recent finds", "Red oak")
            page.forEach { onNodeWithText(it).assertExists() }
            openTo(PinholeTimeline.End)
            page.forEach { onNodeWithText(it).assertDoesNotExist() }
            runOnIdle {
                state.close()
                while (state.tau > 0f) state.step(1f / 120)
            }
            mainClock.advanceTimeByFrame()
            page.forEach { onNodeWithText(it).assertExists() }
        }

    private fun ImageBitmap.holdsMagenta(): Boolean {
        val pixels = toPixelMap()
        for (x in 0 until width) {
            for (y in 0 until height) {
                val c = pixels[x, y]
                if (c.alpha > 0f && c.red > .8f && c.green < .2f && c.blue > .8f) return true
            }
        }
        return false
    }

    @Test
    fun theWallsLayerLetsGoOfTheCameraOnceThePictureHasGone() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            registerComposeGraphics()
            val layout = PinholeLayout(Width.toFloat(), Height.toFloat(), 0f, 150f, wide = false)
            street.paintSpritesNow(layout, 1f)
            val live = SizedPainter()
            lateinit var layer: GraphicsLayer
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f)) {
                    layer = rememberGraphicsLayer()
                    Canvas(Modifier.size(Width.dp, Height.dp).testTag("stage")) {
                        drawPinholeRoom(state, layout, street, live, layer)
                    }
                }
            }
            openLive()
            stage()
            assertTrue(layer.toImageBitmap().holdsMagenta(), "the camera never reached the layer")
            runOnIdle {
                state.close()
                while (state.tau > 0f) state.step(1f / 120)
            }
            stage()
            assertFalse(layer.toImageBitmap().holdsMagenta(), "the layer kept the last frame")
        }

    private class HeldPainting : CoroutineDispatcher() {
        private val held = mutableListOf<Runnable>()
        var asked = 0
            private set

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            asked++
            held += block
        }

        fun paint() {
            while (held.isNotEmpty()) held.removeAt(0).run()
        }
    }

    @Test
    fun measuringTheSameLayoutAgainDoesNotRestartThePaint() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            registerComposeGraphics()
            val painting = HeldPainting()
            val street = PinholeStreet(painting)
            var bottomInset by mutableStateOf(0.dp)
            var width by mutableStateOf(Width)
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f)) {
                    Box(Modifier.size(width.dp, Height.dp)) {
                        PinholeRoom(
                            state = state,
                            street = street,
                            text = Words,
                            colors = PinholeRoomColors.Light,
                            sounds = SilentSoundPlayer,
                            live = null,
                            action = PinholeAction.Allow,
                            onOpenRequest = {},
                            onNotNow = {},
                            onOpenSettings = {},
                            bottomInset = bottomInset,
                            reducedMotion = false,
                        )
                    }
                }
            }
            waitForIdle()
            val first = painting.asked
            assertEquals(2, first, "the street and the sprites")
            // Less than the foot the stage has anyway, so the layout comes out the same.
            bottomInset = 10.dp
            waitForIdle()
            assertEquals(first, painting.asked)
            width = Width - 20
            waitForIdle()
            assertEquals(first + 2, painting.asked)
            painting.paint()
            waitUntil(timeoutMillis = 10_000) { street.sprites != null }
        }

    @Test
    fun withReducedMotionTheRoomOpensAtOnce() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            show(reducedMotion = true)
            onNodeWithContentDescription("Camera").performClick()
            waitForIdle()
            assertEquals(PinholeTimeline.End, state.tau)
        }
}
