package dev.dimvlachos.lab.core.presentation.components.bedsheet

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.BedsheetColors
import kotlin.math.hypot
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.filterNotNull

private const val Nowhere = "nothing on the screen"
private const val Closed = "Reserve your stay, $186 a night"
private const val Close = "Close the reservation sheet"
private const val PageText = "A quiet corner room above the harbor."
private val Stays = listOf("Weekend", "Long weekend", "Whole week")
private val Controls = Stays + listOf("One guest fewer", "One guest more", "Reserve", "Calendar")
private const val Wait = 30_000L

@OptIn(ExperimentalTestApi::class)
class BedsheetSheetUiTest {
    @BeforeTest fun graphics() = registerComposeGraphics()

    private class Owner : LifecycleOwner {
        override val lifecycle =
            LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    private class Stage(val width: Int, val height: Int, reducedMotion: Boolean) {
        val state = BedsheetState(reducedMotion)
        val loom = BedsheetLoom()
        val back = DirectNavigationEventInput()
        val owner = Owner()
        var left = 0
        var stay by mutableStateOf(1)
        var guests by mutableStateOf(2)
        var reserved by mutableStateOf(false)
        var saved = 0
        var taken = false
        var pages = 0
        var run by mutableIntStateOf(0)
        val prints = mutableListOf<ImageBitmap>()
        lateinit var focus: FocusManager
    }

    private fun ComposeUiTest.sheet(
        width: Int = 411,
        height: Int = 811,
        fontScale: Float = 1f,
        direction: LayoutDirection = LayoutDirection.Ltr,
        reducedMotion: Boolean = false,
    ): Stage {
        val stage = Stage(width, height, reducedMotion)
        setContent {
            val navigation = rememberNavigationEventDispatcherOwner(parent = null)
            DisposableEffect(navigation) {
                navigation.navigationEventDispatcher.addInput(stage.back)
                onDispose { navigation.navigationEventDispatcher.removeInput(stage.back) }
            }
            CompositionLocalProvider(
                LocalNavigationEventDispatcherOwner provides navigation,
                LocalLifecycleOwner provides stage.owner,
                LocalDensity provides Density(1f, fontScale),
                LocalLayoutDirection provides direction,
            ) {
                NavigationBackHandler(
                    state = rememberNavigationEventState(NavigationEventInfo.None),
                    onBackCompleted = { stage.left++ },
                )
                stage.focus = LocalFocusManager.current
                val print = rememberBedsheetPrint()
                LaunchedEffect(print) {
                    snapshotFlow { print.image }.filterNotNull().collect { stage.prints += it }
                }
                Box(
                    Modifier.size(width.dp, height.dp).testTag("stage").pointerInput(stage) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (stage.taken) event.changes.forEach { it.consume() }
                            }
                        }
                    },
                ) {
                    key(stage.run) {
                        BedsheetSheet(
                            state = stage.state,
                            colors = BedsheetColors.Light,
                            loom = stage.loom,
                            look = { listOf(stage.stay, stage.guests, stage.reserved) },
                            reducedMotion = reducedMotion,
                            print = print,
                            page = { Page(stage) },
                        ) {
                            Form(stage, wide = width > height)
                        }
                    }
                }
            }
        }
        waitUntil(timeoutMillis = Wait) { stage.loom.linen != null && stage.prints.isNotEmpty() }
        waitForIdle()
        return stage
    }

    @Composable
    private fun Page(stage: Stage) {
        SideEffect { stage.pages++ }
        Box(Modifier.fillMaxSize()) {
            BasicText(PageText, Modifier.align(Alignment.TopStart).padding(22.dp))
            Box(
                Modifier.align(Alignment.TopEnd)
                    .size(48.dp)
                    .clickable { stage.saved++ }
                    .semantics { contentDescription = "Save this room" },
            )
        }
    }

    @Composable
    private fun SheetFormScope.Form(stage: Stage, wide: Boolean) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().height(62.dp).padding(horizontal = 22.dp)) {
                BasicText("Reserve your stay")
            }
            val rest = Modifier.weight(1f, fill = false).scrolling()
            if (wide) {
                Row(rest) {
                    Column(Modifier.weight(1f)) { Rows(stage, 48) }
                    Column(Modifier.weight(1f)) { Rest(stage) }
                }
            } else {
                Column(rest) {
                    Guests(stage)
                    Rows(stage, 60)
                    Book(stage)
                }
            }
        }
    }

    @Composable
    private fun SheetFormScope.Rest(stage: Stage) {
        Guests(stage)
        Book(stage)
    }

    @Composable
    private fun SheetFormScope.Guests(stage: Stage) {
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 22.dp)) {
            BasicText("Guests ${stage.guests}", Modifier.weight(1f))
            for ((label, by) in listOf("One guest fewer" to -1, "One guest more" to 1)) {
                Box(
                    Modifier.size(48.dp)
                        .control { stage.guests = (stage.guests + by).coerceIn(1, 3) }
                        .semantics { contentDescription = label },
                )
            }
        }
    }

    @Composable
    private fun SheetFormScope.Rows(stage: Stage, height: Int) {
        Stays.forEachIndexed { i, name ->
            Row(
                Modifier.fillMaxWidth()
                    .heightIn(min = height.dp)
                    .band { stage.stay == i }
                    .control(role = Role.RadioButton) {
                        stage.stay = i
                        stage.reserved = false
                    }
                    .semantics {
                        contentDescription = name
                        selected = stage.stay == i
                    }
                    .padding(horizontal = 22.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(name)
            }
        }
    }

    @Composable
    private fun SheetFormScope.Book(stage: Stage) {
        Box(
            Modifier.fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .heightIn(min = 54.dp)
                .patch()
                .control { stage.reserved = !stage.reserved }
                .semantics { contentDescription = "Reserve" },
            contentAlignment = Alignment.Center,
        ) {
            Changing({ if (stage.reserved) "Reserved" else "Reserve" }) {
                BasicText(it)
            }
        }
        Box(
            Modifier.size(width = 120.dp, height = 24.dp)
                .control { stage.saved++ }
                .semantics { contentDescription = "Calendar" },
        ) {
            BasicText("Free cancellation", style = TextStyle(fontSize = 13.sp))
        }
    }

    private fun ComposeUiTest.touch(at: Offset) {
        onNodeWithTag("stage").performTouchInput {
            down(at)
            up()
        }
    }

    private fun ComposeUiTest.flick(stage: Stage, by: Float, millis: Long) {
        onNodeWithTag("stage").performTouchInput {
            val from = Offset(stage.width / 2f, stage.state.hemSeen + 30f)
            swipe(from, from + Offset(0f, by), millis)
        }
    }

    private fun ComposeUiTest.still(stage: Stage) {
        mainClock.autoAdvance = true
        waitUntil(timeoutMillis = Wait) { !stage.state.awake }
        waitForIdle()
    }

    // Open, the hem and the area above it both shut the sheet.
    private fun ComposeUiTest.act(on: String) {
        onAllNodesWithContentDescription(on)
            .onFirst()
            .performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
    }

    private fun ComposeUiTest.onHem(stage: Stage) =
        Offset(stage.width / 2f, stage.state.hemSeen + 30f)

    private fun ComposeUiTest.flat(stage: Stage, control: String): ClothPoint {
        val bounds = onNodeWithContentDescription(control).getUnclippedBoundsInRoot()
        return ClothPoint(
            (bounds.left + bounds.right).value / 2 - stage.state.place.left,
            (bounds.top + bounds.bottom).value / 2 - stage.state.hemSeen,
        )
    }

    private fun drawn(stage: Stage, at: ClothPoint): Offset {
        val skin = BedsheetSkin(stage.state.cloth)
        skin.shape(1f)
        var best = 0
        var nearest = Float.MAX_VALUE
        for (i in 0 until skin.corners) {
            val apart = hypot(skin.u(i) - at.u, skin.v(i) - at.v)
            if (apart < nearest) {
                nearest = apart
                best = i
            }
        }
        return Offset(skin.positions[2 * best], skin.positions[2 * best + 1])
    }

    private fun ComposeUiTest.fly(frames: Int) {
        repeat(frames) { mainClock.advanceTimeByFrame() }
    }

    @Test
    fun aFlickThrowsItOpenAndAFlickShutsIt() = runComposeUiTest {
        val stage = sheet()

        flick(stage, -190f, 130)
        still(stage)
        assertEquals(SheetEnd.Open, stage.state.end)
        assertEquals(stage.state.place.open, stage.state.hemY)

        flick(stage, 190f, 130)
        still(stage)
        assertEquals(SheetEnd.Shut, stage.state.end)
    }

    @Test
    fun aTapOnTheHemThrowsItAndATapOnThePageShutsIt() = runComposeUiTest {
        val stage = sheet()

        touch(onHem(stage))
        still(stage)
        assertEquals(SheetEnd.Open, stage.state.end)

        // The heart lies under the tap: the page is not pressed while the sheet is over it.
        touch(Offset(stage.width - 24f, 24f))
        still(stage)
        assertEquals(SheetEnd.Shut, stage.state.end)
        assertEquals(0, stage.saved)

        touch(Offset(stage.width - 24f, 24f))
        assertEquals(1, stage.saved)
    }

    @Test
    fun aScreenReaderOpensAndShutsItInOneStep() = runComposeUiTest {
        val stage = sheet()
        mainClock.autoAdvance = false

        onNodeWithContentDescription(Closed).performSemanticsAction(SemanticsActions.Expand)
        assertEquals(SheetEnd.Open, stage.state.end)
        assertFalse(stage.state.moving)
        assertEquals(stage.state.place.open, stage.state.hemY)
        fly(2)

        onNodeWithContentDescription(PageText).assertDoesNotExist()
        onNode(hasClose() and hasExpandOrCollapse())
            .performSemanticsAction(SemanticsActions.Collapse)
        assertEquals(SheetEnd.Shut, stage.state.end)
        assertFalse(stage.state.moving)
        fly(2)

        onNodeWithContentDescription(Closed).performSemanticsAction(SemanticsActions.OnClick)
        fly(2)
        onNode(hasClose() and !hasExpandOrCollapse())
            .performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(SheetEnd.Shut, stage.state.end)
        assertFalse(stage.state.moving)
    }

    private fun hasClose() =
        SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf(Close))

    private fun hasExpandOrCollapse() = SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse)

    @Test
    fun theFormAndThePageAreReadOneAtATime() = runComposeUiTest {
        val stage = sheet()
        for (control in Controls) onNodeWithContentDescription(control).assertDoesNotExist()
        onNodeWithText(PageText).assertExists()

        act(Closed)
        for (control in Controls) onNodeWithContentDescription(control).assertExists()
        onNodeWithText(PageText).assertDoesNotExist()
        assertEquals(0, stage.left)
    }

    @Test
    fun backPullsTheHemAndThenShutsIt() = runComposeUiTest {
        val stage = sheet()
        act(Closed)
        mainClock.autoAdvance = false

        runOnIdle {
            stage.back.backStarted(NavigationEvent())
            stage.back.backProgressed(NavigationEvent(progress = 1f))
        }
        fly(40)
        val place = stage.state.place
        val held = place.open + (place.shut - place.open) * .3f
        assertTrue(kotlin.math.abs(stage.state.hemY - held) < 6f, "${stage.state.hemY}, $held")
        runOnIdle { stage.back.backCancelled() }
        still(stage)
        assertEquals(SheetEnd.Open, stage.state.end)

        runOnIdle {
            stage.back.backStarted(NavigationEvent())
            stage.back.backCompleted()
        }
        still(stage)
        assertEquals(SheetEnd.Shut, stage.state.end)
        assertEquals(0, stage.left)

        runOnIdle {
            stage.back.backStarted(NavigationEvent())
            stage.back.backCompleted()
        }
        waitForIdle()
        assertEquals(1, stage.left)
    }

    @Test
    fun aFingerTheSystemTakesBesideTheSheetDoesNotShutIt() = runComposeUiTest {
        val stage = sheet()
        act(Closed)
        onNodeWithTag("stage").performTouchInput {
            down(Offset(1f, stage.state.hemSeen + 30f))
            stage.taken = true
            up()
        }
        waitForIdle()
        assertEquals(SheetEnd.Open, stage.state.end)
    }

    @Test
    fun theKeysThrowItAndEscapeShutsIt() = runComposeUiTest {
        val stage = sheet()
        onNodeWithContentDescription(Closed).requestFocus()
        mainClock.autoAdvance = false
        onNodeWithContentDescription(Closed).performKeyInput { pressKey(Key.Enter) }
        fly(3)
        assertTrue(stage.state.moving)
        still(stage)
        assertEquals(SheetEnd.Open, stage.state.end)

        onNodeWithContentDescription(Stays[2]).requestFocus()
        onNodeWithContentDescription(Stays[2]).performKeyInput { pressKey(Key.Spacebar) }
        waitForIdle()
        assertEquals(2, stage.stay)

        onNodeWithContentDescription(Stays[2]).performKeyInput { pressKey(Key.Escape) }
        still(stage)
        assertEquals(SheetEnd.Shut, stage.state.end)
        onNodeWithContentDescription(Closed).assertIsFocused()
    }

    private fun ComposeUiTest.tabbed(stage: Stage): Set<String> = buildSet {
        repeat(2 * Controls.size) {
            runOnIdle { stage.focus.moveFocus(FocusDirection.Next) }
            waitForIdle()
            val focused = onAllNodes(isFocused()).fetchSemanticsNodes()
            if (focused.isEmpty()) add(Nowhere)
            for (node in focused) {
                addAll(
                    node.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() },
                )
            }
        }
    }

    @Test
    fun tabReachesTheFormOnlyWhileTheSheetIsOpen() = runComposeUiTest {
        val stage = sheet()

        val shut = tabbed(stage)
        assertTrue(Closed in shut, "$shut")
        assertTrue(shut.none { it in Controls || it == Nowhere }, "$shut")

        act(Closed)
        val open = tabbed(stage)
        assertTrue(open.containsAll(Controls + Close), "$open")
        assertFalse("Save this room" in open, "$open")
    }

    @Test
    fun aStayIsTappedWhereItLies() = runComposeUiTest {
        val stage = sheet()
        act(Closed)

        val bounds = onNodeWithContentDescription(Stays[0]).getUnclippedBoundsInRoot()
        touch(Offset(60f, (bounds.top + bounds.bottom).value / 2))
        still(stage)

        assertEquals(0, stage.stay)
        assertEquals(SheetEnd.Open, stage.state.end)
    }

    @Test
    fun aStayIsTappedInTheAirWhereItIsDrawn() = runComposeUiTest {
        val stage = sheet()
        act(Closed)
        val at = flat(stage, Stays[0])
        act(Close)
        still(stage)
        mainClock.autoAdvance = false
        runOnIdle { stage.state.tapHem() }
        fly(24)
        assertTrue(stage.state.moving)
        val seen = drawn(stage, at)
        val lies = Offset(at.u + stage.state.place.left, at.v + stage.state.hemSeen)
        assertTrue((seen - lies).getDistance() > 30f, "drawn $seen, lies $lies")

        // Where the composable lies the cloth shows something else.
        val beside = BedsheetSkin(stage.state.cloth).also { it.shape(1f) }.lookup(lies.x, lies.y)
        assertTrue(beside == null || kotlin.math.abs(beside.v - at.v) > 30f)
        touch(lies)
        fly(1)
        assertEquals(1, stage.stay)

        touch(drawn(stage, at))
        fly(1)
        assertEquals(0, stage.stay)
        assertTrue(stage.state.moving)
        still(stage)
        assertEquals(SheetEnd.Open, stage.state.end)
    }

    @Test
    fun aTapBesideTheClosingClothIsThePages() = runComposeUiTest {
        val stage = sheet()
        act(Closed)
        mainClock.autoAdvance = false
        runOnIdle { stage.state.close() }
        fly(15)
        assertTrue(stage.state.moving)

        touch(Offset(stage.width - 24f, 24f))
        fly(1)

        assertEquals(1, stage.saved)
        assertEquals(SheetEnd.Shut, stage.state.end)
    }

    @Test
    fun aSecondFingerEndsADragWithoutTheSpeedItHadBefore() = runComposeUiTest {
        val stage = sheet()
        mainClock.autoAdvance = false
        val hem = onHem(stage)
        onNodeWithTag("stage").performTouchInput { down(0, hem) }
        repeat(6) {
            onNodeWithTag("stage").performTouchInput { moveBy(0, Offset(0f, -30f), 16) }
            fly(1)
        }
        onNodeWithTag("stage").performTouchInput { advanceEventTime(350) }
        fly(21)
        val held = stage.state.hemY

        onNodeWithTag("stage").performTouchInput { down(1, Offset(60f, 60f)) }
        fly(3)

        assertFalse(stage.state.dragging)
        assertTrue(stage.state.hemY >= held - 1f, "${stage.state.hemY}, held at $held")
    }

    @Test
    fun aFingerThatSlidAlongTheHemDoesNotTapIt() = runComposeUiTest {
        val stage = sheet()

        onNodeWithTag("stage").performTouchInput {
            down(Offset(80f, onHemAt(stage).y))
            moveBy(Offset(200f, 0f), 100)
            up()
        }
        waitForIdle()

        assertEquals(SheetEnd.Shut, stage.state.end)
    }

    @Test
    fun aFingerThatSlidOffAStayInTheAirDoesNotPickIt() = runComposeUiTest {
        val stage = sheet()
        act(Closed)
        val at = flat(stage, Stays[0])
        act(Close)
        still(stage)
        mainClock.autoAdvance = false
        runOnIdle { stage.state.tapHem() }
        fly(24)

        onNodeWithTag("stage").performTouchInput {
            down(drawn(stage, at))
            moveBy(Offset(150f, 0f), 32)
            up()
        }
        fly(1)

        assertEquals(1, stage.stay)
    }

    @Test
    fun shownAgainItLiesThereFromTheFirstFrame() = runComposeUiTest {
        val stage = sheet()
        act(Closed)
        val before = onNodeWithTag("stage").captureToImage().toPixelMap()
        mainClock.autoAdvance = false

        runOnIdle { stage.run++ }
        fly(1)

        val after = onNodeWithTag("stage").captureToImage().toPixelMap()
        val apart =
            (0 until before.height step 5).sumOf { y ->
                (0 until before.width step 5).count { x -> before[x, y] != after[x, y] }
            }
        assertEquals(0, apart)
    }

    @Test
    fun aThrowWithNothingNewMakesNoPrintAndAPickInTheAirMakesOne() = runComposeUiTest {
        val stage = sheet()
        val first = stage.prints.size

        touch(onHem(stage))
        still(stage)
        assertEquals(first, stage.prints.size)

        act(Close)
        still(stage)
        mainClock.autoAdvance = false
        runOnIdle { stage.state.tapHem() }
        fly(24)
        runOnIdle { stage.stay = 2 }
        fly(6)
        assertTrue(stage.state.moving)
        assertEquals(first + 1, stage.prints.size)
        still(stage)
        assertEquals(first + 1, stage.prints.size)
    }

    @Test
    fun nothingOfTheFormIsClipped() {
        val sizes =
            listOf(
                Triple(360, 690, LayoutDirection.Ltr),
                Triple(411, 811, LayoutDirection.Rtl),
                Triple(640, 270, LayoutDirection.Ltr),
            )
        for ((width, height, direction) in sizes) {
            for (fontScale in listOf(1f, 2f)) {
                runComposeUiTest {
                    sheet(width, height, fontScale, direction)
                    act(Closed)
                    for (control in Controls) {
                        val at = onNodeWithContentDescription(control).getUnclippedBoundsInRoot()
                        val where = "$control at $width by $height, $fontScale, $direction: $at"
                        assertTrue(at.left.value >= 0f && at.right.value <= width, where)
                        assertTrue(at.top.value >= 0f && at.bottom.value <= height, where)
                    }
                }
            }
        }
    }

    @Test
    fun neitherAPickNorAThrowComposesThePageAgain() = runComposeUiTest {
        val stage = sheet()
        val pages = stage.pages

        touch(onHem(stage))
        still(stage)
        act(Stays[0])
        still(stage)
        act(Close)
        still(stage)

        assertEquals(0, stage.stay)
        assertEquals(pages, stage.pages)
    }

    @Test
    fun theMeterCountsAllTheWorkOfTheFramesOfAThrow() {
        val meter = ThrowMeter()
        meter.add(50.milliseconds)
        assertEquals(null, meter.take())

        meter.begin()
        meter.add(2.milliseconds)
        meter.add(4.milliseconds)
        meter.begin()
        meter.add(1.milliseconds)
        meter.end()
        meter.add(50.milliseconds)
        meter.begin()
        meter.add(9.milliseconds)

        assertEquals("throw 2 frames, cloth 3.5 ms mean, 6.0 ms worst", meter.take())
        assertEquals(null, meter.take())
    }

    @Test
    fun atRestNoFramesAreAskedFor() = runComposeUiTest {
        val stage = sheet()
        touch(onHem(stage))
        still(stage)
        val at = mainClock.currentTime
        val frame = stage.state.frame

        waitForIdle()

        assertEquals(at, mainClock.currentTime)
        assertEquals(frame, stage.state.frame)
        assertFalse(stage.state.awake)
    }

    @Test
    fun withLessMotionItOpensAtOnceAndFollowsAFingerFlat() = runComposeUiTest {
        val stage = sheet(reducedMotion = true)

        touch(onHem(stage))
        waitForIdle()
        assertEquals(stage.state.place.open, stage.state.hemY)
        assertFalse(stage.state.moving)

        onNodeWithTag("stage").performTouchInput {
            down(onHemAt(stage))
            moveBy(Offset(0f, 100f))
        }
        waitForIdle()
        assertFalse(stage.state.moving)
        assertTrue(stage.state.hemY > stage.state.place.open + 80f)
    }

    private fun onHemAt(stage: Stage) = Offset(stage.width / 2f, stage.state.hemSeen + 30f)

    @Test
    fun leavingTheAppLaysTheSheetDown() = runComposeUiTest {
        val stage = sheet()
        mainClock.autoAdvance = false
        touch(onHem(stage))
        fly(10)

        runOnIdle { stage.owner.lifecycle.currentState = Lifecycle.State.STARTED }
        fly(2)

        assertEquals(SheetEnd.Open, stage.state.end)
        assertFalse(stage.state.moving)
    }
}
