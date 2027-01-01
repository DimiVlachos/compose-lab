package dev.dimvlachos.lab.cloudsteamdemo.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.cloudsteamdemo.CloudSteamDemos
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.components.cloudsteam.CloudPhase
import dev.dimvlachos.lab.core.presentation.components.cloudsteam.CloudSteamState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalTestApi::class)
class CloudSteamDemoUiTest {
    @Test
    fun theLibraryStartsWith24PhotosOnlyOnThePhone() = runComposeUiTest {
        lateinit var library: CloudSteamState
        setContent {
            library = rememberCloudSteam()
            Phone { CloudSteamDemo(DemoState(), library) }
        }
        waitForIdle()
        assertEquals(CloudPhase.Idle, library.phase)
        assertEquals(24, library.pending)
        assertTrue(library.cellSize > 90f, "${library.cellSize}")
        assertTrue(library.cells.all { it.pixels != null })
    }

    @Test
    fun aTapOnTheCloudBacksUp() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            lateinit var library: CloudSteamState
            setContent {
                library = rememberCloudSteam()
                Phone { CloudSteamDemo(DemoState(), library, reducedMotion = false) }
            }
            waitForIdle()
            mainClock.autoAdvance = false
            onNodeWithTag("cloud").performSemanticsAction(SemanticsActions.OnClick)
            assertEquals(CloudPhase.BackingUp, library.phase)
            advance(1_500)
            assertTrue(library.wisps.isNotEmpty())
            advance(10_000)
            assertEquals(CloudPhase.BackedUp, library.phase)
            onNodeWithTag("pill").performSemanticsAction(SemanticsActions.OnClick)
            assertEquals(CloudPhase.Freeing, library.phase)
        }

    @Test
    fun thePillOffersEachNextActionAndIsGoneWhileSomethingRuns() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            lateinit var library: CloudSteamState
            setContent {
                library = rememberCloudSteam()
                Phone { CloudSteamDemo(DemoState(), library, reducedMotion = false) }
            }
            waitForIdle()
            mainClock.autoAdvance = false
            fun pill() = onNodeWithTag("pill")
            fun waitFor(phase: CloudPhase) {
                var left = 30_000L
                while (library.phase != phase && left > 0) {
                    advance(500)
                    left -= 500
                }
                assertEquals(phase, library.phase)
                advance(1_000)
            }
            pill().assertContentDescriptionEquals("Back up")
            pill().performSemanticsAction(SemanticsActions.OnClick)
            advance(100)
            pill().assertDoesNotExist()
            waitFor(CloudPhase.BackedUp)
            pill().assertContentDescriptionEquals("Free up space")
            pill().performSemanticsAction(SemanticsActions.OnClick)
            advance(100)
            pill().assertDoesNotExist()
            waitFor(CloudPhase.Empty)
            pill().assertContentDescriptionEquals("Restore")
            pill().performSemanticsAction(SemanticsActions.OnClick)
            advance(100)
            pill().assertDoesNotExist()
            waitFor(CloudPhase.Restored)
            pill().assertContentDescriptionEquals("Start over")
            pill().performSemanticsAction(SemanticsActions.OnClick)
            advance(100)
            assertEquals(CloudPhase.Idle, library.phase)
            pill().assertContentDescriptionEquals("Back up")
        }

    @Test
    fun aKeyboardUserOnThePillIsHandedToTheCloudWhenThePillGoes() = runComposeUiTest {
        lateinit var library: CloudSteamState
        setContent {
            library = rememberCloudSteam()
            Phone { CloudSteamDemo(DemoState(), library, reducedMotion = false) }
        }
        waitForIdle()
        mainClock.autoAdvance = false
        onNodeWithTag("pill").requestFocus()
        advance(100)
        onNodeWithTag("pill").assertIsFocused()
        onNodeWithTag("pill").performSemanticsAction(SemanticsActions.OnClick)
        advance(100)
        assertEquals(CloudPhase.BackingUp, library.phase)
        onNodeWithTag("cloud").assertIsFocused()
    }

    @Test
    fun theScriptPlaysToTheEndAndLeavesTheLibraryAtTheStart() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = DemoState()
            lateinit var library: CloudSteamState
            lateinit var scope: CoroutineScope
            setContent {
                scope = rememberCoroutineScope()
                library = rememberCloudSteam()
                Phone { CloudSteamDemo(state, library, reducedMotion = false) }
            }
            waitForIdle()
            mainClock.autoAdvance = false
            scope.launch {
                state.tapControl(CloudSteamDemos.Pull)
                state.tapControl(CloudSteamDemos.FreeUp)
                state.tapControl(CloudSteamDemos.Restore)
                state.tapControl(CloudSteamDemos.StartOver)
            }
            advance(10_000)
            assertTrue(library.phase >= CloudPhase.BackedUp, "${library.phase}")
            advance(20_000)
            assertEquals(CloudPhase.Idle, library.phase)
            assertEquals(24, library.here)
            assertEquals(24, library.pending)
        }

    private fun androidx.compose.ui.test.ComposeUiTest.advance(ms: Long) {
        var left = ms
        while (left > 0) {
            mainClock.advanceTimeBy(minOf(500L, left))
            left -= 500
        }
        mainClock.advanceTimeByFrame()
    }

    @Composable
    private fun Phone(content: @Composable () -> Unit) {
        Box(Modifier.size(427.dp, 844.dp)) { content() }
    }
}
