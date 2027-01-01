package dev.dimvlachos.lab.core.presentation.components.puffernylon

import dev.dimvlachos.lab.core.presentation.canvas2d.registerComposeGraphics
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers

private const val Frame = 1f / 60f

// A real thread held inside a tile, which is why it is a JVM test.
class PufferTouchedThreadsTest {
    init {
        registerComposeGraphics()
    }

    private val holds = AtomicBoolean(false)
    private val inside = CountDownLatch(1)
    private val opens = CountDownLatch(1)
    private val lighting = AtomicInteger()
    private val mostAfterHold = AtomicInteger()

    private val jacket =
        PufferJacket(Dispatchers.Default.limitedParallelism(3)) { maps, scope ->
            PufferTouched(
                maps,
                scope,
                nanos = { 0L },
                light = { tile, column, row, touch, kept, crossing ->
                    lighting.incrementAndGet()
                    if (holds.get()) {
                        inside.countDown()
                        opens.await(30, TimeUnit.SECONDS)
                        mostAfterHold.accumulateAndGet(lighting.get(), ::maxOf)
                    }
                    tile.light(column, row, touch, kept, crossing)
                    lighting.decrementAndGet()
                },
            )
        }
    private var state = PufferPlayerState()

    private fun fit(dark: Boolean) = jacket.fit(320f, 480f, 1f, dark, state.song, state.volume)

    private fun until(what: String, done: () -> Boolean) {
        repeat(6000) {
            if (done()) return
            state.advance(Frame, pattern)
            jacket.advance(Frame, state)
            Thread.sleep(2)
        }
        error("never $what")
    }

    private val pattern = fit(dark = false)

    @Test
    fun aJobHeldInsideATileKeepsItsBuffersUntilItIsOver() {
        until("shown") { jacket.appear == 1f }
        until("baked") { jacket.shown?.lit?.songs == 7 }
        val touched = assertNotNull(jacket.shown?.cut?.touched)
        until("at rest") { !touched.busy }

        // A theme is on its way in, and the job that lights for it is held inside a tile.
        holds.set(true)
        fit(dark = true)
        until("lit for the dark") { inside.count == 0L }
        assertEquals(false, jacket.shown?.dark)
        val landed = touched.landed

        // Back to the old one, with new content on the stage: the job is cancelled.
        fit(dark = false)
        state = PufferPlayerState()
        state.down(0, 60f, 100f, pattern)
        repeat(20) {
            state.advance(Frame, pattern)
            assertTrue(jacket.advance(Frame, state), "the loop stays awake")
            assertTrue(touched.busy, "its buffers are not handed out")
        }
        assertEquals(landed, touched.landed)
        assertTrue(lighting.get() in 1..3)

        holds.set(false)
        opens.countDown()
        until("free again") { touched.landed > landed }
        assertTrue(mostAfterHold.get() <= 3, "no second job ran beside the held one")
        assertFalse(
            touched.pool.tileOf.indices.any {
                touched.pool.tileOf[it] >= 0 && touched.pool.dyeOf[it] >= Songs
            },
            "its result is dropped",
        )
        assertEquals(false, jacket.shown?.dark)
        until("creased") { touched.pool.tileOf.any { it >= 0 && !touched.onIcon[it] } }
        jacket.close()
    }
}
