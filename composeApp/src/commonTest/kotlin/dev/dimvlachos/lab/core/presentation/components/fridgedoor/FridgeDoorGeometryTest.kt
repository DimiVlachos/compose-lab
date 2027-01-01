package dev.dimvlachos.lab.core.presentation.components.fridgedoor

import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.presentation.components.perspective.Homography
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val Angles = floatArrayOf(0f, 2.4f, 30f, 64f, 69f)
private val Stages = listOf(411f to 790f, 780f to 270f)

class FridgeDoorGeometryTest {
    @Test
    fun thePageIsProjectedAsThePrototypeProjectsIt() = eachPose { layout, density, angle, shift ->
        val matrix = layout.pageProjection(angle, shift, density, FloatArray(9))
        val width = layout.width
        val height = layout.height

        for ((x, y) in
            listOf(
                RevealStrip to 0f,
                width to 0f,
                RevealStrip to height,
                width * .5f to height * .7f,
            )) {
            val seen = Homography.project(matrix, x * density, y * density)

            assertAt(prototype(layout, width - x, y, angle, 0f, shift) * density, seen, angle)
        }
    }

    @Test
    fun theEdgeStandsSquareBehindThePage() = eachPose { layout, density, angle, shift ->
        val matrix = layout.edgeProjection(angle, shift, density, FloatArray(9))
        val radius = layout.doorWidth - .4f

        for ((depth, y) in listOf(0f to 0f, DoorDepth to 0f, DoorDepth to layout.height)) {
            val seen = Homography.project(matrix, depth * density, y * density)

            assertAt(prototype(layout, radius, y, angle, depth, shift) * density, seen, angle)
        }
    }

    @Test
    fun theShutDoorIsNotMovedAtAll() {
        val layout = FridgeDoorLayout(411f, 790f)

        val matrix = layout.pageProjection(0f, 0f, 3.5f, FloatArray(9))

        val identity = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
        assertTrue(matrix.contentEquals(identity), "${matrix.toList()}")
    }

    @Test
    fun theAngleAndTheRadiusAreFoundFromTheFinger() {
        for ((width, height) in Stages) {
            val layout = FridgeDoorLayout(width, height)
            // A grab further from the hinge than the eye is not one the drag allows.
            val farthest = width * .88f - 8f
            for (radius in listOf(layout.doorWidth * .48f, layout.doorWidth * .7f, farthest)) {
                var angle = 0f
                while (angle <= MaxAngle) {
                    val x = layout.screenX(radius, angle)

                    val found = layout.angleFor(radius, x)
                    assertTrue(abs(found - angle) < .05f, "$radius at $angle: $found")
                    val back = layout.radiusAt(x, angle)
                    assertTrue(abs(back - radius) < .1f, "$radius at $angle: $back")
                    angle += 1.6f
                }
            }
        }
    }

    private fun eachPose(body: (FridgeDoorLayout, Float, Float, Float) -> Unit) {
        for ((width, height) in Stages) {
            val layout = FridgeDoorLayout(width, height)
            for (density in floatArrayOf(1f, 3.5f)) {
                for (angle in Angles) {
                    for (shift in floatArrayOf(0f, 4f)) body(layout, density, angle, shift)
                }
            }
        }
    }

    // The prototype's own proj, and the same rule down the stage.
    private fun prototype(
        layout: FridgeDoorLayout,
        radius: Float,
        y: Float,
        angle: Float,
        depth: Float,
        shift: Float,
    ): Offset {
        val away = layout.width * 3.05f
        val eyeX = layout.width * .12f
        val eyeY = layout.height * .46f
        val sin = sin(angle * PI.toFloat() / 180f)
        val cos = cos(angle * PI.toFloat() / 180f)
        val x = layout.width + shift - radius * cos - depth * sin
        val z = radius * sin - depth * cos
        return Offset(
            eyeX + (x - eyeX) * away / (away - z),
            eyeY + (y - eyeY) * away / (away - z),
        )
    }

    private fun assertAt(expected: Offset, seen: Offset, angle: Float) {
        assertTrue((seen - expected).getDistance() < .1f, "$angle: $seen, not $expected")
    }

    @Test
    fun theLowestShelfStandsClearOfTheSystemsBar() {
        for ((width, height) in listOf(411f to 790f, 780f to 270f)) {
            val plain = FridgeDoorLayout(width, height)
            val barred = FridgeDoorLayout(width, height, bottomInset = 48f)
            val gestures = FridgeDoorLayout(width, height, bottomInset = 24f)

            assertTrue(barred.shelves.last() <= height - 48f, "$width: ${barred.shelves.last()}")
            assertEquals(plain.shelves.last(), gestures.shelves.last(), "$width")
        }
    }
}
