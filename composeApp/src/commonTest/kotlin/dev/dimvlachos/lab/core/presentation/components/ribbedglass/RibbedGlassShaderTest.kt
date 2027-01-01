package dev.dimvlachos.lab.core.presentation.components.ribbedglass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.RibbedGlassColors
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val Width = 360
private const val Height = 640

private class Shot(val pixels: PixelMap) {
    fun apart(other: Shot, x: Int, y: Int): Int {
        val a = pixels[x, y]
        val b = other.pixels[x, y]
        return (255 * maxOf(abs(a.red - b.red), abs(a.green - b.green), abs(a.blue - b.blue)))
            .roundToInt()
    }

    fun worst(other: Shot, where: (x: Int, y: Int) -> Boolean): Int {
        var worst = 0
        for (y in 0 until Height) {
            for (x in 0 until Width) {
                if (where(x, y)) worst = max(worst, apart(other, x, y))
            }
        }
        return worst
    }
}

private fun state(): RibbedGlassState {
    val state = RibbedGlassState(List(GlassShot.entries.size) { "author $it" })
    state.layout =
        ribbedGlassLayout(Width.toFloat(), Height.toFloat(), GlassInsets(), state.saved) { _, _, _
            ->
            20f
        }
    return state
}

private fun RibbedGlassState.settle() {
    var frames = 0
    do {
        step(.016f)
    } while (moving && ++frames < 600)
}

private fun RibbedGlassState.openedDoor() = apply {
    openDoor(GlassShot.Pool.ordinal)
    settle()
}

internal fun linear(c: Float) = if (c <= .04045f) c / 12.92f else ((c + .055f) / 1.055f).pow(2.4f)

internal fun luminance(c: Color) =
    .2126f * linear(c.red) + .7152f * linear(c.green) + .0722f * linear(c.blue)

internal fun contrast(a: Float, b: Float) = (max(a, b) + .05f) / (min(a, b) + .05f)

internal fun Rect.holds(x: Int, y: Int) = contains(Offset(x + .5f, y + .5f))

@OptIn(ExperimentalTestApi::class)
class RibbedGlassShaderTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private class Stage(private val test: ComposeUiTest) {
        var photos by mutableStateOf<List<ImageBitmap>?>(null)
        var generation by mutableStateOf(0)
        var drawing by mutableStateOf<DrawScope.(RibbedGlassPainter) -> Unit>({})

        fun draw(drawing: DrawScope.(RibbedGlassPainter) -> Unit): Shot {
            test.runOnIdle { this.drawing = drawing }
            return shot()
        }

        fun shot(): Shot {
            test.mainClock.advanceTimeByFrame()
            return Shot(test.onNodeWithTag("stage").captureToImage().toPixelMap())
        }
    }

    private fun ComposeUiTest.stage(): Stage {
        val stage = Stage(this)
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                LaunchedEffect(Unit) { stage.photos = loadRibbedGlassPhotos() }
                key(stage.generation) {
                    val painter = rememberRibbedGlassPainter()
                    Canvas(Modifier.size(Width.dp, Height.dp).testTag("stage")) {
                        stage.drawing(this, painter)
                    }
                }
            }
        }
        waitUntil { stage.photos != null }
        return stage
    }

    private fun DrawScope.cover(photo: ImageBitmap) {
        val across = min(photo.width.toFloat(), photo.height * Width / Height.toFloat())
        drawImage(
            photo,
            srcOffset =
                androidx.compose.ui.unit.IntOffset(((photo.width - across) / 2).roundToInt(), 0),
            srcSize = IntSize(across.roundToInt(), photo.height),
            dstSize = IntSize(Width, Height),
        )
    }

    @Test
    fun theSourceCompiles() {
        assertNotNull(compileRibbedGlass())
    }

    @Test
    fun labelsKeepTheirContrastOverEveryPhoto() = runComposeUiTest {
        val stage = stage()
        val state = state().openedDoor()
        val layout = state.layout!!
        val bar = layout.bar
        val door = Offset(state.doorX(), layout.door.top)
        // Where the labels stand: below the bar's cut edge, and on the door's words.
        val areas =
            mapOf(
                GlassPart.TabBar to
                    listOf(
                        Rect(bar.left + 4, bar.top + 10, bar.right - 4, bar.bottom - 4),
                    ),
                GlassPart.Door to
                    (layout.rows + layout.doorTitle + layout.doorLine).map {
                        val at = it.translate(door)
                        Rect(max(at.left, door.x + 9), at.top, min(at.right, Width - 2f), at.bottom)
                    },
            )
        val low = ArrayList<String>()
        for (colors in listOf(RibbedGlassColors.Light, RibbedGlassColors.Dark)) {
            val ink = luminance(colors.glassInk)
            for (shot in GlassShot.entries) {
                for ((part, where) in areas) {
                    val drawn = stage.draw { painter ->
                        val photo = stage.photos!![shot.ordinal]
                        with(painter) {
                            cover(photo)
                            drawPane(part, state, layout, colors) { cover(photo) }
                        }
                    }
                    val ratios = ArrayList<Float>()
                    for (y in 0 until Height) {
                        for (x in 0 until Width) {
                            if (where.any { it.holds(x, y) }) {
                                ratios += contrast(ink, luminance(drawn.pixels[x, y]))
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
    fun aFlatPageGetsNoColorFringe() = runComposeUiTest {
        val stage = stage()
        val state = state().openedDoor()
        val layout = state.layout!!
        val bar = layout.bar
        val areas =
            mapOf(
                GlassPart.TabBar to Rect(bar.left + 4, bar.top + 10, bar.right - 4, bar.bottom - 4),
                GlassPart.Door to
                    Rect(
                        state.doorX() + 10,
                        layout.door.top + 4,
                        Width - 2f,
                        layout.door.bottom - 4,
                    ),
            )
        for (colors in listOf(RibbedGlassColors.Light, RibbedGlassColors.Dark)) {
            for ((part, area) in areas) {
                val drawn = stage.draw { painter ->
                    val stagePx = Size(Width.toFloat(), Height.toFloat())
                    with(painter) {
                        drawRect(Color.Gray)
                        drawPane(part, state, layout, colors) {
                            drawRect(Color.Gray, size = stagePx)
                        }
                    }
                }
                var reddest = 0
                var bluest = 0
                for (y in 0 until Height) {
                    for (x in 0 until Width) {
                        if (!area.holds(x, y)) continue
                        val c = drawn.pixels[x, y]
                        val overRed = ((c.green - c.red) * 255).roundToInt()
                        val overBlue = ((c.green - c.blue) * 255).roundToInt()
                        assertTrue(overRed in -2..14, "$part at $x,$y: green - red = $overRed")
                        assertTrue(overBlue in -2..10, "$part at $x,$y: green - blue = $overBlue")
                        reddest = max(reddest, overRed)
                        bluest = max(bluest, overBlue)
                    }
                }
                assertTrue(reddest > 0 && bluest >= 0, "$part was not drawn")
            }
        }
    }

    @Test
    fun aWindowShowsThePhotoAsItIs() = runComposeUiTest {
        val stage = stage()
        val state = state().openedDoor()
        val layout = state.layout!!
        state.down(1L, Offset(state.doorX() + 170, layout.door.top + 200), 0L)
        repeat(200) { state.step(.016f) }
        val window = state.windows[0]
        assertTrue(window.r > 80f, "the window is ${window.r}")
        for (colors in listOf(RibbedGlassColors.Light, RibbedGlassColors.Dark)) {
            val glazed = stage.draw { painter ->
                with(painter) { drawStage(state, layout, stage.photos, colors) }
            }
            val bare = stage.draw { painter ->
                with(painter) { drawPages(state, layout, stage.photos, colors) }
            }
            val worst =
                glazed.worst(bare) { x, y ->
                    hypot(x + .5f - window.x, y + .5f - window.y) < window.r - 14
                }
            assertTrue(worst <= 2, "off by $worst")
        }
    }

    @Test
    fun aWindowShowsTheWordsUnderTheDoor() = runComposeUiTest {
        val stage = stage()
        val state = state().openedDoor()
        val layout = state.layout!!
        state.down(1L, Offset(state.doorX() + 170, layout.door.top + 200), 0L)
        repeat(200) { state.step(.016f) }
        val window = state.windows[0]
        val glazed = stage.draw { painter ->
            with(painter) {
                drawStage(state, layout, stage.photos, RibbedGlassColors.Light) {
                    drawRect(Color.Black, Offset(window.x - 10, window.y - 10), Size(20f, 20f))
                    drawRect(
                        Color.Black,
                        Offset(window.x - 10, window.y + window.r + 8),
                        Size(20f, 20f),
                    )
                }
            }
        }

        val inside = glazed.pixels[window.x.toInt(), window.y.toInt()]
        val past = glazed.pixels[window.x.toInt(), (window.y + window.r + 18).toInt()]
        assertTrue(luminance(inside) < .01f, "no words in the window: $inside")
        assertTrue(luminance(past) > .05f, "words past the window: $past")
    }

    @Test
    fun nothingIsDrawnPastThePaneAndItsShadow() = runComposeUiTest {
        val stage = stage()
        val state = state()
        val layout = state.layout!!
        val colors = RibbedGlassColors.Light
        val bare = stage.draw { painter ->
            with(painter) { drawPages(state, layout, stage.photos, colors) }
        }
        val glazed = stage.draw { painter ->
            with(painter) {
                drawPages(state, layout, stage.photos, colors)
                drawPane(GlassPart.TabBar, state, layout, colors) {
                    drawPages(state, layout, stage.photos, colors, it, Size(360f, 640f))
                }
            }
        }
        val reach = layout.bar.inflate(35f)
        assertTrue(glazed.worst(bare) { x, y -> !reach.holds(x, y) } == 0)
        assertTrue(glazed.worst(bare) { x, y -> layout.bar.holds(x, y) } > 20)
    }

    @Test
    fun theGlassFollowsAScrollInTheSameFrame() = sameFrame { state ->
        state.down(1L, Offset(200f, 400f), 0L)
        state.move(1L, Offset(200f, 390f), 16L)
        return@sameFrame { state.move(1L, Offset(200f, 350f), 32L) }
    }

    @Test
    fun theGlassFollowsAPageMovedSidewaysInTheSameFrame() = sameFrame { state ->
        state.down(1L, Offset(300f, 400f), 0L)
        state.move(1L, Offset(288f, 400f), 16L)
        return@sameFrame { state.move(1L, Offset(248f, 400f), 32L) }
    }

    // With the clock stopped, one frame after a move the glass is what a fresh drawing would be.
    private fun sameFrame(hold: (RibbedGlassState) -> () -> Unit) = runComposeUiTest {
        val stage = stage()
        val state = state()
        val layout = state.layout!!
        val move = hold(state)
        mainClock.autoAdvance = false
        val before = stage.draw { painter ->
            with(painter) { drawStage(state, layout, stage.photos, RibbedGlassColors.Light) }
        }
        runOnIdle { move() }
        val after = stage.shot()
        runOnIdle { stage.generation++ }
        mainClock.advanceTimeByFrame()
        val fresh = stage.shot()
        val bar = layout.bar
        assertTrue(after.worst(before) { x, y -> bar.holds(x, y) } > 20, "the glass never changed")
        assertTrue(after.worst(fresh) { _, _ -> true } <= 2, "the glass is a frame behind")
    }
}
