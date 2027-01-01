package dev.dimvlachos.lab.core.presentation.components.geode

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.shader.PixelShader
import dev.dimvlachos.lab.core.presentation.shader.compilePixelShader
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private val Open = geodePose(1f, PixelLayout)
private val Photo = geodeLiftRect(PixelLayout.area, Dpr)

private val Red by lazy { solid(200, 40, 30, 1920, 960) }
private val Green by lazy { solid(30, 200, 40, 1920, 960) }
private val RedFace by lazy { solid(200, 40, 30, 672, 948) }
private val GreenFace by lazy { solid(30, 200, 40, 672, 948) }
private val Blue by lazy { solid(30, 40, 200, 512, 640) }
private val Gold by lazy { solid(200, 180, 30, 512, 640) }

// What each of a shader's images was last set to.
private class Bound(private val real: PixelShader) : PixelShader by real {
    val images = HashMap<String, ImageBitmap>()

    override fun set(name: String, image: ImageBitmap, smooth: Boolean) {
        images[name] = image
        real.set(name, image, smooth)
    }
}

private val Shaded by lazy {
    GeodeLiftShader(assertNotNull(compilePixelShader(GeodeLiftSource)))
}

private fun at(u: Float, index: Int = 6) = geodeLift(Open, index, u, Photo, Dpr)

private fun shaded(u: Float, atlas: ImageBitmap, full: ImageBitmap?): IntArray {
    val photos = GeodePhotos(atlas, atlas)
    return rendered { with(Shaded) { drawLift(at(u), photos, full, GeodeLight.Rest) } }
}

private fun simple(u: Float, face: ImageBitmap, full: ImageBitmap?): IntArray {
    val lift =
        GeodeLiftSimple(
            GeodeSimpleMaps(
                List(5) { face },
                GeodeSkin(face, Color.Gray),
                face,
            ),
        )
    return rendered { with(lift) { drawLift(at(u), full, GeodeLight.Rest) } }
}

class GeodeLiftRenderTest {
    init {
        registerComposeGraphics()
    }

    @Test
    fun atRestOnlyTheCrystalsOwnPictureIsRead() {
        assertContentEquals(shaded(0f, Red, Blue), shaded(0f, Red, Gold))
        assertContentEquals(simple(0f, RedFace, Blue), simple(0f, RedFace, Gold))
    }

    @Test
    fun fromThreeTenthsOnlyTheFullPhotoIsRead() {
        for (u in listOf(.3f, .7f, 1f)) {
            assertContentEquals(shaded(u, Red, Blue), shaded(u, Green, Blue), "shader, u $u")
            assertContentEquals(
                simple(u, RedFace, Blue),
                simple(u, GreenFace, Blue),
                "simple, u $u",
            )
        }
    }

    private fun Bound.assertHoldsNone(vararg private: ImageBitmap) {
        for ((name, image) in images) assertTrue(private.none { it === image }, "$name is held")
    }

    @Test
    fun aForgottenPainterHoldsNoPrivatePicture() {
        val photos = GeodePhotos(Red, Green)

        val lifting = Bound(assertNotNull(compilePixelShader(GeodeLiftSource)))
        val lift = GeodeLiftShader(lifting)
        rendered { with(lift) { drawLift(at(.6f), photos, Blue, GeodeLight.Rest) } }
        lift.forget()
        lifting.assertHoldsNone(Red, Green, Blue)

        val drawing = Bound(assertNotNull(compilePixelShader(GeodeStoneSource)))
        val stone = GeodeStoneShader(drawing)
        val maps = flatMaps(solid(0, 0, 0))
        rendered { with(stone) { drawStone(GeodeStoneFrame(Open, sandDim = .46f), maps, photos) } }
        stone.forget()
        drawing.assertHoldsNone(Red, Green)

        val plain =
            GeodeLiftSimple(
                GeodeSimpleMaps(List(5) { RedFace }, GeodeSkin(RedFace, Color.Gray), RedFace),
            )
        rendered { with(plain) { drawLift(at(.6f), Blue, GeodeLight.Rest) } }
        assertTrue(plain.holdsPhoto)
        plain.forget()
        assertFalse(plain.holdsPhoto)
    }

    @Test
    fun theShaderNeverPassesItsAlpha() {
        for (u in listOf(0f, .15f, .6f, 1f)) {
            val pixels = shaded(u, Red, Blue)
            for (i in pixels.indices) {
                val p = pixels[i]
                val a = p.alpha()

                assertTrue(p.red() <= a && p.green() <= a && p.blue() <= a, "u $u, pixel $i")
            }
        }
    }

    @Test
    fun bothVersionsDrawTheSameOutline() {
        for (u in listOf(.02f, .3f, .6f, 1f)) {
            val theirs = shaded(u, Red, Blue)
            val mine = simple(u, RedFace, Blue)
            // 1.5 dp, in whole pixels; the shadow's alpha stays well under this.
            val near = 2
            var off = 0
            var drawn = 0
            fun inside(pixels: IntArray, x: Int, y: Int) = pixels[y * Wide + x].alpha() > 190
            for (y in near until Tall - near) {
                for (x in near until Wide - near) {
                    val there = inside(theirs, x, y)
                    if (there) drawn++
                    if (there == inside(mine, x, y)) continue
                    var onTheEdge = false
                    for (dy in -near..near) {
                        for (dx in -near..near) {
                            if (inside(theirs, x + dx, y + dy) != there) onTheEdge = true
                        }
                    }
                    if (!onTheEdge) off++
                }
            }

            assertTrue(drawn > 2000, "u $u: $drawn px")
            assertTrue(off == 0, "u $u: $off px more than 1.5 dp off")
        }
    }
}
