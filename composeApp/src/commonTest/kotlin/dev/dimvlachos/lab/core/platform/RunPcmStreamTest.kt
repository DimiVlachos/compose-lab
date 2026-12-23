package dev.dimvlachos.lab.core.platform

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals

private class FakeStream : PcmStream {
    var running = false

    override var awake = false

    override fun start() {
        running = true
    }

    override fun stop() {
        running = false
    }
}

@OptIn(ExperimentalTestApi::class)
class RunPcmStreamTest {
    @Test
    fun theStreamRunsOnlyWhileSoundIsOn() = runComposeUiTest {
        val stream = FakeStream()
        var soundOn by mutableStateOf(false)
        setContent {
            CompositionLocalProvider(LocalSoundOn provides soundOn) {
                RunPcmStream(stream) { false }
            }
        }
        runOnIdle { assertEquals(false, stream.running) }
        runOnIdle { soundOn = true }
        runOnIdle { assertEquals(true, stream.running) }
        runOnIdle { soundOn = false }
        runOnIdle { assertEquals(false, stream.running) }
    }

    @Test
    fun sleepWaitsHalfASecondAndWakingDoesNot() = runComposeUiTest {
        val stream = FakeStream()
        var awake by mutableStateOf(true)
        mainClock.autoAdvance = false
        setContent { RunPcmStream(stream) { awake } }
        mainClock.advanceTimeByFrame()
        assertEquals(true, stream.awake)
        runOnUiThread { awake = false }
        mainClock.advanceTimeBy(400)
        assertEquals(true, stream.awake)
        mainClock.advanceTimeBy(200)
        assertEquals(false, stream.awake)
        runOnUiThread { awake = true }
        mainClock.advanceTimeByFrame()
        assertEquals(true, stream.awake)
    }
}
