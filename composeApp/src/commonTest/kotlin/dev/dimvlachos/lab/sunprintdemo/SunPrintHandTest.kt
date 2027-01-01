package dev.dimvlachos.lab.sunprintdemo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.components.sunprint.PictureFolder
import dev.dimvlachos.lab.core.presentation.components.sunprint.PictureSharing
import dev.dimvlachos.lab.core.presentation.components.sunprint.SharedPicture
import dev.dimvlachos.lab.core.presentation.components.sunprint.SunPrintPhase
import dev.dimvlachos.lab.core.presentation.components.sunprint.SunPrintState
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.sunprintdemo.presentation.components.SunPrintDemo
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val Stage = "stage"

private class CountingSharing : PictureSharing {
    var opened = 0

    override val folder =
        object : PictureFolder {
            override fun names(): List<String> = emptyList()

            override fun write(name: String, bytes: ByteArray) = Unit

            override fun delete(name: String) = Unit
        }

    override suspend fun encode(picture: SharedPicture): ByteArray = ByteArray(1)

    override fun open(name: String, closed: () -> Unit) {
        opened++
    }
}

@OptIn(ExperimentalTestApi::class)
class SunPrintHandTest {
    private val demo = DemoState(replay = true)
    private val print = SunPrintState(SunPrintContent.messages)
    private val sharing = CountingSharing()
    private val phases = mutableListOf<SunPrintPhase>()
    private var done by mutableStateOf(false)

    private fun ComposeUiTest.play() {
        setContent {
            val owner = rememberNavigationEventDispatcherOwner(parent = null)
            CompositionLocalProvider(
                LocalNavigationEventDispatcherOwner provides owner,
                LocalPixelShaders provides false,
            ) {
                LabTheme(darkTheme = false) {
                    Box(Modifier.size(400.dp, 760.dp).testTag(Stage)) {
                        SunPrintDemo(demo, print, sharing)
                    }
                }
            }
            LaunchedEffect(Unit) { snapshotFlow { print.phase }.collect { phases += it } }
            LaunchedEffect(Unit) {
                SunPrintDemos.all.single().script.play(demo)
                done = true
            }
        }
    }

    private fun assertStartingChat() {
        assertEquals(SunPrintPhase.Chat, print.phase)
        assertTrue(print.items.none { it.selected || it.out })
        assertEquals(0f, print.laying.x)
        assertEquals(0f, print.sun.x)
        assertEquals(0f, print.scroll)
    }

    @Test
    fun theTourMakesAPrintAndEndsInTheStartingChatWithoutSharing() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            play()
            waitUntil(timeoutMillis = 120_000) { done }
            waitForIdle()

            assertStartingChat()
            assertEquals(
                listOf(
                    SunPrintPhase.Chat,
                    SunPrintPhase.Select,
                    SunPrintPhase.Paper,
                    SunPrintPhase.Rinse,
                    SunPrintPhase.Print,
                    SunPrintPhase.Leave,
                    SunPrintPhase.Chat,
                ),
                phases,
            )
            // Still Watch's to end: a step that could not go on would have ended it early.
            assertTrue(demo.replay)
            assertEquals(0, sharing.opened)
        }

    @Test
    fun aTouchStopsIt() = runComposeUiTest {
        // By hand: left alone, the clock runs the whole tour before a touch can land.
        mainClock.autoAdvance = false
        play()
        advanceUntil { print.phase == SunPrintPhase.Paper && print.sun.x > .2f }
        onNodeWithTag(Stage).performTouchInput {
            down(center)
            up()
        }
        val left = print.sun.x
        assertFalse(demo.replay)
        advanceUntil { done }
        mainClock.advanceTimeBy(5_000)

        assertEquals(SunPrintPhase.Paper, print.phase)
        assertTrue(abs(print.sun.x - left) < .1f, "the sun went on from $left to ${print.sun.x}")
        assertEquals(0, sharing.opened)
    }

    private fun ComposeUiTest.advanceUntil(reached: () -> Boolean) {
        repeat(2_000) {
            if (reached()) return
            mainClock.advanceTimeBy(64)
        }
        assertTrue(reached(), "still at ${print.phase} after two minutes")
    }
}
