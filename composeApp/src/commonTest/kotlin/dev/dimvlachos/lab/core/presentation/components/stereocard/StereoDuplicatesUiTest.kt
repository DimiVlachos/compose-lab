package dev.dimvlachos.lab.core.presentation.components.stereocard

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.StereoCardColors
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val Photos =
    listOf(
        StereoPhotoText("Lake Wilder", "Jul 19", "EVENING ON THE DOCK, LAKE WILDER"),
        StereoPhotoText("Haskell's barn", "Oct 12", "HASKELL'S BARN IN OCTOBER"),
        StereoPhotoText("Point Avery Light", "Aug 3", "THE LIGHT AT POINT AVERY"),
        StereoPhotoText("Saguaros at dusk", "Mar 8", "DUSK AMONG THE SAGUAROS"),
    )

private const val Card = "Lake Wilder"
private const val Merge = "Merge photos"
private const val Keep = "Keep one photo, free 4.6 megabytes"
private const val Apart = "Pull apart"
private const val MergedRow = "Lake Wilder, merged. Pull apart"

private val Tall = DpSize(360.dp, 780.dp)
private val Short = DpSize(780.dp, 270.dp)

@OptIn(ExperimentalTestApi::class)
class StereoDuplicatesUiTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private class Host(start: DpSize) {
        val state = StereoCardState(TestPhotos)
        val places = StereoPlaces()
        var size by mutableStateOf(start)

        val card
            get() = state.items[0]
    }

    private fun screen(size: DpSize, block: ComposeUiTest.(Host) -> Unit) = runComposeUiTest {
        mainClock.autoAdvance = false
        val host = Host(size)
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Box(Modifier.requiredSize(host.size.width, host.size.height)) {
                    StereoDuplicates(
                        host.state,
                        Photos,
                        StereoCardColors.Light,
                        Modifier.fillMaxSize(),
                        host.places,
                    )
                }
            }
        }
        waitUntil("the first pair's prints", 30_000) {
            mainClock.advanceTimeByFrame()
            host.places.ready
        }
        settle(host)
        // The open card scrolls into view before anything is measured from it.
        mainClock.advanceTimeBy(1_000)
        block(host)
    }

    private fun ComposeUiTest.advanceUntil(what: String, most: Long = 8_000, done: () -> Boolean) {
        var waited = 0L
        while (!done()) {
            assertTrue(waited < most, "waited $most ms for $what")
            mainClock.advanceTimeByFrame()
            waited += 16
        }
    }

    private fun ComposeUiTest.settle(host: Host) {
        repeat(3) { mainClock.advanceTimeByFrame() }
        advanceUntil("the card to come to rest") { host.state.settled }
        repeat(3) { mainClock.advanceTimeByFrame() }
    }

    private fun ComposeUiTest.press(label: String) {
        onNodeWithContentDescription(label).performSemanticsAction(SemanticsActions.OnClick)
        repeat(2) { mainClock.advanceTimeByFrame() }
    }

    private fun ComposeUiTest.card() = onNodeWithContentDescription(Card)

    private fun ComposeUiTest.gone(label: String) =
        onAllNodes(hasContentDescription(label)).fetchSemanticsNodes().isEmpty()

    // Slides the left print toward the right one, or back the other way with a negative [by].
    private fun ComposeUiTest.swipe(by: Float) {
        card().performTouchInput {
            down(Offset(width * .25f, centerY))
            repeat(8) {
                moveBy(Offset(by / 8, 0f))
                advanceEventTime(16)
            }
            up()
        }
    }

    private fun Host.atAnEnd() = card.u == 0f || card.u == state.geometry!!.u

    @Test
    fun aSwipeLocksAndKeepOneTakesOverFromMergePhotos() =
        screen(Tall) { host ->
            onNodeWithContentDescription(Merge).assertExists()

            swipe(200f)
            settle(host)

            assertEquals(host.state.geometry!!.u, host.card.u)
            onNodeWithContentDescription(Keep).assertExists()
            assertTrue(gone(Merge))
        }

    // A press [from] dp off the card's middle, then one move that carries the finger over it
    // before the card has claimed the gesture.
    private fun swipeOverTheMiddle(from: Float) =
        screen(Tall) { host ->
            card().performTouchInput {
                down(Offset(centerX + from, centerY))
                moveBy(Offset(-3 * from, 0f))
                advanceEventTime(16)
                moveBy(Offset(-6 * from, 0f))
            }
            repeat(2) { mainClock.advanceTimeByFrame() }

            assertTrue(host.card.u > 30f, "u ${host.card.u}")
            card().performTouchInput { up() }
        }

    @Test fun theLeftPrintIsHeldWhereTheFingerWentDown() = swipeOverTheMiddle(-10f)

    @Test fun theRightPrintIsHeldWhereTheFingerWentDown() = swipeOverTheMiddle(10f)

    @Test
    fun allThreeActionsWorkThroughSemanticsAlone() =
        screen(Tall) { host ->
            assertEquals("Two photos", cardState())

            press(Merge)
            settle(host)
            assertEquals("One photo, with depth", cardState())

            press(Apart)
            settle(host)
            assertEquals(0f, host.card.u)

            press(Merge)
            settle(host)
            press(Keep)
            settle(host)
            assertTrue(host.card.kept)
            assertEquals(46, host.state.freed)
            assertEquals(-1, host.state.openIndex)

            press(MergedRow)
            settle(host)
            assertFalse(host.card.kept)
            assertEquals(0, host.state.freed)
            assertEquals(0, host.state.openIndex)
            assertEquals(0f, host.card.u)
        }

    private fun ComposeUiTest.cardState() =
        card().fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)

    private fun resizeWithTheFingerDown(from: DpSize, to: DpSize) =
        screen(from) { host ->
            card().performTouchInput {
                down(Offset(width * .25f, centerY))
                moveBy(Offset(20f, 0f))
                advanceEventTime(16)
                moveBy(Offset(60f, 0f))
            }
            repeat(2) { mainClock.advanceTimeByFrame() }
            assertTrue(host.card.u > 30f, "u ${host.card.u}")

            host.size = to
            advanceUntil("the new size") { host.places.stage.width == to.width.value }
            card().performTouchInput {
                moveBy(Offset(30f, 0f))
                up()
            }
            settle(host)
            assertTrue(host.atAnEnd(), "stuck at ${host.card.u}")
            assertEquals(null, host.card.mode)

            // A new swipe works, whichever way the pair settled.
            if (host.card.u == 0f) {
                swipe(260f)
                settle(host)
                assertEquals(host.state.geometry!!.u, host.card.u)
            } else {
                swipe(-200f)
                settle(host)
                assertEquals(0f, host.card.u)
            }
        }

    @Test
    fun aTurnToLandscapeWithTheFingerDownLeavesNothingStuck() = resizeWithTheFingerDown(Tall, Short)

    @Test
    fun aTurnBackToPortraitWithTheFingerDownLeavesNothingStuck() =
        resizeWithTheFingerDown(Short, Tall)

    @Test
    fun aTurnFromAWiderPhoneWithTheFingerDownLeavesNothingStuck() =
        resizeWithTheFingerDown(DpSize(411.dp, 800.dp), Short)

    @Test
    fun aVerticalDragScrollsAShortStageAndTheCardStaysOutOfIt() =
        screen(Short) { host ->
            val before = host.places.card.top

            card().performTouchInput {
                down(0, Offset(width * .25f, centerY))
                repeat(4) {
                    moveBy(0, Offset(0f, -20f))
                    advanceEventTime(16)
                }
            }
            repeat(3) { mainClock.advanceTimeByFrame() }
            card().performTouchInput {
                down(1, Offset(width * .75f, centerY))
                moveBy(1, Offset(-80f, 0f))
                advanceEventTime(16)
                up(1)
                up(0)
            }
            settle(host)

            assertTrue(host.places.card.top < before - 20, "the page did not scroll")
            assertEquals(0f, host.card.u)
        }

    @Test
    fun whereThePageFitsAStartThatTurnsSidewaysStillSlides() =
        screen(Tall) { host ->
            card().performTouchInput {
                down(Offset(width * .25f, centerY))
                moveBy(Offset(0f, 40f))
                advanceEventTime(16)
                moveBy(Offset(40f, 0f))
                advanceEventTime(16)
                moveBy(Offset(40f, 0f))
            }
            repeat(2) { mainClock.advanceTimeByFrame() }

            assertTrue(host.card.u > 20f, "u ${host.card.u}")
            card().performTouchInput { up() }
        }

    @Test
    fun aKeptRowIsUndoneOnlyByItsButton() =
        screen(Tall) { host ->
            press(Merge)
            settle(host)
            press(Keep)
            settle(host)

            onNodeWithContentDescription(MergedRow).assertIsDisplayed()
            onNodeWithTag("stereo-item-0").performTouchInput {
                // The row's picture, its text, then a swipe across both.
                for (x in floatArrayOf(60f, 180f)) {
                    down(Offset(x, centerY))
                    up()
                }
                down(Offset(30f, centerY))
                repeat(6) {
                    moveBy(Offset(25f, 0f))
                    advanceEventTime(16)
                }
                up()
            }
            settle(host)
            assertTrue(host.card.kept)
            assertEquals(46, host.state.freed)
            assertEquals(-1, host.state.openIndex)

            press(MergedRow)
            settle(host)
            assertFalse(host.card.kept)
        }

    @Test
    fun theButtonsLabelsAreWholeOnEveryWidth() {
        for (width in listOf(427, 411, 360)) {
            screen(DpSize(width.dp, 800.dp)) { host ->
                press(Merge)
                settle(host)
                for (label in listOf("Keep one · free 4.6 MB", Apart)) {
                    val layouts = mutableListOf<TextLayoutResult>()
                    onNodeWithText(label, useUnmergedTree = true).performSemanticsAction(
                        SemanticsActions.GetTextLayoutResult,
                    ) {
                        it(layouts)
                    }
                    assertEquals(1, layouts.single().lineCount, "$label at $width")
                    assertFalse(layouts.single().hasVisualOverflow, "$label at $width")
                }
            }
        }
    }

    @Test
    fun atRestNoFrameIsAskedFor() =
        screen(Tall) { host ->
            press(Merge)
            settle(host)

            // With the clock running itself, this returns only once nothing waits for a frame.
            mainClock.autoAdvance = true
            waitForIdle()

            assertTrue(host.state.settled)
        }
}
