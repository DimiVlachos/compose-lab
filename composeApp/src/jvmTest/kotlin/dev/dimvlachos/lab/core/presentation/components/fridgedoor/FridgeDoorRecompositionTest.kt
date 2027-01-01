@file:OptIn(ExperimentalTestApi::class, InternalComposeTracingApi::class)

package dev.dimvlachos.lab.core.presentation.components.fridgedoor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.fridgedoordemo.FridgeDoorContent
import kotlin.test.Test
import kotlin.test.assertEquals

// What a tap recomposes, by the compiler's trace markers, which only the JVM test can listen to.
class FridgeDoorRecompositionTest {
    private class Tracer : CompositionTracer {
        var listening = false
        val ran = mutableListOf<String>()

        override fun isTraceInProgress() = listening

        override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
            if ("(FridgeDoor" in info)
                ran += info.substringBefore(" (").substringAfter("fridgedoor.")
        }

        override fun traceEventEnd() = Unit
    }

    @Test
    fun openingAndPickingRecomposeNoPageLabelOrTarget() = runSkikoComposeUiTest {
        val tracer = Tracer()
        Composer.setTracer(tracer)
        try {
            val state = FridgeDoorState()
            mainClock.autoAdvance = false
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) {
                    LabTheme(darkTheme = false) {
                        Box(Modifier.requiredSize(411.dp, 740.dp)) {
                            FridgeDoorMenu(
                                state = state,
                                household = FridgeDoorContent.household,
                                pages = FridgeDoorContent.pages,
                                notes = FridgeDoorContent.notes { 1 },
                                ticked = { _, _ -> false },
                                onTick = { _, _ -> },
                            )
                        }
                    }
                }
            }
            mainClock.advanceTimeBy(1_000)
            waitForIdle()
            tracer.listening = true

            for (description in listOf("Open menu", "Shopping, 1 to buy", "Open menu")) {
                onNodeWithContentDescription(description).performClick()
                mainClock.advanceTimeBy(4_000)
                waitForIdle()
            }

            val light =
                setOf("MoveFocus", "BackShutsTheDoor", "Said", "PullExclusion", "OutOfReach")
            assertEquals(emptyList(), tracer.ran.filterNot { it in light }.distinct())
        } finally {
            tracer.listening = false
        }
    }
}
