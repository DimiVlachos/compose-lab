package dev.dimvlachos.lab.waterglassdemo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.components.waterglass.WaterGlassPictures
import dev.dimvlachos.lab.core.presentation.components.waterglass.WaterGlassState
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.waterglassdemo.presentation.components.WaterGlassDemo
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val Wait = 60_000L
private const val ToDenver = "Swap direction. Now Boston to Denver"

private val FromBoston =
    listOf(
        "7:10 AM to 10:02 AM, nonstop, 4h 52m, $148",
        "8:45 AM to 11:40 AM, nonstop, 4h 55m, $172",
        "12:30 PM to 3:20 PM, nonstop, 4h 50m, $131",
        "4:05 PM to 6:58 PM, nonstop, 4h 53m, $189",
        "6:50 PM to 9:42 PM, nonstop, 4h 52m, $156",
        "8:15 PM to 11:06 PM, nonstop, 4h 51m, $118",
    )
private val FromDenver =
    listOf(
        "6:25 AM to 12:18 PM, nonstop, 3h 53m, $164",
        "9:40 AM to 3:31 PM, nonstop, 3h 51m, $139",
        "1:15 PM to 7:10 PM, nonstop, 3h 55m, $187",
        "3:30 PM to 9:22 PM, nonstop, 3h 52m, $152",
        "5:05 PM to 10:58 PM, nonstop, 3h 53m, $144",
        "5:55 PM to 11:47 PM, nonstop, 3h 52m, $126",
    )

@OptIn(ExperimentalTestApi::class)
class WaterGlassDemosTest {
    private val demo = WaterGlassDemos.all.single()

    init {
        registerComposeGraphics()
    }

    @Test
    fun itIsOneTallDemo() {
        assertEquals("waterglass.swap", demo.id)
        assertTrue(demo.tall)
        assertEquals(setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Text), demo.tags)
    }

    @Test
    fun theStepsTakeTurns() {
        val steps = demo.script.steps.sortedBy { it.at }
        for ((a, b) in steps.zipWithNext()) {
            assertTrue(a.at + a.lasts <= b.at, "${a.at} + ${a.lasts} runs into ${b.at}")
        }
    }

    private class Stage {
        val demoState = DemoState(replay = true)
        val glass = WaterGlassState()
        val booking = Booking()
        var width by mutableStateOf(411)
        lateinit var scope: CoroutineScope
    }

    private class Owner : LifecycleOwner {
        override val lifecycle =
            LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    private fun ComposeUiTest.stage(
        width: Int = 411,
        height: Int = 731,
        direction: LayoutDirection = LayoutDirection.Ltr,
        fontScale: Float = 1f,
    ): Stage {
        val stage = Stage()
        stage.width = width
        val owner = Owner()
        setContent {
            stage.scope = rememberCoroutineScope()
            CompositionLocalProvider(
                LocalDensity provides Density(1f, fontScale),
                LocalLifecycleOwner provides owner,
                LocalLayoutDirection provides direction,
            ) {
                LabTheme(darkTheme = false) {
                    Box(Modifier.requiredSize(stage.width.dp, height.dp).testTag("stage")) {
                        WaterGlassDemo(
                            stage.demoState,
                            stage.glass,
                            stage.booking,
                            SilentSoundPlayer,
                            WaterGlassPictures(),
                        )
                    }
                }
            }
        }
        waitForIdle()
        return stage
    }

    private fun ComposeUiTest.click(description: String) {
        onNodeWithContentDescription(description).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
    }

    private fun ComposeUiTest.playsTwice(width: Int, height: Int) {
        val stage = stage(width, height)
        repeat(2) {
            var reached = 0f
            val job: Job = runOnIdle { stage.scope.launch { demo.script.play(stage.demoState) } }
            waitUntil(timeoutMillis = Wait) {
                reached = max(reached, stage.glass.q)
                job.isCompleted
            }
            waitForIdle()

            assertTrue(reached > .99f, "the glass reached $reached")
            assertEquals(0f, stage.glass.q)
            assertEquals(0, stage.glass.side)
            assertFalse(stage.glass.moving)
            assertFalse(stage.glass.held)
            assertEquals(0, stage.booking.pick)
            assertFalse(stage.booking.held)
        }
    }

    @Test
    fun theScriptEndsAsItBeganTwiceInARow() =
        runComposeUiTest(testTimeout = SlowUiTest) { playsTwice(411, 731) }

    @Test
    fun theScriptPlaysOnAWideStageToo() =
        runComposeUiTest(testTimeout = SlowUiTest) { playsTwice(720, 360) }

    @Test
    fun onAWideStageTheWallRunsOnUnderTheCardsCorners() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            stage(720, 360)
            val pixels = onNodeWithTag("stage").captureToImage().toPixelMap()
            val pane = 720 * 55 / 100

            for (y in listOf(1, 358)) {
                val wall = pixels[pane - 2, y]
                val corner = pixels[pane + 1, y]
                val off =
                    maxOf(
                        abs(wall.red - corner.red),
                        abs(wall.green - corner.green),
                        abs(wall.blue - corner.blue),
                    )
                assertTrue(off * 255 < 3f, "at $y the corner is $corner beside the wall's $wall")
            }
        }

    @Test
    fun rightToLeftTheGlassAndTheHandStayOnTheLeftOfAWideStage() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            stage(720, 360, LayoutDirection.Rtl)

            val glass = onNodeWithContentDescription(ToDenver).getUnclippedBoundsInRoot()
            assertTrue(glass.right < 360.dp, "the glass ends at ${glass.right}")
        }

    @Test
    fun rightToLeftTheRollingTextsKeepToTheirStartAndEnd() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            stage(direction = LayoutDirection.Rtl)
            val row = onNodeWithContentDescription(FromBoston[0])
            val pixels = row.captureToImage().toPixelMap()
            // The radio button is the row's right end: 20 in, 18 wide, 12 before it to the texts.
            val texts = 20 until pixels.width - 20 - 18 - 12
            val inked = texts.filter { x ->
                (4 until pixels.height).any { y -> pixels[x, y].luminance() < .5f }
            }

            assertTrue(inked.first() < texts.first + 5, "the price starts at ${inked.first()}")
            assertTrue(inked.last() > texts.last - 5, "the time ends at ${inked.last()}")
        }

    @Test
    fun withRoomForUnderTwoFaresTheDateScrollsWithThem() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            stage(640, 270, fontScale = 2f)
            click("Continue $148")
            val date = onNodeWithText("Thu, Jan 14")
            date.assertIsDisplayed()
            val before = date.getUnclippedBoundsInRoot().top

            onNodeWithContentDescription(FromBoston.last()).performScrollTo()
            waitForIdle()

            val after = date.getUnclippedBoundsInRoot().top
            assertTrue(after < before, "the date stayed at $after")
            onNodeWithContentDescription(FromBoston.last()).assertIsDisplayed()
            onNodeWithContentDescription("Held for 10 minutes $148").assertIsDisplayed()
        }

    @Test
    fun withRoomForTwoFaresTheDateStaysPut() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            stage(640, 270)
            val date = onNodeWithText("Thu, Jan 14")
            val before = date.getUnclippedBoundsInRoot().top

            onNodeWithContentDescription(FromBoston.last()).performScrollTo()
            waitForIdle()

            assertEquals(before, date.getUnclippedBoundsInRoot().top)
        }

    @Test
    fun aSlideFollowsThePlanThroughASizeChange() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = stage(411, 900)
            mainClock.autoAdvance = false
            val job = runOnIdle { stage.scope.launch { demo.script.play(stage.demoState) } }
            mainClock.advanceTimeUntil(Wait) { stage.glass.q > .1f }

            runOnIdle { stage.width = 800 }
            mainClock.autoAdvance = true
            waitUntil(timeoutMillis = Wait) { job.isCompleted }
            waitForIdle()

            // A slide that falls short goes back, and the tap after it then ends on the right.
            assertEquals(0, stage.glass.side)
        }

    @Test
    fun aTouchStopsIt() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = stage()
            // A clock left running would see the whole tour out before the touch went in.
            mainClock.autoAdvance = false
            val job = runOnIdle { stage.scope.launch { demo.script.play(stage.demoState) } }
            mainClock.advanceTimeUntil(Wait) { stage.glass.q > .2f }

            onNodeWithTag("stage").performTouchInput {
                down(Offset(300f, 20f))
                up()
            }
            var reached = 0f
            mainClock.autoAdvance = true
            waitUntil(timeoutMillis = Wait) {
                reached = max(reached, stage.glass.q)
                job.isCompleted
            }
            waitForIdle()

            assertFalse(stage.demoState.replay)
            assertFalse(stage.glass.held)
            assertTrue(reached < .6f, "the tour went on after the touch, to $reached")
            assertEquals(0, stage.glass.side)
            assertEquals(0f, stage.glass.q)
        }

    @Test
    fun aSwapClearsAHeldFare() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = stage()

            click("Continue $148")
            onNodeWithContentDescription("Held for 10 minutes $148").assertExists()

            click(ToDenver)

            onNodeWithContentDescription("Continue $164").assertExists()
            assertFalse(stage.booking.held)
        }

    @Test
    fun eachFaresSpokenTextFollowsTheDirection() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            stage()
            for (fare in FromBoston) onNodeWithContentDescription(fare).assertExists()
            for (fare in FromDenver) onNodeWithContentDescription(fare).assertDoesNotExist()

            click(ToDenver)

            for (fare in FromDenver) onNodeWithContentDescription(fare).assertExists()
            for (fare in FromBoston) onNodeWithContentDescription(fare).assertDoesNotExist()
        }
}
