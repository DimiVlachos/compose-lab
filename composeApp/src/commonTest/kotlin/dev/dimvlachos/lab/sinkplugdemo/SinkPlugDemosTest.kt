package dev.dimvlachos.lab.sinkplugdemo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.components.sinkplug.PlugPlace
import dev.dimvlachos.lab.core.presentation.components.sinkplug.SinkPlugFieldState
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.SinkPlugColors
import dev.dimvlachos.lab.sinkplugdemo.presentation.components.PaintResults
import dev.dimvlachos.lab.sinkplugdemo.presentation.components.SearchAtFirst
import dev.dimvlachos.lab.sinkplugdemo.presentation.components.SinkPlugDemo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

private const val Wait = 30_000L

@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)
class SinkPlugDemosTest {
    private val demo = SinkPlugDemos.all.single()

    @Test
    fun itIsOneTallDemo() {
        assertEquals("sinkplug.clear", demo.id)
        assertTrue(demo.tall)
        assertEquals(setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Text), demo.tags)
    }

    @Test
    fun theScriptIsOneTour() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(listOf("tapControl(tour)"), controller.calls.map { it.second })
    }

    @Test
    fun aColorMatchesWhenEveryWordBeginsOneOfItsWords() {
        fun found(query: String) = PaintColors.matching(query).map { PaintColors.all[it].name }

        assertEquals(18, found("  ").size)
        assertEquals(
            listOf("Sea Glass", "Sea Glass Pale", "Sea Glass Deep", "Smoked Sea Glass"),
            found("sea glass"),
        )
        assertEquals(found("sea glass"), found(" GLA  se "))
        assertEquals(emptyList(), found("lass"))
    }

    private val hidden = SemanticsMatcher.keyIsDefined(SemanticsProperties.HideFromAccessibility)

    private class Stage {
        val demo = DemoState(replay = true)
        val field = SinkPlugFieldState(SearchAtFirst)
        lateinit var scope: CoroutineScope

        // The script's own call; true once the hand is done with it.
        fun tour(): () -> Boolean {
            val job = scope.launch { demo.tapControl(SinkPlugDemos.Tour) }
            return { job.isCompleted }
        }

        val value
            get() = field.field.text.toString()
    }

    private fun ComposeUiTest.stage(
        width: Dp = 360.dp,
        height: Dp = 700.dp,
        fontScale: Float = 1f,
    ): Stage {
        val stage = Stage()
        setContent {
            stage.scope = rememberCoroutineScope()
            CompositionLocalProvider(
                LocalDensity provides Density(1f, fontScale),
                LocalPixelShaders provides false,
            ) {
                LabTheme {
                    Box(Modifier.size(width, height).testTag("stage")) {
                        SinkPlugDemo(stage.demo, stage.field, SilentSoundPlayer)
                    }
                }
            }
        }
        waitForIdle()
        return stage
    }

    @Test
    fun theScriptEndsAsItBeganTwiceInARow() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = stage()

            repeat(2) {
                var pulledOut = false
                var emptied = false
                val done = runOnIdle { stage.tour() }
                waitUntil(timeoutMillis = Wait) {
                    if (stage.field.plug.place == PlugPlace.Held) pulledOut = true
                    if (stage.value.isEmpty()) emptied = true
                    done()
                }
                waitForIdle()

                assertTrue(pulledOut, "the plug was not dragged")
                assertTrue(emptied, "the search was not cleared")
                assertEquals(SearchAtFirst, stage.value)
                assertEquals(PlugPlace.Seated, stage.field.plug.place)
                assertEquals(0f, stage.field.plug.level)
                assertTrue(stage.demo.replay)
            }
        }

    @Test
    fun aTouchTakesOver() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = stage()
            // A clock left running would see the whole drag out before the touch went in.
            mainClock.autoAdvance = false
            val done = runOnIdle { stage.tour() }
            mainClock.advanceTimeUntil(Wait) { stage.field.plug.place == PlugPlace.Held }

            onNodeWithTag("stage").performTouchInput {
                down(Offset(30f, 600f))
                up()
            }
            mainClock.autoAdvance = true
            waitUntil(timeoutMillis = Wait) { done() }
            waitForIdle()

            assertFalse(stage.demo.replay)
            assertTrue(stage.field.plug.place != PlugPlace.Held, "the finger was left on the plug")
        }

    @Test
    fun theCountFollowsTheSearchAndUndoBringsItBack() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = stage()
            onNodeWithText("4 colors").assertIsDisplayed()
            onNodeWithText("Undo").assert(hidden)

            onNodeWithTag("plug").performClick()
            onNodeWithText("All 18 colors").assertIsDisplayed()
            onNodeWithText("Undo").assertIsDisplayed()
            assertTrue(onNodeWithText("Undo").getBoundsInRoot().height >= 48.dp)
            onNodeWithText("Undo").performClick()
            waitForIdle()
            assertEquals(SearchAtFirst, stage.value)
            onNodeWithText("4 colors").assertIsDisplayed()
            onNodeWithText("Undo").assert(hidden)

            onNodeWithTag("search").performTextReplacement("zzz")
            onNodeWithText("0 colors").assertIsDisplayed()
            onNodeWithText("No color by that name").assertIsDisplayed()
            onNodeWithTag("search").performTextReplacement("plum")
            onNodeWithText("1 color").assertIsDisplayed()
        }

    private fun nothingFound(width: Dp, height: Dp, fontScale: Float) =
        runComposeUiTest(testTimeout = SlowUiTest) {
            stage(width, height, fontScale)
            onNodeWithTag("search").performTextReplacement("zzz")
            waitForIdle()

            val line = onNodeWithText("No color by that name").assertIsDisplayed()
            val layouts = mutableListOf<TextLayoutResult>()
            line.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val tall = layouts.single().let { it.multiParagraph.height }
            assertTrue(tall >= 15f * fontScale, "$tall")
            assertTrue(
                line.getBoundsInRoot().height.value >= tall - 1f,
                "${line.getBoundsInRoot().height} shown of $tall",
            )
        }

    @Test fun theNothingFoundLineShowsWhole() = nothingFound(360.dp, 700.dp, fontScale = 1f)

    @Test
    fun theNothingFoundLineShowsWholeAtTwiceTheTextSize() =
        nothingFound(320.dp, 700.dp, fontScale = 2f)

    @Test
    fun aNameTooLongForItsCardTakesTwoLines() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            stage(411.dp, 900.dp, fontScale = 2f)

            val layouts = mutableListOf<TextLayoutResult>()
            onNodeWithText("Sea Glass Pale").performSemanticsAction(
                SemanticsActions.GetTextLayoutResult,
            ) {
                it(layouts)
            }

            val name = layouts.single()
            assertEquals(2, name.lineCount)
            assertFalse(name.isLineEllipsized(1), "the name is cut")
        }

    @OptIn(InternalComposeTracingApi::class)
    @Test
    fun theTapsFrameComposesNothing() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = stage()
            val ran = mutableListOf<String>()
            var watching = false
            // The compiler's trace markers name each composable as it runs.
            Composer.setTracer(
                object : CompositionTracer {
                    override fun traceEventStart(
                        key: Int,
                        dirty1: Int,
                        dirty2: Int,
                        info: String,
                    ) {
                        if (watching) ran += info
                    }

                    override fun traceEventEnd() = Unit

                    override fun isTraceInProgress() = watching
                },
            )
            try {
                for (what in listOf("tap", "back", "type")) {
                    ran.clear()
                    watching = true
                    when (what) {
                        "type" -> onNodeWithTag("search").performTextReplacement("plum")
                        else -> runOnIdle { stage.field.plug.toggle() }
                    }
                    waitForIdle()
                    watching = false
                    assertEquals(
                        emptyList(),
                        ran.filter { it.startsWith("dev.dimvlachos") }.distinct(),
                        "composed on a $what",
                    )
                }
            } finally {
                Composer.setTracer(null)
            }
        }

    @Test
    fun theLastCardScrollsClearOfWhatLiesOverTheFoot() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val foot = 48
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f)) {
                    Box(Modifier.size(360.dp, 500.dp)) {
                        PaintResults(
                            remember { mutableStateOf(PaintColors.all.indices.toList()) },
                            SinkPlugColors.Light,
                            reducedMotion = true,
                        ) {
                            foot
                        }
                    }
                }
            }
            val last = onNodeWithText(PaintColors.all.last().name)

            assertEquals(500.dp, onNodeWithTag("cards").getBoundsInRoot().bottom)
            onNodeWithTag("cards").performTouchInput {
                repeat(20) { swipeUp(startY = 480f, endY = 20f, durationMillis = 50) }
            }
            waitForIdle()

            last.assertIsDisplayed()
            assertTrue(last.getUnclippedBoundsInRoot().bottom <= (500 - foot - 28).dp)
            assertTrue(last.getUnclippedBoundsInRoot().bottom >= (500 - foot - 80).dp)
        }

    private fun fits(width: Dp, height: Dp, fontScale: Float = 2f) =
        runComposeUiTest(testTimeout = SlowUiTest) {
            stage(width, height, fontScale)
            onNodeWithTag("plug").performClick()
            waitForIdle()

            val screen = onRoot().getBoundsInRoot()
            val field = onNodeWithTag("search").assertIsDisplayed().getBoundsInRoot()
            val count = onNodeWithText("All 18 colors").assertIsDisplayed().getBoundsInRoot()
            val undo = onNodeWithText("Undo").assertIsDisplayed().getBoundsInRoot()
            for (bounds in listOf(field, count, undo)) {
                assertTrue(bounds.left >= 0.dp && bounds.right <= screen.right, "$bounds")
                assertTrue(bounds.bottom <= height, "$bounds below $height")
            }
            assertTrue(field.bottom <= count.top, "the count lies on the field")
            assertTrue(count.right <= undo.left, "Undo lies on the count")
        }

    @Test fun itFitsASmallPhoneAtTwiceTheTextSize() = fits(320.dp, 568.dp)

    @Test fun itFitsAShortWideStage() = fits(640.dp, 270.dp)

    @Test
    fun aWideStagePutsTheCardsBesideTheField() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            stage(640.dp, 270.dp)

            val field = onNodeWithTag("search").getBoundsInRoot()
            val cards = onNodeWithTag("cards").getBoundsInRoot()
            assertTrue(cards.left >= field.right, "$cards under $field")
            onNodeWithText("Paint colors").assertIsDisplayed()
        }

    @Test
    fun theTitleMakesWayForTheField() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            stage(640.dp, 150.dp)

            onNodeWithText("Paint colors").assertIsNotDisplayed()
            val field = onNodeWithTag("search").assertIsDisplayed().getBoundsInRoot()
            assertTrue(field.bottom <= 150.dp, "$field")
        }
}
