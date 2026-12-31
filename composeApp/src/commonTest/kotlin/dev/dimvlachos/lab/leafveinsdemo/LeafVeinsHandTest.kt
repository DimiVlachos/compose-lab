package dev.dimvlachos.lab.leafveinsdemo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundLoop
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.components.leafveins.LeafGrip
import dev.dimvlachos.lab.core.presentation.components.leafveins.LeafStageTag
import dev.dimvlachos.lab.core.presentation.components.leafveins.LeafVeinsKept
import dev.dimvlachos.lab.core.presentation.components.leafveins.LeafVeinsState
import dev.dimvlachos.lab.core.presentation.components.leafveins.leafReadAtFirst
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.leafveinsdemo.presentation.components.LeafVeinsDemo
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalTestApi::class)
class LeafVeinsHandTest {
    private val script = LeafVeinsDemos.all.single().script

    private class Heard : SoundPlayer {
        val played = mutableListOf<Pair<Sound, Float>>()
        val volumes = mutableMapOf<Sound, Float>()
        var loudest = 0f

        override fun play(sound: Sound, volume: Float, rate: Float) {
            played += sound to rate
        }

        override fun loop(sound: Sound, volume: Float): SoundLoop =
            object : SoundLoop {
                override fun setVolume(volume: Float) {
                    volumes[sound] = volume
                    if (volume > loudest) loudest = volume
                }

                override fun stop() {
                    volumes.remove(sound)
                }
            }
    }

    private fun ComposeUiTest.demo(
        state: DemoState,
        leaf: LeafVeinsState,
        heard: Heard = Heard(),
    ): CoroutineScope {
        mainClock.autoAdvance = false
        lateinit var scope: CoroutineScope
        setContent {
            scope = rememberCoroutineScope()
            CompositionLocalProvider(
                LocalPixelShaders provides false,
                LocalDensity provides Density(1f),
            ) {
                LabTheme(darkTheme = false) {
                    Box(Modifier.size(400.dp, 760.dp)) {
                        LeafVeinsDemo(
                            state,
                            reducedMotion = false,
                            kept = LeafVeinsKept(),
                            sounds = heard,
                            painting = EmptyCoroutineContext,
                            leaf = leaf,
                        )
                    }
                }
            }
        }
        mainClock.advanceTimeBy(500)
        return scope
    }

    private fun ComposeUiTest.advanceUntil(what: String, done: () -> Boolean) {
        var waited = 0L
        while (!done()) {
            check(waited < 20_000) { "$what never happened" }
            mainClock.advanceTimeBy(50)
            waited += 50
        }
    }

    @Test
    fun theTourPinchesVisitsFourVeinsOpensTheFourthAndEndsAtTheTop() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = DemoState(replay = true)
            val leaf = LeafVeinsState()
            val heard = Heard()
            val scope = demo(state, leaf, heard)
            val tour = scope.launch { script.play(state) }
            advanceUntil("the pinch") { leaf.grip == LeafGrip.Pinch }
            advanceUntil("the outline") { leaf.p == 1f }
            advanceUntil("the slide") { leaf.grip == LeafGrip.Slide }
            advanceUntil("the fourth vein") { leaf.pointed == 3 }
            advanceUntil("the article at the fourth section") { leaf.p == 0f }
            assertTrue(leaf.scroll > 0f)
            advanceUntil("the button taken") { leaf.grip == LeafGrip.Pill }
            advanceUntil("the drag up") { leaf.p > .6f }
            advanceUntil("the drag back down") { leaf.p == 0f }
            advanceUntil("the end of the tour") { tour.isCompleted }
            assertEquals(0f, leaf.scroll)
            assertEquals(LeafGrip.None, leaf.grip)
            assertContentEquals(leafReadAtFirst(), leaf.read)
            assertTrue(state.replay)

            fun rates(sound: Sound) = heard.played.filter { it.first == sound }.map { it.second }
            val pitches = listOf(659f, 587f, 494f, 440f).map { it / 440f }
            assertEquals(pitches, rates(Sound.LeafVeinsVein))
            assertEquals(listOf(1f), rates(Sound.LeafVeinsOpen))
            assertEquals(1, rates(Sound.LeafVeinsLand).size)
            assertTrue(heard.loudest > .1f, "no rustle")
            assertEquals(0f, heard.volumes[Sound.LeafVeinsRustleBright])
            assertEquals(0f, heard.volumes[Sound.LeafVeinsRustleDull])
        }

    @Test
    fun aTouchStopsTheTourWithNoFingerLeftDown() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = DemoState(replay = true)
            val leaf = LeafVeinsState()
            val scope = demo(state, leaf)
            val tour = scope.launch { script.play(state) }
            advanceUntil("the pinch") { leaf.grip == LeafGrip.Pinch && leaf.p > .2f }
            onNodeWithTag(LeafStageTag).performTouchInput {
                down(Offset(200f, 100f))
                up()
            }
            mainClock.advanceTimeBy(200)
            assertFalse(state.replay)
            assertEquals(LeafGrip.None, leaf.grip)
            advanceUntil("the end of the script") { tour.isCompleted }
            mainClock.advanceTimeBy(3_000)
            assertEquals(LeafGrip.None, leaf.grip)
            assertTrue(leaf.p == 0f || leaf.p == 1f, "left at ${leaf.p}")
        }
}
