@file:OptIn(ExperimentalTestApi::class, InternalComposeTracingApi::class)

package dev.dimvlachos.lab.core.presentation.components.buttermelt

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.ButterMeltColors
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

private const val StageTag = "stage"
private const val Second = "recipe:Skillet cornbread"
private val Upright = DpSize(360.dp, 690.dp)
// Small enough to be captured whole at 2.625 pixels to the dp, and still upright.
private val Small = DpSize(286.dp, 290.dp)

class ButterMeltListUiTest {
    private class Owner : LifecycleOwner {
        override val lifecycle =
            LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    private class Input : InputModeManager {
        private val mode = mutableStateOf(InputMode.Keyboard)
        override val inputMode: InputMode
            get() = mode.value

        override fun requestInputMode(inputMode: InputMode): Boolean {
            mode.value = inputMode
            return true
        }
    }

    private class Shown(val density: Float) {
        val input = Input()
        val state = ButterMeltState(butterRecipes())
        val kept = ButterMeltKept()
        val owner = Owner()
        val sounds = mutableListOf<ButterSound>()
        var touches = 0

        val layout: ButterLayout
            get() = checkNotNull(state.layout)
    }

    private fun ComposeUiTest.list(
        size: DpSize = Upright,
        density: Float = 1f,
        fontScale: Float = 1f,
        direction: LayoutDirection = LayoutDirection.Ltr,
    ): Shown {
        registerComposeGraphics()
        val shown = Shown(density)
        setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(density, fontScale),
                LocalLifecycleOwner provides shown.owner,
                LocalInputModeManager provides shown.input,
                LocalLayoutDirection provides direction,
            ) {
                LabTheme(darkTheme = false) {
                    Box(Modifier.requiredSize(size).testTag(StageTag)) {
                        ButterMeltList(
                            shown.state,
                            rememberButterMeltText(shown.state.rows.size),
                            ButterMeltColors.Light,
                            Modifier.fillMaxSize(),
                            kept = shown.kept,
                            reducedMotion = false,
                            onSound = { shown.sounds += it },
                            onTouch = { shown.touches++ },
                        )
                    }
                }
            }
        }
        waitUntil(timeoutMillis = 60_000) {
            shown.kept.art != null && shown.kept.pans[0] != null
        }
        waitForIdle()
        return shown
    }

    private fun ComposeUiTest.frames(shown: Shown, limit: Int = 900, done: () -> Boolean) {
        var count = 0
        while (!done() && count++ < limit) mainClock.advanceTimeByFrame()
        assertTrue(done(), "never happened in $limit frames")
    }

    private fun ComposeUiTest.run(seconds: Float) =
        mainClock.advanceTimeBy((seconds * 1000).toLong())

    private fun ComposeUiTest.delete(tag: String = Second) {
        val actions = onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals("Delete", actions.single().label)
        runOnIdle { actions.single().action() }
        mainClock.advanceTimeByFrame()
    }

    private fun ComposeUiTest.undo() {
        onNodeWithTag("undo").performSemanticsAction(SemanticsActions.OnClick)
        mainClock.advanceTimeByFrame()
    }

    private fun ComposeUiTest.said(): String =
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsProperties.ContentDescription)
            ?.joinToString()
            .orEmpty()

    private fun ComposeUiTest.picture(): PixelMap =
        onNodeWithTag(StageTag).captureToImage().toPixelMap()

    private fun ComposeUiTest.bounds(tag: String): Rect =
        onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    private fun ComposeUiTest.gone(tag: String) = onNodeWithTag(tag).assertDoesNotExist()

    // The most any channel differs between two pictures within a row of the list.
    private fun apart(shown: Shown, a: PixelMap, b: PixelMap, row: ButterRow): Int {
        val d = shown.density
        val top = (shown.state.rowTop(row) * d).toInt()
        val bottom = top + (shown.layout.rowHeight * d).toInt()
        var worst = 0
        for (y in top until bottom) {
            for (x in 0 until a.width) {
                val p = a[x, y].toArgb()
                val q = b[x, y].toArgb()
                for (shift in listOf(0, 8, 16)) {
                    worst = max(worst, abs((p shr shift and 255) - (q shr shift and 255)))
                }
            }
        }
        return worst
    }

    private fun ComposeUiTest.press(shown: Shown, row: ButterRow): Offset {
        val d = shown.density
        val at = Offset(200 * d, (shown.state.rowTop(row) + shown.layout.rowHeight / 2) * d)
        onNodeWithTag(StageTag).performTouchInput { down(at) }
        return at
    }

    @Test
    fun theFirstFrameOfASwipeIsTheRowItWas() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = list(Small, 2.625f)
            mainClock.autoAdvance = false
            val row = shown.state.rows[1]
            press(shown, row)
            onNodeWithTag(StageTag).performTouchInput { moveBy(Offset(-5 * 2.625f, 0f)) }
            mainClock.advanceTimeByFrame()
            val before = picture()
            assertTrue(shown.state.bodies.isEmpty())

            onNodeWithTag(StageTag).performTouchInput { moveBy(Offset(-4 * 2.625f, 0f)) }
            frames(shown, 2) { shown.state.bodies.isNotEmpty() }
            val after = picture()

            assertTrue(apart(shown, before, after, row) <= 3, "${apart(shown, before, after, row)}")
            onNodeWithTag(StageTag).performTouchInput { up() }
        }

    @Test
    fun aRowThatSpringsHomeEndsAsItBegan() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = list(Small, 2.625f)
            val row = shown.state.rows[1]
            val rest = picture()
            mainClock.autoAdvance = false
            press(shown, row)
            onNodeWithTag(StageTag).performTouchInput { moveBy(Offset(-90 * 2.625f, 0f), 400) }
            mainClock.advanceTimeBy(300)
            onNodeWithTag(StageTag).performTouchInput { up() }
            frames(shown) { shown.state.bodies.singleOrNull()?.arrived == true }
            val last = picture()

            frames(shown, 3) { shown.state.bodies.isEmpty() }
            val real = picture()

            assertTrue(apart(shown, last, real, row) <= 3, "${apart(shown, last, real, row)}")
            mainClock.autoAdvance = true
            waitForIdle()
            assertTrue(apart(shown, rest, picture(), row) <= 3)
        }

    @Test
    fun anUndoneRowEndsAsItBegan() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = list(Small, 2.625f)
            val row = shown.state.rows[0]
            val rest = picture()
            mainClock.autoAdvance = false
            delete("recipe:Sunday pot roast")
            run(1.5f)
            undo()
            frames(shown) { shown.state.bodies.singleOrNull()?.arrived == true }
            val last = picture()

            frames(shown, 3) { shown.state.bodies.isEmpty() }
            val real = picture()

            assertTrue(apart(shown, last, real, row) <= 3, "${apart(shown, last, real, row)}")
            mainClock.autoAdvance = true
            waitForIdle()
            assertTrue(apart(shown, rest, picture(), row) <= 3)
        }

    @Test
    fun aDeletedRowIsOutOfReachUntilUndoBringsItBack() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = list()
            gone("undo")
            onNodeWithText("10 saved").assertExists()
            mainClock.autoAdvance = false

            delete()

            gone(Second)
            onNodeWithText("9 saved").assertExists()
            run(.05f)
            assertEquals("Skillet cornbread deleted. Undo is available.", said())
            run(2f)
            gone(Second)
            onNodeWithContentDescription("Undo, Skillet cornbread").assertIsDisplayed()
            val undo = onNodeWithTag("undo").fetchSemanticsNode().config
            assertEquals(Role.Button, undo.getOrNull(SemanticsProperties.Role))

            undo()

            onNodeWithTag(Second).assertExists()
            gone("undo")
            run(.05f)
            assertEquals("Skillet cornbread is back.", said())
            run(3f)
            onNodeWithText("10 saved").assertExists()
            assertEquals(listOf(ButterSound.Drop, ButterSound.Land, ButterSound.Back), shown.sounds)
        }

    @Test
    fun aPatThatMeltsAwayIsSaidToBeGone() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = list()
            mainClock.autoAdvance = false
            delete()

            run(9f)

            assertEquals("Skillet cornbread is gone.", said())
            gone("undo")
            gone(Second)
            val live =
                onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
                    .fetchSemanticsNode()
            assertEquals(LiveRegionMode.Polite, live.config[SemanticsProperties.LiveRegion])
            assertTrue(shown.state.bodies.isEmpty())
        }

    @Test
    fun deleteAndBackspaceDeleteTheFocusedRowAndFocusGoesToUndo() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            list()
            mainClock.autoAdvance = false
            for (key in listOf(Key.Delete to Second, Key.Backspace to "recipe:Lemon icebox pie")) {
                onNodeWithTag(key.second).requestFocus()
                onNodeWithTag(key.second).performKeyInput { pressKey(key.first) }
                run(.5f)

                gone(key.second)
                onNodeWithTag("undo").assertIsFocused()
            }
        }

    @Test
    fun focusFollowsTheRecipeBackOrTheRowThatTookItsPlace() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            list()
            mainClock.autoAdvance = false
            onNodeWithTag(Second).requestFocus()
            onNodeWithTag(Second).performKeyInput { pressKey(Key.Delete) }
            run(1f)
            onNodeWithTag("undo").performKeyInput { pressKey(Key.Enter) }
            run(.2f)
            onNodeWithTag(Second).assertIsFocused()
            run(3f)

            onNodeWithTag(Second).performKeyInput { pressKey(Key.Delete) }
            run(9f)

            onNodeWithTag("recipe:Lemon icebox pie").assertIsFocused()
        }

    @Test
    fun whenNoneIsLeftAButtonBringsThemBackAndHasTheFocus() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = list()
            mainClock.autoAdvance = false
            runOnIdle { shown.state.rows.take(9).forEach { shown.state.delete(it) } }
            run(.1f)
            val last = "recipe:Apple cider donuts"
            onNodeWithTag(last).requestFocus()
            onNodeWithTag(last).performKeyInput { pressKey(Key.Delete) }
            run(.2f)
            onNodeWithText("No recipes left").assertIsDisplayed()

            run(9f)

            onNodeWithText("Bring them back").assertIsFocused()
            onNodeWithText("0 saved").assertExists()
            onNodeWithText("Bring them back").performSemanticsAction(SemanticsActions.OnClick)
            run(1f)
            onNodeWithText("10 saved").assertExists()
            onNodeWithTag(Second).assertIsDisplayed()
        }

    @Test
    fun aFocusedRowUnderThePanComesAboveIt() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = list()
            mainClock.autoAdvance = false
            delete()
            run(1f)
            val last = "recipe:Apple cider donuts"
            val foot = shown.layout.panRest - PanHalfHeight
            assertTrue(bounds(last).bottom > foot)

            onNodeWithTag(last).requestFocus()
            run(1.5f)

            assertTrue(bounds(last).bottom <= foot + .5f, "${bounds(last).bottom} under $foot")
        }

    @Test
    fun theLastRowScrollsClearOfThePan() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = list()
            val container = onNodeWithContentDescription("Saved recipes")

            container.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 5_000f) }
            waitForIdle()

            val foot = shown.layout.panRest - PanHalfHeight
            val bottom = bounds("recipe:Apple cider donuts").bottom
            assertTrue(bottom <= foot, "$bottom under $foot")
        }

    @Test
    fun anUpAndDownDragScrollsAndASidewaysOneDeletes() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = list()
            onNodeWithTag(StageTag).performTouchInput {
                down(Offset(200f, 400f))
                repeat(10) { moveBy(Offset(0f, -15f), 16) }
                advanceEventTime(200)
                up()
            }
            waitForIdle()
            assertTrue(shown.state.scroll > 100f)
            assertTrue(shown.state.bodies.isEmpty())
            assertTrue(shown.touches > 0)
            mainClock.autoAdvance = false

            val y = bounds("recipe:Peach cobbler").center.y
            onNodeWithTag(StageTag).performTouchInput {
                down(Offset(300f, y))
                repeat(10) { moveBy(Offset(-20f, 0f), 16) }
                up()
            }
            run(.3f)

            gone("recipe:Peach cobbler")
        }

    @Test
    fun aPausedAppLetsADraggedRowGoHomeAndStopsTheMelt() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = list()
            mainClock.autoAdvance = false
            delete("recipe:Sunday pot roast")
            run(2f)
            press(shown, shown.state.rows[3])
            onNodeWithTag(StageTag).performTouchInput { moveBy(Offset(-150f, 0f), 100) }
            run(.3f)

            runOnIdle { shown.owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE) }
            val melted = shown.state.bodies.first { it.row.index == 0 }.m
            run(2f)
            onNodeWithTag(StageTag).performTouchInput { up() }

            assertEquals(melted, shown.state.bodies.first { it.row.index == 0 }.m)
            assertFalse(shown.state.rows[3].gone)
            runOnIdle { shown.owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_RESUME) }
            run(2f)
            assertTrue(shown.state.bodies.none { it.row.index == 3 })
            assertFalse(shown.state.rows[3].gone)
        }

    @Test
    fun itFitsASmallScreenAWideOneAndLargeText() {
        for ((size, scale) in listOf(Upright to 1f, DpSize(780.dp, 270.dp) to 1f, Upright to 2f)) {
            runComposeUiTest(testTimeout = SlowUiTest) {
                val shown = list(size, fontScale = scale)
                onNodeWithTag(Second).assertIsDisplayed()
                onNodeWithText("Recipes").assertIsDisplayed()
                if (scale > 1f) assertTrue(shown.layout.rowHeight > 62f)
                mainClock.autoAdvance = false

                delete("recipe:Sunday pot roast")
                run(2f)

                onNodeWithTag("undo").assertIsDisplayed()
                val undo = bounds("undo")
                val stage = bounds(StageTag)
                assertTrue(undo.bottom <= stage.bottom && undo.right <= stage.right, "$undo")
                val row = bounds(Second)
                if (size.width > size.height) {
                    assertTrue(row.right <= stage.width / 2 && undo.left > stage.width / 2)
                }
            }
        }
    }

    @Test
    fun aDeleteAndAnUndoComposeNoOtherRow() {
        var composed = 0
        var counting = true
        Composer.setTracer(
            object : CompositionTracer {
                override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
                    if ("ButterRowNode (" in info) composed++
                }

                override fun traceEventEnd() = Unit

                override fun isTraceInProgress() = counting
            },
        )
        try {
            runComposeUiTest(testTimeout = SlowUiTest) {
                list()
                mainClock.autoAdvance = false
                val other = "recipe:Lemon icebox pie"
                fun chain() =
                    onNodeWithTag(other).fetchSemanticsNode().layoutInfo.getModifierInfo().map {
                        it.modifier
                    }
                val modifiers = chain()
                val first = composed

                delete()
                run(2f)
                assertEquals(first, composed, "rows composed on a delete")
                assertTrue(modifiers == chain(), "another row's modifiers changed")

                undo()
                run(3f)
                assertEquals(first + 1, composed, "rows composed on an undo")
                assertTrue(modifiers == chain(), "another row's modifiers changed")
                assertTrue(first >= 10, "$first rows composed at the start")
            }
        } finally {
            counting = false
        }
    }

    @Test
    fun theMeltingRowsPictureIsPreparedWithThoseInView() {
        val state = ButterMeltState(butterRecipes())
        state.arrange(ButterLayout(360f, 690f, density = 2f))

        state.delete(state.rows[1])

        assertTrue(state.rows[1] in state.butterToPrepare())
    }

    @Test
    fun twoPreparationsAtOnceShootEachRowOnce() = runTest {
        registerComposeGraphics()
        val shot = mutableListOf<Int>()
        val pictures =
            ButterPictures(null, 10) {
                shot += it.index
                ButterRowShot(testName, IntArray(320 * 72), ImageBitmap(688, 124), 2f)
            }
        val rows = ButterMeltState(butterRecipes()).rows.take(3)

        listOf(launch { pictures.prepare(rows) }, launch { pictures.prepare(rows) }).joinAll()

        assertEquals(listOf(0, 1, 2), shot.sorted())
    }

    @Test
    fun rightToLeftLeavesEverythingWhereItIsDrawn() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = list(direction = LayoutDirection.Rtl)
            val row = bounds(Second)
            assertEquals(8f, row.left, .5f)
            assertEquals(shown.state.rowTop(shown.state.rows[1]), row.top, .5f)
            mainClock.autoAdvance = false

            delete()
            run(2f)

            val undo = bounds("undo")
            assertEquals(shown.state.undoLeft, undo.left, .5f)
            assertEquals(shown.state.undoTop, undo.top, .5f)
        }

    @Test
    fun theScrollRangeIsReadFromStateSoItsChangesAreSent() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            list()
            val range =
                onNodeWithContentDescription("Saved recipes")
                    .fetchSemanticsNode()
                    .config[SemanticsProperties.VerticalScrollAxisRange]

            for (value in listOf(range.value, range.maxValue)) {
                var read = 0
                runOnIdle { Snapshot.observe(readObserver = { read++ }) { value() } }
                assertTrue(read > 0)
            }
        }

    @Test
    fun bringingThemBackFocusesTheFirstRecipeAndSaysSo() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = list()
            mainClock.autoAdvance = false
            runOnIdle { shown.state.rows.forEach { shown.state.delete(it) } }
            run(9f)

            onNodeWithText("Bring them back").performSemanticsAction(SemanticsActions.OnClick)
            run(1f)

            onNodeWithTag("recipe:Sunday pot roast").assertIsFocused()
            assertEquals("10 recipes restored.", said())
        }

    @Test
    fun theRingIsShownToKeysAndNotToAFinger() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = list()
            fun stage() = onNodeWithTag(StageTag).captureToImage().toPixelMap().buffer
            val plain = stage()

            runOnIdle { shown.input.requestInputMode(InputMode.Touch) }
            onNodeWithTag(Second).requestFocus()
            waitForIdle()
            onNodeWithTag(Second).assertIsFocused()
            assertContentEquals(plain, stage())

            runOnIdle { shown.input.requestInputMode(InputMode.Keyboard) }
            waitForIdle()
            assertFalse(plain.contentEquals(stage()))
        }
}
