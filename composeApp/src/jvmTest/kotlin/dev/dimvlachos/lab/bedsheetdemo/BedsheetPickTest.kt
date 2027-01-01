package dev.dimvlachos.lab.bedsheetdemo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.bedsheetdemo.presentation.components.BedsheetDemo
import dev.dimvlachos.lab.bedsheetdemo.presentation.components.BedsheetRoom
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.platform.SilentSoundPlayer
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.components.bedsheet.SheetEnd
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val Wait = 60_000L
private const val Ours = "dev.dimvlachos.lab."
private const val Fewer = "One guest fewer"
private const val More = "One guest more"
private val Stays = listOf("Weekend, ", "Long weekend, ", "Whole week, ")

// A pick's frame is run by Android's interpreter, so what it composes is what it costs.
@OptIn(ExperimentalTestApi::class, InternalComposeTracingApi::class)
class BedsheetPickTest {
    private val composed = mutableListOf<String>()

    @BeforeTest
    fun trace() {
        registerComposeGraphics()
        Composer.setTracer(
            object : CompositionTracer {
                override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
                    composed += info.substringBefore(" (")
                }

                override fun traceEventEnd() {}

                override fun isTraceInProgress() = true
            },
        )
    }

    @AfterTest fun stopTracing() = Composer.setTracer(null)

    private fun ComposeUiTest.openDemo(): BedsheetRoom {
        val room = BedsheetRoom()
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                LabTheme {
                    Box(Modifier.size(411.dp, 811.dp)) {
                        BedsheetDemo(DemoState(), room, SilentSoundPlayer)
                    }
                }
            }
        }
        waitUntil(timeoutMillis = Wait) { room.loom.linen != null }
        waitForIdle()
        runOnIdle { room.sheet.step(SheetEnd.Open) }
        waitForIdle()
        return room
    }

    private fun ComposeUiTest.control(name: String) =
        onNode(hasContentDescription(name, substring = true) and hasClickAction())

    private fun ComposeUiTest.modifiers() =
        (Stays + Fewer + More + "Reserve").map { name ->
            control(name).fetchSemanticsNode().layoutInfo.getModifierInfo().map { it.modifier }
        }

    private fun ComposeUiTest.pick(name: String, then: () -> Unit = {}): List<String> {
        val before = modifiers()
        mainClock.autoAdvance = false
        composed.clear()
        control(name).performClick()
        repeat(2) { mainClock.advanceTimeByFrame() }
        assertEquals(emptyList(), composed.filter { it.startsWith(Ours) }, "at once")
        assertEquals(0, composed.size, "$composed")
        then()

        mainClock.autoAdvance = true
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
        val replaced =
            before.zip(modifiers()).sumOf { (old, new) ->
                old.zip(new).count { (a, b) -> a !== b }
            }
        assertEquals(0, replaced, "modifiers replaced")
        return composed.toList()
    }

    private fun assertOnlyTheText(composed: List<String>, of: String) {
        val ours = composed.filter { it.startsWith(Ours) }.map { it.removePrefix(Ours) }
        assertTrue(ours.isNotEmpty())
        for (name in ours) {
            assertTrue(name.endsWith(".Turned") || ".$of.<anonymous>" in name, "$name in $ours")
        }
    }

    @Test
    fun aStayIsPickedWithoutComposingTheForm() = runComposeUiTest {
        openDemo()
        control(Stays[1]).assertIsSelected()

        val all =
            pick(Stays[0]) {
                control(Stays[0]).assertIsSelected()
                control(Stays[1]).assertIsNotSelected()
                control("Reserve for \$372").assertExists()
            }

        assertOnlyTheText(all, of = "Reserve")
    }

    @Test
    fun guestsAreChangedWithoutComposingTheForm() = runComposeUiTest {
        openDemo()
        control(More).assertIsEnabled()

        val all = pick(More) { control(More).assertIsNotEnabled() }

        assertOnlyTheText(all, of = "Guests")
        pick(Fewer) { control(More).assertIsEnabled() }
    }
}
