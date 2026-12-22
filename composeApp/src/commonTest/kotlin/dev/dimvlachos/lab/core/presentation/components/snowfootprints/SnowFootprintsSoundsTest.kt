package dev.dimvlachos.lab.core.presentation.components.snowfootprints

import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundLoop
import dev.dimvlachos.lab.core.platform.SoundPlayer
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TestTimeSource

private class Heard(val sound: Sound, val volume: Float, val rate: Float)

private class SnowRecorder : SoundPlayer {
    val played = mutableListOf<Heard>()

    override fun play(sound: Sound, volume: Float, rate: Float) {
        played += Heard(sound, volume, rate)
    }

    override fun loop(sound: Sound, volume: Float): SoundLoop = error("nothing here loops")
}

class SnowFootprintsSoundsTest {
    private val player = SnowRecorder()
    private val clock = TestTimeSource()
    private val board = SnowSoundBoard(player, clock, Random(7))

    @Test
    fun aNewPrintCrunchesAndTheClosingSnowFalls() {
        board.hear(SnowEvent.Crunch)
        board.hear(SnowEvent.Fall)
        board.hear(SnowEvent.Said(SnowMessage.SharingStopped))

        assertEquals(
            listOf(Sound.FootprintsCrunch, Sound.FootprintsFall),
            player.played.map { it.sound },
        )
    }

    @Test
    fun theBrushSwishesAtMostOnceEvery85Milliseconds() {
        repeat(20) {
            board.hear(SnowEvent.Swish(6f))
            clock += 10.milliseconds
        }

        assertEquals(3, player.played.size)
    }

    @Test
    fun aLongerStrokeSwishesLouderUpToFullVolume() {
        for (length in listOf(1f, 10f, 60f)) {
            board.hear(SnowEvent.Swish(length))
            clock += 100.milliseconds
        }

        val (short, longer, longest) = player.played.map { it.volume }
        assertTrue(short < longer, "$short then $longer")
        assertEquals(1f, longest)
        assertTrue(player.played.all { it.rate in 3000f / 3450f..3900f / 3450f })
    }
}
