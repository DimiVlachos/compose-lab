package dev.dimvlachos.lab.core.presentation.components.secretmirror

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import dev.dimvlachos.lab.core.presentation.canvas2d.freeze
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.ui.SecretMirrorBrass
import dev.dimvlachos.lab.core.presentation.ui.SecretMirrorColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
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
import kotlin.math.sqrt

/** [trend] runs from 0 to 1, oldest first, and [spokenAmount] is what a screen reader says. */
public data class MirrorAccount(
    public val name: String,
    public val shortName: String,
    public val amount: String,
    public val spokenAmount: String,
    public val lastPlace: String,
    public val lastAmount: String,
    public val trend: List<Float>,
    public val owed: Boolean,
)

internal data class MirrorWords(
    val title: String,
    val bank: String,
    val hint: String,
    val actions: List<String>,
    val tabs: List<String>,
)

// Pixels kept round each bake, so clamped sampling carries the edge's own colour outward.
internal const val BakeBorder = 2

internal const val CardCorner = 22f
internal const val CardShadowMargin = 30f

private const val DecoyName = "Harbor Reserve Fund"
private const val DecoyAmount = "$25,367.49"
private const val DecoyLast = "Mill Street Deli  −$27"

private const val BlockHeight = MirrorOptics.BlockBottom - MirrorOptics.BlockTop
private const val BlockGap = .14f
internal const val NameBaseline = .16f
internal const val AmountBaseline = .495f
internal const val LastBaseline = .70f

// Four text blocks, one for each account and the decoy's last. A block holds the name and the last
// line, and shift dp below them the balance on its own, since the two are inked differently.
internal class MirrorBlocks(val images: List<ImageBitmap>, val shift: Float, val scale: Float)

internal class MirrorRow(
    val name: TextLayoutResult,
    val amount: TextLayoutResult,
    val last: TextLayoutResult,
)

internal class MirrorLabel(val image: ImageBitmap, val baseline: Float)

internal class MirrorScenery(
    val title: TextLayoutResult,
    val bank: TextLayoutResult,
    val hint: TextLayoutResult,
    val actions: List<TextLayoutResult>,
    val tabs: List<TextLayoutResult>,
)

// All that needs the text engine. rows are laid out blocks.scale pixels to a dp, scenery density.
internal class MirrorText(
    val blocks: MirrorBlocks,
    val rows: List<MirrorRow>,
    val labels: List<MirrorLabel>,
    val scenery: MirrorScenery,
    val trends: List<List<Float>>,
    val density: Float,
)

// x and baseline are in the canvas's units, and k of the layout's pixels make one.
internal fun Canvas.drawLine(
    text: TextLayoutResult,
    x: Float,
    baseline: Float,
    k: Float,
    color: Color,
) {
    save()
    translate(x, baseline)
    scale(1f / k, 1f / k)
    translate(0f, -text.firstBaseline)
    text.multiParagraph.paint(this, color)
    restore()
}

// The measurer sets text at a density of 1, so the card ignores the font scale: the text is the
// optical drawing.
internal fun setMirrorText(
    measurer: TextMeasurer,
    family: FontFamily,
    accounts: List<MirrorAccount>,
    words: MirrorWords,
    colors: SecretMirrorColors,
    layout: MirrorLayout,
    density: Float,
): MirrorText {
    val scale = min(density, 3f)
    val r = layout.r

    fun set(text: String, size: Float, bold: Boolean, k: Float, spacing: Float = 0f) =
        measurer.measure(
            text,
            TextStyle(
                fontFamily = family,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
                fontSize = (size * k).sp,
                letterSpacing = (spacing * k).sp,
            ),
            softWrap = false,
            maxLines = 1,
        )

    fun fitted(text: String, size: Float): TextLayoutResult {
        val asked = size * r
        val first = set(text, asked, true, scale)
        val wide = first.multiParagraph.getLineWidth(0) / scale
        val room = 2f * MirrorOptics.HalfWidth * r - 4f
        return if (wide <= room) first else set(text, asked * room / wide, true, scale)
    }

    fun row(name: String, amount: String, last: String) =
        MirrorRow(fitted(name, .172f), fitted(amount, .36f), fitted(last, .158f))

    val rows = accounts.map { row(it.name, it.amount, "${it.lastPlace}  ${it.lastAmount}") }
    val shift = (BlockHeight + BlockGap) * r
    val width = ceil(2f * MirrorOptics.HalfWidth * r * scale).toInt() + 2 * BakeBorder
    val height = ceil((shift + BlockHeight * r) * scale).toInt() + 2 * BakeBorder
    val images =
        (rows + row(DecoyName, DecoyAmount, DecoyLast)).map { line ->
            ImageBitmap(width, height).also { image ->
                val canvas = Canvas(image)
                canvas.translate(BakeBorder.toFloat(), BakeBorder.toFloat())
                canvas.scale(scale, scale)
                canvas.drawLine(line.name, 2f, NameBaseline * r, scale, colors.ink)
                canvas.drawLine(line.last, 2f, LastBaseline * r, scale, colors.ink)
                canvas.drawLine(line.amount, 2f, shift + AmountBaseline * r, scale, colors.ink)
                image.freeze()
            }
        }
    val labels = accounts.map { account ->
        val text = set(account.shortName, max(10f, r * .16f), true, scale, spacing = 1.5f)
        val image = ImageBitmap(text.size.width + 2, text.size.height)
        Canvas(image).drawLine(text, 1f, text.firstBaseline, 1f, colors.ink)
        image.freeze()
        MirrorLabel(image, text.firstBaseline)
    }
    val scenery =
        MirrorScenery(
            title = set(words.title, 25f, true, density),
            bank = set(words.bank, 12.5f, false, density),
            hint = set(words.hint, 12.5f, false, density),
            actions = words.actions.map { set(it, 13.5f, true, density) },
            tabs = words.tabs.mapIndexed { i, tab -> set(tab, 11f, i == 0, density) },
        )
    return MirrorText(
        MirrorBlocks(images, shift, scale),
        rows,
        labels,
        scenery,
        accounts.map { it.trend },
        density,
    )
}

private const val ProfileWidths = 96
private const val WidestLine = 1.6f
private const val OpenLine = .84f
private const val GrowthSteps = 64

// One hatch pitch from top to bottom and every line width from left to right, its edges softened.
private fun lineProfile(height: Int, ink: Color): ImageBitmap {
    val soft = 2f / height
    val pixels = IntArray(ProfileWidths * height)
    for (y in 0 until height) {
        val off = abs((y + .5f) / height - .5f) * 2f
        for (x in 0 until ProfileWidths) {
            val width = x * WidestLine / (ProfileWidths - 1)
            val cover =
                (1f - smoothstep(width - soft, width + soft, off)) * smoothstep(0f, .06f, width)
            pixels[y * ProfileWidths + x] = argb(ink.red, ink.green, ink.blue, cover)
        }
    }
    return imageBitmapOf(pixels, ProfileWidths, height)
}

internal class MirrorInkBrush(
    private val blocks: MirrorBlocks,
    ink: Color,
    private val r: Float,
) {
    private val pitch = r * Pitch
    private val tall = max(8, ceil(pitch * blocks.scale).toInt())
    private val profile = lineProfile(tall, ink)
    private val columnsPerWidth = (ProfileWidths - 1) / WidestLine
    private val hatch =
        MeshBatch(
            MeshTexture(
                profile,
                columnsPerWidth,
                tall.toFloat(),
                .5f - HatchLean * columnsPerWidth,
                0f,
                repeatsDown = true,
            ),
            through = null,
        )
    private val names =
        blocks.images.map {
            MeshBatch(it, blocks.scale, BakeBorder.toFloat())
        }
    private val balances =
        blocks.images.map {
            MeshTexture(
                it,
                blocks.scale,
                blocks.scale,
                BakeBorder.toFloat(),
                BakeBorder + blocks.shift * blocks.scale,
            )
        }

    private val cuts = List(blocks.images.size) { arrayOfNulls<MeshBatch>(GrowthSteps + 1) }

    // A shader fixes the line width a balance is cut to, so growth goes in steps too small to see
    // and each step's batch is kept. Otherwise a turn makes native objects on every frame.
    fun balance(block: Int, growth: Float): MeshBatch {
        val step = (growth * GrowthSteps).roundToInt()
        return cuts[block][step] ?: cut(block, step).also { cuts[block][step] = it }
    }

    // Every vertex of a balance looks at the one column of the profile with the same width.
    private fun cut(block: Int, step: Int): MeshBatch {
        val width = lerp(WidestLine, OpenLine, step / GrowthSteps.toFloat())
        val lines =
            MeshTexture(
                profile,
                1e-4f,
                tall / pitch,
                width * columnsPerWidth + .5f,
                MirrorOptics.BlockTop * r * tall / pitch,
                repeatsDown = true,
            )
        return MeshBatch(balances[block], lines)
    }

    fun draw(canvas: Canvas, ink: MirrorInkMesh, account: Int, growth: Float) {
        val mesh = ink.mesh
        if (growth > 0f) {
            hatch.draw(
                canvas,
                mesh.positions,
                ink.lines,
                mesh.indices,
                smoothstep(0f, .3f, growth),
            )
        }
        fun lay(block: Int, indices: ShortArray) {
            if (indices.isEmpty()) return
            balance(block, growth).draw(canvas, mesh.positions, mesh.texCoords, indices)
            names[block].draw(
                canvas,
                mesh.positions,
                mesh.texCoords,
                indices,
                lerp(.74f, .86f, growth),
            )
        }
        lay(account, ink.flats)
        lay(blocks.images.lastIndex, ink.pleats)
    }
}

// labelScale is the label's pixels to a dp; the rest is in dp.
internal fun Canvas.drawRing(
    foot: Offset,
    r: Float,
    label: MirrorLabel,
    labelScale: Float,
    ink: Color,
) {
    drawRingLines(foot, r, ink)
    val corner = label.corner(foot, r, labelScale)
    save()
    translate(corner.x, corner.y)
    scale(1f / labelScale, 1f / labelScale)
    drawImage(label.image, Offset.Zero, Paint().apply { alpha = NameAlpha })
    restore()
}

private const val NameAlpha = .8f

private fun MirrorLabel.corner(foot: Offset, r: Float, scale: Float) =
    foot + Offset(.75f - image.width / scale / 2f, r * .055f - baseline / scale)

private fun Canvas.drawRingLines(foot: Offset, r: Float, ink: Color) {
    val line = Paint().apply { style = PaintingStyle.Stroke }
    fun oval(share: Float, width: Float, alpha: Float) {
        line.color = ink.copy(alpha = alpha)
        line.strokeWidth = width
        val x = r * share
        val y = r * MirrorOptics.Squash * share
        drawOval(foot.x - x, foot.y - y, foot.x + x, foot.y + y, line)
    }
    oval(.97f, 1.2f, .7f)
    oval(.91f, .6f, .4f)
}

// A ring as it sweeps on. Android's OpenGL renderer rasterises an arc on the CPU and uploads it as
// a new texture whenever its sweep changes, so the arcs are uncovered from a picture instead.
internal class MirrorRingBrush(
    private val foot: Offset,
    private val r: Float,
    label: MirrorLabel,
    scale: Float,
    ink: Color,
) {
    private val lines = run {
        val half = Offset(r, r * MirrorOptics.Squash)
        // The picture starts on a whole pixel of the page, so the ring stays put when the page
        // takes over from it.
        val left = floor((foot.x - half.x) * scale) - 1f
        val top = floor((foot.y - half.y) * scale) - 1f
        val image =
            ImageBitmap(
                ceil(half.x * 2f * scale).toInt() + 3,
                ceil(half.y * 2f * scale).toInt() + 3,
            )
        val canvas = Canvas(image)
        canvas.translate(-left, -top)
        canvas.scale(scale, scale)
        canvas.drawRingLines(foot, r, ink)
        image.freeze()
        MeshBatch(MeshTexture(image, scale, scale, -left, -top), through = null)
    }

    private val name = run {
        val corner = label.corner(foot, r, scale)
        MeshBatch(
            MeshTexture(label.image, scale, scale, -corner.x * scale, -corner.y * scale),
            through = null,
        )
    }

    // swept is in turns, and passes 1 by FanEdge when the ring is whole.
    fun draw(canvas: Canvas, fan: MirrorFanMesh, swept: Float) {
        val at = fan.positions
        fan.shape(foot, r * 1.02f, MirrorOptics.Squash, swept - FanEdge)
        lines.draw(canvas, at, at, fan.solid)
        fan.soft.forEachIndexed { n, wedge ->
            lines.draw(canvas, at, at, wedge, smoothstep(1f, 0f, (n + .5f) / fan.soft.size))
        }
        fan.shape(foot, r, 1f, swept)
        name.draw(canvas, at, at, fan.solid, NameAlpha)
    }
}

// A picture of part of the mirror at its full size. left and top are dp from its foot, and pixel is
// the dp one of the picture's pixels covers.
internal class MirrorSprite(
    val image: ImageBitmap,
    val left: Float,
    val top: Float,
    val pixel: Float,
)

internal class MirrorSprites(
    // Over the reflection: it darkens by its alpha and adds its colour.
    val shade: MirrorSprite,
    val gleam: MirrorSprite,
    val lid: MirrorSprite,
    val shadow: MirrorSprite,
)

private fun sprite(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    scale: Float,
    colour: (x: Float, y: Float) -> Int,
): MirrorSprite {
    val width = ceil((right - left) * scale).toInt()
    val height = ceil((bottom - top) * scale).toInt()
    val pixels = IntArray(width * height)
    for (j in 0 until height) {
        val y = top + (j + .5f) / scale
        for (i in 0 until width) pixels[j * width + i] = colour(left + (i + .5f) / scale, y)
    }
    return MirrorSprite(imageBitmapOf(pixels, width, height), left, top, 1f / scale)
}

private fun argb(red: Float, green: Float, blue: Float, alpha: Float): Int {
    fun byte(value: Float) = (value.coerceIn(0f, 1f) * 255f).roundToInt()
    return byte(alpha) shl 24 or (byte(red) shl 16) or (byte(green) shl 8) or byte(blue)
}

private fun gauss(x: Float, at: Float, width: Float): Float {
    val off = (x - at) / width
    return exp(-off * off)
}

private fun chance(n: Float): Float {
    val x = sin(n * 91.7) * 4375.5
    return (x - floor(x)).toFloat()
}

private fun ripple(x: Float): Float {
    val cell = floor(x)
    return lerp(chance(cell), chance(cell + 1f), smoothstep(0f, 1f, x - cell))
}

private fun mix(from: Color, to: Color, t: Float): Color =
    Color(lerp(from.red, to.red, t), lerp(from.green, to.green, t), lerp(from.blue, to.blue, t))

private val HalfTurn = (PI / 2).toFloat()

private fun bodySprites(
    r: Float,
    scale: Float,
    colors: SecretMirrorColors,
): Pair<MirrorSprite, MirrorSprite> {
    val px = 1f / scale
    val drop = if (colors.dark) .65f else 1f
    val rim = SecretMirrorBrass.Rim
    val shine = SecretMirrorBrass.Highlight
    val paper = colors.paper.throughBrass(colors.dark)

    class At(val shade: Int, val gleam: Int)

    fun at(x: Float, y: Float): At? {
        val u = x / r
        val off = abs(u)
        val side = 1f - smoothstep(1f - 1.2f * px / r, 1f + .3f * px / r, off)
        val round = sqrt(max(0f, 1f - u * u))
        val foot = MirrorOptics.Squash * r * round
        val top = -MirrorOptics.Height * r
        val cover = if (y < top) 0f else smoothstep(foot + .6f * px, foot - .6f * px, y) * side
        if (cover <= 0f) return null

        val flat = flatAt(u.coerceIn(-.9985f, .9985f))
        val chord = MirrorFlat(flat)
        val below = max(0f, (MirrorOptics.Squash * r * chord.depth(u) - y) / MirrorOptics.Squash)
        var keep = lerp(.62f, 1f, smoothstep(0f, .2f, below / r)).pow(1.04f)
        keep *= min(1f, 1f + .05f * (chance(flat + 40f) - .5f))
        val turned = (1f - round).pow(3)
        val tint = turned * .85f
        keep *= 1f - tint
        var red = rim.red * drop * tint
        var green = rim.green * drop * tint
        var blue = rim.blue * drop * tint

        val z = (foot - y) / (MirrorOptics.Height * r)
        val banded = max(smoothstep(.030f, .024f, z), smoothstep(.945f, .951f, z))
        val band =
            mix(
                SecretMirrorBrass.BandLow,
                SecretMirrorBrass.BandHigh,
                .5f + .5f * sin(u * 5.2f - 1.9f),
            )
        val dim = lerp(1f, .7f, turned)
        keep *= 1f - banded
        red = lerp(red, band.red * dim, banded)
        green = lerp(green, band.green * dim, banded)
        blue = lerp(blue, band.blue * dim, banded)

        val seam = 1f - .35f * (gauss(z, .036f, .006f) + gauss(z, .94f, .006f))
        keep *= seam
        red *= seam
        green *= seam
        blue *= seam

        val light =
            (.30f * gauss(u, -.905f, .035f) +
                .13f * gauss(u, .93f, .03f) +
                .055f * gauss(u, -.66f, .1f)) * drop * (1f - banded) * seam
        val bright = light * max(shine.red, max(shine.green, shine.blue))
        val gleam =
            if (bright <= 0f) 0 else argb(shine.red, shine.green, shine.blue, bright * cover)

        // The mesh stops just inside the outline, so the rim is painted whole, on brassed paper.
        val shade =
            if (off > 1f - .012f) {
                argb(
                    keep * paper.red + red,
                    keep * paper.green + green,
                    keep * paper.blue + blue,
                    cover,
                )
            } else {
                val dark = (1f - keep) * cover
                if (dark <= 0f) 0
                else argb(red * cover / dark, green * cover / dark, blue * cover / dark, dark)
            }
        return At(shade, gleam)
    }

    val margin = 2f * px
    val left = -r - margin
    val top = -MirrorOptics.Height * r - margin
    val bottom = MirrorOptics.Squash * r + margin
    val shade = sprite(left, top, -left, bottom, scale) { x, y -> at(x, y)?.shade ?: 0 }
    val gleam = sprite(left, top, -left, bottom, scale) { x, y -> at(x, y)?.gleam ?: 0 }
    return shade to gleam
}

internal fun sheenTexture(): MeshTexture {
    val pixels =
        IntArray(SheenStops * SheenRows) {
            val stop = it % SheenStops
            val row = it / SheenStops
            val t = (stop - SheenStops / 2) / 2f
            val out = stop == 0 || stop == SheenStops - 1 || row == 0 || row == SheenRows - 1
            val sheen = SecretMirrorBrass.Sheen
            argb(sheen.red, sheen.green, sheen.blue, if (out) 0f else .5f * exp(-t * t))
        }
    return MeshTexture(imageBitmapOf(pixels, SheenStops, SheenRows), 1f, 1f, 0f, 0f)
}

private fun lidSprite(r: Float, scale: Float, dark: Boolean): MirrorSprite {
    val px = 1f / scale
    val soft = px / (r * MirrorOptics.Squash)
    val top = -MirrorOptics.Height * r
    val margin = 2f * px
    val tall = MirrorOptics.Squash * r + margin
    return sprite(-r - margin, top - tall, r + margin, top + tall, scale) { x, y ->
        val qx = x / r
        val qy = (y - top) / (r * MirrorOptics.Squash)
        val from = hypot(qx, qy)
        val disc = 1f - smoothstep(1f - soft, 1f + .6f * soft, from)
        val side = 1f - smoothstep(1f - 1.2f * px / r, 1f + .3f * px / r, abs(qx))
        if (disc * side <= 0f) return@sprite 0

        val angle = atan2(qy, qx)
        val anvil = abs(cos(angle - .95f)).pow(7) + .55f * abs(cos(angle + .55f)).pow(12)
        val brushed = ripple(from * r * 1.7f) * .09f - .045f
        var colour =
            mix(
                SecretMirrorBrass.LidLow,
                SecretMirrorBrass.LidHigh,
                (.24f + .70f * anvil + brushed).coerceIn(0f, 1f),
            )
        val bevel =
            mix(
                SecretMirrorBrass.BevelLow,
                SecretMirrorBrass.BevelHigh,
                .5f - .5f * sin(angle + .5f),
            )
        colour = mix(colour, bevel, smoothstep(.90f, .93f, from) * .75f)
        var keep = 1f - .38f * gauss(from, .90f, .014f)

        // The engraved eye says what the mirror is for.
        val almond = .34f * (1f - qx * qx / (.52f * .52f))
        val edge = abs(abs(qy) - max(almond, 0f))
        val stroke = if (abs(qx) > .53f) 0f else 1f - smoothstep(.028f, .028f + 1.6f * soft, edge)
        val pupil = 1f - smoothstep(.15f, .15f + 1.6f * soft, from)
        keep *= 1f - .55f * max(stroke, pupil)
        if (dark) keep *= .86f
        argb(colour.red * keep, colour.green * keep, colour.blue * keep, disc * side)
    }
}

private fun shadowSprite(r: Float, dark: Boolean): MirrorSprite {
    val across = .86f / hypot(.86f, .5f)
    val down = -.5f / hypot(.86f, .5f)
    val strength = if (dark) 1.35f else 1f
    val squashed = r * MirrorOptics.Squash
    return sprite(-1.3f * r, -2.35f * squashed, 3f * r, 1.3f * squashed, 1f) { x, y ->
        val qx = x / r
        val qy = y / squashed
        val contact = .5f * (1f - smoothstep(.86f, 1.22f, hypot(qx, qy)))
        val along = (qx * across + qy * down).coerceIn(0f, 1.9f)
        val from = hypot(qx - across * along, qy - down * along)
        val cast =
            .26f * (1f - smoothstep(.55f, 1.12f + .1f * along, from)) * (1f - .55f * along / 1.9f)
        argb(0f, 0f, 0f, max(contact, cast) * strength)
    }
}

private fun cardShadow(width: Float, height: Float, dark: Boolean): ImageBitmap {
    val w = ceil(width + 2f * CardShadowMargin).toInt()
    val h = ceil(height + 2f * CardShadowMargin).toInt()
    val corner = 24f
    val halfX = width / 2f - 4f - corner
    val halfY = height / 2f - 4f - corner
    val pixels = IntArray(w * h)
    for (j in 0 until h) {
        val y = j + .5f - CardShadowMargin - height / 2f - 7f
        for (i in 0 until w) {
            val x = i + .5f - CardShadowMargin - width / 2f
            val qx = abs(x) - halfX
            val qy = abs(y) - halfY
            val out = hypot(max(qx, 0f), max(qy, 0f)) + min(max(qx, qy), 0f) - corner
            val past = max(out, 0f)
            val alpha = .2f * exp(-past * past / 170f) * if (dark) 1.7f else 1f
            pixels[j * w + i] = argb(0f, 0f, 0f, alpha)
        }
    }
    return imageBitmapOf(pixels, w, h)
}

private fun grain(x: Float, y: Float): Float {
    val cellX = floor(x)
    val cellY = floor(y)
    val tx = smoothstep(0f, 1f, x - cellX)
    val ty = smoothstep(0f, 1f, y - cellY)
    fun corner(i: Int, j: Int): Float {
        var h = i * 374761393 + j * 668265263
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFFFF) / 65535f
    }
    val i = cellX.toInt()
    val j = cellY.toInt()
    return lerp(
        lerp(corner(i, j), corner(i + 1, j), tx),
        lerp(corner(i, j + 1), corner(i + 1, j + 1), tx),
        ty,
    )
}

private fun paperImage(width: Int, height: Int, scale: Float, paper: Color): ImageBitmap {
    val pixels = IntArray(width * height)
    for (j in 0 until height) {
        val y = (j - BakeBorder + .5f) / scale
        for (i in 0 until width) {
            val x = (i - BakeBorder + .5f) / scale
            val tooth =
                (grain(x * .9f, y * .35f) - .5f) * .018f +
                    (grain(x * 2.3f, y * 2.3f) - .5f) * .016f +
                    (grain(x * .035f, y * .035f) - .5f) * .02f
            val k = 1f + tooth * 1.6f
            pixels[j * width + i] = argb(paper.red * k, paper.green * k, paper.blue * k, 1f)
        }
    }
    return imageBitmapOf(pixels, width, height)
}

// The bitmaps of the card have scale pixels to a dp, and a BakeBorder, but the reflected one's
// border is reflectedBorder.
internal class SecretMirrorArtwork(
    val layout: MirrorLayout,
    val colors: SecretMirrorColors,
    val scale: Float,
    // The bare card lies under the ink while it moves and the hidden page is all there is at rest.
    // The brass samples a tinted copy of the page, faded into the screen round the card.
    val paper: ImageBitmap,
    val page: ImageBitmap,
    val reflected: ImageBitmap,
    val reflectedBorder: Int,
    val brush: MirrorInkBrush,
    val rings: List<MirrorRingBrush>,
    val sprites: MirrorSprites,
    val cardShadow: ImageBitmap,
)

// Software bitmaps and no text, so it may run on any thread.
internal fun bakeMirrorArtwork(
    layout: MirrorLayout,
    colors: SecretMirrorColors,
    blocks: MirrorBlocks,
    labels: List<MirrorLabel>,
): SecretMirrorArtwork {
    val scale = blocks.scale
    val card = layout.card
    val r = layout.r
    val width = ceil(card.width * scale).toInt() + 2 * BakeBorder
    val height = ceil(card.height * scale).toInt() + 2 * BakeBorder
    val paper = paperImage(width, height, scale, colors.paper)
    val brush = MirrorInkBrush(blocks, colors.ink, r)

    fun over(base: ImageBitmap, draw: Canvas.() -> Unit): ImageBitmap {
        val image = ImageBitmap(width, height)
        val canvas = Canvas(image)
        canvas.drawImage(base, Offset.Zero, Paint())
        canvas.translate(BakeBorder.toFloat(), BakeBorder.toFloat())
        canvas.scale(scale, scale)
        canvas.draw()
        return image
    }

    fun Canvas.hidden(overlap: Float) {
        for (account in layout.rings.indices) {
            val ink = MirrorInkMesh(seed = account + 1, overlap)
            ink.shape(layout, account, 1f)
            brush.draw(this, ink, account, inkGrowth(rowProgress(1f, account)))
        }
    }

    val page =
        over(paper) {
            layout.rings.forEachIndexed { i, foot ->
                drawRing(foot - card.topLeft, r, labels[i], scale, colors.ink)
            }
            hidden(overlap = 0f)
        }
    val seen = over(page) { hidden(overlap = 1.5f / (scale * r)) }
    val pixels = IntArray(width * height)
    seen.readPixels(pixels)
    val border = ceil(EdgeFade * max(card.width, card.height) * scale).toInt() + 1
    val reflected = seenThroughBrass(pixels, width, height, card, scale, border, colors)
    page.freeze()
    val (shade, gleam) = bodySprites(r, scale, colors)
    return SecretMirrorArtwork(
        layout = layout,
        colors = colors,
        scale = scale,
        paper = paper,
        page = page,
        reflected = reflected,
        reflectedBorder = border,
        brush = brush,
        rings =
            layout.rings.mapIndexed { i, foot ->
                MirrorRingBrush(foot - card.topLeft, r, labels[i], scale, colors.ink)
            },
        sprites =
            MirrorSprites(
                shade,
                gleam,
                lidSprite(r, scale, colors.dark),
                shadowSprite(r, colors.dark),
            ),
        cardShadow = cardShadow(card.width, card.height, colors.dark),
    )
}

// How much of the card, each side of its edge, fades into the screen in the brass. A hard edge
// would show there as a stair step for every flat.
private const val EdgeFade = .004f

// The brass's tint goes into the page it reflects, so a frame only samples. Round the card it sees
// the screen, a shade down.
private fun seenThroughBrass(
    page: IntArray,
    pageWidth: Int,
    pageHeight: Int,
    card: Rect,
    scale: Float,
    border: Int,
    colors: SecretMirrorColors,
): ImageBitmap {
    val steps =
        Array(256) {
            val value = it / 255f
            Color(value, value, value).throughBrass(colors.dark)
        }
    val red = IntArray(256) { (steps[it].red * 255f).roundToInt() shl 16 }
    val green = IntArray(256) { (steps[it].green * 255f).roundToInt() shl 8 }
    val blue = IntArray(256) { (steps[it].blue * 255f).roundToInt() }
    val behindRed = colors.background.red * .8f * 255f
    val behindGreen = colors.background.green * .8f * 255f
    val behindBlue = colors.background.blue * .8f * 255f

    fun onCard(at: Float) =
        smoothstep(-EdgeFade, EdgeFade, at) * smoothstep(1f + EdgeFade, 1f - EdgeFade, at)

    val width = ceil(card.width * scale).toInt() + 2 * border
    val height = ceil(card.height * scale).toInt() + 2 * border
    val pixels = IntArray(width * height)
    for (j in 0 until height) {
        val down = onCard((j - border + .5f) / scale / card.height)
        val row = (j - border + BakeBorder).coerceIn(0, pageHeight - 1)
        for (i in 0 until width) {
            val part = down * onCard((i - border + .5f) / scale / card.width)
            val column = (i - border + BakeBorder).coerceIn(0, pageWidth - 1)
            val pixel = page[row * pageWidth + column]
            pixels[j * width + i] =
                0xFF000000.toInt() or
                    red[lerp(behindRed, (pixel shr 16 and 0xFF).toFloat(), part).roundToInt()] or
                    green[lerp(behindGreen, (pixel shr 8 and 0xFF).toFloat(), part).roundToInt()] or
                    blue[lerp(behindBlue, (pixel and 0xFF).toFloat(), part).roundToInt()]
        }
    }
    return imageBitmapOf(pixels, width, height)
}

private fun Color.throughBrass(dark: Boolean): Color {
    fun channel(value: Float, brass: Float, lift: Float): Float {
        val tinted = value.pow(1.04f) * brass * 1.03f
        return (if (dark) tinted * 1.12f + lift else tinted).coerceIn(0f, 1f)
    }
    val tint = SecretMirrorBrass.Tint
    val lift = SecretMirrorBrass.Lift
    return Color(
        channel(red, tint.red, lift.red),
        channel(green, tint.green, lift.green),
        channel(blue, tint.blue, lift.blue),
    )
}
