package dev.dimvlachos.lab.core.presentation.components.leafveins

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.lerp as mixColours
import dev.dimvlachos.lab.core.presentation.canvas2d.smoothImageShader
import dev.dimvlachos.lab.core.presentation.shader.PixelShader
import dev.dimvlachos.lab.core.presentation.ui.LeafVeinsColors
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

internal class LeafFrame(
    val p: Float,
    val sap: FloatArray,
    val chosen: Int,
    val read: FloatArray,
    val scroll: Float,
)

// The arrays are of the exact length, as Skia copies longer ones at every draw.
internal class LeafBand(val stations: Int, val across: Int) {
    val vertices = stations * across
    val positions = FloatArray(vertices * 2)
    val colours = IntArray(vertices)
    private val indices = ShortArray((stations - 1) * (across - 1) * 6)

    init {
        var next = 0
        for (i in 0 until stations - 1) {
            for (j in 0 until across - 1) {
                val k = i * across + j
                for (vertex in
                    intArrayOf(k, k + 1, k + across, k + 1, k + across + 1, k + across)) {
                    indices[next++] = vertex.toShort()
                }
            }
        }
    }

    fun draw(canvas: Canvas, paint: Paint, texCoords: FloatArray? = null) =
        drawLeafMesh(
            canvas,
            positions,
            texCoords,
            colours,
            vertices,
            indices,
            indices.size,
            paint,
        )
}

private const val Clear = 0x00FFFFFF
private const val ShadowStrips = 26
private const val ShadowWider = 1.05f
private const val ShadowDrop = 9f
private const val VeinPieces = 28
private const val StemPieces = 12
private const val RimRows = 97

private class Rgb(colour: Color) {
    val r = colour.red
    val g = colour.green
    val b = colour.blue
}

private class Inks(colours: LeafVeinsColors) {
    val paper = Rgb(colours.paper)
    val text = Rgb(colours.text)
    val soft = Rgb(colours.soft)
    val accent = Rgb(colours.accent)
    val rule = Rgb(colours.rule)
    val light = Rgb(colours.leafLight)
    val deep = Rgb(colours.leafDeep)
    val warm = Rgb(colours.leafGold)
    val tint = Rgb(colours.tint)
    val vein = Rgb(colours.vein)
    val bone = Rgb(colours.skeleton)
    val boneWarm = Rgb(colours.skeletonGold)
    val label = Rgb(colours.label)
    val highlight = Rgb(colours.highlight)
}

// A colour being worked out, one channel after another, without making an object each time.
private class Mixing {
    var r = 0f
    var g = 0f
    var b = 0f

    fun set(colour: Rgb, scale: Float = 1f) {
        r = colour.r * scale
        g = colour.g * scale
        b = colour.b * scale
    }

    fun mix(colour: Rgb, t: Float) {
        r += (colour.r - r) * t
        g += (colour.g - g) * t
        b += (colour.b - b) * t
    }

    fun mix(other: Mixing, t: Float) {
        r += (other.r - r) * t
        g += (other.g - g) * t
        b += (other.b - b) * t
    }

    fun scale(by: Float) {
        r *= by
        g *= by
        b *= by
    }

    fun argb(alpha: Float): Int =
        (byte(alpha) shl 24) or (byte(r) shl 16) or (byte(g) shl 8) or byte(b)

    private fun byte(value: Float): Int = (value.coerceIn(0f, 1f) * 255f + .5f).toInt()
}

private class VeinBand(val section: Int, stations: Int) {
    val band = LeafBand(stations, 4)
    val corners = FloatArray(band.vertices * LeafCorner)
    val low = FloatArray(stations * LeafCorner)
    val high = FloatArray(stations * LeafCorner)
    val halfWidth = FloatArray(stations)
    val cell = IntArray(stations)
}

private class TextLine(val index: Int, val line: LeafLine) {
    val band = LeafBand(stationsOf(line), 2)
    val corners = FloatArray(band.vertices * LeafCorner)
}

// [atlas] has to be finished. [pose] before drawing, and draw from the draw phase only.
internal class LeafVeinsPainter(
    private val shape: LeafVeinsShape,
    private val bake: LeafBake,
    private val atlas: LeafAtlas,
    textMask: ImageBitmap,
    shader: PixelShader?,
    private val density: Float,
) {
    private val cells = bake.venation.cells
    private val mesh = bake.mesh
    private val blade = shader?.let { LeafBlade(shape, bake.maps!!, it) }
    private val finder = LeafCellFinder(cells)

    private var look = leafLook(0f, FloatArray(LeafSections), -1)
    private var colours = LeafVeinsColors.Light
    private var inks = Inks(colours)
    private var dark = false
    private var scroll = 0f
    private val sap = FloatArray(LeafSections)

    private val flesh = FloatArray(cells.count) { 1f }
    private val gold = FloatArray(cells.count)
    private val goldLayer = LeafGold(bake.box, cells)
    private var goldMap: ImageBitmap? = null
    private val readHundredths = IntArray(LeafSections) { -1 }
    private var fleshWash = -1f
    private val fleshSap = FloatArray(LeafSections)
    private var goldVersion = 0
    private var fleshVersion = 0

    private val plain = Paint().also { it.color = Color.White }
    private val solid = Paint()
    private val full = atlas.paint()
    private val half = atlas.paint(half = true)
    private val laceMask =
        bake.laceMask?.let { mask ->
            Paint().also {
                it.color = Color.White
                it.shader = smoothImageShader(mask)
            }
        }
    private val mask =
        Paint().also {
            it.color = Color.White
            it.shader = smoothImageShader(textMask)
        }
    private val cut =
        Paint().also {
            it.color = Color.White
            it.blendMode = BlendMode.DstIn
        }
    private val layer = Paint()
    private val glow = Paint()
    private var glowColours: LeafVeinsColors? = null

    private val meshPositions = FloatArray(mesh.vertices * 2)
    private var meshZ = Float.NaN
    private var meshScroll = Float.NaN
    private val boxCoords =
        FloatArray(mesh.vertices * 2) {
            val leaf = mesh.corners[it / 2 * LeafCorner + 2 + it % 2]
            (leaf - if (it % 2 == 0) bake.box.x else bake.box.y) * LaceScale
        }
    private val swell = FloatArray(if (blade == null) cells.count else 0)
    private val cellColours = IntArray(swell.size)
    private val laceColours = IntArray(swell.size)
    private val bladeColours = IntArray(if (blade == null) mesh.vertices else 0)
    private val threadColours = IntArray(bladeColours.size)
    private val textColours = IntArray(mesh.vertices)
    // What the cells' colours were last worked out from.
    private var keyedFlesh = -1
    private var keyedGold = -1
    private var keyedGreen = 0f
    private var keyedLace = 0f
    private var keyedDark = false
    private var keyedColours: LeafVeinsColors? = null
    private var bounds = Rect.Zero

    private val lines = shape.page.lines.mapIndexed { index, line -> textLine(index, line) }
    private val titles = if (shape.stage.wide) emptyList() else leafTitle()
    private val veins = sideVeins() + stem()

    private val shadow = LeafBand(RimRows, ShadowStrips + 1)
    private val shadowCorners = FloatArray(shadow.vertices * LeafCorner)
    private val shadowEdge = FloatArray(shadow.vertices)
    private val shadowCell = IntArray(shadow.vertices)

    private val rims = if (blade == null) listOf(Rim(-1), Rim(1)) else emptyList()
    private val midrib = if (blade == null) Midrib() else null

    private val mixed = Mixing()
    private val other = Mixing()

    init {
        val rows = sideRows(shape)
        for (cell in swell.indices) swell[cell] = meanSwell(cell, rows)
        layShadow()
    }

    // Over the whole cell, not at its centre: across a side vein the swell jumps from dark to
    // light.
    private fun meanSwell(cell: Int, rows: Array<FloatArray>): Float {
        fun swellUnder(x: Float, y: Float): Float {
            val v = y - shape.top
            val dx = x - shape.mx(v)
            val t = v - shape.sweep(min(abs(dx), shape.half))
            return swellAt(rows[if (dx < 0f) 0 else 1], shape.length, t)
        }
        var sum = 0f
        var whole = 0f
        eachPlace(cells, cell) { x, y, area ->
            sum += area * swellUnder(x, y)
            whole += area
        }
        return if (whole > 0f) sum / whole
        else swellUnder(cells.centres[2 * cell], cells.centres[2 * cell + 1])
    }

    fun headingAlpha(section: Int): Float =
        1f - .30f * look.dim * (1f - (sap[section] * 2.8f).coerceIn(0f, 1f))

    fun fleshOf(cell: Int): Float = flesh[cell]

    fun pose(frame: LeafFrame, colours: LeafVeinsColors, dark: Boolean) {
        look = leafLook(frame.p, frame.sap, frame.chosen)
        if (colours !== this.colours) {
            this.colours = colours
            inks = Inks(colours)
        }
        this.dark = dark
        scroll = frame.scroll
        frame.sap.copyInto(sap)
        poseGold(frame.read)
        poseFlesh()
    }

    private fun poseGold(read: FloatArray) {
        var changed = false
        for (i in readHundredths.indices) {
            val now = (read[i] * 100f).roundToInt()
            if (now != readHundredths[i]) {
                readHundredths[i] = now
                changed = true
            }
        }
        if (!changed) return
        goldVersion++
        goldMap = goldLayer.paint(read, gold)
    }

    private fun poseFlesh() {
        if (look.wash == fleshWash && sap.contentEquals(fleshSap)) return
        fleshWash = look.wash
        sap.copyInto(fleshSap)
        fleshVersion++
        for (cell in 0 until cells.count) {
            // The shader reads both times from its maps, which hold no more than 1.
            val washes = cells.washes[cell].coerceIn(0f, 1f)
            var most = smooth(0f, .17f, washes + .17f - look.wash * 1.2f)
            for (k in 0 until LeafSections) {
                val arrives = cells.sap[cell * LeafSections + k].coerceIn(0f, 1f)
                val reached = sap[k] * 1.16f - arrives
                most = max(most, smooth(0f, .13f, reached))
            }
            flesh[cell] = most
        }
    }

    // The leaf keeps to its column, [width] wide. The background runs from [left] to [right].
    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        left: Float = 0f,
        right: Float = width,
    ) {
        drawBackground(canvas, width, height, left, right)
        canvas.save()
        canvas.clipRect(0f, 0f, width, height)
        drawTitle(canvas)
        drawShadow(canvas)
        drawBlade(canvas)
        drawVeins(canvas)
        drawText(canvas, width, height)
        canvas.restore()
    }

    // Past the column lies the panel. One glow goes over both, so that it ends at neither side.
    fun drawBackground(
        canvas: Canvas,
        width: Float,
        height: Float,
        left: Float = 0f,
        right: Float = width,
    ) {
        solid.color = colours.paper
        canvas.drawRect(left, 0f, width, height, solid)
        if (right > width) {
            solid.color = colours.edge
            canvas.drawRect(width, 0f, right, height, solid)
        }
        val shown = 1f - look.z
        if (shown <= 0f) return
        if (glowColours !== colours) {
            glowColours = colours
            val reach = floatArrayOf(0f, .25f, .5f, .75f, 1f, 1.25f, 1.5f, 2f)
            glow.shader =
                RadialGradientShader(
                    Offset.Zero,
                    2f,
                    reach.map { r ->
                        mixColours(
                            colours.edge,
                            colours.glow,
                            exp(-r * r * 1.5f),
                        )
                    },
                    reach.map { it / 2f },
                )
        }
        glow.alpha = shown
        val x = shape.cx * density
        val y = (shape.top + shape.length * .48f) * density
        val across = shape.half * 1.35f * density
        val down = shape.length * .62f * density
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(across, down)
        canvas.drawRect(
            (left - x) / across,
            -y / down,
            (right - x) / across,
            (height - y) / down,
            glow,
        )
        canvas.restore()
    }

    fun drawTitle(canvas: Canvas) {
        for ((line, coords) in titles) {
            mixed.set(ink(line.line))
            line.band.colours.fill(mixed.argb(1f))
            line.band.draw(canvas, if (coords.second) half else full, coords.first)
        }
    }

    fun drawShadow(canvas: Canvas) {
        if (look.z >= .999f) return
        shape.placeAll(shadowCorners, look.z, scroll, density, shadow.positions)
        for (i in 1 until shadow.positions.size step 2) {
            shadow.positions[i] += ShadowDrop * density
        }
        val strength = (.20f + if (dark) .18f else 0f) * (1f - look.z * .75f)
        for (v in 0 until shadow.vertices) {
            val there = smooth(.75f, 1f, flesh[shadowCell[v]])
            val alpha = (shadowEdge[v] * strength * there * 255f + .5f).toInt()
            shadow.colours[v] = alpha shl 24
        }
        shadow.draw(canvas, plain)
    }

    fun drawBlade(canvas: Canvas) {
        val shaded = blade
        if (shaded != null) {
            shaded.draw(canvas, look, sap, goldMap!!, colours, dark, scroll, density)
            return
        }
        placeMesh()
        colourCells()
        drawCells(canvas, bladeColours, plain, null)
        if (look.lace > 0f) drawCells(canvas, threadColours, laceMask!!, boxCoords)
        for (rim in rims) rim.draw(canvas)
        if (look.lace > 0f) midrib?.draw(canvas)
    }

    private fun drawCells(
        canvas: Canvas,
        vertexColours: IntArray,
        paint: Paint,
        texCoords: FloatArray?,
    ) =
        drawLeafMesh(
            canvas,
            meshPositions,
            texCoords,
            vertexColours,
            mesh.vertices,
            mesh.indices,
            mesh.indices.size,
            paint,
        )

    // The cells move only while the page is still becoming a leaf.
    private fun placeMesh() {
        val at = if (look.z > 0f) scroll else 0f
        if (look.z == meshZ && at == meshScroll) return
        meshZ = look.z
        meshScroll = at
        shape.placeAll(mesh.corners, look.z, at, density, meshPositions)
    }

    private fun colourCells() {
        if (
            fleshVersion == keyedFlesh &&
                goldVersion == keyedGold &&
                look.green == keyedGreen &&
                look.lace == keyedLace &&
                dark == keyedDark &&
                colours === keyedColours
        ) {
            return
        }
        keyedFlesh = fleshVersion
        keyedGold = goldVersion
        keyedGreen = look.green
        keyedLace = look.lace
        keyedDark = dark
        keyedColours = colours
        for (cell in 0 until cells.count) {
            cellColours[cell] = cellColour(cell)
            laceColours[cell] = laceColour(cell)
        }
        for (v in 0 until mesh.vertices) {
            bladeColours[v] = cellColours[mesh.cell[v]]
            threadColours[v] = laceColours[mesh.cell[v]]
        }
    }

    // The blade shader's colour, worked out once for a whole cell.
    private fun cellColour(cell: Int): Int {
        val there = flesh[cell]
        val read = gold[cell]
        val across = cells.across[cell]
        val greened = smooth(0f, 1f, look.green * 1.6f - across * .6f)
        val lit = (cells.tone[cell] + .10f * (across - .5f) + .25f * swell[cell]).coerceIn(0f, 1f)
        val body = mixed
        body.set(inks.deep)
        body.mix(inks.light, smooth(.12f, .92f, lit))
        other.r = body.r * .5f + inks.warm.r * .52f
        other.g = body.g * .5f + inks.warm.g * .52f
        other.b = body.b * .5f + inks.warm.b * .52f
        body.mix(other, read * .62f)
        val drying = (1f - smooth(0f, .9f, there)) * .8f
        body.mix(inks.vein, .6f * drying)

        other.set(inks.paper)
        other.mix(body, greened)
        val fold = (smooth(.09f, 0f, across) + smooth(.86f, 1f, across)) * .10f * (1f - look.z)
        other.scale((1f - fold * greened) * there)

        // What stays when the green has gone: a thin film between the veins.
        val film =
            (1f - there) *
                (if (dark) .10f else .13f) *
                (.6f + .8f * cells.tone[cell]) *
                (1f + .8f * read)
        body.set(inks.bone)
        body.mix(inks.boneWarm, read)
        val alpha = there + film
        if (alpha <= 0f) return 0
        other.r = (other.r + body.r * film) / alpha
        other.g = (other.g + body.g * film) / alpha
        other.b = (other.b + body.b * film) / alpha
        return other.argb(alpha)
    }

    private fun skeletonInk(read: Float, out: Mixing) {
        out.set(inks.bone)
        out.mix(inks.boneWarm, read)
    }

    private fun laceColour(cell: Int): Int {
        val there = flesh[cell]
        skeletonInk(gold[cell], mixed)
        mixed.mix(inks.vein, there * .85f)
        return mixed.argb(look.lace * lerp(1f, .31f, there))
    }

    fun drawVeins(canvas: Canvas) {
        for (vein in veins) drawVein(canvas, vein)
    }

    private fun drawVein(canvas: Canvas, vein: VeinBand) {
        val stem = vein.section < 0
        val shown = if (stem) smooth(.14f, 0f, look.z) else 1f
        if (shown <= 0f) return
        val grown = if (stem) 1f else smooth(1f, .55f, look.z)
        val lifted = if (stem) 0f else (sap[vein.section] * 2.8f).coerceIn(0f, 1f)
        val pixel = 1f / density
        val band = vein.band
        for (station in 0 until band.stations) {
            val half = vein.halfWidth[station]
            val wide = half + lifted * .7f
            val whole = half + 1.6f
            val inner = lerp(.1f, max(0f, wide - .7f * pixel) / whole, grown)
            val outer = lerp(.567f, (wide + .7f * pixel) / whole, grown)
            val cell = vein.cell[station]
            val there = if (stem) 0f else flesh[cell]
            if (stem) {
                mixed.set(inks.bone)
                mixed.mix(inks.vein, .35f)
                other.set(inks.boneWarm, if (dark) 1.06f else .80f)
                mixed.mix(other, smooth(0f, .6f, look.wash))
            } else {
                mixed.set(inks.bone)
                mixed.mix(inks.boneWarm, gold[cell])
                mixed.scale(if (dark) 1.06f else .80f)
                mixed.mix(inks.vein, there)
                mixed.mix(inks.highlight, lifted * (1f - there * .6f) * .8f)
                other.set(inks.rule)
                other.mix(mixed, grown)
                mixed.r = other.r
                mixed.g = other.g
                mixed.b = other.b
            }
            val core = mixed.argb(shown * lerp(1f, .95f, grown))
            val edge = core and Clear
            val k = station * 4
            band.colours[k] = edge
            band.colours[k + 1] = core
            band.colours[k + 2] = core
            band.colours[k + 3] = edge
            for (j in 0..3) {
                val across = if (j == 0 || j == 3) outer else inner
                val q = .5f + (if (j < 2) -across else across) / 2f
                val from = station * LeafCorner
                val to = (k + j) * LeafCorner
                for (c in 0 until LeafCorner) {
                    vein.corners[to + c] = lerp(vein.low[from + c], vein.high[from + c], q)
                }
            }
        }
        shape.placeAll(vein.corners, look.z, scroll, density, band.positions)
        band.draw(canvas, plain)
    }

    fun drawText(canvas: Canvas, width: Float, height: Float) {
        when {
            look.wash <= 0f -> drawBodyStrips(canvas)
            look.z <= 0f -> drawBodyMask(canvas)
            else -> {
                if (bounds.right != width || bounds.bottom != height) {
                    bounds = Rect(0f, 0f, width, height)
                }
                canvas.saveLayer(bounds, layer)
                drawBodyStrips(canvas)
                placeMesh()
                for (v in 0 until mesh.vertices) {
                    val alpha = (flesh[mesh.cell[v]] * 255f + .5f).toInt()
                    textColours[v] = (alpha shl 24) or Clear
                }
                drawCells(canvas, textColours, cut, null)
                canvas.restore()
            }
        }
        for (line in lines) {
            if (line.line.kind != LeafKind.Body) drawLine(canvas, line)
        }
    }

    // The rows still move: each line is its own strip.
    fun drawBodyStrips(canvas: Canvas) {
        for (line in lines) {
            if (line.line.kind == LeafKind.Body) drawLine(canvas, line)
        }
    }

    // The rows have arrived: they are one picture, and every cell carries its own piece of it.
    fun drawBodyMask(canvas: Canvas) {
        placeMesh()
        bodyInk(shape.page.lines.first { it.kind == LeafKind.Body && it.section >= 0 })
        val strength = lerp(1f, .80f, 1f - look.z)
        for (v in 0 until mesh.vertices) {
            textColours[v] = mixed.argb(flesh[mesh.cell[v]] * strength)
        }
        drawCells(canvas, textColours, mask, boxCoords)
    }

    private fun bodyInk(line: LeafLine) {
        mixed.set(ink(line))
        mixed.mix(inks.tint, smooth(.1f, .7f, look.green))
    }

    private fun ink(line: LeafLine): Rgb =
        when (line.ink) {
            LeafInk.Text -> inks.text
            LeafInk.Soft -> inks.soft
            LeafInk.Accent -> inks.accent
        }

    private fun drawLine(canvas: Canvas, text: TextLine) {
        val line = text.line
        var alpha = shape.lineAlpha(text.index, look.z)
        when (line.kind) {
            LeafKind.Body -> {
                bodyInk(line)
                alpha *= lerp(1f, .80f, 1f - look.z)
            }
            LeafKind.Heading -> {
                mixed.set(ink(line))
                mixed.mix(inks.label, 1f - look.z)
                alpha *= headingAlpha(line.section)
            }
            else -> mixed.set(ink(line))
        }
        if (alpha <= 0f) return
        shape.placeAll(text.corners, look.z, scroll, density, text.band.positions)
        text.band.colours.fill(mixed.argb(alpha))
        val small = atlas.halved(text.index, text.band)
        text.band.draw(
            canvas,
            if (small) half else full,
            atlas.texCoords(text.index, small),
        )
    }

    private fun textLine(index: Int, line: LeafLine): TextLine {
        val text = TextLine(index, line)
        val corner = FloatArray(LeafCorner)
        for (station in 0 until text.band.stations) {
            for (side in 0..1) {
                val a = station / (text.band.stations - 1f)
                shape.lineCorner(index, a, side.toFloat(), corner)
                corner.copyInto(text.corners, (station * 2 + side) * LeafCorner)
            }
        }
        return text
    }

    private fun leafTitle(): List<Pair<TextLine, Pair<FloatArray, Boolean>>> {
        val corner = FloatArray(LeafCorner)
        return shape.page.lines.indices
            .filter { shape.page.lines[it].kind == LeafKind.Title }
            .map { index ->
                val text = TextLine(index, shape.page.lines[index])
                for (station in 0 until text.band.stations) {
                    for (side in 0..1) {
                        val a = station / (text.band.stations - 1f)
                        shape.leafTitleCorner(index, a, side.toFloat(), corner)
                        val at = 2 * (station * 2 + side)
                        text.band.positions[at] = corner[0] * density
                        text.band.positions[at + 1] = corner[1] * density
                    }
                }
                val small = atlas.halved(index, text.band)
                text to (atlas.texCoords(index, small) to small)
            }
    }

    private fun sideVeins(): List<VeinBand> =
        List(LeafSections) { section ->
            veinBand(section, VeinPieces, { shape.veinHalfWidth(section, it) }) { a, q, out ->
                shape.veinCorner(section, a, q, out)
            }
        }

    private fun stem(): VeinBand = veinBand(-1, StemPieces, shape::stemHalfWidth, shape::stemCorner)

    private fun veinBand(
        section: Int,
        pieces: Int,
        halfWidth: (Float) -> Float,
        corner: (Float, Float, FloatArray) -> Unit,
    ): VeinBand {
        val vein = VeinBand(section, pieces + 1)
        val out = FloatArray(LeafCorner)
        for (station in 0..pieces) {
            val a = station / pieces.toFloat()
            corner(a, 0f, out)
            out.copyInto(vein.low, station * LeafCorner)
            corner(a, 1f, out)
            out.copyInto(vein.high, station * LeafCorner)
            corner(a, .5f, out)
            vein.cell[station] = finder.at(out[2], out[3])
            vein.halfWidth[station] = halfWidth(a)
        }
        return vein
    }

    private fun layShadow() {
        val corner = FloatArray(LeafCorner)
        for (i in 0 until shadow.stations) {
            val down = sheetRow(i / (shadow.stations - 1f))
            for (j in 0 until shadow.across) {
                val s = j / ShadowStrips.toFloat() * 2f - 1f
                val v = i * shadow.across + j
                shape.sheetCorner(s, down, corner)
                shadowCell[v] = finder.at(corner[2], corner[3])
                shadowEdge[v] =
                    (1f - smooth(.72f, 1f, abs(s))) *
                        smooth(0f, .05f, down) *
                        (1f - smooth(.95f, 1f, down))
                corner[2] = shape.cx + (corner[2] - shape.cx) * ShadowWider
                corner.copyInto(shadowCorners, v * LeafCorner)
            }
        }
    }

    // The mesh has no antialiasing, so the edge of the simple version fades out over a pixel.
    private inner class Rim(private val side: Int) {
        private val band = LeafBand(RimRows, 2)
        private val corners = FloatArray(RimRows * LeafCorner)
        private val placed = FloatArray(RimRows * 2)
        private val cell = IntArray(RimRows)

        init {
            val corner = FloatArray(LeafCorner)
            for (i in 0 until RimRows) {
                shape.sheetCorner(side.toFloat(), sheetRow(i / (RimRows - 1f)), corner)
                corner.copyInto(corners, i * LeafCorner)
                cell[i] = finder.at(corner[2] - side * 2f, corner[3])
            }
        }

        fun draw(canvas: Canvas) {
            shape.placeAll(corners, look.z, scroll, density, placed)
            for (i in 0 until RimRows) {
                val before = max(0, i - 1)
                val after = min(RimRows - 1, i + 1)
                val dx = placed[2 * after] - placed[2 * before]
                val dy = placed[2 * after + 1] - placed[2 * before + 1]
                val length = max(1e-3f, hypot(dx, dy))
                val turn = if (dy * side >= 0f) 1f else -1f
                val x = placed[2 * i]
                val y = placed[2 * i + 1]
                band.positions[4 * i] = x
                band.positions[4 * i + 1] = y
                band.positions[4 * i + 2] = x + turn * dy / length
                band.positions[4 * i + 3] = y - turn * dx / length
                band.colours[2 * i] = cellColours[cell[i]]
                band.colours[2 * i + 1] = cellColours[cell[i]] and Clear
            }
            band.draw(canvas, plain)
        }
    }

    // The simple version's lace is too faint on the green for the midrib, so this band makes up
    // what the blade shader adds there.
    private inner class Midrib {
        private val points = bake.venation.majors.first().points
        private val band = LeafBand(points.size / 2, 4)
        private val corners = FloatArray(band.vertices * LeafCorner)
        private val cell = IntArray(band.stations)
        private val strength = FloatArray(band.stations)

        init {
            val corner = FloatArray(LeafCorner)
            val soft = .5f / density
            for (i in 0 until band.stations) {
                val x = points[2 * i]
                val y = points[2 * i + 1]
                val half = lerp(4.6f, .7f, (i / band.stations.toFloat()).pow(.7f)) / 2f
                // The shader hardly counts a pixel the line only partly covers, so a thin midrib
                // fades there.
                strength[i] = .6f * smooth(0f, 1.8f, half)
                // The shader's midrib ends a little inside the line in the lace map.
                val inner = max(0f, half - soft - .25f)
                val outer = max(inner, half + soft - .25f)
                cell[i] = finder.at(x, y)
                listOf(-outer, -inner, inner, outer).forEachIndexed { j, off ->
                    shape.cornerAt(x + off, y, corner)
                    corner.copyInto(corners, (i * 4 + j) * LeafCorner)
                }
            }
        }

        fun draw(canvas: Canvas) {
            shape.placeAll(corners, look.z, scroll, density, band.positions)
            for (i in 0 until band.stations) {
                val there = flesh[cell[i]]
                skeletonInk(gold[cell[i]], mixed)
                mixed.scale(if (dark) 1.06f else .82f)
                mixed.mix(inks.vein, there)
                val core = mixed.argb(look.lace * strength[i] * there)
                band.colours[4 * i] = core and Clear
                band.colours[4 * i + 1] = core
                band.colours[4 * i + 2] = core
                band.colours[4 * i + 3] = core and Clear
            }
            band.draw(canvas, plain)
        }
    }
}
