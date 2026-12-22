package dev.dimvlachos.lab.singingglassesdemo.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.demo.DemoState
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.components.singingglasses.GlassPreset
import dev.dimvlachos.lab.core.presentation.components.singingglasses.GlassesState
import dev.dimvlachos.lab.core.presentation.components.singingglasses.songEnvelopes
import dev.dimvlachos.lab.core.presentation.ui.LabTheme
import dev.dimvlachos.lab.singingglassesdemo.SingingGlassesDemos
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@OptIn(ExperimentalTestApi::class)
class SingingGlassesDemoUiTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private fun ComposeUiTest.stage(content: @Composable () -> Unit): () -> CoroutineScope {
        lateinit var scope: CoroutineScope
        // The song plays from the start, so the frame loop never lets the clock come to rest.
        mainClock.autoAdvance = false
        setContent {
            scope = rememberCoroutineScope()
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                LabTheme(darkTheme = false) {
                    Box(Modifier.size(390.dp, 720.dp).testTag("stage")) { content() }
                }
            }
        }
        return { scope }
    }

    private fun ComposeUiTest.awaitArt(glasses: GlassesState) {
        waitUntil {
            mainClock.advanceTimeByFrame()
            val art = KeptAcrossRuns.art
            val layout = glasses.layout
            art != null &&
                layout != null &&
                art.layout.width == layout.width &&
                art.layout.height == layout.height
        }
    }

    @Test
    fun theTourEndsOnWarmWithTheLiftKeptAsCustom() = runComposeUiTest {
        val state = DemoState(replay = true)
        val glasses = GlassesState(::songEnvelopes)
        val scope = stage { SingingGlassesDemo(state, glasses, reducedMotion = false) }
        awaitArt(glasses)
        scope().launch { SingingGlassesDemos.all.single().script.play(state) }
        mainClock.advanceTimeBy(30_000)
        assertEquals(GlassPreset.Warm, glasses.preset)
        assertTrue(glasses.still)
        assertEquals(GlassPreset.Warm.db, glasses.glasses.map { it.level.roundToInt() })
        assertEquals(listOf(4, 3, -1, 7, -2), glasses.custom)
        assertTrue(glasses.glasses.none { it.held })
    }

    @Test
    fun aTouchEndsTheReplayWithNoGlassHeld() = runComposeUiTest {
        val state = DemoState(replay = true)
        val glasses = GlassesState(::songEnvelopes)
        val scope = stage { SingingGlassesDemo(state, glasses, reducedMotion = false) }
        awaitArt(glasses)
        scope().launch { state.tapControl(SingingGlassesDemos.Lift) }
        mainClock.advanceTimeUntil(5_000) { glasses.glasses[3].held }
        mainClock.advanceTimeBy(900)
        onNodeWithTag("stage").performTouchInput {
            down(Offset(200f, 30f))
            up()
        }
        mainClock.advanceTimeBy(1_500)
        assertFalse(state.replay)
        assertTrue(glasses.glasses.none { it.held })
        val lifted = glasses.glasses[3].level
        assertEquals(lifted.roundToInt().toFloat(), lifted)
        assertTrue(lifted > -4f, "lifted to $lifted")
        scope().launch { state.tapControl(SingingGlassesDemos.Flat) }
        mainClock.advanceTimeBy(5_000)
        assertEquals(GlassPreset.Custom, glasses.preset)
        assertEquals(lifted, glasses.glasses[3].level)
    }

    @Test
    fun theSceneGoesOnBesideACutoutWithNoEdge() = runComposeUiTest {
        val glasses = GlassesState(::songEnvelopes)
        stage {
            SingingGlassesDemo(
                DemoState(replay = false),
                glasses,
                reducedMotion = true,
                insets = WindowInsets(left = 40, bottom = 24),
            )
        }
        awaitArt(glasses)
        mainClock.advanceTimeBy(1_000)
        val pixels = onNodeWithTag("stage").captureToImage().toPixelMap()
        fun apart(a: Color, b: Color) =
            maxOf(abs(a.red - b.red), abs(a.green - b.green), abs(a.blue - b.blue))
        val rows = 60 until 690
        val beside = rows.maxOf { apart(pixels[38, it], pixels[41, it]) }
        assertTrue(beside < .06f, "beside: $beside")
        val under = (50 until 380).maxOf { apart(pixels[it, 694], pixels[it, 697]) }
        assertTrue(under < .06f, "under: $under")
        assertTrue(apart(pixels[20, 694], pixels[20, 697]) < .06f)
    }

    @Test
    fun aSecondRunFindsTheArtReady() = runComposeUiTest {
        val runs = List(2) { GlassesState(::songEnvelopes) }
        var run by mutableIntStateOf(0)
        stage {
            key(run) {
                SingingGlassesDemo(DemoState(replay = true), runs[run], reducedMotion = false)
            }
        }
        awaitArt(runs[0])
        val first = KeptAcrossRuns.art
        runOnUiThread { run = 1 }
        mainClock.advanceTimeByFrame()
        mainClock.advanceTimeByFrame()
        assertTrue(runs[1].layout != null)
        assertSame(first, KeptAcrossRuns.art)
    }

    @Test
    fun aSecondRunNeverShowsAnEmptyStage() = runComposeUiTest {
        val runs = List(2) { GlassesState(::songEnvelopes) }
        var run by mutableIntStateOf(0)
        val covered = mutableListOf<Boolean>()
        stage {
            Box(
                Modifier.drawWithContent {
                    val shot = ImageBitmap(size.width.toInt(), size.height.toInt())
                    val screen = drawContext.canvas
                    drawContext.canvas = Canvas(shot)
                    drawContent()
                    drawContext.canvas = screen
                    drawContent()
                    covered += shot.toPixelMap()[195, 100].alpha == 1f
                },
            ) {
                key(run) {
                    SingingGlassesDemo(DemoState(replay = true), runs[run], reducedMotion = false)
                }
            }
        }
        awaitArt(runs[0])
        mainClock.advanceTimeBy(1_000)
        covered.clear()
        runOnUiThread { run = 1 }
        repeat(6) {
            mainClock.advanceTimeByFrame()
            waitForIdle()
        }
        assertTrue(runs[1].layout != null)
        assertTrue(covered.size > 1, "$covered")
        assertTrue(covered.all { it }, "$covered")
    }
}
