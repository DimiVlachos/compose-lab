package dev.dimvlachos.lab.core.presentation.components.puffernylon

import dev.dimvlachos.lab.core.presentation.ui.PufferNylonColors
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val pattern = pufferPattern(411f, 891f)
private val maps by lazy { pufferMaps(pattern) }

// The mock's numbers for this stage, at its own 1.5 px per dp: x, y, chamber, body, pleats,
// creases, distance to a seam, pucker, then the height with .13, 1 and 1.3 of air.
private class Point(val x: Int, val y: Int, val chamber: Int, val values: FloatArray)

private fun point(x: Int, y: Int, chamber: Int, vararg values: Float) = Point(x, y, chamber, values)

private val points =
    listOf(
        point(45, 45, 0, 27.234f, -.1323f, -.6174f, 27.0287f, 0f, 3.0208f, 27.1109f, 35.2812f),
        point(309, 300, 2, 12.3843f, -.564f, -2.8701f, 9.4041f, 0f, -.7438f, 11.8562f, 15.5714f),
        point(405, 300, 3, 20.0144f, -.1044f, -.8003f, 21.7316f, 0f, 2.0094f, 19.9126f, 25.9169f),
        point(150, 600, 4, 27.3969f, -.0125f, -1.6881f, 35.1054f, 0f, 2.5629f, 27.3608f, 35.5799f),
        point(308, 840, 7, 22.0241f, 0f, -1.3391f, 32.0866f, 0f, 2.0828f, 22.004f, 28.6112f),
        point(308, 1058, 22, 26.8642f, 0f, -1.4552f, 67.9703f, 0f, 2.6444f, 26.8424f, 34.9017f),
        point(90, 1050, 9, 31.3484f, 0f, -.5707f, 60.6779f, 2.802f, .9407f, 28.5378f, 37.9424f),
        point(180, 1223, 13, 12.2801f, -.0555f, -.9988f, 10.1592f, 0f, .9473f, 12.2174f, 15.9014f),
        point(314, 1223, 16, 6.8671f, -2.097f, -.634f, 4.1667f, .0781f, -2.0688f, 4.9799f, 7.04f),
        point(600, 1320, 21, 20.1867f, -.0144f, -.2922f, 18.1657f, 0f, 2.4366f, 20.17f, 26.226f),
        point(8, 90, 1, 5.941f, -1.9899f, -.6375f, 3.3392f, .1958f, -2.1546f, 4.0292f, 5.8115f),
        point(450, 900, 8, 10.717f, -1.0679f, .0795f, 8.7472f, 0f, .1495f, 9.7998f, 13.0149f),
    )

// x, y, then red, green and blue with .13, 1 and 1.3 of air, from the mock with its heights in
// 256ths of a dp, as the maps keep them: its light moves by a few levels with that much.
private val lightPixels =
    listOf(
        intArrayOf(45, 45, 29, 98, 108, 23, 77, 85, 19, 67, 74),
        intArrayOf(309, 300, 46, 111, 119, 43, 93, 100, 36, 89, 96),
        intArrayOf(405, 300, 236, 219, 189, 255, 255, 230, 255, 255, 230),
        intArrayOf(150, 600, 27, 93, 103, 26, 91, 101, 25, 85, 94),
        intArrayOf(308, 840, 29, 96, 106, 36, 111, 122, 34, 110, 121),
        intArrayOf(308, 1058, 40, 114, 125, 44, 122, 134, 44, 122, 134),
        intArrayOf(90, 1050, 91, 141, 150, 72, 135, 146, 70, 134, 145),
        intArrayOf(180, 1223, 22, 73, 80, 41, 103, 114, 31, 94, 103),
        intArrayOf(314, 1223, 26, 87, 96, 35, 117, 129, 35, 118, 130),
        intArrayOf(600, 1320, 40, 110, 121, 80, 148, 160, 73, 146, 158),
        intArrayOf(8, 90, 145, 184, 191, 62, 154, 168, 66, 158, 171),
        intArrayOf(450, 900, 102, 151, 160, 73, 146, 159, 65, 144, 157),
    )

private val darkPixels =
    listOf(
        intArrayOf(45, 45, 15, 55, 63, 11, 43, 49, 10, 37, 42),
        intArrayOf(309, 300, 23, 66, 73, 29, 57, 63, 17, 52, 58),
        intArrayOf(405, 300, 212, 182, 140, 255, 223, 175, 255, 222, 173),
        intArrayOf(314, 1223, 13, 49, 55, 18, 66, 75, 18, 67, 76),
        intArrayOf(8, 90, 133, 147, 149, 42, 92, 103, 48, 96, 106),
    )

// Pixels of four tiles as the mock lights them under one finger and its dent: column and row of
// the tile, then red, green and blue at six places of its 26 by 26.
private val tilePlaces = intArrayOf(1, 1, 9, 9, 13, 13, 17, 7, 6, 20, 24, 24)
private val dentedTiles =
    listOf(
        intArrayOf(7, 18) to
            intArrayOf(
                22,
                75,
                84,
                21,
                72,
                80,
                62,
                107,
                115,
                20,
                69,
                77,
                56,
                96,
                104,
                181,
                208,
                213,
            ),
        intArrayOf(6, 17) to
            intArrayOf(
                49,
                118,
                130,
                135,
                173,
                181,
                37,
                112,
                124,
                48,
                114,
                126,
                28,
                96,
                107,
                29,
                100,
                111,
            ),
        intArrayOf(8, 19) to
            intArrayOf(
                117,
                141,
                146,
                100,
                129,
                136,
                116,
                159,
                168,
                94,
                125,
                132,
                59,
                106,
                116,
                105,
                159,
                169,
            ),
    )

class PufferReliefTest {
    private val light = PufferNylonColors.Light
    private val dark = PufferNylonColors.Dark

    private fun near(expected: Float, actual: Float, what: String, floor: Float = .02f) {
        val within = max(floor, abs(expected) * .01f)
        assertTrue(abs(expected - actual) <= within, "$what: $expected, not $actual")
    }

    private fun channels(argb: Int) =
        intArrayOf(argb shr 16 and 255, argb shr 8 and 255, argb and 255)

    @Test
    fun theMapsAreTheMocks() {
        assertEquals(617, maps.width)
        assertEquals(1337, maps.height)
        for (p in points) {
            val o = p.y * maps.width + p.x
            val where = "at ${p.x},${p.y}"
            assertEquals(p.chamber, maps.chamber[o].toInt(), where)
            near(p.values[0], maps.base[o] / HeightSteps, "body $where")
            near(p.values[1], maps.pleats[o] / HeightSteps, "pleats $where")
            near(p.values[2], maps.creases[o] / HeightSteps, "creases $where")
            val seam = (maps.seam[o].toInt() and 255) / SeamSteps
            near(min(p.values[3], 255 / SeamSteps), seam, "seam $where", .03f)
            near(p.values[4], maps.pucker[o] / HeightSteps, "pucker $where")
        }
    }

    @Test
    fun theHeightsAreTheMocksAtEveryPressure() {
        for ((level, pressure) in floatArrayOf(.13f, 1f, 1.3f).withIndex()) {
            for (p in points) {
                val o = p.y * maps.width + p.x
                near(
                    p.values[5 + level],
                    maps.restingHeight(o, pressure),
                    "height at ${p.x},${p.y} with $pressure",
                )
            }
        }
    }

    private fun lightIsTheMocks(colors: PufferNylonColors, pixels: List<IntArray>) {
        val heights = FloatArray(maps.width * maps.height)
        val tones = pufferTones(colors, 0)
        val row = IntArray(maps.width)
        for ((level, pressure) in floatArrayOf(.13f, 1f, 1.3f).withIndex()) {
            maps.restingHeights(pressure, 0, maps.height, heights)
            for (p in pixels) {
                maps.lightRow(heights, p[1], p[0], p[0] + 1, tones, colors.amb, colors.key, row, 0)
                val actual = channels(row[0])
                for (c in 0..2) {
                    val expected = p[2 + level * 3 + c]
                    assertTrue(
                        abs(expected - actual[c]) <= 2,
                        "at ${p[0]},${p[1]} with $pressure: ${p.drop(2)}, not ${actual.toList()}",
                    )
                }
                assertEquals(255, row[0] ushr 24)
            }
        }
    }

    @Test fun theLightIsTheMocks() = lightIsTheMocks(light, lightPixels)

    @Test fun theLightInTheDarkIsTheMocks() = lightIsTheMocks(dark, darkPixels)

    @Test
    fun noChannelPassesFullOrWrapsRound() {
        val table = PufferLight.slopes
        val gamma = PufferLight.gamma
        val slopes = floatArrayOf(-60f, -6f, -1.2f, -.4f, 0f, .4f, 1.2f, 6f, 60f)
        fun lit(tone: Float, gx: Float, gy: Float, h: Float, shadow: Float): Int =
            nylonLight(table, 3f, 7f, gx, gy, h, 8f, shadow, .0175f, 1f, 1f) { a, b, r, g, bl ->
                nylonColor(gamma, tone, tone, tone, a, b, r, g, bl, 255)
            }
        for (gx in slopes) {
            for (gy in slopes) {
                for (h in floatArrayOf(-8f, 0f, 20f, 90f)) {
                    for (shadow in floatArrayOf(0f, 3f)) {
                        val white = lit(1f, gx, gy, h, shadow)
                        val brighter = lit(40f, gx, gy, h, shadow)
                        assertEquals(255, white ushr 24)
                        for (c in 0..2) {
                            assertTrue(channels(brighter)[c] >= channels(white)[c], "$gx $gy $h")
                        }
                    }
                }
            }
        }
        // White cloth that faces the window, up and to the left.
        assertTrue(channels(lit(1f, .8f, 1.06f, 20f, 0f)).all { it > 220 })
    }

    @Test
    fun anIconsPuckerEndsNineDpOut() {
        val stitches = ArrayList<FloatArray>()
        pattern.stillStitches().let { all ->
            for (i in all.indices step StitchStride) {
                stitches.add(all.copyOfRange(i, i + StitchStride))
            }
        }
        assertEquals(13 + 13 + 2 + 4, stitches.size)
        val x = pattern.centres[PufferChamberId.VolumeDown * 2]
        val y = pattern.centres[PufferChamberId.VolumeDown * 2 + 1]
        fun puckerAt(dx: Float, dy: Float) =
            maps.pucker[((y + dy) * 1.5f).toInt() * maps.width + ((x + dx) * 1.5f).toInt()] /
                HeightSteps
        assertTrue(puckerAt(0f, 0f) > 2f)
        // The two stitches of the minus end 6.3 dp to either side and are 2.3 wide.
        assertEquals(0f, puckerAt(0f, 10f))
        assertEquals(0f, puckerAt(0f, -10f))
        assertTrue(puckerAt(0f, 3f) in .1f..2f)
        for (dx in -18..18) {
            for (dy in -18..18) {
                val from = stitches.minOf { s ->
                    hypot(x + dx - s[0], y + dy - s[1]) - s[3] / 2
                }
                if (from >= 9.7f) assertEquals(0f, puckerAt(dx.toFloat(), dy.toFloat()), "$dx $dy")
            }
        }
    }

    private fun touch(dent: Boolean): PufferTouch {
        val cloth = PufferCloth(411f, 891f)
        val fingers = PufferFingers()
        if (dent) {
            for (j in 0 until cloth.rows) {
                for (i in 0 until cloth.columns) {
                    val x = i * ClothSpacing - 120
                    val y = j * ClothSpacing - 300
                    val r2 = x * x + y * y
                    cloth.dent[j * cloth.columns + i] = exp(-r2 / (2 * 22f * 22f))
                    cloth.crease[j * cloth.columns + i] = exp(-r2 / (4.5f * 22f * 22f))
                }
            }
            val finger = fingers.touch(120f, 300f, 1f, 1)
            fingers.weight[finger] = 1f
            fingers.press[finger] = 1f
        }
        return PufferTouch(
            cloth = cloth,
            fingers = fingers,
            pressure = FloatArray(PufferChamberId.Count) { 1f },
            tones = pufferTones(light, 0),
            amb = light.amb,
            key = light.key,
            added = ShortArray(maps.width * maps.height),
        )
    }

    @Test
    fun aDentedTileIsLitAsTheMockLightsIt() {
        val touch = touch(dent = true)
        val tile = PufferTile(maps)
        assertEquals(26, tile.side)
        for ((at, expected) in dentedTiles) {
            tile.light(at[0], at[1], touch)
            for (n in 0 until tilePlaces.size / 2) {
                val argb = tile.pixels[tilePlaces[n * 2 + 1] * tile.side + tilePlaces[n * 2]]
                assertEquals(255, argb ushr 24)
                for (c in 0..2) {
                    assertTrue(
                        abs(expected[n * 3 + c] - channels(argb)[c]) <= 3,
                        "tile ${at.toList()} place $n: ${expected[n * 3 + c]} ${channels(argb)[c]}",
                    )
                }
            }
        }
        assertTrue(tile.added.any { it < 0 }, "the finger pressed the cloth down")
    }

    @Test
    fun aTileFarFromAnyDentIsClear() {
        val tile = PufferTile(maps)
        tile.light(0, 18, touch(dent = true))
        assertTrue(tile.pixels.all { it == 0 })
    }

    @Test
    fun aTileWithNoDentEqualsTheBakedPicture() {
        val touch = touch(dent = false)
        val tile = PufferTile(maps)
        val heights = FloatArray(maps.width * maps.height)
        maps.restingHeights(1f, 0, maps.height, heights)
        val row = IntArray(maps.width)
        val kept = ByteArray(tile.side * tile.side) { -1 }
        for ((column, line) in listOf(0 to 0, 7 to 18, 16 to 30, 12 to 44, 25 to 55)) {
            tile.light(column, line, touch, kept = kept, crossing = true)
            for (y in 1 until tile.side - 1) {
                val mapY = line * tile.size + y - 1
                if (mapY >= maps.height) continue
                maps.lightRow(heights, mapY, 0, maps.width, touch.tones, 1f, 1f, row, 0)
                for (x in 1 until tile.side - 1) {
                    val mapX = column * tile.size + x - 1
                    if (mapX >= maps.width) continue
                    val lit = channels(tile.pixels[y * tile.side + x])
                    val baked = channels(row[mapX])
                    for (c in 0..2) {
                        assertTrue(
                            abs(lit[c] - baked[c]) <= 3,
                            "$mapX,$mapY: ${baked.toList()}, not ${lit.toList()}",
                        )
                    }
                }
            }
        }
    }
}
