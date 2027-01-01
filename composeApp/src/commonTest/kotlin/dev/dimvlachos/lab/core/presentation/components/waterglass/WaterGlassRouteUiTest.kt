package dev.dimvlachos.lab.core.presentation.components.waterglass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.math.abs
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val ToDenver = "Swap direction. Now Boston to Denver"
private const val ToBoston = "Swap direction. Now Denver to Boston"
private val Boston = Place("Boston", "BOS Logan")
private val Denver = Place("Denver", "DEN Intl")

@OptIn(ExperimentalTestApi::class)
class WaterGlassRouteUiTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private class Owner : LifecycleOwner {
        override val lifecycle =
            LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    }

    private class Stage(val plan: GlassPlan) {
        val state = WaterGlassState()
        val owner = Owner()
        val swaps = mutableListOf<Int>()
        val sounds = mutableListOf<WaterGlassSound>()
        var pieces = emptyList<RowPiece>()
        var touches = 0

        val middle: Float
            get() = plan.foot - plan.height / 2

        fun glass(q: Float = state.q) = Offset(plan.glassAt(q), middle)
    }

    private fun ComposeUiTest.route(
        width: Int = 360,
        height: Int = 600,
        fontScale: Float = 1f,
    ): Stage {
        val wide = width > height
        // A wide stage gives the route its left pane.
        val pane = if (wide) width * 55 / 100 else width
        val stage =
            Stage(
                if (wide) wideGlassPlan(pane.toFloat(), height.toFloat(), 52f)
                else glassPlan(pane.toFloat(), height.toFloat()),
            )
        setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f, fontScale),
                LocalLifecycleOwner provides stage.owner,
            ) {
                val measurer = rememberTextMeasurer()
                val density = LocalDensity.current
                remember {
                    stage.pieces =
                        layoutRow(
                            stage.plan,
                            Boston,
                            Denver,
                            measurer,
                            density,
                            TextStyle(),
                            TextStyle(),
                        )
                }
                LabTheme(darkTheme = false) {
                    Box(Modifier.size(pane.dp, height.dp)) {
                        WaterGlassRoute(
                            stage.state,
                            Boston,
                            Denver,
                            stage.plan,
                            wide,
                            onSound = { stage.sounds += it },
                            onSwap = { stage.swaps += it },
                            onTouch = { stage.touches++ },
                        )
                    }
                }
            }
        }
        waitForIdle()
        return stage
    }

    // The strip stands at the root's corner, and has no node of its own to cover others with.
    private fun ComposeUiTest.strip() = onRoot()

    @Test
    fun aClickSwapsAndTheNameAndTheAnnouncementFollow() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = route()
            onNodeWithText("Denver to Boston.").assertDoesNotExist()

            onNodeWithContentDescription(ToDenver).performSemanticsAction(SemanticsActions.OnClick)
            waitForIdle()

            onNodeWithContentDescription(ToBoston).assertExists()
            onNodeWithText("Denver to Boston.").assertExists()
            assertEquals(listOf(1), stage.swaps)
            assertEquals(1f, stage.state.q)
            assertEquals(listOf(WaterGlassSound.Set), stage.sounds)
        }

    @Test
    fun theAnnouncementStandsBelowTheGlassInReadingOrder() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            route()
            onNodeWithContentDescription(ToDenver).performSemanticsAction(SemanticsActions.OnClick)
            waitForIdle()

            val glass = onNodeWithContentDescription(ToBoston).getBoundsInRoot()
            val said = onNodeWithText("Denver to Boston.").getBoundsInRoot()
            assertTrue(said.top > glass.bottom, "${said.top} is not below ${glass.bottom}")
        }

    @Test
    fun theArrowKeysSendTheGlassAndEnterAndSpaceSwap() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = route()
            onNodeWithContentDescription(ToDenver).requestFocus()
            fun press(key: Key) {
                val now = if (stage.state.side == 0) ToDenver else ToBoston
                onNodeWithContentDescription(now).performKeyInput { pressKey(key) }
                waitForIdle()
            }

            press(Key.DirectionLeft)
            assertEquals(0, stage.state.side)
            press(Key.DirectionRight)
            assertEquals(1, stage.state.side)
            press(Key.DirectionRight)
            assertEquals(1, stage.state.side)
            press(Key.DirectionLeft)
            assertEquals(0, stage.state.side)
            press(Key.Enter)
            assertEquals(1, stage.state.side)
            press(Key.Spacebar)
            assertEquals(0, stage.state.side)
        }

    @Test
    fun aDragCarriesTheGlassAndTheNameChangesAtTheRelease() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = route()
            val start = stage.glass()
            mainClock.autoAdvance = false

            strip().performTouchInput { down(start) }
            repeat(20) {
                strip().performTouchInput { moveBy(Offset(stage.plan.travel * .04f, 0f)) }
                mainClock.advanceTimeByFrame()
            }
            mainClock.advanceTimeBy(300)
            assertTrue(stage.state.q > .6f, "${stage.state.q}")
            onNodeWithContentDescription(ToDenver).assertExists()
            assertEquals(emptyList(), stage.swaps)
            strip().performTouchInput { up() }
            mainClock.autoAdvance = true
            waitForIdle()

            onNodeWithContentDescription(ToBoston).assertExists()
            assertEquals(1f, stage.state.q)
            assertEquals(1, stage.touches)
        }

    @Test
    fun aTouchCatchesTheGlassWhereItIsDrawnAndNotWhereItWas() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = route()
            mainClock.autoAdvance = false
            onNodeWithContentDescription(ToDenver).performSemanticsAction(SemanticsActions.OnClick)
            mainClock.advanceTimeBy(500)
            assertTrue(stage.state.q > .4f, "${stage.state.q}")

            val left = stage.glass(0f) - Offset(stage.plan.radius, 0f)
            strip().performTouchInput { down(left) }
            assertFalse(stage.state.held)
            strip().performTouchInput { up() }

            val now = stage.glass()
            strip().performTouchInput { down(now) }
            assertTrue(stage.state.held)
            strip().performTouchInput { up() }
        }

    @Test
    fun aSecondFingerIsIgnored() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = route()
            val start = stage.glass()
            mainClock.autoAdvance = false
            strip().performTouchInput { down(0, start) }
            strip().performTouchInput { moveBy(0, Offset(stage.plan.travel * .3f, 0f)) }
            mainClock.advanceTimeBy(300)
            val held = stage.state.q

            strip().performTouchInput { down(1, start + Offset(10f, 0f)) }
            strip().performTouchInput { moveBy(1, Offset(stage.plan.travel, 0f)) }
            mainClock.advanceTimeBy(100)
            strip().performTouchInput { up(1) }

            assertTrue(stage.state.held)
            assertTrue(abs(stage.state.q - held) < .01f, "${stage.state.q} from $held")
            strip().performTouchInput { up(0) }
            assertFalse(stage.state.held)
        }

    @Test
    fun aPauseStandsTheGlassWhereItWasGoing() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = route()
            mainClock.autoAdvance = false
            onNodeWithContentDescription(ToDenver).performSemanticsAction(SemanticsActions.OnClick)
            mainClock.advanceTimeBy(300)

            runOnIdle { stage.owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE) }
            mainClock.advanceTimeByFrame()

            assertEquals(1f, stage.state.q)
            assertFalse(stage.state.moving)
        }

    @Test
    fun theBoxThatKeepsTheBackSwipeOffIsOnTheGlasssSide() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            val stage = route()
            val before = onNodeWithTag("waterGlassEdge").getBoundsInRoot()
            assertEquals(0.dp, before.left)
            assertTrue(before.right < 180.dp)

            onNodeWithContentDescription(ToDenver).performSemanticsAction(SemanticsActions.OnClick)
            waitForIdle()

            val after = onNodeWithTag("waterGlassEdge").getBoundsInRoot()
            assertEquals(360.dp, after.right)
            assertTrue(after.left > 180.dp)
            assertTrue(after.bottom - after.top <= 194.dp)
        }

    @Test
    fun theRowAndTheGlassFitSmallWideAndLargeFontStages() {
        for ((width, height, fontScale) in
            listOf(
                Triple(360, 600, 2f),
                Triple(320, 568, 1f),
                Triple(320, 568, 2f),
                Triple(640, 270, 1f),
                Triple(640, 270, 2f),
            )) {
            runComposeUiTest(testTimeout = SlowUiTest) {
                val stage = route(width, height, fontScale)
                val plan = stage.plan
                val where = "$width x $height at $fontScale"

                val glass = onNodeWithContentDescription(ToDenver).getBoundsInRoot()
                assertTrue(glass.left >= 0.dp && glass.right <= plan.width.dp, where)
                assertTrue(glass.bottom <= height.dp && glass.bottom <= plan.cardTop.dp, where)
                assertTrue(stage.pieces.isNotEmpty(), where)
                for (piece in stage.pieces) {
                    assertTrue(plan.rowTo + piece.x >= 0, where)
                    assertTrue(plan.rowFrom + piece.x + piece.width <= plan.width + .5f, where)
                    assertTrue(piece.top >= 0, "$where: a letter from ${piece.top}")
                    assertTrue(piece.top + piece.height <= plan.cardTop, where)
                }
            }
        }
    }
}
