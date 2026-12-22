package dev.dimvlachos.lab.secretmirrordemo.presentation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.components.Recreation
import dev.dimvlachos.lab.core.presentation.components.secretmirror.MirrorPlace
import dev.dimvlachos.lab.core.presentation.components.secretmirror.SecretMirrorState
import dev.dimvlachos.lab.secretmirrordemo.SecretMirrorDemos
import dev.dimvlachos.lab.secretmirrordemo.presentation.components.SecretMirrorDemo
import dev.dimvlachos.lab.secretmirrordemo.presentation.components.rememberSecretMirror
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@OptIn(ExperimentalTestApi::class)
class SecretMirrorDemoUiTest {
    private val script = SecretMirrorDemos.all.single().script

    private class Owner : LifecycleOwner {
        override val lifecycle =
            LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    @Composable
    private fun Stage(owner: Owner = remember { Owner() }, content: @Composable () -> Unit) {
        CompositionLocalProvider(
            LocalDensity provides Density(1f),
            LocalLifecycleOwner provides owner,
        ) {
            Box(Modifier.size(402.dp, 760.dp)) { content() }
        }
    }

    private fun ComposeUiTest.press(label: String) {
        onNodeWithContentDescription(label).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
    }

    // Plays the demo's script over [mirror] on a held clock, once its ink is baked.
    private fun ComposeUiTest.playing(
        demo: DemoState,
        mirror: SecretMirrorState,
        owner: Owner = Owner(),
    ): Job {
        lateinit var scope: CoroutineScope
        setContent {
            scope = rememberCoroutineScope()
            Stage(owner) { SecretMirrorDemo(demo, mirror) }
        }
        waitUntil(timeoutMillis = 30_000) { mirror.ready }
        mainClock.autoAdvance = false
        return scope.launch { script.play(demo) }
    }

    private fun ComposeUiTest.advanceUntil(what: String, reached: () -> Boolean) {
        var frames = 0
        while (!reached()) {
            check(++frames < 2_000) { "never: $what" }
            mainClock.advanceTimeByFrame()
        }
    }

    @Test
    fun aListLeftShownComesBackHiddenBeforeAndAfterAWatch() = runComposeUiTest {
        val recreation = Recreation(this)
        lateinit var watch: () -> Unit
        recreation.setContent {
            Stage {
                var runId by remember { mutableIntStateOf(0) }
                watch = { runId++ }
                val demo = remember(runId) { DemoState(replay = runId > 0) }
                key(runId) { SecretMirrorDemo(demo) }
            }
        }
        waitForIdle()

        press("Show balances")
        recreation.saveAndRestore()
        onNodeWithContentDescription("Show balances").assertExists()

        press("Show balances")
        runOnIdle { watch() }
        waitForIdle()
        onNodeWithContentDescription("Hide balances").assertExists()
        recreation.saveAndRestore()
        onNodeWithContentDescription("Show balances").assertExists()
    }

    @Test
    fun goingToTheBackAndBackKeepsTheList() = runComposeUiTest {
        val owner = Owner()
        val mirror = SecretMirrorState()
        setContent { Stage(owner) { SecretMirrorDemo(DemoState(), mirror) } }
        waitForIdle()
        press("Show balances")

        runOnIdle { owner.lifecycle.currentState = Lifecycle.State.CREATED }
        waitForIdle()
        runOnIdle { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        waitForIdle()

        assertFalse(mirror.hidden)
        onNodeWithContentDescription("Hide balances").assertExists()
    }

    @Test
    fun aRecordingsFirstFrameShowsTheList() = runComposeUiTest {
        mainClock.autoAdvance = false
        val demo = DemoState(recording = true)
        lateinit var mirror: SecretMirrorState
        setContent {
            mirror = rememberSecretMirror(demo)
            Stage { SecretMirrorDemo(demo, mirror) }
        }

        assertFalse(mirror.hidden)
        assertEquals(0f, mirror.progress)
    }

    @Test
    fun aWatchFromAHiddenPageStandsTheListUpBeforeTheScript() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val mirror = SecretMirrorState()
            val job = playing(DemoState(replay = true), mirror)

            advanceUntil("the list asked back") { !mirror.hidden }
            var lowest = mirror.progress
            advanceUntil("the script's tap on the eye") {
                lowest = minOf(lowest, mirror.progress)
                mirror.hidden
            }

            assertEquals(0f, lowest, "the list stood up before the script hid it")
            job.cancel()
        }

    @Test
    fun theTourReadsCheckingThenSavingsAndEndsAsItBegan() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val demo = DemoState(replay = true)
            val mirror = SecretMirrorState(hidden = false)
            val read = mutableListOf<Int>()
            lateinit var scope: CoroutineScope
            setContent {
                scope = rememberCoroutineScope()
                LaunchedEffect(Unit) {
                    snapshotFlow { mirror.reading }.collect { if (it != null) read += it }
                }
                Stage { SecretMirrorDemo(demo, mirror) }
            }
            waitUntil(timeoutMillis = 30_000) { mirror.ready }
            mainClock.autoAdvance = false
            val job = scope.launch { script.play(demo) }

            mainClock.advanceTimeBy(script.nominalDuration.inWholeMilliseconds + 500)

            assertEquals(listOf(0, 1), read)
            assertTrue(job.isCompleted, "the script fits its own duration")
            assertFalse(mirror.hidden)
            assertEquals(0f, mirror.progress)
            assertEquals(MirrorPlace.Parked, mirror.place)
        }

    @Test
    fun aWatchSendsAStandingMirrorHomeWithoutAJump() = runComposeUiTest {
        val mirror = SecretMirrorState()
        lateinit var watch: () -> Unit
        setContent {
            Stage {
                var runId by remember { mutableIntStateOf(0) }
                watch = { runId++ }
                val demo = remember(runId) { DemoState(replay = runId > 0) }
                key(runId) { SecretMirrorDemo(demo, mirror) }
            }
        }
        waitUntil(timeoutMillis = 30_000) { mirror.ready }
        press("Read Everyday Checking with the mirror")
        val park = mirror.layout!!.park
        var last = mirror.mirror
        assertEquals(mirror.layout!!.rings[0], last)

        mainClock.autoAdvance = false
        runOnUiThread { watch() }
        var frames = 0
        advanceUntil("the mirror back beside the eye") {
            val step = (mirror.mirror - last).getDistance()
            assertTrue(step < 20f, "a jump of $step")
            if (step > 0f) frames++
            last = mirror.mirror
            mirror.mirror == park
        }
        assertTrue(frames > 10, "home in $frames frames")
    }

    @Test
    fun leavingTheAppEndsTheTour() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val owner = Owner()
            val demo = DemoState(replay = true)
            val mirror = SecretMirrorState(hidden = false)
            val job = playing(demo, mirror, owner)
            advanceUntil("the finger on the mirror") { mirror.dragging }

            runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.CREATED }
            mainClock.advanceTimeByFrame()
            assertFalse(demo.replay)
            assertFalse(mirror.dragging)

            runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
            mainClock.advanceTimeBy(script.nominalDuration.inWholeMilliseconds)

            assertTrue(job.isCompleted)
            assertTrue(mirror.hidden, "the steps after it did nothing")
            assertEquals(MirrorPlace.Parked, mirror.place)
        }

    @Test
    fun aRealTouchStopsTheTour() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val demo = DemoState(replay = true)
            val mirror = SecretMirrorState(hidden = false)
            val job = playing(demo, mirror)
            advanceUntil("the finger on the mirror") { mirror.dragging }

            onRoot().performTouchInput {
                down(Offset(20f, 700f))
                up()
            }
            mainClock.advanceTimeByFrame()

            assertFalse(demo.replay)
            assertFalse(mirror.dragging)
            mainClock.advanceTimeBy(script.nominalDuration.inWholeMilliseconds)
            assertTrue(job.isCompleted)
            assertTrue(mirror.hidden, "the steps after the touch did nothing")
        }
}
