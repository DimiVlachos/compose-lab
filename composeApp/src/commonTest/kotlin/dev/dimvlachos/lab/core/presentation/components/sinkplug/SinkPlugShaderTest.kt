package dev.dimvlachos.lab.core.presentation.components.sinkplug

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.shader.compilePixelShader
import dev.dimvlachos.lab.core.presentation.ui.SinkPlugColors
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val Wide = 328
private const val High = 60

private fun difference(a: Int, b: Int): Int =
    max(
        abs((a shr 16 and 255) - (b shr 16 and 255)),
        max(abs((a shr 8 and 255) - (b shr 8 and 255)), abs((a and 255) - (b and 255))),
    )

// The field at a pixel to the dp, its water at [level] after a tap on the plug.
private fun at(level: Float): SinkPlugState {
    val rig = SinkPlugRig("sea glass", width = Wide.toFloat())
    if (level > 0f) {
        rig.tap()
        rig.runUntil { rig.state.level >= level }
    }
    return rig.state
}

class SinkPlugShaderTest {
    init {
        registerComposeGraphics()
    }

    private fun painter(measurer: TextMeasurer, shaded: Boolean): SinkPlugPainter {
        val colors = SinkPlugColors.Light
        return SinkPlugPainter(
            bakeSinkPlug(Wide.toFloat(), 1f, colors, shaders = shaded),
            colors,
            SinkPlugSprites(
                measurer,
                TextStyle(color = colors.letter, fontSize = 22.sp),
                Density(1f),
                lip = colors.letterLip,
                shade = .3f,
                rim = colors.letterRim,
            ),
            if (shaded) compilePixelShader(SinkPlugShaderSource) else null,
        )
    }

    private fun render(painter: SinkPlugPainter, state: SinkPlugState): IntArray {
        val image = ImageBitmap(Wide, High)
        CanvasDrawScope().draw(
            Density(1f),
            LayoutDirection.Ltr,
            Canvas(image),
            Size(Wide.toFloat(), High.toFloat()),
        ) {
            with(painter) { drawBelow(state, null, 0f) }
        }
        return IntArray(Wide * High).also { image.readPixels(it) }
    }

    // The bare basin, as the field's canvas shows it.
    private fun basin(pictures: SinkPlugPictures): IntArray {
        val pixels = IntArray(Wide * High)
        pictures.basin.readPixels(
            pixels,
            startX = BasinLeft.toInt(),
            startY = BasinTop.toInt(),
            width = Wide,
            height = High,
        )
        return pixels
    }

    @Test
    fun theWaterShaderCompiles() {
        assertNotNull(compilePixelShader(SinkPlugShaderSource))
    }

    @Test
    fun fourMomentsOfADrainingBasinAreDrawn() = withMeasurer { measurer ->
        val painter = painter(measurer, shaded = true)
        val frames = listOf(0f, .25f, .6f, 1f).map { render(painter, at(it)) }

        for (i in 1 until frames.size) {
            assertTrue(!frames[i].contentEquals(frames[i - 1]), "frame $i is the one before")
        }
        for (frame in frames) assertTrue(frame[30 * Wide + 100] ushr 24 == 255)
    }

    @Test
    fun aDryBasinIsTheBakedBasin() = withMeasurer { measurer ->
        val painter = painter(measurer, shaded = true)
        val rig = SinkPlugRig("", width = Wide.toFloat())
        rig.tap()
        rig.runUntil { rig.drained }
        val drawn = render(painter, rig.state)
        val bare = basin(painter.pictures)

        var worst = 0
        var where = ""
        for (y in 0 until High) {
            for (x in 0 until Wide - 60) {
                // The wet shine on the glaze lies here for a while after the water.
                if (x in 50..170) continue
                val i = y * Wide + x
                // Nearly clear pixels outside the porcelain lose their colour to rounding.
                if (bare[i] ushr 24 != 255) continue
                val off = difference(drawn[i], bare[i])
                if (off > worst) {
                    worst = off
                    where = "$x, $y"
                }
            }
        }
        assertTrue(worst <= 3, "$worst off at $where")
    }

    @Test
    fun theWaterlineIsWhereTheSimpleVersionHasIt() = withMeasurer { measurer ->
        val shaded = painter(measurer, shaded = true)
        val simple = painter(measurer, shaded = false)
        for (level in listOf(.6f, .68f, .75f)) {
            val state = at(level)
            val dry = basin(shaded.pictures)
            val a = render(shaded, state)
            val b = render(simple, state)
            for (y in 24..36 step 3) {
                fun edge(frame: IntArray) =
                    (2 until Wide).first {
                        difference(frame[y * Wide + it], dry[y * Wide + it]) > 10
                    }

                val first = edge(a)
                val second = edge(b)
                assertTrue(
                    abs(first - second) <= 1.5f,
                    "$first against $second at row $y, level $level",
                )
            }
        }
    }
}
