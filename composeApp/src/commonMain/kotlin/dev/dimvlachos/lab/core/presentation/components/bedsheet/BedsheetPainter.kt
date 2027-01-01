package dev.dimvlachos.lab.core.presentation.components.bedsheet

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import dev.dimvlachos.lab.core.presentation.canvas2d.smoothImageShader
import dev.dimvlachos.lab.core.presentation.components.singingglasses.drawTriangles
import dev.dimvlachos.lab.core.presentation.ui.BedsheetColors
import kotlin.math.max
import kotlin.math.min

private const val MostShadow = .85f

// What is made for one state of the cloth is kept until that state has changed: at rest, a redraw
// for the band or a dent makes only what they change.
private class Tints(size: Int) {
    val colours = IntArray(size)
    private var madeAt = -1

    inline fun at(version: Int, make: (IntArray) -> Unit): IntArray {
        if (version != madeAt) {
            madeAt = version
            make(colours)
        }
        return colours
    }
}

private class Spread(private val skin: BedsheetSkin) {
    val paint = Paint().apply { color = Color.White }
    val looks = FloatArray(skin.vertices * 2)
    var indices = ShortArray(0)
        private set

    private var image: ImageBitmap? = null
    private var rows: IntRange? = null
    private var byU = Float.NaN
    private var fromU = Float.NaN
    private var byV = Float.NaN
    private var fromV = Float.NaN

    fun take(picture: ImageBitmap) {
        if (picture === image) return
        image = picture
        paint.shader = smoothImageShader(picture)
    }

    fun cover(range: IntRange) {
        if (range == rows) return
        rows = range
        indices = skin.indices.copyOfRange(range.first, range.last + 1)
    }

    fun lay(byU: Float, fromU: Float, byV: Float, fromV: Float) {
        val same = byU == this.byU && fromU == this.fromU && byV == this.byV && fromV == this.fromV
        if (same) return
        this.byU = byU
        this.fromU = fromU
        this.byV = byV
        this.fromV = fromV
        val places = skin.places
        var i = 0
        while (i < looks.size) {
            looks[i] = places[i] * byU + fromU
            looks[i + 1] = places[i + 1] * byV + fromV
            i += 2
        }
    }
}

internal class BedsheetPainter(private val skin: BedsheetSkin, private val colors: BedsheetColors) {
    private val lamps = BedsheetLamps(colors.ambient, colors.sun, colors.shine)
    private val bare by lazy { Tints(skin.vertices) }
    private val lights = Tints(skin.vertices)
    private val inks = Tints(skin.vertices)
    private val shades = Tints(skin.shadow.vertices)
    private val plain = Paint().apply { color = Color.White }
    private val linenSpread = Spread(skin)
    private val bandSpread = Spread(skin)
    private val printSpread = Spread(skin)
    private var readied: ImageBitmap? = null

    // A vertex colour and a picture only darken. The light above full, and the picture's
    // dimming, are put back after the two are multiplied.
    private val brighten =
        ColorFilter.colorMatrix(
            ColorMatrix().apply {
                val scale = colors.headroom / LinenDim
                setToScale(scale, scale, scale, 1f)
            },
        )

    init {
        linenSpread.paint.colorFilter = brighten
        bandSpread.paint.colorFilter = brighten
    }

    fun DrawScope.drawSheet(
        linen: BedsheetLinen?,
        weave: Float,
        band: Float,
        bandLeft: Float,
        print: ImageBitmap?,
        next: ImageBitmap? = null,
        bandFrom: Float = 0f,
        bandTo: Float = Float.MAX_VALUE,
    ) {
        drawShadow()
        drawIntoCanvas { canvas ->
            // The first draw of a picture loads it and may build its shader, which would hold up
            // the first frame of a throw. Under the linen nobody sees it.
            if (next != null && next !== readied) {
                readied = next
                drawPrint(canvas, next)
            }
            if (linen == null || weave < 1f) {
                val tints = bare.at(skin.lit) { skin.colours(lamps, 1f, it, colors.linen) }
                mesh(canvas, plain, tints, null, skin.indices)
            }
            if (linen != null && weave > 0f) {
                val tints = lights.at(skin.lit) { skin.colours(lamps, colors.headroom, it) }
                val scale = LinenScale.toFloat()
                linenSpread.take(linen.cloth)
                linenSpread.paint.alpha = weave.coerceAtMost(1f)
                linenSpread.lay(scale, 0f, scale, 0f)
                mesh(canvas, linenSpread.paint, tints, linenSpread.looks, skin.indices)
                val top = band - linen.bandHeight / 2
                val from = max(top - 1f, bandFrom)
                val to = min(top + linen.bandHeight + 1f, bandTo)
                if (!band.isNaN() && from < to) {
                    bandSpread.take(linen.band)
                    bandSpread.cover(skin.indicesBetween(from, to))
                    bandSpread.paint.alpha = weave.coerceAtMost(1f)
                    // The picture has a clear dp all round, which the clamping repeats outwards.
                    bandSpread.lay(scale, (1f - bandLeft) * scale, scale, (1f - top) * scale)
                    mesh(canvas, bandSpread.paint, tints, bandSpread.looks, bandSpread.indices)
                }
            }
            if (print != null) {
                readied = print
                drawPrint(canvas, print)
            }
        }
    }

    private fun DrawScope.drawPrint(canvas: Canvas, print: ImageBitmap) {
        val tints = inks.at(skin.lit) { skin.ink(lamps, colors.printShade, it) }
        printSpread.take(print)
        printSpread.cover(skin.indicesBetween(0f, print.height / density))
        printSpread.lay(print.width / skin.cloth.place.sheetWidth, 0f, density, 0f)
        mesh(canvas, printSpread.paint, tints, printSpread.looks, printSpread.indices)
    }

    fun DrawScope.drawShadow() {
        val tints = shades.at(skin.shadow.version, ::shade)
        drawIntoCanvas { canvas ->
            drawTriangles(
                canvas,
                skin.shadow.positions,
                null,
                tints,
                skin.shadow.vertices,
                skin.shadow.indices,
                skin.shadow.drawn,
                plain,
            )
        }
    }

    private fun mesh(
        canvas: Canvas,
        paint: Paint,
        tints: IntArray,
        looks: FloatArray?,
        indices: ShortArray,
    ) =
        drawTriangles(
            canvas,
            skin.positions,
            looks,
            tints,
            skin.vertices,
            indices,
            indices.size,
            paint,
        )

    private fun shade(out: IntArray) {
        val shadow = colors.shadow
        for (i in out.indices) {
            out[i] =
                argb(
                    min(skin.shadow.shade[i] * colors.shadowStrength, MostShadow),
                    shadow.red,
                    shadow.green,
                    shadow.blue,
                )
        }
    }
}
