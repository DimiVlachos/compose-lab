package dev.dimvlachos.lab.core.presentation.components.sunprint

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp as mixColor
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.dimvlachos.lab.core.presentation.canvas2d.PixelSurface
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.components.secretmirror.MeshBatch
import dev.dimvlachos.lab.core.presentation.ui.SunPrintColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val CoatInset = 16f
private const val PatchPerUnit = 1.5f
private const val GrainPerUnit = 1.5f
private const val ShadowPerUnit = .25f

private const val PatchStops = 8

private const val Overhang = 4f

private const val MaskCell = 4f
private const val MeshCell = 12f
private const val StreakReach = 150f
private const val NetReach = 300f

private fun paper(channel: Float, gr: Float) = channel * (1f + gr * .8f)

internal class SimpleSheet(
    val width: Float,
    val height: Float,
    val grain: ImageBitmap,
    val shadow: ImageBitmap,
    val streaks: ImageBitmap,
    val net: ImageBitmap,
) {
    private val columns = ceil((width + 2 * Overhang) / MaskCell).toInt() + 1
    private val rows = ceil((height + 2 * Overhang) / MaskCell).toInt() + 1
    val mask = PixelSurface(columns, rows)

    private val across = ceil((width + 6f) / MeshCell).toInt() + 1
    private val down = ceil((height + 6f) / MeshCell).toInt() + 1
    val positions =
        FloatArray(across * down * 2) {
            val vertex = it / 2
            if (it % 2 == 0) -3f + (width + 6f) * (vertex % across) / (across - 1)
            else -3f + (height + 6f) * (vertex / across) / (down - 1)
        }
    val coords = positions.copyOf()
    val indices: ShortArray =
        ShortArray((across - 1) * (down - 1) * 6).also { out ->
            var i = 0
            for (y in 0 until down - 1) {
                for (x in 0 until across - 1) {
                    val a = y * across + x
                    for (v in intArrayOf(a, a + 1, a + across, a + 1, a + across + 1, a + across)) {
                        out[i++] = v.toShort()
                    }
                }
            }
        }

    val front = Path()
    val wet = Path()
    val torn = Path()
    var tornFor = -1f
}

internal fun bakeSimpleSheet(width: Float, height: Float, noise: NoiseTile): SimpleSheet =
    timedBake("simple sheet") {
        val tile = noise.copy()
        SimpleSheet(
            width,
            height,
            grain = bakeGrain(width, height, tile),
            shadow = bakeShadow(width, height),
            streaks = bakeStreaks(width, tile),
            net = bakeNet(width, tile),
        )
    }

private fun bakeGrain(width: Float, height: Float, noise: NoiseTile): ImageBitmap {
    val coating = bakePrint(width, height, emptyList(), noise)
    val wide = ceil((width + 2 * Overhang) * GrainPerUnit).toInt()
    val high = ceil((height + 2 * Overhang) * GrainPerUnit).toInt()
    val pixels = IntArray(wide * high)
    val map = FloatArray(3)
    for (j in 0 until high) {
        val y = (j + .5f) / GrainPerUnit - Overhang
        for (i in 0 until wide) {
            val x = (i + .5f) / GrainPerUnit - Overhang
            val tooth = noise.at(x / 128f, y / 128f, 2) - .5f
            val gr = tooth * .034f + (noise.at(x / 61f, y / 61f, 0) - .5f) * .045f
            coating.sample(x, y, map)
            val coat = map[1]
            val k = (1f + gr) * (1f - .10f * (1f - map[2] * 1.1f))
            val lighten = if (k > 1f) (k - 1f) * 1.2f else 0f
            val shade = if (k > 1f) 1f else k
            val alpha = 1f - coat * (shade - lighten)
            fun channel(paper: Float): Float =
                (paper(paper, gr) * (1f - coat) + coat * lighten) / max(alpha, .001f)
            pixels[j * wide + i] = argb(channel(.957f), channel(.950f), channel(.915f), alpha)
        }
    }
    return imageBitmapOf(pixels, wide, high)
}

private const val ShadowRoom = 56f

private fun bakeShadow(width: Float, height: Float): ImageBitmap {
    val wide = ceil((width + 2 * ShadowRoom) * ShadowPerUnit).toInt()
    val high = ceil((height + 2 * ShadowRoom) * ShadowPerUnit).toInt()
    val pixels =
        IntArray(wide * high) {
            val x = (it % wide + .5f) / ShadowPerUnit - ShadowRoom
            val y = (it / wide + .5f) / ShadowPerUnit - ShadowRoom
            val sx = max(abs(x - width * .5f) - width * .5f + 16f, 0f)
            val sy = max(abs(y - height * .5f - 9f) - height * .5f + 16f, 0f)
            val ds = max(0f, sqrt(sx * sx + sy * sy) - 14f)
            argb(0f, 0f, 0f, exp(-ds * ds / 420f))
        }
    return imageBitmapOf(pixels, wide, high)
}

private fun bakeStreaks(width: Float, noise: NoiseTile): ImageBitmap {
    val wide = ceil(width).toInt()
    val high = StreakReach.toInt()
    val pixels =
        IntArray(wide * high) {
            val x = it % wide + .5f
            val behind = high - (it / wide + .5f)
            val fade = 1f - smooth(2f, StreakReach, behind)
            val run = smooth(.36f, .70f, noise.at(x / 46f, behind / 420f, 0))
            val side = smooth(10f, 18f, min(x, width - x))
            val stain = fade * run * .34f * side
            val shade = .05f * fade * side
            val alpha = stain + shade * (1f - stain)
            val k = stain / max(alpha, .001f)
            argb(.80f * k, .835f * k, .60f * k, alpha)
        }
    return imageBitmapOf(pixels, wide, high)
}

private fun bakeNet(width: Float, noise: NoiseTile): ImageBitmap {
    val wide = ceil(width + 24f).toInt()
    val high = NetReach.toInt()
    val a = FloatArray(3)
    val b = FloatArray(3)
    val pixels =
        IntArray(wide * high) {
            val x = it % wide + .5f
            val y = it / wide + .5f
            val behind = high - y
            noise.at(x / 310f, y / 310f, a)
            noise.at(y / 250f, x / 250f, b)
            val net = (1f - abs(a[0] - b[1]) * 2.1f).coerceIn(0f, 1f).pow(6f)
            val fade = smooth(4f, 14f, behind) * smooth(0f, 40f, y)
            argb(.92f, .98f, 1f, net * (.02f + .09f * exp(-behind / 130f)) * fade)
        }
    return imageBitmapOf(pixels, wide, high)
}

internal class SimplePatches(val maps: LightMaps, val zones: List<Zone>) {
    class Zone(val index: Int, val left: Int, val top: Int, val images: List<ImageBitmap>)
}

internal fun bakeSimplePatches(maps: LightMaps): SimplePatches =
    timedBake("simple patches") {
        val zones = buildList {
            val a = FloatArray(3)
            val b = FloatArray(3)
            val print = FloatArray(3)
            val raw = FloatArray(3)
            val weights =
                Array(PatchStops) { k ->
                    FloatArray(6).also { stopWeights(k / (PatchStops - 1f), it) }
                }
            for (i in 0 until PaperLook.Zones) {
                val z = maps.zones
                if (z[i * 4 + 2] <= z[i * 4]) continue
                val left = floor(z[i * 4] * PatchPerUnit).toInt()
                val top = floor(z[i * 4 + 1] * PatchPerUnit).toInt()
                val wide = ceil(z[i * 4 + 2] * PatchPerUnit).toInt() - left
                val high = ceil(z[i * 4 + 3] * PatchPerUnit).toInt() - top
                val open =
                    Array(PatchStops) { k ->
                        FloatArray(wide) {
                            openLight(
                                (left + it + .5f) / PatchPerUnit / maps.width,
                                k / (PatchStops - 1f),
                            )
                        }
                    }
                val pixels = Array(PatchStops) { IntArray(wide * high) }
                for (y in 0 until high) {
                    val py = (top + y + .5f) / PatchPerUnit
                    for (x in 0 until wide) {
                        val px = (left + x + .5f) / PatchPerUnit
                        maps.lightA.sample(px, py, a)
                        maps.lightB.sample(px, py, b)
                        maps.print.sample(px, py, print)
                        for (k in 0 until PatchStops) {
                            val w = weights[k]
                            var ratio = 0f
                            for (c in 0 until 3) ratio += a[c] * w[c] + b[c] * w[c + 3]
                            rawColour(exposureOf(open[k][x] * ratio * print[0]), raw)
                            pixels[k][y * wide + x] = argb(raw[0], raw[1], raw[2], 1f)
                        }
                    }
                }
                add(
                    SimplePatches.Zone(
                        i,
                        left,
                        top,
                        pixels.map { imageBitmapOf(it, wide, high) },
                    ),
                )
            }
        }
        SimplePatches(maps, zones)
    }

internal fun bakeSimplePrint(look: PaperLook, maps: LightMaps, noise: NoiseTile): ImageBitmap =
    timedBake("simple print") {
        val washed =
            PaperLook(look.width, look.height).also {
                it.sun = look.sun
                it.front = frontAt(1f, look.height)
                it.dry = 1f
                look.covers.copyInto(it.covers)
                it.moving = look.covers.any { cover -> cover < 1f }
            }
        val tile = noise.copy()
        val wide = ceil(look.width * PrintPerUnit).toInt()
        val high = ceil(look.height * PrintPerUnit).toInt()
        val out = FloatArray(4)
        val scratch = PaperScratch()
        val pixels =
            IntArray(wide * high) {
                paperAt(
                    (it % wide + .5f) / PrintPerUnit,
                    (it / wide + .5f) / PrintPerUnit,
                    washed,
                    maps,
                    tile,
                    out,
                    scratch,
                )
                argb(out[0], out[1], out[2], 1f)
            }
        imageBitmapOf(pixels, wide, high)
    }

internal class SunPrintSimplePainter(private val noise: NoiseTile) {
    private var printed: ImageBitmap? = null
    private var mesh: MeshBatch? = null
    private val raw = FloatArray(3)
    private val first = FloatArray(3)
    private val second = FloatArray(3)

    fun DrawScope.paper(
        look: PaperLook,
        sheet: SimpleSheet,
        patches: SimplePatches?,
        print: ImageBitmap?,
    ) {
        val w = look.width
        val h = look.height
        val roll = look.lay * (h + 150f)
        if (look.card > 0f) {
            shade(look, sheet)
        }
        if (!look.awake) {
            castBelow(look, roll)
        }
        clipRect(
            -PaperMargin,
            -PaperMargin,
            w + PaperMargin,
            if (look.awake) h + PaperMargin else roll,
        ) {
            sheetShape(look, sheet) {
                if (look.front >= frontAt(1f, h) && look.dry >= 1f) {
                    // A print baked for a new size eases in over blank paper.
                    if (print == null || look.lit < 1f) blank(look)
                    if (print != null) print(print, look.lit)
                } else {
                    if (look.awake) {
                        dry(look, sheet, patches)
                    } else {
                        brushed(look, sheet, patches, roll)
                    }
                    if (look.front > frontAt(0f, h)) {
                        rinsed(look, sheet, print)
                    }
                }
                light(look)
            }
        }
    }

    private inline fun DrawScope.sheetShape(
        look: PaperLook,
        sheet: SimpleSheet,
        draw: DrawScope.() -> Unit,
    ) {
        if (look.card <= 0f) {
            clipRect(-3f, -3f, look.width + 3f, look.height + 3f) { draw() }
        } else {
            tear(look, sheet)
            clipPath(sheet.torn) { draw() }
        }
    }

    // The same wobble the shader cuts it with.
    private fun tear(look: PaperLook, sheet: SimpleSheet) {
        if (sheet.tornFor == look.card) return
        sheet.tornFor = look.card
        val w = look.width
        val h = look.height
        val out = 3f * (1f - look.card)
        fun jag(x: Float, y: Float): Float =
            out - (noise.at((x + y * .7f) / 210f, (y - x * .7f) / 210f, 0) - .5f) * 3.2f * look.card
        val path = sheet.torn
        path.reset()
        path.moveTo(-jag(0f, 0f), -jag(0f, 0f))
        val step = 5f
        var x = step
        while (x < w) {
            path.lineTo(x, -jag(x, 0f))
            x += step
        }
        var y = 0f
        while (y < h) {
            path.lineTo(w + jag(w, y), y)
            y += step
        }
        x = w
        while (x > 0f) {
            path.lineTo(x, h + jag(x, h))
            x -= step
        }
        y = h
        while (y > 0f) {
            path.lineTo(-jag(0f, y), y)
            y -= step
        }
        path.close()
    }

    private fun DrawScope.shade(look: PaperLook, sheet: SimpleSheet) {
        withTransform(
            {
                translate(-ShadowRoom, -ShadowRoom)
                scale(1f / ShadowPerUnit, 1f / ShadowPerUnit, Offset.Zero)
            },
        ) {
            drawImage(sheet.shadow, alpha = look.card * if (look.dark) .55f else .26f)
        }
    }

    private fun DrawScope.castBelow(look: PaperLook, roll: Float) {
        val strength = .22f * smooth(0f, .06f, look.lay)
        if (strength <= 0f) return
        drawRect(
            Brush.verticalGradient(
                0f to Color(0f, 0f, 0f, strength),
                .4f to Color(0f, 0f, 0f, strength * .34f),
                1f to Color(0f, 0f, 0f, 0f),
                startY = roll,
                endY = roll + 36f,
            ),
            topLeft = Offset(-3f, roll),
            size = Size(look.width + 6f, 36f),
        )
    }

    private fun DrawScope.blank(look: PaperLook) {
        drawRect(
            Color(.957f, .950f, .915f),
            topLeft = Offset(-Overhang, -Overhang),
            size = Size(look.width + 2 * Overhang, look.height + 2 * Overhang),
        )
    }

    private fun DrawScope.print(print: ImageBitmap, alpha: Float) {
        withTransform({ scale(1f / PrintPerUnit, 1f / PrintPerUnit, Offset.Zero) }) {
            // The paper's edge runs on into the overhang, as it does in the print's margin.
            val side = (3f * PrintPerUnit).toInt()
            drawImage(
                print,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(print.width, print.height),
                dstOffset = IntOffset(-side, -side),
                dstSize = IntSize(print.width + 2 * side, print.height + 2 * side),
                alpha = alpha,
            )
            drawImage(print, alpha = alpha)
        }
    }

    private fun coatColour(x: Float, look: PaperLook): Color {
        rawColour(exposureOf(openLight(x, look.sun)) * look.lit, raw)
        return Color(raw[0], raw[1], raw[2])
    }

    private fun DrawScope.dry(look: PaperLook, sheet: SimpleSheet, patches: SimplePatches?) {
        val w = look.width
        val h = look.height
        val colours = List(13) { coatColour(it / 12f, look) }
        drawRect(
            Brush.horizontalGradient(colours, startX = 0f, endX = w),
            topLeft = Offset(-Overhang, -Overhang),
            size = Size(w + 2 * Overhang, h + 2 * Overhang),
        )
        if (patches != null && look.lit > 0f) {
            val place = look.sun.coerceIn(0f, 1f) * (PatchStops - 1)
            val k = min(place.toInt(), PatchStops - 2)
            val f = place - k
            withTransform({ scale(1f / PatchPerUnit, 1f / PatchPerUnit, Offset.Zero) }) {
                for (zone in patches.zones) {
                    val alpha = look.covers[zone.index] * look.lit
                    if (alpha <= 0f) continue
                    val at = Offset(zone.left.toFloat(), zone.top.toFloat())
                    drawImage(zone.images[k], at, alpha = alpha)
                    if (f > 0f) drawImage(zone.images[k + 1], at, alpha = alpha * f)
                }
            }
        }
        withTransform(
            {
                translate(-Overhang, -Overhang)
                scale(1f / GrainPerUnit, 1f / GrainPerUnit, Offset.Zero)
            },
        ) {
            drawImage(sheet.grain)
        }
    }

    private fun DrawScope.brushed(
        look: PaperLook,
        sheet: SimpleSheet,
        patches: SimplePatches?,
        roll: Float,
    ) {
        val w = look.width
        val h = look.height
        drawRect(
            Color(.957f, .950f, .915f),
            topLeft = Offset(-3f, -3f),
            size = Size(w + 6f, h + 6f),
        )
        val mask = sheet.mask
        var strokes = 0f
        for (i in 0 until mask.width) {
            val x = -Overhang + i * MaskCell
            val wide = (noise.at(x / 330f, .71f, 0) - .5f) * 40f
            for (j in 0 until mask.height) {
                val y = -Overhang + j * MaskCell
                strokes = (noise.at(x / 70f, y / 900f, 1) - .5f) * 110f
                val alpha = smooth(0f, 34f, roll - y - 62f - strokes - wide)
                mask.pixels[j * mask.width + i] = (alpha * 255f).toInt() shl 24
            }
        }
        masked(look, sheet) { dry(look, sheet, patches) }
    }

    private inline fun DrawScope.masked(
        look: PaperLook,
        sheet: SimpleSheet,
        draw: DrawScope.() -> Unit,
    ) {
        drawIntoCanvas {
            it.saveLayer(
                Rect(-Overhang, -Overhang, look.width + Overhang, look.height + Overhang),
                Paint(),
            )
        }
        draw()
        val mask = sheet.mask
        val image = mask.commit()
        val origin = (-Overhang - MaskCell / 2f).toInt()
        drawImage(
            image,
            dstOffset = IntOffset(origin, origin),
            dstSize = IntSize(mask.width * MaskCell.toInt(), mask.height * MaskCell.toInt()),
            blendMode = BlendMode.DstIn,
        )
        drawIntoCanvas { it.restore() }
    }

    private fun DrawScope.rinsed(look: PaperLook, sheet: SimpleSheet, print: ImageBitmap?) {
        val w = look.width
        val t = look.time
        if (print != null) {
            fillMask(look, sheet)
            bend(look, sheet)
            val batch =
                mesh.takeIf { printed === print }
                    ?: MeshBatch(print, PrintPerUnit, 0f).also {
                        mesh = it
                        printed = print
                    }
            masked(look, sheet) {
                drawIntoCanvas { batch.draw(it, sheet.positions, sheet.coords, sheet.indices) }
            }
        }
        val film = 1f - look.dry
        if (look.front >= -40f) {
            frontLine(look, sheet.front, 4f)
            drawPath(
                sheet.front,
                Color(0f, 0f, 0f, .10f),
                style = Stroke(9f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        if (film <= 0f) return
        val dim = if (look.dark) .5f else 1f
        frontLine(look, sheet.front, -4f)
        val light = Color(.92f, .98f, 1f)
        for ((wide, strength) in listOf(8f to .10f, 3f to .17f)) {
            drawPath(
                sheet.front,
                light,
                alpha = strength * film * dim,
                style = Stroke(wide, join = StrokeJoin.Round),
                blendMode = BlendMode.Plus,
            )
        }

        sheet.wet.reset()
        sheet.wet.moveTo(-3f, -3f)
        var x = -3f
        while (x < w + 3f) {
            sheet.wet.lineTo(x, look.front + wobble(noise, x, t))
            x += 4f
        }
        sheet.wet.lineTo(w + 3f, look.front + wobble(noise, w + 3f, t))
        sheet.wet.lineTo(w + 3f, -3f)
        sheet.wet.close()
        clipPath(sheet.wet) {
            drawImage(
                sheet.streaks,
                topLeft = Offset(0f, look.front - StreakReach + 12f),
                alpha = film,
            )
            drawImage(
                sheet.net,
                topLeft =
                    Offset(
                        -12f + 9f * sin(t * .7f),
                        look.front - NetReach + 8f + 6f * sin(t * 1.1f),
                    ),
                alpha = film * dim,
                blendMode = BlendMode.Plus,
            )
        }
    }

    private fun frontLine(look: PaperLook, path: Path, below: Float) {
        path.reset()
        var x = -3f
        while (x < look.width + 3f) {
            val y = look.front + wobble(noise, x, look.time) + below
            if (x == -3f) path.moveTo(x, y) else path.lineTo(x, y)
            x += 4f
        }
    }

    private fun fillMask(look: PaperLook, sheet: SimpleSheet) {
        val mask = sheet.mask
        val t = look.time
        for (i in 0 until mask.width) {
            val x = -Overhang + i * MaskCell
            val edge = look.front + wobble(noise, x, t)
            for (j in 0 until mask.height) {
                val y = -Overhang + j * MaskCell
                val w0 = edge - y
                var alpha = 0f
                if (w0 > -28f) {
                    val ripple = noise.at(x / 310f + t * .006f, y / 310f - t * .06f, 0)
                    alpha = smooth(0f, 1f, smooth(2f, 150f, w0 + (ripple - .5f) * 60f) * 1.15f)
                }
                mask.pixels[j * mask.width + i] = (alpha * look.lit * 255f).toInt() shl 24
            }
        }
    }

    // The mesh looks a little aside into the print, as the film bends what is under it.
    private fun bend(look: PaperLook, sheet: SimpleSheet) {
        val t = look.time
        val positions = sheet.positions
        val coords = sheet.coords
        var i = 0
        while (i < positions.size) {
            val x = positions[i]
            val y = positions[i + 1]
            val w0 = look.front + wobble(noise, x, t) - y
            val film = smooth(0f, 10f, w0) * (1f - look.dry)
            var u = x
            var v = y
            if (film > 0f) {
                noise.at(x / 310f + t * .006f, y / 310f - t * .06f, first)
                noise.at(y / 250f - t * .045f, x / 250f + t * .012f, second)
                val bend = (4.5f + (2f - 4.5f) * smooth(0f, 200f, w0)) * film
                u += (first[0] - second[0]) * bend
                v += (first[1] - second[1]) * bend
            }
            coords[i] = u
            coords[i + 1] = v
            i += 2
        }
    }

    private fun DrawScope.light(look: PaperLook) {
        if (look.sunOn <= 0f && !look.dark) return
        val w = look.width
        val dim = if (look.dark) .86f else 1f
        val colours =
            List(9) {
                val reach = (it / 8f * w - look.sunX) / (w * .42f)
                val pool = look.sunOn * (exp(-reach * reach) * .13f - .10f)
                Color(
                    ((1f + pool) * dim).coerceIn(0f, 1f),
                    ((1f + pool * .93f) * dim).coerceIn(0f, 1f),
                    ((1f + pool * .70f) * dim).coerceIn(0f, 1f),
                )
            }
        drawRect(
            Brush.horizontalGradient(colours, startX = 0f, endX = w),
            topLeft = Offset(-Overhang, -Overhang),
            size = Size(w + 2 * Overhang, look.height + 2 * Overhang),
            blendMode = BlendMode.Modulate,
        )
    }
}

// The sheet and its coat, flat, for the frames in which a new size has nothing baked.
internal fun DrawScope.flatPaper(look: PaperLook) {
    val w = look.width
    val h = look.height
    val roll = if (look.awake) h else min(h, look.lay * (h + 150f))
    if (roll <= 0f) return
    val dim = if (look.dark) .86f else 1f
    clipRect(0f, 0f, w, roll) {
        drawRect(Color(.957f * dim, .950f * dim, .915f * dim), size = Size(w, h))
        val top = max(CoatInset, look.front)
        if (top < h - CoatInset) {
            drawRect(
                Color(.875f * dim, .885f * dim, .600f * dim),
                Offset(CoatInset, top),
                Size(w - 2 * CoatInset, h - CoatInset - top),
            )
        }
    }
}

internal fun DrawScope.simpleSky(look: SkyLook, colors: SunPrintColors) {
    val head = look.height
    val sun = Offset(look.sunX, look.sunY)
    val low =
        mixColor(
            colors.skyLow,
            mixColor(colors.skyDay, colors.skyDusk, smooth(.55f, 1f, look.sun)),
            smooth(0f, .45f, look.sun),
        )
    val high = mixColor(colors.skyHighDawn, colors.skyHighDay, smooth(0f, .5f, look.sun))
    clipRect(-look.beside, -look.above, look.width + look.beside, head) {
        val whole = Offset(-look.beside, -look.above)
        val size = Size(look.width + 2 * look.beside, head + look.above)
        drawRect(colors.background, whole, size)
        val shown = smooth(0f, .05f, look.open)
        if (shown > 0f) {
            drawRect(high, whole, size, alpha = shown)
            val across = look.width * .62f
            withTransform(
                {
                    translate(look.sunX, head)
                    scale(across / head, .75f, Offset.Zero)
                },
            ) {
                drawCircle(
                    Brush.radialGradient(
                        listOf(low.copy(alpha = .8f * shown), low.copy(alpha = 0f)),
                        center = Offset.Zero,
                        radius = head * 1.4f,
                    ),
                    head * 1.4f,
                    Offset.Zero,
                )
            }
            val glow = colors.glowStrength * shown
            val far = look.radius + 140f
            drawCircle(
                Brush.radialGradient(
                    look.radius / far to colors.glow.copy(alpha = .9f * glow),
                    (look.radius + 26f) / far to colors.glow.copy(alpha = .43f * glow),
                    (look.radius + 70f) / far to colors.glow.copy(alpha = .14f * glow),
                    1f to colors.glow.copy(alpha = 0f),
                    center = sun,
                    radius = far,
                ),
                far,
                sun,
            )
            for (i in 0..SkyDots) {
                val n = i / SkyDots.toFloat()
                drawCircle(
                    colors.dots,
                    1.3f,
                    Offset(
                        lerp(look.trackLeft, look.trackRight, n),
                        look.arcY - look.arcRise * sin(n * PI.toFloat()),
                    ),
                    alpha = (if (n < look.sun) .62f else .34f) * (1f - look.card) * shown,
                )
            }
        }
        val reach = look.open * look.width * 1.45f
        if (look.open > 0f && look.open < 1f) {
            val far = maxOf(reach + 1f, 72f)
            drawRect(
                Brush.radialGradient(
                    (reach - 70f).coerceAtLeast(0f) / far to colors.background.copy(alpha = 0f),
                    (reach + 1f).coerceAtLeast(1f) / far to colors.background,
                    center = sun,
                    radius = far,
                ),
                whole,
                size,
            )
        }
    }
    drawCircle(mixColor(colors.disc, colors.sun, look.open), look.radius, sun)
    if (look.open > 0f) {
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = .22f * look.open), Color.White.copy(alpha = 0f)),
                center = sun,
                radius = look.radius,
            ),
            look.radius,
            sun,
        )
    }
    val left = -look.beside
    val wide = look.width + 2 * look.beside
    drawRect(colors.headLine, Offset(left, head - 1f), Size(wide, 1f), alpha = 1f - look.open)
    val shade = .17f * look.open * (1f - look.card)
    if (shade > 0f) {
        drawRect(
            Brush.verticalGradient(
                listOf(Color.Black.copy(alpha = shade), Color.Transparent),
                startY = head,
                endY = head + 16f,
            ),
            Offset(left, head),
            Size(wide, 16f),
        )
    }
}

private const val SkyDots = 26
