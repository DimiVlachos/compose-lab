package dev.dimvlachos.lab.core.presentation.components.singingglasses

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.TAU
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.ui.SingingGlassesColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

// The bake and the song share it, so that they leave cores for the audio thread.
internal val GlassesBakers = Dispatchers.Default.limitedParallelism(3)

// How far we look down into the glasses.
internal const val GlassDepth = .17f
internal const val SpriteTop = 12f

// The bent rays cost too much at a denser phone's own scale, and are soft enough not to need it.
private const val ReflectionLayers = 26
private const val ReflectionStrips = 6
private const val MaxRayScale = 2f

internal val GlassesLayout.spriteWidth: Float
    get() = radius * 2 + 10

internal val GlassesLayout.spriteHeight: Float
    get() = footY - rimY + SpriteTop + radius * GlassDepth + 6

internal class GlassSprite(
    val empty: ImageBitmap,
    val full: ImageBitmap,
    val shine: ImageBitmap,
    val width: Float,
    val height: Float,
    // Pixels of [full] to a dp.
    val fullScale: Float,
    // [shine] is empty under these: the bowl has highlights and marks, the stem and foot none.
    val shineRows: Int,
)

internal class GlassesArt(
    val layout: GlassesLayout,
    val density: Float,
    val colors: SingingGlassesColors,
    val scene: ImageBitmap,
    val glasses: List<GlassSprite>,
    val caustics: ImageBitmap,
    val surface: ImageBitmap,
    val cover: ImageBitmap,
    // What a falling stream picks up, from 46 dp above the rims to the foot of the bowls.
    val flow: List<Color>,
)

private class Scenery(val pixels: IntArray, val width: Int, val height: Int, val scale: Float)

internal suspend fun bakeGlassesArt(
    width: Float,
    height: Float,
    density: Float,
    dark: Boolean,
    dispatcher: CoroutineDispatcher = GlassesBakers,
): GlassesArt? {
    val layout = GlassesLayout.of(width, height) ?: return null
    val colors = if (dark) SingingGlassesColors.Dark else SingingGlassesColors.Light
    return withContext(dispatcher) {
        val scene = paintScene(layout, density, colors)
        val source =
            Scenery(
                IntArray(scene.width * scene.height).also { scene.bitmap.readPixels(it) },
                scene.width,
                scene.height,
                density,
            )
        ensureActive()
        val glasses = coroutineScope {
            List(BandCount) { async { bakeGlass(layout, it, density, colors, source) } }.awaitAll()
        }
        paintContactShadows(scene, layout, colors)
        scene.bitmap.freeze()
        GlassesArt(
            layout,
            density,
            colors,
            scene.bitmap,
            glasses,
            paintCaustics(colors),
            paintSurface(colors),
            paintThumbnail(density, colors),
            flowColours(layout, colors, source),
        )
    }
}

private fun paintCover(
    c: Canvas2D,
    colors: SingingGlassesColors,
    w: Float,
    h: Float,
    sunX: Float,
    sunY: Float,
    horizon: Float,
    sunRadius: Float,
) {
    val sky = c.createLinearGradient(0f, 0f, 0f, horizon)
    for ((at, colour) in colors.sky) sky.addColorStop(at, colour)
    c.fillStyle = sky
    c.fillRect(0f, 0f, w, h)
    val glow = c.createRadialGradient(sunX, sunY, 0f, sunX, sunY, sunRadius * 6)
    glow.addColorStop(0f, colors.glow.copy(alpha = .85f))
    glow.addColorStop(.3f, colors.glow.copy(alpha = .35f))
    glow.addColorStop(1f, colors.glow.copy(alpha = 0f))
    c.fillStyle = glow
    c.fillRect(0f, 0f, w, h)
    c.fillStyle = colors.sun
    c.beginPath()
    c.arc(sunX, sunY, sunRadius, 0f, TAU)
    c.fill()
    fun hill(colour: Color, y: Float, amplitude: Float, k: Float, phase: Float) {
        c.fillStyle = colour
        c.beginPath()
        c.moveTo(0f, h)
        for (step in 0..42) {
            val x = step * w / 40
            val wave = sin(x / w * k + phase) * .6f + sin(x / w * k * 2.3f + phase * 2) * .4f
            c.lineTo(x, y - amplitude * wave)
        }
        c.lineTo(w * 1.05f, h)
        c.fill()
    }
    val s = horizon / 10
    hill(colors.farHill, horizon - s * 1.5f, s * .8f, 5f, .6f)
    hill(colors.midHill, horizon - s * .8f, s * .55f, 7f, 2.2f)
    hill(colors.nearHill, horizon - s * .15f, s * .3f, 9f, 4.4f)
    val river = c.createLinearGradient(0f, horizon, 0f, h)
    river.addColorStop(0f, colors.sky[4].second)
    river.addColorStop(1f, colors.sky[2].second)
    c.fillStyle = river
    c.fillRect(0f, horizon, w, h - horizon)
}

// Three box blurs each way are close to a lens blur and leave no steps.
private fun blur(pixels: IntArray, width: Int, height: Int, radius: Int) {
    val line = IntArray(max(width, height))
    fun pass(count: Int, lines: Int, step: Int, stride: Int) {
        val window = 2 * radius + 1
        for (j in 0 until lines) {
            for (shift in intArrayOf(16, 8, 0)) {
                val start = j * stride
                var sum = 0
                for (i in 0 until count) line[i] = (pixels[start + i * step] shr shift) and 255
                for (i in -radius..radius) sum += line[i.coerceIn(0, count - 1)]
                for (i in 0 until count) {
                    val at = start + i * step
                    val value = (sum + radius) / window
                    pixels[at] = (pixels[at] and (255 shl shift).inv()) or (value shl shift)
                    sum += line[min(count - 1, i + radius + 1)] - line[max(0, i - radius)]
                }
            }
        }
    }
    repeat(3) {
        pass(width, height, 1, width)
        pass(height, width, width, 1)
    }
}

private fun paintScene(
    l: GlassesLayout,
    density: Float,
    colors: SingingGlassesColors,
): Canvas2D {
    val small =
        Canvas2D.create(
            max(1, (l.width / 2).roundToInt()),
            max(1, (l.height / 2).roundToInt()),
        )
    small.scale(.5f, .5f)
    paintCover(small, colors, l.width, l.height, l.sunX, l.sunY, l.tableY - 4, l.radius * .95f)
    val soft = IntArray(small.width * small.height).also { small.bitmap.readPixels(it) }
    // The sky ends inside the last row or column of an odd stage, and the scene must hide all.
    for (k in soft.indices) soft[k] = soft[k] or (255 shl 24)
    blur(soft, small.width, small.height, 5)

    val c = Canvas2D.create((l.width * density).roundToInt(), (l.height * density).roundToInt())
    c.drawImage(
        imageBitmapOf(soft, small.width, small.height),
        0f,
        0f,
        c.width.toFloat(),
        c.height.toFloat(),
    )
    c.scale(density, density)
    // A crisper, still soft sun, so the water has something bright to bend.
    val sun = c.createRadialGradient(l.sunX, l.sunY, 0f, l.sunX, l.sunY, l.radius * 1.5f)
    sun.addColorStop(0f, colors.sun)
    sun.addColorStop(.52f, colors.sun.copy(alpha = .96f))
    sun.addColorStop(.68f, colors.sun.copy(alpha = .25f))
    sun.addColorStop(1f, colors.sun.copy(alpha = 0f))
    c.fillStyle = sun
    c.fillRect(0f, 0f, l.width, l.height)
    paintTable(c, l, colors, density)
    return c
}

private fun paintTable(
    c: Canvas2D,
    l: GlassesLayout,
    colors: SingingGlassesColors,
    density: Float,
) {
    val tableY = l.tableY
    val height = l.height
    val top = c.createLinearGradient(0f, tableY, 0f, height)
    top.addColorStop(0f, colors.table[0])
    top.addColorStop(.4f, colors.table[1])
    top.addColorStop(1f, colors.table[2])
    c.fillStyle = top
    c.fillRect(0f, tableY, l.width, height - tableY)
    paintReflection(c, l, colors, density)

    var seed = 11L
    fun random(): Float {
        seed = seed * 16807 % 2147483647
        return (seed / 2147483647.0).toFloat()
    }
    for (i in 0 until 90) {
        val y = tableY + random().pow(1.5f) * (height - tableY)
        val x = random() * l.width
        val length = 40 + random() * 160
        c.strokeStyle = if (random() < .5f) colors.streakShade else colors.streakLight
        c.lineWidth = .5f + random() * 1.3f
        c.beginPath()
        c.moveTo(x, y)
        c.quadraticCurveTo(x + length / 2, y + random() * 3 - 1.5f, x + length, y)
        c.stroke()
    }

    val edge = c.createLinearGradient(0f, tableY - 5, 0f, tableY + 3)
    edge.addColorStop(0f, Color.Black.copy(alpha = 0f))
    edge.addColorStop(.6f, colors.tableEdge)
    edge.addColorStop(1f, Color.Black.copy(alpha = 0f))
    c.fillStyle = edge
    c.fillRect(0f, tableY - 5, l.width, 8f)
}

// The prototype stacks 26 faint rectangles. In an 8-bit bitmap the rounding of each pass piles up
// into coloured bands, so every pixel is blended once, with what the stack adds up to. Each
// rectangle's edge shows as a step on the dark table, so it is spread over a few thinner strips.
private fun paintReflection(
    c: Canvas2D,
    l: GlassesLayout,
    colors: SingingGlassesColors,
    density: Float,
) {
    // Whole pixels, or the soft edges of two neighbours would show as a seam.
    fun snapped(x: Float) = (x * density).roundToInt() / density
    var inner = 0f
    for (strip in 0 until ReflectionLayers * ReflectionStrips) {
        val ring = strip / ReflectionStrips.toFloat()
        val outer = l.radius * (.5f + ring * .17f)
        val fade = c.createLinearGradient(0f, l.tableY, 0f, l.tableY + 130)
        for (stop in 0..8) {
            val t = stop / 8f
            val alpha = 1 - (1 - .075f * .62f * (1 - t)).pow(ReflectionLayers - ring)
            fade.addColorStop(t, colors.tableGlow.copy(alpha = alpha))
        }
        c.fillStyle = fade
        for (side in listOf(-1, 1)) {
            val a = snapped(l.sunX + side * inner)
            val b = snapped(l.sunX + side * outer)
            c.fillRect(min(a, b), l.tableY, abs(b - a), 130f)
        }
        inner = outer
    }
}

private fun paintContactShadows(c: Canvas2D, l: GlassesLayout, colors: SingingGlassesColors) {
    val r = l.radius
    for (band in 0 until BandCount) {
        val x = l.centre(band)
        val slant = (x - l.sunX) * .1f
        c.save()
        c.translate(x, l.footY)
        c.transform(1f, 0f, slant / 40, 1f, 0f, 0f)
        c.scale(1f, .34f)
        val shade = c.createRadialGradient(0f, 8f, r * .3f, 0f, 26f, r * 1.5f)
        shade.addColorStop(0f, colors.contactShadow)
        shade.addColorStop(1f, Color.Black.copy(alpha = 0f))
        c.fillStyle = shade
        c.fillRect(-r * 2, -60f, r * 4, 170f)
        c.restore()
    }
}

private fun paintThumbnail(density: Float, colors: SingingGlassesColors): ImageBitmap {
    val size = (44 * density * 1.4f).roundToInt()
    val c = Canvas2D.create(size, size)
    c.scale(size / 44f, size / 44f)
    paintCover(c, colors, 44f, 44f, 27f, 19f, 30f, 5f)
    return c.bitmap.also { it.freeze() }
}

private fun flowColours(
    l: GlassesLayout,
    colors: SingingGlassesColors,
    source: Scenery,
): List<Color> {
    val x = (l.sunX * .55f * source.scale).roundToInt().coerceIn(0, source.width - 1)
    val to = colors.flowTint
    return List(9) { k ->
        val y =
            (lerp(l.tableY * .76f, CardY + 70, k / 8f) * source.scale)
                .roundToInt()
                .coerceIn(0, source.height - 1)
        val behind = Color(source.pixels[y * source.width + x])
        Color(
            lerp(behind.red, to.red, colors.flowMix),
            lerp(behind.green, to.green, colors.flowMix),
            lerp(behind.blue, to.blue, colors.flowMix),
            colors.flowAlpha,
        )
    }
}

// Sunlight traced through a water-filled cylinder, seen from above: rows run away from the glass,
// towards you.
private fun paintCaustics(colors: SingingGlassesColors): ImageBitmap {
    val w = 96
    val h = 120
    val light = FloatArray(w * h)
    val n = 1.33f
    val rays = 5200
    for (k in 0 until rays) {
        val u = -.985f + 1.97f * (k + .5f) / rays
        val i1 = asin(u)
        val r1 = asin(u / n)
        val direction = -2 * (i1 - r1)
        // Where the ray leaves the far wall.
        val x0 = sin(2 * r1 - i1)
        val zOut = cos(2 * r1 - i1)
        val strength = 1 - abs(u).pow(6) * .7f
        for (j in 0 until h) {
            val d = j.toFloat() / h * 4.4f
            if (d < zOut * .2f) continue
            val x = x0 + tan(direction) * (d + 1 - zOut)
            val q = (x / 1.5f + 1) * .5f * w
            val column = floor(q).toInt()
            if (column >= 0 && column < w - 1) {
                val f = q - column
                light[j * w + column] += (1 - f) * strength
                light[j * w + column + 1] += f * strength
            }
        }
    }
    val pixels = IntArray(w * h)
    val unit = rays.toFloat() / w
    for (j in 0 until h) {
        for (i in 0 until w) {
            var sum = 0f
            var weight = 0f
            for (y in -2..2) {
                for (x in -2..2) {
                    val row = j + y
                    val column = i + x
                    if (row < 0 || row >= h || column < 0 || column >= w) continue
                    val z = 1f / (1 + x * x + y * y)
                    sum += light[row * w + column] * z
                    weight += z
                }
            }
            val v = sum / weight / unit
            val down = j.toFloat() / h
            val fade = (1 - smooth(.45f, 1f, down)) * smooth(0f, .06f, down)
            val alpha = clamp01((v - .15f) * .3f) * fade
            val hot = clamp01(v * .16f - .3f)
            pixels[j * w + i] =
                argb(
                    lerp(colors.caustic.red * 255, 255f, hot),
                    lerp(colors.caustic.green * 255, 255f, hot),
                    lerp(colors.caustic.blue * 255, 255f, hot),
                    alpha * 255,
                )
        }
    }
    return imageBitmapOf(pixels, w, h)
}

// The water's top, seen from just above: sky at the back, the sun's glow towards the front.
private fun paintSurface(colors: SingingGlassesColors): ImageBitmap {
    val w = 128
    val h = 48
    val c = Canvas2D.create(w, h)
    val shade = c.createLinearGradient(0f, 0f, 0f, h.toFloat())
    for ((at, colour) in colors.surface) shade.addColorStop(at, colour)
    c.fillStyle = shade
    c.beginPath()
    c.ellipse(w / 2f, h / 2f, w / 2f, h / 2f, 0f, 0f, TAU)
    c.fill()
    return c.bitmap.also { it.freeze() }
}

private fun channel(v: Float): Int = v.coerceIn(0f, 255f).roundToInt()

private fun argb(red: Float, green: Float, blue: Float, alpha: Float): Int =
    (channel(alpha) shl 24) or (channel(red) shl 16) or (channel(green) shl 8) or channel(blue)

private fun bend(s: Float, n: Float): Float = 2 * (asin(s) - asin(s / n))

// The view through the water is upside down. It eases to a stop short of the hills, whose dark tops
// would cut a hard band across a full glass.
private fun GlassesLayout.lensY(t: Float): Float {
    val mid = .6f
    val k = (mid - t) * 1.55f
    if (k <= 0) return rimY + bowlHeight * (mid + k)
    val room = max(.05f, min(.27f, (tableY * .77f - 24 - rimY) / bowlHeight - mid))
    return rimY + bowlHeight * (mid + room * tanh(k / room))
}

private suspend fun bakeGlass(
    l: GlassesLayout,
    band: Int,
    density: Float,
    colors: SingingGlassesColors,
    source: Scenery,
): GlassSprite = coroutineScope {
    val scale = min(density, MaxRayScale)
    val w = (l.spriteWidth * scale).roundToInt()
    val h = (l.spriteHeight * scale).roundToInt()
    val empty = IntArray(w * h)
    val full = IntArray(w * h)
    val shine = IntArray(w * h)
    val dark = colors.dark
    val radius = l.radius
    val bowl = l.bowlHeight
    val centre = l.centre(band)
    val toSun = ((l.sunX - centre) / (l.width * .5f)).coerceIn(-1f, 1f)
    val flute = (PI / 9).toFloat()
    val side = floatArrayOf(colors.side.red, colors.side.green, colors.side.blue)
    val water = floatArrayOf(colors.water.red, colors.water.green, colors.water.blue)
    for (c in 0 until 3) {
        side[c] *= 255f
        water[c] *= 255f
    }
    val shineInk = colors.shine.toArgb() and 0x00FFFFFF
    val px = FloatArray(3)
    fun at(x: Float, y: Float) {
        val column = (x * source.scale).roundToInt().coerceIn(0, source.width - 1)
        val row = (y * source.scale).roundToInt().coerceIn(0, source.height - 1)
        val p = source.pixels[row * source.width + column]
        px[0] = ((p shr 16) and 255).toFloat()
        px[1] = ((p shr 8) and 255).toFloat()
        px[2] = (p and 255).toFloat()
    }
    val through = FloatArray(3)
    val outside = FloatArray(3)
    val lens = FloatArray(3)
    for (j in 0 until h) {
        ensureActive()
        for (i in 0 until w) {
            val x = (i + .5f) / scale - (radius + 5)
            val y = (j + .5f) / scale - SpriteTop
            val k = j * w + i
            if (y < 0 || y > l.footY - l.rimY) continue
            val r = l.glassRadius(y)
            if (r < .5f) continue
            val cover = clamp01((r - abs(x)) * scale + .5f)
            if (cover == 0f) continue
            val t = y / bowl
            val sceneX = centre + x
            val sceneY = l.rimY + y
            val stem = y > bowl * 1.02f
            val join = smooth(.9f, 1.02f, t)
            var u = (x / r).coerceIn(-.998f, .998f)
            val slope =
                (-(l.glassRadius(y + .6f) - l.glassRadius(max(0f, y - .6f))) / 1.2f).coerceIn(
                    -.4f,
                    2.2f,
                )
            // Cut crystal: flat flutes round the lower bowl.
            var edge = 0f
            var cut = 0f
            val angle = asin(u) / flute
            val facet = floor(angle + .5f)
            val across = angle - facet
            val cutAt = .665f + .055f * across * across * 4
            if (!stem && t > cutAt) {
                cut = smooth(0f, .012f, t - cutAt)
                val flat = sin((facet * flute + across * flute * .25f).coerceIn(-1.5f, 1.5f))
                u = lerp(u, flat, cut)
                edge = smooth(.36f, .5f, abs(across)) * cut
            }
            val nzc = sqrt(max(0f, 1 - u * u))
            val cl = 1 / sqrt(1 + slope * slope)
            val nx = u * cl
            val ny = slope * cl
            val s = hypot(nx, ny).coerceIn(1e-4f, .995f)
            val nz = nzc * cl
            val fresnel = .03f + .97f * (1 - nz).pow(5)
            val rimward = abs(x / r).pow(14)
            through.fill(0f)
            if (join > 0) {
                val o =
                    -tan(min(bend(abs(u).coerceIn(0f, .99f), 1.5f), 1.15f)) *
                        radius *
                        2.2f *
                        sign(u)
                at(sceneX + o, sceneY - 10 - abs(o) * .2f)
                val core = exp(-((u + .3f) / .22f).pow(2)) * .55f
                val dim = 1 - .55f * abs(u).pow(4)
                for (c in 0 until 3) {
                    through[c] = px[c] * dim * .92f + (255 - px[c]) * core * .7f + 12
                }
                if (stem) {
                    val colour = argb(through[0], through[1], through[2], cover * 255)
                    empty[k] = colour
                    full[k] = colour
                    continue
                }
            }
            // Empty: a thin shell bends only near its edge.
            val shift = -nx * s.pow(5) * radius * if (cut != 0f) 2.6f else 1.3f
            at(sceneX + shift, sceneY - ny * cut * radius * .9f)
            val shade = 1 - (if (dark) .42f else .62f) * s.pow(if (dark) 7 else 6) - .3f * edge
            for (c in 0 until 3) {
                val value =
                    px[c] * shade +
                        side[c] *
                            (fresnel * .34f + rimward * .25f + .022f) *
                            (if (dark) 1f else .35f) +
                        edge * 26
                outside[c] = lerp(channel(value).toFloat(), through[c], join)
            }
            empty[k] = argb(outside[0], outside[1], outside[2], cover * 255)
            // Full: a solid lens. The background lands upside down and back to front.
            val deflect = tan(min(bend(abs(u), 1.33f), 1.12f)) * radius * 5.2f
            at(sceneX - u * deflect, l.lensY(t) - ny * radius * .5f)
            val lit = 1.1f - .5f * s.pow(9) - .22f * edge
            val deep = .05f * nz
            val blue = if (dark) 0f else .4f + .1f * smooth(.3f, 1f, t)
            for (c in 0 until 3) {
                val tint =
                    if (dark) {
                        when (c) {
                            0 -> .9f
                            1 -> .98f
                            else -> 1.08f
                        }
                    } else {
                        (if (c == 0) .92f else if (c == 1) .96f else 1f) - .16f * (1 - nz)
                    }
                val value =
                    lerp(px[c], water[c], blue) * lit * tint * (1 - deep) +
                        side[c] * (fresnel * .3f + rimward * .16f) * (if (dark) 1f else .3f) +
                        edge * 30 +
                        cut * 5
                lens[c] = lerp(channel(value).toFloat(), through[c], join)
            }
            full[k] = argb(lens[0], lens[1], lens[2], cover * 255)
            val u0 = x / r
            fun window(a: Float, hw: Float) = 1 - smooth(hw * .6f, hw, abs(u0 - a))
            var a =
                window(-.7f, .075f) *
                    smooth(.05f, .13f, t) *
                    (1 - smooth(.5f, .66f, t)) *
                    .62f *
                    (1 - .75f * (1 - smooth(0f, .012f, abs(t - .3f))))
            a =
                max(
                    a,
                    window(.79f, .04f) * smooth(.08f, .2f, t) * (1 - smooth(.38f, .58f, t)) * .34f,
                )
            a =
                max(
                    a,
                    clamp01(1 - abs(u0 - toSun * .86f) / .16f).pow(2) *
                        clamp01(1 - abs(t - .46f) / .2f).pow(2) *
                        .5f,
                )
            if (cut != 0f) {
                val face =
                    when (facet.toInt()) {
                        -2 -> .32f
                        2 -> .16f
                        0 -> .06f
                        else -> 0f
                    }
                a = max(a, face * cut * (1 - smooth(.86f, .97f, t)) * (1 - edge))
            }
            shine[k] = shineInk or (channel(a * cover * 255) shl 24)
        }
    }

    // The foot, the etched marks and the rim are drawn at the screen's own density, to stay sharp.
    val width = w / scale
    val height = h / scale
    val sharpW = (width * density).roundToInt()
    val sharpH = (height * density).roundToInt()
    fun canvasOf(pixels: IntArray): Canvas2D =
        Canvas2D.create(sharpW, sharpH).also {
            it.drawImage(
                imageBitmapOf(pixels, w, h),
                0f,
                0f,
                sharpW.toFloat(),
                sharpH.toFloat(),
            )
            it.scale(sharpW / width, sharpH / height)
            it.translate(radius + 5, SpriteTop)
        }
    val under = canvasOf(empty)
    under.translate(0f, l.footY - l.rimY)
    paintFoot(under, l, colors)
    val over = canvasOf(shine)
    paintMarks(over, l, colors)
    under.bitmap.freeze()
    over.bitmap.freeze()
    val lowestMark = l.levelY(-MaxDb) + radius * GlassDepth + 2
    val shineRows = ceil((SpriteTop + max(bowl, lowestMark)) * sharpH / height).toInt()
    GlassSprite(
        under.bitmap,
        imageBitmapOf(full, w, h),
        over.bitmap,
        width,
        height,
        scale,
        min(sharpH, shineRows),
    )
}

private fun paintFoot(c: Canvas2D, l: GlassesLayout, colors: SingingGlassesColors) {
    val rf = l.radius * .86f
    val ry = rf * GlassDepth * 1.15f
    fun oval(x: Float, y: Float, rx: Float, up: Float, from: Float = 0f, to: Float = TAU) {
        c.beginPath()
        c.ellipse(x, y, rx, up, 0f, from, to)
    }
    c.globalCompositeOperation = "destination-over"
    val glass = c.createLinearGradient(0f, -ry, 0f, ry)
    glass.addColorStop(0f, colors.footBack)
    glass.addColorStop(1f, colors.footFront)
    c.fillStyle = glass
    oval(0f, 0f, rf, ry)
    c.fill()
    c.globalCompositeOperation = "source-over"
    c.lineWidth = 1f
    c.strokeStyle = colors.footEdge
    oval(0f, 0f, rf, ry)
    c.stroke()
    c.lineWidth = 1.3f
    c.strokeStyle = colors.footGlint
    oval(0f, -.4f, rf - .8f, ry - .6f, .35f, 2.6f)
    c.stroke()
    c.lineWidth = .8f
    c.strokeStyle = colors.footInnerGlint
    oval(0f, -.6f, rf * .55f, ry * .5f, .2f, 2.9f)
    c.stroke()
}

private fun paintMarks(c: Canvas2D, l: GlassesLayout, colors: SingingGlassesColors) {
    val half = PI.toFloat()
    fun arc(y: Float, rx: Float, ry: Float, from: Float, to: Float) {
        c.beginPath()
        c.ellipse(0f, y, rx, ry, 0f, from, to)
        c.stroke()
    }
    c.lineCap = "round"
    for (db in intArrayOf(-12, -6, 0, 6, 12)) {
        val y = l.levelY(db.toFloat())
        val r = l.glassRadius(y)
        val ry = r * GlassDepth
        val zero = db == 0
        val from = if (zero) .1f else 1.36f
        val to = if (zero) half - .1f else 1.78f
        c.lineWidth = if (zero) 1.1f else .9f
        c.strokeStyle = colors.markShadow
        arc(y + .9f, r - .8f, ry, from, to)
        c.strokeStyle = if (zero) colors.etch else colors.mark
        arc(y, r - .8f, ry, from, to)
    }
    val r0 = l.glassRadius(0f)
    val ry0 = r0 * GlassDepth
    c.lineWidth = .9f
    c.strokeStyle = colors.rimBack
    arc(0f, r0 - .5f, ry0, half, TAU)
    c.lineWidth = if (colors.dark) 1f else 1.5f
    c.strokeStyle = colors.rimShade
    arc(1.3f, r0 - .5f, ry0, 0f, half)
    c.lineWidth = 1.5f
    c.strokeStyle = colors.rimLight
    arc(0f, r0 - .5f, ry0, 0f, half)
}
