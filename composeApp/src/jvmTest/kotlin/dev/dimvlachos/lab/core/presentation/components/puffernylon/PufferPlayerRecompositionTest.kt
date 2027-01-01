@file:OptIn(ExperimentalTestApi::class, InternalComposeTracingApi::class)

package dev.dimvlachos.lab.core.presentation.components.puffernylon

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers

// What a press recomposes, by the compiler's trace markers, which only the JVM test can listen to.
class PufferPlayerRecompositionTest {
    private class Tracer : CompositionTracer {
        var listening = false
        val ran = mutableListOf<String>()

        override fun isTraceInProgress() = listening

        override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
            if ("components.puffernylon." in info) ran += info.substringBefore(" (")
        }

        override fun traceEventEnd() = Unit
    }

    @Test
    fun playingSkippingAndLikingComposeNothingAnew() =
        runSkikoComposeUiTest(testTimeout = SlowUiTest) {
            registerComposeGraphics()
            val tracer = Tracer()
            Composer.setTracer(tracer)
            try {
                val state = PufferPlayerState()
                val jacket =
                    PufferJacket(Dispatchers.Unconfined) { maps, scope ->
                        PufferTouched(maps, scope, nanos = { 0L })
                    }
                val pattern = pufferPattern(411f, 891f)
                tracer.listening = true
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) {
                        LabTheme(darkTheme = false) {
                            Box(Modifier.requiredSize(411.dp, 891.dp).testTag("stage")) {
                                PufferPlayer(
                                    state,
                                    Modifier.fillMaxSize(),
                                    jacket,
                                    reducedMotion = false,
                                )
                            }
                        }
                    }
                }
                waitForIdle()
                assertTrue(tracer.ran.isNotEmpty(), "the tracer hears the player compose")
                tracer.ran.clear()
                mainClock.autoAdvance = false

                for (control in
                    listOf(
                        PufferControl.Play,
                        PufferControl.Next,
                        PufferControl.Like,
                        PufferControl.VolumeUp,
                        PufferControl.Play,
                    )) {
                    onNodeWithTag("stage").performTouchInput {
                        down(pattern.bounds(control).center)
                    }
                    mainClock.advanceTimeBy(100)
                    onNodeWithTag("stage").performTouchInput { up() }
                    mainClock.advanceTimeBy(1_500)
                    waitForIdle()
                }

                assertTrue(state.liked && state.song == 1, "the presses landed")
                assertEquals(emptyList(), tracer.ran.distinct())
            } finally {
                tracer.listening = false
            }
        }
}
