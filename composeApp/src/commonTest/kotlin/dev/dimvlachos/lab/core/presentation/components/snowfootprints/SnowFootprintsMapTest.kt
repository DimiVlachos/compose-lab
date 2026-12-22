package dev.dimvlachos.lab.core.presentation.components.snowfootprints

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.SnowFootprintsColors
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable

private const val Walking = "Map under snow. Ben Whitaker, walking to you, 13 min away"
private const val Brush = "Brush the snow off Ben’s trail to add time"

@OptIn(ExperimentalTestApi::class)
class SnowFootprintsMapTest {
    private fun scene() = SnowScene(SnowFootprintsState(testNames, random = Random(7)))

    private fun ComposeUiTest.show(
        scene: SnowScene,
        onTouch: () -> Unit = {},
        fontScale: Float = 1f,
        size: DpSize = DpSize(427.dp, 844.dp),
        stage: Modifier = Modifier,
        dark: () -> Boolean = { false },
        bakeOn: CoroutineContext = EmptyCoroutineContext,
    ) {
        mainClock.autoAdvance = false
        setContent {
            val density = Density(LocalDensity.current.density, fontScale)
            CompositionLocalProvider(LocalDensity provides density) {
                LabTheme(darkTheme = dark()) {
                    Box(stage.requiredSize(size)) {
                        SnowFootprintsMap(
                            scene,
                            SnowFriend("Ben Whitaker", "Ben"),
                            onTouch = onTouch,
                            bakeOn = bakeOn,
                        )
                    }
                }
            }
        }
        mainClock.advanceTimeBy(1_000)
    }

    // Holds each bake back until the test lets it run.
    private class HeldDispatcher : CoroutineDispatcher() {
        private val held = ArrayDeque<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            held.addLast(block)
        }

        fun release() {
            while (held.isNotEmpty()) held.removeFirst().run()
        }
    }

    @Test
    fun theFirstFrameAlreadySaysHowFarAwayBenIs() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent {
            Box(Modifier.requiredSize(427.dp, 844.dp)) {
                SnowFootprintsMap(
                    scene(),
                    SnowFriend("Ben Whitaker", "Ben"),
                    bakeOn = EmptyCoroutineContext,
                )
            }
        }

        onNodeWithText("Walking to you · 13 min away").assertExists()
        onNodeWithContentDescription(Walking).assertExists()
    }

    // A cancelled touch reaches the map as its pointer up, already consumed (Compose's
    // onCancelPointerInput). The test's own cancel() isn't delivered on the JVM, so a parent marks
    // the lift-off consumed before the map sees it, which is the same event.
    @Test
    fun aCancelledPressOnTheBrushNeitherSweepsNorAddsTime() = runComposeUiTest {
        val scene = scene()
        val state = scene.state
        show(
            scene,
            stage =
                Modifier.pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            event.changes.forEach { if (!it.pressed) it.consume() }
                        }
                    }
                },
        )
        val map = onNodeWithContentDescription("Map under snow.", substring = true)

        map.performTouchInput {
            down(Offset(state.brush.x.dp.toPx(), state.brush.y.dp.toPx()))
        }
        mainClock.advanceTimeBy(100)
        map.performTouchInput { up() }
        mainClock.advanceTimeBy(100)

        assertFalse(state.held, "held")
        assertFalse(state.autoSweeping, "sweeping")
        mainClock.advanceTimeBy(3_000)
        assertTrue(state.minutesLeft < 34f, "${state.minutesLeft}")
    }

    @Test
    fun atLargeTextTheMapAndTheBrushStayClearOfTheCard() = runComposeUiTest {
        val scene = scene()
        show(scene, fontScale = 2f)
        val stageTop =
            onNodeWithContentDescription("Map under snow.", substring = true).getBoundsInRoot().top
        // The card's first line lies 19 dp under its top.
        fun cardTop(line: String) = onNodeWithText(line).getBoundsInRoot().top - stageTop - 19.dp
        val town = checkNotNull(scene.state.town)
        val brushFoot = town.brushHome.y.dp + 38.dp

        val sharing = cardTop("You and Ben are sharing")
        assertTrue(brushFoot <= sharing, "brush to $brushFoot, card from $sharing")
        assertTrue(town.bottom.dp <= sharing, "map to ${town.bottom}, card from $sharing")

        onNodeWithText("Stop").performSemanticsAction(SemanticsActions.OnClick)
        mainClock.advanceTimeBy(500)

        assertSame(town, scene.state.town)
        val ended = cardTop("Ben can’t see you")
        assertTrue(brushFoot <= ended, "brush to $brushFoot, card from $ended")
    }

    @Test
    fun aThemeSwitchedBackInsideTheFadeLetsItFinishWhileTheGroundBakes() = runComposeUiTest {
        var dark by mutableStateOf(false)
        val bakes = HeldDispatcher()
        val scene = scene()
        show(scene, dark = { dark }, bakeOn = bakes)
        fun bake() =
            repeat(4) {
                bakes.release()
                mainClock.advanceTimeByFrame()
            }
        bake()
        mainClock.advanceTimeBy(1_000)

        dark = true
        mainClock.advanceTimeByFrame()
        bake()
        mainClock.advanceTimeBy(100)
        assertTrue(scene.fade > .1f, "${scene.fade}")
        dark = false
        mainClock.advanceTimeBy(1_000)

        assertEquals(0f, scene.fade)
        assertSame(SnowFootprintsColors.Dark, scene.ground?.bake?.colors)
        bake()
        mainClock.advanceTimeBy(1_000)
        assertSame(SnowFootprintsColors.Light, scene.ground?.bake?.colors)
    }

    @Test
    fun theStageSaysWhereBenIsAndOffersTheBrushAndStop() = runComposeUiTest {
        val scene = scene()
        show(scene)

        assertNotNull(scene.ground)
        onNodeWithContentDescription(Walking).assertExists()
        onNodeWithContentDescription(Brush).assertExists()
        onNodeWithText("Walking to you · 13 min away").assertExists()
        onNodeWithText("You and Ben are sharing").assertExists()
        onNodeWithText("34 min left").assertExists()
        onNodeWithText("Stop").assertExists()
        assertEquals(844f - 178f, scene.state.town?.brushHome?.y)
    }

    @Test
    fun afterStopTheCardSaysSoAndTheLoopComesToRest() = runComposeUiTest {
        val scene = scene()
        show(scene)

        onNodeWithText("Stop").performSemanticsAction(SemanticsActions.OnClick)
        mainClock.advanceTimeBy(500)

        onNodeWithText("Sharing ended").assertExists()
        onNodeWithText("Share again").assertExists()
        onNodeWithText("Ben can’t see you").assertExists()
        onNodeWithText("Location hidden").assertExists()
        onNodeWithText("Sharing stopped. Your locations are hidden.").assertExists()
        onNodeWithContentDescription("Map under snow. Ben Whitaker, location hidden").assertExists()

        mainClock.advanceTimeBy(10_000)
        val rested = scene.tick
        mainClock.advanceTimeBy(2_000)

        assertEquals(rested, scene.tick)
    }

    @Test
    fun stopAndShareAgainRecomposeNothing() = runComposeUiTest {
        show(scene())
        fun recomposed() = Recomposer.runningRecomposers.value.sumOf { it.changeCount }
        val before = recomposed()

        onNodeWithText("Stop").performSemanticsAction(SemanticsActions.OnClick)
        mainClock.advanceTimeBy(3_000)
        onNodeWithText("Ben can’t see you").assertExists()
        assertEquals(before, recomposed(), "after Stop")

        onNodeWithText("Share again").performSemanticsAction(SemanticsActions.OnClick)
        mainClock.advanceTimeBy(3_000)
        onNodeWithText("You and Ben are sharing").assertExists()
        onNodeWithText("Sharing with Ben for 1 hour.").assertExists()
        assertEquals(before, recomposed(), "after Share again")
    }

    @Test
    fun theBrushGivesUpItsFocusWhenSharingStops() = runComposeUiTest {
        show(scene())
        val brush = onNodeWithContentDescription(Brush)
        brush.requestFocus()
        mainClock.advanceTimeByFrame()
        brush.assertIsFocused()

        onNodeWithText("Stop").performSemanticsAction(SemanticsActions.OnClick)
        mainClock.advanceTimeBy(100)

        brush.assertIsNotEnabled()
        assertFalse(
            brush.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Focused) == true,
        )
    }

    // On a stage with room to spare nothing comes near the header, so that is how it should look.
    @Test
    fun onAShortWideStageNothingCoversTheHeader() {
        for (fontScale in listOf(1f, 1.3f, 1.5f, 2f)) {
            for (stopped in listOf(false, true)) {
                val roomy = wideHeader(600.dp, fontScale, stopped)
                val short = wideHeader(228.dp, fontScale, stopped)
                assertEquals(roomy.size, short.size)
                val apart = roomy.indices.maxOf { apart(roomy[it], short[it]) }
                // The edge of the card's soft shadow is all that may reach it.
                assertTrue(apart <= 8, "$apart apart, text x$fontScale, stopped $stopped")
            }
        }
    }

    private fun apart(one: Int, other: Int) =
        listOf(0, 8, 16).maxOf { abs((one shr it and 255) - (other shr it and 255)) }

    // The header down to the foot of its words and of Ben's picture, with words that are the same
    // on every stage.
    private fun wideHeader(height: Dp, fontScale: Float, stopped: Boolean): IntArray {
        var pixels = IntArray(0)
        runComposeUiTest {
            val scene = scene()
            show(scene, fontScale = fontScale, size = DpSize(780.dp, height))
            if (stopped) {
                onNodeWithText("Stop").performSemanticsAction(SemanticsActions.OnClick)
                mainClock.advanceTimeBy(6_000)
            } else {
                // The way is longer on a taller stage.
                repeat(600) { if (scene.state.etaMinutes > 3) scene.state.advance(.1f) }
                mainClock.advanceTimeBy(1_000)
            }
            val words =
                onNodeWithText(if (stopped) "Location hidden" else "Walking to you · 3 min away")
                    .getBoundsInRoot()
            val foot = max(words.bottom, 46.dp)
            val image = onRoot().captureToImage()
            with(density) {
                val left = 480.dp.roundToPx()
                val shown = IntSize(300.dp.roundToPx(), foot.roundToPx())
                pixels = IntArray(shown.width * shown.height)
                image.readPixels(pixels, left, 0, shown.width, shown.height)
            }
        }
        return pixels
    }

    @Test
    fun onAShortWideStageLargeTextLeavesTheButtonInReach() = runComposeUiTest {
        show(scene(), fontScale = 2f, size = DpSize(780.dp, 228.dp))

        onNodeWithText("You and Ben are sharing").performTouchInput {
            swipe(center, center - Offset(0f, 200.dp.toPx()))
        }
        mainClock.advanceTimeBy(1_000)

        val stage = onRoot().getBoundsInRoot()
        for (words in listOf("Stop", "Brush the snow off the trail for more time")) {
            val at = onNodeWithText(words).assertIsDisplayed().getBoundsInRoot()
            assertTrue(at.bottom <= stage.bottom, "$words down to ${at.bottom}")
        }
    }

    @Test
    fun aFingerOnTheMapOrTheCardIsReportedAsATouch() = runComposeUiTest {
        var touches = 0
        show(scene(), onTouch = { touches++ })

        onNodeWithContentDescription("Map under snow.", substring = true).performTouchInput {
            click(Offset(120.dp.toPx(), 300.dp.toPx()))
        }
        assertEquals(1, touches)

        onNodeWithText("34 min left").performTouchInput { click() }
        assertEquals(2, touches)
    }

    @Test
    fun aFingerOnOpenSnowPansTheMapAndOnTheBrushLiftsIt() = runComposeUiTest {
        val scene = scene()
        val state = scene.state
        show(scene)
        // The minutes away count down, so only the start of the description holds still.
        val map = onNodeWithContentDescription("Map under snow.", substring = true)

        map.performTouchInput {
            down(Offset(120.dp.toPx(), 300.dp.toPx()))
            moveBy(Offset(30.dp.toPx(), 20.dp.toPx()))
        }
        mainClock.advanceTimeBy(100)
        assertEquals(30f, state.pan.x, .5f)
        assertTrue(state.minutesLeft < 34f)
        map.performTouchInput { up() }
        mainClock.advanceTimeBy(1_000)

        map.performTouchInput {
            down(Offset(state.brush.x.dp.toPx(), state.brush.y.dp.toPx()))
            moveBy(Offset((-60).dp.toPx(), (-60).dp.toPx()))
        }
        mainClock.advanceTimeBy(500)

        assertTrue(state.brushLift > .5f, "${state.brushLift}")
        map.performTouchInput { up() }
    }
}
