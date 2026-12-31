package dev.dimvlachos.lab.core.presentation.components.peppersghost

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.VertexMode
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import dev.dimvlachos.lab.core.presentation.canvas2d.PixelSurface
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

// The hero without runtime shaders: the same scene laid down as a dozen or so picture and gradient
// draws. All lengths here are in dp.

private const val LampFade = .8f
private const val GhostGain = .8f
private const val GhostGamma = .45f
private const val WashGain = .5f
private const val SecondFace = .6f
private const val CornerRadius = 14f

// A phone's renderer builds a mask, every frame, for a clip of more than eight edges. Two cuts
// across each round corner keep to eight and stray .3 dp at most: where they meet the sides, and
// each other, in radii.
private const val CutFoot = .206f
private const val CutShoulder = .722f

private val Dusk = floatArrayOf(.012f, .013f, .012f)
private val GlassTint = floatArrayOf(.90f, .935f, .915f)
private val Glint = floatArrayOf(.80f, .92f, .95f)
private val GroundEdge = floatArrayOf(.62f, .86f, .80f)
private val EdgeBody = floatArrayOf(.10f, .24f, .20f)
private val EdgeLight = floatArrayOf(.62f, .86f, .78f)
private val RimLight = floatArrayOf(.5f, .55f, .5f)

private val LinePaint by lazy {
    Paint().apply {
        color = Color.White
        blendMode = BlendMode.Screen
    }
}
private val SlabPaint by lazy { Paint().apply { color = Color.White } }

private fun colour(channel: (Int) -> Float): Color =
    Color(
        channel(0).coerceIn(0f, 1f),
        channel(1).coerceIn(0f, 1f),
        channel(2).coerceIn(0f, 1f),
    )

private const val PhotoTileWidth = 96
private const val PhotoTileHeight = 136
private const val FloorTileWidth = 128
private const val FloorTileHeight = 96

private fun grey(value: Float): Int {
    val v = (value.coerceIn(0f, 1f) * 255).roundToInt()
    return (0xFF shl 24) or (v shl 16) or (v shl 8) or v
}

private const val ShadowSteps = 2048

// A shadow as the tile holds it, looked up: a power for each texel is dear on a phone.
private val ShadowGrey = IntArray(ShadowSteps) { grey((it / (ShadowSteps - 1f)).pow(.62f)) }

// The last one made, kept until what it was made from changes.
private class Kept<T : Any> {
    private var key: Any? = null
    private var value: T? = null

    fun of(from: Any, make: () -> T): T {
        value?.let { if (key == from) return it }
        return make().also {
            value = it
            key = from
        }
    }
}

private data class FloorKey(
    val layout: GhostLayout,
    val place: ChairPlace,
    val solid: Float,
    val light: Float,
)

/** The small shade pictures, kept until what they were worked out from changes. */
internal class SimpleTiles {
    private var photoFor: GhostLayout? = null
    private var photo: ImageBitmap? = null
    private var floorFor: FloorKey? = null
    private var floor: Pair<ImageBitmap, Rect>? = null
    private val floorSurface by lazy { PixelSurface(FloorTileWidth, FloorTileHeight) }

    // Most frames of a chair's drag or a change of velvet leave these as they were.
    private val glass = Kept<GlassShapes>()
    private val edges = Kept<GlassEdges>()
    private val streaks = Kept<Brush>()
    private val reflected = Kept<Matrix>()
    private val hung = Kept<Matrix>()
    private val backdrop = Kept<Brush>()
    private val shades = Kept<Shades>()

    fun glass(layout: GhostLayout, theta: Float, picture: ImageBitmap, pixel: Float): GlassShapes =
        glass.of(Triple(layout, theta, pixel)) { GlassShapes(layout, theta, picture, pixel) }

    fun edges(layout: GhostLayout, theta: Float, light: Float, pixel: Float): GlassEdges =
        edges.of(listOf(layout, theta, light, pixel)) { GlassEdges(layout, theta, light, pixel) }

    fun streaks(layout: GhostLayout, theta: Float, light: Float, on: Float): Brush =
        streaks.of(Triple(layout, theta, light)) { streakBrush(layout, theta, light, on) }

    fun reflected(layout: GhostLayout, psi: Float): Matrix =
        reflected.of(layout to psi) { projectionMatrix(layout.hingeHomography(psi)) }

    fun hung(layout: GhostLayout, phi: Float): Matrix =
        hung.of(layout to phi) { projectionMatrix(layout.hingeHomography(phi)) }

    fun backdrop(layout: GhostLayout, dimmed: Float, shade: Float, dark: Boolean): Brush =
        backdrop.of(listOf(layout, dimmed, shade, dark)) {
            backdropBrush(layout, dimmed, shade, dark)
        }

    fun shades(layout: GhostLayout, phi: Float): Shades =
        shades.of(layout to phi) { shadesOf(layout, phi) }

    // The vignette and the shadow on the photo's floor, to be multiplied on.
    fun photoShade(layout: GhostLayout): ImageBitmap {
        photo?.let { if (photoFor == layout) return it }
        val out = FloatArray(2)
        val pixels =
            IntArray(PhotoTileWidth * PhotoTileHeight) { i ->
                val x = (i % PhotoTileWidth + .5f) * layout.width / PhotoTileWidth
                val y = (i / PhotoTileWidth + .5f) * layout.height / PhotoTileHeight
                val vx = (x - layout.width * .40f) / layout.height
                val vy = (y - layout.height * .42f) / layout.height
                var shade = 1.10f - .34f * (vx * vx + vy * vy)
                if (y > layout.horizon + 4) {
                    val at = layout.floorAt(x, y)
                    floorShade(at.x, at.z, ChairPlace.Home, StudioShadow, out)
                    val near = 1 - smoothStep(3.6f, 4.6f, at.z)
                    shade *= (1 - .60f * out[0] * near) * (1 - .40f * out[1] * near)
                }
                grey((shade / 1.10f).coerceAtLeast(0f).pow(.45f))
            }
        return imageBitmapOf(pixels, PhotoTileWidth, PhotoTileHeight).also {
            photo = it
            photoFor = layout
        }
    }

    // The chair's shadow in the room, and where on the hero it lies.
    fun floorShadow(layout: GhostLayout, scene: GhostScene): Pair<ImageBitmap, Rect>? {
        val key = FloorKey(layout, scene.place, scene.solid, scene.light)
        if (floorFor == key) return floor
        floorFor = key
        floor = paintFloor(layout, scene)
        return floor
    }

    private fun paintFloor(layout: GhostLayout, scene: GhostScene): Pair<ImageBitmap, Rect>? {
        val reach = shadeReach(scene.place, RoomShadow)
        val nearest =
            maxOf(
                scene.place.z - reach,
                EyeHeight * layout.focal / (layout.height - layout.horizon),
            )
        val farthest = minOf(scene.place.z + reach, 5.2f)
        if (farthest <= nearest) return null
        val top = layout.screenOfFloor(0f, farthest).y
        val bottom = layout.screenOfFloor(0f, nearest).y
        val left =
            (layout.width / 2 + (scene.place.x - reach) * layout.metre(nearest)).coerceAtLeast(0f)
        val right =
            (layout.width / 2 + (scene.place.x + reach) * layout.metre(nearest)).coerceAtMost(
                layout.width,
            )
        if (right <= left || bottom <= top) return null
        paintShade(layout, scene, Rect(left, top, right, bottom), reach)
        return floorSurface.commit() to Rect(left, top, right, bottom)
    }

    private fun paintShade(layout: GhostLayout, scene: GhostScene, tile: Rect, reach: Float) {
        val out = FloatArray(2)
        val across =
            FloatArray(FloorTileWidth) {
                tile.left + (it + .5f) * (tile.right - tile.left) / FloorTileWidth -
                    layout.width / 2
            }
        val contact = .845f * scene.solid
        val cast = scene.solid * mix(.35f, .70f, scene.light)
        val white = grey(1f)
        val pixels = floorSurface.pixels
        pixels.fill(white)
        for (row in 0 until FloorTileHeight) {
            val y = tile.top + (row + .5f) * (tile.bottom - tile.top) / FloorTileHeight
            if (y <= layout.horizon + 4) continue
            val z = EyeHeight * layout.focal / (y - layout.horizon)
            val near = 1 - smoothStep(5.05f, 5.2f, z)
            val away = z - scene.place.z
            for (column in 0 until FloorTileWidth) {
                val x = across[column] * z / layout.focal
                val aside = x - scene.place.x
                if (aside * aside + away * away >= reach * reach) continue
                floorShade(x, z, scene.place, RoomShadow, out)
                val shade = (1 - out[0] * near * contact) * (1 - out[1] * near * cast)
                pixels[row * FloorTileWidth + column] =
                    ShadowGrey[(shade.coerceIn(0f, 1f) * (ShadowSteps - 1) + .5f).toInt()]
            }
        }
    }
}

private fun DrawScope.picture(
    image: ImageBitmap,
    rect: Rect,
    alpha: Float = 1f,
    blendMode: BlendMode = BlendMode.SrcOver,
    filter: ColorFilter? = null,
) {
    translate(rect.left, rect.top) {
        scale(rect.width / image.width, rect.height / image.height, pivot = Offset.Zero) {
            drawImage(image, alpha = alpha, colorFilter = filter, blendMode = blendMode)
        }
    }
}

private inline fun DrawScope.layer(
    bounds: Rect,
    alpha: Float = 1f,
    blendMode: BlendMode = BlendMode.SrcOver,
    draw: () -> Unit,
) {
    val paint = Paint()
    paint.alpha = alpha
    paint.blendMode = blendMode
    drawIntoCanvas { it.saveLayer(bounds, paint) }
    draw()
    drawIntoCanvas { it.restore() }
}

// Keeps only what lies under [brush], inside a layer. It reaches past [rect]: a mask that covered
// an edge row only in part would leave some of both velvets there.
private fun DrawScope.keep(brush: Brush, rect: Rect) {
    val past = rect.inflate(2f)
    drawRect(brush, past.topLeft, past.size, blendMode = BlendMode.DstIn)
}

private val Ease = floatArrayOf(0f, .25f, .5f, .75f, 1f)

// Opaque at [from], clear at [to], easing between.
private fun fade(from: Offset, to: Offset): Brush =
    Brush.linearGradient(
        colorStops =
            Array(Ease.size) {
                Ease[it] to Color.Black.copy(alpha = 1 - smoothStep(0f, 1f, Ease[it]))
            },
        start = from,
        end = to,
    )

// The brush's soft diagonal edge, as wipeWeight gives it, over a sprite drawn in [rect]: where the
// new velvet shows, or with [old] where the one before still does.
private fun brushed(rect: Rect, wipe: Float, old: Boolean): Brush {
    val gradient = Offset(.8f / rect.width, -.2f / rect.height)
    val length = gradient.x * gradient.x + gradient.y * gradient.y
    // Along the edge's travel: .8 u + .2 (1 − v).
    fun at(t: Float) = rect.topLeft + gradient * ((t - .2f) / length)
    val done = at(wipe * 1.3f - .3f)
    val ahead = at(wipe * 1.3f)
    return if (old) fade(ahead, done) else fade(done, ahead)
}

// The velvet being brushed off and the one brushed on, as one picture, put together within
// [bounds].
private inline fun DrawScope.recoloured(
    pictures: SimplePictures,
    scene: GhostScene,
    rect: Rect,
    alpha: Float,
    blendMode: BlendMode,
    bounds: Rect = rect.inflate(2f),
    draw: (BakedChair, Float, BlendMode) -> Unit,
) {
    // Until it is baked, a velvet is drawn as the one before it.
    val from = pictures.chairs[scene.from] ?: pictures.chairs[scene.to] ?: return
    val to = pictures.chairs[scene.to] ?: from
    when {
        scene.wipe >= 1f || from === to -> draw(to, alpha, blendMode)
        scene.wipe <= 0f -> draw(from, alpha, blendMode)
        else ->
            layer(bounds, alpha, blendMode) {
                draw(from, 1f, BlendMode.SrcOver)
                keep(brushed(rect, scene.wipe, old = true), rect)
                // Added, not laid over: the two shares make one, so the soft edges don't harden.
                layer(bounds, blendMode = BlendMode.Plus) {
                    draw(to, 1f, BlendMode.SrcOver)
                    keep(brushed(rect, scene.wipe, old = false), rect)
                }
            }
    }
}

/** The solid chair where it stands, arriving from the feet up. */
internal fun DrawScope.drawSimpleChair(
    pictures: SimplePictures,
    layout: GhostLayout,
    scene: GhostScene,
    pixel: Float = 1 / density,
) {
    if (scene.solid <= 0f) return
    val rect = layout.spriteRect(scene.place)
    val lit = ((scene.light - DimChairLight) / (1 - DimChairLight)).coerceIn(0f, 1f)
    val depth = ((scene.place.z - NearZ) / (FarZ - NearZ)).coerceIn(0f, 1f)
    // Drawn one over the other, these leave the dim, front and back sprites in exact shares.
    val back = lit * depth
    val front = if (back < 1f) lit * (1 - depth) / (1 - back) else 0f
    fun stack(chair: BakedChair) {
        if ((1 - front) * (1 - back) > .004f) picture(chair.dim, rect)
        if (front > .004f) picture(chair.front, rect, front)
        if (back > .004f) picture(chair.back, rect, back)
    }
    fun met(bounds: Rect) =
        recoloured(pictures, scene, rect, 1f, BlendMode.SrcOver, bounds) { chair, _, _ ->
            stack(chair)
        }
    // The two velvets only meet under the brush's soft edge. Either side of it one is drawn
    // straight, which spares the GPU most of two layers the chair's size.
    fun chair() {
        val past = rect.inflate(2f)
        val from = pictures.chairs[scene.from]
        val to = pictures.chairs[scene.to]
        if (from == null || to == null || from === to || scene.wipe <= 0f || scene.wipe >= 1f) {
            met(past)
            return
        }
        // Across the sprite, where the edge starts and ends, out to whole pixels.
        val edge = scene.wipe * 1.3f
        val first =
            (floor((rect.left + (edge - .5f) / .8f * rect.width) / pixel) * pixel).coerceIn(
                past.left,
                past.right,
            )
        val last =
            (ceil((rect.left + edge / .8f * rect.width) / pixel) * pixel).coerceIn(
                past.left,
                past.right,
            )
        clipRect(past.left, past.top, first, past.bottom) { stack(to) }
        clipRect(first, past.top, last, past.bottom) {
            met(Rect(first, past.top, last, past.bottom))
        }
        clipRect(last, past.top, past.right, past.bottom) { stack(from) }
    }
    if (scene.solid >= 1f) {
        chair()
        return
    }
    layer(rect.inflate(2f)) {
        chair()
        // As solidAt gives it: the height up the sprite where the weight starts and ends.
        val whole = (scene.solid * 1.55f - 1) / .55f
        val none = scene.solid * 1.55f / .55f
        fun at(height: Float) = Offset(rect.left, rect.bottom - height * rect.height)
        keep(fade(at(whole), at(none)), rect)
    }
}

private fun DrawScope.studioChair(
    pictures: SimplePictures,
    scene: GhostScene,
    rect: Rect,
    alpha: Float,
    blendMode: BlendMode,
    filter: ColorFilter? = null,
) {
    recoloured(pictures, scene, rect, alpha, blendMode) { chair, a, mode ->
        picture(chair.studio, rect, a, mode, filter)
    }
}

// The studio behind the chair, darkening as the glass comes in front of it.
private fun backdropBrush(layout: GhostLayout, dimmed: Float, shade: Float, dark: Boolean): Brush {
    val h = layout.height
    val backdrop = if (dark) BackdropDark else BackdropLight
    val brighten = 1.10f.pow(mix(.45f, .1f, dimmed))
    val wall = layout.horizon + EyeHeight * layout.focal / 4.4f
    val stops =
        floatArrayOf(0f, wall - 70, wall - 30, wall + 10, wall + 50, wall + 90, h)
            .map { it.coerceIn(0f, h) }
            .sorted()
    return Brush.verticalGradient(
        colorStops =
            Array(stops.size) { i ->
                val sweep = smoothStep(wall - 70, wall + 90, stops[i])
                stops[i] / h to
                    colour { c ->
                        val studio = mix(backdrop[0][c], backdrop[1][c], sweep)
                        val lit = ToneTable.of(mix(studio, Dusk[c], dimmed * .94f)) * brighten
                        lit.coerceAtMost(1f) * shade
                    }
            },
        startY = 0f,
        endY = h,
    )
}

private fun DrawScope.drawPhoto(
    pictures: SimplePictures,
    tiles: SimpleTiles,
    layout: GhostLayout,
    scene: GhostScene,
    dark: Boolean,
) {
    val w = layout.width
    val h = layout.height
    // Swung far enough, its whole plane lies above the hero, and there is nothing to draw.
    if (cos(scene.phi) * layout.depth <= h / 2 * sin(scene.phi)) return
    val hero = Rect(0f, 0f, w, h)
    withTransform(
        {
            if (scene.phi >= .002f) transform(tiles.hung(layout, scene.phi))
            clipRect(0f, 0f, w, h)
        },
    ) {
        // The vignette counts for less as the studio darkens behind the glass.
        val exponent = mix(.45f, .1f, scene.backdrop)
        // The photo dims as it swings: in its colours, not with a dark fill over them.
        val shade = mix(1f, .80f, sin(scene.phi)).pow(.55f)
        val dim =
            if (shade < 1f) ColorFilter.tint(Color(shade, shade, shade), BlendMode.Modulate)
            else null
        drawRect(tiles.backdrop(layout, scene.backdrop, shade, dark), size = Size(w, h))
        picture(tiles.photoShade(layout), hero, exponent / .45f, BlendMode.Multiply)
        val home = layout.spriteRect(ChairPlace.Home)
        studioChair(pictures, scene, home, 1f, BlendMode.SrcOver, dim)
        val rim = smoothStep(.03f, .2f, scene.phi)
        if (rim > 0f) {
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.Transparent, colour { ToneTable.of(RimLight[it]) }),
                    startY = h - 2.2f,
                    endY = h,
                ),
                topLeft = Offset(0f, h - 2.2f),
                size = Size(w, 2.2f),
                alpha = rim,
                blendMode = BlendMode.Screen,
            )
        }
    }
}

private fun roomRect(layout: GhostLayout): Rect {
    val f = layout.focal
    return Rect(
        layout.width / 2 - RoomReachSide * f,
        layout.horizon - RoomReachUp * f,
        layout.width / 2 + RoomReachSide * f,
        layout.horizon + RoomReachDown * f,
    )
}

// How much of the lamp's room shows over the evening's.
private fun raisedBy(scene: GhostScene): Float = scene.light.coerceIn(0f, 1f).pow(LampFade)

private fun DrawScope.drawRoom(
    room: BakedRoom,
    layout: GhostLayout,
    scene: GhostScene,
    glass: GlassShapes?,
) {
    val rect = roomRect(layout)
    val raised = raisedBy(scene)
    fun whole() {
        if (raised < 1f) picture(room.dim, rect)
        if (raised > 0f) picture(room.lit, rect, raised)
    }
    if (glass == null) {
        whole()
        return
    }
    for (piece in glass.around) with(piece) { draw(room, raised) }
    clipRect(0f, glass.foot, layout.width, layout.height) { whole() }
}

// A part of the room seen through the glass: a convex path, in the room picture's own pixels, to
// be filled with the picture. A clip to the glass's outline costs far more.
internal class RoomFill(private val rect: Rect, outline: List<Offset>, picture: ImageBitmap) {
    private val path =
        pathOf(
            outline.map {
                Offset(
                    (it.x - rect.left) * picture.width / rect.width,
                    (it.y - rect.top) * picture.height / rect.height,
                )
            },
            close = true,
        )

    fun DrawScope.draw(room: BakedRoom, raised: Float, tint: ColorFilter? = null) {
        translate(rect.left, rect.top) {
            scale(rect.width / room.dim.width, rect.height / room.dim.height, Offset.Zero) {
                if (raised < 1f) drawPath(path, room.dimBrush, colorFilter = tint)
                if (raised > 0f) {
                    drawPath(path, room.litBrush, alpha = raised, colorFilter = tint)
                }
            }
        }
    }
}

// The glass's outline on its own plane: open at the hinge, round at the two corners below.
private fun glassOutline(
    layout: GhostLayout,
    theta: Float,
    inset: Float = 0f,
    lower: Float = 0f,
): List<Offset> {
    val half = layout.glassHalfWidth(theta) - inset
    val bottom = layout.glassDepth(theta) - inset + lower
    val radius = CornerRadius - inset
    val middle = layout.width / 2
    fun corner(x: Float, from: Float): List<Offset> =
        List(7) {
            val angle = from + it / 6f * (PI / 2).toFloat()
            Offset(x + radius * cos(angle), bottom - radius + radius * sin(angle))
        }
    // Down the left side, along the bottom and up the right.
    return listOf(Offset(middle - half, lower)) +
        corner(middle - half + radius, (PI / 2).toFloat()).asReversed() +
        corner(middle + half - radius, 0f).asReversed() +
        Offset(middle + half, lower)
}

private fun pathOf(points: List<Offset>, close: Boolean): Path =
    Path().apply {
        points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
        if (close) close()
    }

private fun project(h: FloatArray, at: Offset): Offset {
    val w = h[6] * at.x + h[7] * at.y + h[8]
    return Offset(
        (h[0] * at.x + h[1] * at.y + h[2]) / w,
        (h[3] * at.x + h[4] * at.y + h[5]) / w,
    )
}

// The outline as a clip takes it, with eight edges, on the glass's own plane.
internal fun clipOutline(layout: GhostLayout, theta: Float): List<Offset> {
    val half = layout.glassHalfWidth(theta)
    val bottom = layout.glassDepth(theta)
    val r = CornerRadius
    val middle = layout.width / 2
    fun corner(side: Float): List<Offset> {
        val x = middle + side * (half - r)
        val y = bottom - r
        return listOf(
            Offset(x + side * r, y + r * CutFoot),
            Offset(x + side * r * CutShoulder, y + r * CutShoulder),
            Offset(x + side * r * CutFoot, y + r),
        )
    }
    return listOf(Offset(middle - half, 0f)) +
        corner(-1f) +
        corner(1f).asReversed() +
        Offset(middle + half, 0f)
}

// The strip down the left side of the glass, as far as [lowest]: the outline's own points down to
// there, and a straight inner edge.
private fun leftStrip(outline: List<Offset>, lowest: Float, width: Float): List<Offset> {
    val below = outline.indexOfFirst { it.y >= lowest }
    val above = outline[below - 1]
    val under = outline[below]
    val cut = above + (under - above) * ((lowest - above.y) / (under.y - above.y))
    val inner = outline.first().x + width
    return outline.take(below) + cut + Offset(inner, lowest) + Offset(inner, 0f)
}

// How far inside its outline the glass is sure to cover what is behind: clear of the round corners
// and of every softened edge.
private const val Covered = 5f

// The room beside what the glass will paint over, down to [foot]: a row of pixels, so no seam shows
// against the room under it. They reach no further than the room picture, or its edge would smear.
private class RoomAround(val sides: List<RoomFill>, val foot: Float)

private fun roomAround(
    layout: GhostLayout,
    theta: Float,
    picture: ImageBitmap,
    pixel: Float,
): RoomAround {
    val w = layout.width
    val h = layout.height
    val side = w / 2 - layout.glassHalfWidth(theta) + Covered
    val low =
        project(
            layout.hingeHomography(theta),
            Offset(side, layout.glassDepth(theta) - Covered),
        )
    val room = roomRect(layout)
    val left = max(-2f, room.left)
    val right = min(w + 2f, room.right)
    val top = max(0f, room.top)
    val foot = floor(min(low.y, min(h, room.bottom)) / pixel) * pixel
    val across = side + (low.x - side) * foot / low.y
    val head = side + (low.x - side) * top / low.y
    fun piece(a: Offset, b: Offset, c: Offset, d: Offset) =
        RoomFill(room, listOf(a, b, c, d), picture)
    return RoomAround(
        listOf(
            piece(Offset(left, top), Offset(head, top), Offset(across, foot), Offset(left, foot)),
            piece(
                Offset(w - head, top),
                Offset(right, top),
                Offset(right, foot),
                Offset(w - across, foot),
            ),
        ),
        foot,
    )
}

// Everything of the glass that only its angle shapes.
internal class GlassShapes(layout: GhostLayout, theta: Float, picture: ImageBitmap, pixel: Float) {
    private val h = layout.hingeHomography(theta)
    private val outline = glassOutline(layout, theta)
    private val face = outline.map { project(h, it) }

    val on = smoothStep(.02f, .16f, theta)
    val plane = projectionMatrix(h)
    val screen = pathOf(face, close = true)
    val clip = pathOf(clipOutline(layout, theta).map { project(h, it) }, close = true)

    // The glass's own green, on the room as it is seen through it.
    val tint = ColorFilter.tint(colour { mix(1f, GlassTint[it].pow(.55f), on) }, BlendMode.Modulate)
    private val beside = roomAround(layout, theta, picture, pixel)
    val around = beside.sides
    val foot = beside.foot

    private val drop = 2.6f * sin(theta) * on
    val body = RoomFill(roomRect(layout).translate(Offset(0f, drop)), face, picture)

    // Down each side the slab shows the room a little further off, so lines break there.
    val sides: List<RoomFill> =
        leftStrip(outline, layout.glassDepth(theta) - 9, 9f).let { left ->
            listOf(-1f, 1f).map { side ->
                val points = left.map { if (side < 0) it else Offset(layout.width - it.x, it.y) }
                val shift = Offset(-side * 3.5f, drop - 3.5f) * on
                RoomFill(roomRect(layout).translate(shift), points.map { project(h, it) }, picture)
            }
        }
}

private fun DrawScope.drawGlassBody(room: BakedRoom, shapes: GlassShapes, scene: GhostScene) {
    val raised = raisedBy(scene)
    with(shapes.body) { draw(room, raised, shapes.tint) }
    for (side in shapes.sides) with(side) { draw(room, raised, shapes.tint) }
}

private fun DrawScope.drawReflection(
    pictures: SimplePictures,
    tiles: SimpleTiles,
    layout: GhostLayout,
    scene: GhostScene,
    shapes: GlassShapes,
    dark: Boolean,
) {
    val on = shapes.on
    val backdrop = if (dark) BackdropDark else BackdropLight
    drawPath(
        shapes.screen,
        colour { c ->
            ToneTable.of(mix(backdrop[0][c], BackdropInDark, scene.backdrop) * scene.ghost) *
                WashGain
        },
        alpha = on,
        blendMode = BlendMode.Screen,
    )
    // Faded over the last of the lift, when the solid chair stands where it was.
    val showing = 1 - smoothStep(.9f, 1f, scene.solid)
    if (showing <= 0f) return
    val rect = layout.spriteRect(scene.place)
    val first = (.8f * scene.ghost).pow(GhostGamma) * GhostGain
    val second = (.2f * scene.ghost).pow(GhostGamma) * GhostGain * SecondFace
    clipPath(shapes.clip) {
        withTransform({ transform(tiles.reflected(layout, scene.psi)) }) {
            studioChair(pictures, scene, rect, first * showing * on, BlendMode.Screen)
            studioChair(
                pictures,
                scene,
                rect.translate(-2.2f, 3.6f),
                second * showing * on,
                BlendMode.Screen,
            )
        }
    }
}

// Two soft bands of glare across the glass, on its own plane, screened into one gradient here so
// that the pane is filled once.
private fun streakBrush(layout: GhostLayout, theta: Float, light: Float, on: Float): Brush {
    val strength = on * (1 - .92f * light)
    // Along the streaks' normal, in heights of the hero.
    val normal = Offset(.8f, .45f)
    val step = normal * (layout.height / (normal.x * normal.x + normal.y * normal.y))
    val origin = Offset(layout.width / 2, 0f)
    // Where a band's stops stand along the normal, and their colours.
    fun streak(centre: Float, spread: Float, amount: Float): Pair<FloatArray, List<Color>> {
        val stops = FloatArray(9) { centre + (it / 8f - .5f) * 5 * spread }
        val colours =
            List(9) { i ->
                val away = (i / 8f - .5f) * 5
                val glow = if (i == 0 || i == 8) 0f else exp(-away * away)
                colour { ToneTable.of(Glint[it] * amount * strength * glow) * .5f }
            }
        return stops to colours
    }
    val (broad, broadColours) = streak(mix(-.75f, .30f, theta / .785f), .16f, .030f)
    val (thin, thinColours) = streak(mix(-.55f, .47f, theta / .785f), .05f, .022f)
    val stops = (broad.asList() + thin.asList()).sorted()
    val first = stops.first()
    val span = stops.last() - first
    return Brush.linearGradient(
        colorStops =
            Array(stops.size) {
                val under = along(broad, broadColours, stops[it])
                val over = along(thin, thinColours, stops[it])
                (stops[it] - first) / span to
                    Color(
                        1 - (1 - under.red) * (1 - over.red),
                        1 - (1 - under.green) * (1 - over.green),
                        1 - (1 - under.blue) * (1 - over.blue),
                    )
            },
        start = origin + step * first,
        end = origin + step * stops.last(),
    )
}

// The colour [at] a place along a line of colours that stand at [stops].
private fun along(stops: FloatArray, colours: List<Color>, at: Float): Color {
    var i = 0
    while (i < stops.size - 2 && at > stops[i + 1]) i++
    val span = stops[i + 1] - stops[i]
    val t = if (span > 0f) ((at - stops[i]) / span).coerceIn(0f, 1f) else 1f
    // In sRGB, as a gradient runs: Compose's own lerp of two colours does not.
    val from = colours[i]
    val to = colours[i + 1]
    return Color(
        mix(from.red, to.red, t),
        mix(from.green, to.green, t),
        mix(from.blue, to.blue, t),
        mix(from.alpha, to.alpha, t),
    )
}

// Where the ray from the origin at [angle] crosses a line that turns one way round it.
private fun onRay(line: List<Offset>, angle: Float): Offset {
    val ray = Offset(cos(angle), sin(angle))
    fun cross(at: Offset) = ray.x * at.y - ray.y * at.x
    var i = 1
    while (i < line.lastIndex && atan2(line[i].y, line[i].x) < angle) i++
    val from = line[i - 1]
    val step = line[i] - from
    return from + step * (-cross(from) / cross(step)).coerceIn(0f, 1f)
}

// Each point's unit normal, to the right of the line's way.
private fun normalsOf(line: List<Offset>): List<Offset> =
    List(line.size) { i ->
        val travel = line[minOf(i + 1, line.lastIndex)] - line[maxOf(i - 1, 0)]
        Offset(-travel.y, travel.x) / travel.getDistance()
    }

// A band between two lines of as many points on the glass's plane, drawn as triangles with soft
// long edges: under the glass's lean a path would be worked out a pixel at a time, and pieces
// drawn one by one would show their seams. [to] lies to the right of [from], seen on the screen
// with y down, going along it; [pixel] is one, in dp.
private fun softBand(
    h: FloatArray,
    from: List<Offset>,
    to: List<Offset>,
    pixel: Float,
    colour: (Offset) -> Color,
): Vertices {
    val near = from.map { project(h, it) }
    val far = to.map { project(h, it) }
    val nearNormals = normalsOf(near)
    val farNormals = normalsOf(far)
    val points = ArrayList<Offset>(near.size * 4)
    val colours = ArrayList<Color>(near.size * 4)
    for (i in near.indices) {
        val gap = far[i] - near[i]
        val thick = gap.x * farNormals[i].x + gap.y * farNormals[i].y
        // Thinner than a pixel, it is drawn fainter instead.
        val whole = thick >= pixel
        val middle = near[i] + gap / 2f
        val soft = if (whole) pixel / 2 else pixel
        val nearEdge = if (whole) near[i] else middle
        val farEdge = if (whole) far[i] else middle
        val core = if (whole) pixel / 2 else 0f
        val strength = (thick / pixel).coerceIn(0f, 1f)
        val start = colour(from[i])
        val end = colour(to[i])
        points += nearEdge - nearNormals[i] * soft
        points += nearEdge + nearNormals[i] * core
        points += farEdge - farNormals[i] * core
        points += farEdge + farNormals[i] * soft
        colours += start.copy(alpha = 0f)
        colours += start.copy(alpha = start.alpha * strength)
        colours += end.copy(alpha = end.alpha * strength)
        colours += end.copy(alpha = 0f)
    }
    val indices = buildList {
        for (i in 0 until near.lastIndex) {
            for (lane in 0 until 3) {
                val a = 4 * i + lane
                val b = a + 4
                addAll(listOf(a, a + 1, b + 1, a, b + 1, b))
            }
        }
    }
    return Vertices(VertexMode.Triangles, points, points, colours, indices)
}

// The bright ground edge and the slab's thickness.
internal class GlassEdges(layout: GhostLayout, theta: Float, light: Float, pixel: Float) {
    private val h = layout.hingeHomography(theta)
    private val on = smoothStep(.02f, .16f, theta)
    private val depth = layout.glassDepth(theta)
    private val half = layout.glassHalfWidth(theta)
    private val left = layout.width / 2 - half

    val line: Vertices = groundEdge(layout, theta, light, pixel)
    val slab: Vertices = thickness(layout, theta, light, pixel)

    // Brighter along the bottom. It runs 2.2 dp inside the outline, 2.5 dp wide.
    private fun groundEdge(
        layout: GhostLayout,
        theta: Float,
        light: Float,
        pixel: Float,
    ): Vertices {
        val downs = floatArrayOf(0f, depth - 40, depth - 28, depth - 16, depth - 4, depth)
        val shades = downs.map { down ->
            val bright = mix(.16f, .40f, smoothStep(depth - 40, depth - 4, down))
            colour { GroundEdge[it] * bright * on * mix(1f, .42f, light) * 1.3f }
        }
        // The long sides take a point wherever the colour turns.
        fun line(inset: Float): List<Offset> {
            val points = glassOutline(layout, theta, inset)
            fun side(x: Float) = listOf(depth - 40, depth - 28, depth - 16).map { Offset(x, it) }
            return listOf(points.first()) +
                side(points.first().x) +
                points.subList(1, points.lastIndex) +
                side(points.last().x).asReversed() +
                points.last()
        }
        return softBand(h, line(3.45f), line(.95f), pixel) { along(downs, shades, it.y) }
    }

    // Seen from below: what the outline covers when moved down, outside the outline itself. Both
    // lines are cut along the same rays from a corner's middle, so the band has no folds where
    // it thins away up the sides.
    private fun thickness(
        layout: GhostLayout,
        theta: Float,
        light: Float,
        pixel: Float,
    ): Vertices {
        val stops = FloatArray(13) { left + it / 12f * 2 * half }
        val alpha = on * mix(.86f, .62f, light)
        val shades =
            List(stops.size) { i ->
                val gx = (i / 12f - .5f) * 2 * half
                val shine = .5f + .5f * sin(gx * .018f + theta * 5)
                colour { c ->
                        val glow = .34f + .5f * shine * shine * shine
                        ToneTable.of((EdgeBody[c] + EdgeLight[c] * glow) * mix(.8f, .62f, light))
                    }
                    .copy(alpha = alpha)
            }
        val drop = 8 * sin(theta)
        val r = CornerRadius
        // The right corner as glassOutline has it, round its own middle, and the same moved down,
        // with the bit of straight side that brings into view.
        val corner =
            List(7) {
                val angle = it / 6f * (PI / 2).toFloat()
                Offset(r * cos(angle), r * sin(angle))
            }
        val lowered = listOf(corner.first()) + corner.map { it + Offset(0f, drop) }
        val rays =
            (corner + lowered)
                .map { atan2(it.y, it.x).coerceAtMost((PI / 2).toFloat()) }
                .sorted()
                .fold(listOf<Float>()) { kept, next ->
                    if (kept.isNotEmpty() && next - kept.last() < .01f) kept else kept + next
                }
        val face = rays.map { onRay(corner, it) }
        val under = rays.map { onRay(lowered, it) }
        fun placed(line: List<Offset>, side: Float): List<Offset> = line.map {
            Offset(layout.width / 2 + side * (half - r + it.x), depth - r + it.y)
        }
        val from = placed(face, -1f)
        val to = placed(under, -1f)
        // A point wherever the colour turns along the bottom.
        val bottom = stops.filter { it > from.last().x && it < layout.width - from.last().x }
        return softBand(
            h,
            from + bottom.map { Offset(it, depth) } + placed(face, 1f).asReversed(),
            to + bottom.map { Offset(it, depth + drop) } + placed(under, 1f).asReversed(),
            pixel,
        ) {
            along(stops, shades, it.x)
        }
    }
}

private fun DrawScope.drawGlassEdges(
    tiles: SimpleTiles,
    layout: GhostLayout,
    scene: GhostScene,
    shapes: GlassShapes,
    pixel: Float,
) {
    val theta = scene.theta
    val glare = tiles.streaks(layout, theta, scene.light, shapes.on)
    val half = layout.glassHalfWidth(theta)
    clipPath(shapes.clip) {
        withTransform({ transform(shapes.plane) }) {
            drawRect(
                glare,
                topLeft = Offset(layout.width / 2 - half, 0f),
                size = Size(2 * half, layout.glassDepth(theta)),
                blendMode = BlendMode.Screen,
            )
        }
    }
    val edges = tiles.edges(layout, theta, scene.light, pixel)
    drawIntoCanvas {
        it.drawVertices(edges.line, BlendMode.Modulate, LinePaint)
        it.drawVertices(edges.slab, BlendMode.Modulate, SlabPaint)
    }
}

// The dark under the header, and the soft shade under the photo while it hangs in front.
internal class Shades(val top: Brush?, val hung: Brush?, val hungFrom: Float)

private fun shadesOf(layout: GhostLayout, phi: Float): Shades {
    fun black(shade: Float) = Color.Black.copy(alpha = 1 - (1 - shade).pow(.62f))
    val dark = .62f * smoothStep(.3f, 1.3f, phi)
    val downs = floatArrayOf(0f, 18f, 43f, 68f, 93f, 118f)
    val top =
        if (dark > 0f) {
            Brush.verticalGradient(
                colorStops =
                    Array(downs.size) {
                        downs[it] / 118f to black(dark * (1 - smoothStep(18f, 118f, downs[it])))
                    },
                startY = 0f,
                endY = 118f,
            )
        } else null
    val hung = .42f * smoothStep(0f, .06f, phi)
    val h = layout.hingeHomography(phi)
    val hangs = floatArrayOf(0f, 12f, 28f, 50f, 90f, 160f)
    val at = hangs.map { project(h, Offset(layout.width / 2, layout.height + it)).y }
    val from = at.first()
    val to = at.last()
    if (hung <= 0f || from >= layout.height || to <= from + 1) return Shades(top, null, 0f)
    val below =
        Brush.verticalGradient(
            colorStops =
                Array(hangs.size) {
                    (at[it] - from) / (to - from) to black(hung * exp(-hangs[it] / 46))
                },
            startY = from,
            endY = to,
        )
    return Shades(top, below, from)
}

private fun DrawScope.drawShades(tiles: SimpleTiles, layout: GhostLayout, scene: GhostScene) {
    val shades = tiles.shades(layout, scene.phi)
    shades.top?.let { drawRect(it, size = Size(layout.width, 118f)) }
    shades.hung?.let {
        drawRect(
            it,
            topLeft = Offset(0f, shades.hungFrom),
            size = Size(layout.width, layout.height - shades.hungFrom),
        )
    }
}

private fun DrawScope.drawRoomSide(
    room: BakedRoom,
    pictures: SimplePictures,
    tiles: SimpleTiles,
    layout: GhostLayout,
    scene: GhostScene,
    dark: Boolean,
    pixel: Size,
) {
    val glass = tiles.glass(layout, scene.theta, room.dim, pixel.height).takeIf { it.on > 0f }
    drawRoom(room, layout, scene, glass)
    glass?.let { drawGlassBody(room, it, scene) }
    if (scene.solid > 0f) {
        tiles.floorShadow(layout, scene)?.let { (tile, rect) ->
            picture(tile, rect, blendMode = BlendMode.Multiply)
        }
    }
    glass?.let { drawReflection(pictures, tiles, layout, scene, it, dark) }
    drawSimpleChair(pictures, layout, scene, pixel.width)
    glass?.let { drawGlassEdges(tiles, layout, scene, it, pixel.width) }
    drawShades(tiles, layout, scene)
}

/** The whole hero; with no pictures baked yet, only the photo's own backdrop. */
internal fun DrawScope.drawGhostSimple(
    pictures: SimplePictures,
    tiles: SimpleTiles,
    layout: GhostLayout,
    scene: GhostScene,
    dark: Boolean,
    across: Float = density,
    down: Float = density,
) {
    scale(across, down, pivot = Offset.Zero) {
        clipRect(0f, 0f, layout.width, layout.height) {
            val room = pictures.room
            if (room != null && scene.phi >= .002f) {
                val pixel = Size(1 / across, 1 / down)
                drawRoomSide(room, pictures, tiles, layout, scene, dark, pixel)
            }
            drawPhoto(pictures, tiles, layout, scene, dark)
        }
    }
}
