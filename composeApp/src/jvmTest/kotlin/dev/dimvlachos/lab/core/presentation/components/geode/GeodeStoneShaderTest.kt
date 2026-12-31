package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.shader.PixelShader
import dev.dimvlachos.lab.core.presentation.shader.compilePixelShader
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo

// The prototype's means were taken at 1.5 px for one of its units.
private const val Dpr = 1.5f
private const val Wide = 641
private const val Tall = 1266
private const val LightDim = .46f

private class Reference(
    val name: String,
    val frame: GeodeStoneFrame,
    val means: String,
)

private fun reference(
    name: String,
    means: String,
    open: Float,
    tile: Rect,
    center: Offset,
    unit: Float,
    tilt: Float,
    hinge: Float,
    grow: Float,
    radius: Float,
    lit: Float,
    spill: Float,
): Reference {
    val pose =
        GeodePose(
            open = open,
            grow = grow,
            hinge = hinge,
            unit = unit * Dpr,
            center = center * Dpr,
            tilt = tilt,
            tile = Rect(tile.topLeft * Dpr, tile.size * Dpr),
            radius = radius * Dpr,
        )
    return Reference(
        name,
        GeodeStoneFrame(pose, sandDim = LightDim, lit = lit, spill = spill),
        means,
    )
}

private val Closed =
    reference(
        "closed",
        GeodeReferenceMeans.Closed,
        open = 0f,
        tile = Rect(Offset(219.5f, 326f), Size(191.5f, 178f)),
        center = Offset(315.25f, 415f),
        unit = 60.3225f,
        tilt = -.15f,
        hinge = 0f,
        grow = 0f,
        radius = 14f,
        lit = 0f,
        spill = 0f,
    )

private val Cracked =
    reference(
        "cracked",
        GeodeReferenceMeans.Cracked,
        open = .12f,
        tile = Rect(Offset(214.3756f, 320.6212f), Size(196.81823f, 189.6783f)),
        center = Offset(312.78472f, 415.46035f),
        unit = 63.21113f,
        tilt = -.14089f,
        hinge = .27954f,
        grow = .02423f,
        radius = 14.24229f,
        lit = .19825f,
        spill = .99568f,
    )

private val HalfOpen =
    reference(
        "half open",
        GeodeReferenceMeans.HalfOpen,
        open = .45f,
        tile = Rect(Offset(134.88174f, 237.18083f), Size(279.31895f, 370.84162f)),
        center = Offset(274.54121f, 422.60164f),
        unit = 108.02198f,
        tilt = -.06101f,
        hinge = .9132f,
        grow = .40009f,
        radius = 18.00086f,
        lit = 1f,
        spill = .25075f,
    )

private val Open =
    reference(
        "open",
        GeodeReferenceMeans.Open,
        open = 1f,
        tile = Rect(Offset(8f, 104f), Size(411f, 660f)),
        center = Offset(213.5f, 434f),
        unit = 179.54545f,
        tilt = 0f,
        hinge = 1.43117f,
        grow = 1f,
        radius = 24f,
        lit = 1f,
        spill = 0f,
    )

private fun Int.alpha(): Int = this ushr 24

private fun Int.red(): Int = this shr 16 and 255

private fun Int.green(): Int = this shr 8 and 255

private fun Int.blue(): Int = this and 255

private fun Int.light(): Int = (red() * 299 + green() * 587 + blue() * 114) / 1000

private fun solid(red: Int, green: Int, blue: Int, width: Int = 1, height: Int = 1): ImageBitmap =
    imageBitmapOf(
        IntArray(width * height) { (255 shl 24) or (red shl 16) or (green shl 8) or blue },
        width,
        height,
    )

private fun flatMaps(sand: ImageBitmap): GeodeMaps {
    val normal = solid(128, 128, 255)
    val height = solid(255, 255, 0)
    val agate = solid(230, 230, 230)
    val skin = solid(128, 128, 128)
    return GeodeMaps(
        normal,
        normal,
        height,
        height,
        solid(0, 0, 0),
        agate,
        agate,
        skin,
        skin,
        sand,
    )
}

private fun photosOf(image: ImageBitmap) = GeodePhotos(image, image)

// Records what was set, by name and by number of floats.
private class Recording(private val real: PixelShader) : PixelShader {
    val floats = HashMap<String, Int>()
    val images = HashSet<String>()

    override fun set(name: String, x: Float) {
        floats[name] = 1
        real.set(name, x)
    }

    override fun set(name: String, x: Float, y: Float) {
        floats[name] = 2
        real.set(name, x, y)
    }

    override fun set(name: String, x: Float, y: Float, z: Float) {
        floats[name] = 3
        real.set(name, x, y, z)
    }

    override fun set(name: String, x: Float, y: Float, z: Float, w: Float) {
        floats[name] = 4
        real.set(name, x, y, z, w)
    }

    override fun set(name: String, values: FloatArray) {
        floats[name] = values.size
        real.set(name, values)
    }

    override fun set(name: String, image: ImageBitmap, smooth: Boolean) {
        images += name
        real.set(name, image, smooth)
    }

    override fun shader() = real.shader()
}

private val Maps by lazy { runBlocking { assertNotNull(loadGeodeMaps()) } }

private val Photos by lazy {
    runBlocking { loadGeodePhotos(List(10) { "files/geode/photo_$it.webp" }) }
}

private val Stone by lazy {
    registerComposeGraphics()
    GeodeStoneShader(assertNotNull(compilePixelShader(GeodeStoneSource)))
}

// Premultiplied ARGB, as the surface holds it, on a surface that starts clear.
private fun rendered(draw: DrawScope.() -> Unit): IntArray {
    val image = ImageBitmap(Wide, Tall)
    CanvasDrawScope()
        .draw(
            Density(Dpr),
            LayoutDirection.Ltr,
            Canvas(image),
            Size(Wide.toFloat(), Tall.toFloat()),
            draw,
        )
    val info = ImageInfo(Wide, Tall, ColorType.BGRA_8888, ColorAlphaType.PREMUL)
    val bytes = assertNotNull(image.asSkiaBitmap().readPixels(info, Wide * 4, 0, 0))
    return IntArray(Wide * Tall) {
        var pixel = 0
        for (b in 3 downTo 0) pixel = pixel shl 8 or (bytes[4 * it + b].toInt() and 255)
        pixel
    }
}

private fun stone(
    frame: GeodeStoneFrame,
    maps: GeodeMaps = Maps,
    photos: GeodePhotos? = Photos,
): IntArray = rendered { with(Stone) { drawStone(frame, maps, photos) } }

private val Renders = HashMap<String, IntArray>()

private fun render(of: Reference): IntArray = Renders.getOrPut(of.name) { stone(of.frame) }

// Calls [body] with every pixel inside [tile] and the grid cell, 0 to 255, it falls in.
private fun eachTilePixel(tile: Rect, body: (at: Int, cell: Int) -> Unit) {
    for (y in 0 until Tall) {
        val down = (y + .5f - tile.top) / tile.height
        if (down < 0f || down >= 1f) continue
        for (x in 0 until Wide) {
            val across = (x + .5f - tile.left) / tile.width
            if (across < 0f || across >= 1f) continue
            body(y * Wide + x, (down * 16).toInt() * 16 + (across * 16).toInt())
        }
    }
}

// The mean colour of each cell's opaque pixels, as the prototype's were taken.
private fun means(pixels: IntArray, tile: Rect): IntArray {
    val sum = LongArray(256 * 4)
    eachTilePixel(tile) { at, cell ->
        val p = pixels[at]
        if (p.alpha() == 255) {
            sum[4 * cell] += p.red().toLong()
            sum[4 * cell + 1] += p.green().toLong()
            sum[4 * cell + 2] += p.blue().toLong()
            sum[4 * cell + 3] += 1L
        }
    }
    return IntArray(256 * 3) {
        (sum[it / 3 * 4 + it % 3].toFloat() / sum[it / 3 * 4 + 3]).roundToInt()
    }
}

private fun stored(hex: String) = IntArray(256 * 3) { hex.substring(2 * it, 2 * it + 2).toInt(16) }

// The cells no pixel of which changes when the stone's own maps do.
private fun sandCells(of: Reference): Set<Int> {
    fun inverted(image: ImageBitmap): ImageBitmap {
        val pixels = IntArray(image.width * image.height).also { image.readPixels(it) }
        for (i in pixels.indices) pixels[i] = pixels[i] xor 0x00FFFFFF
        return imageBitmapOf(pixels, image.width, image.height)
    }
    val normal = inverted(Maps.normal)
    val agate = inverted(Maps.agate)
    val skin = inverted(Maps.skin)
    val other =
        GeodeMaps(
            normal,
            inverted(Maps.normalSmall),
            Maps.height,
            Maps.heightSmall,
            inverted(Maps.id),
            agate,
            inverted(Maps.agateSmall),
            skin,
            inverted(Maps.skinSmall),
            Maps.sand,
        )
    val before = render(of)
    val after = stone(of.frame, maps = other)
    val cells = (0 until 256).toMutableSet()
    eachTilePixel(of.frame.pose.tile) { at, cell -> if (before[at] != after[at]) cells -= cell }
    return cells
}

class GeodeStoneShaderTest {
    init {
        registerComposeGraphics()
    }

    @Test
    fun everyUniformOfTheShaderIsSetWithItsSize() {
        val recording = Recording(assertNotNull(compilePixelShader(GeodeStoneSource)))

        rendered {
            with(GeodeStoneShader(recording)) { drawStone(Closed.frame, Maps, photos = null) }
        }

        val declared =
            Regex("""uniform\s+(float[234]?|shader)\s+(\w+)(?:\[(\d+)])?;""")
                .findAll(GeodeStoneSource)
                .map { it.destructured }
                .toList()
        val floats =
            declared
                .filter { (type) -> type != "shader" }
                .associate { (type, name, length) ->
                    name to
                        (type.removePrefix("float").toIntOrNull() ?: 1) *
                            (length.toIntOrNull() ?: 1)
                }
        val images = declared.filter { (type) -> type == "shader" }.map { (_, name) -> name }
        assertEquals(floats, recording.floats)
        assertEquals(images.toSet(), recording.images)
    }

    @Test
    fun theStoneHasThePrototypesColours() {
        val off =
            listOf(Closed, Cracked, HalfOpen, Open).mapNotNull { of ->
                val mine = means(render(of), of.frame.pose.tile)
                val theirs = stored(of.means)
                val apart = IntArray(mine.size) { abs(mine[it] - theirs[it]) }
                val average = apart.average()
                val worst = apart.indices.maxBy { apart[it] }
                val report =
                    "${of.name}: average $average, worst ${apart[worst]} in cell " +
                        "${worst / 3 % 16},${worst / 3 / 16} channel ${worst % 3} " +
                        "(${mine[worst]} for ${theirs[worst]}), " +
                        "${apart.count { it > 10 }} over 10"
                report.takeIf { average > 4 || apart[worst] > 10 }
            }

        assertEquals(emptyList(), off)
    }

    @Test
    fun nothingStepsAcrossTheSandAroundTheStone() {
        for (of in listOf(Closed, HalfOpen, Open)) {
            val cells = sandCells(of)
            val mine = means(render(of), of.frame.pose.tile)
            val theirs = stored(of.means)

            assertTrue(cells.size >= 40, "${of.name}: ${cells.size} cells of sand only")
            for (cell in cells) {
                for (channel in 0..2) {
                    val at = cell * 3 + channel
                    val where = "${of.name}, cell ${cell % 16},${cell / 16}"
                    assertTrue(abs(mine[at] - theirs[at]) <= 4, "$where: ${mine[at]}")
                    for (next in listOf(cell + 1, cell + 16)) {
                        if (next !in cells || (next == cell + 1 && cell % 16 == 15)) continue
                        val other = next * 3 + channel
                        val step = (mine[at] - mine[other]) - (theirs[at] - theirs[other])
                        assertTrue(abs(step) <= 4, "$where: a step of $step")
                    }
                }
            }
        }
    }

    @Test
    fun theCracksEdgeIsSmoothAlongItsLength() {
        val cell = Rect(0f, 0f, 383f, 356f)
        val layout = GeodeLayout(cell, cell, 120f, 120f, 28f, 28f)
        val maps = flatMaps(sand = solid(0, 0, 0))
        for (open in listOf(.03f, .06f, .12f)) {
            val pose = geodePose(open, layout)
            val pixels = stone(GeodeStoneFrame(pose, sandDim = LightDim), maps)
            fun light(x: Int, y: Int) = pixels[y * Wide + x].light()
            val xs =
                (pose.center.x - .55f * pose.unit).toInt()..(pose.center.x + .55f * pose.unit)
                        .toInt()
            val ys =
                (pose.center.y - .35f * pose.unit).toInt()..(pose.center.y + .35f * pose.unit)
                        .toInt()

            val column = ys.map { light(pose.center.x.toInt(), it) }
            val contrast = column.max() - column.min()
            val jump = ys.maxOf { y -> xs.maxOf { x -> abs(light(x + 1, y) - light(x, y)) } }

            assertTrue(contrast > 30, "o $open: an edge to see, contrast $contrast")
            assertTrue(jump <= .4f * contrast, "o $open: a jump of $jump in $contrast")
        }
    }

    @Test
    fun noSandShowsBetweenTheHalvesOfAClosedStone() {
        val pose = Closed.frame.pose
        val pixels = stone(Closed.frame, flatMaps(sand = solid(0, 255, 0)))
        fun isSand(x: Int, y: Int) = pixels[y * Wide + x].let { it.green() > it.red() + 25 }

        assertTrue(isSand(pose.tile.left.toInt() + 20, pose.tile.top.toInt() + 20))
        val across = (.8f * pose.unit).toInt()
        val down = (.3f * pose.unit).toInt()
        for (y in pose.center.y.toInt() - down..pose.center.y.toInt() + down) {
            for (x in pose.center.x.toInt() - across..pose.center.x.toInt() + across) {
                assertTrue(!isSand(x, y), "sand at $x, $y")
            }
        }
    }

    @Test
    fun crystalsShowNoPhotoColourWithoutLight() {
        val red = photosOf(solid(255, 0, 0, 1920, 960))
        val green = photosOf(solid(0, 255, 0, 1920, 960))
        val dark = Open.frame.copy(lit = 0f)

        assertContentEquals(stone(dark, photos = red), stone(dark, photos = green))
        assertTrue(
            !stone(Open.frame, photos = red).contentEquals(stone(Open.frame, photos = green)),
        )
    }

    @Test
    fun aMissingPhotoLeavesItsCrystalBare() {
        val none = photosOf(imageBitmapOf(IntArray(1920 * 960), 1920, 960))

        assertContentEquals(stone(Open.frame, photos = null), stone(Open.frame, photos = none))
    }

    @Test
    fun itIsClearOutsideTheTileAndNeverBrighterThanItsAlpha() {
        val lifted = Open.frame.copy(lifted = 2, lift = .8f)
        val glaring = Cracked.frame.copy(light = GeodeLight(1.15f, -1f), lit = 1f, spill = 1f)
        for (frame in listOf(Closed.frame, Cracked.frame, Open.frame, lifted, glaring)) {
            val pixels = stone(frame)
            val tile = frame.pose.tile

            for (y in 0 until Tall) {
                for (x in 0 until Wide) {
                    val p = pixels[y * Wide + x]
                    val a = p.alpha()
                    assertTrue(p.red() <= a && p.green() <= a && p.blue() <= a, "at $x, $y: $a")
                    if (!tile.inflate(1f).contains(Offset(x + .5f, y + .5f))) assertEquals(0, p)
                }
            }
            assertEquals(0, pixels[tile.top.toInt() * Wide + tile.left.toInt()], "the corner")
            assertEquals(255, pixels[tile.center.y.toInt() * Wide + tile.center.x.toInt()].alpha())
        }
    }

    @Test
    fun twoDrawsInOneFrameEachKeepTheirOwnValues() {
        val first = HalfOpen.frame.let { it.copy(pose = it.pose.movedUp()) }
        val second =
            first.copy(
                pose =
                    first.pose.copy(
                        center = first.pose.center + Offset(0f, 600f),
                        tile = first.pose.tile.translate(0f, 600f),
                    ),
                sandDim = .1f,
            )

        val both = rendered {
            with(Stone) {
                drawStone(first, Maps, Photos)
                drawStone(second, Maps, Photos)
            }
        }

        for (frame in listOf(first, second)) {
            val alone = stone(frame)
            // The sums round differently a few hundred pixels further down.
            eachTilePixel(frame.pose.tile) { at, _ ->
                val near =
                    listOf(0, 8, 16, 24).all { shift ->
                        abs((alone[at] shr shift and 255) - (both[at] shr shift and 255)) <= 1
                    }
                assertTrue(near, "pixel $at")
            }
        }
    }
}

private fun GeodePose.movedUp() =
    copy(center = center - Offset(0f, 300f), tile = tile.translate(0f, -300f))
