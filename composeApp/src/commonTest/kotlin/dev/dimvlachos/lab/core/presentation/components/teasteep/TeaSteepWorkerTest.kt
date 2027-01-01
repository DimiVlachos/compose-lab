package dev.dimvlachos.lab.core.presentation.components.teasteep

import androidx.compose.ui.graphics.ImageBitmap
import kotlin.coroutines.CoroutineContext
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private const val Finger = 1L

private class HeldBack : CoroutineDispatcher() {
    private val waiting = ArrayDeque<Runnable>()
    val count: Int
        get() = waiting.size

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        waiting.add(block)
    }

    fun letGo() {
        while (waiting.isNotEmpty()) waiting.removeFirst().run()
    }
}

private class Kettle(
    work: CoroutineContext = Dispatchers.Unconfined,
    private val main: CoroutineContext = Dispatchers.Unconfined,
    brewing: (TeaPlace) -> TeaBrew = ::TeaBrew,
) {
    val lines = mutableListOf<String>()
    val scope = CoroutineScope(Job())
    val state = TeaSteepState().apply { size(220f, 420f) }
    val worker = TeaSteepWorker(state, scope, work, { lines += it }, brewing)
    var dark = false
    private var preparing: Job? = null

    init {
        prepare()
        (work as? HeldBack)?.letGo()
    }

    // As the component does for each new size.
    fun prepare() {
        preparing?.cancel()
        val place = checkNotNull(state.place)
        preparing = scope.launch(main) { worker.prepare(place) }
    }

    fun resize(width: Float, height: Float) {
        state.size(width, height)
        prepare()
    }

    fun frame() {
        state.step(1f / 60f)
        worker.frame(dark)
    }

    fun frames(count: Int) = repeat(count) { frame() }

    fun grab() {
        val place = checkNotNull(state.place)
        assertTrue(
            state.down(place.anchor + state.sway, place.rest + state.depth + 44f, Finger),
            "the bag was not grabbed",
        )
    }

    fun drag(distance: Float) {
        val place = checkNotNull(state.place)
        state.move(place.anchor, place.rest + 44f + distance, Finger)
    }

    fun pull(distance: Float = 150f, over: Int = 30) {
        grab()
        for (i in 1..over) {
            drag(distance * i / over)
            frame()
        }
    }

    fun rest() {
        var left = 1200
        do frame() while ((!state.settled || worker.busy) && left-- > 0)
        assertTrue(state.settled)
        assertFalse(worker.busy)
    }
}

private fun ImageBitmap.all(): IntArray =
    IntArray(width * height).also { readPixels(it, width = width, height = height) }

class TeaSteepWorkerTest {
    private val tables =
        listOf(false, true).associateWith { dark ->
            (0 until TintSteps).map { teaTint(it * MostTint / TintSteps, dark) }.toSet()
        }

    @Test
    fun aPullShowsPicturesAndTheFlatColourOnceItIsStill() {
        val kettle = Kettle()
        kettle.pull()
        assertNotNull(kettle.worker.picture)
        assertNotNull(kettle.worker.picture?.column)
        kettle.state.release(Finger)
        kettle.rest()

        assertNull(kettle.worker.picture)
        assertEquals(kettle.state.strength, kettle.worker.evenStrength)
        assertTrue(kettle.state.strength > 0f)
    }

    @Test
    fun theFirstDunkBuildsNothing() {
        var built = 0
        val kettle =
            Kettle(
                brewing = {
                    built++
                    TeaBrew(it)
                },
            )
        assertEquals(1, built)

        kettle.state.dunk()
        kettle.frames(200)

        assertNotNull(kettle.worker.picture)
        assertEquals(1, built)
    }

    @Test
    fun aTouchBeforeTheBrewIsThereIsAnsweredAndTheTeaStartsWhenItIs() {
        val held = HeldBack()
        val kettle = Kettle(held)
        kettle.resize(420f, 220f)
        kettle.pull(distance = 60f)

        assertTrue(kettle.state.depth > 0f)
        assertTrue(kettle.state.warmth > 0)
        assertFalse(kettle.worker.busy)
        assertNull(kettle.worker.picture)
        assertEquals(0f, kettle.worker.evenStrength)

        held.letGo()
        kettle.frame()
        assertTrue(kettle.worker.busy)
        held.letGo()
        kettle.frame()
        assertNotNull(kettle.worker.picture)
    }

    @Test
    fun aBrewMadeForAnOldSizeIsNotUsed() = runTest {
        val kettle = Kettle()
        val old = checkNotNull(kettle.state.place)
        kettle.state.size(420f, 220f)
        kettle.worker.prepare(old)
        kettle.state.dunk()
        kettle.frames(200)

        assertNull(kettle.worker.picture)
        assertFalse(kettle.worker.busy)

        kettle.prepare()
        kettle.frames(2)
        assertEquals(140, assertNotNull(kettle.worker.picture).page.width)
    }

    @Test
    fun onlyOneStepIsInFlight() {
        val held = HeldBack()
        val kettle = Kettle(held)
        kettle.grab()
        repeat(20) {
            kettle.drag(it * 7f)
            kettle.frame()
            assertTrue(held.count <= 1, "${held.count} in flight")
        }
        assertEquals(1, held.count)
        assertTrue(kettle.worker.busy)
        held.letGo()
        kettle.frame()

        assertNotNull(kettle.worker.picture)
        assertEquals(1, held.count)
    }

    @Test
    fun aHeldBackWorkerDoesNotHoldTheFrame() {
        val held = HeldBack()
        val kettle = Kettle(held)
        kettle.pull(over = 10)
        held.letGo()
        kettle.frame()
        val picture = assertNotNull(kettle.worker.picture)
        val pixels = picture.page.all()
        val warmth = kettle.state.warmth
        val depth = kettle.state.depth
        for (i in 1..10) {
            kettle.drag(150f + i * 6f)
            kettle.frame()
        }

        assertTrue(kettle.state.warmth > warmth)
        assertTrue(kettle.state.depth > depth)
        assertSame(picture, kettle.worker.picture)
        assertTrue(pixels.contentEquals(picture.page.all()))
    }

    @Test
    fun theOldStrengthStaysUntilTheFirstPicture() {
        val held = HeldBack()
        val kettle = Kettle(held)
        kettle.state.changeWarmth(13)
        repeat(1200) {
            kettle.frame()
            held.letGo()
        }
        assertEquals(13f / TeaSteps, kettle.worker.evenStrength)
        kettle.state.dunk()
        repeat(5) {
            assertNull(kettle.worker.picture)
            assertEquals(13f / TeaSteps, kettle.worker.evenStrength)
            kettle.frame()
        }
        held.letGo()
        kettle.frame()

        val picture = assertNotNull(kettle.worker.picture)
        assertEquals(teaTint(13f / TeaSteps, false), picture.page.all()[0])
    }

    @Test
    fun aResizeDuringAStepShowsTheFlatColour() {
        val held = HeldBack()
        val kettle = Kettle(held)
        kettle.pull()
        held.letGo()
        kettle.frame()
        val old = assertNotNull(kettle.worker.picture)
        assertTrue(kettle.worker.busy)

        kettle.resize(420f, 220f)
        repeat(3) {
            assertNull(kettle.worker.picture)
            assertEquals(kettle.state.strength, kettle.worker.evenStrength)
            kettle.frame()
        }
        held.letGo()
        kettle.frame()
        assertNull(kettle.worker.picture)
        assertEquals(kettle.state.strength, kettle.worker.evenStrength)
        held.letGo()
        kettle.state.dunk()
        kettle.frame()

        val picture = assertNotNull(kettle.worker.picture)
        assertNotSame(old, picture)
        assertEquals(140, picture.page.width)
        assertEquals(73, picture.page.height)
    }

    @Test
    fun aResetDuringAStepShowsOff() {
        val held = HeldBack()
        val kettle = Kettle(held)
        kettle.pull()
        held.letGo()
        kettle.frame()
        assertNotNull(kettle.worker.picture)
        assertTrue(kettle.worker.busy)

        kettle.worker.reset()
        assertEquals(0, kettle.state.warmth)
        // Pulled again at once, so that the tea is awake while the old step still runs.
        kettle.state.dunk()
        repeat(3) {
            assertNull(kettle.worker.picture)
            assertEquals(0f, kettle.worker.evenStrength)
            kettle.frame()
        }
        held.letGo()
        kettle.frame()
        assertNull(kettle.worker.picture)
        assertEquals(0f, kettle.worker.evenStrength)
        held.letGo()
        kettle.frame()

        val pixels = assertNotNull(kettle.worker.picture).page.all()
        assertTrue(pixels.all { it == teaTint(0f, false) })
    }

    @Test
    fun aStepThatEndsJustAfterAResetIsNotShown() {
        val held = HeldBack()
        val kettle = Kettle(held)
        kettle.pull()
        held.letGo()
        kettle.frame()
        held.letGo()
        kettle.worker.reset()
        kettle.state.dunk()
        // A frame in which no time passed, so that the new tea has not started yet.
        kettle.worker.frame(false)

        assertNull(kettle.worker.picture)
        assertEquals(0f, kettle.worker.evenStrength)
    }

    @Test
    fun aResetAtRestStaysOff() {
        val kettle = Kettle()
        kettle.pull()
        kettle.state.release(Finger)
        kettle.rest()
        kettle.worker.reset()
        kettle.frames(3)

        assertNull(kettle.worker.picture)
        assertEquals(0f, kettle.worker.evenStrength)
        assertFalse(kettle.worker.busy)
    }

    @Test
    fun aThemeChangeDuringAStepKeepsTheOldPictureUntilTheNewOne() {
        val held = HeldBack()
        val kettle = Kettle(held)
        kettle.pull()
        held.letGo()
        kettle.frame()
        val picture = assertNotNull(kettle.worker.picture)
        val pixels = picture.page.all()
        kettle.dark = true
        kettle.frames(3)
        assertSame(picture, kettle.worker.picture)
        assertFalse(picture.dark)
        assertTrue(pixels.contentEquals(picture.page.all()))

        // The step that was running is still a light one.
        held.letGo()
        kettle.frame()
        assertFalse(assertNotNull(kettle.worker.picture).dark)
        held.letGo()
        kettle.frame()
        val dark = assertNotNull(kettle.worker.picture)
        assertTrue(dark.dark)
        assertTrue(dark.page.all().all { it in tables.getValue(true) })
    }

    @Test
    fun leavingDuringAStepThrowsNothing() {
        val held = HeldBack()
        val kettle = Kettle(held)
        kettle.pull()
        assertEquals(1, held.count)
        kettle.scope.cancel()
        held.letGo()
        kettle.frames(5)
        held.letGo()

        assertEquals(0, held.count)
        assertNull(kettle.worker.picture)
    }

    @Test
    fun theTimesAreLoggedOnceForEachGestureThatChangedTheStrength() {
        val line =
            Regex(
                "steep \\d+ steps, [\\d.]+ ms mean, [\\d.]+ ms worst " +
                    "\\(liquid [\\d.]+ and [\\d.]+, pictures [\\d.]+ and [\\d.]+\\)",
            )
        val kettle = Kettle()
        kettle.pull()
        // The last move and the lift can come in the same frame.
        kettle.drag(180f)
        kettle.state.release(Finger)
        kettle.frames(150)
        assertEquals(0, kettle.lines.size)

        kettle.state.squeezeLemon()
        kettle.frames(90)
        assertEquals(0, kettle.state.warmth)
        assertEquals(1, kettle.lines.size)
        kettle.rest()
        assertEquals(2, kettle.lines.size)
        for (text in kettle.lines) assertTrue(line.matches(text), text)

        // At 2200K a tap only dips the bag.
        kettle.state.changeWarmth(TeaSteps)
        kettle.rest()
        kettle.state.dunk()
        kettle.rest()
        assertEquals(2, kettle.lines.size)
    }

    @Test
    fun theQuietEndIsNotCounted() {
        val kettle = Kettle()
        kettle.state.dunk()
        kettle.rest()
        val steps = kettle.lines.single().substringAfter("steep ").substringBefore(" ").toInt()

        // The tap's drop lands 2.1 s after it, and 2.4 s later the tea starts to even itself out.
        assertTrue(steps in 240..290, "$steps steps")
    }

    @Test
    fun aThousandRandomStartsResizesAndResetsOnAnotherThread() =
        runTest(timeout = 2.minutes) {
            // One thread at a time, as the main thread is, with the work on others.
            val main = Dispatchers.Default.limitedParallelism(1)
            withContext(main) {
                val random = Random(2027)
                val kettle = Kettle(Dispatchers.Default, main)
                val state = kettle.state
                var seen = 0
                repeat(1000) {
                    when (random.nextInt(10)) {
                        0 -> {
                            val width = random.nextInt(90, 300).toFloat()
                            kettle.resize(width, random.nextInt(90, 300).toFloat())
                        }

                        1 -> kettle.worker.reset()
                        2 -> kettle.dark = !kettle.dark
                        3 -> state.squeezeLemon()
                        4 -> state.dunk()
                        5 -> if (state.held) state.release(Finger) else kettle.grab()
                        else -> if (state.held) kettle.drag(random.nextFloat() * 300f)
                    }
                    kettle.frame()
                    if (random.nextBoolean()) delay(random.nextLong(1, 4))
                    val picture = kettle.worker.picture ?: return@repeat
                    val place = checkNotNull(state.place)
                    seen++
                    assertEquals((place.width / 3f).roundToInt(), picture.page.width)
                    assertEquals((place.height / 3f).roundToInt(), picture.page.height)
                    val table = tables.getValue(picture.dark)
                    assertTrue(picture.page.all().all { it in table })
                }
                assertTrue(seen > 50, "$seen pictures")

                state.cancel()
                var left = 20_000
                while ((!state.settled || kettle.worker.busy) && left-- > 0) {
                    kettle.frame()
                    delay(1)
                }
                assertTrue(state.settled)
                assertFalse(kettle.worker.busy)
                assertNull(kettle.worker.picture)
                assertEquals(state.strength, kettle.worker.evenStrength)
                kettle.scope.cancel()
            }
        }
}
