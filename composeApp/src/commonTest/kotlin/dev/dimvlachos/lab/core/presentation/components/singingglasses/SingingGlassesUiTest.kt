package dev.dimvlachos.lab.core.presentation.components.singingglasses

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SingingGlassesUiTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private val kept = KeptGlasses()

    private fun ComposeUiTest.glasses(
        width: Dp = 390.dp,
        height: Dp = 720.dp,
        fontScale: Float = 1f,
    ): GlassesState {
        val state = GlassesState(::songEnvelopes)
        // The song plays from the start, so the frame loop never lets the clock come to rest.
        mainClock.autoAdvance = false
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                LabTheme(darkTheme = false) {
                    SingingGlasses(
                        state,
                        Modifier.size(width, height).testTag("stage"),
                        kept,
                        reducedMotion = false,
                    )
                }
            }
        }
        // The strings are read on the side.
        waitUntil {
            mainClock.advanceTimeByFrame()
            onAllNodes(hasContentDescription("60 hertz") and hasStateDescription("plus 4 decibels"))
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        return state
    }

    private fun ComposeUiTest.band(name: String) = onNodeWithContentDescription(name)

    private fun ComposeUiTest.assertSaid(words: String) {
        mainClock.advanceTimeBy(100)
        onNodeWithTag("announcement").assert(hasText(words))
    }

    @Test
    fun eachGlassReadsItsBandAndLevel() = runComposeUiTest {
        glasses()
        band("230 hertz").assert(hasStateDescription("plus 3 decibels"))
        band("910 hertz").assert(hasStateDescription("minus 1 decibel"))
        band("3.6 kilohertz").assert(hasStateDescription("minus 4 decibels"))
        band("14 kilohertz").assert(hasStateDescription("minus 2 decibels"))
    }

    @Test
    fun settingAGlassChangesItsBandAndSaysSo() = runComposeUiTest {
        glasses()
        band("60 hertz").performSemanticsAction(SemanticsActions.SetProgress) { it(7f) }
        mainClock.advanceTimeByFrame()
        band("60 hertz").assert(hasStateDescription("plus 7 decibels"))
        assertSaid("60 hertz, plus 7 decibels")
    }

    @Test
    fun theArrowKeysMoveAGlassByADecibel() = runComposeUiTest {
        glasses()
        band("60 hertz").requestFocus()
        mainClock.advanceTimeByFrame()
        band("60 hertz").performKeyInput { pressKey(Key.DirectionUp) }
        mainClock.advanceTimeByFrame()
        band("60 hertz").assert(hasStateDescription("plus 5 decibels"))
        assertSaid("60 hertz, plus 5 decibels")
        band("60 hertz").performKeyInput {
            pressKey(Key.DirectionDown)
            pressKey(Key.DirectionDown)
        }
        mainClock.advanceTimeByFrame()
        band("60 hertz").assert(hasStateDescription("plus 3 decibels"))
    }

    @Test
    fun enterRingsAGlass() = runComposeUiTest {
        val state = glasses()
        band("910 hertz").requestFocus()
        mainClock.advanceTimeByFrame()
        assertTrue(state.glasses[2].sing == 0f)
        band("910 hertz").performKeyInput { pressKey(Key.Enter) }
        mainClock.advanceTimeBy(200)
        assertTrue(state.glasses[2].sing > 0f, "sing ${state.glasses[2].sing}")
    }

    @Test
    fun customWaitsForAGlassToBeChanged() = runComposeUiTest {
        glasses()
        onNodeWithText("Warm").assertIsSelected()
        onNodeWithText("Custom").assertIsNotEnabled()
    }

    @Test
    fun theWaterLineSplitsTheFullGlassFromTheEmptyOne() = runComposeUiTest {
        val state = glasses()
        waitUntil {
            mainClock.advanceTimeByFrame()
            kept.art != null
        }
        runOnIdle { state.togglePlay() }
        val layout = state.layout!!
        // Beside the etched marks and clear of the water's surface.
        val x = (layout.centre(0) + layout.radius * .45f).roundToInt()
        val line = (layout.rimY + layout.levelY(4f)).roundToInt()

        fun colours(db: Float): Pair<Color, Color> {
            runOnIdle { state.setBand(0, db) }
            mainClock.advanceTimeBy(8_000)
            val map = onNodeWithTag("stage").captureToImage().toPixelMap()
            return map[x, line - 14] to map[x, line + 14]
        }

        val (emptyAbove, emptyBelow) = colours(-12f)
        val (fullAbove, fullBelow) = colours(12f)
        val (above, below) = colours(4f)
        assertTrue(!near(emptyBelow, fullBelow), "water shows: $emptyBelow $fullBelow")
        assertTrue(!near(emptyAbove, fullAbove), "water shows: $emptyAbove $fullAbove")
        assertTrue(near(above, emptyAbove), "above the line: $above, empty $emptyAbove")
        assertTrue(near(below, fullBelow), "below the line: $below, full $fullBelow")
    }

    @Test
    fun aThumbRestingOnTheTableLeavesTheGlassesToAnotherFinger() = runComposeUiTest {
        val state = glasses()
        val layout = state.layout!!
        fun water(band: Int) = Offset(layout.centre(band), layout.rimY + layout.bowlHeight * .6f)
        onNodeWithTag("stage").performTouchInput {
            down(0, Offset(20f, layout.footY + 30f))
            down(1, water(0))
        }
        runOnIdle { assertTrue(state.glasses[0].held) }
        onNodeWithTag("stage").performTouchInput {
            up(1)
            down(2, water(3))
        }
        runOnIdle {
            assertFalse(state.glasses[0].held)
            assertTrue(state.glasses[3].held)
        }
        onNodeWithTag("stage").performTouchInput {
            up(2)
            up(0)
        }
        runOnIdle { assertFalse(state.glasses[3].held) }
    }

    @Test
    fun aPresetPickedUnderAFingerLeavesTheGlassesToTheNextOne() = runComposeUiTest {
        val state = glasses()
        val layout = state.layout!!
        fun water(band: Int) = Offset(layout.centre(band), layout.rimY + layout.bowlHeight * .6f)
        onNodeWithTag("stage").performTouchInput { down(0, water(0)) }
        runOnIdle { state.choose(GlassPreset.Flat) }
        onNodeWithTag("stage").performTouchInput { down(1, water(3)) }
        runOnIdle { assertTrue(state.glasses[3].held) }
        onNodeWithTag("stage").performTouchInput {
            up(1)
            moveTo(0, water(0) - Offset(0f, 20f))
        }
        runOnIdle { assertTrue(state.glasses.none { it.held }) }
        onNodeWithTag("stage").performTouchInput { up(0) }
    }

    @Test
    fun reopenedInTheOtherThemeTheStageWaitsForItsOwnArt() = runComposeUiTest {
        var dark by mutableStateOf(true)
        var open by mutableStateOf(true)
        mainClock.autoAdvance = false
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                LabTheme(darkTheme = dark) {
                    if (open) {
                        SingingGlasses(
                            remember { GlassesState(::songEnvelopes) },
                            Modifier.size(390.dp, 720.dp),
                            kept,
                            reducedMotion = false,
                        )
                    }
                }
            }
        }
        fun waitForArt(ofDark: Boolean) =
            waitUntil(timeoutMillis = 5_000) {
                mainClock.advanceTimeByFrame()
                kept.art?.colors?.dark == ofDark
            }
        waitForArt(ofDark = true)
        runOnIdle { open = false }
        mainClock.advanceTimeByFrame()
        runOnIdle {
            dark = false
            open = true
        }
        mainClock.advanceTimeByFrame()
        runOnIdle { assertNotEquals(true, kept.art?.colors?.dark) }
        waitForArt(ofDark = false)
        // A change while open keeps the old art until the new is ready.
        runOnIdle { dark = true }
        mainClock.advanceTimeByFrame()
        runOnIdle { assertNotNull(kept.art) }
    }

    @Test
    fun onAWideStageTheBackGestureIsKeptOffOnlyFromTheGlasses() = runComposeUiTest {
        val state = glasses(800.dp, 270.dp)
        val layout = state.layout!!
        val edge = layout.centre(0) - layout.radius
        onNodeWithTag("rims")
            .assertLeftPositionInRootIsEqualTo(edge.dp)
            .assertWidthIsEqualTo((800 - edge).dp)
        // The bowl is short here, and a tap still has to reach the +12 mark.
        val foot = onNodeWithTag("rims").getUnclippedBoundsInRoot().bottom
        assertTrue(foot <= (layout.rimY + layout.levelY(12f)).dp, "the strip ends at $foot")
    }

    @Test
    fun largeTextShrinksThePresetsToTheirSlots() = runComposeUiTest {
        glasses(fontScale = 2f)
        val cut =
            listOf("Flat", "Warm", "Vocal", "Bass", "Custom").filter { name ->
                val laid = mutableListOf<TextLayoutResult>()
                onNodeWithText(name, useUnmergedTree = true).performSemanticsAction(
                    SemanticsActions.GetTextLayoutResult,
                ) {
                    it(laid)
                }
                laid.single().getLineEnd(0, visibleEnd = true) < name.length
            }
        assertEquals(emptyList(), cut)
    }

    private fun ComposeUiTest.laidOut(words: String): TextLayoutResult {
        val laid = mutableListOf<TextLayoutResult>()
        onNodeWithText(words, useUnmergedTree = true).performSemanticsAction(
            SemanticsActions.GetTextLayoutResult,
        ) {
            it(laid)
        }
        return laid.single()
    }

    private fun ComposeUiTest.bounds(words: String) =
        onNodeWithText(words, useUnmergedTree = true).getUnclippedBoundsInRoot()

    @Test
    fun largeTextKeepsTheHeaderAndTheSongCardInTheirSlots() = runComposeUiTest {
        glasses(360.dp, 640.dp, fontScale = 2f)
        for (words in listOf("Equalizer", "Kitchen speaker", "Slow River", "Nora Vance")) {
            val laid = laidOut(words)
            assertEquals(1, laid.lineCount, words)
            assertEquals(words.length, laid.getLineEnd(0, visibleEnd = true), "$words is cut")
            assertTrue(laid.getLineRight(0) <= laid.size.width + 1, "$words runs out")
        }
        assertTrue(bounds("Equalizer").right <= bounds("Kitchen speaker").left)
        val button = onNodeWithContentDescription("Pause").getUnclippedBoundsInRoot()
        assertTrue(bounds("Slow River").right <= button.left)
        assertTrue(bounds("Nora Vance").right <= button.left)
        // Neither line of the card may rise past what is over it: its top, and the song's baseline.
        val song = laidOut("Slow River").firstBaseline
        assertTrue(song <= 25f, "the song rises $song")
        val artist = laidOut("Nora Vance").firstBaseline
        assertTrue(artist <= 16f, "the artist rises $artist")
    }

    @Test
    fun ordinaryTextKeepsTheHeaderAndTheSongCardAtTheirSizes() = runComposeUiTest {
        glasses(360.dp, 640.dp)
        val sizes =
            listOf("Equalizer", "Kitchen speaker", "Slow River", "Nora Vance").map {
                laidOut(it).layoutInput.style.fontSize
            }
        assertEquals(listOf(19.sp, 12.5.sp, 15.sp, 12.5.sp), sizes)
    }

    private fun ComposeUiTest.labels(fontScale: Float, slot: Float): GlassesLabels {
        var made: GlassesLabels? = null
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                val measurer = rememberTextMeasurer()
                made = remember {
                    GlassesLabels(
                        measurer,
                        listOf("60", "230", "910", "3.6k", "14k"),
                        slot,
                        density = 1f,
                    )
                }
            }
        }
        waitForIdle()
        return made!!
    }

    @Test
    fun largeTextStillFitsUnderItsGlass() = runComposeUiTest {
        val labels = labels(fontScale = 2f, slot = 40f)
        for (text in labels.levels + labels.bands) {
            assertTrue(text.size.width <= 40, "${text.layoutInput.text} is ${text.size.width} wide")
        }
        // A band's name may not rise past the baseline of the dB label over it.
        for (name in labels.bands) {
            assertTrue(name.firstBaseline <= 16f, "rises ${name.firstBaseline}")
        }
    }

    @Test
    fun ordinaryTextKeepsItsSizeUnderTheNarrowestGlasses() = runComposeUiTest {
        val labels = labels(fontScale = 1f, slot = 53f)
        assertEquals(15.sp, labels.level(12).layoutInput.style.fontSize)
        assertEquals(11.5.sp, labels.bands[3].layoutInput.style.fontSize)
    }

    @Test
    fun aLabelNeverReadsPastTheRange() = runComposeUiTest {
        val labels = labels(fontScale = 1f, slot = 53f)
        assertEquals("+12", labels.level(13).layoutInput.text.text)
        assertEquals("\u221212", labels.level(-13).layoutInput.text.text)
        assertEquals(25, labels.levels.size)
    }

    private fun near(a: Color, b: Color) =
        abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue) < .06f
}
