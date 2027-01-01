package dev.dimvlachos.lab.core.presentation.components.ribbedglass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.RibbedGlassColors
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private fun stateOn(width: Float, height: Float): RibbedGlassState {
    val state = RibbedGlassState(List(GlassShot.entries.size) { "author $it" })
    state.layout = ribbedGlassLayout(width, height, GlassInsets(), state.saved) { _, _, _ -> 20f }
    return state
}

private fun RibbedGlassState.openedDoor() = apply {
    openDoor(GlassShot.Pool.ordinal)
    var frames = 0
    do {
        step(.016f)
    } while (moving && ++frames < 600)
}

// Every page as one photo over the whole stage, so a pane has nothing else behind it.
private fun RibbedGlassLayout.over(photo: Int) =
    copy(
        pages =
            List(GlassTab.entries.size) {
                GlassPage(height, listOf(PhotoPlace(photo, Rect(0f, 0f, width, height), 0f)))
            },
    )

private fun PixelMap.apart(other: PixelMap, x: Int, y: Int): Int {
    val a = this[x, y]
    val b = other[x, y]
    return (255 * maxOf(abs(a.red - b.red), abs(a.green - b.green), abs(a.blue - b.blue)))
        .roundToInt()
}

private fun PixelMap.worst(other: PixelMap, where: (x: Int, y: Int) -> Boolean): Int {
    var worst = 0
    for (y in 0 until height) {
        for (x in 0 until width) {
            if (where(x, y)) worst = max(worst, apart(other, x, y))
        }
    }
    return worst
}

@OptIn(ExperimentalTestApi::class)
class RibbedGlassSimpleTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private class Stage(private val test: ComposeUiTest) {
        lateinit var scope: CoroutineScope
        var photos by mutableStateOf<List<ImageBitmap>?>(null)
        var drawing by mutableStateOf<DrawScope.(RibbedGlassPainter) -> Unit>({})

        fun draw(drawing: DrawScope.(RibbedGlassPainter) -> Unit): PixelMap {
            test.runOnIdle { this.drawing = drawing }
            test.waitForIdle()
            return test.onNodeWithTag("stage").captureToImage().toPixelMap()
        }
    }

    private fun ComposeUiTest.stage(width: Float, height: Float, density: Float = 1f): Stage {
        val stage = Stage(this)
        setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(density),
                LocalPixelShaders provides false,
            ) {
                stage.scope = rememberCoroutineScope()
                LaunchedEffect(Unit) { stage.photos = loadRibbedGlassPhotos() }
                val painter = rememberRibbedGlassPainter()
                Canvas(Modifier.size(width.dp, height.dp).testTag("stage")) {
                    stage.drawing(this, painter)
                }
            }
        }
        waitUntil { stage.photos != null }
        return stage
    }

    @Test
    fun labelsKeepTheirContrastOverEveryPhoto() = runComposeUiTest {
        val stage = stage(360f, 640f)
        val state = stateOn(360f, 640f).openedDoor()
        val layout = state.layout!!
        val bar = layout.bar
        val door = Offset(state.doorX(), layout.door.top)
        val areas =
            mapOf(
                "TabBar" to listOf(Rect(bar.left + 4, bar.top + 10, bar.right - 4, bar.bottom - 4)),
                "Door" to
                    (layout.rows + layout.doorTitle + layout.doorLine).map {
                        val at = it.translate(door)
                        Rect(max(at.left, door.x + 9), at.top, min(at.right, 358f), at.bottom)
                    },
            )
        val low = ArrayList<String>()
        for (colors in listOf(RibbedGlassColors.Light, RibbedGlassColors.Dark)) {
            val ink = luminance(colors.glassInk)
            for (shot in GlassShot.entries) {
                state.layout = layout.over(shot.ordinal)
                val drawn = stage.draw { painter ->
                    with(painter) { drawStage(state, state.layout!!, stage.photos, colors) }
                }
                for ((part, where) in areas) {
                    val ratios = ArrayList<Float>()
                    for (y in 0 until drawn.height) {
                        for (x in 0 until drawn.width) {
                            if (where.any { it.holds(x, y) }) {
                                ratios += contrast(ink, luminance(drawn[x, y]))
                            }
                        }
                    }
                    ratios.sort()
                    val first = ratios[ratios.size / 100]
                    if (first < 4.5f) low += "$shot $part dark=${colors.dark}: $first"
                }
            }
        }
        assertTrue(low.isEmpty(), low.joinToString())
    }

    @Test
    fun aWindowShowsThePhotoAsItIsWithItsWords() = runComposeUiTest {
        val stage = stage(360f, 640f)
        val state = stateOn(360f, 640f).openedDoor()
        val layout = state.layout!!
        state.down(1L, Offset(state.doorX() + 170, layout.door.top + 200), 0L)
        repeat(200) { state.step(.016f) }
        val window = state.windows[0]
        assertTrue(window.r > 80f, "the window is ${window.r}")
        val words: DrawScope.() -> Unit = {
            drawRect(Color.Black, Offset(window.x - 10, window.y - 10), size / 20f)
        }
        for (colors in listOf(RibbedGlassColors.Light, RibbedGlassColors.Dark)) {
            val glazed = stage.draw { painter ->
                with(painter) {
                    drawStage(state, layout, stage.photos, colors, words = words)
                }
            }
            val bare = stage.draw { painter ->
                with(painter) { drawPages(state, layout, stage.photos, colors) }
                words()
            }
            fun far(x: Int, y: Int) = hypot(x + .5f - window.x, y + .5f - window.y)
            val inside = glazed.worst(bare) { x, y -> far(x, y) < window.r - 4 }
            assertTrue(inside <= 2, "off by $inside")
            val around =
                glazed.worst(bare) { x, y ->
                    far(x, y) > window.r + 4 && far(x, y) < window.r + 20
                }
            assertTrue(around > 20, "there is no glass around the window")
        }
    }

    @Test
    fun theDoorWarmsUpUnseen() = runComposeUiTest {
        val stage = stage(360f, 640f)
        val state = stateOn(360f, 640f)
        lateinit var painter: RibbedGlassPainter
        for (colors in listOf(RibbedGlassColors.Light, RibbedGlassColors.Dark)) {
            val drawing: DrawScope.(RibbedGlassPainter) -> Unit = {
                painter = it
                with(it) { drawStage(state, state.layout!!, stage.photos, colors) }
            }
            val cold = stage.draw(drawing)
            mainClock.autoAdvance = false
            val scope = runOnIdle { stage.scope.launch { painter.warmDoor(1f, colors) {} } }
            waitUntil {
                mainClock.advanceTimeByFrame()
                painter.warming
            }
            val warm = onNodeWithTag("stage").captureToImage().toPixelMap()
            assertTrue(painter.warming)
            val off = cold.worst(warm) { _, _ -> true }
            assertTrue(off <= 2, "off by $off")
            mainClock.autoAdvance = true
            waitForIdle()
            assertTrue(scope.isCompleted && !painter.warming)
        }
    }

    @Test
    fun noGapShowsBetweenRibsAtAFractionalWidth() = runComposeUiTest {
        val width = 426.67f
        val height = 480f
        val density = 1.5f
        val stage = stage(width, height, density)
        val state = stateOn(width, height).openedDoor()
        val layout = state.layout!!.over(0)
        state.layout = layout
        val red = imageBitmapOf(IntArray(64 * 64) { 0xFFFF0000.toInt() }, 64, 64)
        val drawn = stage.draw { painter ->
            with(painter) {
                drawStage(state, layout, List(GlassShot.entries.size) { red }, Light)
            }
        }
        val bar = layout.bar
        val areas =
            listOf(
                Rect(0f, 0f, width - 1, layout.top.bottom - 8),
                Rect(bar.center.x, bar.top + 8, bar.right - 10, bar.bottom - 2),
                Rect(state.doorX() + 7, layout.door.top + 10, width - 1, layout.door.bottom - 10),
            )
        for (area in areas) {
            val px = Rect(area.topLeft * density, area.bottomRight * density)
            for (y in 0 until drawn.height) {
                for (x in 0 until drawn.width) {
                    if (!px.holds(x, y)) continue
                    // The red photo through the glass: the page behind it is near white.
                    val green = drawn[x, y].green
                    assertTrue(green in .3f..0.85f, "green $green at $x,$y of $area")
                }
            }
        }
    }

    private companion object {
        val Light = RibbedGlassColors.Light
    }
}
