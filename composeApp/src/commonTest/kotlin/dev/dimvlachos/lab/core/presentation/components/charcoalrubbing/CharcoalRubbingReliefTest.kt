package dev.dimvlachos.lab.core.presentation.components.charcoalrubbing

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val SheetSize = Size(338f, 293f)
private const val SCALE = 1.5f
private val Words =
    listOf("WREN MILL BRIDGE", "LAID BY HAND, 1887", "IT HAS OUTLASTED", "ELEVEN FLOODS")

@OptIn(ExperimentalTestApi::class)
private fun bake(): CharcoalRubbingRelief {
    var plaque by mutableStateOf<Plaque?>(null)
    runComposeUiTest {
        var measurer: TextMeasurer? = null
        var font: FontFamily? = null
        setContent {
            measurer = rememberTextMeasurer()
            font = plaqueFont()
        }
        waitForIdle()
        plaque = bakePlaque(Words, measurer!!, font!!, SheetSize, SCALE)
    }
    return CharcoalRubbingRelief(plaque!!)
}

private val Baked by lazy { bake() }

private fun relief(): CharcoalRubbingRelief = Baked.also { it.clean() }

private fun CharcoalRubbingRelief.stroke(y: Float, left: Float, right: Float, passes: Int = 6) {
    repeat(passes) {
        var x = left
        while (x <= right) {
            dab(x, y, 1f, 0f, 1.1f)
            x += 3f
        }
    }
}

private fun CharcoalRubbingRelief.rubLine(line: Int, share: Float = 1f) {
    val box = lines[line].box
    val right = box.left + box.width * share
    val reach = if (share < 1f) 0f else 6f
    for (dy in listOf(-5f, 0f, 5f)) stroke(box.center.y + dy, box.left - reach, right + reach)
}

private fun CharcoalRubbingRelief.rubAllOver() {
    var y = 0f
    while (y < SheetSize.height) {
        stroke(y, 0f, SheetSize.width, passes = 3)
        y += 5f
    }
}

class CharcoalRubbingReliefTest {
    @Test
    fun onlyPaperWithCharcoalOnItSaysSo() {
        val r = relief()
        assertFalse(r.hasCharcoal)
        r.rubLine(0)
        assertTrue(r.hasCharcoal)
        r.clean()
        assertFalse(r.hasCharcoal)
        r.restore(listOf(1))
        assertTrue(r.hasCharcoal)
        r.wipe(1)
        assertFalse(r.hasCharcoal)
    }

    @Test
    fun thePlaqueHasItsFourLinesInsideThePhoto() {
        val r = relief()
        val photo = photoRect(SheetSize)
        assertEquals(Words, r.lines.map { it.text })
        for (line in r.lines) {
            assertEquals(line.text.count { it != ' ' }, line.chars.size)
            assertTrue(line.box.left > photo.left && line.box.right < photo.right, "$line")
            assertTrue(line.box.top > photo.top && line.box.bottom < photo.bottom, "$line")
        }
        for (i in 1 until r.lines.size) {
            assertTrue(r.lines[i].box.top >= r.lines[i - 1].box.bottom, "lines overlap")
        }
    }

    @Test
    fun anEvenRubBringsUpTheRaisedPartsAndNotTheGround() {
        val r = relief()
        r.rubAllOver()
        val photo = photoRect(SheetSize).deflate(17f)
        var letters = 0f
        var letterCount = 0
        var ground = 0f
        var groundCount = 0
        val heights = mutableListOf<Float>()
        val dark = mutableListOf<Float>()
        for (y in (photo.top * SCALE).toInt() until (photo.bottom * SCALE).toInt()) {
            for (x in (photo.left * SCALE).toInt() until (photo.right * SCALE).toInt()) {
                val i = y * r.width + x
                if (r.curled(x, y)) continue
                heights += r.heights[i]
                dark += r.charcoal[i]
                if (r.plaque.mask[i] > .5f) {
                    letters += r.charcoal[i]
                    letterCount++
                } else if (r.heights[i] < .42f) {
                    ground += r.charcoal[i]
                    groundCount++
                }
            }
        }
        assertTrue(letters / letterCount > .5f, "letters ${letters / letterCount}")
        assertTrue(ground / groundCount < .14f, "ground ${ground / groundCount}")
        val meanH = heights.sum() / heights.size
        val meanD = dark.sum() / dark.size
        var cross = 0.0
        var squareH = 0.0
        var squareD = 0.0
        for (i in heights.indices) {
            val h = (heights[i] - meanH).toDouble()
            val d = (dark[i] - meanD).toDouble()
            cross += h * d
            squareH += h * h
            squareD += d * d
        }
        val correlation = cross / sqrt(squareH * squareD)
        assertTrue(correlation > .85, "correlation $correlation")
    }

    @Test
    fun halfALineIsNotRead() {
        val r = relief()
        r.rubLine(0, share = .45f)
        assertEquals(emptyList(), r.darkLines())
    }

    @Test
    fun aFullStrokeReadsThatLineOnly() {
        val r = relief()
        r.rubLine(1)
        assertEquals(listOf(1), r.darkLines())
        assertEquals(emptyList(), r.darkLines(), "nothing new since the last look")
    }

    @Test
    fun wipingClearsOnlyItsLine() {
        val r = relief()
        r.rubAllOver()
        val before = r.charcoal.copyOf()
        r.wipe(1)
        val box = r.lines[1].box
        var outside = 0
        for (y in 0 until r.height) {
            for (x in 0 until r.width) {
                val i = y * r.width + x
                val inside =
                    x >= (box.left * SCALE).toInt() &&
                        x <= (box.right * SCALE).toInt() + 1 &&
                        y >= (box.top * SCALE).toInt() &&
                        y <= (box.bottom * SCALE).toInt() + 1
                if (inside) continue
                if (r.charcoal[i] != before[i]) outside++
            }
        }
        assertEquals(0, outside)
        val cx = (box.center.x * SCALE).toInt()
        val cy = (box.center.y * SCALE).toInt()
        assertEquals(0f, r.charcoal[cy * r.width + cx])
        assertEquals(listOf(0, 2, 3), r.darkLines())
        r.rubLine(1)
        assertTrue(1 in r.darkLines(), "it can be rubbed again")
    }

    @Test
    fun noDabMarksTheCurledCorner() {
        val r = relief()
        repeat(8) {
            var x = SheetSize.width - 60f
            while (x < SheetSize.width) {
                r.dab(x, SheetSize.height - 8f, .7f, .7f, 1.2f)
                r.dab(SheetSize.width - 8f, SheetSize.height - 60f + x % 60f, 0f, 1f, 1.2f)
                x += 3f
            }
        }
        val edge =
            SheetSize.width * cos(PEEL_ANGLE) + SheetSize.height * sin(PEEL_ANGLE) - CURL_REACH
        var past = 0
        for (y in 0 until r.height) {
            for (x in 0 until r.width) {
                val along = x / SCALE * cos(PEEL_ANGLE) + y / SCALE * sin(PEEL_ANGLE)
                if (along > edge + .01f && r.charcoal[y * r.width + x] > 0f) past++
            }
        }
        assertEquals(0, past)
    }

    @Test
    fun aFrameWithNoNewCharcoalDoesNotCommit() {
        val r = relief()
        r.commit()
        val before = r.commits
        r.commit()
        r.commit()
        assertEquals(before, r.commits)
        r.dab(150f, 150f, 1f, 0f, 1f)
        r.commit()
        assertEquals(before + 1, r.commits)
    }

    @Test
    fun theTwoFrozenImagesTogetherGiveBackTheCharcoal() {
        val r = relief()
        r.rubLine(0)
        r.rubLine(2)
        r.wash(0, 1f)
        val whole = composite(r, r.commit())
        val (kept, taken) = r.split(listOf(0))
        val both = composite(r, kept, taken)
        var worst = 0
        for (i in whole.indices) worst = maxOf(worst, abs((whole[i] ushr 24) - (both[i] ushr 24)))
        assertTrue(worst <= 2, "off by $worst")
        val keptPixels = IntArray(r.width * r.height).also { kept.readPixels(it) }
        val takenPixels = IntArray(r.width * r.height).also { taken.readPixels(it) }
        val box = r.lines[0].box
        val row = (box.center.y * SCALE).toInt()
        val inLine = (box.left * SCALE).toInt() until (box.right * SCALE).toInt()
        assertTrue(inLine.sumOf { takenPixels[row * r.width + it] ushr 24 } > 0)
        assertTrue(
            inLine.sumOf { keptPixels[row * r.width + it] ushr 24 } <
                inLine.sumOf { whole[row * r.width + it] ushr 24 },
        )
        val other = (r.lines[2].box.center.y * SCALE).toInt() * r.width
        assertContentEquals(
            IntArray(r.width) { 0 },
            IntArray(r.width) { takenPixels[other + it] ushr 24 },
        )
    }

    @Test
    fun rubItAllReadsAllFourLines() {
        val r = relief()
        val state =
            CharcoalRubbingState(
                lineCount = 4,
                page =
                    object : CharcoalRubbingPage {
                        override fun dab(
                            x: Float,
                            y: Float,
                            directionX: Float,
                            directionY: Float,
                            press: Float,
                        ) = r.dab(x, y, directionX, directionY, press)

                        override fun darkLines() = r.darkLines()

                        override fun clean() = r.clean()

                        override fun freeze(offFlat: Boolean, taken: List<Int>) = Unit

                        override fun take(lines: List<Int>) = FloatArray(0)

                        override fun land() = Unit

                        override fun unland() =
                            CharcoalRubbingReturn(emptyList(), FloatArray(0), 0, emptyList())

                        override fun drop() = Unit

                        override fun hasText() = false

                        override fun reset() = r.clean()
                    },
            )
        state.layout(SheetSize.width, SheetSize.height, r.lines.map { it.box })
        state.drape()
        repeat(600) { state.advance(1f / 120f) }
        state.rubAll()
        repeat(600) { state.advance(1f / 120f) }
        assertEquals(RubbingStatus.AllUp, state.status)
    }

    private fun composite(r: CharcoalRubbingRelief, vararg layers: ImageBitmap): IntArray {
        val out = ImageBitmap(r.width, r.height)
        val canvas = Canvas(out)
        val paint = Paint()
        for (layer in layers) canvas.drawImage(layer, Offset.Zero, paint)
        return IntArray(r.width * r.height).also { out.readPixels(it) }
    }
}
