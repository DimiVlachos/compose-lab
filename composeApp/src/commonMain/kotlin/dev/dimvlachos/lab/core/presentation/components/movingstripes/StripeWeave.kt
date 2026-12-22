package dev.dimvlachos.lab.core.presentation.components.movingstripes

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.ui.MovingStripesColors
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal interface MovingStripesClip {
    fun backdrop(g: Canvas2D, w: Float, h: Float)

    fun moment(g: Canvas2D, w: Float, h: Float, phase: Float)
}

internal class StripeWeave(
    val clip: MovingStripesClip,
    val grid: StripeGrid,
    val dark: Boolean,
    val rest: ImageBitmap,
    val lit: ImageBitmap,
    val print: ImageBitmap,
    val tape: ImageBitmap,
)

private val LitCurve = IntArray(256) { (255 * (1 - (1 - it / 255.0).pow(1.95))).roundToInt() }

private fun opaque(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

// Brighter and more saturated than the still, to make up for the dark lines over it.
internal fun stripeLit(argb: Int): Int {
    val r = argb shr 16 and 255
    val g = argb shr 8 and 255
    val b = argb and 255
    val luma = r * .3f + g * .59f + b * .11f
    fun lit(v: Int) = LitCurve[(luma + (v - luma) * 1.45f).roundToInt().coerceIn(0, 255)]
    return opaque(lit(r), lit(g), lit(b))
}

internal fun stripeRest(argb: Int, dark: Boolean): Int {
    val exposure = if (dark) .86f else .95f
    fun dim(v: Int) = (v * exposure).roundToInt()
    return opaque(dim(argb shr 16 and 255), dim(argb shr 8 and 255), dim(argb and 255))
}

// pixels is reused from one call to the next, so a caller that keeps it has to copy it.
internal fun drawStripeMoments(
    clip: MovingStripesClip,
    grid: StripeGrid,
    onMoment: (moment: Int, pixels: IntArray) -> Unit,
) {
    val s = grid.s
    val w = grid.cw / s
    val h = grid.ph / s
    val backdrop = Canvas2D.create(grid.cw, grid.ph)
    backdrop.scale(s, s)
    clip.backdrop(backdrop, w, h)
    val canvas = Canvas2D.create(grid.cw, grid.ph)
    val pixels = IntArray(grid.cw * grid.ph)
    repeat(grid.moments) { k ->
        canvas.setTransform(1f, 0f, 0f, 1f, 0f, 0f)
        canvas.drawImage(backdrop, 0f, 0f)
        canvas.setTransform(s, 0f, 0f, s, 0f, 0f)
        clip.moment(canvas, w, h, k.toFloat() / grid.moments)
        canvas.bitmap.readPixels(pixels)
        onMoment(k, pixels)
    }
}

internal suspend fun buildStripeWeave(
    clip: MovingStripesClip,
    grid: StripeGrid,
    dark: Boolean,
): StripeWeave {
    val context = currentCoroutineContext()
    val w = grid.cw
    val h = grid.ph
    val rest = IntArray(w * h)
    val lit = IntArray(w * h)
    drawStripeMoments(clip, grid) { k, pixels ->
        for (y in 0 until h) {
            context.ensureActive()
            for (x in 0 until w) {
                if (grid.momentAt(x, y) != k) continue
                val i = y * w + x
                rest[i] = stripeRest(pixels[i], dark)
                lit[i] = stripeLit(pixels[i])
            }
        }
    }
    // One repeat wider than the picture, so any offset within a repeat covers it.
    val printWidth = w + grid.moments * grid.slit * grid.gear
    val ink = MovingStripesColors.PrintInk.toArgb()
    val print =
        IntArray(printWidth * h) {
            if (grid.strip(it % printWidth, it / printWidth) == 0) 0 else ink
        }
    return StripeWeave(
        clip = clip,
        grid = grid,
        dark = dark,
        rest = imageBitmapOf(rest, w, h),
        lit = imageBitmapOf(lit, w, h),
        print = imageBitmapOf(print, printWidth, h),
        tape = stripeTape(grid),
    )
}

private fun stripeTape(grid: StripeGrid): ImageBitmap {
    val s = grid.s
    val canvas =
        Canvas2D.create(
            (StripeTapeDp * s).roundToInt(),
            (grid.ph + 2 * StripeOverhangDp * s).roundToInt(),
        )
    canvas.scale(s, s)
    val w = StripeTapeDp
    val h = grid.ph / s + 2 * StripeOverhangDp

    val paper = canvas.createLinearGradient(0f, 0f, w, 0f)
    paper.addColorStop(0f, "#f8efd6")
    paper.addColorStop(.7f, "#efe2c0")
    paper.addColorStop(1f, "#dccba2")
    canvas.fillStyle = paper
    canvas.fillRect(0f, 0f, w, h)

    var seed = 5L
    fun random(): Float {
        seed = seed * 16807 % 2147483647
        return (seed / 2147483647.0).toFloat()
    }
    repeat(260) {
        canvas.fillStyle = if (random() < .5f) "rgba(120,90,40,.07)" else "rgba(255,255,255,.22)"
        canvas.fillRect(random() * w, random() * h, .7f, 3 + random() * 9)
    }

    canvas.strokeStyle = "#7b5a2c"
    canvas.lineWidth = 2.2f
    canvas.lineCap = "round"
    canvas.lineJoin = "round"
    for (d in floatArrayOf(-5f, 3f)) {
        canvas.beginPath()
        canvas.moveTo(w / 2 + d + 4, h / 2 - 8)
        canvas.lineTo(w / 2 + d - 3, h / 2)
        canvas.lineTo(w / 2 + d + 4, h / 2 + 8)
        canvas.stroke()
    }
    canvas.fillStyle = "rgba(123,90,44,.55)"
    for (side in intArrayOf(-1, 1)) {
        for (i in 0 until 3) canvas.fillRect(w / 2 - 5, h / 2 + side * (26 + i * 5), 10f, 1.4f)
    }
    return canvas.bitmap.also { it.freeze() }
}
