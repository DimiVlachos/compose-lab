package dev.dimvlachos.lab.core.presentation.components.sinkplug

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import co.touchlab.kermit.Logger
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.ui.SinkPlugColors
import kotlin.jvm.JvmField
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.time.TimeSource
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

// The margins of the basin's picture round the field, for the shadow.
internal const val BasinLeft = 16f
internal const val BasinTop = 14f
internal const val BasinBottom = 22f

internal const val PlugPicture = 32f
internal const val BeadPicture = 3f
internal const val RimPicture = 32f
internal const val ShadowPicture = 40f
internal const val WhirlPicture = 60f

// The light patterns repeat after these many dp, so they can drift for ever.
internal const val LightPeriodA = 88f
internal const val LightPeriodB = 131f

private const val FinestBake = 3f
private const val DrainReach = 16.4f

private const val LightX = -.470f
private const val LightY = -.596f
private const val LightZ = .651f

private val Flat = hypot(LightX, LightY)
private val TowardsX = LightX / Flat
private val TowardsY = LightY / Flat

internal class SinkPlugWater(
    val basin: ImageBitmap,
    val lightA: ImageBitmap,
    val lightB: ImageBitmap,
    val whirl: ImageBitmap,
)

// Everything that is painted once: [scale] pixels to the dp, except the light patterns, which are
// soft enough at one. [water] is null where a shader draws it.
internal class SinkPlugPictures(
    val width: Float,
    val scale: Float,
    val basin: ImageBitmap,
    val plug: ImageBitmap,
    val bead: ImageBitmap,
    val rim: ImageBitmap,
    val shadowSeated: ImageBitmap,
    val shadowLifted: ImageBitmap,
    val water: SinkPlugWater?,
)

internal fun bakeSinkPlug(
    width: Float,
    density: Float,
    colors: SinkPlugColors,
    shaders: Boolean = false,
): SinkPlugPictures {
    val baking = Baking(width, density, colors, shaders)
    baking.basin(0, baking.rows)
    val water =
        if (shaders) {
            null
        } else {
            val under = IntArray(baking.size)
            baking.water(under, 0, baking.rows)
            SinkPlugWater(baking.image(under), baking.lightA(), baking.lightB(), baking.whirl())
        }
    return baking.finish(
        plug = baking.plug(),
        bead = baking.bead(),
        rim = baking.rim(),
        shadowSeated = baking.shadow(0f),
        shadowLifted = baking.shadow(1f),
        water = water,
    )
}

// The same, worked out several at once: call it on a dispatcher with threads to spare.
internal suspend fun bakeSinkPlugInFour(
    width: Float,
    density: Float,
    colors: SinkPlugColors,
    shaders: Boolean = false,
): SinkPlugPictures = coroutineScope {
    val baking = Baking(width, density, colors, shaders)
    val plug = async { baking.plug() }
    val bead = async { baking.bead() }
    val rim = async { baking.rim() }
    val shadowSeated = async { baking.shadow(0f) }
    val shadowLifted = async { baking.shadow(1f) }
    val lights =
        if (shaders) {
            emptyList()
        } else {
            listOf(
                async { baking.lightA() },
                async { baking.lightB() },
                async { baking.whirl() },
            )
        }
    inFour(baking.rows) { from, to -> baking.basin(from, to) }
    val water =
        if (shaders) {
            null
        } else {
            val under = IntArray(baking.size)
            inFour(baking.rows) { from, to -> baking.water(under, from, to) }
            val (lightA, lightB, whirl) = lights.awaitAll()
            SinkPlugWater(baking.image(under), lightA, lightB, whirl)
        }
    baking.finish(
        plug = plug.await(),
        bead = bead.await(),
        rim = rim.await(),
        shadowSeated = shadowSeated.await(),
        shadowLifted = shadowLifted.await(),
        water = water,
    )
}

private suspend fun inFour(rows: Int, paint: (from: Int, to: Int) -> Unit) {
    coroutineScope {
        val each = (rows + 3) / 4
        (0 until 4)
            .map { part ->
                async { paint(min(part * each, rows), min((part + 1) * each, rows)) }
            }
            .awaitAll()
    }
}

private class Baking(
    private val width: Float,
    density: Float,
    private val colors: SinkPlugColors,
    private val shaders: Boolean,
) {
    private val started = TimeSource.Monotonic.markNow()
    private val geometry = SinkPlugGeometry(width)
    private val scale = min(density, FinestBake)
    private val columns = ceil((width + 2 * BasinLeft) * scale).toInt()
    val rows = ceil((BasinHeight + BasinTop + BasinBottom) * scale).toInt()
    val size = columns * rows
    private val pixels = IntArray(size)

    fun image(of: IntArray): ImageBitmap = imageBitmapOf(of, columns, rows)

    fun basin(from: Int, to: Int) {
        val porcelain = Porcelain(width, geometry.drainX, geometry.drainY, colors)
        val one = Ink()
        // The drain has the finest detail in the basin.
        val fine = (DrainReach + 1f) * (DrainReach + 1f)
        for (row in from until to) {
            val dy = (row + .5f) / scale - BasinTop - geometry.drainY
            for (column in 0 until columns) {
                val dx = (column + .5f) / scale - BasinLeft - geometry.drainX
                val grid = if (dx * dx + dy * dy < fine) 3 else 2
                pixels[row * columns + column] =
                    sampled(column, row, grid, one) { px, py, into ->
                        porcelain.at(px / scale - BasinLeft, py / scale - BasinTop, into)
                    }
            }
        }
    }

    // The basin's picture seen through the water, into [under]. Needs [basin] done first.
    fun water(under: IntArray, from: Int, to: Int) {
        val water = Rgb(colors.water)
        val pane = Rgb(colors.pane)
        val sheen = Rgb(colors.surfaceSheen)
        val darkened = 1f - .10f * if (colors.night) .90f else .30f
        for (row in from until to) {
            val y = (row + .5f) / scale - BasinTop - 24f
            for (column in 0 until columns) {
                val at = row * columns + column
                val argb = pixels[at]
                val alpha = argb ushr 24
                if (alpha == 0) continue
                var red = (argb shr 16 and 255) / 255f * water.red * darkened
                var green = (argb shr 8 and 255) / 255f * water.green * darkened
                var blue = (argb and 255) / 255f * water.blue * darkened
                val window = pane((column + .5f) / scale - BasinLeft - width * .33f, y)
                if (window > 0f) {
                    red += pane.red * window
                    green += pane.green * window
                    blue += pane.blue * window
                }
                red += (sheen.red - red) * .018f
                green += (sheen.green - green) * .018f
                blue += (sheen.blue - blue) * .018f
                under[at] = argbOf(red, green, blue, alpha / 255f)
            }
        }
    }

    fun finish(
        plug: ImageBitmap,
        bead: ImageBitmap,
        rim: ImageBitmap,
        shadowSeated: ImageBitmap,
        shadowLifted: ImageBitmap,
        water: SinkPlugWater?,
    ): SinkPlugPictures {
        val pictures =
            SinkPlugPictures(
                width = width,
                scale = scale,
                basin = image(pixels),
                plug = plug,
                bead = bead,
                rim = rim,
                shadowSeated = shadowSeated,
                shadowLifted = shadowLifted,
                water = water,
            )
        Logger.withTag("SinkPlug").i {
            "baked ${columns}x$rows in ${started.elapsedNow().inWholeMilliseconds} ms, " +
                "shader=$shaders"
        }
        return pictures
    }

    fun plug(): ImageBitmap {
        val metal = Metal(colors)
        return picture(PlugPicture, scale, 3, from = 0f, to = 12.75f) { x, y, into ->
            metal.plug(x - PlugPicture / 2, y - PlugPicture / 2, into)
        }
    }

    fun bead(): ImageBitmap {
        val metal = Metal(colors)
        val half = BeadPicture / 2
        return picture(BeadPicture, scale, 3, from = 0f, to = half) { x, y, into ->
            metal.bead(x / half - 1f, y / half - 1f, into)
        }
    }

    fun rim(): ImageBitmap {
        val color = Rgb(colors.plugRim)
        // Further than 2.5 dp from its circle the ring is too faint for a byte.
        return picture(RimPicture, scale, 2, from = 11.4f, to = 16.4f) { x, y, into ->
            val qx = x - RimPicture / 2
            val qy = y - RimPicture / 2
            val r = max(length(qx, qy), .001f)
            val off = (r - 13.9f) / .75f
            val ring = exp(-(off * off))
            val lit = .35f + .65f * max(-(qx * TowardsX + qy * TowardsY) / r, 0f)
            into.set(color)
            into.alpha *= ring * lit
        }
    }

    fun shadow(lift: Float): ImageBitmap {
        val edge = 14.5f + lift * 5f
        return picture(ShadowPicture, 2f, 2, from = 0f, to = edge) { x, y, into ->
            into.clear()
            into.alpha =
                smooth(edge, 11f - lift * 5f, length(x - ShadowPicture / 2, y - ShadowPicture / 2))
        }
    }

    fun lightA(): ImageBitmap =
        light(LightPeriodA.toInt(), .62f) { x, y -> caustic(x / 88f + .13f, y / 88f, 2f) }

    fun lightB(): ImageBitmap =
        light(LightPeriodB.toInt(), .24f) { x, y -> caustic(y / 131f + .4f, x / 131f, 3f) }

    // The pattern comes round every [period] dp both ways, so one tile of it is worked out and
    // copied.
    private inline fun light(
        period: Int,
        strength: Float,
        pattern: (Float, Float) -> Float,
    ): ImageBitmap {
        val across = ceil(width + 2 * BasinLeft + period).toInt()
        val down = ceil(BasinHeight + BasinTop + BasinBottom + period).toInt()
        val color = Rgb(colors.causticLight)
        val map = IntArray(across * down)
        for (row in 0 until down) {
            val at = row * across
            if (row >= period) {
                map.copyInto(map, at, at - period * across, at - period * across + across)
                continue
            }
            for (column in 0 until across) {
                map[at + column] =
                    if (column >= period) {
                        map[at + column - period]
                    } else {
                        val alpha = pattern(column + .5f, row + .5f) * strength
                        argbOf(color.red, color.green, color.blue, alpha)
                    }
            }
        }
        return imageBitmapOf(map, across, down)
    }

    // The water turning over the drain, with the drain open as wide as it gets, to be spun round.
    fun whirl(): ImageBitmap {
        val sheen = Rgb(colors.surfaceSheen)
        val glint = Rgb(colors.glint)
        val white = Rgb(Color.White)
        val black = Rgb(Color.Black)
        val crest = if (colors.night) sheen else white
        val hz = LightZ + 1f
        val half = sqrt(LightX * LightX + LightY * LightY + hz * hz)
        return picture(WhirlPicture, scale, 2, from = 4.4f, to = WhirlPicture / 2) { x, y, into ->
            into.clear()
            val qx = x - WhirlPicture / 2
            val qy = y - WhirlPicture / 2
            val r = max(length(qx, qy), .3f)
            if (r > 4.4f && r < WhirlPicture / 2) {
                val dirX = qx / r
                val dirY = qy / r
                val angle = atan2(qy, qx + 1e-4f)
                val funnel = 1.25f * exp(-max(r - 4f, 0f) / 8.5f)
                val spiral = cos(3f * angle + 9f * ln(r + 3f))
                val arms = spiral * exp(-r / 15f) * smooth(1f, 7f, r) * .62f
                val gx = dirX * funnel + (dirX * .9f - dirY * .38f) * arms
                val gy = dirY * funnel + (dirY * .9f + dirX * .38f) * arms
                // Without the shader nothing bends the drain under the water, so the arms are
                // drawn on it.
                val fading = exp(-max(r - 8f, 0f) / 8f)
                into.over(crest, max(spiral, 0f) * .55f * fading)
                into.over(black, max(-spiral, 0f) * .22f * fading)
                val shade = gx * TowardsX + gy * TowardsY
                into.over(if (shade > 0f) white else black, min(abs(shade) * .5f, .5f))
                val long = sqrt(gx * gx + gy * gy + 1f)
                val steep = 1f - 1f / long
                into.over(sheen, (.03f + .97f * (steep * steep * steep * steep)) * .6f)
                val sharp = smooth(.10f, .34f, length(gx, gy))
                val gleam =
                    if (sharp > 0f) {
                        max((-gx * LightX - gy * LightY + hz) / (long * half), 0f).pow(90) * sharp
                    } else {
                        0f
                    }
                into.over(glint, gleam)
                into.alpha *=
                    smooth(WhirlPicture / 2, WhirlPicture * .25f, r) * smooth(4.4f, 6.2f, r)
            }
        }
    }
}

// A colour unpacked once: reading a channel of a [Color] for every pixel is slow in a debug build.
private class Rgb(color: Color) {
    @JvmField val red = color.red
    @JvmField val green = color.green
    @JvmField val blue = color.blue
    @JvmField val alpha = color.alpha
}

// A colour being worked out, premultiplied wherever [alpha] is below 1. Its steps are inline, as a
// call for each one is slow in a debug build.
@Suppress("NOTHING_TO_INLINE")
private class Ink {
    @JvmField var red = 0f
    @JvmField var green = 0f
    @JvmField var blue = 0f
    @JvmField var alpha = 1f

    inline fun clear() {
        red = 0f
        green = 0f
        blue = 0f
        alpha = 0f
    }

    inline fun set(color: Rgb) {
        red = color.red
        green = color.green
        blue = color.blue
        alpha = color.alpha
    }

    inline fun set(other: Ink) {
        red = other.red
        green = other.green
        blue = other.blue
        alpha = other.alpha
    }

    inline fun scale(by: Float) {
        red *= by
        green *= by
        blue *= by
    }

    inline fun lift(by: Float) {
        red += by
        green += by
        blue += by
    }

    inline fun light(color: Rgb, amount: Float) {
        red += color.red * amount
        green += color.green * amount
        blue += color.blue * amount
    }

    inline fun mix(color: Rgb, t: Float) {
        red += (color.red - red) * t
        green += (color.green - green) * t
        blue += (color.blue - blue) * t
    }

    inline fun mix(other: Ink, t: Float) {
        red += (other.red - red) * t
        green += (other.green - green) * t
        blue += (other.blue - blue) * t
        alpha += (other.alpha - alpha) * t
    }

    // Lays [color] over what is there, both kept unpremultiplied.
    fun over(color: Rgb, amount: Float) {
        val both = amount + alpha * (1f - amount)
        if (both <= 0f) return
        red = (color.red * amount + red * alpha * (1f - amount)) / both
        green = (color.green * amount + green * alpha * (1f - amount)) / both
        blue = (color.blue * amount + blue * alpha * (1f - amount)) / both
        alpha = both
    }
}

@Suppress("NOTHING_TO_INLINE")
private inline fun byteOf(value: Float): Int {
    val scaled = value * 255f
    return if (scaled <= 0f) 0 else if (scaled >= 255f) 255 else (scaled + .5f).toInt()
}

@Suppress("NOTHING_TO_INLINE")
private inline fun argbOf(red: Float, green: Float, blue: Float, alpha: Float): Int =
    (byteOf(alpha) shl 24) or (byteOf(red) shl 16) or (byteOf(green) shl 8) or byteOf(blue)

// `hypot` guards against overflow at a cost these sizes never need.
@Suppress("NOTHING_TO_INLINE")
private inline fun length(x: Float, y: Float): Float = sqrt(x * x + y * y)

// One pixel as the mean of [grid] by [grid] samples, each taken in pixels from the picture's
// corner.
private inline fun sampled(
    column: Int,
    row: Int,
    grid: Int,
    one: Ink,
    sample: (Float, Float, Ink) -> Unit,
): Int {
    var red = 0f
    var green = 0f
    var blue = 0f
    var alpha = 0f
    for (j in 0 until grid) {
        for (i in 0 until grid) {
            sample(column + (i + .5f) / grid, row + (j + .5f) / grid, one)
            red += one.red * one.alpha
            green += one.green * one.alpha
            blue += one.blue * one.alpha
            alpha += one.alpha
        }
    }
    // A glow's far tail is denormal, and its reciprocal infinite.
    val by = if (alpha > 1e-4f) 1f / alpha else 1f
    return argbOf(red * by, green * by, blue * by, alpha / (grid * grid))
}

// A square picture [size] dp across of a shape that lies between [from] and [to] dp from its
// middle. [sample] is given places in dp and colours that are not premultiplied.
private inline fun picture(
    size: Float,
    scale: Float,
    grid: Int,
    from: Float,
    to: Float,
    sample: (Float, Float, Ink) -> Unit,
): ImageBitmap {
    val across = ceil(size * scale).toInt()
    val one = Ink()
    val pixels = IntArray(across * across)
    // No sample of a pixel is further than this from the pixel's middle.
    val reach = .7072f / scale
    for (row in 0 until across) {
        for (column in 0 until across) {
            val r = length((column + .5f) / scale - size / 2, (row + .5f) / scale - size / 2)
            if (r - reach >= to || r + reach <= from) continue
            pixels[row * across + column] =
                sampled(column, row, grid, one) { x, y, into ->
                    sample(x / scale, y / scale, into)
                }
        }
    }
    return imageBitmapOf(pixels, across, across)
}

// Polished metal: [nx] and [ny] are the slope of the surface, [qx] and [qy] the place on it, for
// the bend in a nearly flat mirror.
private class Metal(colors: SinkPlugColors) {
    private val warm = Rgb(colors.chromeWarm)
    private val dark = Rgb(colors.chromeDark)
    private val mid = Rgb(colors.chromeMid)
    private val high = Rgb(colors.chromeHigh)
    private val rubberTone = Rgb(colors.rubber)
    private val other = Ink()

    fun chrome(nx: Float, ny: Float, qx: Float, qy: Float, into: Ink) {
        var v = nx * TowardsX + ny * TowardsY + (qx * TowardsX + qy * TowardsY) * .16f
        val u = -nx * TowardsY + ny * TowardsX
        v += u * u * .18f
        into.set(warm)
        into.mix(dark, smooth(-.62f, -.30f, v))
        into.mix(mid, smooth(-.14f, -.02f, v))
        other.set(mid)
        other.scale(1.22f)
        into.mix(other, smooth(0f, .16f, v))
        other.set(dark)
        other.scale(1.9f)
        other.lift(.06f)
        into.mix(other, smooth(.20f, .26f, v) * (1f - smooth(.30f, .38f, v)) * .75f)
        into.mix(high, smooth(.34f, .46f, v) * (1f - smooth(.86f, 1f, v) * .35f))
    }

    private val rubber = Ink()
    private val ring = Ink()

    fun plug(qx: Float, qy: Float, into: Ink) {
        val r = length(qx, qy)
        val al = smooth(12.75f, 12.25f, r)
        if (al <= 0f) {
            into.clear()
            return
        }
        val dirX = qx / max(r, .01f)
        val dirY = qy / max(r, .01f)
        val sheen =
            .34f *
                cube(max(dirX * TowardsX + dirY * TowardsY, 0f)) *
                smooth(1.3f, .3f, abs(r - 12f))
        rubber.set(rubberTone)
        rubber.lift(sheen)
        val bevel = smooth(8.1f, 8.7f, r) * (1f - smooth(11f, 11.5f, r))
        val dish = if (r <= 9f) 1f - bevel else 0f
        val slope =
            (.25f + .62f * smooth(8.3f, 11.4f, r)) * bevel - dish * .20f * smooth(1f, 8f, r) +
                dish * sin(r * 7f) * .035f - .5f * smooth(.55f, .1f, abs(r - 8.3f))
        chrome(dirX * slope, dirY * slope, qx / 9f, qy / 9f, into)
        into.scale(1f - .22f * smooth(.55f, .1f, abs(r - 8.2f)))
        into.scale(1f - .45f * smooth(1.9f, .4f, abs(length(qx - .9f, qy - 1.3f) - 3.1f)))
        val across = (r - 3.1f) / 1.05f
        val tilt = across.coerceIn(-1f, 1f)
        chrome(dirX * tilt, dirY * tilt, qx / 20f, qy / 20f, ring)
        into.mix(ring, smooth(1.15f, .8f, abs(across)))
        rubber.alpha = 1f
        into.alpha = 1f
        into.mix(rubber, smooth(11.15f, 11.5f, r))
        into.alpha = al
    }

    fun bead(qx: Float, qy: Float, into: Ink) {
        val r = length(qx, qy)
        chrome(qx * 1.02f, qy * 1.02f, 0f, 0f, into)
        into.scale(1f - .45f * smooth(.72f, 1f, r))
        into.alpha = smooth(1f, .86f, r)
    }
}

private class Porcelain(
    private val width: Float,
    private val drainX: Float,
    private val drainY: Float,
    colors: SinkPlugColors,
) {
    private val night = colors.night
    private val white = Rgb(colors.porcelain)
    private val blue = Rgb(colors.blueLine)
    private val ambient = Rgb(colors.ambient)
    private val sun = Rgb(colors.sun)
    private val window = Rgb(colors.window)
    private val sky = Rgb(colors.sky)
    private val shadow = Rgb(colors.basinShadow)
    private val deep = Rgb(SinkPlugColors.TubeDeep)
    private val tubeLit = Rgb(colors.tubeLit)
    private val metal = Metal(colors)
    private val broad = Noise()
    private val fine = Noise()
    private val wobble = Noise()
    private val worn = Noise()
    private val steel = Ink()
    private val tube = Ink()
    private val thin = Ink()

    private fun height(x: Float, y: Float): Float {
        val d = -outsideBy(x, y, width)
        if (d < 4f) return -(4f - d) * (4f - d) * .24f
        val rim = -7f * smooth(3.6f, 18f, d)
        return rim - 1.5f * smooth(25f, 15f, length(x - drainX, y - drainY))
    }

    fun at(x: Float, y: Float, into: Ink) {
        val sd = outsideBy(x, y, width)
        if (sd > .8f) {
            shadowAt(x, y, into)
            return
        }
        val d = -sd
        val fromDrain = length(x - drainX, y - drainY)
        var nx = 0f
        var ny = 0f
        var nz = 1f
        var shine = 0f
        // Past the bowl's slope and the drain's hollow the floor is level, and shows no window.
        if (d < 19f || fromDrain < 27f) {
            val e = .35f
            val gx = (height(x + e, y) - height(x - e, y)) / (2f * e)
            val gy = (height(x, y + e) - height(x, y - e)) / (2f * e)
            val long = sqrt(gx * gx + gy * gy + 1f)
            nx = -gx / long
            ny = -gy / long
            nz = 1f / long
            val bounceX = 2f * nz * nx
            val bounceY = 2f * nz * ny
            val towards = bounceX * TowardsX + bounceY * TowardsY
            val along = -bounceX * TowardsY + bounceY * TowardsX
            shine =
                smooth(.50f, .60f, towards) *
                    (1f - smooth(.93f, .985f, towards)) *
                    smooth(.85f, .10f, abs(along))
        }
        into.set(white)
        into.scale(
            1f +
                (broad.at(x * .09f, y * .09f) - .5f) * (if (night) .16f else .018f) +
                (fine.at(x * .5f, y * .5f) - .5f) * (if (night) .05f else .006f),
        )
        // The line wanders at most a quarter of a dp either way.
        if (abs(d - 13.6f) < 1.3f) {
            var line =
                smooth(1f, .25f, abs(d - 13.6f + (wobble.at(x * .11f, y * .11f) - .5f) * .5f))
            if (line > 0f) {
                line *= .72f + .28f * worn.at(x * .35f + 9f, y * .35f + 9f)
                into.mix(blue, line * if (night) .55f else .82f)
            }
        }
        val diffuse = max(nx * LightX + ny * LightY + nz * LightZ, 0f)
        into.red *= ambient.red + sun.red * diffuse
        into.green *= ambient.green + sun.green * diffuse
        into.blue *= ambient.blue + sun.blue * diffuse
        into.scale(
            1f - (if (night) .25f else .13f) * smooth(8f, 16f, d) * (1f - smooth(16f, 27f, d)),
        )
        into.scale(1f - .20f * (1f - smooth(0f, 2f, d)))
        into.light(window, shine * if (d < 8f) 1f else .35f)
        val flat = 1f - nz
        into.light(sky, .04f + .96f * (flat * flat * flat * flat))
        // The drain's halo, which reaches no further than 21 dp from its middle.
        if (fromDrain >= 15f && fromDrain < 21f) {
            into.scale(
                1f - .34f * smooth(19f, 15.2f, length(x - drainX - .8f, y - drainY - 1.1f)),
            )
        }
        into.alpha = 1f
        if (fromDrain < DrainReach) drain(x - drainX, y - drainY, fromDrain, into)
        val covered = smooth(.45f, -.35f, sd)
        if (covered < 1f) {
            thin.set(into)
            shadowAt(x, y, into)
            // Mixed premultiplied, as the shadow and the glaze's soft edge overlap.
            val under = into.alpha
            val alpha = under + (1f - under) * covered
            if (alpha > 0f) {
                val kept = under * (1f - covered)
                into.red = (into.red * kept + thin.red * covered) / alpha
                into.green = (into.green * kept + thin.green * covered) / alpha
                into.blue = (into.blue * kept + thin.blue * covered) / alpha
            }
            into.alpha = alpha
        }
    }

    private fun shadowAt(x: Float, y: Float, into: Ink) {
        val near = outsideBy(x - 1f, y - 2.2f, width)
        val far = outsideBy(x - 4f, y - 8f, width)
        val shade =
            (1f - smooth(-2f, 3.6f, near)) * (if (night) .5f else .34f) +
                (1f - smooth(-9f, 12f, far)) * (if (night) .34f else .20f)
        // The shadow premultiplied is its colour times its strength, so plain it is its colour.
        into.set(shadow)
        into.alpha = min(shade, 1f)
    }

    private fun drain(qx: Float, qy: Float, r: Float, into: Ink) {
        val dirX = qx / max(r, .01f)
        val dirY = qy / max(r, .01f)
        val slope = ((r - 13.2f) / 2.5f).coerceIn(-1f, 1f) * .95f
        metal.chrome(dirX * slope, dirY * slope, qx / 16f, qy / 16f, steel)
        steel.scale(1f - .25f * smooth(1.6f, 0f, r - 10.7f))
        // Inside: a lit tube wall on the side away from the light, and a cross of thin bars.
        tube.set(deep)
        tube.mix(
            tubeLit,
            smooth(6f, 10.9f, r) * smooth(-.1f, 1f, -(dirX * TowardsX + dirY * TowardsY)),
        )
        tube.scale(smooth(0f, 10f, r) * .7f + .3f)
        val kx = (qx + qy) * .7071f
        val ky = (qy - qx) * .7071f
        val bx = abs(ky)
        val by = abs(kx)
        val bar = smooth(1.15f, .75f, min(bx, by))
        val hub = smooth(2.9f, 2.4f, r)
        val bnx = if (bx < by) -ky * .7071f else kx * .7071f
        val bny = if (bx < by) ky * .7071f else kx * .7071f
        tube.scale(1f - .55f * smooth(2.6f, .6f, min(abs(ky - 1f), abs(kx - 1f))))
        val metalwork = max(bar, hub)
        if (metalwork > 0f) {
            if (hub > .5f) metal.chrome(qx / 3.2f, qy / 3.2f, qx / 20f, qy / 20f, thin)
            else metal.chrome(bnx * .8f, bny * .8f, qx / 20f, qy / 20f, thin)
            thin.scale(.62f)
            tube.mix(thin, metalwork)
        }
        tube.alpha = 1f
        steel.alpha = 1f
        tube.mix(steel, smooth(10.5f, 10.95f, r))
        tube.mix(into, smooth(15.5f, 15.95f, r))
        into.set(tube)
    }
}

// How far a place is outside the basin's rounded rect, below 0 inside it.
internal fun outsideBy(x: Float, y: Float, width: Float): Float {
    val qx = abs(x - width / 2f) - width / 2f + BasinCorner
    val qy = abs(y - BasinHeight / 2f) - BasinHeight / 2f + BasinCorner
    // Only past a corner's centre both ways is the root needed.
    val beyond = if (qx > 0f && qy > 0f) sqrt(qx * qx + qy * qy) else max(qx, 0f) + max(qy, 0f)
    return min(max(qx, qy), 0f) + beyond - BasinCorner
}

// [noise] for places taken one beside the next: the four corners of a cell are hashed once.
private class Noise {
    private var cellX = Float.NaN
    private var cellY = Float.NaN
    private var topLeft = 0f
    private var topRight = 0f
    private var bottomLeft = 0f
    private var bottomRight = 0f

    fun at(x: Float, y: Float): Float {
        val ix = floor(x)
        val iy = floor(y)
        if (ix != cellX || iy != cellY) {
            cellX = ix
            cellY = iy
            topLeft = hash(ix, iy)
            topRight = hash(ix + 1f, iy)
            bottomLeft = hash(ix, iy + 1f)
            bottomRight = hash(ix + 1f, iy + 1f)
        }
        var fx = x - ix
        var fy = y - iy
        fx = fx * fx * (3f - 2f * fx)
        fy = fy * fy * (3f - 2f * fy)
        val top = topLeft + (topRight - topLeft) * fx
        val bottom = bottomLeft + (bottomRight - bottomLeft) * fx
        return top + (bottom - top) * fy
    }
}

@Suppress("NOTHING_TO_INLINE") private inline fun cube(value: Float): Float = value * value * value

private fun fraction(value: Float): Float = value - floor(value)

private fun hash(x: Float, y: Float): Float {
    var px = fraction(x * 123.34f)
    var py = fraction(y * 456.21f)
    val shift = px * (px + 45.32f) + py * (py + 45.32f)
    px += shift
    py += shift
    return fraction(px * py)
}

internal fun noise(x: Float, y: Float): Float {
    val ix = floor(x)
    val iy = floor(y)
    var fx = x - ix
    var fy = y - iy
    fx = fx * fx * (3f - 2f * fx)
    fy = fy * fy * (3f - 2f * fy)
    val top = hash(ix, iy) + (hash(ix + 1f, iy) - hash(ix, iy)) * fx
    val bottom = hash(ix, iy + 1f) + (hash(ix + 1f, iy + 1f) - hash(ix, iy + 1f)) * fx
    return top + (bottom - top) * fy
}

// The pane of the window as it lies on still water: two lights, leaning.
private fun pane(x: Float, y: Float): Float {
    val sheared = x + y * .55f
    val edge = max(abs(sheared) - 41f, abs(y) - 17f)
    if (edge >= 3f) return 0f
    return smooth(3f, -2f, edge) *
        smooth(.8f, 2.4f, abs(sheared - 4f)) *
        (.55f + .45f * smooth(20f, -20f, y))
}

// The light the ripples throw on the floor, at a place in the pattern's own periods.
internal fun caustic(u: Float, v: Float, time: Float): Float {
    val turn = (2 * PI).toFloat()
    val px = fraction(u) * turn - 250f
    val py = fraction(v) * turn - 250f
    var ix = px
    var iy = py
    var c = 1f
    for (n in 0 until 4) {
        val t = time * (1f - 3.5f / (n + 1))
        val nx = px + cos(t - ix) + sin(t + iy)
        val ny = py + sin(t - iy) + cos(t + ix)
        ix = nx
        iy = ny
        val a = px / (sin(ix + t) / .005f)
        val b = py / (cos(iy + t) / .005f)
        c += 1f / sqrt(a * a + b * b)
    }
    c = 1.17f - (c / 4f).pow(1.4f)
    return abs(c).pow(8).coerceIn(0f, 1.4f)
}
