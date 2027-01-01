package dev.dimvlachos.lab.core.presentation.components.bedsheet

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private val Lamps =
    BedsheetLamps(
        ambient = Color(red = .70f, green = .725f, blue = .765f),
        sun = Color(red = .335f, green = .285f, blue = .215f),
        shine = Color(red = .30f, green = .235f, blue = .15f),
    )

private val NightLamps =
    BedsheetLamps(
        ambient = Color(red = .62f, green = .66f, blue = .76f),
        sun = Color(red = .52f, green = .37f, blue = .21f),
        shine = Color(red = .26f, green = .16f, blue = .08f),
    )

private const val Headroom = 1.5f

private const val Dot = 4
private const val Patch = 6

private val TallRows = listOf(35f, 105f, 176f, 240f, 304f, 385f, 436f)
private val ShortRows = listOf(35f, 100f, 164f, 226f)

class BedsheetSkinTest {
    private val stages = listOf(TallPlace, NarrowPlace, WidePlace)

    @Test
    fun atRestEveryCornerIsAtItsFlatPlace() {
        for (place in stages) {
            for (end in SheetEnd.entries) {
                val sheet = sheetAt(place)
                sheet.step(end)
                val skin = BedsheetSkin(sheet.cloth)

                skin.shape(density = 1f)

                for (i in 0 until skin.corners) {
                    assertEquals(place.left + skin.u(i), skin.positions[2 * i], .01f)
                    assertEquals(sheet.hemY + skin.v(i), skin.positions[2 * i + 1], .01f)
                }
            }
        }
    }

    @Test
    fun atRestWhatIsPrintedTakesNoneOfTheShade() {
        val sheet = sheetAt()
        sheet.step(SheetEnd.Open)
        val skin = BedsheetSkin(sheet.cloth)
        skin.shape(density = 1f)
        val ink = IntArray(skin.vertices)

        skin.ink(Lamps, 1f, ink)

        for (i in 0 until skin.corners) assertEquals(0xffffffff.toInt(), ink[i], "corner $i")
    }

    @Test
    fun noTriangleTurnsOverInAThrow() {
        for (place in stages) {
            // Below this the sheet lies off the stage once open, and its foot may curl.
            val form = place.height - place.open
            thrown(place) { _, skin, frame ->
                var turned = 0
                skin.sheetTriangles { a, b, c ->
                    val onStage =
                        skin.positions[2 * a] in 0f..place.width &&
                            skin.positions[2 * a + 1] in 0f..place.height
                    if (onStage && skin.v(a) < form && skin.area(a, b, c) < 0f) turned++
                }
                assertEquals(0, turned, "at ${place.width} dp, frame $frame")
            }
        }
    }

    @Test
    fun everyRowOfTextStaysOnTheStage() {
        for (place in stages) {
            val rows = if (place.height < 400f) ShortRows else TallRows
            thrown(place) { _, skin, frame ->
                for (v in rows) {
                    for (u in listOf(22f, place.sheetWidth - 22f)) {
                        val i = skin.cornerAt(u, v)
                        val x = skin.positions[2 * i]
                        val y = skin.positions[2 * i + 1]
                        assertTrue(
                            x in 0f..place.width && y >= 0f,
                            "($u, $v) at $x, $y on ${place.width} dp, frame $frame",
                        )
                    }
                }
            }
        }
    }

    @Test
    fun whatLiesUnderAFingerIsTheCornerDrawnThere() {
        val sheet = sheetAt()
        val skin = BedsheetSkin(sheet.cloth)
        var peak = 0f

        fun check(what: String) {
            for (y in 2 until skin.down - 2 step 11) {
                for (x in 2 until skin.across - 2 step 7) {
                    val i = y * skin.across + x
                    // Where the form is, clear of the side hems, which may lap over themselves.
                    if (skin.u(i) !in 16f..TallPlace.sheetWidth - 16f) continue
                    if (skin.v(i) > TallPlace.height - TallPlace.open) continue
                    val found =
                        assertNotNull(
                            skin.lookup(skin.positions[2 * i], skin.positions[2 * i + 1]),
                            "$what, corner $x, $y",
                        )
                    assertEquals(skin.u(i), found.u, .1f, "$what, corner $x, $y")
                    assertEquals(skin.v(i), found.v, .1f, "$what, corner $x, $y")
                }
            }
        }
        skin.shape(density = 1f)
        check("at rest")

        val highest = highestFrame(TallPlace)
        sheet.tapHem()
        repeat(highest) { sheet.advance(1f / 60) }
        peak = sheet.cloth.billow()
        skin.shape(density = 1f)

        assertTrue(peak > 150f, "peak $peak")
        check("at the peak")
    }

    @Test
    fun nothingIsUnderAFingerOffTheSheet() {
        val sheet = sheetAt()
        val skin = BedsheetSkin(sheet.cloth)
        skin.shape(density = 1f)

        assertEquals(null, skin.lookup(200f, TallPlace.shut - 20f))
        assertEquals(null, skin.lookup(3f, TallPlace.shut + 20f))
    }

    @Test
    fun theLightOnTheClothChangesGently() {
        for (lamps in listOf(Lamps, NightLamps)) {
            for (place in stages) {
                val colours = IntArray(BedsheetSkin(sheetAt(place).cloth).vertices)
                var last: IntArray? = null
                var most = 0f

                thrown(place) { _, skin, _ ->
                    skin.colours(lamps, Headroom, colours)
                    last?.let { before ->
                        var sum = 0
                        for (i in 0 until skin.corners) {
                            for (shift in 0..16 step 8) {
                                sum +=
                                    abs(
                                        (colours[i] shr shift and 0xff) -
                                            (before[i] shr shift and 0xff),
                                    )
                            }
                        }
                        most = maxOf(most, sum * Headroom / (255f * 3 * skin.corners))
                    }
                    last = colours.copyOf()
                }

                assertTrue(most in 0.001f..0.06f, "a change of $most at ${place.width} dp")
            }
        }
    }

    // The limits are what the prototype's throw comes to, measured in the same way.
    @Test
    fun noPlaceOnTheStageFlashesInAThrow() {
        for ((theme, lamps) in listOf("light" to Lamps, "dark" to NightLamps)) {
            for (place in stages) {
                val colours = IntArray(BedsheetSkin(sheetAt(place).cloth).vertices)
                val changes = mutableListOf<Float>()
                var last: FloatArray? = null

                thrown(place) { _, skin, _ ->
                    skin.colours(lamps, Headroom, colours)
                    val seen = skin.patches(colours)
                    last?.let { before ->
                        for (i in seen.indices) {
                            val change = abs(seen[i] - before[i])
                            if (!change.isNaN()) changes += change
                        }
                    }
                    last = seen
                }

                changes.sort()
                val where = "$theme, ${place.width} dp"
                assertTrue(changes.size > 5_000, "${changes.size} looked at, $where")
                assertTrue(changes.last() <= .18f, "${changes.last()} at most, $where")
                val most = changes[changes.size * 99 / 100]
                assertTrue(most <= .061f, "one in a hundred changes by $most, $where")
            }
        }
    }

    private fun BedsheetSkin.patches(colours: IntArray): FloatArray {
        val columns = (cloth.place.width / Dot).toInt()
        val rows = (cloth.place.height / Dot).toInt()
        val dots = FloatArray(columns * rows) { Float.NaN }
        fun light(i: Int) =
            (0..16 step 8).sumOf { colours[i] shr it and 0xff } * Headroom / (3 * 255f)
        sheetTriangles { a, b, c ->
            val x0 = positions[2 * a]
            val y0 = positions[2 * a + 1]
            val x1 = positions[2 * b] - x0
            val y1 = positions[2 * b + 1] - y0
            val x2 = positions[2 * c] - x0
            val y2 = positions[2 * c + 1] - y0
            val area = x1 * y2 - y1 * x2
            if (area == 0f) return@sheetTriangles
            val left = ceil((x0 + minOf(0f, x1, x2)) / Dot - .5f).toInt().coerceAtLeast(0)
            val right = floor((x0 + maxOf(0f, x1, x2)) / Dot - .5f).toInt()
            val top = ceil((y0 + minOf(0f, y1, y2)) / Dot - .5f).toInt().coerceAtLeast(0)
            val foot = floor((y0 + maxOf(0f, y1, y2)) / Dot - .5f).toInt()
            for (row in top..foot.coerceAtMost(rows - 1)) {
                for (column in left..right.coerceAtMost(columns - 1)) {
                    val x = (column + .5f) * Dot - x0
                    val y = (row + .5f) * Dot - y0
                    val s = (x * y2 - y * x2) / area
                    val t = (x1 * y - y1 * x) / area
                    if (s < -1e-4f || t < -1e-4f || s + t > 1.0001f) continue
                    val at = light(a)
                    dots[row * columns + column] = at + (light(b) - at) * s + (light(c) - at) * t
                }
            }
        }
        val across = columns / Patch
        return FloatArray(across * (rows / Patch)) { patch ->
            var sum = 0f
            for (row in 0 until Patch) {
                for (column in 0 until Patch) {
                    val dot = (patch / across * Patch + row) * columns
                    sum += dots[dot + patch % across * Patch + column]
                }
            }
            sum / (Patch * Patch)
        }
    }

    @Test
    fun aRedrawWithTheClothAsItWasWorksNothingOut() {
        val sheet = sheetAt()
        val skin = BedsheetSkin(sheet.cloth)
        skin.shape(density = 1f)
        val lit = skin.lit
        val cast = skin.shadow.version

        skin.shape(density = 1f)
        assertEquals(lit, skin.lit)

        skin.shape(density = 1f, dent = 1f, dentU = 200f, dentV = 60f)
        assertTrue(skin.lit > lit)
        assertEquals(cast, skin.shadow.version)

        sheet.tapHem()
        sheet.advance(1f / 60)
        skin.shape(density = 1f)
        assertTrue(skin.shadow.version > cast)
    }

    // The light is made anew only around the dent: what is left must be as if all of it was.
    @Test
    fun aDentThatMovesAndGoesLeavesNoMark() {
        val sheet = sheetAt()
        val kept = BedsheetSkin(sheet.cloth)
        val one = IntArray(kept.vertices)
        val other = IntArray(kept.vertices)
        val dents =
            listOf(
                Triple(1f, 200f, 200f),
                Triple(.6f, 200f, 200f),
                Triple(1f, 20f, 64f),
                Triple(.3f, 380f, 430f),
                Triple(0f, 380f, 430f),
            )
        kept.shape(density = 1f)
        for ((dent, u, v) in dents) {
            kept.shape(1f, dent, u, v)
            kept.colours(Lamps, Headroom, one)
            val fresh = BedsheetSkin(sheet.cloth)
            fresh.shape(1f, dent, u, v)
            fresh.colours(Lamps, Headroom, other)
            assertContentEquals(other, one, "$dent at $u, $v")
        }
    }

    private fun thrown(
        place: SheetPlace,
        frame: (BedsheetState, BedsheetSkin, Int) -> Unit,
    ) {
        val sheet = sheetAt(place)
        val skin = BedsheetSkin(sheet.cloth)
        sheet.tapHem()
        repeat(150) {
            sheet.advance(1f / 60)
            skin.shape(density = 1f)
            frame(sheet, skin, it)
        }
    }

    private fun highestFrame(place: SheetPlace): Int {
        val sheet = sheetAt(place)
        sheet.tapHem()
        var best = 0
        var most = 0f
        repeat(150) {
            sheet.advance(1f / 60)
            if (sheet.cloth.billow() > most) {
                most = sheet.cloth.billow()
                best = it + 1
            }
        }
        return best
    }

    private fun BedsheetSkin.cornerAt(u: Float, v: Float): Int {
        val x = (u / cloth.place.sheetWidth * (across - 1)).roundToInt()
        val y = (v / cloth.place.length * (down - 1)).roundToInt()
        return y * across + x
    }

    private fun BedsheetSkin.sheetTriangles(action: (Int, Int, Int) -> Unit) {
        for (k in indices.indices step 3) {
            val a = indices[k].toInt() and 0xffff
            val b = indices[k + 1].toInt() and 0xffff
            val c = indices[k + 2].toInt() and 0xffff
            if (a < corners && b < corners && c < corners) action(a, b, c)
        }
    }

    private fun BedsheetSkin.area(a: Int, b: Int, c: Int): Float =
        (positions[2 * b] - positions[2 * a]) * (positions[2 * c + 1] - positions[2 * a + 1]) -
            (positions[2 * b + 1] - positions[2 * a + 1]) * (positions[2 * c] - positions[2 * a])
}
