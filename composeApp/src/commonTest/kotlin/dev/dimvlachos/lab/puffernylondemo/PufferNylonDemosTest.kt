@file:OptIn(ExperimentalCoroutinesApi::class, ExperimentalTestApi::class)

package dev.dimvlachos.lab.puffernylondemo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.demo.FakeController
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundLoop
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.components.puffernylon.PufferControl
import dev.dimvlachos.lab.core.presentation.components.puffernylon.PufferJacket
import dev.dimvlachos.lab.core.presentation.components.puffernylon.PufferTouched
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.puffernylondemo.presentation.components.PufferNylonDemo
import dev.dimvlachos.lab.puffernylondemo.presentation.components.PufferNylonRoom
import dev.dimvlachos.lab.puffernylondemo.presentation.components.rememberKeptRoom
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

private const val Wait = 120_000L
private const val Stage = "stage"

class PufferNylonDemosTest {
    private val demo = PufferNylonDemos.all.single()

    @Test
    fun itIsOneTallDemo() {
        assertEquals("puffernylon.player", demo.id)
        assertTrue(demo.tall)
        assertEquals(
            setOf(DemoTag.Gesture, DemoTag.Physics, DemoTag.Motion, DemoTag.Canvas),
            demo.tags,
        )
    }

    @Test
    fun theScriptPlaysTheTour() = runTest {
        val controller = FakeController { testScheduler.currentTime }
        demo.script.play(controller)
        assertEquals(listOf("tapControl(tour)"), controller.calls.map { it.second })
    }

    @Test
    fun theClipIsNoLongerThan20Seconds() {
        assertTrue(demo.script.nominalDuration <= 20.seconds, "${demo.script.nominalDuration}")
    }

    private class Owner : LifecycleOwner {
        override val lifecycle =
            LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    private class Recorder : SoundPlayer {
        val played = mutableListOf<Sound>()

        override fun play(sound: Sound, volume: Float, rate: Float) {
            played += sound
        }

        override fun loop(sound: Sound, volume: Float): SoundLoop = SilentSoundPlayer.loop(sound)
    }

    private class Shown {
        val demo = DemoState(replay = true)
        val owner = Owner()
        val room =
            PufferNylonRoom(
                PufferJacket(Dispatchers.Unconfined) { maps, scope ->
                    PufferTouched(maps, scope, nanos = { 0L })
                },
            )
        val sounds = Recorder()
        lateinit var scope: CoroutineScope

        // The script's own call; true once the hand is done with it.
        fun tour(): () -> Boolean {
            val job = scope.launch { demo.tapControl(PufferNylonDemos.Tour) }
            return { job.isCompleted }
        }
    }

    private fun ComposeUiTest.stage(width: Int = 411, height: Int = 891): Shown {
        registerComposeGraphics()
        val shown = Shown()
        setContent {
            shown.scope = rememberCoroutineScope()
            CompositionLocalProvider(
                LocalDensity provides Density(1f),
                LocalLifecycleOwner provides shown.owner,
            ) {
                LabTheme(darkTheme = false) {
                    Box(Modifier.requiredSize(width.dp, height.dp).testTag(Stage)) {
                        PufferNylonDemo(shown.demo, shown.room, shown.sounds)
                    }
                }
            }
        }
        waitForIdle()
        return shown
    }

    private fun ComposeUiTest.playsThrough(shown: Shown) {
        val player = shown.room.state
        var played = false
        var loudest = 0f
        var swiped = false
        shown.sounds.played.clear()
        val done = runOnIdle { shown.tour() }
        waitUntil(timeoutMillis = Wait) {
            played = played || player.playing
            loudest = max(loudest, player.volume)
            swiped = swiped || (player.held && player.holding == null)
            done()
        }
        waitForIdle()

        assertTrue(played, "the tour never played")
        assertTrue(loudest > .9f, "the volume only reached $loudest")
        assertTrue(swiped, "the tour never swiped the cover")
        assertTrue(shown.demo.replay, "the hand gave up")
        assertEquals(false, player.playing)
        assertEquals(0, player.song)
        assertEquals(71f, player.position)
        assertEquals(.5f, player.volume)
        assertFalse(player.liked)
        assertFalse(player.held)
        for (sound in
            listOf(
                Sound.PufferPress,
                Sound.PufferRefill,
                Sound.PufferRustle,
                Sound.PufferNoteLow,
                Sound.PufferNoteHigh,
            )) {
            assertTrue(sound in shown.sounds.played, "$sound was not played")
        }
    }

    @Test
    fun theTourPlaysAndEndsAsItBeganTwiceInARow() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = stage()
            repeat(2) { playsThrough(shown) }

            val heard = shown.sounds.played.size
            mainClock.advanceTimeBy(3000)
            waitForIdle()
            assertEquals(heard, shown.sounds.played.size, "something sounds after the tour")
        }

    @Test
    fun itPlaysOnAWideStageToo() =
        runComposeUiTest(testTimeout = SlowUiTest) { playsThrough(stage(640, 270)) }

    @Test
    fun watchTurnsItBackToHowItOpensFirst() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = stage()
            val player = shown.room.state
            runOnIdle {
                val pattern = checkNotNull(shown.room.jacket.wanted).pattern
                player.activate(PufferControl.Next, pattern)
                player.activate(PufferControl.Like, pattern)
                player.turnVolume(1f)
            }
            waitForIdle()

            playsThrough(shown)
        }

    @Test
    fun aTouchStopsItWithNoPressLeft() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = stage()
            val player = shown.room.state
            // A clock left running would see the whole drag out before the touch went in.
            mainClock.autoAdvance = false
            val done = runOnIdle { shown.tour() }
            mainClock.advanceTimeUntil(Wait) { player.volume > .7f }

            onNodeWithTag(Stage).performTouchInput {
                down(Offset(8f, 8f))
                up()
            }
            mainClock.advanceTimeUntil(Wait) { done() }
            val volume = player.volume
            mainClock.advanceTimeBy(2000)

            assertFalse(shown.demo.replay)
            assertFalse(player.held, "a press was left")
            assertTrue(player.playing, "what the tour did stays")
            assertEquals(volume, player.volume)
        }

    @Test
    fun outOfTheAppItStopsWithoutASound() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = stage()
            val player = shown.room.state
            mainClock.autoAdvance = false
            val done = runOnIdle { shown.tour() }
            mainClock.advanceTimeUntil(Wait) { player.held && player.playing }
            mainClock.advanceTimeByFrame()
            shown.sounds.played.clear()

            runOnIdle { shown.owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE) }
            mainClock.advanceTimeUntil(Wait) { done() }
            mainClock.advanceTimeBy(2000)

            assertFalse(shown.demo.replay)
            assertFalse(player.held, "a press was left")
            assertEquals(emptyList(), shown.sounds.played)
        }

    @Test
    fun watchKeepsTheSameOpenJacketAndLeavingClosesIt() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            registerComposeGraphics()
            var run by mutableIntStateOf(0)
            var present by mutableStateOf(true)
            lateinit var room: PufferNylonRoom
            setContent { if (present) key(run) { room = rememberKeptRoom() } }
            val first = runOnIdle { room }
            runOnIdle { first.jacket.fit(320f, 480f, 1f, dark = false, song = 0, volume = .5f) }

            repeat(2) {
                run++
                waitForIdle()
                assertSame(first, room)
                assertNotNull(first.jacket.wanted, "the jacket was closed")
            }

            present = false
            waitForIdle()
            assertNull(first.jacket.wanted, "the jacket is still open")

            present = true
            waitForIdle()
            assertNotSame(first, room)
        }
}
