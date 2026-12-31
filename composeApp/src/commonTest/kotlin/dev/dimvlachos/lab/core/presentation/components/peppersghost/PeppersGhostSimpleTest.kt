package dev.dimvlachos.lab.core.presentation.components.peppersghost

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private const val Width = 427
private const val Height = 601

private val Tall = tallGhostLayout(Width.toFloat(), Height.toFloat())

private val Lifts = listOf(0f, .24f, .532f, .72f, .85f, 1f)

private fun settled(p: Float) =
    ghostScene(p, phiOf(p) / 2, ChairPlace.Home, Velvet.Moss, Velvet.Moss, 1f)

private fun recolouring(wipe: Float) =
    ghostScene(1f, phiOf(1f) / 2, ChairPlace.Home, Velvet.Moss, Velvet.Rust, wipe)

private fun channel(pixel: Int, c: Int) = pixel shr (16 - 8 * c) and 255

private fun render(draw: DrawScope.() -> Unit): IntArray {
    val image = ImageBitmap(Width, Height)
    CanvasDrawScope()
        .draw(
            Density(1f),
            LayoutDirection.Ltr,
            Canvas(image),
            Size(Width.toFloat(), Height.toFloat()),
            draw,
        )
    return IntArray(Width * Height).also { image.readPixels(it) }
}

private suspend fun baked(vararg velvets: Velvet): SimplePictures =
    SimplePictures().also { pictures -> pictures.bake(velvets.first(), velvets.toList()) }

class PeppersGhostSimpleTest {
    init {
        registerComposeGraphics()
    }

    private fun SimplePictures.frame(scene: GhostScene, dark: Boolean): IntArray {
        val tiles = SimpleTiles()
        return render { drawGhostSimple(this@frame, tiles, Tall, scene, dark) }
    }

    @Test
    fun theToneTableKeepsToTheCurve() {
        for (i in 0..2000) {
            val light = i / 1000f
            assertEquals(tone(light), ToneTable.of(light), 1f / 255, "$light")
        }
        for (raw in 7..14) {
            val here = ToneTable.stored(raw / 255f)
            assertEquals(tone(decodedLight(raw / 255f)), here, 1f / 255, "raw $raw")
            assertTrue(here > ToneTable.stored((raw - 1) / 255f), "raw $raw")
        }
    }

    @Test
    fun itStaysNearTheSceneWorkedOutInKotlin() = runTest {
        val art = loadGhostArt()
        val pictures = baked(Velvet.Moss)
        val reference = GhostReference(art)
        val cases = Lifts.map { it to false } + (.532f to true) + (1f to true)
        for ((p, dark) in cases) {
            val frame = pictures.frame(settled(p), dark)
            var moved = 0L
            var count = 0
            for (y in 2 until Height step 4) {
                for (x in 2 until Width step 4) {
                    val expected = reference.colour(Tall, settled(p), dark, x, y, 1f)
                    for (c in 0 until 3) {
                        moved += abs(expected[c] - channel(frame[y * Width + x], c))
                        count++
                    }
                }
            }
            val mean = moved / count.toFloat()
            assertTrue(mean <= 10f, "p $p dark $dark: $mean")
        }
    }

    // Where the scene and the same scene with a sign the wrong way round differ, the frame is
    // much the nearer to the right one.
    private suspend fun follows(scene: GhostScene, wrong: GhostScene) {
        val art = loadGhostArt()
        val frame = baked(Velvet.Moss).frame(scene, dark = false)
        val reference = GhostReference(art)
        var near = 0
        var far = 0
        var points = 0
        for (y in 2 until Height step 4) {
            for (x in 2 until Width step 4) {
                val right = reference.colour(Tall, scene, false, x, y, 1f)
                val other = reference.colour(Tall, wrong, false, x, y, 1f)
                if ((0 until 3).sumOf { abs(right[it] - other[it]) } < 30) continue
                points++
                for (c in 0 until 3) {
                    near += abs(right[c] - channel(frame[y * Width + x], c))
                    far += abs(other[c] - channel(frame[y * Width + x], c))
                }
            }
        }
        assertTrue(points > 50, "the two differ at $points points only")
        assertTrue(near < far * .6f, "$near from the scene, $far from the wrong one")
    }

    @Test
    fun aLaggingGlassLeansTheReflectionTheRightWay() = runTest {
        follows(LaggingGlass, LaggingGlass.copy(psi = -LaggingGlass.psi))
    }

    @Test
    fun aMovedChairIsDrawnWhereItWasPut() = runTest {
        val place = MovedChair.place
        follows(MovedChair, MovedChair.copy(place = ChairPlace(-place.x, place.z)))
    }

    @Test
    fun theGhostNeverDarkensTheRoom() = runTest {
        val pictures = baked(Velvet.Moss)
        for (p in Lifts) {
            val scene = settled(p)
            val with = pictures.frame(scene, dark = false)
            val without = pictures.frame(scene.copy(ghost = 0f), dark = false)
            for (i in with.indices) {
                for (c in 0 until 3) {
                    assertTrue(
                        channel(with[i], c) >= channel(without[i], c),
                        "p $p pixel ${i % Width}, ${i / Width}",
                    )
                }
            }
        }
    }

    @Test
    fun theChairKeepsItsWholeOutlineThroughTheBrush() = runTest {
        val pictures = baked(Velvet.Moss, Velvet.Rust)
        fun chair(wipe: Float) = render { drawSimpleChair(pictures, Tall, recolouring(wipe)) }
        val before = chair(0f)
        val after = chair(1f)
        assertTrue(before.indices.count { before[it] ushr 24 == 255 } > 20_000, "a chair")
        for (step in 0..20) {
            val at = chair(step / 20f)
            for (i in at.indices) {
                val alpha = at[i] ushr 24
                assertTrue(
                    abs(alpha - (before[i] ushr 24)) <= 6,
                    "wipe ${step / 20f} at ${i % Width}, ${i / Width}: $alpha",
                )
            }
        }
        val half = chair(.5f)
        assertTrue(half.indices.any { half[it] != before[it] }, "brushing")
        assertTrue(half.indices.any { half[it] != after[it] }, "not done")
    }

    @Test
    fun aVelvetThatIsNotBakedIsDrawnAsTheOneBefore() = runTest {
        val pictures = baked(Velvet.Moss)
        val moss = render { drawSimpleChair(pictures, Tall, settled(1f)) }
        val waiting = render { drawSimpleChair(pictures, Tall, recolouring(0f)) }

        assertTrue(moss.contentEquals(waiting))
    }
}
