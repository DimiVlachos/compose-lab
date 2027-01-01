package dev.dimvlachos.lab.core.presentation.components.peppersghost

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private val Tall = tallGhostLayout(427f, 601f)

class PeppersGhostGeometryTest {
    private fun corners(layout: GhostLayout) =
        listOf(
            Offset(0f, 0f),
            Offset(layout.width, 0f),
            Offset(0f, layout.height),
            Offset(layout.width, layout.height),
        )

    private fun map(h: FloatArray, p: Offset): Offset {
        val w = h[6] * p.x + h[7] * p.y + h[8]
        return Offset(
            (h[0] * p.x + h[1] * p.y + h[2]) / w,
            (h[3] * p.x + h[4] * p.y + h[5]) / w,
        )
    }

    @Test
    fun aHingeAtZeroChangesNothing() {
        val identity = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
        val h = Tall.hingeHomography(0f)
        for (i in 0 until 9) assertEquals(identity[i], h[i], 1e-6f, "entry $i")
        for (corner in corners(Tall)) {
            val hit = assertNotNull(Tall.hinge(corner.x, corner.y, 0f))
            assertEquals(corner.x, hit.x, 1e-2f)
            assertEquals(corner.y, hit.down, 1e-2f)
        }
    }

    @Test
    fun thePhotosHomographyAgreesWithTheHingeAtEveryLift() {
        for (step in 0..100) {
            val p = step / 100f
            val angle = phiOf(p)
            val h = Tall.hingeHomography(angle)
            for (corner in corners(Tall)) {
                val screen = map(h, corner)
                // Edge on, the plane can't be met from the eye: there's nothing to agree with.
                val hit = Tall.hinge(screen.x, screen.y, angle) ?: continue
                val back = map(h, Offset(hit.x, hit.down))
                assertTrue(
                    hypot(back.x - screen.x, back.y - screen.y) < .1f,
                    "p $p corner $corner: $back against $screen",
                )
                if (angle < 1.3f) {
                    assertEquals(corner.x, hit.x, .1f, "p $p")
                    assertEquals(corner.y, hit.down, .1f, "p $p")
                }
            }
        }
    }

    @Test
    fun aFloorPointGoesToTheScreenAndBack() {
        for (x in listOf(-.4f, 0f, .56f)) {
            for (z in listOf(NearZ, HomeZ, FarZ)) {
                val screen = Tall.screenOfFloor(x, z)
                val floor = Tall.floorAt(screen.x, screen.y)
                assertEquals(x, floor.x, 1e-4f)
                assertEquals(z, floor.z, 1e-4f)
            }
        }
    }

    @Test
    fun theFourByFourMatrixMapsTheCornersAsTheThreeByThreeDoes() {
        for (angle in listOf(0f, .3f, .9f, (PI / 4).toFloat())) {
            val h = Tall.hingeHomography(angle)
            val matrix = projectionMatrix(h)
            for (corner in corners(Tall)) {
                val expected = map(h, corner)
                val actual = matrix.map(corner)
                assertEquals(expected.x, actual.x, .01f, "angle $angle $corner")
                assertEquals(expected.y, actual.y, .01f, "angle $angle $corner")
            }
        }
    }

    @Test
    fun theSizeRuleGivesTheWholeFocalLengthToATallPhone() {
        assertEquals(1.75f * 427, Tall.focal, .01f)
        assertEquals(601 - 104 - 1.2f * Tall.focal / 2.9f, Tall.horizon, .01f)
    }

    @Test
    fun theRoomPictureCoversTheVisibleHero() {
        val heroes =
            // The sheet of a tall layout covers the hero's lowest 20 dp.
            listOf(
                    tallGhostLayout(427f, 601f),
                    tallGhostLayout(427f, 270f),
                    tallGhostLayout(360f, 420f),
                    tallGhostLayout(700f, 900f),
                )
                .map { it to it.height - SheetOverlap } +
                listOf(
                        wideGhostLayout(480f, 270f),
                        wideGhostLayout(500f, 270f),
                        wideGhostLayout(860f, 270f),
                        wideGhostLayout(1280f, 752f),
                    )
                    .map { it to it.height }
        for ((layout, visible) in heroes) {
            val where = "${layout.width} x ${layout.height}"
            val f = layout.focal
            assertTrue(layout.width <= 2 * RoomReachSide * f + .01f, "$where sides")
            assertTrue(layout.horizon - RoomReachUp * f <= .01f, "$where top")
            assertTrue(layout.horizon + RoomReachDown * f >= visible - .01f, "$where bottom")
        }
    }

    @Test
    fun theChairAtHomeClearsTheHeaderAndTheRestingCircle() {
        val layouts =
            listOf(
                wideGhostLayout(480f, 270f),
                wideGhostLayout(500f, 270f),
                tallGhostLayout(480f, 270f),
                tallGhostLayout(500f, 270f),
            )
        for (layout in layouts) {
            val where = "${layout.width} x ${layout.height} wide=${layout.wide}"
            val chair = layout.chairDrawn(ChairPlace.Home)
            assertTrue(chair.top >= HeaderHeight, "$where header: ${chair.top}")
            // The circle's whole travel is one column at the right.
            val circleLeft = layout.gripX - PillRest / 2
            assertTrue(chair.right <= circleLeft, "$where circle: ${chair.right} $circleLeft")
            assertTrue(layout.pillRests, "$where rests as a circle")
        }
    }

    @Test
    fun theChairsOutlineIsTheSpritesAlpha() {
        val box = Tall.chairDrawn(ChairPlace.Home)
        val sprite = Tall.spriteRect(ChairPlace.Home)
        assertTrue(box.left > sprite.left && box.right < sprite.right && box.top > sprite.top)
        assertEquals(sprite.bottom, box.bottom, .01f)
    }

    @Test
    fun theFloorHoldsTheChair() {
        val near = boundChair(-9f, 0f)
        assertEquals(NearZ, near.z, 1e-6f)
        assertEquals(-.29f, near.x, 1e-6f)
        val far = boundChair(9f, 9f)
        assertEquals(FarZ, far.z, 1e-6f)
        assertEquals(.56f, far.x, 1e-6f)
        assertEquals(-.40f, boundChair(-9f, 9f).x, 1e-6f)
        assertEquals(.29f, boundChair(9f, 0f).x, 1e-6f)
    }

    @Test
    fun theChairGoesWhereTheFingerPutsItsFeet() {
        val place = ChairPlace(.2f, 3.5f)
        val feet = Tall.screenOfFloor(place.x, place.z)
        val under = Tall.placeUnder(feet.x, feet.y)
        assertEquals(place.x, under.x, 1e-4f)
        assertEquals(place.z, under.z, 1e-4f)
        // Above the horizon there is no floor: the chair stops at the back.
        assertEquals(FarZ, Tall.placeUnder(feet.x, 0f).z, 1e-6f)
    }

    @Test
    fun theSceneFollowsTheOneNumber() {
        val moss = Velvet.Moss
        val place = ChairPlace(.3f, 3.6f)
        fun at(p: Float) = ghostScene(p, phiOf(p) / 2, place, from = moss, to = moss, wipe = 1f)

        val photo = at(0f)
        assertEquals(0f, photo.phi)
        assertEquals(0f, photo.solid)
        assertEquals(ChairPlace.Home, photo.place)

        val ghost = at(TiltShare)
        assertEquals((PI / 2).toFloat(), ghost.phi, 1e-5f)
        assertEquals(0f, ghost.psi, 1e-5f)
        assertEquals(.62f, ghost.ghost, 1e-6f)
        assertEquals(1f, ghost.backdrop, 1e-6f)
        assertEquals(place.z, ghost.place.z, 1e-5f)

        val lit = at(1f)
        assertEquals(1f, lit.light, 1e-6f)
        assertEquals(1f, lit.solid, 1e-6f)
        assertEquals(.95f, lit.ghost, 1e-6f)

        assertTrue(at(.3f).place.z < place.z && at(.3f).place.z > HomeZ)
        assertEquals(
            .48f * .62f,
            ghostScene(TiltShare, 0f, place, Velvet.Oat, Velvet.Oat, 1f).ghost,
            1e-6f,
        )
    }

    @Test
    fun theGlassStaysInsideTheHero() {
        for (step in 0..20) {
            val theta = step / 20f * (PI / 4).toFloat()
            val half = Tall.glassHalfWidth(theta)
            val depth = Tall.glassDepth(theta)
            assertTrue(depth >= Tall.height && depth <= Tall.height * 1.145f + .01f)
            val corner = map(Tall.hingeHomography(theta), Offset(Tall.width / 2 + half, depth))
            assertTrue(corner.x <= Tall.width, "theta $theta: ${corner.x}")
            assertTrue(abs(min(half, Tall.width) - max(half, 0f)) < 1e-6f)
        }
    }
}
