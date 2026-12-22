package dev.dimvlachos.lab.core.presentation.components.charcoalrubbing

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.dimvlachos.lab.core.presentation.canvas2d.smoothImageShader
import dev.dimvlachos.lab.core.presentation.ui.CharcoalRubbingColors
import dev.dimvlachos.lab.core.presentation.ui.CharcoalRubbingPigments as Pigments
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class SheetPose(val phi: Float, val edge: Float, val radius: Float)

internal data class SheetStrip(
    val x0: Float,
    val x1: Float,
    val s0: Float,
    val s1: Float,
    val rear: Boolean,
    val shade: Float,
)

internal fun sheetPose(u: Float, p: Float, curl: Float, sheet: Size): SheetPose {
    if (u < 1f) return SheetPose(HALF_PI, sheet.height * u, mix(7.5f, 6f, u))
    val phi = mix(PEEL_ANGLE, HALF_PI, smooth(.1f, .95f, p))
    val far = sheet.width * cos(phi) + sheet.height * sin(phi)
    val full = far - CURL_REACH * eased(curl)
    return SheetPose(
        phi = phi,
        edge = mix(full, 0f, p * (1 + .12f * (1 - p))),
        radius = mix(17f, 7.5f, smooth(0f, .8f, p)),
    )
}

private fun wrap(pose: SheetPose, sheet: Size): Float {
    val rest = sheet.width * cos(pose.phi) + sheet.height * sin(pose.phi) - pose.edge
    return if (rest > .5f) min(3 * HALF_PI, rest / pose.radius) else 0f
}

internal fun sheetStrips(pose: SheetPose, sheet: Size): List<SheetStrip> {
    val top = wrap(pose, sheet)
    val c = pose.edge
    val r = pose.radius
    val strips = mutableListOf<SheetStrip>()
    fun run(from: Float, to: Float, count: Int, rear: Boolean) {
        for (i in 0 until count) {
            val a0 = mix(from, to, i / count.toFloat())
            val a1 = min(top, mix(from, to, (i + 1) / count.toFloat()))
            if (a0 >= top) break
            val middle = (a0 + a1) / 2
            val side = if (rear) -1f else 1f
            val fromUpperLeft =
                (-.38f * -sin(middle) * side + .92f * cos(middle) * side).coerceIn(0f, 1f)
            strips +=
                SheetStrip(
                    x0 = c + r * sin(a0),
                    x1 = c + r * sin(a1),
                    s0 = c + r * a0,
                    s1 = c + r * a1,
                    rear = rear,
                    shade = (.62f * (1 - fromUpperLeft)).coerceIn(0f, .6f),
                )
        }
    }
    run(0f, HALF_PI, 6, rear = false)
    if (top > HALF_PI) run(HALF_PI, 3 * HALF_PI, 14, rear = true)
    return strips
}

// What is left of [area] between two lines across the roll, [from] and [to] along its normal.
internal fun cutAcross(area: Rect, phi: Float, from: Float, to: Float): List<Offset> {
    val nx = cos(phi)
    val ny = sin(phi)
    return listOf(area.topLeft, area.topRight, area.bottomRight, area.bottomLeft)
        .cut { it.x * nx + it.y * ny - from }
        .cut { to - it.x * nx - it.y * ny }
}

private inline fun List<Offset>.cut(inside: (Offset) -> Float): List<Offset> {
    val kept = ArrayList<Offset>(size + 1)
    for (i in indices) {
        val here = this[i]
        val next = this[(i + 1) % size]
        val a = inside(here)
        val b = inside(next)
        if (a >= 0) kept += here
        if (a * b < 0) kept += lerp(here, next, a / (a - b))
    }
    return kept
}

// A strip of the sheet, in the art's pixels. Its layers fill its outline and are not clipped to it:
// a GPU shades a slanted clip's whole upright box, once for every strip.
internal class SheetCut(
    private val phi: Float,
    private val from: Float,
    private val to: Float,
    sheet: Rect,
    val flat: Boolean,
    val shade: ColorFilter? = null,
) {
    val path = Path().also { outline(sheet, it) }

    fun outline(area: Rect, into: Path): Boolean {
        into.rewind()
        val corners = cutAcross(area, phi, from, to)
        if (corners.size < 3) return false
        corners.forEachIndexed { i, at ->
            if (i == 0) into.moveTo(at.x, at.y) else into.lineTo(at.x, at.y)
        }
        into.close()
        return true
    }
}

internal class SheetFill(val image: ImageBitmap) {
    val brush = ShaderBrush(smoothImageShader(image))
}

internal fun DrawScope.drawSheet(
    pose: SheetPose,
    sheet: Size,
    scale: Float,
    photo: Rect,
    front: DrawScope.(SheetCut) -> Unit,
    rear: DrawScope.(SheetCut) -> Unit,
) {
    val far = sheet.width + sheet.height
    val c = pose.edge
    val r = pose.radius
    val degrees = pose.phi * 180f / PI.toFloat()
    val area = Rect(Offset.Zero, sheet * scale)
    if (c > .5f) {
        withTransform({ scale(1 / scale, 1 / scale, Offset.Zero) }) {
            val cut = SheetCut(pose.phi, -far * scale, (c + SEAM) * scale, area, flat = true)
            val shadow = Path()
            val below = Rect(-.6f * scale, 0f, area.right + .6f * scale, area.bottom + .8f * scale)
            if (cut.outline(below, shadow)) drawPath(shadow, Pigments.EdgeShadow)
            front(cut)
        }
    }
    val top = wrap(pose, sheet)
    if (top <= 0f) return
    val reach = r * if (top > HALF_PI) 1f else sin(top)
    val low = if (top > HALF_PI) r * sin(top) else 0f
    val lift = (top / 2).coerceIn(0f, 1f)
    val rounded = Path().apply { addRoundRect(RoundRect(photo, CornerRadius(13f, 13f))) }
    clipPath(rounded) {
        withTransform({ rotate(degrees, Offset.Zero) }) {
            band(c + reach - .5f, c + reach + r * 1.5f, .42f * lift, far)
            if (low < 0f) band(c + low + .5f, c + low - r * 1.1f, .24f * lift, far)
        }
    }
    for (strip in sheetStrips(pose, sheet)) {
        val stretch = (strip.x1 - strip.x0) / (strip.s1 - strip.s0)
        if (!(abs(stretch) >= 1e-3f)) continue
        val seam = SEAM / abs(stretch)
        val shade = Pigments.CurveShade.copy(alpha = strip.shade)
        val cut =
            SheetCut(
                phi = pose.phi,
                from = (strip.s0 - seam) * scale,
                to = (strip.s1 + seam) * scale,
                sheet = area,
                flat = false,
                // Shade laid over the paper is smoothed a second time at the roll's edge, which
                // leaves a light rim there, so the back's own layers are darkened instead.
                shade = if (strip.rear) ColorFilter.tint(shade, BlendMode.SrcAtop) else null,
            )
        withTransform(
            {
                rotate(degrees, Offset.Zero)
                translate(strip.x0, 0f)
                scale(stretch, 1f, Offset.Zero)
                translate(-strip.s0, 0f)
                rotate(-degrees, Offset.Zero)
                scale(1 / scale, 1 / scale, Offset.Zero)
            },
        ) {
            if (strip.rear) {
                rear(cut)
            } else {
                front(cut)
                if (strip.shade > 0f) drawPath(cut.path, shade)
            }
        }
    }
}

private fun DrawScope.band(from: Float, to: Float, alpha: Float, far: Float) {
    drawRect(
        Brush.horizontalGradient(
            colors =
                listOf(
                    Pigments.RollShadow.copy(alpha = alpha),
                    Pigments.RollShadow.copy(alpha = 0f),
                ),
            startX = from,
            endX = to,
        ),
        topLeft = Offset(min(from, to), -far),
        size = Size(abs(to - from), 2 * far),
    )
}

internal fun DrawScope.drawBaked(image: ImageBitmap, scale: Float, alpha: Float = 1f) {
    withTransform({ scale(1 / scale, 1 / scale, Offset.Zero) }) {
        drawImage(image, alpha = alpha)
    }
}

internal fun DrawScope.drawSprite(image: ImageBitmap, area: Rect, alpha: Float) {
    if (alpha <= 0f) return
    withTransform(
        {
            translate(area.left, area.top)
            scale(area.width / image.width, area.height / image.height, Offset.Zero)
        },
    ) {
        drawImage(image, alpha = alpha, filterQuality = FilterQuality.Low)
    }
}

private fun DrawScope.drawSpriteCut(
    cut: SheetCut,
    sprite: SheetFill,
    area: Rect,
    alpha: Float,
    outline: Path,
) {
    if (alpha <= 0f || !cut.outline(area, outline)) return
    val across = area.width / sprite.image.width
    val down = area.height / sprite.image.height
    outline.translate(-area.topLeft)
    outline.transform(Matrix().apply { scale(1 / across, 1 / down) })
    withTransform(
        {
            translate(area.left, area.top)
            scale(across, down, Offset.Zero)
        },
    ) {
        drawPath(outline, sprite.brush, alpha)
    }
}

internal fun wordRects(line: PlaqueLine): List<Rect> {
    val words = wordsOf(line.text)
    val groups = line.chars.indices.groupBy { words[it] }.values.toList()
    val box = line.box
    return groups.mapIndexed { i, group ->
        val left =
            if (i == 0) box.left
            else (line.chars[group.first() - 1].box.right + line.chars[group.first()].box.left) / 2
        val right =
            if (i == groups.lastIndex) box.right
            else (line.chars[group.last()].box.right + line.chars[group.last() + 1].box.left) / 2
        Rect(left, box.top, right, box.bottom)
    }
}

// The paper and the slips, which follow the theme; the rest of the art does not.
internal class CharcoalRubbingPaper(
    val front: ImageBitmap,
    val back: ImageBitmap,
    val slip: ImageBitmap,
    val patch: ImageBitmap,
) {
    val frontFill = SheetFill(front)
    val backFill = SheetFill(back)
}

internal fun bakeSheetPaper(
    relief: CharcoalRubbingRelief,
    colors: CharcoalRubbingColors,
): CharcoalRubbingPaper =
    CharcoalRubbingPaper(
        front = bakePaper(relief, alpha = .86f, shading = 1.25f, shade = colors.paperShade),
        back = bakePaper(relief, alpha = .97f, shading = 0f, shade = colors.paperShade),
        slip = bakeSprite(paperColor(colors)),
        patch = bakeSprite(colors.page),
    )

// [live] charcoal is still being rubbed: a shader made from it would go stale.
internal class SheetCharcoal(
    val kept: ImageBitmap,
    val taken: ImageBitmap? = null,
    val live: Boolean = false,
) {
    val keptFill by lazy { SheetFill(kept) }
    val takenFill by lazy { taken?.let(::SheetFill) }
}

internal class LeavingWords(lines: List<PlaqueLine>, sheet: Size, taken: List<Int>) {
    private val leaves = letterLeaves(lines, sheet)
    val words: List<Pair<Rect, Float>> = taken.flatMap { line ->
        val starts = wordsOf(lines[line].text)
        wordRects(lines[line]).mapIndexed { i, rect ->
            rect to leaves[line][starts.indexOf(i)]
        }
    }
}

internal fun DrawScope.drawRubbingSheet(
    pose: SheetPose,
    sheet: Size,
    p: Float,
    scale: Float,
    lines: List<PlaqueLine>,
    washes: (line: Int) -> Float,
    charcoal: SheetCharcoal?,
    leaving: LeavingWords?,
    paper: CharcoalRubbingPaper,
    warm: SheetFill,
) {
    val part = Path()
    drawSheet(
        pose = pose,
        sheet = sheet,
        scale = scale,
        photo = photoRect(sheet),
        front = { cut ->
            drawPath(cut.path, paper.frontFill.brush)
            val washed = 1 - smooth(0f, .3f, p)
            for (line in lines.indices) {
                val area = lines[line].box.inflate(9f).scaled(scale)
                drawSpriteCut(cut, warm, area, eased(washes(line)) * washed, part)
            }
            if (charcoal == null) return@drawSheet
            if (charcoal.live) {
                // The curl is never rubbed, so all of it lies on the flat part.
                if (cut.flat) drawImage(charcoal.kept)
                return@drawSheet
            }
            drawPath(cut.path, charcoal.keptFill.brush)
            val taken = charcoal.takenFill ?: return@drawSheet
            for ((word, leave) in leaving?.words.orEmpty()) {
                val alpha = 1 - smooth(0f, .12f, (p - leave) / LETTER_FLIGHT)
                if (alpha > 0f && cut.outline(word.scaled(scale), part)) {
                    drawPath(part, taken.brush, alpha)
                }
            }
        },
        rear = { cut ->
            drawPath(cut.path, paper.backFill.brush, colorFilter = cut.shade)
            if (charcoal != null && !charcoal.live) {
                drawPath(
                    cut.path,
                    charcoal.keptFill.brush,
                    alpha = .2f,
                    colorFilter = cut.shade,
                )
            }
        },
    )
}

private fun Rect.scaled(by: Float) = Rect(left * by, top * by, right * by, bottom * by)

internal fun DrawScope.drawStick(
    stick: ImageBitmap,
    x: Float,
    y: Float,
    angle: Float,
    shown: Float,
) {
    if (shown <= .01f) return
    val grown = eased(shown)
    withTransform(
        {
            translate(x, y)
            rotate(angle * 180f / PI.toFloat(), Offset.Zero)
            scale(grown, grown, Offset.Zero)
        },
    ) {
        drawRoundRect(
            Pigments.StickShadow,
            topLeft = Offset(-22f, -3f),
            size = Size(46f, 13f),
            cornerRadius = CornerRadius(6f, 6f),
        )
        withTransform(
            {
                translate(-26f, -9f)
                scale(.5f, .5f, Offset.Zero)
            },
        ) {
            drawImage(stick)
        }
    }
}

// Each word is drawn twice, clipped to the photo and to everything else, so a letter crossing the
// edge is right on both sides.
internal fun DrawScope.drawFlyingWords(
    words: List<List<LetterFlight>>,
    atlas: CharcoalRubbingAtlas,
    photo: Rect,
    slip: ImageBitmap,
    patch: ImageBitmap,
    colors: CharcoalRubbingColors,
) {
    if (words.isEmpty()) return
    val rounded = Path().apply { addRoundRect(RoundRect(photo, CornerRadius(13f, 13f))) }
    // A rectangle this far in from the photo's sides clears its round corners too.
    val clear = photo.deflate(4f)
    val reaches = words.map { word -> word.fold(slipArea(word)) { all, it -> all.union(it.cell) } }
    for (inPhoto in listOf(true, false)) {
        val shown = words.filterIndexed { i, _ ->
            if (inPhoto) reaches[i].overlaps(photo) else !clear.holds(reaches[i])
        }
        if (shown.isEmpty()) continue
        clipPath(rounded, if (inPhoto) ClipOp.Intersect else ClipOp.Difference) {
            for (word in shown) {
                val first = word.first()
                val look = letterLook(inPhoto, first.q, colors)
                drawSprite(
                    if (inPhoto) slip else patch,
                    slipArea(word),
                    look.backingAlpha * first.visible,
                )
            }
            for (word in shown) {
                for (letter in word) {
                    drawGlyph(
                        atlas = atlas,
                        char = letter.char,
                        frame = (letter.t * (LETTER_FRAMES - 1)).roundToInt(),
                        x = letter.x,
                        baseline = letter.baseline,
                        cap = letter.cap,
                        color = letterLook(inPhoto, letter.q, colors).ink,
                        alpha = letter.alpha * letter.visible,
                    )
                }
            }
        }
    }
}

private fun slipArea(word: List<LetterFlight>): Rect {
    val first = word.first()
    val last = word.last()
    val middle = (first.baseline + last.baseline) / 2 - first.cap / 2
    val tall = first.cap + 22f + abs(first.baseline - last.baseline)
    return Rect(
        first.x - first.cap - 5f,
        middle - tall / 2,
        last.x + last.cap + 5f,
        middle + tall / 2,
    )
}

private fun Rect.union(other: Rect) =
    Rect(
        min(left, other.left),
        min(top, other.top),
        max(right, other.right),
        max(bottom, other.bottom),
    )

private fun Rect.holds(other: Rect) =
    other.left >= left && other.top >= top && other.right <= right && other.bottom <= bottom

@Preview(widthDp = 338, heightDp = 293)
@Composable
private fun PeelingSheetPreview() {
    SheetPreview(p = .3f)
}

@Preview(widthDp = 338, heightDp = 293)
@Composable
private fun RolledSheetPreview() {
    SheetPreview(p = .6f)
}

@Composable
private fun SheetPreview(p: Float) {
    val sheet = Size(338f, 293f)
    val measurer = rememberTextMeasurer()
    val font = plaqueFont()
    val colors = CharcoalRubbingColors.Light
    Canvas(Modifier.size(sheet.width.dp, sheet.height.dp).background(colors.page)) {
        val scale = 2f
        val texts =
            listOf("WREN MILL BRIDGE", "LAID BY HAND, 1887", "IT HAS OUTLASTED", "ELEVEN FLOODS")
        val relief = CharcoalRubbingRelief(bakePlaque(texts, measurer, font, sheet, scale))
        val all = texts.indices.toList()
        relief.restore(all)
        val (kept, taken) = relief.split(all)
        val pixels = density
        withTransform({ scale(pixels, pixels, Offset.Zero) }) {
            drawBaked(bakePhoto(relief), scale)
            drawRubbingSheet(
                pose = sheetPose(u = 1f, p = p, curl = 1f, sheet = sheet),
                sheet = sheet,
                p = p,
                scale = scale,
                lines = relief.lines,
                washes = { 1f },
                charcoal = SheetCharcoal(kept, taken),
                leaving = LeavingWords(relief.lines, sheet, all),
                paper = bakeSheetPaper(relief, colors),
                warm = SheetFill(bakeSprite(Pigments.Warm)),
            )
        }
    }
}

private const val HALF_PI = (PI / 2).toFloat()

// Abutting antialiased edges leave a faint line unless one overlaps the other.
private const val SEAM = .35f

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

private fun eased(t: Float) = if (t < .5f) 2 * t * t else 1 - (-2 * t + 2).let { it * it } / 2
