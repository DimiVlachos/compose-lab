package dev.dimvlachos.lab.core.presentation.components.charcoalrubbing

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.PixelSurface
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.ui.CharcoalRubbingPigments as Pigments
import dev.dimvlachos.lab.resources.Res
import dev.dimvlachos.lab.resources.cinzel_bold
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import org.jetbrains.compose.resources.Font

internal const val PEEL_ANGLE = .86f

internal const val CURL_REACH = 40f

internal const val LETTER_CELL = 96
internal const val LETTER_CAP = 46f

internal data class PlaqueChar(
    val index: Int,
    val char: Char,
    val box: Rect,
    val baseline: Float,
    val capHeight: Float,
)

internal data class PlaqueLine(val text: String, val chars: List<PlaqueChar>) {
    val box: Rect =
        Rect(
            left = chars.first().box.left - 5.33f,
            top = chars.first().baseline - chars.first().capHeight - 5f,
            right = chars.last().box.right + 5.33f,
            bottom = chars.first().baseline + 5f,
        )
}

internal class Plaque(
    val size: Size,
    val scale: Float,
    val lines: List<PlaqueLine>,
    val mask: FloatArray,
    val width: Int,
    val height: Int,
)

internal fun photoRect(sheet: Size): Rect = Rect(5f, 5f, sheet.width - 5f, sheet.height - 6f)

@Composable
internal fun plaqueFont(): FontFamily = FontFamily(Font(Res.font.cinzel_bold, FontWeight.Bold))

internal fun capRatio(measurer: TextMeasurer, font: FontFamily, weight: FontWeight): Float {
    val one = Density(1f, 1f)
    val layout =
        measurer.measure(
            text = "H",
            style = TextStyle(fontFamily = font, fontWeight = weight, fontSize = 100.sp),
            density = one,
            layoutDirection = LayoutDirection.Ltr,
        )
    val side = 160
    val bitmap = ImageBitmap(side, side)
    CanvasDrawScope().draw(one, LayoutDirection.Ltr, Canvas(bitmap), Size(160f, 160f)) {
        drawText(layout, color = Color.White, topLeft = Offset(20f, 20f))
    }
    val pixels = IntArray(side * side).also { bitmap.readPixels(it) }
    val top = pixels.indexOfFirst { (it ushr 24) > 127 } / side
    return (20f + layout.firstBaseline - top) / 100f
}

internal fun bakePlaque(
    texts: List<String>,
    measurer: TextMeasurer,
    font: FontFamily,
    size: Size,
    scale: Float,
): Plaque {
    val width = (size.width * scale).roundToInt()
    val height = (size.height * scale).roundToInt()
    val g = Canvas2D.create(width, height)
    g.textMeasurer = measurer
    g.fonts = mapOf("plaque" to font)
    g.textResolution = scale
    g.fillStyle = Color.Black
    g.fillRect(0f, 0f, width.toFloat(), height.toFloat())
    g.scale(scale, scale)
    g.fillStyle = Color.White
    g.strokeStyle = Color.White

    val photo = photoRect(size)
    val x = photo.left + 15f
    val y = photo.top + 15f
    val w = photo.width - 30f
    val h = photo.height - 30f
    g.lineWidth = 6f
    g.beginPath()
    g.roundRect(x + 5f, y + 5f, w - 10f, h - 10f, 5f)
    g.stroke()
    g.lineWidth = 1.2f
    g.beginPath()
    g.roundRect(x + 12.5f, y + 12.5f, w - 25f, h - 25f, 3f)
    g.stroke()

    val arch = (h * .17f).coerceIn(24f, 42f)
    val span = arch * 3.3f
    val bx = x + w / 2
    val by = y + 19f + arch
    drawBridge(g, bx, by, arch, span)

    val top = by + 9f
    val row = (y + h - 17f - top) / texts.size
    val spacing = .06f
    val cap = capRatio(measurer, font, FontWeight.Bold)
    var index = 0
    val lines = texts.mapIndexed { line, text ->
        var px = min(row * if (line > 0) .84f else .98f, if (line > 0) 23f else 27f)
        fun advance(c: Char): Float =
            if (c == ' ') {
                g.measureText("n n") - 2 * g.measureText("n")
            } else {
                g.measureText(c.toString())
            }
        fun wide(): Float {
            g.font = "700 ${px}px plaque"
            return text.map { advance(it) + spacing * px }.sum() - spacing * px
        }
        val room = w - 46f
        val natural = wide()
        if (natural > room) px *= room / natural
        val total = wide()
        val capHeight = px * cap
        val baseline = top + row * (line + .5f) + capHeight / 2
        var at = x + w / 2 - total / 2
        val chars = mutableListOf<PlaqueChar>()
        for (c in text) {
            val a = advance(c)
            if (c != ' ') {
                g.fillText(c.toString(), at, baseline)
                chars +=
                    PlaqueChar(
                        index = index++,
                        char = c,
                        box =
                            Rect(
                                at - .67f,
                                baseline - capHeight * 1.05f,
                                at + a + .67f,
                                baseline + capHeight * .25f,
                            ),
                        baseline = baseline,
                        capHeight = capHeight,
                    )
            }
            at += a + spacing * px
        }
        PlaqueLine(text, chars)
    }
    val pixels = IntArray(width * height).also { g.bitmap.readPixels(it) }
    val mask =
        FloatArray(width * height) {
            (pixels[it] shr 16 and 255) / 255f * (pixels[it] ushr 24) / 255f
        }
    return Plaque(size, scale, lines, mask, width, height)
}

private fun drawBridge(g: Canvas2D, x: Float, y: Float, arch: Float, span: Float) {
    g.beginPath()
    g.moveTo(x - span / 2, y - arch * .52f)
    g.quadraticCurveTo(x, y - arch * 1.12f, x + span / 2, y - arch * .52f)
    g.lineTo(x + span / 2, y - arch * .08f)
    g.lineTo(x - span / 2, y - arch * .08f)
    g.closePath()
    g.fill()
    g.globalCompositeOperation = "destination-out"
    val openings =
        listOf(Triple(-.31f, .115f, .33f), Triple(0f, .155f, .56f), Triple(.31f, .115f, .33f))
    for ((dx, rx, ry) in openings) {
        g.beginPath()
        g.ellipse(x + dx * span, y - arch * .07f, rx * span, ry * arch, 0f, PI_F, 0f)
        g.fill()
    }
    g.lineWidth = .8f
    g.beginPath()
    g.moveTo(x - span / 2, y - arch * .4f)
    g.quadraticCurveTo(x, y - arch, x + span / 2, y - arch * .4f)
    g.stroke()
    g.globalCompositeOperation = "source-over"
    g.lineWidth = 1.3f
    g.lineCap = "round"
    for (wave in 0 until 2) {
        g.beginPath()
        for (i in 0..40) {
            val px = x - span * (.44f - wave * .1f) + i / 40f * span * (.88f - wave * .2f)
            val py = y + wave * 4 + 1 + sin(i * .95f + wave * 2) * 1.1f
            if (i == 0) g.moveTo(px, py) else g.lineTo(px, py)
        }
        g.stroke()
    }
}

private const val PI_F = 3.1415927f

// Positions are in dp in the sheet's space; the arrays hold one value per bitmap pixel.
internal class CharcoalRubbingRelief(val plaque: Plaque) {
    val lines = plaque.lines
    val width = plaque.width
    val height = plaque.height
    private val scale = plaque.scale
    private val size = width * height

    val heights = FloatArray(size)
    val charcoal = FloatArray(size)
    internal val tooth = FloatArray(size)
    internal val gradientX = FloatArray(size)
    internal val gradientY = FloatArray(size)
    internal val material = FloatArray(size)
    internal val stoneTone = FloatArray(size)

    private val full = FloatArray(size)
    private val curlEdge =
        (plaque.size.width * cos(PEEL_ANGLE) + plaque.size.height * sin(PEEL_ANGLE) - CURL_REACH) *
            scale

    private val boxes = lines.map { PixelBox(it.box, scale, width, height) }
    private val letterBoxes = lines.flatMap { line ->
        line.chars.map { PixelBox(it.box, scale, width, height) }
    }
    private val letterFull = FloatArray(letterBoxes.size)
    private val covered = FloatArray(letterBoxes.size)
    private val washes = FloatArray(lines.size)
    private val rowLine = IntArray(height) { -1 }
    private val erase = FloatArray(size)

    private val surface = PixelSurface(width, height)
    private var image: ImageBitmap? = null
    private var changed = true
    private var unread: PixelBox? = null
    private var marked = 0

    val hasCharcoal: Boolean
        get() = marked > 0

    var commits = 0
        private set

    init {
        val grain = plaque.scale / 1.5f
        val fine = valueNoise(width, height, 2.2f * grain, 11)
        val mid = valueNoise(width, height, 9f * grain, 23)
        val fine2 = valueNoise(width, height, 3.6f * grain, 77)
        buildHeights(fine, mid, fine2)
        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                val i = y * width + x
                gradientX[i] = (heights[i + 1] - heights[i - 1]) / 2 * grain
                gradientY[i] = (heights[i + width] - heights[i - width]) / 2 * grain
            }
        }
        for (i in 0 until size) {
            full[i] =
                (smooth(.44f, .86f, heights[i] + (tooth[i] - .5f) * .42f) *
                        (.72f + .3f * tooth[i]) + .07f * tooth[i] * smooth(.1f, .3f, heights[i]))
                    .coerceIn(0f, .97f)
        }
        var letter = 0
        for (line in lines) {
            for (c in line.chars) {
                letterFull[letter] = sumInLetter(letterBoxes[letter], full)
                letter++
            }
        }
        boxes.forEachIndexed { index, box ->
            for (y in box.top..box.bottom) rowLine[y] = index
            buildErase(box, lines[index].chars.first().capHeight)
        }
        surface.pixels.fill(Pigments.Charcoal.toArgb() and 0x00FFFFFF)
    }

    private fun buildHeights(fine: FloatArray, mid: FloatArray, fine2: FloatArray) {
        val photo = photoRect(plaque.size)
        val ox = photo.left * scale
        val oy = photo.top * scale
        val pw = photo.width * scale
        val ph = photo.height * scale
        val inset = 15 * scale
        val qx = ox + inset
        val qy = oy + inset
        val qw = pw - 2 * inset
        val qh = ph - 2 * inset
        val boltsX = floatArrayOf(qx + 21 * scale, qx + qw - 21 * scale)
        val boltsY = floatArrayOf(qy + 21 * scale, qy + qh - 21 * scale)
        val random = Lehmer(41)
        val cell = 62 * scale
        val stones = mutableListOf<FloatArray>()
        var gy = -1f
        while (gy < ph / cell * 1.5f + 1) {
            var gx = -1f
            while (gx < pw / cell + 2) {
                val sx = ox + (gx + (gy.toInt() and 1) * .5f + random.next() * .5f) * cell
                val sy = oy + (gy + .2f + random.next() * .45f) * cell * .68f
                stones += floatArrayOf(sx, sy, random.next())
                gx++
            }
            gy++
        }
        val grit = Lehmer(99)
        val bevel = boxBlur(plaque.mask, width, height, max(1, (scale / 1.5f).roundToInt()))
        for (y in 0 until height) {
            for (x in 0 until width) {
                val i = y * width + x
                val inPhoto = x >= ox && x < ox + pw && y >= oy && y < oy + ph
                var h = 0f
                val edge = min(min(x - qx, qx + qw - x), min(y - qy, qy + qh - y))
                if (inPhoto && edge > 0) {
                    h = .3f + (mid[i] - .5f) * .13f + (fine[i] - .5f) * .1f
                    material[i] = 1f
                    val raised = .97f + (mid[i] - .5f) * .16f + (fine2[i] - .5f) * .07f
                    h = lerp(h, raised, smooth(.12f, .82f, bevel[i]))
                    h = lerp(.05f, h, smooth(0f, 3 * scale, edge))
                    for (boltX in boltsX) {
                        for (boltY in boltsY) {
                            val q = hypot(x - boltX, y - boltY) / (4.6f * scale)
                            if (q < 1) h = max(h, .55f + .5f * sqrt(1 - q * q))
                        }
                    }
                } else if (inPhoto) {
                    var near = 1e9f
                    var next = 1e9f
                    var tone = 0f
                    for (stone in stones) {
                        val d = hypot((x - stone[0]) * .8f, y - stone[1])
                        if (d < near) {
                            next = near
                            near = d
                            tone = stone[2]
                        } else if (d < next) {
                            next = d
                        }
                    }
                    val ed =
                        smooth(
                            1.5f * scale,
                            8 * scale,
                            next - near + (fine2[i] - .5f) * 4 * scale,
                        )
                    h = ed * (.42f + tone * .16f + (mid[i] - .5f) * .45f + (fine[i] - .5f) * .25f)
                    stoneTone[i] = if (ed != 0f) tone else 0f
                    material[i] = -ed
                }
                heights[i] = h
                tooth[i] =
                    (.5f +
                            (grit.next() - .5f) * .62f +
                            (fine[i] - .5f) * .55f +
                            sin(y * 1.45f * 1.5f / scale) * .035f)
                        .coerceIn(0f, 1f)
            }
        }
    }

    // A little wider than the letter, so none of its edge stays on the sheet.
    private fun buildErase(box: PixelBox, capHeight: Float) {
        val w = box.right - box.left + 1
        val h = box.bottom - box.top + 1
        val ink =
            BooleanArray(w * h) {
                plaque.mask[(box.top + it / w) * width + box.left + it % w] > .5f
            }
        val away = distanceToInk(ink, w, h)
        val toCell = LETTER_CAP / (capHeight * scale)
        for (i in away.indices) {
            erase[(box.top + i / w) * width + box.left + i % w] =
                ((4.5f - away[i] * toCell) / 3f).coerceIn(0f, 1f)
        }
    }

    fun dab(x: Float, y: Float, directionX: Float, directionY: Float, press: Float) {
        val cx = x * scale
        val cy = y * scale
        val halfLength = 19f * scale
        val halfWidth = 7.5f * scale
        val reach = ceil(halfLength + 2)
        val x0 = max(1, floor(cx - reach).toInt())
        val x1 = min(width - 2, ceil(cx + reach).toInt())
        val y0 = max(1, floor(cy - reach).toInt())
        val y1 = min(height - 2, ceil(cy + reach).toInt())
        if (x1 < x0 || y1 < y0) return
        val peelX = cos(PEEL_ANGLE)
        val peelY = sin(PEEL_ANGLE)
        for (j in y0..y1) {
            for (i in x0..x1) {
                val px = i - cx
                val py = j - cy
                val along = abs(px * directionX + py * directionY) / halfWidth
                val across = abs(-px * directionY + py * directionX) / halfLength
                if (along > 1 || across > 1 || i * peelX + j * peelY > curlEdge) continue
                val q = j * width + i
                val f = (1 - along * along) * (1 - across * across * across * across)
                val catching =
                    ((gradientX[q] * directionX + gradientY[q] * directionY) * 2.6f).coerceIn(
                        -.3f,
                        .5f,
                    )
                val wanted = min(.98f, full[q] * (1 + catching) * (.8f + .22f * press))
                if (wanted > charcoal[q]) {
                    val more = (wanted - charcoal[q]) * min(.9f, .34f * f * press)
                    mark(q, charcoal[q] + more)
                    paint(i, j)
                }
            }
        }
        changed = true
        unread = PixelBox(x0, y0, x1, y1).union(unread)
    }

    fun curled(x: Int, y: Int): Boolean = x * cos(PEEL_ANGLE) + y * sin(PEEL_ANGLE) > curlEdge

    fun darkLines(): List<Int> {
        val dirty = unread ?: return emptyList()
        unread = null
        letterBoxes.forEachIndexed { i, box -> if (box.overlaps(dirty)) cover(i) }
        var first = 0
        val dark = mutableListOf<Int>()
        lines.forEachIndexed { index, line ->
            val count = (first until first + line.chars.size).count { covered[it] > .4f }
            if (count >= line.chars.size * .88f) dark += index
            first += line.chars.size
        }
        return dark
    }

    fun wash(line: Int, amount: Float) {
        if (washes[line] == amount) return
        washes[line] = amount
        repaint(boxes[line])
    }

    fun wipe(line: Int) {
        val box = boxes[line]
        for (y in box.top..box.bottom) {
            for (x in box.left..box.right) mark(y * width + x, 0f)
        }
        washes[line] = 0f
        repaint(box)
        val first = lines.take(line).sumOf { it.chars.size }
        for (i in first until first + lines[line].chars.size) cover(i)
    }

    fun clean() {
        charcoal.fill(0f)
        marked = 0
        covered.fill(0f)
        washes.fill(0f)
        unread = null
        repaint(PixelBox(0, 0, width - 1, height - 1))
    }

    fun restore(lines: List<Int>) {
        for (line in lines) {
            val box = boxes[line]
            for (y in box.top..box.bottom) {
                for (x in box.left..box.right) mark(y * width + x, full[y * width + x])
            }
            repaint(box)
            val first = this.lines.take(line).sumOf { it.chars.size }
            for (i in first until first + this.lines[line].chars.size) cover(i)
        }
    }

    fun commit(): ImageBitmap {
        image?.let { if (!changed) return it }
        changed = false
        commits++
        return surface.commit().also { image = it }
    }

    fun still(): ImageBitmap = imageBitmapOf(surface.pixels, width, height)

    // Drawn one over the other, the two halves give the charcoal back exactly.
    fun split(taken: List<Int>): Pair<ImageBitmap, ImageBitmap> {
        val kept = IntArray(size)
        val gone = IntArray(size)
        val leaving = BooleanArray(lines.size) { it in taken }
        val ink = Pigments.Charcoal.toArgb() and 0x00FFFFFF
        for (y in 0 until height) {
            val line = rowLine[y]
            val inLine = line >= 0 && leaving[line]
            for (x in 0 until width) {
                val i = y * width + x
                val alpha = surface.pixels[i] ushr 24
                if (alpha == 0) continue
                val a = alpha / 255f
                val m = if (inLine) erase[i] else 0f
                val left = (a * (1 - .93f * m) * 255).roundToInt()
                kept[i] = ink or (left shl 24)
                if (left < 255 && left < alpha) {
                    val over = ((alpha - left) * 255f / (255 - left)).roundToInt().coerceAtMost(255)
                    gone[i] = ink or (over shl 24)
                }
            }
        }
        return imageBitmapOf(kept, width, height) to imageBitmapOf(gone, width, height)
    }

    private fun mark(i: Int, value: Float) {
        if (charcoal[i] > 0f) marked--
        if (value > 0f) marked++
        charcoal[i] = value
    }

    private fun cover(letter: Int) {
        val all = letterFull[letter]
        covered[letter] = if (all > 0f) sumInLetter(letterBoxes[letter], charcoal) / all else 0f
    }

    private fun sumInLetter(box: PixelBox, values: FloatArray): Float {
        var sum = 0f
        for (y in box.top..box.bottom) {
            for (x in box.left..box.right) {
                val i = y * width + x
                if (plaque.mask[i] > .5f) sum += values[i]
            }
        }
        return sum
    }

    private fun repaint(box: PixelBox) {
        for (y in box.top..box.bottom) {
            for (x in box.left..box.right) paint(x, y)
        }
        changed = true
    }

    private fun paint(x: Int, y: Int) {
        val i = y * width + x
        var a = charcoal[i]
        val line = rowLine[y]
        if (line >= 0 && washes[line] > 0f && x >= boxes[line].left && x <= boxes[line].right) {
            a += .85f * ease(washes[line]) * a * (1 - a)
        }
        surface.pixels[i] = (surface.pixels[i] and 0x00FFFFFF) or ((a * 255).roundToInt() shl 24)
    }
}

// Both edges are included.
private class PixelBox(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    constructor(
        rect: Rect,
        scale: Float,
        width: Int,
        height: Int,
    ) : this(
        floor(rect.left * scale).toInt().coerceIn(0, width - 1),
        floor(rect.top * scale).toInt().coerceIn(0, height - 1),
        ceil(rect.right * scale).toInt().coerceIn(0, width - 1),
        ceil(rect.bottom * scale).toInt().coerceIn(0, height - 1),
    )

    fun overlaps(other: PixelBox) =
        right >= other.left && left <= other.right && bottom >= other.top && top <= other.bottom

    fun union(other: PixelBox?): PixelBox =
        if (other == null) {
            this
        } else {
            PixelBox(
                min(left, other.left),
                min(top, other.top),
                max(right, other.right),
                max(bottom, other.bottom),
            )
        }
}

internal fun bakePhoto(relief: CharcoalRubbingRelief): ImageBitmap {
    val width = relief.width
    val height = relief.height
    val scale = relief.plaque.scale
    val grain = scale / 1.5f
    val mid = valueNoise(width, height, 9f * grain, 23)
    val big = valueNoise(width, height, 46f * grain, 5)
    val fine = valueNoise(width, height, 2.2f * grain, 11)
    val soft = boxBlur(relief.heights, width, height, (5 * grain).roundToInt())
    val run = streaks(width, height, scale)

    var lx = -.52f
    var ly = -.62f
    var lz = .59f
    val length = sqrt(lx * lx + ly * ly + (lz + 1) * (lz + 1))
    val hx = lx / length
    val hy = ly / length
    val hz = (lz + 1) / length
    val pixels = IntArray(width * height)
    for (y in 0 until height) {
        for (x in 0 until width) {
            val i = y * width + x
            val h = relief.heights[i]
            val plaque = relief.material[i] > 0
            val steep = if (plaque) 3.6f else 2.4f
            val nx = -relief.gradientX[i] * steep
            val ny = -relief.gradientY[i] * steep
            val q = 1 / sqrt(nx * nx + ny * ny + 1)
            val diffuse = max(0f, (nx * lx + ny * ly + lz) * q)
            val shine = max(0f, (nx * hx + ny * hy + hz) * q).pow(26)
            val occlusion = (1 - (soft[i] - h) * .9f).coerceIn(.5f, 1.12f)
            val leaf =
                .66f +
                    .5f *
                        smooth(
                            .32f,
                            .66f,
                            big[i] * .7f + mid[i] * .22f + (1 - y / height.toFloat()) * .14f,
                        )
            var color: Color
            if (plaque) {
                val top = smooth(.55f, .95f, h)
                val patina =
                    smooth(
                        .3f,
                        .86f,
                        mid[i] * .24f +
                            run[i] * .34f +
                            big[i] * .3f +
                            fine[i] * .12f +
                            (soft[i] - h).coerceIn(-.1f, .5f) * .55f,
                    ) * (1 - top * .82f)
                color =
                    mix(
                        mix(Pigments.BronzeDeep, Pigments.BronzePatina, patina),
                        Pigments.BronzePolished,
                        top,
                    )
                val light = (.3f + diffuse * 1.12f) * occlusion * leaf
                val spark = shine * leaf * (.35f + top)
                color =
                    Color(
                        red = (color.red * light + Pigments.Highlight.red * spark).coerceIn(0f, 1f),
                        green =
                            (color.green * light + Pigments.Highlight.green * spark).coerceIn(
                                0f,
                                1f,
                            ),
                        blue =
                            (color.blue * light + Pigments.Highlight.blue * spark).coerceIn(0f, 1f),
                    )
            } else {
                val tone = relief.stoneTone[i]
                val face = -relief.material[i]
                val stone = mix(Pigments.Stone, Pigments.StoneLight, tone)
                val moss = smooth(.62f, .82f, big[i] + (mid[i] - .5f) * .3f) * .4f
                val base = mix(mix(Pigments.Mortar, stone, face), Pigments.Moss, moss)
                val light = (.34f + diffuse * 1.05f) * occlusion * leaf * (.94f + fine[i] * .12f)
                color =
                    Color(
                        red = (base.red * light).coerceIn(0f, 1f),
                        green = (base.green * light).coerceIn(0f, 1f),
                        blue = (base.blue * light).coerceIn(0f, 1f),
                    )
            }
            pixels[i] = color.toArgb()
        }
    }

    val g = Canvas2D.create(width, height)
    g.scale(scale, scale)
    val photo = photoRect(relief.plaque.size)
    g.beginPath()
    g.roundRect(photo.left, photo.top, photo.width, photo.height, 13f)
    g.clip()
    g.drawImage(
        imageBitmapOf(pixels, width, height),
        0f,
        0f,
        width / scale,
        height / scale,
    )
    val right = photo.right - 15f + .67f
    val bottom = photo.bottom - 15f + .67f
    for (i in 0 until 6) {
        g.strokeStyle = Pigments.GroovedShadow
        g.lineWidth = (i + 1) * 1.3f
        g.beginPath()
        g.moveTo(right, photo.top + 19f)
        g.lineTo(right, bottom)
        g.lineTo(photo.left + 19f, bottom)
        g.stroke()
    }
    return g.bitmap.also { it.freeze() }
}

internal fun bakePaper(
    relief: CharcoalRubbingRelief,
    alpha: Float,
    shading: Float,
    shade: Float,
): ImageBitmap {
    val width = relief.width
    val height = relief.height
    val scale = relief.plaque.scale
    val grain = scale / 1.5f
    val broad = valueNoise(width, height, 30f * grain, 8)
    val close = valueNoise(width, height, 7f * grain, 9)
    val pixels = IntArray(width * height)
    for (i in pixels.indices) {
        val v =
            (1 +
                (relief.tooth[i] - .5f) * .1f +
                (broad[i] - .5f) * .05f +
                (close[i] - .5f) * .03f +
                ((relief.gradientX[i] * .5f + relief.gradientY[i] * .6f) * shading).coerceIn(
                    -.12f,
                    .12f,
                )) * shade
        pixels[i] =
            Color(
                    red = (Pigments.Paper.red * v).coerceIn(0f, 1f),
                    green = (Pigments.Paper.green * v).coerceIn(0f, 1f),
                    blue = (Pigments.Paper.blue * v).coerceIn(0f, 1f),
                    alpha =
                        (alpha + (broad[i] - .5f) * .07f + (relief.tooth[i] - .5f) * .05f).coerceIn(
                            0f,
                            1f,
                        ),
                )
                .toArgb()
    }
    val g = Canvas2D.create(width, height)
    g.drawImage(imageBitmapOf(pixels, width, height), 0f, 0f)
    g.scale(scale, scale)
    val w = width / scale
    val h = height / scale
    val random = Lehmer(3)
    g.lineCap = "round"
    repeat(170) {
        val x = random.next() * w
        val y = random.next() * h
        val angle = random.next() * 6.3f
        val length = 4 + random.next() * 13
        g.strokeStyle = if (random.next() < .6f) Pigments.FibreDark else Pigments.FibreLight
        g.lineWidth = (.7f + random.next() * .5f) / 1.5f
        g.beginPath()
        g.moveTo(x, y)
        g.quadraticCurveTo(
            x + cos(angle) * length * .5f + random.next() * 4,
            y + sin(angle) * length * .5f - random.next() * 4,
            x + cos(angle) * length,
            y + sin(angle) * length,
        )
        g.stroke()
    }
    g.strokeStyle = Pigments.PaperEdge
    g.lineWidth = 1f
    g.beginPath()
    g.rect(.5f, .5f, w - 1, h - 1)
    g.stroke()
    return g.bitmap.also { it.freeze() }
}

internal fun bakeSprite(color: Color): ImageBitmap {
    val width = 160
    val height = 48
    val pixels =
        IntArray(width * height) {
            val x = it % width
            val y = it / width
            val fade =
                smooth(0f, 13f, min(x, width - 1 - x).toFloat()) *
                    smooth(0f, 13f, min(y, height - 1 - y).toFloat())
            color.copy(alpha = color.alpha * fade).toArgb()
        }
    return imageBitmapOf(pixels, width, height)
}

internal fun bakeStick(): ImageBitmap {
    val g = Canvas2D.create(104, 36)
    g.scale(2f, 2f)
    val gradient = g.createLinearGradient(0f, 2f, 0f, 16f)
    gradient.addColorStop(0f, Pigments.StickTop)
    gradient.addColorStop(.3f, Pigments.StickSide)
    gradient.addColorStop(1f, Pigments.StickBottom)
    g.fillStyle = gradient
    g.beginPath()
    g.roundRect(2f, 3f, 48f, 12f, 4.5f)
    g.fill()
    val random = Lehmer(17)
    repeat(90) {
        g.fillStyle = if (random.next() < .5f) Pigments.StickShine else Pigments.StickPit
        g.fillRect(4 + random.next() * 43, 4 + random.next() * 9, 1 + random.next() * 3, .8f)
    }
    return g.bitmap.also { it.freeze() }
}

private fun mix(from: Color, to: Color, t: Float): Color =
    Color(
        red = lerp(from.red, to.red, t),
        green = lerp(from.green, to.green, t),
        blue = lerp(from.blue, to.blue, t),
    )

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

private fun ease(t: Float) = if (t < .5f) 2 * t * t else 1 - (-2 * t + 2).let { it * it } / 2

internal fun smooth(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

// The prototype's seeded random numbers, so it lays out the same wall and paper.
private class Lehmer(seed: Int) {
    private var state = seed.toLong()

    fun next(): Float {
        state = state * 16807 % 2147483647
        return (state / 2147483647.0).toFloat()
    }
}

internal fun valueNoise(width: Int, height: Int, cell: Float, seed: Int): FloatArray {
    val random = Lehmer(seed)
    val gw = ceil(width / cell).toInt() + 2
    val gh = ceil(height / cell).toInt() + 2
    val grid = FloatArray(gw * gh) { random.next() }
    val out = FloatArray(width * height)
    for (y in 0 until height) {
        val fy = y / cell
        val iy = fy.toInt()
        val ty = fy - iy
        val sy = ty * ty * (3 - 2 * ty)
        for (x in 0 until width) {
            val fx = x / cell
            val ix = fx.toInt()
            val tx = fx - ix
            val sx = tx * tx * (3 - 2 * tx)
            val a = iy * gw + ix
            out[y * width + x] =
                (grid[a] * (1 - sx) + grid[a + 1] * sx) * (1 - sy) +
                    (grid[a + gw] * (1 - sx) + grid[a + gw + 1] * sx) * sy
        }
    }
    return out
}

// Water runs down a plaque, so the green stretches downward.
private fun streaks(width: Int, height: Int, scale: Float): FloatArray {
    val noise = valueNoise(width, height, 5f * scale / 1.5f, 314)
    val out = FloatArray(width * height)
    val length = (26 * scale).roundToInt()
    for (x in 0 until width) {
        var sum = 0f
        for (i in 0 until length) sum += noise[min(height - 1, i) * width + x]
        for (y in 0 until height) {
            out[y * width + x] = ((sum / length - .5f) * 2.2f + .5f).coerceIn(0f, 1f)
            sum += noise[min(height - 1, y + length) * width + x] - noise[y * width + x]
        }
    }
    return out
}

private fun boxBlur(values: FloatArray, width: Int, height: Int, radius: Int): FloatArray {
    var source = values
    val out = FloatArray(width * height)
    val between = FloatArray(width * height)
    val n = 2 * radius + 1
    repeat(2) {
        for (y in 0 until height) {
            val row = y * width
            var sum = 0f
            for (i in -radius..radius) sum += source[row + i.coerceIn(0, width - 1)]
            for (x in 0 until width) {
                between[row + x] = sum / n
                sum +=
                    source[row + min(width - 1, x + radius + 1)] - source[row + max(0, x - radius)]
            }
        }
        for (x in 0 until width) {
            var sum = 0f
            for (i in -radius..radius) sum += between[i.coerceIn(0, height - 1) * width + x]
            for (y in 0 until height) {
                out[y * width + x] = sum / n
                sum +=
                    between[min(height - 1, y + radius + 1) * width + x] -
                        between[max(0, y - radius) * width + x]
            }
        }
        source = out
    }
    return out
}

// Felzenszwalb and Huttenlocher's distance transform, in pixels.
internal fun distanceToInk(ink: BooleanArray, width: Int, height: Int): FloatArray {
    val far = 1e9f
    val side = max(width, height)
    val values = FloatArray(side)
    val result = FloatArray(side)
    val hull = IntArray(side)
    val edges = FloatArray(side + 1)
    val squared = FloatArray(width * height) { if (ink[it]) 0f else far }
    fun pass(count: Int) {
        var k = 0
        hull[0] = 0
        edges[0] = -far
        edges[1] = far
        for (q in 1 until count) {
            var s: Float
            while (true) {
                val v = hull[k]
                s = ((values[q] + q * q) - (values[v] + v * v)) / (2f * (q - v))
                if (s <= edges[k] && k > 0) k-- else break
            }
            k++
            hull[k] = q
            edges[k] = s
            edges[k + 1] = far
        }
        k = 0
        for (q in 0 until count) {
            while (edges[k + 1] < q) k++
            val v = hull[k]
            result[q] = ((q - v) * (q - v)) + values[v]
        }
    }
    for (x in 0 until width) {
        for (y in 0 until height) values[y] = squared[y * width + x]
        pass(height)
        for (y in 0 until height) squared[y * width + x] = result[y]
    }
    for (y in 0 until height) {
        for (x in 0 until width) values[x] = squared[y * width + x]
        pass(width)
        for (x in 0 until width) squared[y * width + x] = result[x]
    }
    return FloatArray(width * height) { sqrt(squared[it]) }
}
