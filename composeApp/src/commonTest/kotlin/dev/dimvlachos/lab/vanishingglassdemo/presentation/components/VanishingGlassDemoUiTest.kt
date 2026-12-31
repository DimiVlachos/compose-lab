@file:OptIn(ExperimentalTestApi::class)

package dev.dimvlachos.lab.vanishingglassdemo.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundLoop
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.components.vanishingglass.GlassStage
import dev.dimvlachos.lab.core.presentation.components.vanishingglass.VanishingGlassEraser
import dev.dimvlachos.lab.core.presentation.components.vanishingglass.VanishingGlassState
import dev.dimvlachos.lab.core.presentation.components.vanishingglass.loadVanishingGlassImages
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.vanishingglassdemo.VanishingGlassDemos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

private class Heard : SoundPlayer {
    val played = mutableListOf<Sound>()
    var loops = 0
    var looping = 0

    override fun play(sound: Sound, volume: Float, rate: Float) {
        played += sound
    }

    override fun loop(sound: Sound, volume: Float): SoundLoop {
        loops++
        looping++
        return object : SoundLoop {
            override fun setVolume(volume: Float) = Unit

            override fun stop() {
                looping--
            }
        }
    }
}

class VanishingGlassDemoUiTest {
    private fun ComposeUiTest.advanceUntil(what: String, most: Long = 20_000, done: () -> Boolean) {
        var waited = 0L
        while (!done()) {
            assertTrue(waited < most, "waited $most ms for $what")
            mainClock.advanceTimeByFrame()
            waited += 16
        }
    }

    @Test
    fun theScriptEndsAsThePhotoWasTakenTwiceInARow() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            mainClock.autoAdvance = false
            val glass = VanishingGlassState().apply { show(loadVanishingGlassImages()) }
            val state = DemoState(replay = true)
            val heard = Heard()
            var runs = 0
            setContent {
                LabTheme {
                    Box(Modifier.size(427.dp, 760.dp)) { VanishingGlassDemo(state, glass, heard) }
                    LaunchedEffect(Unit) {
                        repeat(2) {
                            VanishingGlassDemos.all.single().script.play(state)
                            runs++
                        }
                    }
                }
            }

            for (run in 0..1) {
                advanceUntil("run $run: the passer-by to go") { glass.stage(0) == GlassStage.Gone }
                advanceUntil("run $run: the script to end") { runs > run }
                assertTrue(glass.asShot, "run $run")
            }

            val once =
                listOf(
                    Sound.VanishingGlassDrain,
                    Sound.VanishingGlassGone,
                    Sound.VanishingGlassColor,
                )
            assertEquals(once + once, heard.played)
            assertTrue(heard.loops > 0, "the oil was never heard")
            assertEquals(0, heard.looping)
        }

    @Test
    fun theToursFingerIsDrawnWhereItActs() {
        for ((width, height) in listOf(427.dp to 760.dp, 720.dp to 320.dp)) {
            runComposeUiTest {
                val glass = VanishingGlassState().apply { show(loadVanishingGlassImages()) }
                setContent {
                    LabTheme {
                        Box(Modifier.padding(start = 11.dp, top = 23.dp)) {
                            Box(Modifier.size(width, height).testTag("demo")) {
                                VanishingGlassDemo(DemoState(), glass, Heard())
                            }
                        }
                    }
                }
                waitForIdle()
                val demo = onNodeWithTag("demo").getUnclippedBoundsInRoot()
                val photo = onNodeWithTag("vg-photo").getUnclippedBoundsInRoot()

                for (at in listOf(Offset.Zero, Offset(glass.photoWidth, glass.photoHeight))) {
                    // The hand acts from the photo's corner, its fingertip is drawn from the
                    // demo's.
                    val drawn = glass.photoAt + at
                    assertEquals(photo.left.value + at.x, demo.left.value + drawn.x, .5f, "$width")
                    assertEquals(photo.top.value + at.y, demo.top.value + drawn.y, .5f, "$width")
                }
            }
        }
    }

    @Test
    fun aTouchStopsTheScript() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            mainClock.autoAdvance = false
            val glass = VanishingGlassState().apply { show(loadVanishingGlassImages()) }
            val state = DemoState(replay = true)
            setContent {
                LabTheme {
                    Box(Modifier.size(427.dp, 760.dp)) { VanishingGlassDemo(state, glass, Heard()) }
                    LaunchedEffect(Unit) { VanishingGlassDemos.all.single().script.play(state) }
                }
            }
            advanceUntil("the circle to be under way") { glass.loop.size > 20 }

            onNodeWithTag("vg-photo").performTouchInput {
                down(Offset(width * .15f, height * .1f))
                up()
            }
            assertFalse(state.replay)
            mainClock.advanceTimeBy(12_000)

            assertTrue(glass.loop.isEmpty())
            assertTrue(glass.asShot)
        }

    @Test
    fun watchKeepsThePicturesAndLeavingReleasesThem() = runComposeUiTest {
        var run by mutableIntStateOf(0)
        var open by mutableStateOf(true)
        var latest: VanishingGlassState? = null
        setContent {
            LabTheme {
                if (open) {
                    key(run) {
                        val glass = rememberVanishingGlass()
                        SideEffect { latest = glass }
                        Box(Modifier.size(427.dp, 760.dp)) { VanishingGlassEraser(glass) }
                    }
                }
            }
        }
        waitUntil(timeoutMillis = 30_000) { latest?.ready == true }
        val first = latest!!
        val images = first.images

        repeat(2) {
            run++
            waitForIdle()
            assertSame(first, latest)
            assertSame(images, latest?.images)
        }

        open = false
        waitForIdle()
        open = true
        waitForIdle()
        assertNotSame(first, latest)
    }
}
