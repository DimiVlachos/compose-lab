package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.components.perspective.Homography
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val Halves = intArrayOf(-1, 1)

class GeodeStoneSimpleTest {
    init {
        registerComposeGraphics()
    }

    private fun eachLight(body: (GeodeLight, FloatArray) -> Unit) {
        for (x in -130..130) {
            for (y in -110..110) {
                val light = GeodeLight(x / 100f, y / 100f)
                body(light, geodeFaceWeights(light))
            }
        }
    }

    @Test
    fun theFaceWeightsShareOneAmongThreeLights() = eachLight { light, weights ->
        assertTrue(weights.all { it >= 0f }, "$light")
        assertTrue(abs(weights.sum() - 1f) < 1e-4f, "$light: ${weights.sum()}")
        assertTrue(weights.count { it > 0f } <= 3, "$light: ${weights.toList()}")
    }

    @Test
    fun theFaceWeightsChangeWithoutAJump() {
        eachLight { light, weights ->
            val across = geodeFaceWeights(GeodeLight(light.x + .01f, light.y))
            val down = geodeFaceWeights(GeodeLight(light.x, light.y + .01f))
            for (i in weights.indices) {
                assertTrue(abs(weights[i] - across[i]) < .03f, "$light, face $i")
                assertTrue(abs(weights[i] - down[i]) < .03f, "$light, face $i")
            }
        }
    }

    @Test
    fun aBakedLightGetsItsOwnPictureAlone() {
        GeodeFaceLights.forEachIndexed { i, light ->
            assertEquals(1f, geodeFaceWeights(light)[i], .001f, "$light")
        }
    }

    @Test
    fun thePictureLiesOnTheOpenedPage() {
        val projection = FloatArray(9)
        for (open in listOf(.12f, .45f, 1f)) {
            val pose = geodePose(open, ReferenceLayout)
            for (half in Halves) {
                geodeFaceProjection(pose, half, projection)
                for (x in listOf(-1f, 0f, .7f)) {
                    for (depth in listOf(0f, .5f, 1.48f)) {
                        val seen =
                            Homography.project(
                                projection,
                                336f + x * 300f,
                                474f + half * depth * 300f,
                            )
                        val real = pose.toScreen(Offset(x, half * depth))

                        assertTrue((seen - real).getDistance() < .01f, "o $open: $seen, $real")
                    }
                }
            }
        }
    }

    @Test
    fun thePictureIsCutThroughTheSkinsOwnRim() {
        val mesh = GeodeSkinMesh()
        val projection = FloatArray(9)
        val outline = FloatArray(GeodeRimPoints * 2)
        for (open in listOf(.06f, .12f, .45f, .75f, 1f)) {
            val pose = geodePose(open, ReferenceLayout)
            for (half in Halves) {
                mesh.shape(pose, half)
                geodeFaceProjection(pose, half, projection)
                geodeFaceOutline(projection, mesh.positions, outline)

                for (i in 0 until GeodeRimPoints) {
                    val seen = Homography.project(projection, outline[2 * i], outline[2 * i + 1])
                    val apart =
                        hypot(seen.x - mesh.positions[2 * i], seen.y - mesh.positions[2 * i + 1])

                    assertTrue(apart < .05f, "o $open, point $i is $apart px off")
                }
            }
        }
    }

    @Test
    fun theSkinsRimIsTheCutFacesOutline() {
        val pose = geodePose(1f, ReferenceLayout)
        val mesh = GeodeSkinMesh()
        val outline = GeodeShape.outline(GeodeRimPoints - 1)

        mesh.shape(pose, 1)

        for (i in 0 until GeodeRimPoints) {
            // Both go once round, the mesh from the back of the stone.
            val point = outline[(i + 36) % 48]
            val face = pose.toScreen(Offset(point.x, point.y + GeodeShape.Depth))

            assertEquals(face.x, mesh.positions[2 * i], .05f, "point $i")
            assertEquals(face.y, mesh.positions[2 * i + 1], .05f, "point $i")
        }
    }
}
