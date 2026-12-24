package dev.dimvlachos.lab.pianorolldemo.presentation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.platform.speech.VoicePcm
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.components.pianoroll.PianoRollKept
import dev.dimvlachos.lab.core.presentation.components.pianoroll.PianoRollMode
import dev.dimvlachos.lab.core.presentation.components.pianoroll.PianoRollState
import dev.dimvlachos.lab.core.presentation.components.pianoroll.RollScore
import dev.dimvlachos.lab.core.presentation.components.pianoroll.SpokenRoll
import dev.dimvlachos.lab.pianorolldemo.PianoRollArticle
import dev.dimvlachos.lab.pianorolldemo.PianoRollDemos
import dev.dimvlachos.lab.pianorolldemo.presentation.components.PianoRollDemo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalTestApi::class)
class PianoRollDemoUiTest {
    private val script = PianoRollDemos.all.single().script

    private fun newRoll() = PianoRollState(RollScore.estimated(PianoRollArticle.Paragraphs))

    private fun ComposeUiTest.demo(
        state: DemoState,
        roll: PianoRollState,
        kept: PianoRollKept = PianoRollKept(),
    ): CoroutineScope {
        mainClock.autoAdvance = false
        lateinit var scope: CoroutineScope
        setContent {
            scope = rememberCoroutineScope()
            Box(Modifier.size(400.dp, 700.dp)) {
                PianoRollDemo(state, roll, reducedMotion = false, kept = kept)
            }
        }
        mainClock.advanceTimeBy(200)
        return scope
    }

    private fun ComposeUiTest.advanceUntil(what: String, done: () -> Boolean) {
        var waited = 0L
        while (!done()) {
            check(waited < 40_000) { "$what never happened" }
            mainClock.advanceTimeBy(100)
            waited += 100
        }
    }

    @Test
    fun theTourRewindsPausesPlaysOnAndEndsInTheArticle() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = DemoState(replay = true)
            val roll = newRoll()
            val scope = demo(state, roll)
            val tour = scope.launch { script.play(state) }
            advanceUntil("the roll opening") { roll.mode == PianoRollMode.Roll }
            advanceUntil("the hand taking the paper") { roll.held }
            val from = roll.pos
            advanceUntil("the pull back") { roll.pos < from - 1.5f }
            advanceUntil("the pause") { !roll.playing }
            assertTrue(state.replay)
            advanceUntil("playing on") { roll.playing }
            assertEquals(PianoRollMode.Roll, roll.mode)
            advanceUntil("the end of the tour") { tour.isCompleted }
            assertEquals(PianoRollMode.Article, roll.mode)
            assertTrue(roll.resumed)
            assertFalse(roll.held)
            assertTrue(state.replay)
        }

    @Test
    fun aTouchCancelsTheTourWithNothingHeld() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = DemoState(replay = true)
            val roll = newRoll()
            val scope = demo(state, roll)
            val tour = scope.launch { script.play(state) }
            advanceUntil("the hand taking the paper") { roll.held }
            onNodeWithTag("pianoroll.canvas").performTouchInput {
                down(Offset(200.dp.toPx(), 300.dp.toPx()))
                up()
            }
            mainClock.advanceTimeBy(500)
            assertFalse(state.replay)
            assertFalse(roll.held)
            advanceUntil("the end of the script") { tour.isCompleted }
            assertEquals(PianoRollMode.Roll, roll.mode)
        }

    @Test
    fun aSecondRunStartsFromTheTop() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = DemoState(replay = true)
            val roll = newRoll()
            val scope = demo(state, roll)
            val first = scope.launch { script.play(state) }
            advanceUntil("the end of the first run") { first.isCompleted }
            assertTrue(roll.resumed)

            val second = scope.launch { script.play(state) }
            mainClock.advanceTimeBy(2_000)
            assertTrue(roll.atStart)
            onNodeWithContentDescription("Listen to this article").assertExists()
            advanceUntil("the end of the second run") { second.isCompleted }
            assertEquals(PianoRollMode.Article, roll.mode)
            assertTrue(roll.resumed)
        }

    @Test
    fun aRecordedRunOpensAtTheTopAndEndsInTheArticle() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = DemoState(recording = true)
            val roll = newRoll()
            val scope = demo(state, roll)
            val first = scope.launch { script.play(state) }
            advanceUntil("the end of the first run") { first.isCompleted }
            assertTrue(roll.atStart)

            val second = scope.launch { script.play(state) }
            advanceUntil("the end of the second run") { second.isCompleted }
            assertTrue(roll.resumed)
        }

    @Test
    fun aRollPutToRestMidTourEndsTheTour() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = DemoState(replay = true)
            val roll = newRoll()
            val scope = demo(state, roll)
            val tour = scope.launch { script.play(state) }
            advanceUntil("the roll opening") {
                roll.mode == PianoRollMode.Roll && roll.m == 1f
            }
            runOnUiThread { roll.leave() }
            mainClock.advanceTimeBy(100)
            assertFalse(state.replay)
            advanceUntil("the end of the script") { tour.isCompleted }
            assertEquals(PianoRollMode.Roll, roll.mode)
            assertFalse(roll.playing)
            assertFalse(roll.held)
        }

    private fun keptVoice(): PianoRollKept {
        val score = RollScore.estimated(PianoRollArticle.Paragraphs)
        return PianoRollKept().apply {
            voice = SpokenRoll(score, VoicePcm(1000, ShortArray(1000)), 0)
        }
    }

    private fun ComposeUiTest.listen() {
        onNodeWithContentDescription("Listen to this article")
            .performSemanticsAction(SemanticsActions.OnClick)
        mainClock.advanceTimeBy(500)
    }

    @Test
    fun watchingTakesTheKeptVoice() = runComposeUiTest {
        val roll = newRoll()
        val kept = keptVoice()
        demo(DemoState(replay = true), roll, kept)
        listen()
        assertSame(kept.voice?.score, roll.score)
        onNodeWithText("Device voice").assertExists()
    }

    @Test
    fun recordingKeepsToTheEstimatedScore() = runComposeUiTest {
        val roll = newRoll()
        val estimated = roll.score
        demo(DemoState(recording = true), roll, keptVoice())
        listen()
        assertSame(estimated, roll.score)
        onNodeWithText("Notes").assertExists()
    }
}
