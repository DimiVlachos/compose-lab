@file:OptIn(ExperimentalTestApi::class)

package dev.dimvlachos.lab.charcoalrubbingdemo.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import dev.dimvlachos.lab.charcoalrubbingdemo.CharcoalRubbingDemos
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.components.charcoalrubbing.CharcoalRubbingNoteState
import dev.dimvlachos.lab.core.presentation.components.charcoalrubbing.RubbingMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class CharcoalRubbingDemoUiTest {
    private class Screen(first: DemoState) {
        var run by mutableStateOf(first)
        var open by mutableStateOf(true)
        val back = DirectNavigationEventInput()
        lateinit var note: CharcoalRubbingNoteState
        lateinit var scope: CoroutineScope

        val text: String
            get() = note.note.field.text.toString()
    }

    // As DemoScreen runs it: each Watch is a new run under its own key.
    private fun ComposeUiTest.open(): Screen {
        val screen = Screen(DemoState())
        setContent {
            screen.scope = rememberCoroutineScope()
            val owner = rememberNavigationEventDispatcherOwner(parent = null)
            DisposableEffect(owner) {
                owner.navigationEventDispatcher.addInput(screen.back)
                onDispose { owner.navigationEventDispatcher.removeInput(screen.back) }
            }
            CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                val run = screen.run
                if (screen.open) {
                    key(run) {
                        Box(Modifier.size(412.dp, 820.dp)) {
                            val note = rememberCharcoalRubbingNote(run)
                            screen.note = note
                            CharcoalRubbingDemo(run, note, reducedMotion = true)
                        }
                    }
                }
            }
        }
        ready(screen)
        return screen
    }

    private fun ComposeUiTest.ready(screen: Screen) {
        waitForIdle()
        waitUntil(timeoutMillis = 60_000) { screen.note.ready }
        waitForIdle()
    }

    private fun ComposeUiTest.copyAllAndType(screen: Screen) {
        repeat(3) {
            onNodeWithTag("charcoal-action").performClick()
            waitForIdle()
        }
        onNodeWithTag("charcoal-field").performTextInput(" (1927?)")
        waitForIdle()
        assertTrue(screen.text.endsWith("ELEVEN FLOODS (1927?)"), screen.text)
    }

    @Test
    fun watchKeepsTheTypedLineThroughTheTour() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val screen = open()
            copyAllAndType(screen)
            val watch = DemoState(replay = true)
            screen.run = watch
            ready(screen)
            assertEquals("ELEVEN FLOODS (1927?)", screen.text)
            assertEquals(RubbingMode.Idle, screen.note.sheet.mode)
            onAllNodes(isFocused()).assertCountEquals(0)

            mainClock.autoAdvance = false
            var finished = false
            screen.scope.launch {
                CharcoalRubbingDemos.all.single().script.play(watch)
                finished = true
            }
            var copied = ""
            var waited = 0L
            while (!finished && waited < 40_000) {
                mainClock.advanceTimeBy(100)
                waited += 100
                if (screen.note.sheet.mode == RubbingMode.Copied) copied = screen.text
                onAllNodes(isFocused()).assertCountEquals(0)
            }
            assertEquals("ELEVEN FLOODS (1927?)\nWREN MILL BRIDGE\nELEVEN FLOODS", copied)
            assertEquals("ELEVEN FLOODS (1927?)", screen.text)
            assertEquals(RubbingMode.Idle, screen.note.sheet.mode)
        }

    private fun ComposeUiTest.watchUntilALineIsUp(screen: Screen): DemoState {
        val watch = DemoState(replay = true)
        screen.run = watch
        ready(screen)
        mainClock.autoAdvance = false
        screen.scope.launch { CharcoalRubbingDemos.all.single().script.play(watch) }
        var waited = 0L
        while (!screen.note.sheet.isRead(0) && waited < 30_000) {
            mainClock.advanceTimeBy(100)
            waited += 100
        }
        assertTrue(screen.note.sheet.isRead(0))
        return watch
    }

    private fun ComposeUiTest.assertTheTourIsOver(screen: Screen, watch: DemoState) {
        repeat(300) { mainClock.advanceTimeBy(100) }
        assertFalse(watch.replay, "still watching")
        assertFalse(screen.note.sheet.isRead(3), "the hand went on rubbing")
    }

    @Test
    fun backDuringWatchEndsTheTourAndPutsThePaperAway() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val screen = open()
            val watch = watchUntilALineIsUp(screen)
            runOnUiThread { screen.back.backCompleted() }
            assertTheTourIsOver(screen, watch)
            assertEquals(RubbingMode.Idle, screen.note.sheet.mode)
        }

    @Test
    fun aScreenReaderActionDuringWatchEndsTheTourAndActs() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val screen = open()
            val watch = watchUntilALineIsUp(screen)
            onNodeWithTag("charcoal-action").performSemanticsAction(SemanticsActions.OnClick)
            assertTheTourIsOver(screen, watch)
            assertEquals(RubbingMode.Copied, screen.note.sheet.mode)
            assertEquals("WREN MILL BRIDGE", screen.text)
        }

    @Test
    fun aHardwareKeyDuringWatchEndsTheTourAndActs() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val screen = open()
            val watch = watchUntilALineIsUp(screen)
            onNodeWithTag("charcoal-action").performSemanticsAction(SemanticsActions.RequestFocus)
            onNodeWithTag("charcoal-action").performKeyInput { pressKey(Key.Enter) }
            assertTheTourIsOver(screen, watch)
            assertEquals(RubbingMode.Copied, screen.note.sheet.mode)
            assertEquals("WREN MILL BRIDGE", screen.text)
        }

    @Test
    fun watchKeepsTheBakedArtAndLeavingLetsItGo() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val screen = open()
            val art = screen.note.art
            screen.run = DemoState(replay = true)
            waitForIdle()
            assertSame(art, screen.note.art)
            screen.open = false
            waitForIdle()
            assertNull(screen.note.art)
        }

    @Test
    fun openingTheDemoAgainStartsWithAnEmptyNote() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val screen = open()
            copyAllAndType(screen)
            screen.run = DemoState()
            ready(screen)
            assertEquals("", screen.text)
            assertEquals(RubbingMode.Idle, screen.note.sheet.mode)
        }
}
