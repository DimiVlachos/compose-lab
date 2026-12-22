package dev.dimvlachos.lab.stereocarddemo.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.components.stereocard.StereoCardState
import dev.dimvlachos.lab.core.presentation.components.stereocard.StereoPlaces
import dev.dimvlachos.lab.stereocarddemo.StereoCardDemos
import dev.dimvlachos.lab.stereocarddemo.StereoCardHand
import dev.dimvlachos.lab.stereocarddemo.StereoCardPhotos
import kotlin.math.max
import kotlin.math.min
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val Portrait = DpSize(411.dp, 760.dp)
private val Landscape = DpSize(760.dp, 411.dp)

@OptIn(ExperimentalTestApi::class)
class StereoCardDemoUiTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private class Host(start: DpSize, recording: Boolean) {
        val demo = DemoState(recording = recording, replay = !recording)
        val cards = StereoCardState(StereoCardPhotos.all)
        val places = StereoPlaces()
        val hand = StereoCardHand(cards, places)
        var size by mutableStateOf(start)
        lateinit var script: Job

        val card
            get() = cards.items[0]

        val locked
            get() = card.u == cards.geometry!!.u
    }

    private fun playing(
        size: DpSize = Portrait,
        recording: Boolean = false,
        block: ComposeUiTest.(Host) -> Unit,
    ) = runComposeUiTest {
        mainClock.autoAdvance = false
        val host = Host(size, recording)
        setContent {
            val scope = rememberCoroutineScope()
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                Box(Modifier.requiredSize(host.size.width, host.size.height)) {
                    StereoCardDemo(host.demo, host.cards, host.places, host.hand)
                }
            }
            if (!::playStarted.isInitialized) {
                playStarted = Unit
                host.script = scope.launch { StereoCardDemos.all.single().script.play(host.demo) }
            }
        }
        block(host)
    }

    private lateinit var playStarted: Unit

    private fun ComposeUiTest.advanceUntil(what: String, most: Long = 30_000, done: () -> Boolean) {
        var waited = 0L
        while (!done()) {
            assertTrue(waited < most, "waited $most ms for $what")
            mainClock.advanceTimeByFrame()
            waited += 16
        }
    }

    @Test
    fun theScriptLocksLooksKeepsAndHandsBothPhotosBack() = playing { host ->
        advanceUntil("the lock") { host.places.ready && host.locked }
        assertFalse(host.places.tilting, "tilt is on while the script plays")

        var left = 0f
        var right = 0f
        advanceUntil("the row") {
            left = min(left, host.card.v)
            right = max(right, host.card.v)
            host.card.kept
        }
        assertTrue(right > .5f && left < -.5f, "looked from $left to $right")
        assertEquals(46, host.cards.freed)

        advanceUntil("the script's end") { host.script.isCompleted }
        // The last of the spring is too small to see by now.
        assertTrue(host.card.u < 1f, "u ${host.card.u}")
        assertFalse(host.card.kept)
        assertEquals(0, host.cards.openIndex)
        assertEquals(0, host.cards.freed)
        advanceUntil("the card to come to rest") { host.cards.settled }
        assertEquals(0f, host.card.u)

        host.demo.endReplay()
        host.cards.merge()
        advanceUntil("the sensor to start") { host.places.tilting }
    }

    @Test
    fun aTouchInMidSlideCancelsItCleanly() = playing { host ->
        advanceUntil("the slide") { host.card.mode != null && host.card.u > 30f }

        onRoot().performTouchInput {
            down(Offset(center.x, 4f))
            up()
        }
        mainClock.advanceTimeByFrame()
        assertEquals(null, host.card.mode)
        assertFalse(host.demo.replay)

        advanceUntil("the script's end") { host.script.isCompleted }
        assertTrue(host.cards.settled)
        assertTrue(host.card.u == 0f || host.locked, "stuck at ${host.card.u}")
        assertFalse(host.card.kept)
        assertEquals(0, host.cards.freed)
    }

    private fun ComposeUiTest.turnInMidSlide(host: Host, to: DpSize) {
        advanceUntil("the slide") { host.card.mode != null && host.card.u > 30f }
        assertTrue(host.hand.shown > 0f)

        host.size = to
        advanceUntil("the new size") { host.places.stage.width == to.width.value }
        repeat(3) { mainClock.advanceTimeByFrame() }
    }

    private fun ComposeUiTest.assertTourOver(host: Host) {
        assertFalse(host.demo.replay, "the tour goes on")
        assertEquals(0f, host.hand.shown)

        advanceUntil("the script's end") { host.script.isCompleted }
        assertEquals(0f, host.hand.shown)
        assertTrue(host.cards.settled)
        assertTrue(host.card.u == 0f || host.locked, "stuck at ${host.card.u}")
        assertFalse(host.card.kept)
        assertEquals(0, host.cards.freed)
    }

    @Test
    fun aTurnInMidSlideEndsTheTour() = playing { host ->
        turnInMidSlide(host, Landscape)

        assertTourOver(host)
    }

    @Test
    fun aTurnThatKeepsTheCardsSizeStillEndsTheTour() =
        playing(size = DpSize(800.dp, 1180.dp)) { host ->
            advanceUntil("the first layout") { host.cards.geometry != null }
            val before = host.cards.geometry

            turnInMidSlide(host, DpSize(1280.dp, 760.dp))

            assertEquals(before, host.cards.geometry)
            assertTourOver(host)
        }

    @Test
    fun aTurnInMidSlideTakesTheFingerOffARecording() =
        playing(recording = true) { host ->
            turnInMidSlide(host, Landscape)

            assertEquals(0f, host.hand.shown)
            mainClock.advanceTimeBy(5_000)
            assertEquals(0f, host.hand.shown)
        }

    // Starting Watch can change the insets, and so the stage, before the script has looked at it.
    @Test
    fun aChangeOfSizeAsTheTourStartsDoesNotEndIt() =
        playing(size = DpSize(390.dp, 620.dp)) { host ->
            advanceUntil("the first layout") { host.cards.geometry != null }
            val before = host.cards.geometry

            host.size = Portrait
            advanceUntil("the row") { host.card.kept }

            assertNotEquals(before, host.cards.geometry)
            assertTrue(host.demo.replay)
        }
}
