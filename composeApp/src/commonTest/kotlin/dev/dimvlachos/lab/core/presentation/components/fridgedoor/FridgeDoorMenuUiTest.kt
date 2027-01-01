package dev.dimvlachos.lab.core.presentation.components.fridgedoor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.dimvlachos.lab.core.presentation.ui.FridgeDoorColors
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val Household =
    FridgeHousehold(
        "Hollis family",
        "Burlington, Vermont",
        listOf("M", "S", "T"),
        "Lake Placid",
        "Seven days to go",
        "A calm mountain lake at dawn",
    )

private val Names = listOf("Home", "Meals", "Shopping", "Calendar", "Chores")

private val Pages = Names.mapIndexed { i, name ->
    FridgePage(
        name = name,
        title = if (i == 0) "Friday" else name,
        subtitle = "June 12. Everyone is home by 6.",
        rows =
            listOf(
                FridgeRow("Recycling goes out", "Lemon chicken, Maya cooks", "6:30 PM"),
                FridgeRow("Birthday candles", "For Ruth", "Wednesday"),
            ),
        photo = i == 0,
        checks = i == 2,
        icon = "M4 7h16",
    )
}

@OptIn(ExperimentalComposeUiApi::class)
private class Fixed(override val inputMode: InputMode) : InputModeManager {
    override fun requestInputMode(inputMode: InputMode) = false
}

private val Touching = Fixed(InputMode.Touch)
private val Keyed = Fixed(InputMode.Keyboard)

@OptIn(ExperimentalTestApi::class)
class FridgeDoorMenuUiTest {
    private class Screen {
        val state = FridgeDoorState()
        val back = DirectNavigationEventInput()
        val ticks = mutableStateListOf<Int>()
        var left = 0
    }

    private fun ComposeUiTest.show(
        width: Int = 411,
        height: Int = 740,
        fontScale: Float = 1f,
        input: InputModeManager? = null,
    ): Screen {
        val screen = Screen()
        mainClock.autoAdvance = false
        setContent {
            val owner = rememberNavigationEventDispatcherOwner(parent = null)
            DisposableEffect(owner) {
                owner.navigationEventDispatcher.addInput(screen.back)
                onDispose { owner.navigationEventDispatcher.removeInput(screen.back) }
            }
            CompositionLocalProvider(
                LocalNavigationEventDispatcherOwner provides owner,
                LocalDensity provides Density(1f, fontScale),
                LocalInputModeManager provides (input ?: LocalInputModeManager.current),
            ) {
                NavigationBackHandler(
                    state = rememberNavigationEventState(NavigationEventInfo.None),
                    isBackEnabled = true,
                    onBackCompleted = { screen.left++ },
                )
                LabTheme(darkTheme = false) {
                    Box(Modifier.requiredSize(width.dp, height.dp).testTag("stage")) {
                        val toBuy = 6 - screen.ticks.size
                        FridgeDoorMenu(
                            state = screen.state,
                            household = Household,
                            pages = Pages,
                            notes =
                                listOf(
                                    "It’s Friday",
                                    "Chicken tonight",
                                    "$toBuy to buy",
                                    "Soccer at 4:15",
                                    "5 left",
                                ),
                            ticked = { _, row -> row in screen.ticks },
                            onTick = { _, row -> screen.ticks += row },
                        )
                    }
                }
            }
        }
        pass()
        return screen
    }

    private fun ComposeUiTest.pass(ms: Long = 100) {
        mainClock.advanceTimeBy(ms)
        waitForIdle()
    }

    private fun ComposeUiTest.tap(description: String) {
        onNodeWithContentDescription(description).performClick()
        pass(4_000)
    }

    private fun ComposeUiTest.assertAbsent(description: String) {
        onAllNodesWithContentDescription(description).assertCountEquals(0)
    }

    @Test
    fun theButtonOpensAndAnItemClosesOntoItsPage() = runComposeUiTest {
        val screen = show()

        tap("Open menu")

        assertTrue(screen.state.open)
        assertEquals(MaxAngle, screen.state.angle, .3f)

        tap("Shopping, 6 to buy")

        assertTrue(screen.state.stuck)
        assertEquals(2, screen.state.page)
        onNode(hasText("Shopping") and isHeading()).assertIsDisplayed()
    }

    @Test
    fun aTapOnTheOpenDoorClosesIt() = runComposeUiTest {
        val screen = show()
        tap("Open menu")

        tap("Close menu")

        assertTrue(screen.state.stuck)
        assertEquals(0, screen.state.page)
    }

    @Test
    fun aDragFromThePageOpensTheDoor() = runComposeUiTest {
        val screen = show()

        onNodeWithTag("fridge").performTouchInput {
            swipe(Offset(60f, 450f), Offset(300f, 450f), durationMillis = 300)
        }
        pass(4_000)

        assertTrue(screen.state.open)
    }

    @Test
    fun aVerticalDragScrollsAndLeavesTheDoor() = runComposeUiTest {
        val screen = show(height = 480, fontScale = 2f)
        val title = onNodeWithText("Friday")
        val before = title.fetchSemanticsNode().positionInRoot.y

        onNodeWithTag("fridge").performTouchInput {
            swipe(Offset(200f, 400f), Offset(230f, 150f), durationMillis = 300)
        }
        pass(2_000)

        assertTrue(screen.state.stuck)
        assertTrue(!screen.state.open)
        assertTrue(title.fetchSemanticsNode().positionInRoot.y < before - 20f)
    }

    @Test
    fun ticksChangeTheCount() = runComposeUiTest {
        show()
        tap("Open menu")
        tap("Shopping, 6 to buy")

        onNodeWithText("Birthday candles").performClick()
        pass(1_000)
        tap("Open menu")

        onNodeWithContentDescription("Shopping, 5 to buy").assertIsDisplayed()
    }

    @Test
    fun theOpenMenuReadsInOrder() = runComposeUiTest {
        show()

        tap("Open menu")

        val read =
            onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.TraversalIndex))
                .fetchSemanticsNodes()
                .sortedBy { it.config[SemanticsProperties.TraversalIndex] }
                .map { it.description() }
        assertEquals(
            listOf(
                "Main menu",
                "Home, It’s Friday",
                "Meals, Chicken tonight",
                "Shopping, 6 to buy",
                "Calendar, Soccer at 4:15",
                "Chores, 5 left",
                "Close menu",
            ),
            read,
        )
    }

    @Test
    fun focusGoesToTheCurrentItemAndBackToTheButton() = runComposeUiTest {
        show()
        tap("Open menu")

        onNodeWithContentDescription("Home, It’s Friday").assertIsFocused()

        tap("Meals, Chicken tonight")

        onNodeWithContentDescription("Open menu").assertIsFocused()
    }

    @Test
    fun thePageIsOutOfReachWhileOpenAndTheItemsWhileShut() = runComposeUiTest {
        show()
        assertAbsent("Home, It’s Friday")
        assertAbsent("Close menu")

        tap("Open menu")

        assertAbsent("Open menu")
        onNodeWithText("Friday").assertDoesNotExist()
    }

    @Test
    fun backShutsTheDoorBeforeItLeaves() = runComposeUiTest {
        val screen = show()
        tap("Open menu")

        runOnUiThread {
            screen.back.backStarted(NavigationEvent(progress = 0f))
            screen.back.backProgressed(NavigationEvent(progress = .5f))
        }
        pass(500)
        assertEquals(MaxAngle / 2f, screen.state.angle, 1f)

        runOnUiThread { screen.back.backCancelled() }
        pass(3_000)
        assertEquals(MaxAngle, screen.state.angle, .3f)

        runOnUiThread { screen.back.backCompleted() }
        pass(4_000)
        assertTrue(screen.state.stuck)
        assertEquals(0, screen.left)

        runOnUiThread { screen.back.backCompleted() }
        pass()
        assertEquals(1, screen.left)
    }

    @Test
    fun backWhileAFingerDragsTheDoorOpenShutsIt() = runComposeUiTest {
        val screen = show()
        onNodeWithTag("fridge").performTouchInput {
            down(Offset(60f, 450f))
            moveTo(Offset(300f, 450f), delayMillis = 100)
        }
        pass(500)

        runOnUiThread { screen.back.backCompleted() }
        pass(4_000)

        assertEquals(0, screen.left)
        assertTrue(screen.state.stuck)
        onNodeWithTag("fridge").performTouchInput {
            moveTo(Offset(320f, 450f), delayMillis = 100)
            up()
        }
        pass(4_000)
        assertTrue(screen.state.stuck)
        assertTrue(!screen.state.open)
    }

    @Test
    fun aBackSwipeWhileAFingerDragsTheDoorOpenShutsIt() = runComposeUiTest {
        val screen = show()
        onNodeWithTag("fridge").performTouchInput {
            down(Offset(60f, 450f))
            moveTo(Offset(300f, 450f), delayMillis = 100)
        }
        pass(500)

        runOnUiThread {
            screen.back.backStarted(NavigationEvent(progress = 0f))
            screen.back.backProgressed(NavigationEvent(progress = .5f))
        }
        pass(300)
        runOnUiThread { screen.back.backCompleted() }
        pass(4_000)

        assertEquals(0, screen.left)
        assertTrue(screen.state.stuck)
        assertTrue(!screen.state.open)
    }

    @Test
    fun backWhileAFingerHoldsTheOpenDoorShutsItForGood() = runComposeUiTest {
        val screen = show()
        tap("Open menu")
        onNodeWithTag("fridge").performTouchInput {
            down(Offset(390f, 450f))
            moveTo(Offset(360f, 450f), delayMillis = 100)
        }
        pass(500)

        runOnUiThread { screen.back.backCompleted() }
        pass(500)
        onNodeWithTag("fridge").performTouchInput { up() }
        pass(4_000)

        assertTrue(screen.state.stuck)
        assertTrue(!screen.state.open)
        assertEquals(0, screen.left)
    }

    @Test
    fun theLiftAfterBackDoesNotPressTheDoor() = runComposeUiTest {
        val screen = show()
        tap("Open menu")
        onNodeWithTag("fridge").performTouchInput { down(Offset(390f, 450f)) }
        pass()

        runOnUiThread { screen.back.backCompleted() }
        pass()
        onNodeWithTag("fridge").performTouchInput { up() }
        pass(4_000)

        assertTrue(screen.state.stuck)
        assertTrue(!screen.state.open)
    }

    @Test
    fun backWhileTheDoorSwingsShutByItselfLeaves() = runComposeUiTest {
        val screen = show()
        tap("Open menu")
        onNodeWithContentDescription("Meals, Chicken tonight").performClick()
        pass(100)

        runOnUiThread { screen.back.backCompleted() }
        pass()

        assertEquals(1, screen.left)
    }

    @Test
    fun asSecondFingerPicksNoItemWhileAFirstIsDown() = runComposeUiTest {
        val screen = show()
        tap("Open menu")
        val item = centreOf("Shopping, 6 to buy")

        onNodeWithTag("fridge").performTouchInput {
            down(0, Offset(200f, 730f))
            down(1, item)
            up(1)
        }
        pass(2_000)

        assertTrue(screen.state.open)
        assertEquals(0, screen.state.page)
    }

    @Test
    fun aSecondFingerTicksNothingWhileAFirstIsDown() = runComposeUiTest {
        val screen = show()
        tap("Open menu")
        tap("Shopping, 6 to buy")
        val row = onNodeWithText("Birthday candles").fetchSemanticsNode().boundsInRoot.center
        val stage = onNodeWithTag("fridge").fetchSemanticsNode().positionInRoot

        onNodeWithTag("fridge").performTouchInput {
            down(0, Offset(390f, 700f))
            down(1, row - stage)
            up(1)
            up(0)
        }
        pass(1_000)

        assertEquals(emptyList<Int>(), screen.ticks.toList())
    }

    @Test
    fun aSecondFingerNeitherScrollsNorOpensWhileAFirstScrolls() = runComposeUiTest {
        val screen = show(height = 480, fontScale = 2f)
        val title = onNodeWithText("Friday")
        val button = centreOf("Open menu")

        onNodeWithTag("fridge").performTouchInput {
            down(0, Offset(300f, 430f))
            moveTo(0, Offset(300f, 380f), delayMillis = 100)
        }
        pass(500)
        val before = title.fetchSemanticsNode().positionInRoot.y
        onNodeWithTag("fridge").performTouchInput {
            down(1, Offset(100f, 400f))
            moveTo(1, Offset(100f, 250f), delayMillis = 100)
            up(1)
            down(1, button)
            up(1)
        }
        pass(2_000)

        assertEquals(before, title.fetchSemanticsNode().positionInRoot.y, 1f)
        assertTrue(!screen.state.open)
    }

    @Test
    fun noTextOnTheShelvesIsRead() = runComposeUiTest {
        show()
        tap("Open menu")

        val labels =
            listOf(
                "fridge-household" to "Hollis family",
                "fridge-household" to "Burlington, Vermont",
                "fridge-label-1" to "Meals",
                "fridge-label-1" to "Chicken tonight",
            )
        for ((label, text) in labels) {
            val node =
                onNode(hasText(text) and hasAnyAncestor(hasTestTag(label)), useUnmergedTree = true)
                    .fetchSemanticsNode()
            assertTrue(SemanticsProperties.HideFromAccessibility in node.config, "$text is read")
        }
    }

    @Test
    fun focusMovesInTouchModeAndLooksLikeNothing() = runComposeUiTest {
        show(input = Touching)
        val button = onNodeWithContentDescription("Open menu")
        val before = button.captureToImage().toPixelMap()

        tap("Open menu")

        val item = onNodeWithContentDescription("Home, It’s Friday")
        item.assertIsFocused()
        val edge = item.captureToImage().toPixelMap()
        assertTrue(edge[0, edge.height / 2] != FridgeDoorColors.Light.here, "a focus ring")

        tap("Meals, Chicken tonight")
        tap("Open menu")
        tap("Home, It’s Friday")

        button.assertIsFocused()
        val after = button.captureToImage().toPixelMap()
        assertEquals(before[before.width / 2, 4], after[after.width / 2, 4])
    }

    @Test
    fun aTapOnTheShutDoorPicksNoItem() = runComposeUiTest {
        val screen = show()
        tap("Open menu")
        val item = centreOf("Shopping, 6 to buy")
        tap("Home, It’s Friday")

        onNodeWithTag("fridge").performTouchInput { click(item) }
        pass(2_000)

        assertEquals(0, screen.state.page)
        assertTrue(!screen.state.open)
    }

    @Test
    fun aTapBesideTheItemsTicksNothingOnTheOpenDoor() = runComposeUiTest {
        val screen = show()
        tap("Open menu")
        tap("Shopping, 6 to buy")
        val row = onNodeWithText("Birthday candles").fetchSemanticsNode().boundsInRoot
        val layout = FridgeDoorLayout(411f, 740f)
        tap("Open menu")
        val between = layout.shelfOf(0) + 4f
        assertTrue(between in row.top - 20f..row.bottom + 20f, "no row beside the gap")

        onNodeWithTag("fridge").performTouchInput { click(Offset(100f, between)) }
        pass(1_000)

        assertEquals(emptyList<Int>(), screen.ticks.toList())
        assertTrue(screen.state.open)
    }

    @Test
    fun aKeyboardStillSeesWhereItIs() = runComposeUiTest {
        show(input = Keyed)

        tap("Open menu")

        val item = onNodeWithContentDescription("Home, It’s Friday")
        val edge = item.captureToImage().toPixelMap()
        assertEquals(FridgeDoorColors.Light.here, edge[0, edge.height / 2])
    }

    @Test
    fun theItemsSayWhichPageIsOnTheDoor() = runComposeUiTest {
        show()
        tap("Open menu")
        onNodeWithContentDescription("Home, It’s Friday").assertIsSelected()
        tap("Shopping, 6 to buy")

        tap("Open menu")

        onNodeWithContentDescription("Shopping, 6 to buy").assertIsSelected()
        onNodeWithContentDescription("Home, It’s Friday").assertIsNotSelected()
    }

    @Test
    fun thePhotoAndItsCaptionFitAWideStage() = runComposeUiTest {
        show(735, 268)
        val stage = onNodeWithTag("stage").fetchSemanticsNode()

        val photo =
            box(
                onNodeWithContentDescription("A calm mountain lake at dawn").fetchSemanticsNode(),
                stage,
            )
        val caption =
            box(
                onNodeWithText("Seven days to go", useUnmergedTree = true).fetchSemanticsNode(),
                stage,
            )

        assertTrue(photo.bottom <= 268f, "the photo ends at ${photo.bottom}")
        assertTrue(caption.bottom <= photo.bottom, "the caption ends at ${caption.bottom}")
        assertTrue(caption.top >= photo.top, "the caption starts at ${caption.top}")
    }

    @Test fun everyJarKeepsItsLineOnAWideStage() = assertEveryLine(735, 268, fontScale = 1f)

    @Test fun everyJarKeepsItsLineWithLargeText() = assertEveryLine(426, 880, fontScale = 2f)

    private fun assertEveryLine(width: Int, height: Int, fontScale: Float) = runComposeUiTest {
        show(width, height, fontScale)
        val stage = onNodeWithTag("stage").fetchSemanticsNode()
        val layout = FridgeDoorLayout(width.toFloat(), height.toFloat())

        val notes = listOf("It’s Friday", "Chicken tonight", "6 to buy", "Soccer at 4:15", "5 left")
        notes.forEachIndexed { i, note ->
            val line =
                onNode(
                    hasText(note) and hasAnyAncestor(hasTestTag("fridge-label-$i")),
                    useUnmergedTree = true,
                )
            line.assertExists()
            val right = box(line.fetchSemanticsNode(), stage).right
            val room = layout.itemLeft(i) + layout.itemWidth(i)
            assertTrue(right <= room + 1f, "$note ends at $right, past $room")
        }
        assertTextsWhole()
    }

    private fun ComposeUiTest.centreOf(description: String): Offset =
        onNodeWithContentDescription(description).fetchSemanticsNode().boundsInRoot.center -
            onNodeWithTag("fridge").fetchSemanticsNode().positionInRoot

    @Test fun nothingIsCutWithLargeTextOnATallPhone() = assertNothingCut(411, 790)

    @Test fun nothingIsCutWithLargeTextOnASmallPhone() = assertNothingCut(320, 480)

    @Test fun nothingIsCutWithLargeTextOnAWideStage() = assertNothingCut(640, 270)

    private fun assertNothingCut(width: Int, height: Int) = runComposeUiTest {
        val screen = show(width, height, fontScale = 2f)
        assertTextsWhole()
        runOnUiThread { screen.state.setOpen(true) }
        pass(4_000)
        assertTextsWhole()

        val stage = onNodeWithTag("stage").fetchSemanticsNode()
        val layout = FridgeDoorLayout(width.toFloat(), height.toFloat())
        val labels =
            List(5) { box(onNodeWithTag("fridge-label-$it", true).fetchSemanticsNode(), stage) }
        labels.forEachIndexed { i, label ->
            val shelf = layout.shelfOf(i)
            assertTrue(label.left >= 0f && label.right <= width, "label $i is off the stage")
            assertTrue(label.bottom <= shelf, "label $i is under its shelf: $label")
            assertTrue(label.top >= shelf - layout.rowHeight, "label $i rises too far: $label")
        }
        if (!layout.wide) {
            val who = box(onNodeWithTag("fridge-household", true).fetchSemanticsNode(), stage)
            assertTrue(who.top >= 0f && who.bottom <= labels[0].top, "$who over ${labels[0]}")
        }
    }

    private fun ComposeUiTest.assertTextsWhole() {
        val texts =
            onAllNodes(
                    SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
                    useUnmergedTree = true,
                )
                .fetchSemanticsNodes()
        assertTrue(texts.isNotEmpty())
        for (node in texts) {
            val results = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            val result = results.single()
            // Not hasVisualOverflow: the result rebuilt for semantics lays an unwrapped line out
            // as wide as it was allowed, and calls any narrower node cut.
            val widest =
                (0 until result.lineCount).maxOf {
                    result.getLineRight(it) - result.getLineLeft(it)
                }
            assertTrue(
                widest <= result.size.width + 1f &&
                    result.multiParagraph.height <= result.size.height + 1f,
                "cut: ${result.layoutInput.text} in ${result.size}, its line $widest wide",
            )
        }
    }

    private fun box(node: SemanticsNode, stage: SemanticsNode) =
        androidx.compose.ui.geometry.Rect(
            node.positionInRoot - stage.positionInRoot,
            androidx.compose.ui.geometry.Size(
                node.size.width.toFloat(),
                node.size.height.toFloat(),
            ),
        )

    private fun SemanticsNode.description(): String? =
        config.getOrNull(SemanticsProperties.ContentDescription)?.single()
}
