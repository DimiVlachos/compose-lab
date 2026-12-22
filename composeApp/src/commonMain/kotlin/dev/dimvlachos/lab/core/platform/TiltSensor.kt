package dev.dimvlachos.lab.core.platform

import androidx.compose.runtime.Composable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp

private const val FullTilt = 16 * PI.toFloat() / 180
private const val LeakSeconds = 2.1f
private const val Telling = .015f

// The angle leaks away, so however the phone is held becomes the middle.
internal class TiltTracker {
    private var angle = 0f
    private var told = 0f

    fun turned(rate: Float, seconds: Float): Float? {
        angle = (angle + rate * seconds) * exp(-seconds / LeakSeconds)
        val tilt = (angle / FullTilt).coerceIn(-1f, 1f)
        if (abs(tilt - told) <= Telling) return null
        told = tilt
        return tilt
    }
}

// `quarterTurns` counts as Android's display rotation does.
internal fun turnAboutScreenUp(x: Float, y: Float, quarterTurns: Int): Float =
    when (quarterTurns) {
        1 -> x
        2 -> -y
        3 -> -x
        else -> y
    }

@Composable
internal expect fun TurnRates(enabled: Boolean, onTurn: (rate: Float, seconds: Float) -> Unit)
