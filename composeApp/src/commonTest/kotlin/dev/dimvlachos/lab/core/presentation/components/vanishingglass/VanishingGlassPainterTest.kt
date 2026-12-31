package dev.dimvlachos.lab.core.presentation.components.vanishingglass

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.dimvlachos.lab.core.presentation.canvas2d.imageBitmapOf
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private val VanishingGlassImages.boxes: List<Rect>
    get() = shapes.map { it.box }

class VanishingGlassPainterTest {
    @BeforeTest fun registerGraphics() = registerComposeGraphics()

    @Test
    fun atRestTheDrawingIsThePhoto() = drawn {
        val boxes = images.boxes
        val rest = render(Posed(boxes, level = Off))

        assertWithin(2, images.photo.pixels(), rest)
    }

    @Test
    fun fullOfOilItIsTheCleanPhoto() = drawn {
        val full = render(Posed(images.boxes, level = 1f, colour = all(1f)))
        val gone =
            render(
                Posed(images.boxes, level = 1f, colour = all(1f), gone = all(1f)),
            )

        assertWithin(2, images.clean.pixels(), full)
        assertWithin(2, images.clean.pixels(), gone)
    }

    @Test
    fun withTheOilOffEachFigureIsItsGlass() = drawn {
        val glass = images.glass.pixels()
        val out = render(Posed(images.boxes, level = Off, colour = all(1f)))

        forEachCovered { cell, x, y, at ->
            val from = y * images.glass.width + cell.atlasLeft + x
            assertTrue(difference(glass[from], out[at]) <= 3, "${cell.owner} at $x, $y")
        }
    }

    @Test
    fun underTheLineNoGlassIsLeft() = drawn {
        val scene =
            Posed(
                images.boxes,
                level = waist(GlassObject.PasserBy),
                colour = all(1f),
            )
        val painter = VanishingGlassPainter(images)
        val out = render(scene, painter)
        val bare = render(scene, VanishingGlassPainter(withoutCovers()))

        for (at in out.indices) {
            val x = at % PhotoWidth
            val y = at / PhotoWidth
            if (y < painter.lineY(x + .5f) + 16) continue
            assertTrue(difference(out[at], bare[at]) <= 1, "glass left at $x, $y")
        }
    }

    @Test
    fun acrossTheLineTheGlassFadesOutInSmallSteps() = drawn {
        val level = waist(GlassObject.PasserBy)
        val scene = Posed(images.boxes, level = level, colour = all(1f), tint = 0f)
        val painter = VanishingGlassPainter(images)
        val out = render(scene, painter)
        val bare = render(scene, VanishingGlassPainter(withoutCovers()))
        val whole = render(Posed(images.boxes, level = Off, colour = all(1f), tint = 0f))
        val cell = GlassCells[GlassObject.PasserBy.ordinal]
        var steps = 0

        for (x in cell.left until cell.left + cell.width) {
            val line = painter.lineY(x + .5f).toInt()
            var last = -1f
            for (y in line - 8..line + 22) {
                val at = y * PhotoWidth + x
                val strength = strength(out[at], bare[at], whole[at])
                if (strength == null || !covered(cell, x - cell.left, y - cell.top)) {
                    last = -1f
                    continue
                }
                if (last >= 0) {
                    assertTrue(abs(strength - last) <= .30f, "$last to $strength at $x, $y")
                    steps++
                }
                last = strength
            }
        }
        assertTrue(steps > 200, "only $steps rows compared")
    }

    @Test
    fun noSeamShowsAtTheEdgesOfTheObjectsRectangles() = drawn {
        val photo = images.photo.pixels()
        val clean = images.clean.pixels()
        val scenes =
            GlassObject.entries.map { one ->
                FloatArray(3) { if (it == one.ordinal) .5f else 0f }
            } + listOf(all(.5f))

        for (colour in scenes) {
            val out = render(Posed(images.boxes, level = Off, colour = colour))
            for (rect in GlassRects.flatten()) {
                val pairs =
                    (rect.left until rect.right).flatMap {
                        listOf(
                            it to rect.top to (it to rect.top - 1),
                            it to rect.bottom - 1 to (it to rect.bottom),
                        )
                    } +
                        (rect.top until rect.bottom).flatMap {
                            listOf(
                                rect.left to it to (rect.left - 1 to it),
                                rect.right - 1 to it to (rect.right to it),
                            )
                        }
                for ((a, b) in pairs) {
                    if (!inPhoto(a) || !inPhoto(b) || inAFigure(a) || inAFigure(b)) continue
                    val i = a.second * PhotoWidth + a.first
                    val j = b.second * PhotoWidth + b.first
                    val own = maxOf(difference(photo[i], photo[j]), difference(clean[i], clean[j]))
                    val step = difference(out[i], out[j]) - own
                    assertTrue(step <= 3, "a step of $step at $a, colour ${colour.toList()}")
                }
            }
        }
    }

    @Test
    fun aGoneObjectShowsNoGlassAtAnyLevel() = drawn {
        for (level in listOf(Off, .2f, .46f, .8f, 1f)) {
            val scene = Posed(images.boxes, level = level, colour = all(1f), gone = all(1f))

            val out = render(scene)
            val bare = render(scene, VanishingGlassPainter(withoutCovers()))

            assertWithin(0, bare, out)
        }
    }

    @Test
    fun aSlightlyHigherLevelChangesNothingSuddenlyAwayFromTheLine() = drawn {
        for (level in listOf(.05f, .2f, .35f, .45f, .52f, .7f, .9f)) {
            val low = VanishingGlassPainter(images)
            val high = VanishingGlassPainter(images)
            val a = render(Posed(images.boxes, level = level, colour = all(1f)), low)
            val b =
                render(
                    Posed(images.boxes, level = level + .002f, colour = all(1f)),
                    high,
                )

            for (at in a.indices) {
                val x = at % PhotoWidth
                val y = at / PhotoWidth
                if (abs(y - low.lineY(x + .5f)) <= 24 || abs(y - high.lineY(x + .5f)) <= 24) {
                    continue
                }
                assertTrue(difference(a[at], b[at]) <= 24, "a jump at $x, $y, level $level")
            }
        }
    }

    @Test
    fun noStepShowsAtABandsFloor() = drawn {
        for (part in listOf(GlassObject.PasserBy, GlassObject.Umbrella, GlassObject.TrashCan)) {
            val scene = Posed(images.boxes, level = waist(part), colour = all(1f))
            val floors = mutableListOf<Int>()
            val painter = VanishingGlassPainter(images)
            painter.onBandPath = { _, _, floor -> floors += floor.toInt() }
            val out = render(scene, painter)
            val bare =
                render(
                    Posed(
                        images.boxes,
                        level = scene.level,
                        colour = all(1f),
                        tint = 0f,
                    ),
                    VanishingGlassPainter(withoutCovers()),
                )

            assertTrue(floors.isNotEmpty())
            for (floor in floors.distinct().filter { it in 1 until PhotoHeight }) {
                for (x in 0 until PhotoWidth) {
                    // The surface's own lines are steps by design.
                    if (floor - painter.lineY(x + .5f) in -17f..10f) continue
                    val above = (floor - 1) * PhotoWidth + x
                    val below = floor * PhotoWidth + x
                    val step =
                        difference(out[above], out[below]) - difference(bare[above], bare[below])
                    assertTrue(step <= 6, "a step of $step at $x, $floor")
                }
            }
        }
    }

    @Test
    fun noPathIsTallerThanItsBand() = drawn {
        val scene =
            Posed(
                images.boxes,
                level = waist(GlassObject.PasserBy),
                colour = all(1f),
                swell = .0075f,
            )
        val painter = VanishingGlassPainter(images)
        val paths = mutableListOf<Triple<Rect, Float, Float>>()
        painter.onBandPath = { bounds, top, floor -> paths += Triple(bounds, top, floor) }

        render(scene, painter)

        assertTrue(paths.size > 8)
        val lines = (0 until PhotoWidth).map { painter.lineY(it + .5f) }
        val tallest = ceil(lines.max() - lines.min()) + 3 + 14 + 4
        for ((bounds, top, floor) in paths) {
            assertTrue(bounds.top >= top && bounds.bottom <= floor, "$bounds in $top to $floor")
            assertTrue(floor - top <= tallest, "a band of ${floor - top}, $tallest at most")
        }
    }

    @Test
    fun theFiguresEdgeStaysPutAsTheColourStartsToRun() = drawn {
        for (level in listOf(Off, VanishingGlassRest)) {
            val still = render(Posed(images.boxes, level = level))
            val started = render(Posed(images.boxes, level = level, colour = all(.02f)))

            assertWithin(3, still, started)
        }
    }

    @Test
    fun theColourIsDarkestJustUnderTheDrainEdge() = drawn {
        val photo = images.photo.pixels()
        val out = render(Posed(images.boxes, level = Off, colour = all(.5f)))
        val cell = GlassCells[GlassObject.PasserBy.ordinal]
        val box = images.boxes[GlassObject.PasserBy.ordinal]
        val edge = ((box.top - .05f + box.bottom + .05f) / 2 * PhotoHeight).toInt()

        fun brightness(rows: IntRange): Float {
            var out_ = 0L
            var photo_ = 0L
            for (y in rows) {
                for (x in cell.left until cell.left + cell.width) {
                    if (!covered(cell, x - cell.left, y - cell.top)) continue
                    out_ += sum(out[y * PhotoWidth + x])
                    photo_ += sum(photo[y * PhotoWidth + x])
                }
            }
            assertTrue(photo_ > 0, "no figure in $rows")
            return out_.toFloat() / photo_
        }

        val under = brightness(edge + 22..edge + 32)
        val further = brightness(edge + 70..edge + 100)

        assertTrue(under < further - .08f, "$under under the edge, $further further down")
    }

    @Test
    fun theShadowHoldsItsWarmSpecks() = drawn {
        val scene = Posed(images.boxes, level = Off, colour = all(1f))
        val black =
            images.specks.map { speck ->
                imageBitmapOf(
                    IntArray(speck.width * speck.height) { 0xff shl 24 },
                    speck.width,
                    speck.height,
                )
            }
        val out = render(scene)
        val plain = render(scene, VanishingGlassPainter(images.with(specks = black)))

        val warm =
            out.indices.count {
                val red = (out[it] shr 16 and 0xff) - (plain[it] shr 16 and 0xff)
                val blue = (out[it] and 0xff) - (plain[it] and 0xff)
                red >= 6 && red > blue
            }

        assertTrue(warm > 200, "$warm warm pixels")
    }

    @Test
    fun withTheOilOffNoneOfItIsDrawn() = drawn {
        val painter = VanishingGlassPainter(images)
        var paths = 0
        painter.onBandPath = { _, _, _ -> paths++ }

        render(Posed(images.boxes, level = Off, swell = .0075f), painter)

        assertEquals(0, paths)
    }

    @Test
    fun aFigureWhollyUnderTheOilIsNotFaded() = drawn {
        val painter = VanishingGlassPainter(images)
        var paths = 0
        painter.onBandPath = { _, _, _ -> paths++ }

        render(Posed(images.boxes, level = .9f, colour = all(1f)), painter)

        // The oil's own surface.
        assertEquals(1, paths)
    }

    private class Drawn(val images: VanishingGlassImages) {
        fun render(
            scene: GlassScene,
            painter: VanishingGlassPainter = VanishingGlassPainter(images),
        ): IntArray {
            val target = ImageBitmap(PhotoWidth, PhotoHeight)
            CanvasDrawScope().draw(
                // Two, so that a pixel of the prototype's canvas is one of the photo's.
                Density(2f),
                LayoutDirection.Ltr,
                Canvas(target),
                Size(PhotoWidth.toFloat(), PhotoHeight.toFloat()),
            ) {
                painter.draw(this, scene)
            }
            return target.pixels()
        }

        private val coverPixels = images.covers.map { it.pixels() }

        fun covered(cell: GlassCell, x: Int, y: Int): Boolean =
            x in 0 until cell.width &&
                y in 0 until cell.height &&
                coverPixels[cell.owner.ordinal][y * cell.width + x] ushr 24 >= 254

        fun inAFigure(point: Pair<Int, Int>): Boolean = GlassCells.any {
            val x = point.first - it.left
            val y = point.second - it.top
            x in 0 until it.width &&
                y in 0 until it.height &&
                coverPixels[it.owner.ordinal][y * it.width + x] ushr 24 > 0
        }

        fun forEachCovered(check: (GlassCell, x: Int, y: Int, at: Int) -> Unit) {
            for (cell in GlassCells) {
                for (y in 0 until cell.height) {
                    for (x in 0 until cell.width) {
                        if (covered(cell, x, y)) {
                            check(cell, x, y, (cell.top + y) * PhotoWidth + cell.left + x)
                        }
                    }
                }
            }
        }

        fun waist(part: GlassObject): Float {
            val box = images.boxes[part.ordinal]
            return 1f - (box.top + box.bottom) / 2
        }

        fun withoutCovers(): VanishingGlassImages =
            images.with(
                covers =
                    images.covers.map {
                        imageBitmapOf(IntArray(it.width * it.height), it.width, it.height)
                    },
            )
    }

    // The values the state hands the painter, posed.
    private class Posed(
        boxes: List<Rect>,
        override val level: Float,
        private val colour: FloatArray = FloatArray(3),
        private val gone: FloatArray = FloatArray(3),
        override val swell: Float = 0f,
        override val tint: Float = oilTint(level),
    ) : GlassScene {
        override val time: Float
            get() = 0f

        private val subs = FloatArray(3) { shadowGone(boxes[it], level, gone[it]) }

        override fun colour(i: Int) = colour[i]

        override fun sub(i: Int) = subs[i]

        override fun gone(i: Int) = gone[i]
    }

    private fun drawn(check: Drawn.() -> Unit) = runTest {
        Drawn(loadVanishingGlassImages()).check()
    }

    private companion object {
        const val Off = -.045f
        const val VanishingGlassRest = .085f

        fun all(value: Float) = FloatArray(3) { value }

        fun inPhoto(point: Pair<Int, Int>) =
            point.first in 0 until PhotoWidth && point.second in 0 until PhotoHeight

        fun ImageBitmap.pixels() = IntArray(width * height).also { readPixels(it) }

        fun sum(pixel: Int) = (pixel shr 16 and 0xff) + (pixel shr 8 and 0xff) + (pixel and 0xff)

        fun difference(a: Int, b: Int): Int =
            maxOf(
                abs((a shr 16 and 0xff) - (b shr 16 and 0xff)),
                abs((a shr 8 and 0xff) - (b shr 8 and 0xff)),
                abs((a and 0xff) - (b and 0xff)),
            )

        // How much of the glass is left at a pixel, from the channel where it differs most.
        fun strength(out: Int, bare: Int, whole: Int): Float? {
            val shift =
                intArrayOf(16, 8, 0).maxBy { abs((whole shr it and 0xff) - (bare shr it and 0xff)) }
            val full = (whole shr shift and 0xff) - (bare shr shift and 0xff)
            if (abs(full) < 50) return null
            return ((out shr shift and 0xff) - (bare shr shift and 0xff)).toFloat() / full
        }

        fun assertWithin(tolerance: Int, expected: IntArray, actual: IntArray) {
            var worst = 0
            var at = 0
            var over = 0
            for (i in expected.indices) {
                val d = difference(expected[i], actual[i])
                if (d > tolerance) over++
                if (d > worst) {
                    worst = d
                    at = i
                }
            }
            assertEquals(
                0,
                over,
                "$over pixels differ, worst $worst at ${at % PhotoWidth}, ${at / PhotoWidth}",
            )
        }

        fun VanishingGlassImages.with(
            covers: List<ImageBitmap> = this.covers,
            specks: List<ImageBitmap> = this.specks,
        ) =
            VanishingGlassImages(
                photo,
                clean,
                glass,
                covers,
                shadows,
                specks,
                drips,
                pigments,
                light,
                meniscus,
                shapes,
            )
    }
}
