@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.dimvlachos.lab.snowfootprintsdemo

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.ui.geometry.Offset
import dev.dimvlachos.lab.core.presentation.components.snowfootprints.SnowFootprintsState
import dev.dimvlachos.lab.core.presentation.components.snowfootprints.SnowMapMargin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class SnowFootprintsHandTest {
    @Test
    fun timeAwayFromTheAppDoesNotThrowTheHandAlongItsPath() = runTest {
        val snow = SnowFootprintsState(SnowFootprintsWalk.names, random = Random(7))
        snow.layout(427f, 844f)
        val hand = SnowFootprintsHand(snow)
        val clock = BroadcastFrameClock()
        val sweep = launch(clock) { hand.sweep() }
        var now = 0L
        fun frame(millis: Long = 16) {
            now += millis * 1_000_000
            clock.sendFrame(now)
            runCurrent()
        }
        runCurrent()
        var frames = 0
        while (!hand.down && frames++ < 500) frame()
        advanceTimeBy(SnowFootprintsDemos.PressMs + 1)
        runCurrent()
        val from = hand.at
        val spot = checkNotNull(snow.town).trail.at(snow.walked * .84f)
        val to = Offset(spot.x - SnowMapMargin, spot.y - SnowMapMargin)
        repeat(10) { frame() }
        val before = hand.at

        frame(millis = 60_000)

        val leap = (hand.at - before).getDistance()
        val leg = (to - from).getDistance()
        assertTrue(leap < leg * .3f, "leapt $leap of $leg")
        sweep.cancel()
    }
}
