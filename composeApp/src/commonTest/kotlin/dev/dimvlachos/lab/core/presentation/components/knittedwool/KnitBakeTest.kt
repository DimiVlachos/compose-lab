package dev.dimvlachos.lab.core.presentation.components.knittedwool

import androidx.compose.ui.graphics.ImageBitmap
import co.touchlab.kermit.Logger
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.measureTime

class KnitBakeTest {
    init {
        registerComposeGraphics()
    }

    private fun ImageBitmap.pixels(): IntArray = IntArray(width * height).also { readPixels(it) }

    @Test
    fun theTileRepeatsWithoutASeam() {
        val here = YarnPoint()
        val there = YarnPoint()
        for (ribbed in listOf(false, true)) {
            for (step in 0 until 400) {
                val x = step * .0397f
                val y = step * .0231f % TileStitches
                yarnAt(ribbed, x, y, here)
                for ((dx, dy) in listOf(TileStitches to 0, 0 to TileStitches)) {
                    yarnAt(ribbed, x + dx, y + dy, there)
                    assertEquals(here.height, there.height, .002f, "$ribbed at $x, $y")
                }
            }
        }
    }

    @Test
    fun theGapsBetweenStitchesAreInShade() {
        // The ribbed hems are lit more evenly, so their gaps are shallower.
        for ((ribbed, darkest) in listOf(false to .25f, true to .7f)) {
            val tile = bakeYarnTile(ribbed)
            val least = tile.light.min()
            val most = tile.light.max()
            assertTrue(most in .7f..2f, "ribbed $ribbed: brightest $most")
            assertTrue(least in 0f..most * darkest, "ribbed $ribbed: darkest $least of $most")
            assertTrue(tile.owner.all { it in -1..1 })
        }
    }

    @Test
    fun everyStitchHasAPictureThatIsSolidInItsMiddle() {
        val layout = knitLayout(411f, 891f)
        lateinit var atlas: KnitAtlas
        val took = measureTime {
            atlas = bakeKnitAtlasNow(layout, 2f)
            bakeKnitFeltNow(layout, 0xC9C5BA, bakeFeltNap())
        }
        Logger.withTag("KnittedRoom").i { "JVM bake in ${took.inWholeMilliseconds} ms" }
        assertTrue(took.inWholeMilliseconds < 5000, "$took")

        val pixels = atlas.image.pixels()
        fun alpha(x: Float, y: Float) = pixels[y.toInt() * atlas.image.width + x.toInt()] ushr 24
        for (ribbed in listOf(false, true)) {
            for (column in 0 until TileStitches) {
                for (row in 0 until TileStitches) {
                    val x = atlas.spriteLeft(column, ribbed) + atlas.spriteWidth / 2
                    val y = atlas.spriteTop(row) + atlas.spriteHeight / 2
                    assertTrue(alpha(x, y) > 200, "$ribbed, $column, $row: ${alpha(x, y)}")
                }
            }
        }
        assertEquals(-1, pixels[atlas.whiteY.toInt() * atlas.image.width + atlas.whiteX.toInt()])
    }

    @Test
    fun theFeltReachesPastTheStageAndIsShadedByTheCards() {
        val layout = knitLayout(411f, 891f)
        val felt = bakeKnitFeltNow(layout, 0xC9C5BA, bakeFeltNap())
        assertEquals(716, felt.width)
        val pixels = felt.pixels()
        fun grey(x: Float, y: Float): Float {
            var sum = 0
            var count = 0
            for (dx in -6..6) {
                for (dy in -6..6) {
                    val px = ((x + FeltMargin) * FeltPerDp).toInt() + dx
                    val py = ((y + FeltMargin) * FeltPerDp).toInt() + dy
                    sum += pixels[py * felt.width + px] shr 8 and 0xFF
                    count++
                }
            }
            return sum / count.toFloat()
        }
        val card = layout.cards[0]
        val bottom = (card.row + card.height) * layout.stitchHeight
        val below = grey(200f, bottom + 6f)
        val open = grey(200f, 870f)
        assertTrue(below < open - 10, "$below under the card, $open in the open")
        assertTrue(abs(open - 0xC5) < 30, "$open")
    }
}
