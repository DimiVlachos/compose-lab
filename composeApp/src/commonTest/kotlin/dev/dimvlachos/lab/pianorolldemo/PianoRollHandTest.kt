package dev.dimvlachos.lab.pianorolldemo

import androidx.compose.runtime.BroadcastFrameClock
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.components.pianoroll.PianoRollState
import dev.dimvlachos.lab.core.presentation.components.pianoroll.RollScore
import dev.dimvlachos.lab.core.presentation.components.pianoroll.RollStage
import dev.dimvlachos.lab.core.presentation.components.pianoroll.testLayout
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class PianoRollHandTest {
    private fun playingRoll() =
        PianoRollState(RollScore.estimated(PianoRollArticle.Paragraphs)).apply {
            layout(testLayout(RollStage(427f, 844f), score))
            listen()
            repeat(120) { step(.1f) }
        }

    @Test fun aRewindStoppedOnAnyFrameLeavesNoPressDown() = stopsClean(PianoRollDemos.Rewind)

    @Test fun aPauseStoppedOnAnyFrameLeavesNoPressDown() = stopsClean(PianoRollDemos.Pause)

    private fun stopsClean(control: String) = runTest {
        var pressed = false
        // Past the frame the hand lands on the paper.
        for (stopAt in 1..120) {
            val roll = playingRoll()
            val hand = PianoRollHand(roll, DemoState(replay = true))
            val clock = BroadcastFrameClock()
            var frame = 0L
            fun next() {
                clock.sendFrame(frame++ * 16_000_000)
                advanceTimeBy(16)
                runCurrent()
            }
            val tour = launch(clock) { hand.play(control) }
            runCurrent()
            repeat(stopAt) { next() }
            pressed = pressed || roll.held
            hand.stop()
            repeat(40) { next() }
            tour.cancel()
            assertFalse(roll.held, "stopped after $stopAt frames")
        }
        assertTrue(pressed, "the hand never reached the paper")
    }
}
