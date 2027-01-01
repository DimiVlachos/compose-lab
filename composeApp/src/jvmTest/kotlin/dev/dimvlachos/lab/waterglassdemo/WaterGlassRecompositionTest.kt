@file:OptIn(ExperimentalTestApi::class, InternalComposeTracingApi::class)

package dev.dimvlachos.lab.waterglassdemo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.components.waterglass.WaterGlassPictures
import dev.dimvlachos.lab.core.presentation.components.waterglass.WaterGlassState
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.waterglassdemo.presentation.components.WaterGlassDemo
import kotlin.test.Test
import kotlin.test.assertEquals

// What a swap recomposes, by the compiler's trace markers, which only the JVM test can listen to.
class WaterGlassRecompositionTest {
    private class Tracer : CompositionTracer {
        var listening = false
        val ran = mutableListOf<String>()

        override fun isTraceInProgress() = listening

        override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
            val ours =
                listOf("FareList", "WaterGlassDemo", "WaterGlassRoute").any { "($it.kt:" in info }
            if (ours || "resources.stringResource" in info) ran += info.substringBefore(" (")
        }

        override fun traceEventEnd() = Unit
    }

    private class Owner : LifecycleOwner {
        override val lifecycle =
            LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    init {
        registerComposeGraphics()
    }

    @Test
    fun aSwapRecomposesNeitherTheFaresNorTheGlasssNodes() =
        runSkikoComposeUiTest(testTimeout = SlowUiTest) {
            val tracer = Tracer()
            Composer.setTracer(tracer)
            try {
                val owner = Owner()
                val glass = WaterGlassState()
                val pictures = WaterGlassPictures()
                setContent {
                    CompositionLocalProvider(
                        LocalDensity provides Density(1f),
                        LocalLifecycleOwner provides owner,
                    ) {
                        LabTheme(darkTheme = false) {
                            Box(Modifier.requiredSize(411.dp, 731.dp)) {
                                WaterGlassDemo(
                                    DemoState(),
                                    glass,
                                    Booking(),
                                    SilentSoundPlayer,
                                    pictures,
                                )
                            }
                        }
                    }
                }
                waitUntil(timeoutMillis = 60_000) { pictures.last != null }
                waitForIdle()
                mainClock.autoAdvance = false
                tracer.listening = true

                onNodeWithContentDescription("Swap direction. Now Boston to Denver")
                    .performSemanticsAction(SemanticsActions.OnClick)
                repeat(30) { mainClock.advanceTimeByFrame() }

                assertEquals(1, glass.side)
                // The box that keeps the back swipe off moves with the side, and holds no text.
                assertEquals(emptyList(), tracer.ran.filterNot { "KeepOff" in it })
            } finally {
                tracer.listening = false
            }
        }
}
