package dev.dimvlachos.lab.core.presentation.components.puffernylon

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import dev.dimvlachos.lab.core.presentation.ui.PufferNylonColors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.test.runTest

private const val Wide = 320f
private const val Tall = 480f
private const val Frame = 1f / 60f
private const val Together = 3

private val small = pufferPattern(Wide, Tall)
private val smallMaps by lazy { pufferMaps(small) }
private val phoneMaps by lazy { pufferMaps(pufferPattern(411f, 891f)) }

private fun channels(argb: Int) = intArrayOf(argb shr 16 and 255, argb shr 8 and 255, argb and 255)

// The touched cloth by itself, a frame at a time, with its jobs done within the frame unless
// [dispatcher] holds them.
private class Swatch(
    val maps: PufferMaps = smallMaps,
    dispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
    nanos: () -> Long = { 0L },
    light: PufferLighting = PufferTile::light,
) {
    val scope = CoroutineScope(dispatcher + SupervisorJob())
    val touched = PufferTouched(maps, scope, nanos, light)
    val state = PufferPlayerState()
    val shares = PufferShares().also { it.showOnly(0) }.of
    val pattern = maps.pattern
    var dark = false
    val pool = touched.pool

    fun frame(dt: Float = Frame): Boolean {
        state.advance(dt, pattern)
        touched.land(state.fingers)
        return touched.advance(dt, state, shares, dark, dark)
    }

    fun frames(count: Int) = repeat(count) { frame() }

    suspend fun finish() = scope.coroutineContext.job.children.toList().joinAll()

    fun down(x: Float, y: Float) = state.down(0, x, y, pattern)

    fun move(x: Float, y: Float) = state.move(0, x, y, pattern)

    fun up(x: Float, y: Float) = state.up(0, x, y, pattern)

    fun share(other: Float) {
        for (i in shares.indices) {
            shares[i] = if (i % Songs == 0) 1f - other else if (i % Songs == 1) other else 0f
        }
    }

    fun tileAt(x: Float, y: Float): Int {
        val dp = touched.size / maps.scale
        return (y / dp).toInt() * touched.columns + (x / dp).toInt()
    }

    fun pixelsOf(slot: Int): IntArray {
        val side = touched.side
        val pixels = touched.strips[slot / PufferStripTiles].pixels
        return IntArray(side * side) {
            pixels[
                (it / side) * PufferStripTiles * side + slot % PufferStripTiles * side + it % side]
        }
    }

    // A pixel of the picture to a pixel of the cloth.
    fun drawn(ground: Color = Color.Transparent): IntArray {
        val image = ImageBitmap(maps.width, maps.height)
        val canvas = Canvas(image)
        canvas.drawRect(
            Rect(0f, 0f, maps.width.toFloat(), maps.height.toFloat()),
            Paint().apply { color = ground },
        )
        canvas.scale(maps.scale, maps.scale)
        touched.draw(canvas, state.song, shares, dark)
        return IntArray(maps.width * maps.height).also { image.readPixels(it) }
    }

    fun heldTiles(): Set<Int> = pool.tileOf.filter { it >= 0 }.toSet()

    fun iconTiles(): Set<Int> = touched.onIcon.indices.filter { touched.onIcon[it] }.toSet()

    fun checkPool() {
        var held = 0
        for (slot in 0 until PufferPoolSize) {
            val tile = pool.tileOf[slot]
            if (tile < 0) continue
            held++
            assertEquals(slot, pool.slotOf(tile, pool.dyeOf[slot]))
        }
        assertEquals(held, pool.slots.count { it >= 0 }, "a tile points at a slot that is not its")
        assertEquals(held, pool.inStrip.sum())
    }
}

// What is not worth lighting a tile for is a level or two.
private fun assertNear(expected: IntArray, actual: IntArray, what: String = "") {
    assertEquals(expected.size, actual.size)
    for (i in expected.indices) {
        val from = channels(expected[i])
        val to = channels(actual[i])
        for (c in 0..2) {
            assertTrue(abs(from[c] - to[c]) <= 3, "$what $i: ${from.toList()} ${to.toList()}")
        }
    }
}

private fun PufferJacket.fit(dark: Boolean = false, width: Float = Wide, height: Float = Tall) =
    fit(width, height, 1f, dark, song = 0, volume = .5f)

// A jacket whose bakes and jobs run when [held] is told to.
private class Worn(nanos: () -> Long = { 0L }) {
    val held = Held()
    val jacket = PufferJacket(held) { maps, scope -> PufferTouched(maps, scope, nanos) }
    var state = PufferPlayerState()
    var pattern = jacket.fit()

    val touched: PufferTouched
        get() = assertNotNull(assertNotNull(jacket.shown).cut?.touched)

    init {
        held.runAll()
        settle(30)
        assertEquals(1f, jacket.appear)
    }

    fun frame(): Boolean {
        val moving = state.advance(Frame, pattern)
        return jacket.advance(Frame, state) || moving
    }

    fun settle(frames: Int) =
        repeat(frames) {
            frame()
            held.runAll()
        }

    fun press() = state.down(0, 60f, 100f, pattern)

    fun letGo() = state.cancel()

    fun drawn(): IntArray {
        val image = ImageBitmap(Wide.toInt(), Tall.toInt())
        val set = assertNotNull(jacket.shown)
        val lit = assertNotNull(set.lit)
        lit.painter.draw(
            Canvas(image),
            lit,
            set.lowIn,
            set.highIn,
            state.air.pressure,
            jacket.shares.of,
            state.iconAt,
            .32f,
            state.fingers,
            set.cut?.touched,
            state.song,
        )
        return IntArray(image.width * image.height).also { image.readPixels(it) }
    }
}

class PufferTouchedTest {
    init {
        registerComposeGraphics()
    }

    private val side = 26

    @Test
    fun aTileWithNoDentEqualsTheBakedPictureAtEitherPressure() {
        val colors = PufferNylonColors.Light
        val tones = pufferTones(colors, 0)
        val heights = FloatArray(smallMaps.width * smallMaps.height)
        val row = IntArray(smallMaps.width)
        for (pressure in listOf(LowPressure, 1f)) {
            val touch =
                PufferTouch(
                    PufferCloth(Wide, Tall),
                    PufferFingers(),
                    FloatArray(PufferChamberId.Count) { pressure },
                    tones,
                    colors.amb,
                    colors.key,
                    ShortArray(smallMaps.width * smallMaps.height),
                )
            smallMaps.restingHeights(pressure, 0, smallMaps.height, heights)
            val tile = PufferTile(smallMaps)
            // Seen whole, as a tile is that was creased a moment ago.
            val seen = ByteArray(side * side) { -1 }
            for ((column, line) in listOf(0 to 0, 5 to 9, 12 to 18, 9 to 27, 19 to 29)) {
                tile.light(column, line, touch, seen, crossing = true)
                for (y in 1 until side - 1) {
                    val mapY = line * 24 + y - 1
                    smallMaps.lightRow(heights, mapY, 0, smallMaps.width, tones, 1f, 1f, row, 0)
                    for (x in 1 until side - 1) {
                        val lit = channels(tile.pixels[y * side + x])
                        val baked = channels(row[column * 24 + x - 1])
                        for (c in 0..2) {
                            assertTrue(
                                abs(lit[c] - baked[c]) <= 3,
                                "$column,$line with $pressure: ${baked.toList()} ${lit.toList()}",
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun onlyThePlayIconIsLitAtRest() {
        val cloth = Swatch()
        cloth.frames(4)

        assertEquals(cloth.iconTiles(), cloth.heldTiles())
        assertFalse(cloth.frame(), "the loop may sleep")
        cloth.checkPool()
    }

    @Test
    fun aFingerCreasesTheClothUnderIt() {
        val cloth = Swatch()
        cloth.down(60f, 100f)
        cloth.frames(40)

        val tile = cloth.tileAt(60f, 100f)
        val slot = cloth.pool.slotOf(tile, 0)
        assertTrue(slot >= 0)
        assertTrue(cloth.pixelsOf(slot).all { it ushr 24 == 255 })
        assertTrue(cloth.drawn()[150 * cloth.maps.width + 90] ushr 24 == 255)
        assertEquals(-1, cloth.pool.slotOf(cloth.tileAt(300f, 100f), 0))
        cloth.checkPool()
    }

    @Test
    fun aFastFingerLeavesAWholeLineThoughJobsAreSlow() {
        val held = Held()
        val cloth = Swatch(dispatcher = held)
        cloth.down(30f, 100f)
        repeat(20) {
            cloth.move(30f + 13f * it, 100f)
            cloth.frame()
            if (it % 4 == 3) held.runAll()
        }
        repeat(6) {
            cloth.frame()
            held.runAll()
        }
        cloth.frame()

        for (x in 40..260 step 16) {
            assertTrue(cloth.pool.slotOf(cloth.tileAt(x.toFloat(), 100f), 0) >= 0, "$x")
        }
    }

    @Test
    fun thereIsNeverMoreThanOneJobInFlight() {
        val held = Held()
        val cloth = Swatch(dispatcher = held)
        cloth.down(60f, 100f)
        repeat(10) { assertTrue(cloth.frame(), "a job in flight keeps the loop awake") }
        assertEquals(1, held.waiting)
        assertEquals(0, cloth.touched.landed)

        held.runAll()
        cloth.frame()
        assertEquals(1, cloth.touched.landed)
        assertEquals(1, held.waiting)
    }

    @Test
    fun whatIsDrawnStandsStillUntilAJobLands() {
        val held = Held()
        val cloth = Swatch(dispatcher = held)
        cloth.down(60f, 100f)
        repeat(20) {
            cloth.frame()
            held.runAll()
        }
        cloth.move(90f, 120f)
        cloth.frame()
        val before = cloth.drawn()
        held.runAll()

        assertContentEquals(before, cloth.drawn())
        cloth.frame()
        assertFalse(before.contentEquals(cloth.drawn()))
    }

    private suspend fun swiped(threads: Int): Swatch {
        val cloth = Swatch(dispatcher = Dispatchers.Default.limitedParallelism(threads))
        cloth.down(40f, 120f)
        repeat(30) {
            if (it < 24) cloth.move(40f + 9f * it, 120f + 2f * it)
            if (it == 26) cloth.state.activate(PufferControl.Next, cloth.pattern)
            if (it > 26) cloth.share((it - 26) * .2f)
            cloth.frame()
            cloth.finish()
        }
        return cloth
    }

    @Test
    fun theOrderOfTheThreadsChangesNothing() = runTest {
        val one = swiped(1)
        val three = swiped(3)

        assertContentEquals(one.pool.tileOf, three.pool.tileOf)
        assertTrue(one.heldTiles().size > 80)
        for (strip in one.touched.strips.indices) {
            assertContentEquals(
                one.touched.strips[strip].pixels,
                three.touched.strips[strip].pixels,
            )
        }
        one.scope.coroutineContext.job.cancel()
        three.scope.coroutineContext.job.cancel()
    }

    @Test
    fun theNumberOfTilesFollowsTheFrameAndTheCostOfAPixel() {
        val pixels = side * side
        assertEquals(46, pufferTilesAllowed(11.1e6f, 1e6f, 251f, pixels))
        assertEquals(20, pufferTilesAllowed(11.1e6f, 1e6f, 580f, pixels))
        assertEquals(10, pufferTilesAllowed(11.1e6f, 1e6f, 1100f, pixels))
        assertEquals(8, pufferTilesAllowed(11.1e6f, 1e6f, 5000f, pixels))
        assertEquals(8, pufferTilesAllowed(8.3e6f, 9e6f, 251f, pixels))
        assertEquals(MostTiles, pufferTilesAllowed(11.1e6f, 0f, 0f, pixels))
    }

    // The three workers together take [cost] ns a pixel, on a clock that only lighting moves. Here
    // one of them does it all.
    private fun timed(cost: () -> Long, maps: PufferMaps = smallMaps): Swatch {
        var time = 0L
        return Swatch(
            maps,
            nanos = { time },
            light = { tile, column, row, touch, kept, crossing ->
                tile.light(column, row, touch, kept, crossing)
                time += Together * cost() * tile.side * tile.side
            },
        )
    }

    @Test
    fun aSlowerMeasurementLowersTheNumberOfTiles() {
        var cost = 300L
        val cloth = timed({ cost })
        cloth.down(40f, 120f)
        fun swipe() =
            repeat(30) {
                cloth.move(if (it % 2 == 0) 40f else 280f, 60f + 5f * it)
                cloth.frame()
            }
        swipe()
        assertEquals(65, cloth.touched.allowed)
        assertTrue(abs(cloth.touched.nanosPerPixel - 300f) < 2f)

        cost = 1000L
        swipe()
        assertEquals(19, cloth.touched.allowed)
        cost = 9000L
        swipe()
        assertEquals(8, cloth.touched.allowed)
    }

    @Test
    fun aJobThatQueuedBehindOthersCostsNoMore() {
        var time = 0L
        val held = Held()
        val cloth =
            Swatch(
                dispatcher = held,
                nanos = { time },
                light = { tile, column, row, touch, kept, crossing ->
                    tile.light(column, row, touch, kept, crossing)
                    time += Together * 300L * tile.side * tile.side
                },
            )
        cloth.down(40f, 120f)
        repeat(30) {
            cloth.move(if (it % 2 == 0) 40f else 280f, 60f + 5f * it)
            cloth.frame()
            // The job has begun, and its workers stand in line behind a picture's.
            held.runUntil { held.waiting == Together }
            time += 100_000_000L
            held.runAll()
        }
        assertTrue(abs(cloth.touched.nanosPerPixel - 300f) < 2f, "${cloth.touched.nanosPerPixel}")
        assertEquals(65, cloth.touched.allowed)
    }

    @Test
    fun aWorkerThatIsDoneIsNotChargedForASiblingsWait() {
        var time = 0L
        val held = Held()
        val cloth =
            Swatch(
                dispatcher = held,
                nanos = { time },
                light = { tile, column, row, touch, kept, crossing ->
                    tile.light(column, row, touch, kept, crossing)
                    time += Together * 300L * tile.side * tile.side
                },
            )
        cloth.down(40f, 120f)
        repeat(30) {
            cloth.move(if (it % 2 == 0) 40f else 280f, 60f + 5f * it)
            cloth.frame()
            held.runUntil { held.waiting == Together }
            // One worker lights every tile, then the others stand in line behind a picture's.
            held.runUntil { held.waiting < Together }
            time += 100_000_000L
            held.runAll()
        }
        assertTrue(abs(cloth.touched.nanosPerPixel - 300f) < 2f, "${cloth.touched.nanosPerPixel}")
        assertEquals(65, cloth.touched.allowed)
    }

    @Test
    fun nothingIsLitWhileAFingerStandsStill() {
        val cloth = Swatch()
        cloth.down(60f, 100f)
        cloth.frames(180)

        repeat(60) {
            cloth.frame()
            assertEquals(0, cloth.touched.lit)
            assertEquals(0, cloth.touched.waiting)
        }
    }

    @Test
    fun everyWaitingTileGetsItsTurn() {
        val cloth = timed({ 9000L })
        cloth.down(40f, 60f)
        repeat(12) {
            cloth.move(if (it % 2 == 0) 40f else 280f, 60f + 20f * it)
            cloth.frame()
        }
        assertTrue(cloth.touched.waiting > 60, "${cloth.touched.waiting}")
        // At eight a job, while what is lit already goes on healing and asks again.
        cloth.frames(90)
        for (tile in cloth.touched.alive.indices) {
            if (cloth.touched.alive[tile]) assertTrue(tile in cloth.heldTiles(), "$tile")
        }

        cloth.frames(900)
        assertEquals(0, cloth.touched.waiting)
    }

    @Test
    fun slotsAreUsedAgainOnceTheClothHasHealed() {
        val cloth = Swatch()
        cloth.down(60f, 100f)
        cloth.frames(40)
        val first = cloth.pool.slotOf(cloth.tileAt(60f, 100f), 0)
        val most = cloth.pool.tileOf.indexOfLast { it >= 0 }
        cloth.state.cancel()
        cloth.frames(600)
        assertEquals(cloth.iconTiles(), cloth.heldTiles())

        cloth.down(250f, 100f)
        cloth.frames(40)
        assertTrue(cloth.pool.tileOf.indexOfLast { it >= 0 } <= most + 8)
        assertNotEquals(cloth.tileAt(60f, 100f), cloth.pool.tileOf[first])
        cloth.checkPool()
    }

    @Test
    fun aFullPoolKeepsTheDeepestCreases() {
        val cloth = Swatch(phoneMaps)
        cloth.down(0f, 20f)
        fun scribble() =
            repeat(20) {
                cloth.move(if (it % 2 == 0) 0f else 411f, 20f + 45f * it)
                cloth.frame(.05f)
                cloth.checkPool()
            }
        scribble()
        scribble()
        cloth.state.cancel()
        // The cloth heals evenly, so what is deepest stays so.
        cloth.frames(40)
        assertTrue(cloth.touched.alive.count { it } > 900)

        fun checkKept() {
            val held = cloth.heldTiles()
            val deep = cloth.touched.strength
            val icon = cloth.touched.onIcon
            val faintest = held.filterNot { icon[it] }.minOf { deep[it] }
            val deepest = deep.indices.filter { it !in held }.maxOf { deep[it] }
            assertTrue(icon.indices.filter { icon[it] }.all { it in held })
            assertTrue(deepest <= faintest + .02f, "$deepest waits while $faintest is held")
        }
        assertTrue(cloth.pool.tileOf.none { it < 0 })
        checkKept()

        cloth.state.activate(PufferControl.Next, cloth.pattern)
        repeat(50) {
            cloth.share(min(1f, it / 30f))
            cloth.frame()
            cloth.checkPool()
        }
        checkKept()
        assertTrue(
            cloth.pool.dyeOf.indices.all { cloth.pool.tileOf[it] < 0 || cloth.pool.dyeOf[it] < 2 },
        )
    }

    @Test
    fun aStripLitTwiceIsDrawnAsItWasLitLast() {
        val cloth = Swatch()
        cloth.down(60f, 100f)
        cloth.frames(10)
        val tile = cloth.tileAt(60f, 100f)
        val slot = cloth.pool.slotOf(tile, 0)
        val first = cloth.drawn()
        cloth.move(72f, 92f)
        cloth.frames(30)
        assertEquals(slot, cloth.pool.slotOf(tile, 0))

        val now = cloth.drawn()
        val lit = cloth.pixelsOf(slot)
        val left = tile % cloth.touched.columns * 24
        val top = tile / cloth.touched.columns * 24
        var changed = 0
        for (y in 0 until 24) {
            for (x in 0 until 24) {
                val at = (top + y) * cloth.maps.width + left + x
                val drawn = channels(now[at])
                val wanted = channels(lit[(y + 1) * side + x + 1])
                for (c in 0..2) assertTrue(abs(drawn[c] - wanted[c]) <= 1, "$x,$y")
                if (first[at] != now[at]) changed++
            }
        }
        assertTrue(changed > 300, "$changed")
    }

    // The tiles down and right of a pressed chamber stand in the shadow of ones that are not lit
    // again, whose height must follow the pressure all the same.
    @Test
    fun afterAPressureChangeAloneShadowsCrossTheTilesUnbroken() {
        fun creased(pressure: Float): Pair<PufferTouch, PufferFingers> {
            val cloth = PufferCloth(Wide, Tall)
            val fingers = PufferFingers()
            val finger = fingers.touch(150f, 100f, 1f, 1)
            fingers.press[finger] = 1f
            fingers.weight[finger] = 1f
            repeat(30) { cloth.advance(Frame, fingers, false) }
            val touch =
                PufferTouch(
                    cloth,
                    fingers,
                    FloatArray(PufferChamberId.Count) { pressure },
                    pufferTones(PufferNylonColors.Light, 0),
                    1f,
                    1f,
                    ShortArray(smallMaps.width * smallMaps.height),
                )
            return touch to fingers
        }
        val tile = PufferTile(smallMaps)
        fun lightAll(touch: PufferTouch) {
            val fresh = ArrayList<Triple<Int, Int, ShortArray>>()
            for (row in 2..10) {
                for (column in 4..14) {
                    tile.light(column, row, touch)
                    fresh.add(Triple(column, row, tile.added.copyOf()))
                }
            }
            for ((column, row, added) in fresh) {
                for (y in 0 until 24) {
                    val to = (row * 24 + y) * smallMaps.width + column * 24
                    added.copyInto(touch.added, to, y * 24, (y + 1) * 24)
                }
            }
        }
        val (changed, _) = creased(1f)
        lightAll(changed)
        changed.pressure.fill(.85f)
        val (whole, _) = creased(.85f)
        lightAll(whole)

        for (row in 4..8) {
            for (column in 6..12) {
                tile.light(column, row, changed)
                val lit = tile.pixels.copyOf()
                tile.light(column, row, whole)
                for (i in lit.indices) {
                    val a = channels(lit[i])
                    val b = channels(tile.pixels[i])
                    for (c in 0..2) {
                        assertTrue(abs(a[c] - b[c]) <= 12, "$column,$row at $i: ${a[c]} ${b[c]}")
                    }
                }
            }
        }
    }

    // Eight tiles a job, so that the icon's first are lit before the puckers that shade them are
    // known. Nothing else changes at rest, so only those shadows can ask for them again.
    @Test
    fun aTileIsLitAgainWhenTheShadowsOnItChange() {
        val cloth = timed({ 9000L })
        cloth.frames(60)
        assertFalse(cloth.frame())
        val settled = cloth.heldTiles().associateWith { cloth.pixelsOf(cloth.pool.slotOf(it, 0)) }

        cloth.dark = true
        cloth.frames(2)
        cloth.dark = false
        cloth.frames(60)

        assertEquals(settled.keys, cloth.heldTiles())
        for ((tile, pixels) in settled) {
            assertNear(pixels, cloth.pixelsOf(cloth.pool.slotOf(tile, 0)), "$tile")
        }
    }

    @Test
    fun aSkipOnCreasedClothShowsNoRingOfTheOldDye() {
        val cloth = Swatch()
        val light = PufferNylonColors.Light
        cloth.down(60f, 130f)
        cloth.frames(180)
        val before = cloth.drawn(light.songs[0].sky)
        cloth.state.activate(PufferControl.Next, cloth.pattern)
        cloth.frames(180)
        val between =
            listOf(.25f, .5f, .75f).map {
                cloth.share(it)
                cloth.drawn(lerp(light.songs[0].sky, light.songs[1].sky, it))
            }
        val tile = cloth.tileAt(60f, 130f)
        assertEquals(3, cloth.pool.songsOf(tile, 0))
        cloth.share(1f)
        cloth.frames(4)
        val after = cloth.drawn(light.songs[1].sky)

        val cover = channels(light.songs[0].sky.toArgb()).zip(channels(light.songs[1].sky.toArgb()))
        // The cloth round the finger, within the sky. Once the old dye has begun to go, up to an
        // eighth of the cover shows through, which here is flat and lighter than the cloth.
        for (y in 130..240) {
            for (x in 20..170) {
                val at = y * cloth.maps.width + x
                val from = channels(before[at])
                val to = channels(after[at])
                for ((step, drawn) in between.withIndex()) {
                    val now = channels(drawn[at])
                    for (c in 0..2) {
                        var least = min(from[c], to[c])
                        var most = max(from[c], to[c])
                        if (step == 2) {
                            least -= max(0, least - min(cover[c].first, cover[c].second)) / 8
                            most += max(0, max(cover[c].first, cover[c].second) - most) / 8
                        }
                        assertTrue(
                            now[c] >= least - 4 && now[c] <= most + 4,
                            "$x,$y: ${from.toList()} ${now.toList()} ${to.toList()}",
                        )
                    }
                }
            }
        }
        assertTrue(cloth.heldTiles().all { cloth.pool.songsOf(it, 0).countOneBits() == 1 })
        assertEquals(2, cloth.pool.songsOf(tile, 0))
        cloth.checkPool()
    }

    @Test
    fun aJobForADroppedStageNeverReachesTheNewOne() {
        val worn = Worn()
        worn.press()
        worn.settle(5)
        worn.frame()
        val old = worn.touched
        val landed = old.landed
        assertTrue(old.busy)

        worn.state = PufferPlayerState()
        worn.pattern = worn.jacket.fit(width = Tall, height = Wide)
        worn.settle(6)

        val fresh = worn.touched
        assertTrue(fresh !== old)
        assertEquals(landed, old.landed)
        assertEquals(Tall, worn.jacket.shown?.pattern?.width)
        assertTrue(fresh.pool.tileOf.all { it < 0 || fresh.onIcon[it] })
        worn.jacket.close()
    }

    @Test
    fun aResultWaitsThroughAPause() {
        val worn = Worn()
        worn.press()
        worn.settle(5)
        worn.frame()
        val landed = worn.touched.landed
        worn.letGo()
        worn.held.runAll()
        assertEquals(landed, worn.touched.landed)

        worn.frame()
        assertEquals(landed + 1, worn.touched.landed)
        worn.jacket.close()
    }

    @Test
    fun watchWithAJobInFlightLeavesNoCreaseOfTheSwipe() {
        val worn = Worn()
        val rest = worn.drawn()
        worn.press()
        worn.settle(30)
        worn.frame()
        assertTrue(worn.touched.busy)

        worn.state = PufferPlayerState()
        worn.pattern = worn.jacket.fit()
        worn.settle(600)

        assertTrue(worn.touched.pool.tileOf.all { it < 0 || worn.touched.onIcon[it] })
        assertFalse(worn.frame(), "the loop sleeps")
        assertContentEquals(rest, worn.drawn())
        worn.jacket.close()
    }

    @Test
    fun leavingWithAJobInFlightForgetsIt() {
        val worn = Worn()
        worn.press()
        worn.settle(5)
        worn.frame()
        val touched = worn.touched
        val landed = touched.landed
        worn.jacket.close()
        worn.held.runAll()

        assertFalse(worn.jacket.advance(Frame, worn.state))
        assertEquals(landed, touched.landed)
        assertNull(worn.jacket.shown)
    }

    @Test
    fun theThemeChangesInOneFrameAndOnlyWithEveryTile() {
        // Slow enough for eight tiles a job.
        var time = 0L
        val worn = Worn(nanos = { time.also { time += 20_000_000L } })
        worn.state.activate(PufferControl.Like, worn.pattern)
        worn.settle(60)
        val light = worn.drawn()
        worn.jacket.fit(dark = true)
        worn.held.runAll()

        var frames = 0
        while (worn.jacket.shown?.dark == false) {
            assertContentEquals(light, worn.drawn(), "frame $frames")
            worn.settle(1)
            frames++
            assertTrue(frames < 20)
        }
        val jobs = (worn.touched.onIcon.count { it } + 7) / 8
        assertTrue(frames >= jobs, "$frames of $jobs")
        val dark = worn.drawn()
        worn.settle(60)
        assertNear(dark, worn.drawn())
        assertTrue(
            worn.touched.pool.tileOf.indices.all { slot ->
                worn.touched.pool.tileOf[slot] < 0 || worn.touched.pool.dyeOf[slot] >= Songs
            },
        )
        worn.jacket.close()
    }

    @Test
    fun aThemeThatWentBackHasToBeLitAgainBeforeItShows() {
        val held = Held()
        val cloth = Swatch(dispatcher = held)
        fun frame(target: Boolean) {
            cloth.touched.land(cloth.state.fingers)
            cloth.touched.advance(Frame, cloth.state, cloth.shares, shown = false, target = target)
        }
        repeat(4) {
            frame(target = false)
            held.runAll()
        }
        frame(target = true)
        held.runAll()
        cloth.touched.land(cloth.state.fingers)
        assertTrue(cloth.touched.isLit(dark = true))

        frame(target = false)
        assertTrue(
            cloth.pool.dyeOf.indices.none {
                cloth.pool.dyeOf[it] >= Songs && cloth.pool.tileOf[it] >= 0
            },
        )
        assertFalse(cloth.touched.isLit(dark = true), "its tiles have been let go")
    }

    @Test
    fun changingTheThemeBackInBetweenLeavesTheOldOne() {
        var time = 0L
        val worn = Worn(nanos = { time.also { time += 20_000_000L } })
        val light = worn.drawn()
        worn.jacket.fit(dark = true)
        worn.held.runAll()
        worn.settle(2)
        worn.frame()
        assertTrue(worn.touched.busy)
        assertTrue(worn.touched.pool.dyeOf.indices.any { worn.touched.pool.dyeOf[it] >= Songs })

        worn.jacket.fit(dark = false)
        worn.settle(30)

        assertEquals(false, worn.jacket.shown?.dark)
        assertNear(light, worn.drawn())
        assertTrue(
            worn.touched.pool.tileOf.indices.all { slot ->
                worn.touched.pool.tileOf[slot] < 0 || worn.touched.pool.dyeOf[slot] < Songs
            },
        )
        worn.jacket.close()
    }
}
