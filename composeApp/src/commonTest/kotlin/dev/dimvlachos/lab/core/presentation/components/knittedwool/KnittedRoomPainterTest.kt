package dev.dimvlachos.lab.core.presentation.components.knittedwool

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.KnittedWoolColors
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val Density = 2f
private const val Frame = 1f / 60f
private const val Width = 411f
private const val Height = 891f

private val stage = knitLayout(Width, Height)
private val atlas by lazy { bakeKnitAtlasNow(stage, Density) }
private val felt by lazy { bakeKnitFeltNow(stage, KnittedWoolColors.Light.felt, bakeFeltNap()) }

private class Shot(val pixels: IntArray, val width: Int) {
    fun at(x: Float, y: Float): Int = pixels[(y * Density).toInt() * width + (x * Density).toInt()]
}

private fun KnittedRoomPainter.shot(): Shot {
    val image = ImageBitmap((Width * Density).toInt(), (Height * Density).toInt())
    val canvas = Canvas(image)
    canvas.drawRect(
        Rect(0f, 0f, image.width.toFloat(), image.height.toFloat()),
        Paint().apply { color = Color.Magenta },
    )
    drawFelt(canvas)
    cards.indices.forEach { drawCard(canvas, it) }
    return Shot(IntArray(image.width * image.height).also { image.readPixels(it) }, image.width)
}

private fun magenta(pixel: Int): Boolean {
    val red = pixel shr 16 and 0xFF
    val green = pixel shr 8 and 0xFF
    val blue = pixel and 0xFF
    return red - green > 40 && blue - green > 40
}

class KnittedRoomPainterTest {
    init {
        registerComposeGraphics()
    }

    private val state = KnittedRoomState().apply { arrange(stage) }
    private val painter = KnittedRoomPainter(state, atlas, felt, KnittedWoolColors.Light)

    private fun run(seconds: Float) {
        var left = seconds
        while (left > 1e-4f) {
            state.step(minOf(left, Frame))
            left -= Frame
        }
        painter.update()
    }

    private fun pull(card: Int, dx: Float, dy: Float) {
        val rect = stage.cards[card].let { stage.rect(it.column, it.row, it.width, it.height) }
        val x = rect.left + rect.width / 2
        val y = rect.top + rect.height * .3f
        assertTrue(state.press(x, y))
        for (move in 1..12) {
            state.move(x + dx * move / 12, y + dy * move / 12)
            run(Frame)
        }
        run(.5f)
    }

    // Every point of every card, a stitch in from its edge, carried along with the wool.
    private fun holes(shot: Shot): Int {
        val cloth = checkNotNull(state.cloth)
        val give = FloatArray(3)
        var holes = 0
        for (card in stage.cards) {
            val rect = stage.rect(card.column, card.row, card.width, card.height)
            var y = rect.top + stage.stitchHeight * 1.5f
            while (y < rect.bottom - stage.stitchHeight * 1.5f) {
                var x = rect.left + stage.stitchWidth * 1.5f
                while (x < rect.right - stage.stitchWidth * 1.5f) {
                    cloth.smoothed(x, y, give)
                    val toX = (x + give[0]).coerceIn(0f, Width - 1)
                    val toY = (y + give[1]).coerceIn(0f, Height - 1)
                    if (magenta(shot.at(toX, toY))) holes++
                    x += .5f
                }
                y += .5f
            }
        }
        return holes
    }

    @Test
    fun noGapOpensInsideACardAtRest() {
        painter.update()

        assertEquals(0, holes(painter.shot()))
    }

    @Test
    fun theFeltUnderTheCardsIsLeftOut() {
        painter.update()
        val image = ImageBitmap((Width * Density).toInt(), (Height * Density).toInt())
        val canvas = Canvas(image)
        painter.drawFelt(canvas)
        val pixels = IntArray(image.width * image.height).also { image.readPixels(it) }
        val shot = Shot(pixels, image.width)

        val card = stage.cards[0]
        val rect = stage.rect(card.column, card.row, card.width, card.height)
        assertEquals(0, shot.at(rect.left + rect.width / 2, rect.top + rect.height / 2) ushr 24)
        assertEquals(255, shot.at(rect.left + rect.width / 2, Height - 5) ushr 24)
    }

    @Test
    fun noGapOpensInsideACardAtTheLargestPull() {
        for ((card, dx, dy) in
            listOf(Triple(0, -150f, 90f), Triple(1, 160f, 0f), Triple(4, 0f, -150f))) {
            painter.update()
            pull(card, dx, dy)

            assertEquals(0, holes(painter.shot()), "pulling card $card")

            state.cancel()
            run(9f)
        }
    }

    @Test
    fun noCardCornerFoldsOverAtTheLargestPull() {
        painter.update()
        pull(0, -170f, 120f)

        for (mesh in painter.cards) {
            val quads = mesh.quads
            for (quad in mesh.stitchQuadsFrom until quads.quads) {
                fun area(a: Int, b: Int, c: Int): Float {
                    val at = quad * 8
                    val corners = quads.corners
                    return (corners[at + b * 2] - corners[at + a * 2]) *
                        (corners[at + c * 2 + 1] - corners[at + a * 2 + 1]) -
                        (corners[at + b * 2 + 1] - corners[at + a * 2 + 1]) *
                            (corners[at + c * 2] - corners[at + a * 2])
                }
                assertTrue(area(0, 1, 2) > 0 && area(0, 2, 3) > 0, "quad $quad folded")
            }
        }
    }

    @Test
    fun aColourNeverClipsOneChannelAlone() {
        val cream = knitTint(236f, 228f, 211f, 1.4f)
        val red = cream shr 16 and 0xFF
        val green = cream shr 8 and 0xFF
        val blue = cream and 0xFF

        assertEquals(255, red)
        assertEquals(228f / 236f, green / 255f, .005f)
        assertEquals(211f / 236f, blue / 255f, .005f)
        assertEquals(0xFF764E32.toInt(), knitTint(236f, 156f, 100f, .5f))
    }

    // The two patches are plain yarn in refs/room--day-light, whose means these are.
    @Test
    fun plainWoolIsAsLightAsInTheReference() {
        painter.update()
        val shot = painter.shot()

        fun assertMean(left: Int, top: Int, width: Int, height: Int, expected: FloatArray) {
            val sum = FloatArray(3)
            for (y in top until top + height) {
                for (x in left until left + width) {
                    val pixel = shot.pixels[y * shot.width + x]
                    sum[0] += (pixel shr 16 and 0xFF).toFloat()
                    sum[1] += (pixel shr 8 and 0xFF).toFloat()
                    sum[2] += (pixel and 0xFF).toFloat()
                }
            }
            for (i in 0..2) {
                val mean = sum[i] / (width * height)
                assertTrue(
                    abs(mean - expected[i]) < 8f,
                    "channel $i is $mean, the reference ${expected[i]}",
                )
            }
        }
        assertMean(100, 160, 400, 68, floatArrayOf(193.1f, 186.4f, 172.3f))
        assertMean(70, 963, 684, 38, floatArrayOf(179.8f, 173.7f, 160.7f))
    }

    @Test
    fun aChangedStitchTouchesOnlyItsOwnCard() {
        state.reducedMotion = true
        painter.update()
        val before = painter.cards.map { it.quads.colors.copyOf() to it.quads.corners.copyOf() }

        state.flip(KnitTarget.Music)
        var dirty = 0
        repeat(30) {
            state.step(Frame)
            dirty = dirty or painter.update()
        }

        assertEquals(cardBit(2), dirty)
        painter.cards.forEachIndexed { i, mesh ->
            if (i == 2) {
                assertTrue(!mesh.quads.colors.contentEquals(before[i].first))
            } else {
                assertContentEquals(before[i].first, mesh.quads.colors)
                assertContentEquals(before[i].second, mesh.quads.corners)
            }
        }
    }

    @Test
    fun theWoolComesBackToWhereItWas() {
        painter.update()
        val rest = painter.cards.map { it.quads.corners.copyOf() }
        val ground = painter.felt.quads.corners.copyOf()
        pull(0, -120f, 60f)

        state.release(0f, 0f)
        run(12f)

        assertTrue(state.idle)
        painter.cards.forEachIndexed { i, mesh -> assertContentEquals(rest[i], mesh.quads.corners) }
        assertContentEquals(ground, painter.felt.quads.corners)
        assertEquals(0, painter.update())
    }
}
