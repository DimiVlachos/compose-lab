package dev.dimvlachos.lab.core.presentation.components.peppersghost

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.SlowUiTest
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.PeppersGhostColors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private val Words =
    PeppersGhostText(
        brand = "Tansy & Rook",
        name = "Juniper armchair",
        price = "$1,180",
        made = "Cotton velvet, walnut legs",
        keepLifting = "Keep lifting to bring up the light",
        dragChair = "Drag the chair to place it",
        about = "A deep channeled back that wraps around you.",
        velvetGroup = "Velvet color",
        velvets = listOf("Moss", "Rust", "Midnight", "Oat"),
        velvetPicked = listOf("Moss velvet", "Rust velvet", "Midnight velvet", "Oat velvet"),
        add = "Add to cart",
        inCart = "In your cart",
        inCartMore = { "In your cart ($it)" },
        added = "Added to cart",
        save = "Save",
        inYourRoom = "In your room",
        see = "See it in your room",
        putBack = "Put the chair back in the photo",
        turnUp = "Turn up the light",
        turnDown = "Turn down the light",
        chair = "Armchair in your room",
        moveBack = "Move back",
        moveForward = "Move forward",
        moveLeft = "Move left",
        moveRight = "Move right",
        saidGhost = "The chair stands in your room",
        saidLit = "The chair is in your room",
        saidBack = "Back to the product photo",
        saidPlaced = "Chair placed",
        saidPlacedBack = "Chair placed at the back of the room",
        saidPlacedClose = "Chair placed up close",
    )

private const val Width = 427
// Under the test window's 768, so the stage's corner is the root's.
private const val Height = 740

@OptIn(ExperimentalTestApi::class)
class PeppersGhostUiTest {
    private val state = PeppersGhostState()
    private val pictures = GhostPictures()

    private fun ComposeUiTest.show(
        width: Int = Width,
        height: Int = Height,
        fontScale: Float = 1f,
        shaders: Boolean = false,
    ) {
        registerComposeGraphics()
        mainClock.autoAdvance = false
        setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f, fontScale),
                LocalPixelShaders provides shaders,
            ) {
                Box(Modifier.requiredSize(width.dp, height.dp).testTag("stage")) {
                    PeppersGhostProduct(
                        state = state,
                        pictures = pictures,
                        text = Words,
                        colors = PeppersGhostColors.Light,
                        reducedMotion = false,
                    )
                }
            }
        }
        waitUntil(timeoutMillis = 60_000) {
            mainClock.advanceTimeByFrame()
            state.pictured && pictures.ready(shaders)
        }
    }

    private fun ComposeUiTest.settle() {
        mainClock.advanceTimeByFrame()
        waitUntil(timeoutMillis = 60_000) {
            mainClock.advanceTimeByFrame()
            state.idle
        }
        mainClock.advanceTimeByFrame()
    }

    private fun ComposeUiTest.pill() =
        onNode(
            SemanticsMatcher("the pill") {
                val names = it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
                Words.see in names || Words.putBack in names
            },
        )

    private fun ComposeUiTest.chair() = onNodeWithContentDescription(Words.chair)

    private fun ComposeUiTest.said(): String =
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
            .fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription]
            .single()

    private fun ComposeUiTest.act(label: String, chair: Boolean = false) {
        val node = if (chair) chair() else pill()
        val action =
            node.fetchSemanticsNode().config[SemanticsActions.CustomActions].single {
                it.label == label
            }
        runOnIdle { action.action() }
        settle()
    }

    private fun ComposeUiTest.drag(from: Offset, to: Offset) {
        val stage = onNodeWithTag("stage")
        stage.performTouchInput { down(from) }
        repeat(8) { i ->
            stage.performTouchInput {
                moveTo(from + (to - from) * ((i + 1) / 8f), delayMillis = 120)
            }
            mainClock.advanceTimeBy(120)
        }
        stage.performTouchInput {
            advanceEventTime(200)
            up()
        }
        settle()
    }

    private fun heroLayout(width: Int = Width, height: Int = Height): GhostLayout =
        tallGhostLayout(width.toFloat(), height.toFloat())

    @Test
    fun thePillLiftsAndLowers() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            show()
            pill().assertHasClickAction()
            pill().performClick()
            settle()
            assertEquals(GhostStage.Lit, state.stage)
            pill()
                .assert(
                    SemanticsMatcher.expectValue(
                        SemanticsProperties.ContentDescription,
                        listOf(Words.putBack),
                    ),
                )
            pill().performSemanticsAction(SemanticsActions.OnClick)
            settle()
            assertEquals(GhostStage.Photo, state.stage)
        }

    @Test
    fun draggingThePhotoLiftsItAndTheChairMovesOnceLit() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            show()
            drag(Offset(200f, 420f), Offset(200f, 60f))
            assertEquals(GhostStage.Lit, state.stage)
            val hero = heroLayout()
            val box = chair().fetchSemanticsNode().boundsInRoot
            assertTrue(box.width > 48 && box.height > 48, "$box $hero")
            drag(box.center, box.center + Offset(60f, -40f))
            assertTrue(state.place.x > 0f && state.place.z > HomeZ, "${state.place}")
            assertEquals(1f, state.p, "moving the chair leaves the lamp")
        }

    @Test
    fun everyActionOfTheLampAndTheChair() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            show()
            act(Words.turnUp)
            assertEquals(.532f, state.p, .001f)
            act(Words.turnUp)
            assertEquals(.72f, state.p, .001f)
            act(Words.turnDown)
            assertEquals(.532f, state.p, .001f)
            pill().requestFocus()
            pill().performKeyInput { pressKey(Key.DirectionUp) }
            settle()
            assertEquals(.72f, state.p, .001f)
            pill().performKeyInput { pressKey(Key.DirectionDown) }
            settle()
            assertEquals(.532f, state.p, .001f)
            repeat(3) { act(Words.turnUp) }
            assertEquals(1f, state.p, .001f)

            act(Words.moveBack, chair = true)
            assertTrue(state.place.z > HomeZ, "${state.place}")
            act(Words.moveForward, chair = true)
            assertEquals(HomeZ, state.place.z, .001f)
            act(Words.moveLeft, chair = true)
            assertTrue(state.place.x < 0f, "${state.place}")
            act(Words.moveRight, chair = true)
            assertEquals(0f, state.place.x, .001f)
            chair().requestFocus()
            chair().performKeyInput { pressKey(Key.DirectionRight) }
            settle()
            assertTrue(state.place.x > 0f, "${state.place}")
        }

    @Test
    fun eachChangeIsReadOutOnce() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            show()
            val heard = mutableListOf<String>()
            fun listen() {
                val now = said()
                if (now.isNotEmpty() && heard.lastOrNull() != now) heard += now
            }
            fun until(block: () -> Unit) {
                block()
                repeat(600) {
                    mainClock.advanceTimeByFrame()
                    listen()
                }
            }
            until { pill().performClick() }
            until { pill().performClick() }
            until { onNodeWithContentDescription("Rust").performClick() }
            until { onNodeWithContentDescription("Rust").performClick() }
            until { onNodeWithText(Words.add).performClick() }
            until { onNodeWithText(Words.inCart).performClick() }
            assertEquals(
                listOf(
                    Words.saidGhost,
                    Words.saidLit,
                    Words.saidBack,
                    "Rust velvet",
                    Words.added,
                    Words.added + "\u00A0",
                ),
                heard,
            )
            onNodeWithText("In your cart (2)").assertIsDisplayed()
        }

    @Test
    fun theSwatchesAreOneChoice() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            show()
            val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
            for (name in Words.velvets) onNodeWithContentDescription(name).assert(radio)
            onNodeWithContentDescription(Words.velvetGroup)
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))
            onNodeWithContentDescription("Moss").assertIsSelected()
            onNodeWithContentDescription("Midnight").performClick()
            mainClock.advanceTimeByFrame()
            onNodeWithContentDescription("Midnight").assertIsSelected()
            onNodeWithContentDescription("Moss").assertIsNotSelected()
            assertEquals(Velvet.Midnight, state.velvet)
        }

    @Test
    fun aDragThatStartsOnTheSheetDoesNotLift() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            show()
            val title = onNodeWithText(Words.name).fetchSemanticsNode().boundsInRoot
            drag(title.center, title.center - Offset(0f, 300f))
            assertEquals(0f, state.p)
            drag(Offset(200f, title.top - 12), Offset(200f, 100f))
            assertEquals(0f, state.p, "the sheet's edge")
            drag(Offset(100f, 20f), Offset(100f, 400f))
            assertEquals(0f, state.p, "the header")
        }

    private fun ComposeUiTest.everythingIsReachable() {
        pill().assertIsDisplayed()
        // Scrolling runs on frames.
        mainClock.autoAdvance = true
        for (name in Words.velvets) {
            onNodeWithContentDescription(name).performScrollTo().assertIsDisplayed()
        }
        onNodeWithText(Words.add).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aShortStageKeepsTheControlsReachable() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            show(width = 500, height = 270)
            everythingIsReachable()
        }

    @Test
    fun theNarrowestWideStageKeepsTheControlsReachable() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            show(width = 480, height = 270)
            everythingIsReachable()
        }

    @Test
    fun aVeryShortTallStageKeepsTheControlsReachable() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            show(width = 260, height = 270)
            everythingIsReachable()
        }

    @Test
    fun doubleSizedTextKeepsTheControlsReachable() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            show(height = 640, fontScale = 2f)
            everythingIsReachable()
        }

    @Test
    fun thePillThatRestsAsACircleKeepsItsName() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            show(width = 500, height = 270)
            val node = pill().fetchSemanticsNode()
            assertEquals(listOf(Words.see), node.config[SemanticsProperties.ContentDescription])
            assertEquals(PillRest, node.size.width.toFloat())
            assertTrue(node.size.height >= 48, "${node.size}")
        }

    @Test
    fun aStillFrameIsDrawnByTheShader() =
        runComposeUiTest(testTimeout = SlowUiTest) {
            show(width = 107, height = 150, shaders = true)
            assertTrue(pictures.shaderArt() != null)
            mainClock.advanceTimeBy(400)
            onNodeWithTag("stage").assertIsDisplayed()
        }

    private fun contrast(a: Color, b: Color): Float {
        fun luminance(c: Color): Float {
            fun channel(v: Float) =
                if (v <= .04045f) v / 12.92f else ((v + .055f) / 1.055f).pow(2.4f)
            return .2126f * channel(c.red) + .7152f * channel(c.green) + .0722f * channel(c.blue)
        }
        val x = luminance(a)
        val y = luminance(b)
        return (max(x, y) + .05f) / (min(x, y) + .05f)
    }

    // The ink of the brand and the heart, against what the hero draws behind each. Composited, no
    // fade from dark ink to none could hold the ratio half way.
    @Test
    fun theHeaderReadsWheneverItIsMoreThanHalfThere() = runTest {
        registerComposeGraphics()
        val reference = GhostReference(loadGhostArt())
        val layout = heroLayout(Width, 601)
        val places =
            (-50..50 step 25).map { Width / 2 + it to 24 } +
                listOf(Width - 40 to 24, Width - 32 to 24, Width - 24 to 24)
        for (colors in listOf(PeppersGhostColors.Light, PeppersGhostColors.Dark)) {
            for (step in 0..100) {
                val p = step / 100f
                val ink = headerInk(p, colors)
                // At 41 and 42 the falling photo's pale top edge sweeps through the header.
                if (ink.alpha <= .5f || step == 41 || step == 42) continue
                val scene = ghostScene(p, phiOf(p) / 2, ChairPlace.Home, Velvet.Oat, Velvet.Oat, 1f)
                for ((x, y) in places) {
                    // The middle of the text's height, so a glass edge sweeping past isn't taken
                    // for what is behind.
                    val column =
                        (y - 8..y + 8 step 2).map {
                            reference.colour(layout, scene, colors.dark, x, it, 1f)
                        }
                    val under = column.sortedBy { it.sum() }[column.size / 2]
                    val back = Color(under[0], under[1], under[2])
                    val ratio = contrast(ink.copy(alpha = 1f), back)
                    assertTrue(ratio >= 4.5f, "dark ${colors.dark} p $p at $x, $y: $ratio")
                }
            }
        }
    }
}
