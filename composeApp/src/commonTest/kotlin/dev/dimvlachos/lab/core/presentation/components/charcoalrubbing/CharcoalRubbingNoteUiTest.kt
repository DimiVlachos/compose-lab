package dev.dimvlachos.lab.core.presentation.components.charcoalrubbing

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.dimvlachos.lab.core.presentation.ui.CharcoalRubbingColors
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

private val Content =
    CharcoalRubbingPageContent(
        title = "Vermont, day three",
        date = "Saturday, October 10",
        opening = "On the east railing, under the maple:",
        closing = "Ask June if she has the old photo.",
        caption = "Photo · 2:14 PM",
        plaque =
            listOf("WREN MILL BRIDGE", "LAID BY HAND, 1887", "IT HAS OUTLASTED", "ELEVEN FLOODS"),
    )

private val AllFour = Content.plaque.joinToString("\n")

private class Screen(val state: CharcoalRubbingNoteState, width: Dp, height: Dp) {
    val back = DirectNavigationEventInput()
    val keyboard = Keyboard()
    var insetsHandedOut by mutableStateOf(0)
    var left = 0
    var width by mutableStateOf(width)
    var height by mutableStateOf(height)
    var bare = false
    var compositions = 0
    var touches = 0
    lateinit var focus: FocusManager
    val texts = TextDensity()
}

// The note adds to the modifier it is given each time it is composed, and only then.
private class Counted(private val screen: Screen) : Modifier {
    override fun <R> foldIn(initial: R, operation: (R, Modifier.Element) -> R): R = initial

    override fun <R> foldOut(initial: R, operation: (Modifier.Element, R) -> R): R = initial

    override fun any(predicate: (Modifier.Element) -> Boolean): Boolean = false

    override fun all(predicate: (Modifier.Element) -> Boolean): Boolean = true

    override fun then(other: Modifier): Modifier {
        screen.compositions++
        return Modifier.fillMaxSize().then(other)
    }
}

// Laying out text reads the font scale; placing what is already laid out doesn't.
private class TextDensity : Density {
    var texts = 0

    override val density = 1f

    override val fontScale: Float
        get() {
            texts++
            return 1f
        }
}

private class Keyboard : WindowInsets {
    var height by mutableStateOf(0)

    override fun getBottom(density: Density): Int = height

    override fun getTop(density: Density): Int = 0

    override fun getLeft(density: Density, layoutDirection: LayoutDirection): Int = 0

    override fun getRight(density: Density, layoutDirection: LayoutDirection): Int = 0
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.show(
    width: Dp = 412.dp,
    height: Dp = 740.dp,
    reducedMotion: Boolean = true,
): Screen {
    val screen = Screen(CharcoalRubbingNoteState(Content), width, height)
    setContent {
        screen.focus = LocalFocusManager.current
        val owner = rememberNavigationEventDispatcherOwner(parent = null)
        DisposableEffect(owner) {
            owner.navigationEventDispatcher.addInput(screen.back)
            onDispose { owner.navigationEventDispatcher.removeInput(screen.back) }
        }
        CompositionLocalProvider(
            LocalNavigationEventDispatcherOwner provides owner,
            LocalDensity provides screen.texts,
        ) {
            NavigationBackHandler(
                state = rememberNavigationEventState(NavigationEventInfo.None),
                isBackEnabled = true,
                onBackCompleted = { screen.left++ },
            )
            LaunchedEffect(screen) {
                snapshotFlow { screen.state.art != null && screen.state.paper() == null }
                    .collect { if (it) screen.bare = true }
            }
            Box(Modifier.requiredSize(screen.width, screen.height)) {
                CharcoalRubbingNote(
                    state = remember { screen.state },
                    colors = CharcoalRubbingColors.Light,
                    modifier = remember { Counted(screen) },
                    reducedMotion = reducedMotion,
                    onTouch = { screen.touches++ },
                    keyboardInsets =
                        remember(screen.insetsHandedOut) {
                            object : WindowInsets by screen.keyboard {}
                        },
                )
            }
        }
    }
    waitUntil(timeoutMillis = 60_000) { screen.state.ready }
    waitForIdle()
    return screen
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.act() {
    onNodeWithTag("charcoal-action").performClick()
    waitForIdle()
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.copyAll() {
    repeat(3) { act() }
}

// Both points are in the sheet's own dp; the photo starts 5 of them in from the sheet's corner.
@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.swipeSheet(screen: Screen, from: Offset, to: Offset, hold: Long = 0) {
    val zoom = screen.state.stage!!.zoom
    onNodeWithTag("charcoal-photo").performTouchInput {
        fun at(point: Offset) =
            Offset((point.x - 5f) * zoom * density, (point.y - 5f) * zoom * density)
        down(at(from))
        for (i in 1..4) moveTo(at(lerp(from, to, i / 4f)), delayMillis = 16)
        advanceEventTime(hold)
        up()
    }
    waitForIdle()
}

private fun Screen.pull(travel: Float): Pair<Offset, Offset> {
    val sheet = state.stage!!.sheet
    val from = Offset(sheet.width / 2, 8f)
    return from to from + Offset(0f, travel * sheet.height)
}

private fun Screen.peel(travel: Float): Pair<Offset, Offset> {
    val sheet = state.stage!!.sheet
    val from = Offset(sheet.width - 60f, sheet.height - 24f)
    return from to from - Offset(0f, travel * sheet.height * .92f / .88f)
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.assertSays(button: String, status: String) {
    onNodeWithTag("charcoal-action").assertTextEquals(button)
    onNodeWithTag("charcoal-status").assertTextEquals(status)
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.said(): String =
    onNodeWithTag("charcoal-said")
        .fetchSemanticsNode()
        .config
        .getOrNull(SemanticsProperties.ContentDescription)
        ?.single() ?: ""

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.fieldText(): String =
    onNodeWithTag("charcoal-field")
        .fetchSemanticsNode()
        .config[SemanticsProperties.EditableText]
        .text

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.fields(): Int =
    onAllNodesWithTag("charcoal-field").fetchSemanticsNodes().size

private fun SemanticsNodeInteraction.textLayout(): TextLayoutResult {
    val results = mutableListOf<TextLayoutResult>()
    fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(results)
    return results.single()
}

@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.settle() {
    repeat(12) { mainClock.advanceTimeBy(500) }
}

// For a stopped clock: the whole button route, with each move played out. Returns where the last
// letter's flight ends, read while it is in the air.
@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.copyAllInMotion(screen: Screen? = null): LetterTarget? {
    repeat(2) {
        onNodeWithTag("charcoal-action").performClick()
        settle()
    }
    onNodeWithTag("charcoal-action").performClick()
    mainClock.advanceTimeBy(300)
    val end = runOnUiThread { screen?.state?.landing()?.words?.last()?.last()?.target }
    settle()
    return end
}

// For a stopped clock: plays a lift frame by frame up to the one that lands the words, and returns
// how much text that frame laid out.
@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.playToLanding(screen: Screen, each: () -> Unit = {}): Int {
    repeat(600) {
        val before = screen.texts.texts
        mainClock.advanceTimeByFrame()
        waitForIdle()
        val laidOut = screen.texts.texts - before
        each()
        if (screen.state.sheet.landed) return laidOut
    }
    error("the words never landed")
}

// How much darker than the paper each of the four copied lines is on screen.
@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.inkOfLines(): List<Float> {
    val body = onNodeWithTag("charcoal-body").captureToImage().toPixelMap()
    return List(4) { line ->
        val greens =
            (24 * (line + 1) until 24 * (line + 2)).flatMap { y ->
                (0 until body.width).map { x -> body[x, y].green }
            }
        val paper = greens.max()
        greens.fold(0f) { ink, green -> ink + paper - green }
    }
}

// The last letter's flight ends on the last glyph the field draws, and that is in view.
@OptIn(ExperimentalTestApi::class)
private fun ComposeUiTest.assertLandedInView(screen: Screen, end: LetterTarget?) {
    val body = onNodeWithTag("charcoal-body").fetchSemanticsNode().boundsInRoot
    val field = onNodeWithTag("charcoal-field").fetchSemanticsNode()
    val layout = onNodeWithTag("charcoal-field").textLayout()
    val text = layout.layoutInput.text.text
    val glyph = layout.getBoundingBox(text.lastIndex)
    val top = field.positionInRoot.y
    assertTrue(top + glyph.bottom <= body.bottom + .5f, "below the note: ${top + glyph.bottom}")
    assertTrue(top + glyph.top >= body.top - .5f, "above the note")

    checkNotNull(end)
    val stage = screen.state.stage!!
    val x = (end.x * stage.zoom + stage.sheetLeft) * density.density
    val baseline = (end.baseline * stage.zoom + stage.sheetTop) * density.density
    val landsX = field.positionInRoot.x + glyph.center.x
    val landsY = top + layout.getLineBaseline(layout.getLineForOffset(text.lastIndex))
    assertTrue(
        abs(landsX - x) <= .5f && abs(landsY - baseline) <= .5f,
        "ends at $x, $baseline; the field draws it at $landsX, $landsY",
    )
}

@OptIn(ExperimentalTestApi::class)
class CharcoalRubbingNoteUiTest {
    @Test
    fun theWholeRouteRunsFromTheButtonAndSaysWhereItIs() = runComposeUiTest {
        show()
        assertSays("Copy text", "Photo · 2:14 PM")
        assertEquals(0, fields())

        act()
        assertSays("Rub it all", "Rub over the words")
        assertEquals("Paper laid over the photo. Rub over the words, or choose Rub it all.", said())

        act()
        assertSays("Lift the sheet", "Every line is up")
        assertEquals("Every line is up. Lift the sheet to copy them.", said())

        act()
        assertSays("Undo", "4 lines copied")
        assertEquals("4 lines copied into the note", said())
        assertEquals(AllFour, fieldText())

        act()
        assertSays("Lift the sheet", "Every line is up")
        assertEquals("The words go back to the sheet", said())
        assertEquals(0, fields())

        onNodeWithTag("charcoal-away").performClick()
        waitForIdle()
        assertSays("Copy text", "Photo · 2:14 PM")
        assertEquals("Paper put away", said())
    }

    @Test
    fun theBlockIsEditableOnlyOnceTheWordsHaveLanded() = runComposeUiTest {
        show(reducedMotion = false)
        mainClock.autoAdvance = false
        fun click() {
            onNodeWithTag("charcoal-action").performClick()
        }
        assertEquals(0, fields())
        click()
        settle()
        click()
        settle()
        click()
        mainClock.advanceTimeBy(300)
        assertEquals(0, fields())
        assertEquals(4, onAllNodesWithTag("charcoal-row").fetchSemanticsNodes().size)

        settle()
        assertEquals(AllFour, fieldText())
        assertEquals(0, onAllNodesWithTag("charcoal-row").fetchSemanticsNodes().size)
    }

    @Test
    fun theFieldWaitsUnseenAndIsTheSameOneAtEveryLanding() = runComposeUiTest {
        val screen = show(reducedMotion = false)
        fun tabThrough() {
            runOnUiThread { repeat(6) { screen.focus.moveFocus(FocusDirection.Next) } }
            waitForIdle()
        }
        onAllNodes(hasSetTextAction()).assertCountEquals(0)
        val opening = onNodeWithText(Content.opening).fetchSemanticsNode().boundsInRoot
        val closing = onNodeWithText(Content.closing).fetchSemanticsNode().boundsInRoot
        assertEquals(opening.bottom, closing.top)
        tabThrough()
        assertEquals(0, screen.touches)

        mainClock.autoAdvance = false
        copyAllInMotion()
        val first = onNodeWithTag("charcoal-field").fetchSemanticsNode().id
        screen.touches = 0
        tabThrough()
        assertTrue(screen.touches > 0, "the landed block takes no focus")

        onNodeWithTag("charcoal-action").performClick()
        settle()
        onAllNodes(hasSetTextAction()).assertCountEquals(0)
        onNodeWithTag("charcoal-action").performClick()
        settle()
        assertEquals(first, onNodeWithTag("charcoal-field").fetchSemanticsNode().id)
    }

    @Test
    fun aLiftTakesTheFocusFromTheField() = runComposeUiTest {
        val screen = show(reducedMotion = false)
        mainClock.autoAdvance = false
        copyAllInMotion()
        onNodeWithTag("charcoal-field").performTextInput(" (1927?)")
        settle()
        onNodeWithTag("charcoal-action").performClick()
        settle()
        onNodeWithTag("charcoal-field").performSemanticsAction(SemanticsActions.RequestFocus)
        onNodeWithTag("charcoal-field").assertIsFocused()

        runOnUiThread { screen.state.sheet.lift() }
        settle()

        assertEquals(
            (listOf("ELEVEN FLOODS (1927?)") + Content.plaque.take(3)).joinToString("\n"),
            fieldText(),
        )
        onNodeWithTag("charcoal-field").assertIsNotFocused()
    }

    @Test
    fun theSheetsMovesDoNotComposeTheWholeNoteAgain() = runComposeUiTest {
        val screen = show(reducedMotion = false)
        mainClock.autoAdvance = false
        val before = screen.compositions
        assertTrue(before > 0)

        onNodeWithTag("charcoal-action").performClick()
        settle()
        runOnUiThread { screen.state.sheet.lift() }
        settle()
        assertSays("Copy text", "Photo · 2:14 PM")
        copyAllInMotion()
        assertSays("Undo", "4 lines copied")
        onNodeWithTag("charcoal-action").performClick()
        settle()

        assertEquals(before, screen.compositions)
    }

    @Test
    fun everyRowIsLaidOutBeforeTheLift() = runComposeUiTest {
        val screen = show()
        assertFalse(runOnUiThread { screen.state.measureNext() }, "a row is left at rest")

        copyAll()
        onNodeWithTag("charcoal-field").performTextInput(" (1927?)\nOver the falls")
        waitForIdle()
        act()
        assertFalse(runOnUiThread { screen.state.measureNext() }, "a kept row is left")
        onNodeWithTag("charcoal-field").performTextInput(", by noon")
        waitForIdle()
        assertFalse(runOnUiThread { screen.state.measureNext() }, "the row just typed is left")

        screen.width = 380.dp
        waitUntil(timeoutMillis = 60_000) {
            screen.state.art?.relief?.plaque?.size == screen.state.stage!!.sheet
        }
        waitForIdle()
        assertFalse(runOnUiThread { screen.state.measureNext() }, "a row is left after a resize")
    }

    @Test
    fun aLiftLaysOutNoTextOnceTheRowsAreMeasured() = runComposeUiTest {
        lateinit var measurer: TextMeasurer
        lateinit var plaqueFont: FontFamily
        lateinit var noteFont: FontFamily
        setContent {
            measurer = rememberTextMeasurer(cacheSize = 0)
            plaqueFont = plaqueFont()
            noteFont = noteFont()
        }
        waitForIdle()
        runOnUiThread {
            val stage = NoteStage(412f, 740f, { 0f }, 28f, 16f, 24f)
            val density = TextDensity()
            val style =
                TextStyle(
                    fontFamily = noteFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                )
            val state = CharcoalRubbingNoteState(Content)
            state.place(stage, NoteType(measurer, style, density, 11f))
            val relief =
                CharcoalRubbingRelief(
                    bakePlaque(Content.plaque, measurer, plaqueFont, stage.sheet, 1f),
                )
            val chars = Content.plaque.joinToString("").filterNot { it == ' ' }.toSet()
            state.install(
                CharcoalRubbingArtwork(
                    relief = relief,
                    photo = ImageBitmap(1, 1),
                    atlas = bakeAtlas(chars, measurer, plaqueFont, noteFont),
                    stick = ImageBitmap(1, 1),
                    warm = SheetFill(ImageBitmap(1, 1)),
                    scale = 1f,
                ),
                CharcoalRubbingColors.Light,
                bakeSheetPaper(relief, CharcoalRubbingColors.Light),
            )
            while (state.measureNext()) Unit
            val measured = density.texts

            state.sheet.drape()
            repeat(40) { state.sheet.advance(.1f) }
            state.sheet.rubAll()
            repeat(60) { state.sheet.advance(.1f) }
            state.sheet.lift()
            state.sheet.advance(.2f)

            assertEquals(4, state.landing()!!.words.map { it.first().letter.baseline }.toSet().size)
            assertEquals(measured, density.texts)
            assertTrue(measured > 0)
        }
    }

    @Test
    fun theFrameThatLandsTheWordsLaysOutNoText() = runComposeUiTest {
        val screen = show(reducedMotion = false)
        mainClock.autoAdvance = false
        repeat(2) {
            onNodeWithTag("charcoal-action").performClick()
            settle()
        }
        onNodeWithTag("charcoal-action").performClick()
        assertEquals(0, playToLanding(screen))

        settle()
        onNodeWithTag("charcoal-field").performTextInput(" (1927?)")
        settle()
        onNodeWithTag("charcoal-action").performClick()
        settle()
        runOnUiThread { screen.state.sheet.lift() }
        assertEquals(0, playToLanding(screen), "with an edited line in the note")
        settle()
        assertEquals(
            (listOf("ELEVEN FLOODS (1927?)") + Content.plaque.take(3)).joinToString("\n"),
            fieldText(),
        )
    }

    @Test
    fun everyFrameAroundTheLandingShowsTheWordsOnce() = runComposeUiTest {
        val screen = show(reducedMotion = false)
        mainClock.autoAdvance = false
        repeat(2) {
            onNodeWithTag("charcoal-action").performClick()
            settle()
        }
        onNodeWithTag("charcoal-action").performClick()
        val arriving = mutableListOf<List<Float>>()
        val lastLine = mutableListOf<Float>()
        val frames = mutableListOf<List<Float>>()
        playToLanding(screen) {
            val p = screen.state.sheet.p
            if (p > .6f && p < .8f) arriving += inkOfLines()
            if (p >= .8f) lastLine += inkOfLines().last()
            if (p > .89f) frames += inkOfLines()
        }
        val before = frames.size
        repeat(10) {
            mainClock.advanceTimeByFrame()
            waitForIdle()
            frames += inkOfLines()
        }
        assertTrue(before > 5, "only $before frames before the landing")
        settle()
        val landed = inkOfLines()
        val flying = frames.first()
        // The field already holds its text here. Dark text over dark text adds little ink, so a
        // field shown too early only stands out in a line whose letters are still on their way.
        for (line in 0..2) {
            val emptiest = arriving.minOf { it[line] } / landed[line]
            assertTrue(emptiest < .4f, "line $line shows before its letters: $emptiest")
        }
        // How heavy text comes out next to a scaled picture of it differs a lot between platforms.
        // So letters in the air are held to each other, and landed text to landed text.
        for (line in landed.indices) {
            assertTrue(flying[line] > landed[line] / 2, "line $line is missing in the air")
            frames.forEachIndexed { i, lines ->
                val shown = if (i < before - 1) flying else landed
                assertEquals(1f, lines[line] / shown[line], .02f, "frame ${i - before}, line $line")
            }
        }
        // The last line's letters are the first to arrive, well before the others.
        for (ink in lastLine.dropLast(1)) {
            assertEquals(1f, ink / flying.last(), .02f, "the last line")
        }
    }

    @Test
    fun aSheetCaughtAsTheWordsLandTakesThemBack() = runComposeUiTest {
        val screen = show(reducedMotion = false)
        mainClock.autoAdvance = false
        repeat(2) {
            onNodeWithTag("charcoal-action").performClick()
            settle()
        }
        for (frames in 0..5) {
            onNodeWithTag("charcoal-action").performClick()
            playToLanding(screen)
            repeat(frames) { mainClock.advanceTimeByFrame() }
            runOnUiThread { screen.state.sheet.drape() }
            settle()
            assertSays("Lift the sheet", "Every line is up")
            assertEquals(0, fields(), "after $frames frames")
            assertEquals("", screen.state.note.field.text.toString())
            assertEquals(0, onAllNodesWithTag("charcoal-row").fetchSemanticsNodes().size)
        }
        onNodeWithTag("charcoal-action").performClick()
        settle()
        assertEquals(AllFour, fieldText())
    }

    @Test
    fun aLiftThatTurnsBackLeavesTheFieldAndItsUndoAlone() = runComposeUiTest {
        val screen = show(reducedMotion = false)
        mainClock.autoAdvance = false
        copyAllInMotion()
        onNodeWithTag("charcoal-field").performTextInput(" (1927?)")
        settle()
        onNodeWithTag("charcoal-action").performClick()
        settle()
        onNodeWithTag("charcoal-field").performTextInput(", by noon")
        settle()

        runOnUiThread { screen.state.sheet.lift() }
        while (screen.state.sheet.p < .9f) mainClock.advanceTimeByFrame()
        runOnUiThread { screen.state.sheet.drape() }
        settle()

        assertEquals("ELEVEN FLOODS (1927?), by noon", fieldText())
        runOnUiThread { screen.state.note.field.undoState.undo() }
        settle()
        assertEquals("ELEVEN FLOODS (1927?)", fieldText())
    }

    @Test
    fun theFieldAndTheRowsLayOutTheSameGlyphs() = runComposeUiTest {
        show(reducedMotion = false)
        mainClock.autoAdvance = false
        copyAllInMotion()
        onNodeWithTag("charcoal-field").performTextInputSelection(TextRange(AllFour.length))
        onNodeWithTag("charcoal-field")
            .performTextInput(
                "\n and a much longer line of the user's own that has to wrap, twice",
            )
        settle()
        val field = onNodeWithTag("charcoal-field").textLayout()
        val origin = onNodeWithTag("charcoal-field").fetchSemanticsNode().positionInRoot

        onNodeWithTag("charcoal-action").performClick()
        mainClock.advanceTimeBy(100)
        var start = 0
        val rows = onAllNodesWithTag("charcoal-row")
        val count = rows.fetchSemanticsNodes().size
        assertEquals(5, count)
        for (i in 0 until count) {
            val row = rows[i].textLayout()
            val at = rows[i].fetchSemanticsNode().positionInRoot - origin
            val text = row.layoutInput.text.text
            for (c in text.indices) {
                if (text[c] == ' ') continue
                val mine = row.getBoundingBox(c).translate(at)
                val theirs = field.getBoundingBox(start + c)
                assertTrue(
                    abs(mine.left - theirs.left) <= .5f && abs(mine.top - theirs.top) <= .5f,
                    "row $i glyph $c: $mine, in the field $theirs",
                )
            }
            start += text.length + 1
        }
    }

    @Test
    fun aSecondLiftLandsAfterWhatWasKeptAndEndsInView() = runComposeUiTest {
        val screen = show(height = 660.dp, reducedMotion = false)
        mainClock.autoAdvance = false
        copyAllInMotion()
        onNodeWithTag("charcoal-field").performTextInputSelection(TextRange(AllFour.length))
        onNodeWithTag("charcoal-field").performTextInput(" (1927?)\n\n\n\n\n\n")
        settle()
        act()
        settle()
        onNodeWithTag("charcoal-away").performClick()
        settle()
        val end = copyAllInMotion(screen)

        assertTrue(fieldText().startsWith("ELEVEN FLOODS (1927?)\n"))
        assertTrue(fieldText().endsWith("\n$AllFour"), fieldText())
        assertLandedInView(screen, end)
    }

    @Test
    fun fourLinesOnASmallStageEndInViewAndUndoScrollsBack() = runComposeUiTest {
        val screen = show(width = 320.dp, height = 270.dp, reducedMotion = false)
        mainClock.autoAdvance = false
        val end = copyAllInMotion(screen)

        val note = screen.state
        assertTrue(
            note.scroll.value > 0,
            "scroll ${note.scroll.value} of ${note.scroll.maxValue}, viewport " +
                "${note.stage!!.viewport}, width ${note.stage!!.textWidth}",
        )
        assertLandedInView(screen, end)

        act()
        settle()
        assertEquals(0, screen.state.scroll.value)
    }

    @Test
    fun aSmallStageKeepsTheButtonStatusAndFieldInReach() = runComposeUiTest {
        show(width = 320.dp, height = 270.dp)
        val stage = onNodeWithTag("charcoal-stage").fetchSemanticsNode().boundsInRoot
        fun inside(tag: String) {
            val bounds = onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            assertTrue(bounds.width > 0 && bounds.height > 0, "$tag has no size")
            assertTrue(
                bounds.left >= stage.left &&
                    bounds.right <= stage.right + .5f &&
                    bounds.top >= stage.top &&
                    bounds.bottom <= stage.bottom + .5f,
                "$tag at $bounds",
            )
        }
        inside("charcoal-action")
        inside("charcoal-status")
        copyAll()
        inside("charcoal-action")
        inside("charcoal-status")
        onNodeWithTag("charcoal-field").assertIsDisplayed()
    }

    @Test
    fun anEditedLineStaysAndTheStatusSaysWhy() = runComposeUiTest {
        show()
        copyAll()
        onNodeWithTag("charcoal-field").performTextInputSelection(TextRange(AllFour.length))
        onNodeWithTag("charcoal-field").performTextInput(" (1927?)")
        waitForIdle()
        act()

        assertSays("Lift the sheet", "Your edited line stays in the note")
        assertEquals("Your edited line stays in the note", said())
        assertEquals("ELEVEN FLOODS (1927?)", fieldText())
    }

    @Test
    fun aDragOnThePhotoLaysThePaper() = runComposeUiTest {
        show()
        onNodeWithTag("charcoal-photo").performTouchInput {
            down(topCenter)
            moveTo(bottomCenter, delayMillis = 300)
            up()
        }
        waitForIdle()
        assertSays("Rub it all", "Rub over the words")
    }

    @Test
    fun aQuickFlickLaysTheSheetAndAPullHeldStillRollsItBack() = runComposeUiTest {
        val screen = show()
        screen.pull(.25f).let { (from, to) -> swipeSheet(screen, from, to, hold = 1000) }
        assertSays("Copy text", "Photo · 2:14 PM")

        screen.pull(.1f).let { (from, to) -> swipeSheet(screen, from, to) }
        assertSays("Rub it all", "Rub over the words")
    }

    @Test
    fun aQuickFlickLiftsTheSheetAndAPeelHeldStillLaysItBack() = runComposeUiTest {
        val screen = show()
        act()
        act()
        screen.peel(.25f).let { (from, to) -> swipeSheet(screen, from, to, hold = 1000) }
        assertSays("Lift the sheet", "Every line is up")

        screen.peel(.1f).let { (from, to) -> swipeSheet(screen, from, to) }
        assertSays("Undo", "4 lines copied")
    }

    @Test
    fun theSheetAtRestShowsAsARollAboveThePhoto() = runComposeUiTest {
        val screen = show()
        val sheet = screen.state.stage!!.sheet
        val above = 20
        val bitmap = ImageBitmap(sheet.width.toInt(), sheet.height.toInt() + above)
        runOnUiThread {
            CanvasDrawScope().draw(
                Density(1f),
                LayoutDirection.Ltr,
                Canvas(bitmap),
                Size(bitmap.width.toFloat(), bitmap.height.toFloat()),
            ) {
                translate(0f, above.toFloat()) {
                    with(screen.state) {
                        drawOnSheet(CharcoalRubbingColors.Light, 1f, sheet)
                    }
                }
            }
        }
        val pixel = IntArray(1)
        bitmap.readPixels(pixel, startX = bitmap.width / 2, startY = above - 4, 1, 1)
        assertTrue(pixel[0] ushr 24 > 200, "nothing above the photo: ${pixel[0] ushr 24}")
    }

    @Test
    fun theArtIsNeverThereWithoutItsPaper() = runComposeUiTest {
        val screen = show()
        screen.height = 560.dp
        waitUntil(timeoutMillis = 60_000) {
            screen.state.art?.relief?.plaque?.size == screen.state.stage!!.sheet &&
                screen.state.ready
        }
        waitForIdle()
        assertFalse(screen.bare, "the photo was blank while its paper baked")
    }

    @Test
    fun artBakedForAnotherSizeStillCoversThePhoto() = runComposeUiTest {
        val screen = show()
        val old = screen.state.stage!!.sheet
        val frame = Size(old.width * 1.5f, old.height * 1.5f)
        val bitmap = ImageBitmap(frame.width.toInt(), frame.height.toInt())
        runOnUiThread {
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), frame) {
                with(screen.state) { drawOnSheet(CharcoalRubbingColors.Light, 1f, frame) }
            }
        }
        val pixel = IntArray(1)
        bitmap.readPixels(pixel, bitmap.width - 30, bitmap.height - 30, 1, 1)
        assertEquals(255, pixel[0] ushr 24)
    }

    @Test
    fun anotherInsetsInstanceDoesNotPlaceTheNoteAgain() = runComposeUiTest {
        val screen = show()
        val stage = screen.state.stage

        screen.insetsHandedOut++
        waitForIdle()

        assertSame(stage, screen.state.stage)
    }

    @Test
    fun theKeyboardSlidesThePageUpWithoutPlacingTheNoteAgain() = runComposeUiTest {
        val screen = show()
        copyAll()
        val stage = screen.state.stage
        fun photo() = onNodeWithTag("charcoal-photo").fetchSemanticsNode().positionInRoot.y
        val rest = photo()

        screen.keyboard.height = (300 * density.density).toInt()
        waitForIdle()

        assertSame(stage, screen.state.stage)
        assertTrue(photo() < rest, "the photo stays at ${photo()}")
        val body = onNodeWithTag("charcoal-body").fetchSemanticsNode().size
        assertEquals(3 * 24 + 8f, body.height / density.density, 1f)
    }

    @Test
    fun theButtonsAreLargeEnoughToTouch() = runComposeUiTest {
        show()
        act()
        for (tag in listOf("charcoal-action", "charcoal-away")) {
            val size = onNodeWithTag(tag).fetchSemanticsNode().size
            assertTrue(size.height >= 48 * density.density, "$tag is ${size.height} px high")
            assertTrue(size.width >= 48 * density.density, "$tag is ${size.width} px wide")
        }
    }

    @Test
    fun backIsTakenOnlyWhileTheSheetIsDown() = runComposeUiTest {
        val screen = show()
        fun back() {
            runOnUiThread { screen.back.backCompleted() }
            waitForIdle()
        }
        back()
        assertEquals(1, screen.left)

        act()
        back()
        assertEquals(1, screen.left)
        assertSays("Copy text", "Photo · 2:14 PM")
        assertEquals("Paper put away", said())

        copyAll()
        back()
        assertEquals(2, screen.left)
        assertSays("Undo", "4 lines copied")
    }
}
