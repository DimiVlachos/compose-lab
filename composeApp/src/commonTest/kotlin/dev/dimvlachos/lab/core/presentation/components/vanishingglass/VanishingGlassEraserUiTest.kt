package dev.dimvlachos.lab.core.presentation.components.vanishingglass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.awaitCancellation

@OptIn(ExperimentalTestApi::class)
class VanishingGlassEraserUiTest {
    private class Screen {
        val state = VanishingGlassState()
        val back = DirectNavigationEventInput()
        var left = 0
        var touches = 0
    }

    private suspend fun ComposeUiTest.show(
        width: Dp = 427.dp,
        height: Dp = 812.dp,
        fontScale: Float = 1f,
    ): Screen {
        val screen = Screen()
        // Read before the content: the test's unconfined dispatcher would hand them over off the
        // UI thread, where the composition can miss them.
        screen.state.show(loadVanishingGlassImages())
        setContent {
            val owner = rememberNavigationEventDispatcherOwner(parent = null)
            DisposableEffect(owner) {
                owner.navigationEventDispatcher.addInput(screen.back)
                onDispose { owner.navigationEventDispatcher.removeInput(screen.back) }
            }
            CompositionLocalProvider(
                LocalNavigationEventDispatcherOwner provides owner,
                LocalDensity provides Density(1f, fontScale),
            ) {
                NavigationBackHandler(
                    state = rememberNavigationEventState(NavigationEventInfo.None),
                    isBackEnabled = true,
                    onBackCompleted = { screen.left++ },
                )
                LabTheme(darkTheme = false) {
                    Box(Modifier.size(width, height)) {
                        VanishingGlassEraser(screen.state, onTouch = { screen.touches++ })
                    }
                }
            }
        }
        settle(screen)
        return screen
    }

    private fun ComposeUiTest.settle(screen: Screen) {
        waitUntil(timeoutMillis = 30_000) { screen.state.settled }
        waitForIdle()
    }

    private fun ComposeUiTest.press(screen: Screen, tag: String) {
        onNodeWithTag(tag).performClick()
        settle(screen)
    }

    private fun ComposeUiTest.custom(chip: Int): List<String> =
        onNodeWithTag("vg-chip-$chip")
            .fetchSemanticsNode()
            .config
            .getOrElse(SemanticsActions.CustomActions) { emptyList() }
            .map { it.label }

    private fun ComposeUiTest.act(screen: Screen, chip: Int, label: String) {
        val action =
            onNodeWithTag("vg-chip-$chip")
                .fetchSemanticsNode()
                .config[SemanticsActions.CustomActions]
                .first { it.label == label }
        runOnUiThread { action.action() }
        settle(screen)
    }

    private fun ComposeUiTest.said(): String? =
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsProperties.ContentDescription)
            ?.single()

    private fun ComposeUiTest.assertChip(chip: Int, stage: String) {
        onNodeWithTag("vg-chip-$chip").assertTextContains(stage)
    }

    @Test
    fun eachButtonGoesFromPhotoToGlassToGoneAndBack() {
        for (chip in 0..2) {
            runComposeUiTest {
                val screen = show()
                assertChip(chip, "In photo")

                press(screen, "vg-chip-$chip")
                assertChip(chip, "Glass")
                press(screen, "vg-chip-$chip")
                assertChip(chip, "Gone")
                press(screen, "vg-chip-$chip")
                assertChip(chip, "Glass")

                assertEquals(3, screen.touches)
            }
        }
    }

    @Test
    fun theChipsCarryActionsForWhatAFingerDoes() = runComposeUiTest {
        val screen = show()
        assertEquals(listOf("Turn to glass"), custom(0))

        act(screen, 0, "Turn to glass")
        assertEquals(listOf("Pour the oil", "Bring the color back"), custom(0))
        assertEquals(
            "The passer-by is glass now. Raise the oil to make it vanish.",
            said(),
        )
        act(screen, 0, "Bring the color back")
        assertChip(0, "In photo")
        assertEquals("The passer-by has its color back.", said())

        act(screen, 0, "Turn to glass")
        act(screen, 0, "Pour the oil")
        assertChip(0, "Gone")
        assertEquals("Removed the passer-by.", said())
        assertEquals(emptyList(), custom(0))
    }

    @Test
    fun bringingBackWhatIsGoneIsSaid() = runComposeUiTest {
        val screen = show()
        press(screen, "vg-chip-0")
        press(screen, "vg-chip-0")
        assertChip(0, "Gone")

        press(screen, "vg-chip-0")

        assertChip(0, "Glass")
        assertEquals("Brought back the passer-by.", said())
    }

    @Test
    fun theChipsWakeWhenThePicturesArriveLater() = runComposeUiTest {
        val images = loadVanishingGlassImages()
        val state = VanishingGlassState()
        setContent {
            LabTheme(darkTheme = false) {
                Box(Modifier.size(427.dp, 812.dp)) {
                    VanishingGlassEraser(state, load = { awaitCancellation() })
                }
            }
        }
        waitForIdle()
        assertNull(state.images)
        Chips.forEach { onNodeWithTag(it).assertIsNotEnabled() }

        runOnUiThread { state.show(images) }
        waitForIdle()

        Chips.forEach { onNodeWithTag(it).assertIsEnabled() }
        onNodeWithTag("vg-chip-0").performClick()
        waitUntil(timeoutMillis = 30_000) { state.settled }
        waitForIdle()
        assertChip(0, "Glass")
    }

    @Test
    fun theGripIsASliderOnceGlassStands() = runComposeUiTest {
        val screen = show()
        onNodeWithTag("vg-grip").assertDoesNotExist()

        press(screen, "vg-chip-1")
        val grip = onNodeWithContentDescription("Oil level")
        val range = grip.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(OilRest..1f, range.range)
        assertEquals(OilRest, range.current)
        assertEquals(14, range.steps)

        grip.performSemanticsAction(SemanticsActions.SetProgress) { it(.5f) }
        settle(screen)
        assertEquals(.5f, screen.state.level, .001f)
        assertEquals(
            .5f,
            grip.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current,
        )
        grip.performSemanticsAction(SemanticsActions.OnClick)
        settle(screen)
        assertEquals(1f, screen.state.level)
    }

    @Test
    fun undoAndSaveWakeAsThereIsSomethingForThem() = runComposeUiTest {
        val screen = show()
        onNodeWithTag("vg-undo").assertIsNotEnabled()
        onNodeWithTag("vg-save").assertIsNotEnabled()

        press(screen, "vg-chip-2")
        onNodeWithTag("vg-undo").assertIsEnabled()
        onNodeWithTag("vg-save").assertIsNotEnabled()

        press(screen, "vg-chip-2")
        onNodeWithTag("vg-save").assertIsEnabled().assertTextContains("Save")
        press(screen, "vg-save")
        onNodeWithTag("vg-save").assertIsNotEnabled().assertTextContains("Saved")
        onNodeWithText("Saved a copy").assertExists()
        assertEquals("Saved a copy.", said())

        press(screen, "vg-undo")
        assertChip(2, "In photo")
        onNodeWithTag("vg-undo").assertIsNotEnabled()
        onNodeWithTag("vg-save").assertIsNotEnabled()
    }

    @Test
    fun aCircleDrawnOnThePhotoTurnsTheFigureInItToGlass() = runComposeUiTest {
        val screen = show()

        for ((i, shape) in assertNotNull(screen.state.images).shapes.withIndex()) {
            val box = shape.box
            onNodeWithTag("vg-photo").performTouchInput {
                val points =
                    (0..8).map {
                        val a = -1.6 + 5.6 * it / 8
                        val across = (box.width / 2 + .03f) * 1.28f
                        val down = (box.height / 2 + .03f) * 1.22f
                        Offset(
                            (box.center.x + across * cos(a).toFloat()) * width,
                            (box.center.y + down * sin(a).toFloat()) * height,
                        )
                    }
                down(points.first())
                points.drop(1).forEach { moveTo(it, 16) }
                up()
            }
            settle(screen)

            assertChip(i, "Glass")
            // A drag is the oil's while glass stands, so this one goes under before the next.
            press(screen, "vg-chip-$i")
        }
        assertEquals(6, screen.touches)
    }

    @Test
    fun theLiveRegionIsThereAndEmptyUntilSomethingHappens() = runComposeUiTest {
        val screen = show()
        assertNull(said())

        // The note goes by itself, so the clock is held to read it.
        mainClock.autoAdvance = false
        onNodeWithTag("vg-photo").performTouchInput {
            down(Offset(width * .1f, height * .08f))
            moveTo(Offset(width * .4f, height * .08f), 16)
            moveTo(Offset(width * .4f, height * .2f), 16)
            moveTo(Offset(width * .1f, height * .2f), 16)
            up()
        }
        mainClock.advanceTimeBy(700)

        onNodeWithText("Nothing to erase there").assertExists()
        assertEquals(
            "Nothing to erase there. Circle the passer-by, the umbrella or the trash can.",
            said(),
        )
        mainClock.autoAdvance = true
        settle(screen)
        onNodeWithText("Circle anything you want gone").assertExists()
    }

    @Test
    fun aDragPoursTheOilAndASecondFingerEndsIt() = runComposeUiTest {
        val screen = show()
        press(screen, "vg-chip-0")
        assertChip(0, "Glass")

        onNodeWithTag("vg-photo").performTouchInput {
            down(0, Offset(width / 2f, height * .9f))
            moveTo(0, Offset(width / 2f, height * .7f), 100)
        }
        assertTrue(screen.state.dragging, "oil ${screen.state.level}, ${screen.touches} touches")
        onNodeWithTag("vg-photo").performTouchInput { down(1, Offset(width * .2f, height * .2f)) }
        assertFalse(screen.state.dragging)
        onNodeWithTag("vg-photo").performTouchInput {
            up(1)
            up(0)
        }
        settle(screen)
        assertEquals(OilRest, screen.state.level)

        onNodeWithTag("vg-photo").performTouchInput {
            down(Offset(width / 2f, height * .9f))
            moveTo(Offset(width / 2f, height * .1f), 300)
            advanceEventTime(300)
            up()
        }
        settle(screen)
        assertEquals(1f, screen.state.level)
    }

    @Test
    fun backTakesTheGlassAwayBeforeItLeaves() = runComposeUiTest {
        val screen = show()
        fun back() {
            runOnUiThread { screen.back.backCompleted() }
            settle(screen)
        }
        back()
        assertEquals(1, screen.left)

        press(screen, "vg-chip-0")
        runOnUiThread {
            screen.back.backStarted(NavigationEvent(progress = 0f))
            screen.back.backProgressed(NavigationEvent(progress = .5f))
        }
        waitForIdle()
        assertEquals((OilRest + OilOff) / 2, screen.state.level, .001f)
        assertEquals(.5f, screen.state.rawColour(0), .001f)
        runOnUiThread { screen.back.backCancelled() }
        settle(screen)
        assertChip(0, "Glass")
        assertEquals(OilRest, screen.state.level)

        back()
        assertChip(0, "In photo")
        assertEquals(1, screen.left)

        press(screen, "vg-chip-0")
        press(screen, "vg-chip-0")
        back()
        assertEquals(2, screen.left)
        assertChip(0, "Gone")
    }

    // A resize under a finger would end its drag.
    @Test
    fun thePhotoHoldsStillWhileTheWordsChange() {
        for ((width, height, fontScale) in listOf(Triple(360, 640, 1.3f), Triple(320, 568, 2f))) {
            runComposeUiTest {
                val screen = show(width.dp, height.dp, fontScale)
                fun photo() = onNodeWithTag("vg-photo").getUnclippedBoundsInRoot()
                val start = photo()

                for (chip in 0..2) {
                    press(screen, "vg-chip-$chip")
                    assertEquals(start, photo(), "$width: chip $chip to glass")
                    press(screen, "vg-chip-$chip")
                    assertEquals(start, photo(), "$width: chip $chip gone")
                }
                press(screen, "vg-save")
                assertEquals(start, photo(), "$width: saved")
            }
        }
    }

    @Test
    fun nothingIsClippedAtTwiceTheTextSizeOnAnyStage() {
        for ((width, height) in listOf(427.dp to 812.dp, 320.dp to 568.dp, 640.dp to 270.dp)) {
            runComposeUiTest {
                val screen = show(width, height, fontScale = 2f)
                fun assertWhole() {
                    for (tag in listOf("vg-undo", "vg-save", "vg-photo") + Chips) {
                        val bounds = onNodeWithTag(tag).getBoundsInRoot()
                        val where = "$tag at $width x $height: $bounds"
                        assertTrue(bounds.left >= 0.dp && bounds.top >= 0.dp, where)
                        assertTrue(bounds.right <= width && bounds.bottom <= height, where)
                        assertTrue(bounds.right - bounds.left >= 40.dp, where)
                        assertTrue(bounds.bottom - bounds.top >= 40.dp, where)
                    }
                    val texts =
                        onAllNodes(
                                SemanticsMatcher.keyIsDefined(SemanticsProperties.Text),
                                useUnmergedTree = true,
                            )
                            .fetchSemanticsNodes()
                    assertTrue(texts.size >= 9, "${texts.size} texts")
                    for (node in texts) {
                        val layouts = mutableListOf<TextLayoutResult>()
                        runOnUiThread {
                            node.config[SemanticsActions.GetTextLayoutResult]
                                .action
                                ?.invoke(layouts)
                        }
                        val text = layouts.single().layoutInput.text.text
                        val bounds = node.boundsInRoot
                        // hasVisualOverflow is no use here: for wrapped text it compares against
                        // the width that was offered, not the width the lines take.
                        val layout = layouts.single()
                        assertFalse(layout.didOverflowHeight, "$text at $width")
                        for (line in 0 until layout.lineCount) {
                            assertTrue(
                                layout.getLineRight(line) - layout.getLineLeft(line) <=
                                    layout.size.width + 1,
                                "$text at $width",
                            )
                        }
                        assertTrue(
                            bounds.right <= width.value && bounds.bottom <= height.value,
                            "$text at $width x $height: $bounds",
                        )
                        assertTrue(
                            bounds.height >= layouts.single().size.height - 1,
                            "$text is cut at $width x $height",
                        )
                    }
                }
                assertWhole()
                press(screen, "vg-chip-0")
                press(screen, "vg-chip-0")
                assertWhole()
            }
        }
    }

    @Test
    fun theSystemsEdgeGestureIsKeptOffOnlyBesideWhatCanBeCircled() = runComposeUiTest {
        val shapes = assertNotNull(show().state.images).shapes
        val all = { _: GlassObject -> true }
        val can = shapes[GlassObject.TrashCan.ordinal].box
        val umbrella = shapes[GlassObject.Umbrella.ordinal].box
        val passer = shapes[GlassObject.PasserBy.ordinal].box

        assertEquals(
            umbrella.top - .035f to can.bottom + .035f,
            edgeSpan(shapes, LeftEdge, all),
        )
        assertEquals(passer.top - .035f to passer.bottom + .035f, edgeSpan(shapes, RightEdge, all))
        assertEquals(
            can.top - .035f to can.bottom + .035f,
            edgeSpan(shapes, LeftEdge) { it != GlassObject.Umbrella },
        )
        assertNull(edgeSpan(shapes, RightEdge) { it != GlassObject.PasserBy })
    }

    private companion object {
        val Chips = listOf("vg-chip-0", "vg-chip-1", "vg-chip-2")
    }
}
