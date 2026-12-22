package dev.dimvlachos.lab.core.presentation.components.charcoalrubbing

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.ui.CharcoalRubbingColors
import dev.dimvlachos.lab.core.presentation.ui.CharcoalRubbingPigments
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val SheetSize = Size(338f, 293f)
private val Words =
    listOf("WREN MILL BRIDGE", "LAID BY HAND, 1887", "IT HAS OUTLASTED", "ELEVEN FLOODS")

private class Type(
    val measurer: TextMeasurer,
    val plaque: FontFamily,
    val note: FontFamily,
    val lines: List<PlaqueLine>,
) {
    fun row(text: String, px: Float) = row(AnnotatedString(text), px)

    fun row(text: AnnotatedString, px: Float) =
        measurer.measure(
            text = text,
            style =
                TextStyle(
                    fontFamily = note,
                    fontWeight = FontWeight.Medium,
                    fontSize = px.sp,
                ),
            density = Density(1f, 1f),
            layoutDirection = LayoutDirection.Ltr,
        )

    fun targets(): List<List<LetterTarget>> {
        val cap = 16f * capRatio(measurer, note, FontWeight.Medium)
        return Words.mapIndexed { i, text ->
            rowTargets(measurer, row(text, 16f), Offset(7f, 360f + 24f * i), cap)
        }
    }
}

@OptIn(ExperimentalTestApi::class)
private fun loadType(): Type {
    var type: Type? = null
    runComposeUiTest {
        var measurer: TextMeasurer? = null
        var plaque: FontFamily? = null
        var note: FontFamily? = null
        setContent {
            measurer = rememberTextMeasurer()
            plaque = plaqueFont()
            note = noteFont()
        }
        waitForIdle()
        val lines = bakePlaque(Words, measurer!!, plaque!!, SheetSize, 1f).lines
        type = Type(measurer!!, plaque!!, note!!, lines)
    }
    return type!!
}

private val Loaded by lazy { loadType() }

private fun contrast(a: Color, b: Color): Float {
    val x = a.luminance() + .05f
    val y = b.luminance() + .05f
    return maxOf(x, y) / minOf(x, y)
}

private fun over(under: Color, top: Color, alpha: Float) =
    Color(
        red = under.red + (top.red - under.red) * alpha,
        green = under.green + (top.green - under.green) * alpha,
        blue = under.blue + (top.blue - under.blue) * alpha,
    )

private fun fade(x: Float, to: Float): Float {
    val t = (x / to).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

class CharcoalRubbingLettersTest {
    @Test
    fun theBottomLineLeavesFirstAndTheOthersFollowApart() {
        val leaves = letterLeaves(Loaded.lines, SheetSize)
        assertEquals(Loaded.lines.map { it.chars.size }, leaves.map { it.size })
        val starts = leaves.map { it.min() }
        for (line in 0 until starts.lastIndex) {
            assertTrue(starts[line] - starts[line + 1] >= .045f - 1e-5f, "$starts")
        }
        for (line in leaves) for (i in 1 until line.size) assertTrue(line[i] > line[i - 1])
        assertTrue(leaves.maxOf { it.max() } + .56f <= .92f, "all land by about p .91")
    }

    @Test
    fun wordsFlyLevelAndInReadingOrder() {
        val lines = Loaded.lines
        val leaves = letterLeaves(lines, SheetSize)
        val targets = Loaded.targets()
        var step = 2
        while (step < 100) {
            val p = step / 100f
            val at =
                lines.indices.map { line ->
                    lines[line].chars.indices.map { i ->
                        flight(lines[line].chars[i], leaves[line][i], targets[line][i], p)
                    }
                }
            for (line in lines.indices) {
                val words = wordsOf(lines[line].text)
                for (i in 1 until at[line].size) {
                    val a = at[line][i - 1] ?: continue
                    val b = at[line][i] ?: continue
                    assertTrue(b.x > a.x, "p $p line $line: letter $i passes its neighbour")
                    if (words[i] == words[i - 1]) {
                        assertTrue(abs(a.baseline - b.baseline) < 2f, "p $p line $line tilts")
                    }
                }
            }
            for (line in 1 until lines.size) {
                fun baselines(k: Int) =
                    lines[k].chars.indices.map {
                        at[k][it]?.baseline ?: lines[k].chars[it].baseline
                    }
                val gap = baselines(line).min() - baselines(line - 1).max()
                assertTrue(gap > 12f, "p $p: lines $line and ${line - 1} are $gap apart")
            }
            step++
        }
    }

    @Test
    fun aFlightStartsOnTheRubbedLetterAndEndsOnItsTarget() {
        val letter = Loaded.lines[0].chars[0]
        val target = LetterTarget(40f, 372f, 11f)
        assertNull(flight(letter, .1f, target, .1f))
        val end = flight(letter, .1f, target, 1f)!!
        assertEquals(1f, end.t)
        assertEquals(target.x, end.x, .001f)
        assertEquals(target.baseline, end.baseline, .001f)
        assertEquals(target.cap, end.cap, .001f)
        val start = flight(letter, .1f, target, .101f)!!
        assertEquals(letter.box.center.x, start.x, .5f)
        assertEquals(letter.baseline, start.baseline, .5f)
        assertEquals(letter.capHeight, start.cap, .5f)
    }

    @Test
    fun theLastFrameSitsOnTheTypedGlyph() {
        val px = 48f
        val text = "WELD, 1887"
        val layout = Loaded.row(text, px)
        val origin = Offset(12f, 20f)
        val cap = px * capRatio(Loaded.measurer, Loaded.note, FontWeight.Medium)
        val targets = rowTargets(Loaded.measurer, layout, origin, cap)
        val atlas =
            bakeAtlas(
                text.filterNot { it == ' ' }.toSet(),
                Loaded.measurer,
                Loaded.plaque,
                Loaded.note,
            )
        var letter = 0
        text.forEachIndexed { i, c ->
            if (c == ' ') return@forEachIndexed
            val target = targets[letter++]
            val only =
                AnnotatedString.Builder(text)
                    .apply {
                        addStyle(SpanStyle(color = Color.Transparent), 0, i)
                        addStyle(SpanStyle(color = Color.White), i, i + 1)
                        addStyle(SpanStyle(color = Color.Transparent), i + 1, text.length)
                    }
                    .toAnnotatedString()
            val expected = draw { drawText(Loaded.row(only, px), topLeft = origin) }.centroid()
            val landed = draw {
                drawGlyph(
                    atlas,
                    c,
                    LETTER_FRAMES - 1,
                    target.x,
                    target.baseline,
                    target.cap,
                    Color.White,
                    1f,
                )
            }
                .centroid()
            assertEquals(expected.x, landed.x, .5f, "x of $c")
            assertEquals(expected.y, landed.y, .5f, "y of $c")
        }
    }

    @Test
    fun everyFlyingLetterReadsAtFourPointFiveToOne() {
        val leaves = letterLeaves(Loaded.lines, SheetSize).flatMap { it.toList() }
        for (colors in listOf(CharcoalRubbingColors.Light, CharcoalRubbingColors.Dark)) {
            val paper = paperColor(colors)
            var step = 0
            while (step <= 50) {
                val p = step / 50f
                for (leave in leaves) {
                    val q = ((p - leave) / .56f).coerceIn(0f, 1f)
                    if (q <= 0f) continue
                    val alpha = letterAlpha(q)

                    val inside = letterLook(inPhoto = true, q = q, colors = colors)
                    assertEquals(CharcoalRubbingPigments.Charcoal, inside.ink)
                    val left = 1 - .93f * fade(q, .12f)
                    val under = mutableListOf(over(paper, CharcoalRubbingPigments.Charcoal, left))
                    if (q >= .1f) under += Color.Black
                    for (below in under) {
                        val around =
                            over(
                                if (below == Color.Black) below else paper,
                                inside.backing,
                                inside.backingAlpha,
                            )
                        val body =
                            over(
                                over(below, inside.backing, inside.backingAlpha),
                                inside.ink,
                                alpha,
                            )
                        assertTrue(
                            contrast(body, around) >= 4.5f,
                            "in the photo, q $q: ${contrast(body, around)}",
                        )
                    }

                    val outside = letterLook(inPhoto = false, q = q, colors = colors)
                    assertEquals(colors.ink, outside.ink)
                    if (q < .1f) continue
                    val crossed =
                        if (q > .97f) listOf(colors.page) else listOf(colors.page, colors.ink)
                    for (below in crossed) {
                        val around = over(below, outside.backing, outside.backingAlpha)
                        val body = over(around, outside.ink, alpha)
                        assertTrue(
                            contrast(body, around) >= 4.5f,
                            "over the note, q $q: ${contrast(body, around)}",
                        )
                    }
                }
                step++
            }
        }
    }

    private fun draw(block: DrawScope.() -> Unit): ImageBitmap {
        val bitmap = ImageBitmap(400, 100)
        CanvasDrawScope()
            .draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), Size(400f, 100f), block)
        return bitmap
    }

    private fun ImageBitmap.centroid(): Offset {
        val pixels = IntArray(width * height).also { readPixels(it) }
        var x = 0.0
        var y = 0.0
        var sum = 0.0
        for (i in pixels.indices) {
            val a = (pixels[i] ushr 24).toDouble()
            x += a * (i % width + .5)
            y += a * (i / width + .5)
            sum += a
        }
        return Offset((x / sum).toFloat(), (y / sum).toFloat())
    }
}
