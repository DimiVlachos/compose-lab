package dev.dimvlachos.lab.core.presentation.components.shadowsculpture

import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureScene.Companion.LampHome
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureScene.Companion.logoToWall
import dev.dimvlachos.lab.core.presentation.components.shadowsculpture.ShadowSculptureScene.Companion.shadowOf
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShadowSculptureGeometryTest {
    private val scene = ShadowSculptureScene(360f, 744f)

    @Test
    fun everyPieceCastsItsPartOfTheLogoWhenTheLampIsHome() {
        for (p in scene.pieces) {
            val s = shadowOf(p, LampHome)
            val cast = scene.project(s.x, s.y, 0f)
            val wall = logoToWall(p.part.x, p.part.y)
            val part = scene.project(wall.x, wall.y, 0f)
            assertTrue(hypot(cast.x - part.x, cast.y - part.y) < .5f, p.id)
        }
    }

    @Test
    fun movingTheLampMovesEachShadowByMinusDeltaTimesKMinusOne() {
        val delta = Offset(.3f, -.12f)
        for (p in scene.pieces) {
            val a = shadowOf(p, LampHome)
            val b = shadowOf(p, LampHome + delta)
            assertEquals(-delta.x * (p.depthK - 1f), b.x - a.x, 1e-4f, p.id)
            assertEquals(-delta.y * (p.depthK - 1f), b.y - a.y, 1e-4f, p.id)
        }
    }

    @Test
    fun theLogosWindowStaysLit() {
        val window = logoToWall(0f, .66f)
        for (p in scene.pieces) assertFalse(covers(p, LampHome, window), p.id)
        val wall = logoToWall(0f, .2f)
        assertTrue(scene.pieces.any { covers(it, LampHome, wall) })
    }

    @Test
    fun theSlotsFitAndKeepApart() {
        for ((w, h) in listOf(360f to 588f, 360f to 744f, 427f to 844f)) {
            val s = ShadowSculptureScene(w, h)
            for (p in s.pieces) {
                val r = p.slot
                val fits =
                    r.left >= -.5f && r.right <= w + .5f && r.top >= 30f && r.bottom <= h + .5f
                assertTrue(fits, "${p.id} at $w×$h: $r")
            }
            val others = s.pieces.filter { it.kind != PieceKind.Fab }
            for (i in others.indices) for (j in i + 1 until others.size) {
                val a = others[i].slot
                val b = others[j].slot
                val clash =
                    a.left < b.right - 1 &&
                        b.left < a.right - 1 &&
                        a.top < b.bottom - 1 &&
                        b.top < a.bottom - 1
                assertFalse(clash, "${others[i].id} and ${others[j].id} at $w×$h")
            }
        }
    }

    @Test
    fun theCompactLayoutIsPickedByMeasuringTheTallOne() {
        assertTrue(ShadowSculptureScene(360f, 588f).compact)
        assertFalse(ShadowSculptureScene(360f, 744f).compact)
        assertFalse(ShadowSculptureScene(427f, 844f).compact)
        val edge = (600..900).first { ShadowSculptureScene.fitsTall(360f, it.toFloat(), 24f) }
        assertTrue(ShadowSculptureScene(360f, edge - 1f).compact)
        assertFalse(ShadowSculptureScene(360f, edge.toFloat()).compact)
    }

    @Test
    fun theCompactLayoutFitsDownToItsMeasuredEdge() {
        val edge = (500..800).first { ShadowSculptureScene.fitsCompact(360f, it.toFloat(), 24f) }
        val s = ShadowSculptureScene(360f, edge.toFloat())
        assertTrue(s.compact)
        val tabTop = s.piece(PieceKind.TabBar).slot.top
        for (p in s.pieces.filter { it.kind != PieceKind.TabBar && it.kind != PieceKind.Fab }) {
            assertTrue(p.slot.bottom <= tabTop - 8f, "${p.id} at 360×$edge: ${p.slot}")
        }
        val over = ShadowSculptureScene(360f, edge - 1f)
        assertTrue(
            over.piece(PieceKind.Photo).slot.bottom > over.piece(PieceKind.TabBar).slot.top - 8f,
        )
    }

    @Test
    fun theHomeBarAndItsBandRiseAboveA48DpNavInset() {
        val s = ShadowSculptureScene(360f, 744f, nav = 48f)
        val labels = 744f - 48f - ShadowSculptureScene.TabH + 44f
        assertFalse(s.onBand(labels), "a tab label")
        assertTrue(s.onBand(labels + 1f))
        assertTrue(s.onBand(744f - 49f))
        assertFalse(s.onBand(744f - 40f), "inside the navigation bar")
        assertTrue(s.onPill(180f, 744f - 61f + 2f))
        assertFalse(s.onPill(180f, 744f - 37f + 2f), "where the bar sits over a 24 dp inset")
    }

    @Test
    fun theTabBarsShadowIsCutFromItsBarNotItsInset() {
        val bar = scene.piece(PieceKind.TabBar)
        assertEquals(66f, bar.shadowHeight)
        assertEquals(66f + 24f, bar.h)
    }

    // Whether [piece]'s shadow, a rounded rect (or a disc) on the wall, covers [point].
    private fun covers(piece: ShadowPiece, lamp: Offset, point: Offset): Boolean {
        val c = shadowOf(piece, lamp)
        val long = max(piece.w, piece.h)
        val k = piece.worldLength * piece.depthK / long
        val dx = point.x - c.x
        val dy = point.y - c.y
        val r = piece.part.rot
        val lx = (dx * cos(r) + dy * sin(r)) / k
        val ly = (-dx * sin(r) + dy * cos(r)) / k
        val hw = piece.w / 2f
        val hh = piece.shadowHeight / 2f
        if (piece.kind == PieceKind.AvatarA || piece.kind == PieceKind.AvatarB)
            return hypot(lx, ly) < hw
        val corner = min(piece.corner, min(hw, hh))
        val qx = abs(lx) - (hw - corner)
        val qy = abs(ly) - (hh - corner)
        if (qx > corner || qy > corner) return false
        if (qx <= 0f || qy <= 0f) return true
        return hypot(qx, qy) < corner
    }
}
