package dev.dimvlachos.lab.core.platform

import co.touchlab.kermit.Logger
import dev.dimvlachos.lab.core.platform.EnginePcmStream.Phase
import kotlin.concurrent.AtomicInt
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioEngineConfigurationChangeNotification
import platform.AVFAudio.AVAudioEngineManualRenderingModeOffline
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPlayerNodeCompletionDataRendered
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryAmbient
import platform.AVFAudio.setActive
import platform.Foundation.NSError
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSThread
import platform.darwin.dispatch_async
import platform.darwin.dispatch_queue_create
import platform.darwin.dispatch_sync

@OptIn(ExperimentalForeignApi::class)
class PcmStreamTest {
    private val source = SilentSource()
    private val stream =
        if (canPlay) EnginePcmStream(source)
        else EnginePcmStream(source, rampEnd = AVAudioPlayerNodeCompletionDataRendered)
    private val pumping = AtomicInt(1)

    // The simulator Gradle starts has no audio output, so there the engine is rendered by hand.
    @BeforeTest
    fun renderByHandWithoutAnOutput() {
        if (canPlay) return
        val engine = stream.engine
        val format = AVAudioFormat(standardFormatWithSampleRate = 44_100.0, channels = 2u)
        assertTrue(
            engine.enableManualRenderingMode(
                AVAudioEngineManualRenderingModeOffline,
                format = format,
                maximumFrameCount = PumpedFrames,
                error = null,
            ),
        )
        val out = checkNotNull(AVAudioPCMBuffer(pCMFormat = format, frameCapacity = PumpedFrames))
        dispatch_async(dispatch_queue_create("Pump", null)) {
            while (pumping.value == 1) {
                if (engine.running) engine.renderOffline(PumpedFrames, toBuffer = out, error = null)
                pause(.01)
            }
        }
    }

    @AfterTest
    fun neverRenderedTwiceAtOnce() {
        stream.stop()
        await("it closes in the end") { phase() == Phase.Closed }
        pumping.value = 0
        assertEquals(0, source.overlaps.value)
    }

    @Test
    fun opensAndKeepsRendering() {
        stream.start()
        stream.start()

        await("it keeps rendering") { source.renders.value > 2 * QueuedBlocks }
        assertEquals(1, source.openings.value, "openings")
        assertEquals(0, source.unopened.value, "renders before opened")
        assertEquals(QueuedBlocks * PcmBlockFrames, source.lead.value, "lead")
    }

    @Test
    fun parksWhileAsleepAndOpensAgainWhenWoken() {
        stream.start()
        await("it renders") { source.renders.value > QueuedBlocks }

        stream.awake = false
        await("it parks") { phase() == Phase.Parked }
        val parked = source.renders.value
        pause(.3)
        assertEquals(parked, source.renders.value, "renders while parked")

        stream.awake = true
        await("it renders again") { source.renders.value > parked + 2 * QueuedBlocks }
        assertEquals(2, source.openings.value, "openings")
    }

    @Test
    fun closesTwiceAndReopens() {
        stream.start()
        await("it renders") { source.renders.value > QueuedBlocks }

        stream.stop()
        stream.stop()
        await("it closes") { phase() == Phase.Closed }

        val closed = source.renders.value
        stream.start()
        await("it renders again") { source.renders.value > closed + 2 * QueuedBlocks }
        assertEquals(2, source.openings.value, "openings")
    }

    @Test
    fun closesFromParkWithoutRendering() {
        stream.start()
        await("it renders") { source.renders.value > QueuedBlocks }
        stream.awake = false
        await("it parks") { phase() == Phase.Parked }
        val parked = source.renders.value

        stream.stop()

        await("it closes") { phase() == Phase.Closed }
        assertEquals(parked, source.renders.value, "renders")
    }

    @Test
    fun aReopeningWithinTheClosingRampWaitsForItsEnd() {
        stream.start()
        await("it renders") { source.renders.value > QueuedBlocks }

        stream.stop()
        stream.start()
        assertEquals(Phase.Closing, phase(), "phase")
        assertEquals(1, source.openings.value, "openings during the ramp")

        await("it opens again") { source.openings.value == 2 }
        val reopened = source.renders.value
        await("it renders again") { source.renders.value > reopened + QueuedBlocks }
    }

    @Test
    fun rendersOnAfterTheEngineIsStoppedAndEndsWithThreeBlocks() {
        stream.start()
        await("it renders") { source.renders.value > QueuedBlocks }

        stream.engine.stop()
        val stopped = source.renders.value
        NSNotificationCenter.defaultCenter.postNotificationName(
            AVAudioEngineConfigurationChangeNotification,
            stream.engine,
        )
        await("it renders on") { source.renders.value > stopped + 3 * QueuedBlocks }

        val stoppedAt = TimeSource.Monotonic.markNow()
        stream.stop()
        var closing = 0
        dispatch_sync(stream.queue) { closing = source.renders.value }
        await("it closes") { phase() == Phase.Closed }
        val took = stoppedAt.elapsedNow()
        assertTrue(took < 800.milliseconds, "closing took $took, so only its time limit ended it")
        val closed = source.renders.value
        assertTrue(closed - closing <= PcmClosingBlocks, "${closed - closing} renders in the ramp")
        pause(.3)
        assertEquals(closed, source.renders.value, "renders after the ramp")
    }

    private fun phase(): Phase {
        var phase = Phase.Closed
        dispatch_sync(stream.queue) { phase = stream.phase }
        return phase
    }

    private fun await(what: String, condition: () -> Boolean) {
        repeat(500) {
            if (condition()) return
            pause(.01)
        }
        assertTrue(condition(), "$what: ${source.renders.value} renders, ${phase()}")
    }

    private fun pause(seconds: Double) = NSThread.sleepForTimeInterval(seconds)

    private class SilentSource : PcmSource {
        val openings = AtomicInt(0)
        val lead = AtomicInt(0)
        val renders = AtomicInt(0)
        val unopened = AtomicInt(0)
        val overlaps = AtomicInt(0)
        private val inside = AtomicInt(0)

        override fun opened(leadFrames: Int) {
            lead.value = leadFrames
            openings.incrementAndGet()
        }

        override fun render(out: FloatArray, frames: Int) {
            if (inside.incrementAndGet() != 1) overlaps.incrementAndGet()
            if (openings.value == 0) unopened.incrementAndGet()
            NSThread.sleepForTimeInterval(.002)
            out.fill(0f, 0, frames)
            renders.incrementAndGet()
            inside.decrementAndGet()
        }
    }

    private companion object {
        const val QueuedBlocks = 6
        const val PumpedFrames = 441u

        val canPlay: Boolean by lazy {
            val session = AVAudioSession.sharedInstance()
            session.setCategory(AVAudioSessionCategoryAmbient, error = null)
            session.setActive(true, error = null)
            val engine = AVAudioEngine()
            engine.mainMixerNode
            val started = memScoped {
                val error = alloc<ObjCObjectVar<NSError?>>()
                engine.startAndReturnError(error.ptr).also {
                    if (!it) Logger.i { "No audio output, rendered by hand: ${error.value}" }
                }
            }
            engine.stop()
            started
        }
    }
}
