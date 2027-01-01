package dev.dimvlachos.lab.core.presentation.components.waterglass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.util.lerp
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.ui.WaterGlassColors
import kotlin.coroutines.CoroutineContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

// Where the two glass pictures lie around the glass, in radii from the middle of its foot.
internal const val PictureHalfWidth = 1.05f
internal const val PictureTop = 3.77f
private const val PictureHeight = 4.02f
private const val MostPictureScale = 3f

// The table's picture, likewise, and down to the foot of the wall.
internal const val TableLeft = -2.6f
private const val TableRight = 5.9f
internal const val TableRise = .34f
internal const val TableScale = 2
private const val WallUnderCard = 26f

private const val WallRows = 64
private const val MirrorColumns = 37
private const val MirrorRows = 21
private const val Bands = 4

// Neighbours further apart than this are sampled again, nine times over.
private const val Rough = 6f / 255
private val SinLift = sin(.2f)

internal class Picture(val pixels: IntArray, val width: Int, val height: Int)

// A grid of rays through the water: where on the glass each starts, [at], where on the wall it
// ends, [sees], both in dp from the middle of the glass's foot with y upward, and the [ink] it
// shows of what it finds there, or 0 where it finds no wall.
internal class MirrorMap(
    val columns: Int,
    val rows: Int,
    val at: FloatArray,
    val sees: FloatArray,
    val ink: IntArray,
)

internal class GlassArt(
    val plan: GlassPlan,
    val colors: WaterGlassColors,
    // Pixels of [left] and [right] to a dp.
    val scale: Float,
    val left: ImageBitmap,
    val right: ImageBitmap,
    val table: ImageBitmap,
    val wall: ImageBitmap,
    val map: MirrorMap,
)

internal suspend fun bakeWaterGlass(
    plan: GlassPlan,
    stageWidth: Float,
    density: Float,
    colors: WaterGlassColors,
    light: TableLight,
    context: CoroutineContext,
): GlassArt =
    withContext(context) {
        val scale = min(density, MostPictureScale)
        val glasses = bakeGlasses(plan, stageWidth, scale, colors, light, context)
        val table = bakeTable(plan, stageWidth, colors, light, context)
        val wall = bakeWall(stageWidth, density, colors)
        GlassArt(
            plan = plan,
            colors = colors,
            scale = scale,
            left = glasses[0].image(),
            right = glasses[1].image(),
            table = table.image(),
            wall = wall.image(),
            map = bakeMirror(plan, colors),
        )
    }

// Copied into a bitmap of Compose's own, which is premultiplied: Skia filters the straight one
// before it premultiplies, and that darkens the outline.
internal fun Picture.image(): ImageBitmap {
    val image = ImageBitmap(width, height)
    Canvas(image).drawImage(imageBitmapOf(pixels, width, height), Offset.Zero, Paint())
    image.freeze()
    return image
}

// The glass standing on the left and standing on the right, which differ in the wall behind it.
internal suspend fun bakeGlasses(
    plan: GlassPlan,
    stageWidth: Float,
    scale: Float,
    colors: WaterGlassColors,
    light: TableLight,
    context: CoroutineContext,
): List<Picture> =
    withContext(context) {
        val perRadius = scale * plan.radius
        val width = ceil(2 * PictureHalfWidth * perRadius).toInt()
        val height = ceil(PictureHeight * perRadius).toInt()
        val stands = floatArrayOf(plan.first, plan.first + plan.travel)
        val colours = Array(2) { FloatArray(width * height * 3) }
        val coverage = FloatArray(width * height)
        // A still glass is the same left and right, so each ray serves a pixel and its mirror.
        val half = (width + 1) / 2

        suspend fun pass(samples: Int, wanted: BooleanArray?) = coroutineScope {
            List(Bands) { band ->
                    async {
                        val shading = Shading(plan, stageWidth, colors, light)
                        val tracer = Tracer()
                        val ray = EyeRay()
                        val out = FloatArray(3)
                        val sum = FloatArray(12)
                        var y = band
                        while (y < height) {
                            ensureActive()
                            for (x in 0 until half) {
                                val pixel = y * width + x
                                val mirror = y * width + width - 1 - x
                                if (wanted != null && !wanted[pixel] && !wanted[mirror]) continue
                                sum.fill(0f)
                                var covered = 0
                                for (j in 0 until samples) {
                                    for (i in 0 until samples) {
                                        val px = x + (i + .5f) / samples - width / 2f
                                        val py = y + (j + .5f) / samples
                                        tracer.eye(px / perRadius, PictureTop - py / perRadius, ray)
                                        if (!ray.hit) continue
                                        covered++
                                        for (side in 0 until 2) {
                                            for (stand in 0 until 2) {
                                                shading.glass(ray, side == 1, stands[stand], out)
                                                val at = (side * 2 + stand) * 3
                                                for (c in 0 until 3) sum[at + c] += out[c]
                                            }
                                        }
                                    }
                                }
                                for (side in 0 until 2) {
                                    val to = if (side == 0) pixel else mirror
                                    coverage[to] = covered / (samples * samples).toFloat()
                                    for (stand in 0 until 2) {
                                        val at = (side * 2 + stand) * 3
                                        for (c in 0 until 3) {
                                            colours[stand][to * 3 + c] =
                                                if (covered == 0) 0f else sum[at + c] / covered
                                        }
                                    }
                                }
                            }
                            y += Bands
                        }
                    }
                }
                .awaitAll()
        }

        pass(1, null)
        pass(3, rough(colours, coverage, width, height))

        colours.map { colour ->
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                for (x in 0 until width) {
                    val at = y * width + x
                    val alpha = (coverage[at] * 255).roundToInt()
                    if (alpha == 0) continue
                    pixels[at] =
                        argb(
                            alpha,
                            dithered(colour[at * 3], x, y),
                            dithered(colour[at * 3 + 1], x, y),
                            dithered(colour[at * 3 + 2], x, y),
                        )
                }
            }
            Picture(pixels.also { bleed(it, width, height) }, width, height)
        }
    }

private fun rough(
    colours: Array<FloatArray>,
    coverage: FloatArray,
    width: Int,
    height: Int,
): BooleanArray {
    val wanted = BooleanArray(width * height)
    fun differ(a: Int, b: Int): Boolean {
        if (coverage[a] != coverage[b]) return true
        return colours.any { colour ->
            (0 until 3).any { abs(colour[a * 3 + it] - colour[b * 3 + it]) > Rough }
        }
    }
    for (y in 0 until height) {
        for (x in 0 until width) {
            val at = y * width + x
            if (x + 1 < width && differ(at, at + 1)) {
                wanted[at] = true
                wanted[at + 1] = true
            }
            if (y + 1 < height && differ(at, at + width)) {
                wanted[at] = true
                wanted[at + width] = true
            }
        }
    }
    return wanted
}

// The light and shadow the glass lays on the table, as what has to be laid over the plain wall.
internal suspend fun bakeTable(
    plan: GlassPlan,
    stageWidth: Float,
    colors: WaterGlassColors,
    light: TableLight,
    context: CoroutineContext,
): Picture =
    withContext(context) {
        val radius = plan.radius
        val width = ceil((TableRight - TableLeft) * radius * TableScale).toInt()
        val below = plan.cardTop + WallUnderCard - plan.foot + TableRise * radius
        val height = ceil(below * TableScale).toInt()
        val pixels = IntArray(width * height)
        coroutineScope {
            List(Bands) { band ->
                    async {
                        val shading = Shading(plan, stageWidth, colors, light)
                        val lit = FloatArray(3)
                        val plain = FloatArray(3)
                        val middle = stageWidth * .5f
                        var y = band
                        while (y < height) {
                            ensureActive()
                            val up = TableRise * radius - (y + .5f) / TableScale
                            shading.wall(middle, up, 0f, flat = true, plain)
                            for (c in 0 until 3) plain[c] = toned(plain[c])
                            val fadeDown = smooth(0f, .25f, y / TableScale.toFloat() / radius)
                            for (x in 0 until width) {
                                val across = TableLeft * radius + (x + .5f) / TableScale
                                shading.wall(middle, up, middle - across, flat = false, lit)
                                var share = 0f
                                for (c in 0 until 3) {
                                    lit[c] = toned(lit[c])
                                    val needs =
                                        if (lit[c] < plain[c]) 1 - lit[c] / plain[c]
                                        else (lit[c] - plain[c]) / (1 - plain[c])
                                    share = max(share, needs)
                                }
                                share = share.coerceAtMost(1f)
                                val fade =
                                    fadeDown * smooth(0f, .5f, x / TableScale.toFloat() / radius)
                                val alpha = dithered(share * fade, x, y)
                                var colour = 0
                                if (share > .001f) {
                                    for (c in 0 until 3) {
                                        val over =
                                            ((lit[c] - plain[c] * (1 - share)) / share).coerceIn(
                                                0f,
                                                1f,
                                            )
                                        colour = colour or (dithered(over, x, y) shl (16 - 8 * c))
                                    }
                                }
                                pixels[y * width + x] = (alpha shl 24) or colour
                            }
                            y += Bands
                        }
                    }
                }
                .awaitAll()
        }
        bleed(pixels, width, height)
        Picture(pixels, width, height)
    }

// The wall behind the glass, its shallow gradient and noise rounded together, to be repeated
// downward pixel for pixel.
internal fun bakeWall(stageWidth: Float, density: Float, colors: WaterGlassColors): Picture {
    val width = ceil(stageWidth * density).toInt()
    val pixels = IntArray(width * WallRows)
    for (x in 0 until width) {
        val colour = wallColour(colors, (x + .5f) / width)
        for (y in 0 until WallRows) {
            pixels[y * width + x] =
                argb(
                    255,
                    dithered(colour[0], x, y),
                    dithered(colour[1], x, y),
                    dithered(colour[2], x, y),
                )
        }
    }
    return Picture(pixels, width, WallRows)
}

internal fun wallColour(colors: WaterGlassColors, across: Float): FloatArray {
    val page = linear(colors.app)
    val shade = wallShade(across, colors.dark)
    return FloatArray(3) {
        val sunned = if (colors.dark) 1f else .54f + .46f * SunWarmth[it]
        toned(page[it] * shade * sunned)
    }
}

private val SunWarmth = floatArrayOf(1.02f, 1f, .96f)
private val DuskCool = floatArrayOf(.9f, 1f, 1.05f)

private fun wallShade(across: Float, dark: Boolean): Float {
    val t = smooth(0f, 1f, across)
    return if (dark) 1.18f - .4f * t else 1.07f - .16f * t
}

internal fun bakeMirror(plan: GlassPlan, colors: WaterGlassColors): MirrorMap {
    val tracer = Tracer()
    val ray = EyeRay()
    val room = Room(colors)
    val ink = linear(colors.ink)
    val reflected = FloatArray(3)
    val limb = FloatArray(3)
    val count = MirrorColumns * MirrorRows
    val at = FloatArray(count * 2)
    val sees = FloatArray(count * 2)
    val inks = IntArray(count)
    val radius = plan.radius
    val top = (plan.foot - plan.sheetTop + 4) / radius
    val bottom = (plan.foot - plan.sheetTop - plan.sheetHeight - 4) / radius
    for (j in 0 until MirrorRows) {
        val y = lerp(top, bottom, j / (MirrorRows - 1f))
        val half = glassRadius(y * cos(.2f)) - .01f
        for (i in 0 until MirrorColumns) {
            val x = -half * cos(PI.toFloat() * i / (MirrorColumns - 1))
            val n = j * MirrorColumns + i
            at[n * 2] = x * radius
            at[n * 2 + 1] = y * radius
            tracer.eye(x, y, ray)
            if (!ray.hit || ray.floor) continue
            val shows = wallShows(ray.ahead, colors.dark)
            if (shows == 0f) continue
            sees[n * 2] = ray.wallX * radius
            sees[n * 2 + 1] = ray.wallY * radius
            room.reflected(ray, false, reflected)
            room.limb(ray.dx, ray.dy, ray.dz, limb)
            var colour = 0xFF shl 24
            for (c in 0 until 3) {
                val seen = reflected[c] + ray.through[c] * lerp(limb[c], ink[c], shows)
                colour = colour or ((toned(seen) * 255).roundToInt() shl (16 - 8 * c))
            }
            inks[n] = colour
        }
    }
    return MirrorMap(MirrorColumns, MirrorRows, at, sees, inks)
}

private fun wallShows(ahead: Float, dark: Boolean): Float =
    if (ahead <= .3f) 0f else smooth(if (dark) .7f else .62f, if (dark) .9f else .86f, ahead)

// The colour of the wall, and of a ray through the glass. One to a thread.
private class Shading(
    private val plan: GlassPlan,
    private val stageWidth: Float,
    private val colors: WaterGlassColors,
    private val light: TableLight,
) {
    private val page = linear(colors.app)
    private val room = Room(colors)
    private val sun = FloatArray(3)
    private val back = FloatArray(3)
    private val behind = FloatArray(3)
    private val reflected = FloatArray(3)

    // [x] is from the stage's left edge and [up] from the glass's foot, in dp, and [stands] is
    // where the glass is. A [flat] wall has no glass before it.
    fun wall(x: Float, up: Float, stands: Float, flat: Boolean, out: FloatArray) {
        val shade = wallShade(x / stageWidth, colors.dark)
        val fx = (x - stands) / plan.radius
        val fy = up / plan.radius / SinLift
        var shadow = 1f
        if (flat) {
            sun.fill(1f)
        } else {
            light.at(fx, fy, sun)
            val off = max(hypot(fx, fy) - .83f, 0f)
            shadow =
                1 -
                    .55f * exp(-off * 9) * smooth(1.4f, 0f, fy) -
                    .16f * exp(-off * 2.2f) * smooth(1.4f, -.2f, fy)
        }
        for (c in 0 until 3) {
            val sunned =
                if (colors.dark) {
                    .5f + .5f * min(sun[c], 1f) + 4.2f * max(sun[c] - 1, 0f) * DuskCool[c]
                } else {
                    .54f + .46f * sun[c] * SunWarmth[c]
                }
            out[c] = page[c] * shade * shadow * sunned
        }
    }

    fun glass(ray: EyeRay, mirrored: Boolean, stands: Float, out: FloatArray) {
        val side = if (mirrored) -1f else 1f
        room.reflected(ray, mirrored, reflected)
        if (ray.floor) {
            light.at(side * ray.floorX * .97f, ray.floorZ * .97f, sun)
            val dusk = if (colors.dark) 1.3f else 1f
            for (c in 0 until 3) back[c] = page[c] * (.3f + .34f * sun[c]) * dusk
        } else {
            room.limb(side * ray.dx, ray.dy, ray.dz, back)
            val shows = wallShows(ray.ahead, colors.dark)
            if (shows > 0f) {
                val x = (side * ray.wallX * plan.radius + stands).coerceIn(0f, stageWidth)
                wall(x, ray.wallY * plan.radius, stands, flat = false, behind)
                for (c in 0 until 3) back[c] = lerp(back[c], behind[c], shows)
            }
        }
        for (c in 0 until 3) out[c] = toned(reflected[c] + ray.through[c] * back[c])
    }
}

// Bright light rolls off instead of clipping, then the screen's gamma.
private fun toned(linear: Float): Float {
    val rolled = if (linear > .72f) .72f + .28f * (1 - exp(-(linear - .72f) / .28f)) else linear
    return max(rolled, 0f).pow(1 / 2.2f)
}

// [value] in 0..1 as one of 256 levels, with up to half a level of noise so that slow gradients
// show no bands.
internal fun dithered(value: Float, x: Int, y: Int): Int {
    val inner = .06711056f * (x + .5f) + .00583715f * (y + .5f)
    val outer = 52.982918f * (inner - floor(inner))
    val noise = outer - floor(outer) - .5f
    return (value * 255 + noise).roundToInt().coerceIn(0, 255)
}

private fun argb(alpha: Int, red: Int, green: Int, blue: Int) =
    (alpha shl 24) or (red shl 16) or (green shl 8) or blue

// A clear pixel by the outline takes its neighbour's colour, so that filtering between the two
// brings in no dark.
private fun bleed(pixels: IntArray, width: Int, height: Int) {
    for (y in 0 until height) {
        for (x in 0 until width) {
            val at = y * width + x
            if (pixels[at] ushr 24 != 0) continue
            var nearest = Int.MAX_VALUE
            for (dy in -2..2) {
                for (dx in -2..2) {
                    val far = dx * dx + dy * dy
                    val nx = x + dx
                    val ny = y + dy
                    if (far >= nearest || nx !in 0 until width || ny !in 0 until height) continue
                    val other = pixels[ny * width + nx]
                    if (other ushr 24 == 0) continue
                    nearest = far
                    pixels[at] = other and 0xFFFFFF
                }
            }
        }
    }
}
