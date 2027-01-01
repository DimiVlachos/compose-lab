package dev.dimvlachos.lab.ribbedglassdemo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.demo.DemoTag
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.components.ribbedglass.GlassTab
import dev.dimvlachos.lab.core.presentation.components.ribbedglass.RibbedGlassPictures
import dev.dimvlachos.lab.core.presentation.components.ribbedglass.RibbedGlassState
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.ribbedglassdemo.presentation.components.RibbedGlassDemo
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val Wait = 60_000L

@OptIn(ExperimentalTestApi::class)
class RibbedGlassDemosTest {
    private val demo = RibbedGlassDemos.all.single()

    init {
        registerComposeGraphics()
    }

    @Test
    fun itIsOneTallDemo() {
        assertEquals("ribbedglass.bars", demo.id)
        assertTrue(demo.tall)
        assertEquals(
            setOf(DemoTag.Gesture, DemoTag.Motion, DemoTag.Canvas, DemoTag.Navigation),
            demo.tags,
        )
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
        val glass = RibbedGlassState(RibbedGlassContent.photos.map { it.author })
        val pictures = RibbedGlassPictures()
        lateinit var scope: CoroutineScope
    }

    private class Owner : LifecycleOwner {
        override val lifecycle =
            LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    private class Back : NavigationEventDispatcherOwner {
        override val navigationEventDispatcher = NavigationEventDispatcher()
    }

    private fun ComposeUiTest.stage(width: Int = 411, height: Int = 731): Stage {
        val stage = Stage()
        setContent {
            stage.scope = rememberCoroutineScope()
            CompositionLocalProvider(
                LocalDensity provides Density(1f),
                LocalPixelShaders provides false,
                LocalLifecycleOwner provides Owner(),
                LocalNavigationEventDispatcherOwner provides Back(),
            ) {
                LabTheme {
                    Box(Modifier.size(width.dp, height.dp).testTag("stage")) {
                        RibbedGlassDemo(
                            stage.demoState,
                            stage.glass,
                            SilentSoundPlayer,
                            stage.pictures,
                        )
                    }
                }
            }
        }
        waitUntil(timeoutMillis = Wait) { stage.pictures.photos != null }
        waitForIdle()
        return stage
    }

    // How far the tour got, looked at on every frame of it.
    private class Seen {
        var scrolled = 0f
        var page = 0f
        var window = 0f
        var door = 0f

        fun look(glass: RibbedGlassState) {
            scrolled = max(scrolled, glass.scroll(GlassTab.Home))
            page = max(page, glass.page)
            door = max(door, glass.door)
            if (glass.doorOpen) window = max(window, glass.windows[0].r)
        }
    }

    private fun ComposeUiTest.tour(stage: Stage): Seen {
        val seen = Seen()
        val job: Job = runOnIdle { stage.scope.launch { demo.script.play(stage.demoState) } }
        waitUntil(timeoutMillis = Wait) {
            seen.look(stage.glass)
            job.isCompleted
        }
        waitForIdle()
        return seen
    }

    private fun assertAsItBegan(glass: RibbedGlassState, saved: List<Int>, liked: Set<Int>) {
        assertEquals(GlassTab.Home, glass.tab)
        assertEquals(0f, glass.page)
        assertEquals(0f, glass.scroll(GlassTab.Home))
        assertFalse(glass.doorOpen)
        assertEquals(0f, glass.door)
        assertFalse(glass.moving)
        assertEquals(saved, glass.saved)
        assertEquals(liked, glass.liked)
    }

    private fun ComposeUiTest.playsTwice(width: Int, height: Int) {
        val stage = stage(width, height)
        val saved = stage.glass.saved
        val liked = stage.glass.liked
        repeat(2) {
            val seen = tour(stage)
            assertTrue(seen.scrolled > height / 5f, "scrolled ${seen.scrolled}")
            assertTrue(seen.page > 1.9f, "the spot reached ${seen.page}")
            assertTrue(seen.door > .99f, "the door reached ${seen.door}")
            assertTrue(seen.window > 60f, "the window reached ${seen.window}")
            assertAsItBegan(stage.glass, saved, liked)
        }
    }

    @Test
    fun theScriptEndsAsItBeganTwiceInARow() =
        runComposeUiTest(testTimeout = SlowUiTest) { playsTwice(411, 731) }

    // Too short for the first photo's dots to be on the stage.
    @Test
    fun theScriptPlaysOnAWideStageToo() =
        runComposeUiTest(testTimeout = SlowUiTest) { playsTwice(720, 360) }

    @Test
    fun aTouchStopsIt() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = stage()
            // A clock left running would see the whole tour out before the touch went in.
            mainClock.autoAdvance = false
            val job = runOnIdle { stage.scope.launch { demo.script.play(stage.demoState) } }
            mainClock.advanceTimeUntil(Wait) { stage.glass.scroll(GlassTab.Home) > 60f }

            onNodeWithTag("stage").performTouchInput {
                down(Offset(30f, 300f))
                up()
            }
            var opened = false
            mainClock.autoAdvance = true
            waitUntil(timeoutMillis = Wait) {
                opened = opened || stage.glass.doorOpen
                job.isCompleted
            }
            waitForIdle()

            assertFalse(stage.demoState.replay)
            assertFalse(opened, "the tour went on after the touch")
            assertEquals(GlassTab.Home, stage.glass.tab)
            assertFalse(stage.glass.moving)
        }
}
