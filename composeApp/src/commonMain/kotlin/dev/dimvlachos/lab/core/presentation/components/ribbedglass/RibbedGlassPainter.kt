package dev.dimvlachos.lab.core.presentation.components.ribbedglass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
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

// A pane's layer reaches this far past it: as far as a rib reads, and as its shadow falls.
private const val Margin = 34f
private const val BarPitch = 13f
private const val DoorPitch = 19f
private const val Scrim = .34f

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

    fun DrawScope.drawStage(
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
        backdrop(Rect(0f, 0f, layout.width, layout.height))
        val door = state.door
        if (door > 0f) drawRect(colors.scrim, alpha = Scrim * door.coerceIn(0f, 1f))
        if (glass == null) {
            val prints = prints(state, layout, photos)
            val through: DrawScope.() -> Unit = {
                backdrop(Rect(0f, 0f, layout.width, layout.height))
                words?.invoke(this)
            }
            if (door > .001f) {
                drawSimple(GlassPart.Door, state, layout, colors, prints, appear, through)
            }
            drawSimple(GlassPart.TopBar, state, layout, colors, prints, appear, through)
            drawSimple(GlassPart.TabBar, state, layout, colors, prints, appear, through)
            return
        }
        if (door > .001f) {
            drawPane(GlassPart.Door, state, layout, colors) { region ->
                backdrop(region)
                if (words != null) drawInWindows(state, words)
            }
        }
        drawPane(GlassPart.TopBar, state, layout, colors, backdrop)
        drawPane(GlassPart.TabBar, state, layout, colors, backdrop)
    }

    private fun DrawScope.drawSimple(
        part: GlassPart,
        state: RibbedGlassState,
        layout: RibbedGlassLayout,
        colors: RibbedGlassColors,
        prints: List<GlassPrint>,
        appear: Float,
        through: DrawScope.() -> Unit,
    ) {
        val glazing = glazings[part.ordinal]
        fill(glazing.pane, part, state, layout)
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

    // The photos of the pages in sight, where they are now.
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

    // backdrop is asked for the region the pane reads, in dp.
    fun DrawScope.drawPane(
        part: GlassPart,
        state: RibbedGlassState,
        layout: RibbedGlassLayout,
        colors: RibbedGlassColors,
        backdrop: DrawScope.(Rect) -> Unit,
    ) {
        val shader = glass?.get(part.ordinal) ?: return
        val glazing = glazings[part.ordinal]
        val pane = glazing.pane
        fill(pane, part, state, layout)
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

    // A new effect only when something it reads has changed.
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
                val x = state.doorX()
                pane.rect(x, layout.door.top, layout.door.width + 20f, layout.door.height)
                pane.corner[0] = 8f
                pane.pitch[0] = DoorPitch
                // The grip: a smooth spot to push the door by.
                pane.lens[0] = x + 30f
                pane.lens[1] = x + 30f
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

    // A whole number of ribs across a bar.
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
internal fun rememberRibbedGlassPainter(): RibbedGlassPainter {
    val shaders = LocalPixelShaders.current
    val layers = List(GlassPart.entries.size) { rememberGraphicsLayer() }
    return remember(shaders, layers) {
        RibbedGlassPainter(if (shaders) compilePanes() else null, layers)
    }
}

// One each, so no pane can see another's values.
private fun compilePanes(): List<RibbedGlass>? =
    GlassPart.entries.map { compileRibbedGlass() ?: return null }
