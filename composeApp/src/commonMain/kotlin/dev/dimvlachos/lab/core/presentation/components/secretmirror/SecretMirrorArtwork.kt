package dev.dimvlachos.lab.core.presentation.components.secretmirror

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontFamily
import dev.dimvlachos.lab.core.presentation.canvas2d.Canvas2D
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.ui.SecretMirrorColors
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.pow

// Pixels kept round each bake, so clamped sampling carries the edge's own colour outward.
internal const val BakeBorder = 2

// scale is bitmap pixels to a dp. Both bitmaps have a BakeBorder.
internal class SecretMirrorArtwork(
    val page: ImageBitmap,
    val reflected: ImageBitmap,
    val scale: Float,
)

// The measurer sets text at a density of 1, so the card ignores the font scale: the text is the
// optical drawing.
internal fun bakeTextMask(
    measurer: TextMeasurer,
    family: FontFamily,
    name: String,
    amount: String,
    last: String,
    r: Float,
    scale: Float,
    ink: Color,
): ImageBitmap {
    val width = 2f * MirrorOptics.HalfWidth * r
    val height = (MirrorOptics.BlockBottom - MirrorOptics.BlockTop) * r
    val c =
        Canvas2D.create(
            ceil(width * scale).toInt() + 2 * BakeBorder,
            ceil(height * scale).toInt() + 2 * BakeBorder,
        )
    c.textMeasurer = measurer
    c.fonts = mapOf("sans" to family)
    c.textResolution = scale
    c.fillStyle = ink
    c.translate(BakeBorder.toFloat(), BakeBorder.toFloat())
    c.scale(scale, scale)

    fun line(text: String, size: Float, baseline: Float) {
        val asked = size * r
        c.font = "700 ${asked}px sans"
        val wide = c.measureText(text)
        val room = width - 4f
        if (wide > room) c.font = "700 ${asked * room / wide}px sans"
        c.fillText(text, 2f, baseline * r)
    }
    line(name, .172f, .16f)
    line(amount, .36f, .495f)
    line(last, .158f, .70f)
    return c.bitmap.also { it.freeze() }
}

internal fun bakeArtwork(
    layout: MirrorLayout,
    colors: SecretMirrorColors,
    density: Float,
    mask: (ink: Color) -> ImageBitmap,
): SecretMirrorArtwork {
    val scale = min(density, 3f)
    val ink = MirrorInkMesh(seed = 1).apply { shape(layout, account = 0, hide = 1f) }
    val page = bakePage(layout, ink, scale, colors.background, colors.paper, mask(colors.ink))
    // The brass's tint goes into the page it reflects, so a frame only samples. Round the card it
    // sees the screen, a shade down.
    val behind = colors.background.let { Color(it.red * .8f, it.green * .8f, it.blue * .8f) }
    val reflected =
        bakePage(
            layout,
            ink,
            scale,
            behind.throughBrass(colors.dark),
            colors.paper.throughBrass(colors.dark),
            mask(colors.ink.throughBrass(colors.dark)),
        )
    return SecretMirrorArtwork(page, reflected, scale)
}

private fun bakePage(
    layout: MirrorLayout,
    ink: MirrorInkMesh,
    scale: Float,
    around: Color,
    paper: Color,
    mask: ImageBitmap,
): ImageBitmap {
    val card = layout.card
    val image =
        ImageBitmap(
            ceil(card.width * scale).toInt() + 2 * BakeBorder,
            ceil(card.height * scale).toInt() + 2 * BakeBorder,
        )
    val canvas = Canvas(image)
    val paint = Paint().apply { color = around }
    canvas.drawRect(0f, 0f, image.width.toFloat(), image.height.toFloat(), paint)
    canvas.translate(BakeBorder.toFloat(), BakeBorder.toFloat())
    canvas.scale(scale, scale)
    paint.color = paper
    canvas.drawRect(0f, 0f, card.width, card.height, paint)
    MeshBatch(mask, perUnit = scale, origin = BakeBorder.toFloat())
        .draw(
            canvas,
            ink.mesh.positions,
            ink.mesh.texCoords,
            ink.mesh.indices.copyOf(ink.stripIndices),
        )
    return image.also { it.freeze() }
}

private fun Color.throughBrass(dark: Boolean): Color {
    fun channel(value: Float, brass: Float, lift: Float): Float {
        val tinted = value.pow(1.04f) * brass * 1.03f
        return (if (dark) tinted * 1.12f + lift else tinted).coerceIn(0f, 1f)
    }
    return Color(
        channel(red, 1f, .085f),
        channel(green, .865f, .062f),
        channel(blue, .60f, .03f),
    )
}
