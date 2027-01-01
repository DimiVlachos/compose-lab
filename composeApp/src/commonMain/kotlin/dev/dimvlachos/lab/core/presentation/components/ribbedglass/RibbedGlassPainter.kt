package dev.dimvlachos.lab.core.presentation.components.ribbedglass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.dimvlachos.lab.core.presentation.shader.LocalPixelShaders
import dev.dimvlachos.lab.core.presentation.ui.RibbedGlassColors
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val Margin = 34f
private const val BarPitch = 13f
private const val DoorPitch = 19f
private const val DoorCorner = 8f
private const val Scrim = .34f
private const val LeastAlpha = 1f / 255

// The GPU skips what has no alpha at all, so this has the least there is.
internal fun DrawScope.drawUnseen(draw: DrawScope.() -> Unit) {
    val paint = Paint().apply { alpha = LeastAlpha }
    drawContext.canvas.saveLayer(size.toRect(), paint)
    draw()
    drawContext.canvas.restore()
}

private class Glazing(part: GlassPart) {
    val pane =
        GlassPane(
            when (part) {
                GlassPart.TopBar -> PaneEdge.Bottom
                GlassPart.TabBar -> PaneEdge.Top
                GlassPart.Door -> PaneEdge.Left
            },
        )
    val look = GlassLook()
    val simple = RibbedGlassSimple()
    var values = FloatArray(0)
    var next = FloatArray(0)
}

internal class RibbedGlassPainter(
    private val glass: List<RibbedGlass>?,
    private val layers: List<GraphicsLayer>,
) {
    private val glazings = GlassPart.entries.map { Glazing(it) }
    private val windows = Path()

    var warming by mutableStateOf(false)
        private set

    // The door's shadow, shaders, photos and letters reach the GPU on a frame where nothing moves:
    // sent on the door's first slide, they held up three frames of it.
    suspend fun warmDoor(density: Float, colors: RibbedGlassColors, still: suspend () -> Unit) {
        if (glass == null) {
            glazings[GlassPart.Door.ordinal].simple.bake =
                withContext(Dispatchers.Default) {
                    bakeGlass(ribWidth(DoorPitch, density), DoorCorner, colors).also {
                        it.rib.prepareToDraw()
                        it.shadow.prepareToDraw()
                    }
                }
        }
        still()
        try {
            warming = true
            // The first of these comes before that frame is drawn.
            repeat(2) { withFrameNanos {} }
        } finally {
            warming = false
        }
    }

    fun DrawScope.drawStage(
        state: RibbedGlassState,
        layout: RibbedGlassLayout,
        photos: List<ImageBitmap>?,
        colors: RibbedGlassColors,
        appear: Float = 1f,
        words: (DrawScope.() -> Unit)? = null,
    ) {
        drawPages(state, layout, photos, colors, appear = appear)
        drawGlass(state, layout, photos, colors, appear, words)
    }

    fun DrawScope.drawGlass(
        state: RibbedGlassState,
        layout: RibbedGlassLayout,
        photos: List<ImageBitmap>?,
        colors: RibbedGlassColors,
        appear: Float = 1f,
        words: (DrawScope.() -> Unit)? = null,
    ) {
        val stage = size
        val backdrop: DrawScope.(Rect) -> Unit = {
            drawPages(state, layout, photos, colors, it, stage, appear)
        }
        val prints = if (glass == null) prints(state, layout, photos) else emptyList()
        fun DrawScope.glaze(part: GlassPart, doorX: Float = state.doorX()) {
            if (glass == null) {
                drawSimple(part, state, layout, colors, prints, appear, doorX) {
                    backdrop(Rect(0f, 0f, layout.width, layout.height))
                    words?.invoke(this)
                }
            } else {
                drawPane(part, state, layout, colors, doorX) { region ->
                    backdrop(region)
                    if (part == GlassPart.Door && words != null) drawInWindows(state, words)
                }
            }
        }
        val door = state.door
        if (door > 0f) drawRect(colors.scrim, alpha = Scrim * door.coerceIn(0f, 1f))
        val shown = door > .001f
        if (shown && !layout.doorOverBars) glaze(GlassPart.Door)
        glaze(GlassPart.TopBar)
        glaze(GlassPart.TabBar)
        if (shown && layout.doorOverBars) glaze(GlassPart.Door)
        if (!shown && warming) drawUnseen { glaze(GlassPart.Door, layout.door.left) }
    }

    private fun DrawScope.drawSimple(
        part: GlassPart,
        state: RibbedGlassState,
        layout: RibbedGlassLayout,
        colors: RibbedGlassColors,
        prints: List<GlassPrint>,
        appear: Float,
        doorX: Float,
        through: DrawScope.() -> Unit,
    ) {
        val glazing = glazings[part.ordinal]
        fill(glazing.pane, part, state, layout, doorX)
        with(glazing.simple) {
            draw(part, glazing.pane, layout.width, colors, prints, appear, through)
        }
    }

    private fun prints(
        state: RibbedGlassState,
        layout: RibbedGlassLayout,
        photos: List<ImageBitmap>?,
    ): List<GlassPrint> {
        if (photos == null) return emptyList()
        val prints = ArrayList<GlassPrint>()
        eachShown(state, layout) { place, at ->
            prints += GlassPrint(photos[place.photo], at, place.crop)
        }
        return prints
    }

    private inline fun eachShown(
        state: RibbedGlassState,
        layout: RibbedGlassLayout,
        each: (PhotoPlace, Rect) -> Unit,
    ) {
        val span = layout.width + GlassPageGap
        for (tab in GlassTab.entries) {
            val x = (tab.ordinal - state.page) * span
            if (abs(x) >= span) continue
            val up = state.scroll(tab)
            for (place in layout.pages[tab.ordinal].photos) {
                each(place, place.rect.translate(x, -up))
            }
        }
    }

    fun DrawScope.drawPages(
        state: RibbedGlassState,
        layout: RibbedGlassLayout,
        photos: List<ImageBitmap>?,
        colors: RibbedGlassColors,
        clip: Rect = Rect(0f, 0f, layout.width, layout.height),
        stage: Size = size,
        appear: Float = 1f,
    ) {
        drawRect(colors.app, size = stage)
        if (photos == null || appear <= 0f) return
        eachShown(state, layout) { place, at ->
            if (at.overlaps(clip)) drawPhoto(photos[place.photo], at, place.crop, appear)
        }
    }

    fun DrawScope.drawPane(
        part: GlassPart,
        state: RibbedGlassState,
        layout: RibbedGlassLayout,
        colors: RibbedGlassColors,
        doorX: Float = state.doorX(),
        backdrop: DrawScope.(Rect) -> Unit,
    ) {
        val shader = glass?.get(part.ordinal) ?: return
        val glazing = glazings[part.ordinal]
        val pane = glazing.pane
        fill(pane, part, state, layout, doorX)
        val (x, y, width, height) = pane.rect
        val region =
            Rect(
                max(0f, x - Margin),
                max(0f, y - Margin),
                min(layout.width, x + width + Margin),
                min(layout.height, y + height + Margin),
            )
        if (region.width <= 0f || region.height <= 0f) return
        val left = floor(region.left * density).toInt()
        val top = floor(region.top * density).toInt()
        val right = min(ceil(region.right * density).toInt(), size.width.roundToInt())
        val bottom = min(ceil(region.bottom * density).toInt(), size.height.roundToInt())
        if (right <= left || bottom <= top) return
        val extent = IntSize(right - left, bottom - top)

        val look = glazing.look
        look.screen[0] = size.width
        look.screen[1] = size.height
        look.origin[0] = left.toFloat()
        look.origin[1] = top.toFloat()
        look.extent[0] = extent.width.toFloat()
        look.extent[1] = extent.height.toFloat()
        look.density[0] = density
        look.night[0] = if (colors.dark) 1f else 0f

        val layer = layers[part.ordinal]
        // The scope would hand itself to the layer as its density, which then asks itself.
        layer.record(Density(density, fontScale), layoutDirection, extent) {
            translate(-left.toFloat(), -top.toFloat()) { backdrop(region) }
        }
        if (glazing.changed()) layer.renderEffect = shader.effect(pane, look)
        translate(left.toFloat(), top.toFloat()) { drawLayer(layer) }
    }

    private fun Glazing.changed(): Boolean {
        var count = 0
        uniformsOf(pane, look) { _, v -> count += v.size }
        if (next.size != count) next = FloatArray(count)
        var i = 0
        uniformsOf(pane, look) { _, v ->
            v.copyInto(next, i)
            i += v.size
        }
        if (next.contentEquals(values)) return false
        values = next.copyOf()
        return true
    }

    private fun fill(
        pane: GlassPane,
        part: GlassPart,
        state: RibbedGlassState,
        layout: RibbedGlassLayout,
        doorX: Float,
    ) {
        pane.lens.fill(0f)
        pane.lensHalf.fill(0f)
        when (part) {
            GlassPart.TopBar -> {
                // Its top is past the stage's, so only the cut edge below shows.
                pane.rect(0f, -20f, layout.width, layout.top.bottom + 20f)
                pane.corner[0] = 0f
                pane.pitch[0] = pitchOf(layout.width)
            }
            GlassPart.TabBar -> {
                val bar = layout.bar
                pane.rect(bar.left, bar.top, bar.width, bar.height)
                pane.corner[0] = 9f
                pane.pitch[0] = pitchOf(bar.width)
                pane.lens[0] = state.lensX(state.page)
                pane.lens[1] = state.lensX(state.trail)
                pane.lens[2] = bar.center.y + 2.5f
                pane.lens[3] = 15f
                pane.lensHalf[0] = bar.width / 8 - 7f
                pane.lensHalf[1] = bar.height / 2 - 8f
            }
            GlassPart.Door -> {
                pane.rect(doorX, layout.door.top, layout.door.width + 20f, layout.door.height)
                pane.corner[0] = DoorCorner
                pane.pitch[0] = DoorPitch
                pane.lens[0] = doorX + 30f
                pane.lens[1] = doorX + 30f
                pane.lens[2] = layout.grip
                pane.lens[3] = 9f
                pane.lensHalf[0] = 9f
                pane.lensHalf[1] = 30f
            }
        }
        spot(pane.spot, state.windows[0], part)
        spot(pane.fading, state.windows[1], part)
    }

    private fun GlassPane.rect(x: Float, y: Float, width: Float, height: Float) {
        rect[0] = x
        rect[1] = y
        rect[2] = width
        rect[3] = height
    }

    private fun pitchOf(width: Float) = width / (width / BarPitch).roundToInt()

    private fun spot(into: FloatArray, window: GlassWindow, part: GlassPart) {
        val here = window.part == part && window.r > 0f
        into[0] = if (here) window.x else 0f
        into[1] = if (here) window.y else 0f
        into[2] = if (here) window.r else 0f
    }

    private fun DrawScope.drawInWindows(state: RibbedGlassState, words: DrawScope.() -> Unit) {
        windows.reset()
        for (window in state.windows) {
            if (window.part != GlassPart.Door || window.r <= 0f) continue
            windows.addOval(Rect(Offset(window.x, window.y) * density, window.r * density))
        }
        if (!windows.isEmpty) clipPath(windows) { words() }
    }

    private fun DrawScope.drawPhoto(photo: ImageBitmap, at: Rect, crop: Float, alpha: Float) {
        val width = at.width * density
        val height = at.height * density
        val across = min(photo.width.toFloat(), photo.height * width / height)
        val down = across * height / width
        translate(at.left * density, at.top * density) {
            drawImage(
                photo,
                srcOffset =
                    IntOffset(
                        ((photo.width - across) / 2).roundToInt(),
                        ((photo.height - down) * crop).roundToInt(),
                    ),
                srcSize = IntSize(across.roundToInt(), down.roundToInt()),
                dstSize = IntSize(width.roundToInt(), height.roundToInt()),
                alpha = alpha,
            )
        }
    }
}

@Composable
internal fun rememberRibbedGlassPainter(
    compile: () -> RibbedGlass? = ::compileRibbedGlass,
): RibbedGlassPainter {
    val shaders = LocalPixelShaders.current
    val layers = List(GlassPart.entries.size) { rememberGraphicsLayer() }
    return remember(shaders, layers) {
        RibbedGlassPainter(if (shaders) compilePanes(compile) else null, layers)
    }
}

// One each, so no pane can see another's values.
private fun compilePanes(compile: () -> RibbedGlass?): List<RibbedGlass>? =
    GlassPart.entries.map { compile() ?: return null }
