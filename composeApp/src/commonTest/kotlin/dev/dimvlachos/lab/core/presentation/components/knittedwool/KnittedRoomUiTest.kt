@file:OptIn(ExperimentalTestApi::class)

package dev.dimvlachos.lab.core.presentation.components.knittedwool

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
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
import dev.dimvlachos.lab.core.presentation.ui.KnittedWoolColors
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

private const val Stage = "stage"
private val Upright = DpSize(360.dp, 690.dp)

class KnittedRoomUiTest {
    private class Owner : LifecycleOwner {
        override val lifecycle =
            LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    private class Shown {
        val state = KnittedRoomState()
        val pictures = KnittedRoomPictures()
        val owner = Owner()
        var size by mutableStateOf(Upright)
        var direction by mutableStateOf(LayoutDirection.Ltr)
        var touches = 0

        val layout: KnitLayout
            get() = checkNotNull(state.layout)
    }

    private fun ComposeUiTest.room(
        size: DpSize = Upright,
        fontScale: Float = 1f,
        insets: WindowInsets = WindowInsets(0),
    ): Shown {
        registerComposeGraphics()
        val shown = Shown()
        shown.size = size
        setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f, fontScale),
                LocalLayoutDirection provides shown.direction,
                LocalLifecycleOwner provides shown.owner,
            ) {
                LabTheme(darkTheme = false) {
                    Box(Modifier.requiredSize(shown.size).testTag(Stage)) {
                        KnittedRoom(
                            shown.state,
                            Modifier.fillMaxSize(),
                            shown.pictures,
                            insets = insets,
                            reducedMotion = false,
                            onTouch = { shown.touches++ },
                        )
                    }
                }
            }
        }
        baked(shown)
        return shown
    }

    private fun ComposeUiTest.baked(shown: Shown) {
        waitUntil(timeoutMillis = 60_000) { shown.pictures.painter != null }
        waitForIdle()
    }

    private fun ComposeUiTest.settle(shown: Shown) {
        waitUntil(timeoutMillis = 60_000) { shown.state.idle }
        waitForIdle()
    }

    private fun ComposeUiTest.click(name: String) {
        onNodeWithContentDescription(name).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
    }

    private fun ComposeUiTest.said(): String =
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsProperties.Text)
            ?.joinToString()
            .orEmpty()

    private fun ComposeUiTest.stateOf(name: String): String? =
        onNodeWithContentDescription(name)
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsProperties.StateDescription)

    private fun ComposeUiTest.role(name: String): Role? =
        onNodeWithContentDescription(name)
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsProperties.Role)

    private fun ComposeUiTest.key(name: String, key: Key) {
        onNodeWithContentDescription(name).performKeyInput { pressKey(key) }
        waitForIdle()
    }

    private fun ComposeUiTest.bounds(tag: String): Rect =
        onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun ComposeUiTest.texts(): List<Pair<String, TextLayoutResult>> =
        onAllNodes(
                SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
                useUnmergedTree = true,
            )
            .fetchSemanticsNodes()
            .map { node ->
                val results = mutableListOf<TextLayoutResult>()
                node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
                results.single().layoutInput.text.text to results.single()
            }

    private fun ComposeUiTest.picture() = onNodeWithTag(Stage).captureToImage().toPixelMap()

    private fun KnitLayout.centre(target: KnitTarget): Offset {
        val rect = target(target)
        return Offset(rect.left + rect.width / 2, rect.top + rect.height / 2)
    }

    @Test
    fun theControlsSayWhatTheyAre() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            room()
            for (name in listOf("Raise the heating", "Lower the heating")) {
                assertEquals(Role.Button, role(name))
                assertEquals("68 degrees", stateOf(name))
            }
            val lamps = onNodeWithContentDescription("Lamps").fetchSemanticsNode().config
            assertEquals(
                ProgressBarRangeInfo(35f, 0f..100f),
                lamps[SemanticsProperties.ProgressBarRangeInfo],
            )
            assertEquals("35 percent", lamps[SemanticsProperties.StateDescription])
            onNodeWithContentDescription("Music").assertIsOn()
            onNodeWithContentDescription("Fireplace").assertIsOff()
            assertEquals(Role.Switch, role("Music"))
            assertEquals(Role.Switch, role("Fireplace"))
            onNodeWithContentDescription("Day").assertIsSelected()
            onNodeWithContentDescription("Evening").assertIsNotSelected()
            onNodeWithContentDescription("Night").assertIsNotSelected()
            for (name in listOf("Day", "Evening", "Night")) {
                assertEquals(Role.RadioButton, role(name))
            }
            val group = onNodeWithContentDescription("Scene").fetchSemanticsNode()
            assertTrue(SemanticsProperties.SelectableGroup in group.config)
            assertEquals(3, group.children.size)
            val live =
                onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
                    .fetchSemanticsNode()
            assertEquals(LiveRegionMode.Polite, live.config[SemanticsProperties.LiveRegion])
            onNodeWithText("Living room").assertExists()
            onNodeWithText("Dana and Lou are home").assertExists()
        }

    @Test
    fun aScreenReaderWorksEveryControlAndHearsANewScene() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = room()
            click("Raise the heating")
            assertEquals("69 degrees", stateOf("Raise the heating"))
            assertEquals("", said(), "the control in hand says it already")
            click("Lower the heating")
            onNodeWithContentDescription("Lamps").performSemanticsAction(
                SemanticsActions.SetProgress,
            ) {
                it(80f)
            }
            waitForIdle()
            onNodeWithText("80%", useUnmergedTree = true).assertExists()
            click("Fireplace")
            onNodeWithContentDescription("Fireplace").assertIsOn()
            click("Music")
            onNodeWithContentDescription("Music").assertIsOff()
            assertEquals("", said())
            click("Night")
            assertEquals("Night. Heating 64 degrees, lamps 10 percent", said())
            onNodeWithContentDescription("Night").assertIsSelected()
            assertTrue(shown.touches >= 6, "${shown.touches} touches")
            settle(shown)
        }

    @Test
    fun atALimitTheButtonIsOff() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            room()
            onNodeWithContentDescription("Raise the heating").assertIsEnabled()
            repeat(12) { click("Raise the heating") }
            onNodeWithContentDescription("Raise the heating").assertIsNotEnabled()
            onNodeWithContentDescription("Lower the heating").assertIsEnabled()
            repeat(20) { click("Lower the heating") }
            onNodeWithContentDescription("Lower the heating").assertIsNotEnabled()
            assertEquals("60 degrees", stateOf("Lower the heating"))
        }

    @Test
    fun keysWorkTheButtonsTheSliderAndTheSwitches() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = room()
            onNodeWithContentDescription("Raise the heating").requestFocus()
            key("Raise the heating", Key.Enter)
            assertEquals(69, shown.state.reading.degrees)
            onNodeWithContentDescription("Lower the heating").requestFocus()
            key("Lower the heating", Key.Spacebar)
            assertEquals(68, shown.state.reading.degrees)

            onNodeWithContentDescription("Lamps").requestFocus()
            val steps =
                listOf(
                    Key.DirectionRight to 40,
                    Key.DirectionUp to 45,
                    Key.DirectionLeft to 40,
                    Key.PageUp to 60,
                    Key.PageDown to 40,
                    Key.MoveHome to 0,
                    Key.MoveEnd to 100,
                    Key.DirectionDown to 95,
                )
            for ((pressed, percent) in steps) {
                key("Lamps", pressed)
                assertEquals(percent, shown.state.reading.percent, "after $pressed")
            }

            onNodeWithContentDescription("Music").requestFocus()
            key("Music", Key.Spacebar)
            onNodeWithContentDescription("Music").assertIsOff()
            key("Music", Key.Enter)
            onNodeWithContentDescription("Music").assertIsOn()
        }

    @Test
    fun arrowsChooseAScene() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = room()
            onNodeWithContentDescription("Day").requestFocus()
            key("Day", Key.DirectionRight)
            assertEquals(KnitScene.Evening, shown.state.scene)
            onNodeWithContentDescription("Evening").assertIsFocused()
            key("Evening", Key.DirectionUp)
            onNodeWithContentDescription("Day").assertIsFocused()
            key("Day", Key.DirectionLeft)
            assertEquals(KnitScene.Night, shown.state.scene)
            onNodeWithContentDescription("Night").assertIsFocused()
            key("Night", Key.DirectionDown)
            assertEquals(KnitScene.Day, shown.state.scene)
        }

    @Test
    fun aFingerWorksTheRoomThroughTheNodesOverIt() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = room()
            onNodeWithTag(Stage).performTouchInput {
                down(shown.layout.centre(KnitTarget.Raise))
                up()
            }
            waitForIdle()
            assertEquals(69, shown.state.reading.degrees)
            assertEquals(1, shown.touches)

            onNodeWithTag(Stage).performTouchInput {
                down(0, shown.layout.centre(KnitTarget.Fireplace))
                down(1, shown.layout.centre(KnitTarget.Night))
                up(1)
                up(0)
            }
            waitForIdle()
            assertTrue(shown.state.reading.fireplace)
            assertEquals(KnitScene.Day, shown.state.scene, "a second finger is ignored")
            settle(shown)
        }

    @Test
    fun theWoolIsDrawnAgainWhenItChanges() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = room()
            settle(shown)
            val card = shown.layout.cards[0]
            val rect = shown.layout.rect(card.column, card.row, card.width, card.height)
            val x = (rect.left + rect.width / 2).toInt()
            val y = (rect.top + rect.height * .2f).toInt()
            fun warmth(): Float {
                val picture = picture()
                var warmth = 0f
                for (dx in -8..8) {
                    val colour: Color = picture[x + dx, y]
                    warmth += colour.red - colour.blue
                }
                return warmth
            }
            assertTrue(warmth() > 0f, "cream by day: ${warmth()}")
            click("Night")
            settle(shown)
            assertTrue(warmth() < 0f, "blue by night: ${warmth()}")
        }

    @Test
    fun nothingIsDrawnAgainAtRest() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = room()
            click("Raise the heating")
            settle(shown)
            val frame = shown.state.frame
            mainClock.advanceTimeBy(2_000)
            waitForIdle()
            assertTrue(shown.state.idle)
            assertEquals(frame, shown.state.frame)
        }

    @Test
    fun aKeptFingerIsLetGoWhenTheRoomIsPaused() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = room()
            // A held finger keeps the room awake, so a clock left running would never be idle.
            mainClock.autoAdvance = false
            onNodeWithTag(Stage).performTouchInput {
                down(shown.layout.centre(KnitTarget.Raise))
            }
            runOnIdle { shown.owner.lifecycle.currentState = Lifecycle.State.STARTED }
            runOnIdle {
                assertTrue(shown.state.press(1f, 1f, 9), "the finger was kept")
                shown.state.cancel(9)
            }
            onNodeWithTag(Stage).performTouchInput { up() }
            runOnIdle { shown.owner.lifecycle.currentState = Lifecycle.State.RESUMED }
            mainClock.autoAdvance = true
            settle(shown)
            assertEquals(68, shown.state.reading.degrees)
        }

    @Test
    fun aNewSizeIsBakedAgainAndKeepsTheSettings() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = room()
            click("Raise the heating")
            val before = shown.pictures.painter
            shown.size = DpSize(640.dp, 270.dp)
            waitForIdle()
            waitUntil(timeoutMillis = 60_000) { shown.pictures.painter !== before }
            settle(shown)
            assertTrue(shown.layout.wide)
            assertNotSame(before, shown.pictures.painter)
            assertEquals("69 degrees", stateOf("Raise the heating"))
        }

    @Test
    fun aNewSizeShowsNoWoolUntilItsOwnIsBaked() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = room()
            settle(shown)
            val before = shown.pictures.painter
            val labels = { onAllNodesWithTag(knitLabelTag(KnitLabel.Heating), true) }
            labels().assertCountEquals(1)
            mainClock.autoAdvance = false
            shown.size = DpSize(640.dp, 270.dp)
            mainClock.advanceTimeByFrame()
            mainClock.advanceTimeByFrame()
            assertSame(before, shown.pictures.painter, "the new size is not baked yet")
            labels().assertCountEquals(0)
            mainClock.autoAdvance = true
            waitUntil(timeoutMillis = 60_000) { shown.pictures.painter !== before }
            settle(shown)
            labels().assertCountEquals(1)
        }

    @Test
    fun theFeltReachesUnderInsetsWiderThanAPullsMargin() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = room(insets = WindowInsets(bottom = 60.dp))
            settle(shown)
            val picture = picture()
            val ground = KnittedWoolColors.Light.ground.toArgb()
            var flat = 0
            var all = 0
            for (y in picture.height - 15 until picture.height) {
                for (x in 0 until picture.width) {
                    if (picture[x, y].toArgb() == ground) flat++
                    all++
                }
            }
            assertTrue(flat < all / 10, "$flat of $all pixels are bare ground")
        }

    @Test
    fun aSceneNameLeavesItsPatchShowingOnBothSides() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = room(DpSize(780.dp, 270.dp), fontScale = 2f)
            settle(shown)
            val stage = bounds(Stage)
            val layout = shown.layout
            val names = listOf(KnitLabel.Day, KnitLabel.Evening, KnitLabel.Night)
            for ((label, patch) in names.zip(layout.scenes)) {
                val tape = bounds(knitLabelTag(label)).translate(-stage.left, -stage.top)
                val left = (patch.column + 1) * layout.stitchWidth
                val right = (patch.column + patch.width - 1) * layout.stitchWidth
                assertTrue(
                    tape.left >= left - 1 && tape.right <= right + 1,
                    "$label covers ${tape.left}..${tape.right}, the patch's inside $left..$right",
                )
            }
        }

    @Test
    fun aPaneFarTooShortForTheRoomStillBakes() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = room(DpSize(411.dp, 130.dp), fontScale = 2f)

            val stitch = checkNotNull(shown.state.layout).stitchWidth
            assertTrue(stitch >= 4f, "a stitch is $stitch wide")
        }

    @Test
    fun aRightToLeftLanguageKeepsTheRoomTheSameWayRound() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = room()
            val names = listOf("Raise the heating", "Music", "Fireplace", "Day", "Night")
            fun places() =
                names.map {
                    onNodeWithContentDescription(it).fetchSemanticsNode().boundsInRoot
                } + KnitLabel.entries.map { bounds(knitLabelTag(it)) }
            val leftToRight = places()
            shown.direction = LayoutDirection.Rtl
            waitForIdle()
            assertEquals(leftToRight, places())
        }

    private fun nothingIsCutOff(size: DpSize, fontScale: Float) =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val shown = room(size, fontScale)
            settle(shown)
            val case = "$size at $fontScale"
            val texts = texts()
            assertTrue(texts.any { it.first == "Evening" }, case)
            // hasVisualOverflow compares against the width offered, not the width the line takes.
            for ((text, result) in texts) {
                assertFalse(result.didOverflowHeight, "$text is cut off below, $case")
                val line = result.getLineRight(0) - result.getLineLeft(0)
                assertTrue(line <= result.size.width + 1, "$text is cut off, $case")
            }
            val stage = bounds(Stage)
            val tapes = KnitLabel.entries.map { it to bounds(knitLabelTag(it)) }
            for ((label, tape) in tapes) {
                val place = shown.layout.label(label)
                assertTrue(tape.width <= place.maxWidth + 1, "$label is wide: $tape, $case")
                assertTrue(
                    tape.left >= stage.left && tape.right <= stage.right,
                    "$label leaves the stage: $tape, $case",
                )
            }
            for ((i, a) in tapes.withIndex()) {
                for (b in tapes.drop(i + 1)) {
                    assertFalse(a.second.overlaps(b.second), "${a.first} on ${b.first}, $case")
                }
            }
        }

    @Test fun nothingIsCutOffOnASmallPhone() = nothingIsCutOff(DpSize(320.dp, 480.dp), 1f)

    @Test
    fun nothingIsCutOffOnASmallPhoneWithLargeText() = nothingIsCutOff(DpSize(320.dp, 480.dp), 2f)

    @Test fun nothingIsCutOffOnItsSide() = nothingIsCutOff(DpSize(640.dp, 270.dp), 1f)

    @Test fun nothingIsCutOffOnItsSideWithLargeText() = nothingIsCutOff(DpSize(640.dp, 270.dp), 2f)

    @Test fun nothingIsCutOffOnTheClipsStage() = nothingIsCutOff(DpSize(891.dp, 270.dp), 1f)
}
