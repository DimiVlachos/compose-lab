package dev.dimvlachos.lab.core.presentation.components.ribbedglass

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.ui.GlassGroove
import dev.dimvlachos.lab.core.presentation.ui.RibbedGlassColors
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal class GlassPrint(val photo: ImageBitmap, val at: Rect, val crop: Float)

private const val Flipped = 1.56f
private const val Narrowest = .5f
// A spot melts the ribs near it fully only once it is this big, so it comes and goes without a
// jump.
private const val SpotWhole = 18f

private const val LensCorner = 13f
private const val LensRim = 1.5f
private const val WindowRim = 5f

private const val CutShallow = 3.8f
private const val CutDeeper = 2.4f
private const val CutFlat = 5f

private const val ShadowReach = 30
private const val ShadowAcross = 5f
private const val ShadowDown = 8f
private const val ShadowTurn = 14

private fun smooth(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

internal class GlassBake(
    val ribWidth: Int,
    val corner: Float,
    val colors: RibbedGlassColors,
    val rib: ImageBitmap,
    val shadow: ImageBitmap,
)

internal fun ribWidth(pitch: Float, density: Float) = max(16, ceil(pitch * density).toInt())

internal fun bakeGlass(ribWidth: Int, corner: Float, colors: RibbedGlassColors) =
    GlassBake(
        ribWidth,
        corner,
        colors,
        rib = ribLight(ribWidth, colors),
        shadow = shadowOf(shadowInset(corner), corner, colors.dark),
    )

internal class RibbedGlassSimple {
    var bake: GlassBake? = null

    private var colors: RibbedGlassColors? = null
    private var filter: ColorFilter? = null
    private var ground = Color.Transparent

    private val cut = Path()
    private var cutFor = FloatArray(0)
    private val shape = Path()
    private val windows = Path()

    fun DrawScope.draw(
        part: GlassPart,
        pane: GlassPane,
        stageWidth: Float,
        colors: RibbedGlassColors,
        prints: List<GlassPrint>,
        appear: Float,
        through: DrawScope.() -> Unit,
    ) {
        if (colors !== this@RibbedGlassSimple.colors) prepare(colors)
        val (x, y, width, height) = pane.rect
        val corner = pane.corner[0]
        val bake = bakeFor(ribWidth(pane.pitch[0], density), corner, colors)
        drawShadow(x, y, width, height, corner, bake.shadow)
        shape.reset()
        shape.addRoundRect(
            RoundRect(
                x * density,
                y * density,
                (x + width) * density,
                (y + height) * density,
                CornerRadius(corner * density),
            ),
        )
        clipPath(shape) {
            drawRect(
                ground,
                Offset(x * density, y * density),
                Size(width * density, height * density),
            )
            drawRibs(part, pane, stageWidth, bake.rib, prints, appear)
            if (pane.lensHalf[0] > 0f && part == GlassPart.TabBar) drawLens(pane, colors)
            if (part == GlassPart.Door) drawWindows(pane, colors, through)
            drawCut(pane, colors)
        }
    }

    private fun bakeFor(ribWidth: Int, corner: Float, colors: RibbedGlassColors): GlassBake {
        bake
            ?.takeIf { it.ribWidth == ribWidth && it.corner == corner && it.colors === colors }
            ?.let {
                return it
            }
        return bakeGlass(ribWidth, corner, colors).also { bake = it }
    }

    private fun prepare(colors: RibbedGlassColors) {
        this.colors = colors
        val matrix = ColorMatrix().apply { setToSaturation(colors.saturation) }
        val wash = colors.tint.alpha
        val tint = floatArrayOf(colors.tint.red, colors.tint.green, colors.tint.blue)
        for (row in 0 until 3) {
            for (column in 0 until 3) matrix[row, column] *= 1 - wash
            matrix[row, 4] = tint[row] * wash * 255f
        }
        filter = ColorFilter.colorMatrix(matrix)
        val app = colors.app
        fun washed(row: Int) =
            (matrix[row, 0] * app.red +
                    matrix[row, 1] * app.green +
                    matrix[row, 2] * app.blue +
                    matrix[row, 4] / 255f)
                .coerceIn(0f, 1f)
        ground = Color(washed(0), washed(1), washed(2))
    }

    private fun DrawScope.drawRibs(
        part: GlassPart,
        pane: GlassPane,
        stageWidth: Float,
        light: ImageBitmap,
        prints: List<GlassPrint>,
        appear: Float,
    ) {
        val (x, y, width, height) = pane.rect
        val pitch = pane.pitch[0]
        val top = (y * density).roundToInt()
        val tall = ((y + height) * density).roundToInt() - top
        val ribs = ceil(width / pitch - .01f).toInt()
        for (i in 0 until ribs) {
            val left = x + i * pitch
            if (left >= stageWidth || left + pitch <= 0f) continue
            val centre = left + pitch / 2
            val amp = if (part == GlassPart.Door) 1f else melted(pane, centre)
            val read = pitch * (1 - (1 + Flipped) * amp)
            val half = max(abs(read), Narrowest) / 2
            val from = (centre - half).coerceIn(0f, max(0f, stageWidth - 2 * half))
            // Neighbours share these edges, so no gap can open between them.
            val near = (left * density).roundToInt()
            val far = ((left + pitch) * density).roundToInt()
            val strip: DrawScope.() -> Unit = {
                drawStrip(prints, from, from + 2 * half, y, y + height, near, far, appear)
            }
            if (read < 0f) {
                scale(-1f, 1f, Offset((near + far) / 2f, 0f), strip)
            } else {
                strip()
            }
            drawImage(
                light,
                dstOffset = IntOffset(near, top),
                dstSize = IntSize(far - near, tall),
                alpha = amp,
            )
        }
    }

    private fun melted(pane: GlassPane, x: Float): Float {
        var amp = 1f
        if (pane.lensHalf[0] > 0f) {
            val a = pane.lens[0]
            val b = pane.lens[1]
            amp = smooth(-3f, 15f, max(min(a, b) - x, x - max(a, b)) - pane.lensHalf[0])
        }
        return min(amp, min(spared(pane.spot, x), spared(pane.fading, x)))
    }

    private fun spared(spot: FloatArray, x: Float): Float {
        val r = spot[2]
        if (r <= 0f) return 1f
        return 1 - (1 - smooth(-3f, 15f, abs(spot[0] - x) - r)) * min(1f, r / SpotWhole)
    }

    private fun DrawScope.drawStrip(
        prints: List<GlassPrint>,
        from: Float,
        to: Float,
        top: Float,
        bottom: Float,
        near: Int,
        far: Int,
        appear: Float,
    ) {
        val perDp = (far - near) / (to - from)
        val foot = min(bottom, size.height / density)
        for (print in prints) {
            val at = print.at
            val left = max(from, at.left)
            val right = min(to, at.right)
            val up = max(max(top, at.top), 0f)
            val down = min(foot, at.bottom)
            if (right <= left || down <= up) continue
            val a = near + ((left - from) * perDp).roundToInt()
            val b = near + ((right - from) * perDp).roundToInt()
            val c = (up * density).roundToInt()
            val d = (down * density).roundToInt()
            if (b <= a || d <= c) continue
            val photo = print.photo
            val across = min(photo.width.toFloat(), photo.height * at.width / at.height)
            val one = across / at.width
            val x = (photo.width - across) / 2 + (left - at.left) * one
            val y = (photo.height - at.height * one) * print.crop + (up - at.top) * one
            val w = ((right - left) * one).roundToInt().coerceIn(1, photo.width)
            val h = ((down - up) * one).roundToInt().coerceIn(1, photo.height)
            drawImage(
                photo,
                srcOffset =
                    IntOffset(
                        x.roundToInt().coerceIn(0, photo.width - w),
                        y.roundToInt().coerceIn(0, photo.height - h),
                    ),
                srcSize = IntSize(w, h),
                dstOffset = IntOffset(a, c),
                dstSize = IntSize(b - a, d - c),
                alpha = appear,
                colorFilter = filter,
            )
        }
    }

    private fun DrawScope.drawLens(pane: GlassPane, colors: RibbedGlassColors) {
        val a = min(pane.lens[0], pane.lens[1]) - pane.lensHalf[0]
        val b = max(pane.lens[0], pane.lens[1]) + pane.lensHalf[0]
        val at = Offset(a * density, (pane.lens[2] - pane.lensHalf[1]) * density)
        val extent = Size((b - a) * density, 2 * pane.lensHalf[1] * density)
        val corner = CornerRadius(LensCorner * density)
        drawRoundRect(colors.lens, at, extent, corner)
        drawRoundRect(colors.lensRim, at, extent, corner, Stroke(LensRim * density))
    }

    private fun DrawScope.drawWindows(
        pane: GlassPane,
        colors: RibbedGlassColors,
        through: DrawScope.() -> Unit,
    ) {
        windows.reset()
        for (spot in listOf(pane.spot, pane.fading)) {
            val (x, y, r) = spot
            if (r > 0f) windows.addOval(Rect(Offset(x, y) * density, r * density))
        }
        if (windows.isEmpty) return
        clipPath(windows) { through() }
        for (spot in listOf(pane.spot, pane.fading)) {
            val (x, y, r) = spot
            if (r <= 0f) continue
            drawCircle(
                colors.windowRim,
                r * density,
                Offset(x, y) * density,
                style = Stroke(min(WindowRim, r) * density),
            )
        }
    }

    private fun DrawScope.drawCut(pane: GlassPane, colors: RibbedGlassColors) {
        val (x, y, width, height) = pane.rect
        if (pane.edge == PaneEdge.Left) {
            drawRect(
                colors.cut,
                Offset(x * density, y * density),
                Size(CutFlat * density, height * density),
            )
            return
        }
        val pitch = pane.pitch[0]
        val down = if (pane.edge == PaneEdge.Top) 1f else -1f
        val key = floatArrayOf(width, pitch, down, density)
        if (!key.contentEquals(cutFor)) {
            cutFor = key
            val shallow = CutShallow * down * density
            val control = (CutShallow + 2 * CutDeeper) * down * density
            cut.reset()
            cut.moveTo(0f, 0f)
            cut.lineTo(0f, shallow)
            for (i in 0 until (width / pitch).roundToInt()) {
                cut.quadraticTo(
                    (i + .5f) * pitch * density,
                    control,
                    (i + 1) * pitch * density,
                    shallow,
                )
            }
            cut.lineTo(width * density, 0f)
            cut.close()
        }
        val edge = if (pane.edge == PaneEdge.Top) y else y + height
        translate(x * density, edge * density) { drawPath(cut, colors.cut) }
    }

    private fun DrawScope.drawShadow(
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        corner: Float,
        image: ImageBitmap,
    ) {
        val inset = shadowInset(corner)
        val end = ShadowReach + inset
        val from = intArrayOf(0, end, end + 1, image.width)
        val reach = ShadowReach.toFloat()
        val across = floatArrayOf(x - reach, x + inset, x + width - inset, x + width + reach)
        val down = floatArrayOf(y - reach, y + inset, y + height - inset, y + height + reach)
        for (row in 0 until 3) {
            for (column in 0 until 3) {
                // The middle is under the pane.
                if (row == 1 && column == 1) continue
                val left = (across[column] * density).roundToInt()
                val top = (down[row] * density).roundToInt()
                drawImage(
                    image,
                    srcOffset = IntOffset(from[column], from[row]),
                    srcSize = IntSize(from[column + 1] - from[column], from[row + 1] - from[row]),
                    dstOffset = IntOffset(left, top),
                    dstSize =
                        IntSize(
                            (across[column + 1] * density).roundToInt() - left,
                            (down[row + 1] * density).roundToInt() - top,
                        ),
                )
            }
        }
    }
}

private fun ribLight(wide: Int, colors: RibbedGlassColors): ImageBitmap {
    fun peak(t: Float, at: Float, before: Float, after: Float) =
        max(0f, 1 - abs(t - at) / if (t < at) before else after)
    val pixels =
        IntArray(wide) {
            val t = (it + .5f) / wide
            val groove = max(1 - t / .12f, (t - .86f) / .14f)
            if (groove > 0f) {
                GlassGroove.copy(alpha = colors.groove * groove).toArgb()
            } else {
                val glint =
                    colors.glint * peak(t, .25f, .09f, .09f) +
                        colors.farGlint * peak(t, .83f, .05f, .03f)
                Color.White.copy(alpha = glint).toArgb()
            }
        }
    return imageBitmapOf(pixels, wide, 1)
}

private fun shadowInset(corner: Float) = corner.roundToInt() + ShadowTurn

private fun shadowOf(inset: Int, corner: Float, dark: Boolean): ImageBitmap {
    val side = 2 * inset + 1
    val wide = side + 2 * ShadowReach
    val half = side / 2f
    val centre = ShadowReach + half
    fun away(x: Float, y: Float, round: Float): Float {
        val dx = abs(x - centre) - half + round
        val dy = abs(y - centre) - half + round
        val past = max(dx, 0f) * max(dx, 0f) + max(dy, 0f) * max(dy, 0f)
        return sqrt(past) + min(max(dx, dy), 0f) - round
    }
    val pixels =
        IntArray(wide * wide) {
            val x = it % wide + .5f
            val y = it / wide + .5f
            val thrown = away(x - ShadowAcross, y - ShadowDown, corner + 4)
            val cast = .34f * exp(-max(thrown + 9, 0f) * .13f) * smooth(22f, 14f, thrown)
            val close = .30f * exp(-max(away(x, y, corner), 0f) * .42f)
            val shade = max(cast, close) * if (dark) 1.5f else 1f
            Color.Black.copy(alpha = min(shade, .6f)).toArgb()
        }
    return imageBitmapOf(pixels, wide, wide)
}
