package dev.dimvlachos.lab.core.presentation.components.sinkplug

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.SinkPlugColors
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val Screen = 2f
private const val Wide = 360
private const val Field = Wide - 32
private const val Long = "a long search for a warm color of the sea"
private const val Family = "👨‍👩‍👧‍👦"
private const val Arabic = "مرحباباكم"

@OptIn(ExperimentalTestApi::class)
class SinkPlugFieldUiTest {
    private val kept = SinkPlugKept()
    private var night by mutableStateOf(false)

    private fun ComposeUiTest.field(
        initial: String = "sea glass",
        still: Boolean = true,
        width: Int = Wide,
        height: Int = 640,
        fontScale: Float = 1f,
        beside: @Composable () -> Unit = {},
    ): SinkPlugFieldState {
        val state = SinkPlugFieldState(initial)
        setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(Screen, fontScale),
                LocalPixelShaders provides false,
            ) {
                LabTheme(darkTheme = night) {
                    Box(Modifier.size(width.dp, height.dp)) {
                        beside()
                        SinkPlugField(
                            state,
                            Modifier.padding(start = 16.dp, top = 40.dp, end = 16.dp),
                            kept = kept,
                            reducedMotion = still,
                            baking = EmptyCoroutineContext,
                        )
                    }
                }
            }
        }
        waitUntil(timeoutMillis = 30_000) { kept.look != null }
        waitForIdle()
        return state
    }

    private val SinkPlugFieldState.value
        get() = field.text.toString()

    private fun ComposeUiTest.plug() = onNodeWithTag("plug")

    private fun ComposeUiTest.search() = onNodeWithTag("search")

    private fun ComposeUiTest.tap() = plug().performClick()

    private fun ComposeUiTest.named(name: String) {
        val said =
            plug().fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
        assertEquals(name, said)
    }

    @Test
    fun aTapEmptiesTheValueAtOnceAndKeepsTheFocus() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = field(still = false)
            search().performClick()
            mainClock.autoAdvance = false

            tap()

            assertEquals("", runOnIdle { state.value })
            search().assertIsFocused()
        }

    @Test
    fun theTextAndItsSelectionComeBack() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = field()
            search().performClick()
            search().performTextInputSelection(TextRange(0, 3))

            tap()
            assertEquals("", state.value)
            tap()

            assertEquals("sea glass", state.value)
            assertEquals(TextRange(0, 3), state.field.selection)
        }

    // The demo's Undo button makes this call.
    @Test
    fun undoBringsItBack() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = field()
            tap()
            assertTrue(state.plug.canBringBack)

            runOnIdle { state.plug.bringBack() }
            waitForIdle()

            assertEquals("sea glass", state.value)
            assertEquals(0f, state.plug.level)
        }

    @Test
    fun theButtonSaysWhatItWillDo() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = field()
            named("Clear search")
            tap()
            named("Bring back sea glass")
            tap()
            named("Clear search")

            tap()
            search().performTextInput("b")
            waitForIdle()
            named("Clear search")
            assertFalse(state.plug.canBringBack)
        }

    @Test
    fun anEmptyBasinEmptiesAndRefills() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = field(initial = "")
            named("Clear search")

            tap()
            named("Put the plug in")
            assertEquals(1f, state.plug.level)
            assertFalse(state.plug.canBringBack)
            onNodeWithContentDescription("Emptied").assertExists()
            tap()

            named("Clear search")
            assertEquals(0f, state.plug.level)
        }

    @Test
    fun whatHappenedIsSaid() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            field()
            tap()
            onNodeWithContentDescription("Cleared sea glass").assertExists()
            tap()
            onNodeWithContentDescription("sea glass is back").assertExists()
        }

    @Test
    fun aDragOutClearsUnderTheFingerAndBackRestores() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = field(still = false)
            mainClock.autoAdvance = false
            // The drain, in the plug's own area.
            val drain = Offset(30f, 30f) * Screen

            plug().performTouchInput { down(drain) }
            for (up in 1..6) {
                plug().performTouchInput { moveTo(drain - Offset(0f, up * 10f)) }
                mainClock.advanceTimeByFrame()
            }
            mainClock.advanceTimeBy(200)
            assertEquals("", state.value)

            for (up in 5 downTo 0) {
                plug().performTouchInput { moveTo(drain - Offset(0f, up * 10f)) }
                mainClock.advanceTimeByFrame()
            }
            mainClock.advanceTimeBy(300)
            assertEquals("sea glass", state.value)
            plug().performTouchInput { up() }
        }

    @Test
    fun aCancelledDragChangesNoValue() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = field()
            plug().performTouchInput {
                down(Offset(30f, 30f) * Screen)
                moveBy(Offset(0f, -8f))
                cancel()
            }
            waitForIdle()

            assertEquals("sea glass", state.value)
            assertEquals(PlugPlace.Seated, state.plug.place)
        }

    @Test
    fun overTwoHundredCharactersAreCutNotRefused() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = field(initial = "ab")
            search().performTextInputSelection(TextRange(1))

            search().performTextInput("x".repeat(300))
            waitForIdle()

            assertEquals("a" + "x".repeat(198) + "b", state.value)
        }

    private fun aFullFieldKeeps(text: String, more: String) =
        runComposeUiTest(testTimeout = SlowUiTest) {
            assertEquals(LongestText, text.length)
            val state = field(initial = text)
            search().performTextInputSelection(TextRange(text.length))

            search().performTextInput(more)
            waitForIdle()

            assertEquals(text, state.value)
        }

    @Test
    fun theCutLeavesAJoinedWordThatWasThere() =
        aFullFieldKeeps("x".repeat(LongestText - 1 - Arabic.length) + " " + Arabic, "م")

    @Test fun theCutLeavesALongJoinedText() = aFullFieldKeeps("ក".repeat(LongestText), "ខ")

    @Test
    fun theCutNeverSplitsACharacterAndLineBreaksAreSpaces() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = field(initial = "")

            search().performTextInput("sea\nglass")
            waitForIdle()
            assertEquals("sea glass", state.value)
            search().performTextInput("y".repeat(188) + Family)
            waitForIdle()

            assertEquals("sea glass" + "y".repeat(188), state.value)
        }

    @Test
    fun aLetterTypedAtTheEndOfALongTextIsInItsPlaceAtOnce() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = field(initial = Long, still = false)
            search().performClick()
            search().performTextInputSelection(TextRange(Long.length))
            waitForIdle()
            mainClock.autoAdvance = false

            for (key in "now and then") {
                search().performTextInput(key.toString())
                mainClock.advanceTimeByFrame()
                if (key == ' ') continue

                val geometry = state.plug.geometry
                val layouts = mutableListOf<TextLayoutResult>()
                search().performSemanticsAction(SemanticsActions.GetTextLayoutResult) {
                    it(layouts)
                }
                val box = layouts.single().getBoundingBox(state.value.length - 1)
                val own = geometry.textStart + (box.center.x - state.scroll.value) / Screen
                val pose = LetterPose()
                runOnIdle { state.plug.pose(state.plug.letters.last(), pose) }

                assertTrue(state.scroll.value > 0, "the text is not wider than the field")
                assertTrue(abs(pose.x - own) <= .5f, "$key drawn at ${pose.x}, field at $own")
                assertTrue(pose.x <= geometry.textStart + geometry.textWidth, "$key at ${pose.x}")
            }
        }

    @Test
    fun aClearedLongTextKeepsItsScroll() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = field(initial = Long)
            search().performClick()
            // A click puts the caret where it lands, so the end is chosen by hand.
            search().performTextInputSelection(TextRange(0))
            search().performTextInputSelection(TextRange(Long.length))
            waitForIdle()
            val scrolled = state.scroll.value
            assertTrue(scrolled > 0)

            tap()
            waitForIdle()
            tap()
            waitForIdle()

            assertEquals(scrolled, state.scroll.value)
            assertEquals(TextRange(Long.length), state.field.selection)
        }

    // [Long] with its caret in view and the scroll on neither edge of where that holds.
    private fun ComposeUiTest.scrolledLong(still: Boolean): SinkPlugFieldState {
        val state = field(initial = Long, still = still)
        search().performClick()
        search().performTextInputSelection(TextRange(0))
        search().performTextInputSelection(TextRange(22))
        waitForIdle()
        runOnIdle {
            val to = 150 * Screen
            state.scroll.dispatchRawDelta(to - state.scroll.value)
            assertEquals(to.toInt(), state.scroll.value)
        }
        waitForIdle()
        return state
    }

    @Test
    fun undoBringsTheScrollBack() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = scrolledLong(still = false)

            tap()
            waitForIdle()
            runOnIdle { state.plug.bringBack() }
            waitForIdle()

            assertEquals(300, state.scroll.value)
            assertEquals(TextRange(22), state.field.selection)
        }

    @Test
    fun undoBringsTheScrollBackWithoutTheFocus() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = field(initial = Long, still = false)
            runOnIdle { state.scroll.dispatchRawDelta(300f) }
            waitForIdle()
            assertEquals(300, state.scroll.value)

            tap()
            waitForIdle()
            runOnIdle { state.plug.bringBack() }
            waitForIdle()

            assertEquals(300, state.scroll.value)
        }

    @Test
    fun noLetterJumpsWhenUndoComesRightAfterTheTap() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = scrolledLong(still = false)
            mainClock.autoAdvance = false
            val pose = LetterPose()

            fun places(): Map<Floating, Offset> = runOnIdle {
                buildMap {
                    state.plug.forEachLetter {
                        state.plug.pose(it, pose)
                        if (it.flies) put(it, Offset(pose.x, pose.y))
                    }
                }
            }

            fun farthest(frames: Int): Float {
                var most = 0f
                var before = places()
                repeat(frames) {
                    mainClock.advanceTimeByFrame()
                    val now = places()
                    for ((letter, at) in now) {
                        val was = before[letter] ?: continue
                        most = maxOf(most, (at - was).getDistance())
                    }
                    before = now
                }
                return most
            }

            tap()
            val down = farthest(6)
            runOnIdle { state.plug.bringBack() }
            val back = farthest(60)

            assertTrue(state.plug.batches.isEmpty(), "the letters are not back")
            assertTrue(back <= down + 1f, "$back dp in a frame on the way back, $down down")
        }

    @Test
    fun theKeyboardsSearchKeyLeavesTheField() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = field()
            search().performClick()
            search().assertIsFocused()

            search().performImeAction()
            waitForIdle()

            search().assertIsNotFocused()
            assertEquals("sea glass", state.value)
        }

    // The words on the floor, from the top of their tallest letter to their baseline, in dp.
    private fun hint(): ClosedFloatingPointRange<Float> {
        val look = kept.look!!
        val picture = look.placeholder.dry.toPixelMap()
        val scale = look.placeholder.scale
        val from = ((BasinLeft + 22f + 24f) * scale).toInt()
        val inked =
            (0 until picture.height).filter { y ->
                (from until picture.width).any { picture[it, y].alpha > .5f }
            }
        return (inked.first() / scale - BasinTop)..((inked.last() + 1) / scale - BasinTop)
    }

    private fun theHintSharesTheTextsLine(fontScale: Float) =
        runComposeUiTest(testTimeout = SlowUiTest) {
            field(fontScale = fontScale)
            val layouts = mutableListOf<TextLayoutResult>()
            search().performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val text = layouts.single()

            val baseline = 30f + (text.firstBaseline - text.size.height / 2f) / Screen
            val size = text.layoutInput.density.fontScale * 18f
            assertEquals(baseline, hint().endInclusive, 1f)
            val tall = hint().endInclusive - hint().start
            assertTrue(tall <= size, "$tall dp tall beside letters of scale ${size / 18f}")
        }

    @Test fun theHintSharesTheTextsLine() = theHintSharesTheTextsLine(1f)

    @Test fun theHintSharesTheTextsLineAtTwiceTheTextSize() = theHintSharesTheTextsLine(2f)

    @Test
    fun aThemeChangeDuringADrainPicturesTheLettersUnderWay() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = field(initial = "Çé", still = false)
            mainClock.autoAdvance = false
            tap()
            mainClock.advanceTimeBy(200)
            val light = kept.look

            night = true
            mainClock.advanceTimeUntil(5_000) { kept.look !== light }

            val letters = runOnIdle { state.plug.batches.single().letters }
            assertEquals(2, letters.size)
            for (letter in letters) assertTrue(kept.look!!.sprites.has(letter.piece))
        }

    @Test
    fun thePlugIsRingedForKeysOnly() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            lateinit var input: InputModeManager
            val state = field { input = LocalInputModeManager.current }
            val link = SinkPlugColors.Light.link

            // Half way up the ring's outer side, where the screen is all there is behind it.
            fun ringed(): Boolean {
                val bounds = plug().getBoundsInRoot()
                val at = onRoot().captureToImage().toPixelMap()
                val color = at[((bounds.right.value + 2f) * Screen).toInt(), (70 * Screen).toInt()]
                return abs(color.blue - color.red) > abs(link.blue - link.red) * .3f
            }

            plug().requestFocus()
            runOnIdle { input.requestInputMode(InputMode.Touch) }
            waitForIdle()
            assertFalse(ringed())
            runOnIdle { input.requestInputMode(InputMode.Keyboard) }
            plug().requestFocus()
            waitForIdle()
            assertTrue(ringed())
            assertEquals("sea glass", state.value)
        }

    private fun ComposeUiTest.caretShows(): Boolean {
        val caret = SinkPlugColors.Light.caret.toArgb()
        // Long enough for a blinking caret to be seen.
        repeat(40) {
            mainClock.advanceTimeBy(32)
            val pixels = search().captureToImage().toPixelMap()
            for (x in 0 until pixels.width) {
                if (pixels[x, pixels.height / 2].toArgb() == caret) return true
            }
        }
        return false
    }

    @Test
    fun theCaretIsHiddenWhileTheLettersReturn() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val state = field(still = false)
            search().performClick()
            waitForIdle()
            mainClock.autoAdvance = false
            tap()
            mainClock.advanceTimeBy(1500)
            assertTrue(caretShows(), "no caret in the empty field")

            tap()
            mainClock.advanceTimeBy(64)
            assertTrue(state.caretHidden)
            val pixels = search().captureToImage().toPixelMap()
            val caret = SinkPlugColors.Light.caret.toArgb()
            for (x in 0 until pixels.width) {
                assertTrue(pixels[x, pixels.height / 2].toArgb() != caret, "caret at $x")
            }

            mainClock.advanceTimeBy(1500)
            assertFalse(state.caretHidden)
            assertTrue(caretShows(), "the caret did not come back")
        }

    private fun fits(width: Int, height: Int, fontScale: Float) =
        runComposeUiTest(testTimeout = SlowUiTest) {
            field(initial = Long, width = width, height = height, fontScale = fontScale)
            val screen = onRoot().getBoundsInRoot()
            for (tag in listOf("search", "plug")) {
                val bounds = onNodeWithTag(tag).getBoundsInRoot()
                assertTrue(bounds.left >= screen.left && bounds.right <= screen.right, "$tag")
                assertTrue(bounds.bottom <= screen.bottom, "$tag below the screen")
                assertEquals(60.dp, bounds.height)
            }
            val layouts = mutableListOf<TextLayoutResult>()
            search().performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertTrue(layouts.single().size.height <= 60 * Screen)
        }

    @Test fun itFitsASmallPhoneAtTwiceTheTextSize() = fits(320, 568, fontScale = 2f)

    @Test fun itFitsAShortWideStage() = fits(640, 270, fontScale = 2f)
}
