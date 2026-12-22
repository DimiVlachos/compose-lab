package dev.dimvlachos.lab.core.presentation.components.snowfootprints

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import dev.dimvlachos.lab.core.presentation.canvas2d.PixelTile
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.SnowFootprintsColors
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val Width = 427f
private const val Height = 844f
private const val RoadAtMost = .75f
private const val LaneAtLeast = 1.8f

// The way to the low sun, up and to the left.
private const val SunX = -.842f
private const val SunY = -.539f

internal fun SnowGroundBake.stamp(x: Float, y: Float, dx: Float, dy: Float, side: Int) =
    BootMaker(town.halfBoot, scale).stamp(x, y, dx, dy, side)

class SnowGroundTest {
    private companion object {
        val town by lazy { snowTown(Width, Height, testNames) }
        val day by lazy {
            registerComposeGraphics()
            bakeSnowGround(town, SnowFootprintsColors.Light)
        }
        val night by lazy {
            registerComposeGraphics()
            bakeSnowGround(town, SnowFootprintsColors.Dark)
        }
    }

    private class Area(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width = right - left
        val height = bottom - top
    }

    private fun SnowGroundBake.around(x: Float, y: Float, dp: Float) =
        Area(
            ((x - dp) * scale).toInt(),
            ((y - dp) * scale).toInt(),
            ((x + dp) * scale).toInt(),
            ((y + dp) * scale).toInt(),
        )

    private fun SnowGroundBake.lit(
        area: Area,
        dents: List<Dent> = emptyList(),
        grid: SweepGrid? = null,
    ) =
        IntArray(area.width * area.height).also {
            SnowLighter(this)
                .light(area.left, area.top, area.right, area.bottom, dents, grid, it, 0, area.width)
        }

    private fun ImageBitmap.pixels(left: Int, top: Int, width: Int, height: Int) =
        IntArray(width * height).also {
            readPixels(it, startX = left, startY = top, width = width, height = height)
        }

    private fun luminance(argb: Int) =
        .2126f * (argb shr 16 and 255) + .7152f * (argb shr 8 and 255) + .0722f * (argb and 255)

    private fun SnowGroundBake.dent(x: Float, y: Float, depth: Float, age: Float) =
        Dent(stamp(x, y, 0f, -1f, 1), depth, age)

    private fun SnowGroundBake.clearOfThings(x: Float, y: Float, room: Float) =
        town.houses.none { hypot(it.x - x, it.y - y) < it.w * .6f + room } &&
            town.trees.none { hypot(it.x - x, it.y - y) < it.r + room } &&
            hypot(town.green.x - x, town.green.y - y) > 16f + room

    // Open ground in the visible map, all of it in the sun or all of it in shade.
    private fun SnowGroundBake.spot(sunlit: Boolean): Offset {
        var y = SnowMapMargin + town.top + 20f
        while (y < SnowMapMargin + town.bottom - 20f) {
            var x = SnowMapMargin + 20f
            while (x < SnowMapMargin + town.areaWidth - 20f) {
                val room = if (sunlit) 16f else 3f
                val lit =
                    (-2..2).all { i ->
                        (-2..2).all { j ->
                            val sun = sunAt(x + i * 4f, y + j * 4f)
                            if (sunlit) sun > .85f else sun < .35f
                        }
                    }
                if (lit && clearOfThings(x, y, room)) return Offset(x, y)
                x += 2f
            }
            y += 2f
        }
        error("no open ground, sunlit $sunlit")
    }

    private class Contrast(
        val darkest: Float,
        val brightest: Float,
        val sunSide: Float,
        val farRim: Float,
    )

    // What one print at [at] does to the ground: over all of it, on the half toward the sun, and on
    // the rim of the forefoot facing away from it.
    private fun SnowGroundBake.contrast(at: Offset, depth: Float, age: Float): Contrast {
        val area = around(at.x, at.y, 24f)
        val before = lit(area)
        val after = lit(area, listOf(dent(at.x, at.y, depth, age)))
        val half = town.halfBoot
        val rim = Offset(at.x - SunX * .45f * half, at.y - .45f * half - SunY * .45f * half)
        var dark = 0f
        var bright = 0f
        var sunSide = 0f
        var farRim = 0f
        for (i in before.indices) {
            val change = luminance(after[i]) - luminance(before[i])
            val x = (area.left + i % area.width + .5f) / scale
            val y = (area.top + i / area.width + .5f) / scale
            dark = min(dark, change)
            bright = max(bright, change)
            if ((x - at.x) * SunX + (y - at.y) * SunY > 0f) sunSide = min(sunSide, change)
            if (hypot(x - rim.x, y - rim.y) < 2f) farRim = max(farRim, change)
        }
        return Contrast(dark, bright, sunSide, farRim)
    }

    private fun SnowGroundBake.emptyGrid() =
        SweepGrid((town.mapWidth + 2) / 3 + 1, (town.mapHeight + 2) / 3 + 1)

    private fun SweepGrid.sweepCircle(x: Float, y: Float, radius: Float) {
        for (cy in 0 until height) {
            for (cx in 0 until width) {
                if (hypot(cx * 3f - x, cy * 3f - y) > radius) continue
                amount[cy * width + cx] = 1f
                dirX[cy * width + cx] = 1f
            }
        }
    }

    private inner class Rig(val bake: SnowGroundBake = day) {
        val s = SnowFootprintsState(testNames, random = Random(7)).apply { layout(Width, Height) }
        var now = 0L
        var lit = 0L

        // What the lighting costs on this phone, at this moment.
        var nanosPerPixel = 0
        val ground: SnowGround = SnowGround(bake) { clock() }
        var millis = 0L
        var mostLit = 0

        var quietFrames = 0

        private fun clock(): Long {
            now += (ground.litPixels - lit) * nanosPerPixel
            lit = ground.litPixels
            return now
        }

        fun lightNanos(): Long {
            val before = clock()
            frame()
            return clock() - before
        }

        fun frame(dt: Float = 1f / 90f): Int {
            s.advance(dt)
            millis += (dt * 1000).toLong()
            quietFrames = if (s.prints.all { it.press == 1f && !it.clear }) quietFrames + 1 else 0
            val lit = ground.update(s, dt)
            mostLit = max(mostLit, lit)
            return lit
        }

        fun run(seconds: Float, rate: Int = 90) =
            repeat((seconds * rate).roundToInt()) { frame(1f / rate) }

        fun settle(): Boolean {
            repeat(600) { if (ground.update(s, 1f / 90f) == 0) return true }
            return false
        }

        fun onScreen(x: Float, y: Float) =
            Offset(x - SnowMapMargin + s.pan.x, y - SnowMapMargin + s.pan.y)

        fun trailAt(fraction: Float) =
            s.town!!.trail.at(s.walked * fraction).let { onScreen(it.x, it.y) }

        // Picks the brush up and draws it through [points], [frames] to each leg.
        fun stroke(points: List<Offset>, frames: Int) {
            var from = s.brush
            s.down(from.x, from.y, millis)
            frame()
            for (to in points) {
                for (i in 1..frames) {
                    val p = from + (to - from) * (i / frames.toFloat())
                    s.move(p.x, p.y, millis)
                    frame()
                }
                from = to
            }
            s.up(from.x, from.y, millis)
        }

        fun expectedDents() =
            s.prints
                .filter { s.cover < 1f && s.pressedDepthOf(it) >= .004f }
                .map {
                    Dent(
                        bake.stamp(it.x, it.y, it.dx, it.dy, it.side),
                        s.pressedDepthOf(it),
                        it.age,
                    )
                }

        fun assertPatchesAreTheFinalState() {
            assertTrue(ground.patches.isNotEmpty())
            val dents = expectedDents()
            for (patch in ground.patches) {
                val area = Area(patch.left - 1, patch.top - 1, patch.left + 65, patch.top + 65)
                assertContentEquals(
                    bake.lit(area, dents, s.grid),
                    patch.pixels,
                    "patch ${patch.left} ${patch.top}",
                )
            }
        }
    }

    @Test
    fun aPatchWithNoPrintAndNoSweepEqualsTheClearGround() {
        for (bake in listOf(day, night)) {
            val area = Area(311, 505, 377, 571)

            assertContentEquals(
                bake.clear.pixels(area.left, area.top, area.width, area.height),
                bake.lit(area, grid = bake.emptyGrid()),
            )
        }
    }

    @Test
    fun aFreshPrintIsDarkTowardTheSunAndBrightOnItsFarRim() {
        val at = day.spot(sunlit = true)
        val fresh = day.contrast(at, depth = 1f, age = 0f)
        val old = day.contrast(at, depth = .28f, age = 14f)

        assertTrue(fresh.sunSide < -30f, "${fresh.sunSide}")
        assertTrue(fresh.farRim > 20f, "${fresh.farRim}")
        val ratio = (fresh.brightest - fresh.darkest) / (old.brightest - old.darkest)
        assertTrue(ratio >= 1.35f, "$ratio")
    }

    @Test
    fun aPrintInShadeHasAWeakerRimThanOneInTheSun() {
        val sunlit = day.contrast(day.spot(sunlit = true), depth = 1f, age = 0f)
        val shaded = day.contrast(day.spot(sunlit = false), depth = 1f, age = 0f)

        assertTrue(shaded.farRim < .5f * sunlit.farRim, "${shaded.farRim} ${sunlit.farRim}")
    }

    @Test
    fun byNightTheSweptRoadItsLanesAndAPrintOnItStandApart() {
        val elm = town.streets[1]
        val along = (SnowMapMargin + town.areaWidth / 2 - elm.a.x) / (elm.b.x - elm.a.x)
        val mid = elm.a + (elm.b - elm.a) * along
        val grid = night.emptyGrid().apply { sweepCircle(mid.x, mid.y, 40f) }
        val area = night.around(mid.x, mid.y, 18f)
        val road = night.lit(area, grid = grid)
        val onRoad = Offset(mid.x, mid.y + 9f)
        val printed = night.lit(area, listOf(night.dent(onRoad.x, onRoad.y, 1f, 0f)), grid)

        fun mean(pixels: IntArray, keep: (x: Float, y: Float, index: Int) -> Boolean): Float {
            var sum = 0f
            var count = 0
            for (i in pixels.indices) {
                val x = area.left + i % area.width
                val y = area.top + i / area.width
                if (!keep((x + .5f) / night.scale, (y + .5f) / night.scale, y * night.width + x))
                    continue
                sum += luminance(pixels[i])
                count++
            }
            assertTrue(count > 20, "only $count pixels")
            return sum / count
        }
        val colors = SnowFootprintsColors.Dark
        val asphalt = mean(road) { _, _, i -> night.mapPaint[i] == colors.asphalt.toArgb() }
        val lane = mean(road) { _, _, i -> night.mapPaint[i] == colors.lane.toArgb() }
        val open = night.spot(sunlit = true)
        val openArea = night.around(open.x, open.y, 10f)
        val snow = night.lit(openArea).map { luminance(it) }.average().toFloat()
        // The floor of the forefoot, ahead of the print's middle.
        val front = Offset(onRoad.x, onRoad.y - .45f * town.halfBoot)
        val floor = mean(printed) { x, y, _ -> hypot(x - front.x, y - front.y) < 3f }
        val beside = mean(road) { x, y, _ -> hypot(x - front.x, y - front.y) < 3f }

        assertTrue(asphalt / snow in .25f..RoadAtMost, "road ${asphalt / snow} of the snow")
        assertTrue(floor < .75f * beside, "floor ${floor / beside} of the road")
        assertTrue(lane >= LaneAtLeast * asphalt, "lane ${lane / asphalt} of the asphalt")
    }

    @Test
    fun aPatchLitInPiecesEqualsOneLitAtOnce() {
        val rig = Rig()
        rig.stroke(listOf(rig.trailAt(.8f), rig.trailAt(.6f)), 12)
        val print = rig.s.prints.first { it.swept }
        val dents = rig.expectedDents()
        val area = day.around(print.x, print.y, 20f)
        val whole = day.lit(area, dents, rig.s.grid)
        val pieces = IntArray(whole.size)
        val midX = area.left + 23
        val midY = area.top + 41
        val lighter = SnowLighter(day)

        for ((l, t, r, b) in
            listOf(
                listOf(area.left, area.top, midX, midY),
                listOf(midX, area.top, area.right, midY),
                listOf(area.left, midY, midX, area.bottom),
                listOf(midX, midY, area.right, area.bottom),
            )) {
            val at = (t - area.top) * area.width + l - area.left
            lighter.light(l, t, r, b, dents, rig.s.grid, pieces, at, area.width)
        }

        assertContentEquals(whole, pieces)
    }

    @Test
    fun neighbouringPatchesAgreeAlongTheirGutters() {
        val rig = Rig()
        rig.s.sweepTrail()
        rig.run(1.5f)
        rig.settle()
        val byPlace = rig.ground.patches.associateBy { it.left to it.top }
        var pairs = 0

        for (patch in rig.ground.patches) {
            byPlace[patch.left + 64 to patch.top]?.let { right ->
                pairs++
                for (y in 0 until 66) {
                    assertEquals(patch.pixels[y * 66 + 64], right.pixels[y * 66])
                    assertEquals(patch.pixels[y * 66 + 65], right.pixels[y * 66 + 1])
                }
            }
            byPlace[patch.left to patch.top + 64]?.let { below ->
                pairs++
                for (x in 0 until 66) {
                    assertEquals(patch.pixels[64 * 66 + x], below.pixels[x])
                    assertEquals(patch.pixels[65 * 66 + x], below.pixels[66 + x])
                }
            }
        }

        assertTrue(pairs > 10, "$pairs")
    }

    @Test
    fun anAutoSweepNeverWaitsLongAndEndsAsTheFinalState() {
        val rig = Rig()
        rig.run(1f)
        rig.ground.longestWait = 0

        rig.s.sweepTrail()
        rig.run(4f)

        assertTrue(rig.mostLit in 1..MaxLitPixels, "${rig.mostLit}")
        assertTrue(rig.ground.longestWait in 0..6, "waited ${rig.ground.longestWait} frames")
        assertTrue(rig.settle())
        rig.assertPatchesAreTheFinalState()
    }

    @Test
    fun withReducedMotionASweptTrailIsLitAtOnce() {
        val rig = Rig()
        rig.s.reducedMotion = true
        rig.run(1f)
        assertTrue(rig.settle())

        rig.s.sweepTrail()
        // The walk is held, so that only the sweep's own prints are waiting to be lit.
        repeat(18) { rig.ground.update(rig.s, 1f / 90f) }

        val dents = rig.expectedDents()
        var worst = 0f
        for (patch in rig.ground.patches) {
            val area = Area(patch.left - 1, patch.top - 1, patch.left + 65, patch.top + 65)
            val due = rig.bake.lit(area, dents, rig.s.grid)
            for (i in due.indices) {
                worst = max(worst, abs(luminance(due[i]) - luminance(patch.pixels[i])))
            }
        }
        assertTrue(worst < 12f, "$worst")
    }

    private fun flick(length: Float, nanosPerPixel: Int = 0): Rig {
        val rig = Rig()
        rig.nanosPerPixel = nanosPerPixel
        rig.run(1f)
        val start = rig.trailAt(.9f)
        rig.stroke(listOf(start), 30)
        rig.run(1f)
        rig.ground.longestWait = 0
        rig.mostLit = 0

        // Twelve frames are .13 s.
        val end = rig.trailAt(.45f)
        val toward = (end - start) / (end - start).getDistance()
        rig.s.down(rig.s.brush.x, rig.s.brush.y, rig.millis)
        rig.s.move(start.x, start.y, rig.millis)
        rig.frame()
        var at = start
        var way = toward
        for (i in 1..12) {
            var next = at + way * (length / 12f)
            if (next.x !in 6f..Width - 6f || next.y !in 70f..700f) {
                way = way * -1f
                next = at + way * (length / 12f)
            }
            at = next
            rig.s.move(at.x, at.y, rig.millis)
            rig.frame()
        }
        rig.s.up(at.x, at.y, rig.millis)
        rig.run(1f)
        return rig
    }

    @Test
    fun aQuickFlickIsLitWithinSixFrames() {
        val rig = flick(300f)

        assertTrue(rig.mostLit <= MaxLitPixels, "${rig.mostLit}")
        assertTrue(rig.ground.longestWait in 0..6, "waited ${rig.ground.longestWait} frames")
        assertTrue(rig.settle())
        rig.assertPatchesAreTheFinalState()
    }

    @Test
    fun aVeryFastFlickClearsWithinTwelveFrames() {
        val rig = flick(600f)

        assertTrue(rig.mostLit <= MaxLitPixels, "${rig.mostLit}")
        assertTrue(rig.ground.longestWait in 0..12, "waited ${rig.ground.longestWait} frames")
        assertTrue(rig.settle())
        rig.assertPatchesAreTheFinalState()
    }

    @Test
    fun aFasterScreenIsGivenFewerPixelsEachFrame() {
        fun most(rate: Int): Int {
            val rig = Rig()
            rig.run(.5f, rate)
            return rig.mostLit
        }

        assertTrue(most(90) in 1..16_000)
        assertTrue(most(60) in 16_001..MaxLitPixels)
    }

    @Test
    fun aLateFrameIsGivenNoMorePixelsThanOneOnTime() {
        val rig = Rig()
        rig.run(1f)
        rig.s.sweepTrail()
        rig.run(.3f)
        rig.mostLit = 0

        repeat(30) {
            rig.run(3f / 90f)
            // Two in a row, each three refreshes long.
            rig.frame(1f / 30f)
            rig.frame(1f / 30f)
        }

        assertTrue(rig.mostLit in 1..16_000, "${rig.mostLit}")
    }

    private fun slowSweep(nanosPerPixel: Int): Rig {
        val rig = Rig()
        rig.nanosPerPixel = nanosPerPixel
        rig.run(1f)
        rig.ground.longestWait = 0
        rig.mostLit = 0
        rig.s.sweepTrail()
        return rig
    }

    @Test
    fun slowPixelsAreLitFewerToAFrame() {
        fun nanos(perPixel: Int) =
            slowSweep(perPixel).let { rig -> List(330) { rig.lightNanos() } }.sorted()

        val usual = nanos(220)
        val slow = nanos(400)

        // A 90 Hz frame is 11.1 ms long.
        assertTrue(usual.last() <= 3_000_000, "${usual.last()}")
        assertTrue(slow[slow.size / 2] <= 2_600_000, "${slow[slow.size / 2]}")
        assertTrue(slow[slow.size * 9 / 10] <= 4_000_000, "${slow[slow.size * 9 / 10]}")
        assertTrue(slow.sum() < 1.5f * usual.sum(), "${slow.sum()} ${usual.sum()}")
    }

    @Test
    fun howeverSlowThePixelsSomethingIsLitInEveryFrameThatHasWork() {
        val rig = slowSweep(nanosPerPixel = 50_000)
        rig.run(.8f)

        repeat(60) { assertTrue(rig.frame() > 0) }
    }

    @Test
    fun slowPixelsMakeNothingWaitPastTheLimit() {
        for (perPixel in listOf(400, 700, 1_500)) {
            val rig = slowSweep(perPixel)
            rig.run(4f)

            val waited = rig.ground.longestWait
            assertTrue(waited in 0..6, "at $perPixel ns waited $waited frames")
            assertTrue(rig.mostLit <= 16_000, "${rig.mostLit}")
            rig.nanosPerPixel = 0
            assertTrue(rig.settle())
            rig.assertPatchesAreTheFinalState()
        }
    }

    @Test
    fun slowPixelsHoldAFlickBackNoLongerThanFastOnes() {
        assertTrue(flick(300f, nanosPerPixel = 400).ground.longestWait in 0..6)
        assertTrue(flick(600f, nanosPerPixel = 400).ground.longestWait in 0..12)
    }

    @Test
    fun theFrameThatTurnsSharingOffOrOnLightsOnlyWhatCannotWait() {
        val rig = Rig()
        val on = rig.trailAt(.7f)
        rig.stroke(listOf(on, rig.trailAt(.4f)), 30)
        rig.run(2f)
        // The swept snow settles back all the while, which is all the work there is.
        while (rig.quietFrames < 6) rig.frame()
        assertTrue(List(20) { rig.frame() }.any { it > 0 })

        repeat(10) {
            rig.s.stop()
            assertEquals(0, rig.frame())
            rig.s.shareAgain()
            assertEquals(0, rig.frame())
            rig.run(.1f)
            while (rig.quietFrames < 2) rig.frame()
        }
    }

    @Test
    fun suddenWorkAfterARestIsLetInByThirds() {
        val rig = Rig()
        rig.run(1f)
        while (rig.quietFrames < 6) rig.frame()
        val from = rig.s.brush
        val to = rig.trailAt(.9f)
        rig.s.down(from.x, from.y, rig.millis)

        val lit =
            List(6) {
                val at = to + (rig.trailAt(.3f) - to) * (it / 5f)
                rig.s.move(at.x, at.y, rig.millis)
                rig.frame()
            }

        val first = lit.indexOfFirst { it > 1_600 }
        assertTrue(lit[first] <= 5_334, "$lit")
        assertTrue(lit[first + 1] in 5_335..10_667, "$lit")
        assertTrue(lit[first + 2] in 10_668..16_000, "$lit")
    }

    @Test
    fun oldPrintsTakeOnlyATrickleOfAFrame() {
        val rig = Rig()
        rig.run(1.5f)
        assertTrue(rig.settle())
        var most = 0

        repeat(900) {
            val lit = rig.frame()
            if (rig.quietFrames > 2) most = max(most, lit)
        }

        assertTrue(most in 1..1_600, "$most")
    }

    @Test
    fun everyPrintOfTheWalkHasItsStampReady() {
        val s = SnowFootprintsState(testNames).apply { layout(Width, Height) }
        while (s.sharing) s.advance(.15f)

        assertTrue(s.town!!.trail.length - s.walked < 7f)
        for (print in s.prints) {
            val expected = day.stamp(print.x, print.y, print.dx, print.dy, print.side)
            val actual = day.printStamps[print.index]
            assertEquals(expected.left to expected.top, actual.left to actual.top)
            assertContentEquals(expected.distance, actual.distance)
            assertContentEquals(expected.tread, actual.tread)
        }
    }

    @Test
    fun sweptSnowWhitensTooGentlyToSee() {
        val rig = Rig()
        // Onto the trail, then a short way out into the open snow.
        val on = rig.trailAt(.7f)
        val open = Offset(20f, 680f)
        rig.stroke(listOf(on, on + (open - on) / (open - on).getDistance() * 100f), 30)
        rig.run(1f)
        val before = mutableMapOf<SnowPatch, IntArray>()
        var compared = 0
        var most = 0

        repeat(600) {
            for (patch in rig.ground.patches) before[patch] = patch.pixels.copyOf()
            rig.frame(1f / 60f)
            for (patch in rig.ground.patches) {
                val old = before[patch] ?: continue
                for (i in old.indices) {
                    if (old[i] == patch.pixels[i]) continue
                    val x = (patch.left + i % 66 - 1 + .5f) / day.scale
                    val y = (patch.top + i / 66 - 1 + .5f) / day.scale
                    if (rig.s.prints.any { hypot(it.x - x, it.y - y) < 36f }) continue
                    compared++
                    for (shift in listOf(0, 8, 16)) {
                        most =
                            max(
                                most,
                                abs(
                                    (old[i] shr shift and 255) -
                                        (patch.pixels[i] shr shift and 255),
                                ),
                            )
                    }
                }
            }
        }

        assertTrue(compared > 100_000, "$compared")
        assertTrue(most <= 6, "$most")
    }

    @Test
    fun theGroundRestsOnceAStillStateIsLitExactly() {
        val rig = Rig()
        rig.run(.5f)
        assertFalse(rig.ground.rested)

        repeat(600) { rig.ground.update(rig.s, 1f / 90f) }
        assertTrue(rig.ground.rested)

        rig.frame()
        assertFalse(rig.ground.rested)
    }

    @Test
    fun theClosingSnowReleasesEveryPatch() {
        val rig = Rig()
        rig.run(.5f)
        assertTrue(rig.ground.patches.isNotEmpty())

        rig.s.stop()
        rig.run(3.5f)

        assertTrue(rig.ground.patches.isEmpty())
    }

    @Test
    fun theCoveredGroundIsSnowWhereTheRoadWasNotBare() {
        val covered = day.covered()
        val at = day.spot(sunlit = false)
        val x = (at.x * day.scale).toInt()
        val y = (at.y * day.scale).toInt()

        val clear = day.clear.pixels(x - 4, y - 4, 8, 8).map { luminance(it) }.average()
        val after = covered.pixels(x - 4, y - 4, 8, 8).map { luminance(it) }.average()

        assertTrue(after > clear, "$after $clear")
    }

    @Test
    fun aCommittedTileShowsThePixelsCommittedLast() {
        val tile = PixelTile(3, 2)
        tile.pixels.fill(0xFFFF0000.toInt())
        tile.commit()

        tile.pixels.fill(0xFF0000FF.toInt())
        val image = tile.commit()

        assertContentEquals(IntArray(6) { 0xFF0000FF.toInt() }, image.pixels(0, 0, 3, 2))
    }
}
