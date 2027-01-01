@file:OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)

package dev.dimvlachos.lab.teasteepdemo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundLoop
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.components.teasteep.TeaSteepState
import dev.dimvlachos.lab.core.presentation.components.teasteep.readTeaSteepPictures
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.teasteepdemo.presentation.components.TeaSteepDemo
import dev.dimvlachos.lab.teasteepdemo.presentation.components.rememberTeaSteepPictures
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

private class Heard : SoundPlayer {
    val played = mutableListOf<Sound>()

    override fun play(sound: Sound, volume: Float, rate: Float) {
        played += sound
    }

    override fun loop(sound: Sound, volume: Float): SoundLoop = error("nothing loops")
}

// Under a dp a pixel, so that the tallest stage tested fits the test window.
private const val Dense = .75f

private val Headline = "Fog on Mirror Lake"
private const val Page = "1 of 5"

class TeaSteepDemosTest {
    private val demo = TeaSteepDemos.all.single()

    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    @Test
    fun itIsOneTallDemo() {
        assertEquals("teasteep.warmth", demo.id)
        assertTrue(demo.tall)
        assertEquals(
            setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Motion, DemoTag.Canvas),
            demo.tags,
        )
    }

    @Test
    fun theScriptPullsTheTeaThenSqueezesTheLemon() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(
            listOf("tapControl(pull)", "tapControl(lemon)"),
            controller.calls.map { it.second },
        )
    }

    @Test
    fun theStepsTakeTurns() {
        val steps = demo.script.steps.sortedBy { it.at }
        for ((a, b) in steps.zipWithNext()) {
            assertTrue(a.at + a.lasts <= b.at, "${a.at} + ${a.lasts} runs into ${b.at}")
        }
    }

    private fun ComposeUiTest.advanceUntil(what: String, most: Long = 30_000, done: () -> Boolean) {
        var waited = 0L
        while (!done()) {
            assertTrue(waited < most, "waited $most ms for $what")
            mainClock.advanceTimeByFrame()
            waited += 16
        }
    }

    private fun ComposeUiTest.show(
        state: DemoState,
        tea: TeaSteepState,
        heard: Heard = Heard(),
        width: Int = 411,
        height: Int = 811,
        fontScale: Float = 1f,
        script: Boolean = false,
        ran: () -> Unit = {},
    ) {
        mainClock.autoAdvance = false
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(Dense, fontScale)) {
                LabTheme(darkTheme = false) {
                    Box(Modifier.requiredSize(width.dp, height.dp).testTag("stage")) {
                        TeaSteepDemo(state, tea, null, heard)
                    }
                }
            }
            if (script) {
                LaunchedEffect(Unit) {
                    repeat(2) {
                        demo.script.play(state)
                        ran()
                    }
                }
            }
        }
        mainClock.advanceTimeBy(200)
    }

    @Test
    fun theScriptEndsAtOffTwiceInARow() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val tea = TeaSteepState()
            val heard = Heard()
            var runs = 0
            show(DemoState(replay = true), tea, heard, script = true) { runs++ }

            for (run in 0..1) {
                advanceUntil("run $run: the tea") { tea.warmth >= 30 }
                advanceUntil("run $run: the script to end") { runs > run }
                assertEquals(0, tea.warmth, "run $run")
                assertTrue(tea.settled, "run $run")
            }

            for (sound in listOf(Sound.TeaSteepDip, Sound.TeaSteepSqueeze, Sound.TeaSteepDrop)) {
                assertTrue(heard.played.count { it == sound } >= 2, "$sound: ${heard.played}")
            }
            assertTrue(Sound.TeaSteepDrip in heard.played)
        }

    @Test
    fun aTouchStopsTheScript() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val tea = TeaSteepState()
            val state = DemoState(replay = true)
            show(state, tea, script = true)
            advanceUntil("the finger to pull") { tea.held && tea.warmth > 5 }

            onNodeWithTag("stage").performTouchInput { click(Offset(60f, 450f)) }
            assertFalse(state.replay)
            mainClock.advanceTimeByFrame()
            assertFalse(tea.held)
            val warmth = tea.warmth
            mainClock.advanceTimeBy(30_000)

            assertEquals(warmth, tea.warmth)
        }

    @Test
    fun watchOnAWarmScreenStartsFromOffAndReadsNoPictureAgain() = runComposeUiTest {
        var run by mutableIntStateOf(0)
        var reads = 0
        var seen: Any? = null
        mainClock.autoAdvance = false
        setContent {
            LabTheme(darkTheme = false) {
                key(run) {
                    val pictures = rememberTeaSteepPictures {
                        reads++
                        readTeaSteepPictures()
                    }
                    if (pictures != null) seen = pictures
                    Box(Modifier.requiredSize(360.dp, 640.dp)) {
                        TeaSteepDemo(
                            DemoState(replay = run > 0),
                            pictures = pictures,
                            sounds = Heard(),
                        )
                    }
                }
            }
        }
        fun value() =
            onNodeWithContentDescription("Screen warmth")
                .fetchSemanticsNode()
                .config
                .getOrNull(SemanticsProperties.StateDescription)
        waitUntil(timeoutMillis = 10_000) {
            mainClock.advanceTimeByFrame()
            seen != null
        }
        val first = seen
        onNodeWithContentDescription("Screen warmth").performSemanticsAction(
            SemanticsActions.SetProgress,
        ) {
            it(20f)
        }
        mainClock.advanceTimeBy(500)
        assertEquals("4500K", value())

        run = 1
        mainClock.advanceTimeBy(500)

        assertEquals("Off", value())
        assertEquals(1, reads)
        assertTrue(seen === first)
    }

    private fun ComposeUiTest.assertInside(text: String) {
        val stage = onNodeWithTag("stage").fetchSemanticsNode().boundsInRoot
        val bounds = onNodeWithText(text).fetchSemanticsNode().boundsInRoot
        assertTrue(
            bounds.left >= stage.left - .5f &&
                bounds.right <= stage.right + .5f &&
                bounds.top >= stage.top - .5f &&
                bounds.bottom <= stage.bottom + .5f &&
                bounds.height > 0f,
            "$text at $bounds leaves $stage",
        )
    }

    private fun ComposeUiTest.layoutOf(text: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        onNodeWithText(text).performSemanticsAction(SemanticsActions.GetTextLayoutResult) {
            it(layouts)
        }
        return layouts.single()
    }

    private fun ComposeUiTest.scroller() = onNodeWithText(Headline).fetchSemanticsNode().parent!!

    // How far the article still runs below what shows.
    private fun ComposeUiTest.below(): Float =
        scroller().config[SemanticsProperties.VerticalScrollAxisRange].maxValue()

    @Test
    fun theArticleIsCutBetweenLinesAndNothingElseIsCut() {
        for ((width, height) in listOf(360 to 690, 411 to 811, 411 to 891, 640 to 270)) {
            for (fontScale in listOf(1f, 2f)) {
                runComposeUiTest {
                    show(
                        DemoState(),
                        TeaSteepState(),
                        width = width,
                        height = height,
                        fontScale = fontScale,
                    )
                    mainClock.advanceTimeBy(500)
                    val stage = "$width x $height at $fontScale"

                    assertInside("The Long Porch")
                    assertInside(Page)
                    assertInside("Pull the tea down to warm the screen")
                    val masthead = layoutOf("The Long Porch")
                    assertFalse(masthead.didOverflowHeight, stage)
                    assertTrue(masthead.getLineRight(0) <= masthead.size.width + 1f, stage)
                    assertTrue(
                        onNodeWithText("The Long Porch").fetchSemanticsNode().boundsInRoot.right <=
                            onNodeWithText("Off").fetchSemanticsNode().boundsInRoot.left,
                        "the name runs into the tag on $stage",
                    )
                    val view = scroller().boundsInRoot
                    assertTrue(
                        view.bottom <=
                            onNodeWithText(Page).fetchSemanticsNode().boundsInRoot.top + .5f,
                        "the article runs into the foot on $stage",
                    )
                    if (width == 411 && height == 891 && fontScale == 1f) {
                        assertEquals(0f, below(), "a tall stage holds all of it")
                    }
                    if (height == 270 || fontScale == 2f) {
                        assertTrue(below() > 0f, "nothing to scroll to on $stage")
                    }
                    if (fontScale == 1f) assertNoLineCut(view.bottom, stage)
                }
            }
        }
    }

    private fun ComposeUiTest.assertNoLineCut(edge: Float, stage: String) {
        val article = scroller()
        for (paragraph in article.children.drop(2)) {
            val layouts = mutableListOf<TextLayoutResult>()
            paragraph.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            val layout = layouts.single()
            val top = paragraph.positionInRoot.y
            for (line in 0 until layout.lineCount) {
                val from = top + layout.getLineTop(line)
                val to = top + layout.getLineBottom(line)
                // Line boxes round to a pixel here, which is leading and no letter.
                assertTrue(
                    to <= edge + 1.5f || from >= edge - 1.5f,
                    "a line from $from to $to is cut at $edge on $stage",
                )
            }
        }
    }
}
