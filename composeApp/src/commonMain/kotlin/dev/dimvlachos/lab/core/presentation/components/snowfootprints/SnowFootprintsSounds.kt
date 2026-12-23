package dev.dimvlachos.lab.core.presentation.components.snowfootprints

import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer
import dev.dimvlachos.lab.core.platform.playVaried
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

internal val SnowFootprintsSounds =
    setOf(Sound.FootprintsCrunch, Sound.FootprintsSwish, Sound.FootprintsFall)

private val SwishGap = 85.milliseconds

// The swish is recorded at this pitch; the prototype draws each one from 3000 to 3900 Hz.
private const val SwishHertz = 3450f

internal class SnowSoundBoard(
    private val player: SoundPlayer,
    private val time: TimeSource = TimeSource.Monotonic,
    private val random: Random = Random.Default,
) {
    private var swished: TimeMark? = null

    fun hear(event: SnowEvent) {
        when (event) {
            SnowEvent.Crunch -> player.playVaried(Sound.FootprintsCrunch, random = random)
            SnowEvent.Fall -> player.playVaried(Sound.FootprintsFall, random = random)
            is SnowEvent.Swish -> swish(event.length)
            is SnowEvent.Said -> Unit
        }
    }

    // A sweep reports every short stroke, far more often than bristles are heard.
    private fun swish(length: Float) {
        if (swished?.let { it.elapsedNow() < SwishGap } == true) return
        swished = time.markNow()
        player.play(
            Sound.FootprintsSwish,
            volume = ((.006f + length * .0011f) / .03f).coerceAtMost(1f),
            rate = (3000f + 900f * random.nextFloat()) / SwishHertz,
        )
    }
}
