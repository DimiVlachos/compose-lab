package dev.dimvlachos.lab.core.presentation.components.secretmirror

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MeshBatchTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    private fun bitmap(width: Int, height: Int, argb: (x: Int, y: Int) -> Int): ImageBitmap =
        imageBitmapOf(IntArray(width * height) { argb(it % width, it / width) }, width, height)

    private fun drawn(width: Int, height: Int, batch: MeshBatch, mesh: InkMesh): PixelMap {
        val target = ImageBitmap(width, height)
        val canvas = Canvas(target)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), Paint().apply { color = White })
        batch.draw(canvas, mesh.positions, mesh.texCoords, mesh.indices)
        return target.toPixelMap()
    }

    @Test
    fun aCheckerHalfAPixelOffIsSampledToGrey() {
        val checker = bitmap(12, 12) { x, y -> if ((x + y) % 2 == 0) Black else Opaque }
        val corners = floatArrayOf(0f, 0f, 8f, 0f, 0f, 8f, 8f, 8f)
        val mesh =
            InkMesh(
                positions = corners,
                texCoords = FloatArray(8) { corners[it] + .5f },
                indices = shortArrayOf(0, 1, 2, 1, 3, 2),
            )
        val pixels = drawn(8, 8, MeshBatch(checker, perUnit = 1f, origin = 0f), mesh)
        for (x in 1..6) for (y in 1..6) {
            assertEquals(.5f, pixels[x, y].red, .05f, "at $x $y")
        }
    }

    @Test
    fun theTextureIsPlacedByItsScaleAndOrigin() {
        // Two pixels a unit, with unit 0 two pixels in: unit 1 lands on pixel 4.
        val marked = bitmap(16, 16) { x, y -> if (x in 4..5 && y in 4..5) Black else Opaque }
        val corners = floatArrayOf(0f, 0f, 8f, 0f, 0f, 8f, 8f, 8f)
        val mesh =
            InkMesh(
                positions = corners,
                texCoords = FloatArray(8) { corners[it] / 2f - 1f },
                indices = shortArrayOf(0, 1, 2, 1, 3, 2),
            )
        val pixels = drawn(8, 8, MeshBatch(marked, perUnit = 2f, origin = 2f), mesh)
        // Target pixel x looks at unit x / 2 - 1, which is bitmap pixel x.
        assertTrue(pixels[4, 4].red < .05f, "${pixels[4, 4]}")
        assertTrue(pixels[2, 2].red > .95f, "${pixels[2, 2]}")
    }

    @Test
    fun aBatchThatAddsLaysLightOnWhatIsThere() {
        val half = bitmap(4, 4) { _, _ -> 0x80FF0000.toInt() }
        val corners = floatArrayOf(0f, 0f, 4f, 0f, 0f, 4f, 4f, 4f)
        val target = ImageBitmap(4, 4)
        val canvas = Canvas(target)
        canvas.drawRect(0f, 0f, 4f, 4f, Paint().apply { color = Color(.25f, .25f, .25f) })
        MeshBatch(MeshTexture(half, 1f, 1f, 0f, 0f), through = null, adds = true)
            .draw(canvas, corners, corners, shortArrayOf(0, 1, 2, 1, 3, 2))
        val pixel = target.toPixelMap()[1, 1]
        assertEquals(.75f, pixel.red, .02f)
        assertEquals(.25f, pixel.green, .02f)
    }

    @Test
    fun thePageMeshChangesSmoothlyAsTheMirrorMovesByPartsOfAPixel() {
        val stripes = bitmap(400, 900) { _, y -> if (y / 3 % 2 == 0) Black else Opaque }
        val batch = MeshBatch(stripes, perUnit = 1f, origin = 0f)
        val r = 200f
        val frames =
            (0..4).map { step ->
                val foot = Offset(200f + step * .25f, 300f + step * .25f)
                val body = MirrorBodyMesh()
                body.shape(foot, r, foot, r, Offset.Zero, 1f)
                drawn(400, 500, batch, body.mesh)
            }
        var between = 0
        var largest = 0f
        // Well inside the flat that faces the viewer, so no flat's edge crosses these pixels.
        for (x in 197..203) for (y in 120..280) {
            for (step in 0 until 4) {
                largest = maxOf(largest, abs(frames[step + 1][x, y].red - frames[step][x, y].red))
            }
            if (frames[1][x, y].red in .2f..(.8f)) between++
        }
        // A .25 px step moves this flat's view .5 px: nearest sampling would jump from 0 to 1.
        assertTrue(largest < .6f, "a pixel jumps by $largest")
        assertTrue(largest > .2f, "nothing moved")
        assertTrue(between > 100, "only $between pixels between the inks")
    }

    @Test
    fun noPaperShowsBetweenTheFlats() {
        val red = bitmap(64, 64) { _, _ -> Red }
        val foot = Offset(100.3f, 200.7f)
        val r = 83.7f
        val body = MirrorBodyMesh()
        body.shape(foot, r, foot, r, Offset.Zero, 1f)
        val pixels = drawn(200, 260, MeshBatch(red, perUnit = 1f, origin = 0f), body.mesh)
        var checked = 0
        for (x in 0 until 200) for (y in 0 until 260) {
            val u = (x + .5f - foot.x) / r
            if (abs(u) > 1f - .006f - 1.5f / r) continue
            val bottom = foot.y + r * (.62f * sqrt(1f - u * u) - .006f)
            if (y + .5f < foot.y - 1.13f * r + 1f || y + .5f > bottom - 1.5f) continue
            assertEquals(Color.Red, pixels[x, y], "a gap at $x $y")
            checked++
        }
        assertTrue(checked > 10_000, "only $checked")
    }

    private companion object {
        val White = Color.White
        const val Black = 0xFF000000.toInt()
        const val Opaque = -1
        const val Red = 0xFFFF0000.toInt()
    }
}
