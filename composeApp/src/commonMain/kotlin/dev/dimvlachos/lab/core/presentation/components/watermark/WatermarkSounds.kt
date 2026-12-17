package dev.dimvlachos.lab.core.presentation.components.watermark

import dev.dimvlachos.lab.core.platform.Sound
import dev.dimvlachos.lab.core.platform.SoundPlayer

internal val WatermarkSounds =
    setOf(Sound.WatermarkPick, Sound.WatermarkLift, Sound.WatermarkGlow, Sound.WatermarkLower)

internal fun SoundPlayer.play(event: WatermarkEvent) {
    when (event) {
        WatermarkEvent.Pick -> play(Sound.WatermarkPick)
        WatermarkEvent.Lift -> play(Sound.WatermarkLift)
        WatermarkEvent.Glow -> play(Sound.WatermarkGlow)
        WatermarkEvent.Lower -> play(Sound.WatermarkLower)
        WatermarkEvent.Closed -> Unit
    }
}
