package dev.dimvlachos.lab.core.presentation.components.pianoroll

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import dev.dimvlachos.lab.core.platform.LocalSoundOn
import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.speech.SpeechRenderer
import dev.dimvlachos.lab.core.platform.speech.SpokenSentence
import dev.dimvlachos.lab.core.platform.speech.VoicePcm
import dev.dimvlachos.lab.core.platform.speech.VoicePlayer
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.core.presentation.ui.PianoRollCaseColors
import dev.dimvlachos.lab.core.presentation.ui.PianoRollColors
import kotlin.coroutines.CoroutineContext
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.awaitCancellation

@OptIn(ExperimentalTestApi::class)
class PianoRollListenUiTest {
    private val head = RollHead(TestArticle.Kicker, TestArticle.Title, TestArticle.Byline)

    private fun newState() = PianoRollState(RollScore.estimated(TestArticle.Paragraphs))

    private class Input(mode: InputMode) : InputModeManager {
        override var inputMode by mutableStateOf(mode)

        override fun requestInputMode(inputMode: InputMode): Boolean {
            this.inputMode = inputMode
            return true
        }
    }

    private class Player : VoicePlayer {
        var released = false
        override val position: Float? = null
        override val stamped = false
        override var onInterrupted: () -> Unit = {}

        override fun play(from: Float) = Unit

        override fun pause() = Unit

        override fun setVolume(v: Float) = Unit

        override fun release() {
            released = true
        }

        override fun watchHeadphones(on: Boolean) = Unit
    }

    private object SlowRenderer : SpeechRenderer {
        override suspend fun render(sentences: List<String>): List<SpokenSentence>? =
            awaitCancellation()

        override fun close() = Unit
    }

    private fun ComposeUiTest.page(
        state: PianoRollState,
        reducedMotion: Boolean = false,
        soundOn: Boolean = true,
        renderer: SpeechRenderer? = null,
        back: DirectNavigationEventInput? = null,
        input: InputModeManager = Input(InputMode.Touch),
        kept: PianoRollKept = PianoRollKept(),
        painting: CoroutineContext = Dispatchers.Default,
        onEvent: (PianoRollEvent) -> Unit = {},
    ) {
        setContent {
            val owner = rememberNavigationEventDispatcherOwner(parent = null)
            DisposableEffect(owner) {
                back?.let { owner.navigationEventDispatcher.addInput(it) }
                onDispose { back?.let { owner.navigationEventDispatcher.removeInput(it) } }
            }
            CompositionLocalProvider(
                LocalNavigationEventDispatcherOwner provides owner,
                LocalSoundOn provides soundOn,
                LocalInputModeManager provides input,
            ) {
                Box(Modifier.size(400.dp, 700.dp)) {
                    if (renderer == null) {
                        PianoRollListen(
                            state,
                            head,
                            TestArticle.Paragraphs,
                            reducedMotion = reducedMotion,
                            kept = kept,
                            painting = painting,
                            onEvent = onEvent,
                        )
                    } else {
                        PianoRollListen(
                            state,
                            head,
                            TestArticle.Paragraphs,
                            reducedMotion = reducedMotion,
                            kept = kept,
                            painting = painting,
                            renderer = renderer,
                            onEvent = onEvent,
                        )
                    }
                }
            }
        }
        waitForIdle()
        mainClock.autoAdvance = false
    }

    private fun ComposeUiTest.advance(ms: Long) {
        mainClock.advanceTimeBy(ms)
        mainClock.advanceTimeByFrame()
    }

    private fun ComposeUiTest.press(label: String) {
        onNodeWithContentDescription(label).performClick()
        advance(50)
    }

    private fun ComposeUiTest.said(): String =
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsProperties.Text)
            ?.firstOrNull()
            ?.text
            .orEmpty()

    @Test
    fun theArticleIsReadableText() = runComposeUiTest {
        page(newState())
        onNodeWithText("Lamplight Reader").assertExists()
        for (paragraph in TestArticle.Paragraphs) {
            onNodeWithText(paragraph).assertExists()
        }
        onNodeWithContentDescription("Listen to this article").assertExists()
        onNodeWithContentDescription("Done, back to the article").assertDoesNotExist()
    }

    @Test
    fun aSwappedStateSaysItsOwnArticle() = runComposeUiTest {
        val other = listOf("A kite got loose over Tulsa.", "Nobody went to fetch it.")
        var shown by mutableStateOf(newState() to TestArticle.Paragraphs)
        setContent {
            Box(Modifier.size(400.dp, 700.dp)) {
                PianoRollListen(shown.first, head, shown.second)
            }
        }
        waitForIdle()
        shown = PianoRollState(RollScore.estimated(other)) to other
        waitForIdle()
        for (paragraph in other) {
            onNodeWithText(paragraph).assertExists()
        }
        onNodeWithText(TestArticle.Paragraphs.first()).assertDoesNotExist()
    }

    @Test
    fun aScreenReaderCanScrollTheArticle() = runComposeUiTest {
        val state = newState()
        page(state)
        onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy)).performSemanticsAction(
            SemanticsActions.ScrollBy,
        ) {
            it(0f, 120f * density.density)
        }
        advance(50)
        assertEquals(120f, state.scroll, .5f)
    }

    @Test
    fun listenDragTapAndDoneByTouch() = runComposeUiTest {
        val state = newState()
        page(state)
        press("Listen to this article")
        assertEquals(PianoRollMode.Roll, state.mode)
        advance(8_000)
        assertEquals(1f, state.m)
        assertTrue(state.playing)

        val canvas = onNodeWithTag("pianoroll.canvas")
        canvas.performTouchInput { down(Offset(200.dp.toPx(), 290.dp.toPx())) }
        val held = state.pos
        canvas.performTouchInput { repeat(10) { moveBy(Offset(0f, 15.dp.toPx())) } }
        assertEquals(held - 150 / RollPace, state.pos, .02f)
        canvas.performTouchInput {
            advanceEventTime(200)
            up()
        }
        assertTrue(state.playing)
        advance(3_000)

        canvas.performTouchInput { click(Offset(200.dp.toPx(), 330.dp.toPx())) }
        advance(500)
        assertFalse(state.playing)
        assertTrue(said().startsWith("Paused at: "), said())

        press("Done, back to the article")
        advance(2_000)
        assertEquals(PianoRollMode.Article, state.mode)
        assertEquals(0f, state.m)
        onNodeWithContentDescription("Resume listening").assertExists()
    }

    @Test
    fun aDragOnTheArticleScrollsIt() = runComposeUiTest {
        val state = newState()
        page(state)
        onNodeWithTag("pianoroll.canvas").performTouchInput {
            down(Offset(200.dp.toPx(), 400.dp.toPx()))
            moveBy(Offset(0f, -100.dp.toPx()))
            advanceEventTime(200)
            up()
        }
        advance(100)
        assertEquals(100f, state.scroll, .5f)
        assertEquals(PianoRollMode.Article, state.mode)
    }

    @Test
    fun everyControlWorksForAScreenReader() = runComposeUiTest {
        val state = newState()
        page(state)
        fun act(label: String) {
            onNodeWithContentDescription(label).performSemanticsAction(SemanticsActions.OnClick)
            advance(100)
        }
        act("Listen to this article")
        assertTrue(said().startsWith("Listening. When the Orpheum Cafe"), said())
        advance(12_000)
        act("Pause")
        assertFalse(state.playing)
        act("Play")
        assertTrue(state.playing)
        assertEquals("Playing", said())
        advance(1_000)
        val at = state.pos
        act("Rewind 10 seconds")
        assertEquals("Back 10 seconds", said())
        advance(2_000)
        assertTrue(state.pos < at - 6, "${state.pos} from $at")
        act("Done, back to the article")
        assertEquals(PianoRollMode.Article, state.mode)
        assertTrue(said().startsWith("Back in the article"), said())
    }

    @Test
    fun theSliderSaysTheSentenceAndSeeksByWord() = runComposeUiTest {
        val state = newState()
        page(state)
        press("Listen to this article")
        advance(3_000)
        val paper = onNodeWithTag("pianoroll.paper")
        fun says(text: String) =
            paper.assert(
                SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text),
            )
        says(state.score.sentenceText(state.word))
        paper.performSemanticsAction(SemanticsActions.SetProgress) { it(40f) }
        advance(4_000)
        assertFalse(state.playing)
        assertEquals(40, state.word)
        says(state.score.sentenceText(40))
    }

    @Test
    fun arrowKeysStepWordsSpacePlaysAndEscapeLeaves() = runComposeUiTest {
        val state = newState()
        page(state, input = Input(InputMode.Keyboard))
        onNodeWithContentDescription("Listen to this article")
            .performSemanticsAction(SemanticsActions.OnClick)
        advance(6_000)
        val paper = onNodeWithTag("pianoroll.paper")
        paper.assertIsFocused()
        val from = state.word
        paper.performKeyInput { pressKey(Key.DirectionDown) }
        advance(3_000)
        assertFalse(state.playing)
        assertEquals(from + 1, state.word)
        paper.performKeyInput { pressKey(Key.DirectionUp) }
        advance(3_000)
        assertEquals(from, state.word)
        paper.performKeyInput { pressKey(Key.Spacebar) }
        advance(100)
        assertTrue(state.playing)
        paper.performKeyInput { pressKey(Key.Spacebar) }
        advance(100)
        assertFalse(state.playing)
        paper.performKeyInput { pressKey(Key.Escape) }
        advance(2_000)
        assertEquals(PianoRollMode.Article, state.mode)
        onNodeWithContentDescription("Resume listening").assertIsFocused()
    }

    @Test
    fun aBackSwipeFoldsTheRollAndCanBeCalledOff() = runComposeUiTest {
        val state = newState()
        val input = DirectNavigationEventInput()
        page(state, back = input)
        press("Listen to this article")
        advance(6_000)
        runOnUiThread {
            input.backStarted(NavigationEvent(NavigationEvent.EDGE_LEFT, progress = 0f))
            input.backProgressed(NavigationEvent(NavigationEvent.EDGE_LEFT, progress = .5f))
        }
        advance(100)
        assertEquals(.5f, state.m, .01f)
        runOnUiThread { input.backCancelled() }
        advance(2_000)
        assertEquals(1f, state.m)
        assertEquals(PianoRollMode.Roll, state.mode)
        runOnUiThread {
            input.backStarted(NavigationEvent(NavigationEvent.EDGE_LEFT, progress = 0f))
            input.backProgressed(NavigationEvent(NavigationEvent.EDGE_LEFT, progress = .8f))
            input.backCompleted()
        }
        advance(2_000)
        assertEquals(PianoRollMode.Article, state.mode)
        assertEquals(0f, state.m)
    }

    @Test
    fun withReducedMotionTheMorphIsInstant() = runComposeUiTest {
        val state = newState()
        page(state, reducedMotion = true)
        press("Listen to this article")
        assertEquals(1f, state.m)
        press("Done, back to the article")
        assertEquals(0f, state.m)
    }

    @Test
    fun thePlayerSaysWhatItPlays() = runComposeUiTest {
        page(newState(), soundOn = false)
        press("Listen to this article")
        advance(500)
        onNodeWithText("Sound off").assertExists()
    }

    @Test
    fun withNoVoiceThePlayerSaysNotes() = runComposeUiTest {
        page(newState())
        press("Listen to this article")
        advance(500)
        onNodeWithText("Notes").assertExists()
    }

    @Test
    fun thePillWaitsForTheVoiceThenPlaysNotes() = runComposeUiTest {
        val state = newState()
        page(state, renderer = SlowRenderer)
        advance(100)
        val idle = onNodeWithTag("pianoroll.listen").fetchSemanticsNode().size.width
        press("Listen to this article")
        assertTrue(state.warming)
        assertEquals(PianoRollMode.Article, state.mode)
        advance(500)
        val waiting = onNodeWithTag("pianoroll.listen").fetchSemanticsNode().size.width
        assertTrue(waiting > idle, "$waiting is not wider than $idle")
        assertEquals("Warming up the voice", said())
        onNodeWithContentDescription("Warming up the voice").assertExists()
        advance(4_500)
        assertEquals(PianoRollMode.Roll, state.mode)
        onNodeWithText("Notes").assertExists()
    }

    private fun ComposeUiTest.paperValue(): Int =
        onNodeWithTag("pianoroll.paper")
            .fetchSemanticsNode()
            .config[SemanticsProperties.ProgressBarRangeInfo]
            .current
            .roundToInt()

    // What a screen reader's raise does: one step from the value it was told.
    private fun ComposeUiTest.raise() {
        val to = paperValue() + 1f
        onNodeWithTag("pianoroll.paper").performSemanticsAction(SemanticsActions.SetProgress) {
            it(to)
        }
        mainClock.advanceTimeByFrame()
    }

    @Test
    fun quickRaisesEachMoveOneWord() = runComposeUiTest {
        val state = newState()
        page(state)
        press("Listen to this article")
        advance(6_000)
        runOnUiThread { state.toggle(false) }
        advance(2_000)
        val from = state.word
        repeat(3) { raise() }
        advance(4_000)
        assertEquals(from + 3, state.word)
    }

    @Test
    fun aRaiseWhilePlayingStepsFromTheWordAtTheBar() = runComposeUiTest {
        val state = newState()
        page(state)
        press("Listen to this article")
        advance(5_000)
        val from = state.word
        assertTrue(from > state.score.sentences[0].first + 1)
        raise()
        advance(4_000)
        assertFalse(state.playing)
        assertEquals(from + 1, state.word)
    }

    @Test
    fun whilePlayingThePapersValueChangesOncePerSentence() = runComposeUiTest {
        val state = newState()
        page(state)
        press("Listen to this article")
        advance(3_000)
        val values = mutableSetOf<Int>()
        val sentences = mutableSetOf<Int>()
        repeat(60) {
            advance(150)
            values += paperValue()
            sentences += state.score.words[state.word].sentence
        }
        assertTrue(sentences.size > 1, "$sentences")
        assertTrue(values.size <= sentences.size, "$values in $sentences")
        runOnUiThread { state.toggle(false) }
        advance(2_000)
        assertEquals(state.word, paperValue())
    }

    @Test
    fun aHeldSpaceCountsOnce() = runComposeUiTest {
        val state = newState()
        val toggles = mutableListOf<PianoRollEvent>()
        page(
            state,
            input = Input(InputMode.Keyboard),
            onEvent = {
                if (it == PianoRollEvent.Playing || it is PianoRollEvent.Paused) toggles += it
            },
        )
        press("Listen to this article")
        advance(6_000)
        val paper = onNodeWithTag("pianoroll.paper")
        paper.performKeyInput {
            keyDown(Key.Spacebar)
            advanceEventTime(800)
            keyUp(Key.Spacebar)
        }
        advance(100)
        assertEquals(1, toggles.size, "$toggles")
        paper.performKeyInput { pressKey(Key.Spacebar) }
        advance(100)
        assertEquals(2, toggles.size, "$toggles")
    }

    @Test
    fun afterATouchNoFocusMovesAndNoRingIsDrawn() = runComposeUiTest {
        val state = newState()
        page(state)
        press("Listen to this article")
        advance(3_000)
        onNodeWithTag("pianoroll.paper").assertIsNotFocused()
        press("Done, back to the article")
        advance(2_000)
        onNodeWithContentDescription("Resume listening").assertIsNotFocused()
    }

    // The pixel three dp left of the node, half way down it: where its ring runs.
    private fun ComposeUiTest.ringBeside(node: SemanticsNodeInteraction): Boolean {
        val bounds = node.fetchSemanticsNode().boundsInRoot
        val x = (bounds.left - 3 * density.density).roundToInt()
        val y = bounds.center.y.roundToInt()
        return onRoot().captureToImage().toPixelMap()[x, y] == PianoRollColors.Dark.focusRing
    }

    @Test
    fun theKeyboardsFocusIsDrawnAsARing() = runComposeUiTest {
        val state = newState()
        val input = Input(InputMode.Keyboard)
        page(state, input = input)
        val listen = onNodeWithContentDescription("Listen to this article")
        assertFalse(ringBeside(listen))
        listen.performSemanticsAction(SemanticsActions.RequestFocus)
        advance(100)
        assertTrue(ringBeside(listen))
        listen.performSemanticsAction(SemanticsActions.OnClick)
        advance(3_000)
        val paper = onNodeWithTag("pianoroll.paper")
        paper.assertIsFocused()
        assertTrue(ringBeside(paper))
        val done = onNodeWithContentDescription("Done, back to the article")
        done.performSemanticsAction(SemanticsActions.RequestFocus)
        advance(100)
        assertTrue(ringBeside(done))
        assertFalse(ringBeside(paper))
        runOnUiThread { input.inputMode = InputMode.Touch }
        advance(100)
        assertFalse(ringBeside(done))
    }

    @Test
    fun aHeldKeyOnAButtonActsOnceAndOnlyAsThatButton() = runComposeUiTest {
        val state = newState()
        val events = mutableListOf<PianoRollEvent>()
        page(
            state,
            input = Input(InputMode.Keyboard),
            onEvent = { if (it !is PianoRollEvent.Reached) events += it },
        )
        press("Listen to this article")
        advance(6_000)
        fun held(label: String, key: Key): List<PianoRollEvent> {
            val button = onNodeWithContentDescription(label)
            button.performSemanticsAction(SemanticsActions.RequestFocus)
            advance(100)
            events.clear()
            button.performKeyInput {
                keyDown(key)
                advanceEventTime(800)
                keyUp(key)
            }
            advance(100)
            return events.toList()
        }
        for (key in listOf(Key.Spacebar, Key.Enter)) {
            val paused = held("Pause", key)
            assertTrue(paused.singleOrNull() is PianoRollEvent.Paused, "Pause: $paused")
            assertEquals(listOf<PianoRollEvent>(PianoRollEvent.Playing), held("Play", key))
            assertEquals(
                listOf<PianoRollEvent>(PianoRollEvent.Rewound),
                held("Rewind 10 seconds", key),
            )
            advance(3_000)
            val closed = held("Done, back to the article", key)
            assertTrue(closed.singleOrNull() is PianoRollEvent.Closed, "Done: $closed")
            advance(2_000)
            press("Resume listening")
            advance(3_000)
        }
    }

    private fun contrast(a: Color, b: Color): Float {
        val (low, high) = listOf(a.luminance(), b.luminance()).sorted()
        return (high + .05f) / (low + .05f)
    }

    @Test
    fun theLightThemesFocusRingStandsOutFromWhatItSurrounds() {
        val light = PianoRollColors.Light
        val around = listOf(light.background, light.paper, light.card, PianoRollCaseColors.walnut)
        for (under in around) {
            val found = contrast(light.focusRing, under)
            assertTrue(found >= 3, "$found on $under")
        }
    }

    private val head2 = RollHead("Short read", listOf("Another", "Title"), "Someone else")

    @Test
    fun aChangedTitleBakesItsOwnSprites() = runComposeUiTest {
        val state = newState()
        val kept = PianoRollKept()
        var shown by mutableStateOf(head)
        setContent {
            Box(Modifier.size(400.dp, 700.dp)) {
                PianoRollListen(state, shown, TestArticle.Paragraphs, kept = kept)
            }
        }
        waitUntil(timeoutMillis = 10_000) { kept.sprites != null }
        val first = kept.sprites?.second
        shown = head2
        waitUntil(timeoutMillis = 10_000) { kept.sprites?.second !== first }
    }

    // Holds the sprites' baking back until the test lets it run.
    private class Held : CoroutineDispatcher() {
        private val waiting = mutableListOf<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            waiting += block
        }

        fun run() {
            while (waiting.isNotEmpty()) waiting.removeAt(0).run()
        }
    }

    @Test
    fun aThemeChangeKeepsTheOldPageUntilTheNewOneIsPainted() = runComposeUiTest {
        val state = newState()
        val painting = Held()
        var dark by mutableStateOf(false)
        setContent {
            LabTheme(darkTheme = dark) {
                Box(Modifier.size(400.dp, 700.dp)) {
                    PianoRollListen(state, head, TestArticle.Paragraphs, painting = painting)
                }
            }
        }
        waitForIdle()
        runOnUiThread { painting.run() }
        waitForIdle()
        mainClock.autoAdvance = false
        fun page() = onRoot().captureToImage().toPixelMap()
        val light = page()
        assertTrue(light[5, 5].luminance() > .8f, "${light[5, 5]}")
        dark = true
        repeat(5) {
            mainClock.advanceTimeByFrame()
            assertContentEquals(light.buffer, page().buffer, "Changed before it was painted")
        }
        runOnUiThread { painting.run() }
        repeat(2) { mainClock.advanceTimeByFrame() }
        val painted = page()
        for (y in listOf(5, painted.height / 2, painted.height - 5)) {
            assertTrue(painted[5, y].luminance() < .2f, "${painted[5, y]} at $y")
        }
    }

    @Test
    fun aSwappedStateGetsItsOwnPlayer() = runComposeUiTest {
        val players = mutableListOf<Player>()
        val kept = keptVoice()
        var state by mutableStateOf(newState())
        var current: VoicePlayer? = null
        setContent {
            Box(Modifier.size(400.dp, 700.dp)) {
                PianoRollListen(
                    state,
                    head,
                    TestArticle.Paragraphs,
                    kept = kept,
                    renderer = SlowRenderer,
                    voicePlayer = { pcm ->
                        remember(pcm) { Player().also(players::add) }.also { current = it }
                    },
                )
            }
        }
        waitForIdle()
        state = newState()
        waitForIdle()
        assertFalse((current as Player).released)
        assertTrue(players.first().released)
    }

    @Test
    fun aNoteTakesItsClipAndRateFromThePitch() {
        assertEquals(Sound.PianoRollNote1 to 1f, pianoRollNote(0f))
        assertEquals(Sound.PianoRollNote2 to 1f, pianoRollNote(5 / 14f))
        assertEquals(Sound.PianoRollNote3 to 1f, pianoRollNote(10 / 14f))
        assertEquals(Sound.PianoRollNote3 to 1.68f, pianoRollNote(1f))
    }

    @OptIn(InternalComposeTracingApi::class)
    private class Composed : CompositionTracer {
        private val names = mutableListOf<String>()

        override fun isTraceInProgress() = true

        override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
            if ("(PianoRollListen.kt:" !in info) return
            names += info.substringBefore(" (").substringAfterLast('.')
        }

        override fun traceEventEnd() = Unit

        fun take(): List<String> = names.toList().also { names.clear() }
    }

    @OptIn(InternalComposeTracingApi::class)
    private fun tracing(block: (Composed) -> Unit) {
        val composed = Composed()
        Composer.setTracer(composed)
        try {
            block(composed)
        } finally {
            Composer.setTracer(null)
        }
    }

    private fun ComposeUiTest.act(label: String) {
        onNodeWithContentDescription(label).performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun ComposeUiTest.frames(count: Int) = repeat(count) { mainClock.advanceTimeByFrame() }

    private fun assertNoneWhole(composed: List<String>) =
        assertTrue(composed.none { it == "PianoRollListen" || it == "Page" }, "$composed")

    // Everything on the page that a screen reader, a key or a finger can find.
    private fun ComposeUiTest.nodeIds(): List<Int> =
        onAllNodes(SemanticsMatcher("any") { true }).fetchSemanticsNodes().map { it.id }

    // The tap's own frame only starts the move; the ones after it build a little each.
    private fun ComposeUiTest.assertSwapsAfterTheTap(composed: Composed, label: String) {
        val nodes = setOf("PaperSlider", "RollButton", "Said")
        // These put nothing on the page.
        val quiet =
            setOf(
                "BackToArticle",
                "SwapControls",
                "KeepStatus",
                "KeepTold",
                "KeepLayout",
                "MeasureAhead",
            )
        val before = nodeIds()
        composed.take()
        act(label)
        frames(1)
        val first = composed.take()
        assertTrue(first.isNotEmpty(), label)
        assertEquals(emptyList(), first.filter { it !in quiet }, label)
        assertEquals(before, nodeIds(), label)
        val frames =
            List(8) {
                frames(1)
                composed.take()
            }
        assertTrue(frames.first().any { it in nodes }, "$label: $frames")
        assertNoneWhole(frames.flatten())
        for (frame in frames) {
            assertTrue(frame.count { it in nodes } <= 3, "$label: $frames")
        }
        advance(4_000)
    }

    private fun keptVoice() =
        PianoRollKept().apply {
            voice = SpokenRoll(newState().score, VoicePcm(1000, ShortArray(1000)), 0)
        }

    @Test
    fun theFrameAfterListenOnlyStartsTheMove() = runComposeUiTest {
        val state = newState()
        val kept = keptVoice()
        page(state, kept = kept, painting = Dispatchers.Unconfined)
        advance(500)
        tracing { composed ->
            assertSwapsAfterTheTap(composed, "Listen to this article")
            assertEquals(kept.voice?.score, state.score)
            act("Done, back to the article")
            advance(4_000)
            assertSwapsAfterTheTap(composed, "Resume listening")
        }
    }

    @Test
    fun theFrameAfterDoneOnlyStartsTheMove() = runComposeUiTest {
        val state = newState()
        page(state, kept = keptVoice(), painting = Dispatchers.Unconfined)
        advance(500)
        tracing { composed ->
            for (playing in listOf(true, false)) {
                onNodeWithTag("pianoroll.listen").performSemanticsAction(SemanticsActions.OnClick)
                advance(6_000)
                if (!playing) act("Pause")
                advance(4_000)
                assertEquals(playing, state.playing)
                assertSwapsAfterTheTap(composed, "Done, back to the article")
            }
        }
    }

    @Test
    fun waitingForTheVoiceLeavesThePageAlone() = runComposeUiTest {
        val state = newState()
        page(state, renderer = SlowRenderer, painting = Dispatchers.Unconfined)
        advance(500)
        tracing { composed ->
            act("Listen to this article")
            frames(1)
            assertTrue(state.warming)
            advance(4_500)
            assertEquals(PianoRollMode.Roll, state.mode)
            val trace = composed.take()
            assertTrue("ListenButton" in trace, "$trace")
            assertNoneWhole(trace)
        }
    }

    private fun ComposeUiTest.controls(): List<String> =
        onAllNodes(
                SemanticsMatcher("said by a screen reader") {
                    SemanticsProperties.LiveRegion !in it.config
                },
            )
            .fetchSemanticsNodes()
            .mapNotNull {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
                    ?: it.config.getOrNull(SemanticsProperties.Text)?.joinToString()
            }

    private fun ComposeUiTest.controlsAfterEachFrame(): List<List<String>> =
        List(8) {
            frames(1)
            controls()
        }

    @Test
    fun theControlsSwapInOrderFromTheFrameAfterTheTap() = runComposeUiTest {
        val state = newState()
        page(state, soundOn = false)
        val article = controls()
        val header = article.first()
        val text = article.subList(1, article.lastIndex)
        val listen = article.last()
        val paper = "Paper roll, position in the article"
        val voice = "Sound off"
        val rewind = "Rewind 10 seconds"
        val done = "Done, back to the article"
        runOnUiThread { state.listen() }
        assertEquals(
            listOf(
                article,
                listOf(header, paper) + text + listen,
                listOf(header, paper, "Pause") + text,
                listOf(header, paper, "Pause", done) + text,
                listOf(header, paper, voice, rewind, "Pause", done) + text,
                listOf(header, paper, voice, rewind, "Pause", done),
                listOf(header, paper, voice, rewind, "Pause", done),
                listOf(header, paper, voice, rewind, "Pause", done),
            ),
            controlsAfterEachFrame(),
        )
        advance(4_000)
        runOnUiThread { state.done() }
        val resume = "Resume listening"
        assertEquals(
            listOf(
                listOf(header, paper, voice, rewind, "Play", done),
                listOf(header, paper, voice, rewind, done, resume),
                listOf(header, voice, rewind, done, resume),
                listOf(header, voice, rewind, resume),
                listOf(header, resume),
                listOf(header) + text.take(3) + resume,
                listOf(header) + text + resume,
                listOf(header) + text + resume,
            ),
            controlsAfterEachFrame(),
        )
    }

    @Test
    fun turningRoundAtAnyFrameLeavesTheRightControls() = runComposeUiTest {
        val state = newState()
        page(state, soundOn = false)
        val article = controls()
        assertEquals(7, article.size, "$article")
        for (count in 0..8) {
            runOnUiThread { state.listen() }
            frames(count)
            runOnUiThread { state.done() }
            advance(1_000)
            assertEquals(article, controls(), "after $count frames")
        }
        runOnUiThread { state.listen() }
        advance(100)
        val roll =
            listOf(
                "Lamplight Reader",
                "Paper roll, position in the article",
                "Sound off",
                "Rewind 10 seconds",
                "Pause",
                "Done, back to the article",
            )
        assertEquals(roll, controls())
        advance(3_000)
        for (count in 0..8) {
            runOnUiThread { state.done() }
            frames(count)
            runOnUiThread { state.listen() }
            advance(1_000)
            assertEquals(roll, controls(), "after $count frames")
        }
    }

    @Test
    fun aControlOnItsWayOutDoesNothing() = runComposeUiTest {
        val state = newState()
        page(state)
        act("Listen to this article")
        frames(1)
        val scroll = state.scroll
        onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy)).performSemanticsAction(
            SemanticsActions.ScrollBy,
        ) {
            it(0f, 120f * density.density)
        }
        assertEquals(scroll, state.scroll)
        advance(6_000)
        act("Done, back to the article")
        frames(1)
        act("Rewind 10 seconds")
        assertFalse(state.seeking)
        act("Done, back to the article")
        advance(2_000)
        assertEquals(PianoRollMode.Article, state.mode)
        onNodeWithContentDescription("Rewind 10 seconds").assertDoesNotExist()
    }

    @Test
    fun aSecondTapOnListenWhileItIsStillShownChangesNothing() = runComposeUiTest {
        val state = newState()
        val events = mutableListOf<PianoRollEvent>()
        page(state, onEvent = { events += it })
        act("Listen to this article")
        repeat(2) {
            val m = state.m
            val pos = state.pos
            onNodeWithTag("pianoroll.listen").performSemanticsAction(SemanticsActions.OnClick)
            assertEquals(PianoRollMode.Roll, state.mode)
            assertTrue(state.playing)
            assertFalse(state.seeking)
            assertEquals(m, state.m)
            assertEquals(pos, state.pos)
            frames(1)
        }
        onNodeWithTag("pianoroll.listen").assertExists()
        frames(1)
        onNodeWithTag("pianoroll.listen").assertDoesNotExist()
        assertTrue(events.singleOrNull() is PianoRollEvent.Listening, "$events")
    }

    @Test
    fun aSecondTapOnTheRollsControlsWhileItClosesChangesNothing() = runComposeUiTest {
        val state = newState()
        val events = mutableListOf<PianoRollEvent>()
        page(state, onEvent = { if (it !is PianoRollEvent.Reached) events += it })
        for (playing in listOf(true, false)) {
            onNodeWithTag("pianoroll.listen").performSemanticsAction(SemanticsActions.OnClick)
            advance(6_000)
            if (!playing) act("Pause")
            events.clear()
            act("Done, back to the article")
            val pos = state.pos
            repeat(2) { frame ->
                if (frame == 1) frames(1)
                act("Play")
                act("Rewind 10 seconds")
                act("Done, back to the article")
                onNodeWithTag("pianoroll.paper").performSemanticsAction(
                    SemanticsActions.SetProgress,
                ) {
                    it(3f)
                }
                assertEquals(PianoRollMode.Article, state.mode)
                assertFalse(state.playing)
                assertFalse(state.warming)
                assertFalse(state.seeking)
                assertEquals(pos, state.pos, .1f)
            }
            advance(2_000)
            assertEquals(0f, state.m)
            assertTrue(events.singleOrNull() is PianoRollEvent.Closed, "$events")
        }
    }

    private fun ComposeUiTest.assertOneHasTheFocus(at: String) =
        assertEquals(1, onAllNodes(isFocused()).fetchSemanticsNodes().size, at)

    @Test
    fun escapeAndTheKeyboardsFocusWorkInEveryFrameOfTheOpening() = runComposeUiTest {
        val state = newState()
        page(state, input = Input(InputMode.Keyboard))
        val listen = onNodeWithTag("pianoroll.listen")
        listen.performSemanticsAction(SemanticsActions.RequestFocus)
        for (count in 0..8) {
            listen.performSemanticsAction(SemanticsActions.OnClick)
            repeat(count) {
                frames(1)
                assertOneHasTheFocus("frame $it of the opening")
            }
            if (count > 1) onNodeWithTag("pianoroll.paper").assertIsFocused()
            else listen.assertIsFocused()
            onRoot().performKeyInput { pressKey(Key.Escape) }
            assertEquals(PianoRollMode.Article, state.mode, "after $count frames")
            repeat(8) {
                frames(1)
                assertOneHasTheFocus("frame $it of the closing after $count")
                if (it > 0) listen.assertIsFocused()
            }
            advance(1_000)
        }
    }

    @Test
    fun doneByKeyboardHandsTheFocusToListen() = runComposeUiTest {
        val state = newState()
        page(state, input = Input(InputMode.Keyboard))
        act("Listen to this article")
        advance(3_000)
        val done = onNodeWithContentDescription("Done, back to the article")
        done.performSemanticsAction(SemanticsActions.RequestFocus)
        frames(1)
        done.assertIsFocused()
        done.performKeyInput { pressKey(Key.Enter) }
        assertEquals(PianoRollMode.Article, state.mode)
        repeat(8) {
            frames(1)
            assertOneHasTheFocus("frame $it")
            if (it > 0) onNodeWithTag("pianoroll.listen").assertIsFocused()
        }
    }

    @Test
    fun escapeFromPlayHandsTheFocusToListen() = runComposeUiTest {
        val state = newState()
        page(state, input = Input(InputMode.Keyboard))
        act("Listen to this article")
        advance(3_000)
        val play = onNodeWithContentDescription("Pause")
        play.performSemanticsAction(SemanticsActions.RequestFocus)
        frames(1)
        play.assertIsFocused()
        play.performKeyInput { pressKey(Key.Escape) }
        assertEquals(PianoRollMode.Article, state.mode)
        repeat(8) {
            frames(1)
            if (it > 0) {
                assertOneHasTheFocus("frame $it")
                onNodeWithTag("pianoroll.listen").assertIsFocused()
            }
        }
    }

    // Laying a score out walks its words, and nothing else walks one the roll does not have yet.
    private class Walked(private val words: List<RollWord>) : AbstractList<RollWord>() {
        var walked = false

        override val size
            get() = words.size

        override fun get(index: Int) = words[index]

        override fun iterator(): Iterator<RollWord> {
            walked = true
            return words.iterator()
        }
    }

    @Test
    fun theVoicesLayoutIsNotMadeAheadWhileTheRollIsOpen() = runComposeUiTest {
        val state = newState()
        val plain = newState().score
        val words = Walked(plain.words)
        val score = RollScore(words, plain.sentences, plain.total, RollSource.Voice)
        val kept =
            PianoRollKept().apply { voice = SpokenRoll(score, VoicePcm(1000, ShortArray(1000)), 0) }
        // The voice comes in on a roll that is already open.
        state.layout(testLayout(RollStage(400f, 700f)))
        state.listen()
        state.toggle(false)
        page(state, kept = kept, painting = Dispatchers.Unconfined)
        advance(3_000)
        assertEquals(PianoRollMode.Roll, state.mode)
        assertFalse(words.walked)
        act("Done, back to the article")
        advance(3_000)
        assertTrue(words.walked)
    }

    @Test
    fun backWorksFromTheFirstFrameOfTheOpening() = runComposeUiTest {
        val state = newState()
        val input = DirectNavigationEventInput()
        page(state, back = input)
        for (count in 1..8) {
            act("Listen to this article")
            frames(count)
            runOnUiThread {
                input.backStarted(NavigationEvent(NavigationEvent.EDGE_LEFT, progress = 0f))
                input.backCompleted()
            }
            assertEquals(PianoRollMode.Article, state.mode, "after $count frames")
            advance(1_000)
        }
    }
}
